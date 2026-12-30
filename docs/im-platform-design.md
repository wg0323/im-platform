# IM 能力复用方案（im-platform）

> 读者：要在新项目里落地 IM 能力的后端 / Android 开发者。
> 读完能做什么：新建独立仓库 `im-platform`，交付一套文字、语音、图片即时通讯服务与 Android SDK，供多个业务项目各自独立部署接入。
> 本文自包含，可单独拷到新仓库 `docs/` 下使用，实施时不需要引用 simple-chat 仓库代码。

## 1. 结论与范围

已确认的四条边界：

- **每个业务项目独立部署一套 IM**：一个项目一套服务与数据，不做多租户，不共享数据库和 Redis；同一套服务内支持多实例横向扩展（第 10 节）。
- **只交付独立进程**：不做 Spring Boot Starter 内嵌，业务系统通过 HTTP / 客户端 SDK 接入。
- **好友与群组由 IM 内置**：关系逻辑与存储由 IM 提供；关系数据的所有权与生命周期归业务系统（第 5 节）。
- **复用范围为文字、语音、图片**：包含单聊、群聊、好友、群资料与成员、未读与增量同步。

保留 simple-chat 已落地的可扩展部署与性能指标：Docker Compose 编排（应用多实例 + Nginx + 观测组件）、10 万在线扩容模型、Actuator/Micrometer/Prometheus/Grafana/Alertmanager 指标与告警、压测脚本与基线方法（第 10、11 节）。

明确不做：朋友圈、一对一视频通话、视频消息、多租户、厂商推送、Web 端 SDK。Nacos 动态配置、在线席位准入、Sentinel 限流与半自动扩缩容（simple-chat 容量治理计划的 P1~P4）列入第 14 节演进项。

## 2. 业界基线与方案定位

| 参考锚点 | 做法 | 本方案沿用 | 本方案调整 |
| --- | --- | --- | --- |
| [OpenIM](https://github.com/openimsdk/open-im-server)（约 1.4 万 Star，Apache-2.0，截至 2025-11 仍活跃） | IM Server 与 SDK 分离；业务服务保存用户资料与密码，通过 REST 同步用户、换取 IM Token；IM 通过 Webhook 回调业务事件 | 独立 IM 服务、用户由业务同步、换票登录、客户端 SDK、Webhook | 单进程 Spring Boot 服务，不做 Go 微服务集群；只交付 Android SDK |
| 腾讯云 IM、融云等商业方案 | 独立 IM 服务；业务后端签发或换取 UserSig/Token；REST 管理 API + 客户端 SDK + 事件回调 | 相同的接入模型 | 自托管，不依赖第三方云服务 |
| RFC 6455 WebSocket | 长连接文本帧、心跳、断线重连 | 沿用现有协议与 Netty 实现 | 去掉软电话相关帧 |

公开标准中没有针对“IM 代码复用”的规范，接入契约由本方案定义；WebSocket 传输遵循 RFC 6455。

方案定位：**业界方案（独立 IM 服务 + 业务后端换票 + 客户端 SDK）**。不做内嵌 Starter，不引入额外注册中心；多副本扩容沿用 simple-chat 已验证的 Nginx + Redis Streams 方案。

## 3. 总体架构

```mermaid
flowchart LR
    subgraph 业务项目
        BIZ[业务后端<br/>用户认证 / 业务数据]
        DB[(业务 MySQL 实例<br/>im_ 表)]
        HOOK[Webhook 接收端]
    end
    subgraph IM 部署实例
        NGINX[Nginx<br/>HTTP 8080 / WS 8081]
        APP[im-server × N<br/>app1 / app2 / app3]
        REDIS[(Redis<br/>Streams / presence)]
        MINIO[(MinIO)]
    end
    subgraph 观测组件
        PROM[Prometheus]
        GRAF[Grafana]
        AM[Alertmanager]
    end
    CLIENT[Android 客户端<br/>集成 im-android-sdk]

    BIZ -->|Internal API 内网直连 :18080<br/>用户同步 / 换票 / 关系管理 / 导出| APP
    NGINX --> APP
    APP -->|Webhook 事件| HOOK
    CLIENT -->|REST + WS| NGINX
    APP --> DB
    APP --> REDIS
    APP --> MINIO
    PROM -->|抓取 /actuator/prometheus| APP
    PROM -->|经 redis_exporter| REDIS
    PROM --> GRAF
    PROM --> AM
```

要点：

- `im-server` 提供三组入口：客户端 REST（`/api/**`，8080，经公网 Nginx）、Netty WS 网关（8081，经公网 Nginx）、业务内部接口（`/internal/**`，独立内网端口 18080，仅业务网络可达）。公网 Nginx 显式拒绝 `/internal/**`，且不监听/不代理 18080。
- 业务后端的认证体系完全保留；客户端打开 IM 前，由业务后端向 IM 换取 IM Token，客户端拿 Token 调 IM；业务后端直连各实例的内网 18080，不经过公网 Nginx。
- 数据：关系与消息表放业务系统的 MySQL 实例；Redis 用于会话缓存、在线状态、跨节点投递与幂等；MinIO 存图片与语音。
- 部署可扩展：起步单实例即可；需要多实例时只增加 `im-server` 副本与 Nginx 上游配置，不改代码，沿用每实例独立 consumer group 的广播式 Streams 投递机制（`XACK` 与组内 `XAUTOCLAIM`，第 10 节）；下线实例的消费组在实例租约过期后由集群清理，客户端重连后按会话 `afterSeq` 补拉。
- 观测常驻：应用暴露 `/actuator/prometheus`，由 Prometheus 抓取，Grafana 看板与 Alertmanager 告警覆盖连接、握手、JVM、HTTP、Stream 积压（第 11 节）。

## 4. 工程结构

```text
im-platform/
├── im-parent/                  # 后端 Maven 聚合根
│   ├── pom.xml                 # 父 POM：Boot 3.5.16、JDK 17、版本管理
│   ├── im-common/              # 协议 DTO、错误码、异常、枚举、工具
│   ├── im-framework/           # 配置、MyBatis-Plus、幂等、内部鉴权、Webhook、MinIO、Token 组件
│   └── im-server/              # 启动类、Dockerfile 与 user/friend/group/chat/media/ws/internal 业务包
├── im-client-java/             # 业务后端调用 IM 的 HTTP 客户端（轻量封装）
├── im-android-sdk/             # Android library：模型、Retrofit、WS 重连、媒体压缩与上传
├── im-demo-android/            # 示例 App，只保留聊天相关页面
├── db/                         # schema.sql、seed.sql、upgrade/
├── deploy/
│   ├── docker-compose.yml      # 中间件 + app / obs profile
│   ├── compose/docker-compose.prod.yml # 生产覆盖：app3、node-exporter
│   ├── nginx.compose.conf      # 本地两实例 HTTP 8080 + WS 8081 上游
│   ├── nginx.conf              # 生产三实例 HTTP 8080 + WS 8081 上游
│   ├── observability/          # prometheus.yml、prometheus.prod.yml、alerts.yml、
│   │                           # alertmanager.yml、grafana provisioning 与看板
│   └── perf/                   # WsLoadClient.java 与 k6 脚本（ws / http / message）
├── docs/                       # 本方案、接入说明、capacity-baseline.md
└── README.md
```

命名约定：groupId 使用 `com.im.platform`（按公司域名替换），包名 `com.im.platform.*`，配置前缀统一 `im.*`，表名统一 `im_` 前缀。

模块规则：

- 后端保持三模块，不新增 Maven 业务模块；业务按包划分，禁止跨包直接注入对方 Mapper。
- 依赖方向：`chat` 通过 `UserQueryService`、`GroupQueryService` 接口读取用户与群信息，接口定义在 chat（或 common）包、实现位于 user/group 包，避免 `group ↔ chat` 双向依赖；`ws` 通过 `ConversationQueryService` 读取会话成员，不直接注入 chat 的 Mapper，其他包只调用 `WsSessionService`、`WsPushService` 等 ws 接口；`media` 不依赖 chat；`friend` 可以调用 chat 的会话创建能力，chat 不反向依赖 friend。拆分时优先拆掉 simple-chat 中 `chat → group/user/ws`、`friend → chat/user/ws` 形成的环。
- 复用方式：业务项目只依赖发布产物——`im-server` 镜像或 jar、`im-client-java`、`im-android-sdk` AAR、`db/` 脚本。需要改动时在 `im-platform` 改并升版本，**禁止把源码复制进业务仓库**。

## 5. 数据归属业务系统的落地

关系功能归 IM，关系数据归业务。落实到四点：

1. **存储落在业务数据库**：全部 `im_*` 表建在业务系统的 MySQL 实例中，推荐与业务库同实例、独立 schema；也可以同库不同表，由 `spring.datasource.url` 决定。备份、恢复、归档随业务数据库一并处理。业务可用只读账号查询，但写入必须走 IM 接口，避免绕过状态机造成消息与关系不一致。
2. **业务可管理**：`/internal` 提供好友与群组的增删、建群、拉人、踢人、解散、导入与游标导出接口（第 7.2 节），业务系统不必自己实现另一套关系逻辑。
3. **业务可感知**：好友与群组变更通过 Webhook 通知业务后端（第 7.5 节）；业务可选择不接，IM 内置关系仍完整可用。
4. **业务可回收**：业务删除用户时调用 `DELETE /internal/users/{externalUserId}`，IM 逻辑删除用户并保留 `external_user_id` 映射、清好友关系、退群或解散其群（可用 `transferOwnerTo` 指定新群主后转交）、撤销 Token 并断开已建立的全部 WS 连接；历史消息与会话默认保留并标记注销，`purge=true` 时清理其消息与额外会话成员并修复受影响会话的 `last_message`。同一 `externalUserId` 再次调用 upsert 会恢复为正常用户并沿用原 `imUserId`（不恢复历史好友与群关系）。

责任划分：

| 数据 | 存储位置 | 写入方 | 读取方 | 归属 |
| --- | --- | --- | --- | --- |
| 密码、登录态、业务身份 | 业务库 | 业务系统 | 业务系统 | 业务系统 |
| 用户展示资料（昵称、头像 URL） | 业务库为准，IM 存副本 | 业务系统经 Internal API 同步 | IM 展示给客户端 | 业务系统 |
| 好友申请、好友关系 | `im_friend_request`、`im_friendship` | IM 客户端接口与业务 Internal 接口 | IM 接口、Webhook、导出接口 | 业务系统（IM 代管） |
| 群、群成员 | `im_chat_group`、`im_group_member` | 同上 | 同上 | 业务系统（IM 代管） |
| 会话、消息、未读位点 | `im_conversation`、`im_message` 等 | IM | IM 客户端接口、Webhook 事件 | IM 运行数据 |
| 图片、语音文件 | MinIO 桶 | IM | IM 鉴权下载接口 | 业务项目 |

IM 不读写业务表，不做跨模块 JOIN；即使用同一个数据库，也只通过接口交互。

## 6. 数据模型

基于 simple-chat 的 9 张 `im_` 表裁剪，保持字段类型与索引风格（utf8mb4、`datetime(3)`、雪花 ID 以字符串输出）。

**`im_user` 改造**

| 字段 | 变更 |
| --- | --- |
| 新增 `external_user_id varchar(64) NOT NULL` | 业务系统用户标识，唯一索引 `uk_external_user_id` |
| `nickname`、`signature`、`status`、`is_deleted`、`create_time`、`update_time` | 保留 |
| 新增 `avatar_url varchar(512)` | 由业务同步，IM 只透传；替代原 `avatar_file_id` |
| 删除 `username`、`password_hash`、`phone`、`friend_qr_version` | 认证信息归业务；好友二维码功能不纳入本期 |

**其余表**

- `im_friend_request`、`im_friendship`、`im_chat_group`、`im_group_member`、`im_conversation`、`im_conversation_member`、`im_message`：沿用现有结构；`im_message.type` 保持 1 文字、2 图片、3 语音、4 系统消息。新增群成员时必须把 `im_conversation_member.join_seq` 写为当时会话 `last_seq`（simple-chat 现有实现固定写 0，需修正），入群前的历史不计未读。
- `im_media_file`：保留并新增 `conversation_id`（可空，聊天媒体上传时写入，用于下载判权）；媒体类型只接受 `image` 与 `voice`，图片 MIME 限 `image/jpeg`、`image/png`，语音 MIME 限 `audio/mp4`、`audio/x-m4a`、`audio/m4a`、`audio/aac`、`audio/mpeg`。
- 新增 `im_event_outbox`：Webhook 事件表，字段 `id`、`event_id`（唯一）、`event_type`、`payload`、`status`、`retry_count`、`next_retry_at`、`create_time`，索引 `idx_status_next_retry(status, next_retry_at)`。
- 不创建 `im_call`，不引入朋友圈相关表。

**消息与媒体限制**

- 消息类型：1 文字、2 图片、3 语音、4 系统消息（服务端生成，客户端发送接口拒绝 `type=4`）；视频类型不预留，传入其他类型一律拒绝。
- 媒体大小：单文件 ≤ 10 MB，multipart 单请求 ≤ 12 MB（`spring.servlet.multipart` 与 Nginx `client_max_body_size` 同步按此配置）；语音时长由客户端上传时上报 `durationMs`（0~60000），服务端校验大小与 MIME，不解析音频时长。
- 图片宽高由服务端解析落库；语音记录客户端上报的时长与大小。
- 初始化脚本放 `db/schema.sql`；后续结构变更按版本追加到 `db/upgrade/`，由部署步骤手工执行，与 simple-chat 现有做法一致。

## 7. 接口契约

通用约定：JSON 请求与响应；统一响应体 `{code, message, data}`；雪花 ID 统一按字符串序列化；写接口支持 `Idempotency-Key`（沿用现有幂等组件）；分页使用游标；时间格式沿用项目 Jackson 配置。

### 7.1 身份与 Token

- IM 不再处理密码注册与登录。业务后端在用户登录成功后调用 `POST /internal/auth/token` 换取 IM Token，客户端用该 Token 访问 IM。
- IM 自行签发 JWT（jjwt 0.13.0，HS256 密钥由 `IM_TOKEN_SECRET` 注入且不少于 32 字节），access token 有效期 30 分钟，refresh token 空闲与绝对有效期 7 天并轮换；撤销状态与会话记录存 Redis（开启 AOF，避免 Redis 重启导致全部会话失效），键前缀 `im:`。
- 同一 `(externalUserId, clientType, deviceId)` 对应一个设备会话：重复换取 Token 轮换现有 refresh token，不新建会话；`POST /api/auth/refresh` 轮换时允许旧 refresh token 30 秒宽限期（避免并发刷新误判重放），宽限期外再次使用视为重放并撤销该设备会话；`POST /api/auth/logout` 撤销当前设备会话。
- Token 绑定 `imUserId`、`clientType`、`deviceId`；JWT 声明固定为 `sub=imUserId`、`cid=clientType`、`did=deviceId`、`sid=sessionId`、`ver=用户令牌版本`。Redis 键：`im:tokenver:{imUserId}`（撤销全部时 INCR）与 `im:session:{sid}`（设备会话，含 refresh 哈希与宽限信息，TTL 7 天）。禁用用户、删除用户或撤销 Token 时立即撤销对应 Token，除拒绝新连接外，还通过投递通道通知所有实例关闭该用户已建立的 WS 连接（先下发 `error` 帧再断开）。
- 客户端接口带 `Authorization: Bearer <accessToken>`；WS 握手同样使用 `Authorization` 头，并校验 Token 状态、端标识与撤销状态。
- 不复用简单聊的 auth-starter 登录体系，避免把用户名密码流程带进新项目。

### 7.2 业务后端接入接口（Internal API）

统一前缀 `/internal`，通过独立内网端口监听（`im.internal.port`，默认 18080），公网 Nginx 不监听该端口并显式拒绝 `/internal/**`；业务后端直连各实例内网地址。鉴权请求头 `X-Internal-Token`，值来自环境变量 `IM_INTERNAL_TOKEN`；比较使用常量时间比较。除 `POST /internal/groups` 需携带 `Idempotency-Key`（同 key 重复调用返回同一 `groupId`）外，接口按语义幂等，重复调用结果一致。

| 接口 | 说明 |
| --- | --- |
| `POST /internal/users:upsert` | 按 `externalUserId` 新增或更新资料：`{externalUserId, nickname, avatarUrl}`，返回 `{imUserId}`；若标识对应已逻辑删除用户，恢复为正常用户并沿用原 `imUserId`（重置 `status=0`、`is_deleted=0`，不恢复历史关系） |
| `POST /internal/users:batchUpsert` | 批量同步，单次最多 500 条 |
| `POST /internal/users/{externalUserId}/status` | 启用/禁用，`{status: 0 或 1}`；禁用即撤销全部 Token、断开已建立 WS 连接并拒绝新连接 |
| `DELETE /internal/users/{externalUserId}` | 删除用户：逻辑删除并保留 `externalUserId` 映射，清好友关系、退群或解散其群（`transferOwnerTo` 可指定新群主转交），撤销 Token 并断开在线连接；默认保留历史消息，参数 `purge=true` 时清理其消息与额外会话成员并修复相关会话 `last_message`（`seq` 可能不连续，客户端按递增 `seq` 补齐） |
| `POST /internal/auth/token` | 换票：`{externalUserId, clientType, deviceId}` 返回 `{imUserId, accessToken, accessTokenExpiresIn, refreshToken, refreshTokenExpiresIn}`；被禁用或已删除用户拒绝换票；同一三元组轮换现有设备会话 |
| `POST /internal/auth/revoke` | 按 `externalUserId`、`deviceId` 或两者撤销 Token |
| `GET /internal/friends/{externalUserId}` | 查询好友列表，返回 `externalUserId` 列表 |
| `PUT /internal/friends` | 业务侧建立好友关系（双向），幂等 |
| `DELETE /internal/friends` | 解除好友关系，参数 `from`、`to` |
| `POST /internal/groups` | 业务侧建群：`{ownerExternalUserId, name, memberExternalUserIds}`，返回 `{groupId}`；需带 `Idempotency-Key`，同 key 返回同一 `groupId` |
| `POST /internal/groups/{groupId}/members:add` / `:remove` | 批量加人、踢人，参数为 `externalUserId` 列表；加人时写入当前会话 `join_seq` |
| `DELETE /internal/groups/{groupId}` | 解散群 |
| `GET /internal/groups`、`GET /internal/groups/{groupId}/members`、`GET /internal/friends/export` | 游标分页导出，供业务侧对账与建副本表 |

外部标识约定：业务侧一律使用 `externalUserId`，客户端接口一律使用 `imUserId`，两者映射只在 IM 内部维护。

### 7.3 客户端接口

前缀 `/api`，除 `POST /api/auth/refresh` 使用 refresh token 外，其余都需要 access token。

- 认证：`POST /api/auth/refresh`（refresh token 换新 access/refresh，旧 refresh token 30 秒宽限期）；`POST /api/auth/logout`（撤销当前设备会话）。
- 用户：`GET /api/users/me` 返回 IM 绑定资料；不提供资料修改，资料以业务系统同步为准；`GET /api/users/search` 保留，按昵称前缀或完整 `externalUserId` 精确匹配查询，最多返回 20 条。
- 好友：`GET /api/friends`、`GET /api/friends/requests`、`POST /api/friends/requests`（`{toUserId}`）、`POST /api/friends/requests/{id}/accept`、`POST /api/friends/requests/{id}/reject`、`DELETE /api/friends/{userId}`。
- 群组：`POST /api/groups`（群名 + 成员列表，创建者自动成为群主）、`GET /api/groups/{id}`、`PUT /api/groups/{id}`（仅群主修改群名与群头像，头像传已上传的图片媒体 ID）、`GET /api/groups/{id}/members`、`POST /api/groups/{id}/members`（拉人，仅成员可操作）、`DELETE /api/groups/{id}/members/{userId}`（群主踢人或本人退群；群主不能直接退群，需先转让或解散）、`POST /api/groups/{id}/owner`（仅群主转让群主，`{newOwnerUserId}`）、`DELETE /api/groups/{id}`（仅群主解散）。
- 会话与消息：`GET /api/conversations`、`POST /api/conversations/single`（获取或创建单聊，幂等）、`GET /api/conversations/{id}/messages`（`beforeSeq` 历史分页 / `afterSeq` 增量同步）、`POST /api/conversations/{id}/read`、`POST /api/messages`（`clientMsgId` 幂等）。增量同步按会话维度进行：SDK 启动、重连或切前台时遍历会话列表，逐会话以本地最大 `seq` 调 `afterSeq` 补齐，不提供全局 `/api/sync` 接口。
- 媒体：`POST /api/media` 上传图片或语音（multipart；`type`、`file`，聊天媒体必传 `conversationId` 并校验调用者为会话成员，语音必传客户端上报的 `durationMs`，范围 0~60000），返回媒体 ID、宽高或时长；`GET /api/media/{id}` 下载，仅允许上传者或 `conversation_id` 对应会话成员访问，其他返回 403；公开头像由业务 URL 直接加载，群头像使用已上传图片媒体经 `/api/media/{id}` 下载。
- 权限校验统一在 service 层：发送消息必须是会话成员；单聊不强制好友关系，创建会话时校验对方存在且未被禁用；拉人/踢人/解散/改群资料/转让按群角色判断；好友操作校验目标存在且未被禁用。

### 7.4 WebSocket 协议

- 地址：`ws://<host>:8081/ws`，握手头带 `Authorization: Bearer <accessToken>`；握手成功后服务端下发 `ready`。
- 帧格式 `{"type":"...","data":{...}}`；客户端只发 `ping`，服务端回 `pong`，读空闲 75 秒断开。
- 服务端事件：`message.new`（含服务端生成的系统消息，`type=4`）、`conversation.changed`、`friend.request`、`friend.changed`、`group.changed`、`error`。去掉 `call.*` 全部事件。
- 消息先落库，事务提交后投递；在线走 Redis Streams 推送到本机连接，离线不推送，客户端重连或切前台时遍历会话按 `afterSeq` 增量补齐（第 7.3 节）；Token 撤销、用户禁用或删除时先下发 `error` 帧再断开；断线重连与 Token 刷新由 Android SDK 负责。

### 7.5 Webhook 事件

- 配置：`im.webhook.enabled`、`im.webhook.url`、`im.webhook.secret`、`im.webhook.events`（默认只订阅关系事件，避免消息事件量过大）。
- 事件类型：`friend.requested`、`friend.accepted`、`friend.removed`、`group.created`、`group.updated`、`group.member.joined`、`group.member.left`、`group.dissolved`、`user.created`、`user.deleted`；`message.sent` 可选订阅。
- 报文：`{eventId, eventType, occurredAt, data}`；请求头带 `X-IM-Event-Id`、`X-IM-Timestamp`、`X-IM-Signature`，签名为 `HMAC-SHA256(secret, timestamp + "." + 原始请求体)`。
- 可靠性：业务写操作与事件写入 `im_event_outbox` 处于同一本地事务；后台任务每 2 秒以 `SELECT ... FOR UPDATE SKIP LOCKED`（或 Redis 租约选主）领取待发送记录，避免多实例重复投递；5 秒超时，失败按 1 秒、5 秒、30 秒、2 分钟、10 分钟退避，共 5 次，仍失败标记 `FAILED` 并告警；已发送记录按保留期（默认 7 天）清理；业务侧可通过导出接口对账。
- 接收方须校验时间戳偏差不超过 5 分钟，并按 `eventId` 幂等处理。

## 8. 配置与扩展点

- 所有配置项前缀 `im.*`：`im.ws.*`（端口、路径、stream key、空闲超时、实例租约与消费组清理）、`im.media.*`（大小上限、语音时长）、`im.storage.minio.*`、`im.token.*`、`im.internal.port`（默认 18080）、`im.internal.token`、`im.webhook.*`、`im.rate-limit.*`（消息发送、好友申请、媒体上传按用户限流阈值）、`im.relation.*`（删除用户时群处理策略等）；观测相关保持 Spring 标准配置 `management.endpoints.web.exposure.include: health,prometheus`。
- 密钥类配置一律用环境变量占位，不写入仓库；保留 `${MYSQL_HOST:...}` 之类的默认值，方便本地启动。
- 扩展点只保留一个：`MediaStorage` 接口，默认 MinIO 实现；未来接 OSS/S3 时新增实现类并配置切换。其余不做多余抽象。
- 复用不需要再抽 SPI：用户资料通过 Internal API 同步，事件通过 Webhook 输出，业务不需要在 JVM 内注入实现。

## 9. 安全基线

- `/internal/**` 通过独立内网端口（`im.internal.port`，默认 18080）提供服务，仅内网或容器网络可达，公网 Nginx 显式拒绝 `/internal/**`；所有请求校验 `X-Internal-Token`。
- 客户端接口全部鉴权，资源访问（会话消息、媒体下载、群成员）按成员关系判权。
- Webhook 使用 HMAC 签名与时间戳校验，密钥只在业务与 IM 之间共享。
- 日志不输出 Token、内部密钥、Webhook 签名与完整请求体。
- 消息发送、好友申请与媒体上传新增基于 Redis 的简单频率限制（按用户维度，阈值可配 `im.rate-limit.*`），超限返回 429、错误码 `42900` 与 `Retry-After`；simple-chat 现状无此实现，需按新功能开发。

## 10. 可扩展部署（保留 simple-chat 形态）

### 10.1 编排与 profile

沿用 simple-chat 的 Docker Compose + Nginx 方案，每个业务项目独立一套 Compose 项目名、数据目录与端口，不复用其他项目的容器和数据。保留 `app`、`obs` 两个 profile，去掉 LiveKit 容器与相关依赖。

| 服务 | 归属 | 宿主机端口 → 容器端口 | 说明 |
| --- | --- | --- | --- |
| MySQL | 中间件 / 可外接业务已有实例 | 3306（默认不对外） | 业务库，存放 `im_*` 表 |
| Redis | 中间件 | 6379（默认不对外） | Streams、presence、Token 撤销、幂等 |
| MinIO | 中间件 | 9000 / 9001 | 图片与语音；控制台不对公网 |
| app1、app2 | `app` profile | 不发布公网端口；Internal 18080 仅内网可达 | 本地两实例，容器内 8080 / 8081 / 18080 |
| app3 | 生产覆盖文件追加 | 同上 | 生产三实例 |
| nginx | `app` profile | 8080 → 8080、8081 → 8081 | HTTP 七层、WS 四层，`least_conn` |
| prometheus | `obs` profile | 39090 → 9090 | 抓取各应用实例与 redis_exporter |
| grafana | `obs` profile | 33000 → 3000 | 看板 |
| alertmanager | `obs` profile | 39093 → 9093 | 告警分组与 webhook 通知 |
| redis_exporter | `obs` profile | 39121 → 9121 | Redis 指标 |
| node-exporter | 生产覆盖文件追加 | 仅内网 | 主机指标 |

启动命令：

```bash
# 本地：中间件 + 两实例应用 + Nginx + 观测
docker compose --profile app --profile obs up -d

# 生产：追加三实例与 node-exporter
docker compose -f docker-compose.yml -f deploy/compose/docker-compose.prod.yml \
  --profile app --profile obs up -d
```

- 应用镜像由 `im-server/Dockerfile` 构建：JDK 17 运行时、非 root、Asia/Shanghai 时区、健康检查 `/actuator/health`、`/logs` 日志与堆转储卷；Compose 遵循 deploy-spec：顶层 `name: im-platform`、不写 `container_name`、每个服务用 `deploy.resources.limits` 设置 memory + cpus（开发档默认值写在 compose，测试/生产在 `.env` 覆盖），保留 `stop_grace_period: 40s`；容器 JVM 使用 `JAVA_TOOL_OPTIONS` 基线（`-XX:MaxRAMPercentage=75 -XX:InitialRAMPercentage=75 -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/logs/heapdump.hprof`）。
- 每个实例注入唯一的 `im.ws.instance-id` 与雪花 workerId；密钥与端口从 `.env`（与 compose 文件同目录）读取，不入库。
- 数据放命名卷（默认 `im-platform_*`，由 Compose 管理、不写入仓库）；公网 Nginx 配置必须同时屏蔽 `/actuator/**`、Knife4j 文档与 `/internal/**`，并将 `client_max_body_size` 调整为 12m（应用 `spring.servlet.multipart` 同步设为单文件 10MB / 请求 12MB）；Prometheus 在容器网络内直接抓取应用，不经过公网 Nginx。
- 对外端口只有 Nginx 的 HTTP 8080 与 WS 8081；`/internal/**` 使用独立内网端口 18080，仅业务网络可达（容器网络内直连实例，或由内网反向代理/端口映射暴露给业务系统），公网不可达。
- Internal 端口的访问地址需在业务系统配置：单实例直连实例内网 18080；多实例时由内网负载均衡或业务侧维护实例地址列表。

### 10.2 容量模型（沿用 10 万在线设计）

| 指标 | 设计值 | 说明 |
| --- | --- | --- |
| 并发在线 | 100,000 | 3 节点 × 约 3.3 万连接 |
| 日常消息 | 约 500 msg/s | 人均 0.3 条/分钟 |
| 峰值消息 | 2,000 msg/s | 4 倍峰值 |
| 平均 fan-out | 10 | 单聊 1~2，群聊按平均 20 在线成员估算 |
| 峰值推送 | 约 20,000 次/s | 2k msg/s × 10；3 节点分摊约 7k/s/节点 |
| 峰值带宽 | 约 6 MB/s | 每条推送 300B，不含图片与语音 |
| 单连接内存 | 15~20 KB | Netty Channel + 缓冲区 + 应用状态 |

- 消息按 `create_time` 归档，不能无限增长；图片、语音只存元数据与媒体引用，文件走 MinIO 与 HTTP。
- 真实瓶颈顺序：连接数/网关 CPU → 消息 seq 分配 → 群聊 fan-out → MySQL 写入与查询 → 媒体带宽。扩容重点放在网关与 seq/存储，不放在 WebSocket 协议本身。

### 10.3 扩容顺序与触发条件

| 优先级 | 瓶颈 | 扩容动作 | 触发阈值 | 首期处理 |
| --- | --- | --- | --- | --- |
| 1 | 连接数 / 网关 CPU | 增加 `im-server` 实例，Nginx L4 `least_conn` | 单节点 > 4 万连接或 CPU > 70% | 已支持（本地 2 实例、生产 3 实例） |
| 2 | HTTP API | 增加同进程 API 实例，Nginx L7 | P99 > 300ms 或 CPU > 70% | 已支持 |
| 3 | 推送 / Streams 消费 | 增加消费组；按 `hash(conversationId) % N` 分片 stream；> 50 万在线或 > 10k msg/s 再评估 Kafka | stream lag > 1s 或 pending > 1k | 预留接口，本期单 stream |
| 4 | MySQL 写入 / seq | 先归档，加只读副本，再按 `conversation_id` 应用层分表/分库 | 写入 > 2k/s 或单表 > 5 亿行 | 归档脚本与只读副本按需启用，不做原生分区 |
| 5 | 媒体出口带宽 | MinIO 分布式部署或云对象存储 + CDN | 出口带宽 > 70% | 生产建议，本期单节点 MinIO |

- 首期不预先引入 Redis Cluster、Kafka、分库分表；中间件只在触发阈值后扩容，动作与配置变更记录在 `docs/capacity-baseline.md`。

### 10.4 负载均衡与多实例约束

- **WS（8081）**：Nginx `stream` 四层转发，`least_conn`；长连接粘在单节点，不需要 sticky session；重连落到其他节点时由 presence 重新注册、本地会话订阅重建、按 `conversationId + seq` 增量补拉。
- **HTTP（8080）**：Nginx `http` 七层转发，`least_conn`；REST 无状态，可落到任意实例。
- **发送链路**：POST 写 `im_message` 并分配会话 `seq` → 事务提交后 `XADD im:dispatch` → 每个实例独立消费组广播读取 → 只推本机会话订阅者。推送至少一次，Redis 写入失败只记日志，由客户端重连或切前台按会话 `afterSeq` 补拉兜底。
- **扩缩容**：新增实例即新增 consumer group，不需要 rebalance。每实例消费组是广播语义，各自收到全量事件；下线实例的消费组不会被其他实例 `XAUTOCLAIM` 接管（`XAUTOCLAIM` 只在同组内生效，仅用于实例自身重启后回收本组 PEL），其消费组由集群在实例租约过期后清理（删除消费组及其 pending），并对其残留 pending 设监控告警；客户端重连带 1~30 秒随机抖动迁到存活实例，并按会话 `afterSeq` 补拉。
- **优雅下线**：Nginx 摘除或停止接新连接 → 通知客户端重连 → 注销 presence → 等待连接迁出 → `SIGTERM` 后应用在 `stop_grace_period` 内完成停机；HTTP 健康检查用 `/actuator/health`，WS 用 TCP 端口检查加心跳。
- **Nginx 高可用**：生产双机加 keepalived VIP 或云负载均衡；TLS 只在接入层终结，内网走 HTTP/WS。

### 10.5 升级与备份

- 升级：先备份业务库与 MinIO 桶 → 执行 `db/upgrade/` 脚本 → 按实例滚动替换镜像（逐个摘流、健康检查通过后再处理下一个）→ 验证握手成功率与 Stream pending。
- 数据生命周期随业务 MySQL 的备份策略；MinIO 桶单独配置定期备份。
- 高可用前提：当前 compose（含生产覆盖文件）的 MySQL、Redis、MinIO、Nginx 均为单节点，正式生产需按各中间件方案做主从/集群，并为 Nginx 配双机 keepalived 或云负载均衡；单节点编排仅作本地与联调基线。

## 11. 性能指标与可观测性（保留 simple-chat P0）

### 11.1 采集链路

- 依赖 `spring-boot-starter-actuator` 与 `micrometer-registry-prometheus`；`application.yml` 暴露 `management.endpoints.web.exposure.include: health,prometheus`；生产 Nginx 屏蔽外部对 `/actuator/**` 与 `/internal/**` 的访问。
- Prometheus 每 10 秒抓取各 `im-server` 实例的 `/actuator/prometheus`、redis_exporter，以及生产环境的 node-exporter；去掉 simple-chat 的 LiveKit 抓取目标；抓取 job 名由 `simple-chat-server` 改为 `im-server`，Grafana 看板与告警查询同步改名。
- 指标前缀由 `simplechat_` 统一改为 `im_`，标签取值有界，禁止把 userId、conversationId 作为标签。
- 观测组件故障不影响业务请求链路；应用继续提供服务，仅损失指标与告警。

### 11.2 指标清单

| 指标 | 类型 | 含义 | 来源 |
| --- | --- | --- | --- |
| `im_ws_connections_active` | Gauge | 本实例当前活跃 WebSocket 连接数 | `WsMetrics` |
| `im_ws_handshakes_total{result,reason}` | Counter | 握手次数；`result=success/failure`，失败原因含 `missing_token`、`client_mismatch`、`token_invalid`、`session_revoked`、`dependency_unavailable` | `WsMetrics` |
| `im_redis_stream_length{stream}` | Gauge | 投递 stream 长度 | `StreamMetrics` |
| `im_redis_stream_group_pending{group}` | Gauge | 各消费组 pending 数（死实例残留消费组需清理并告警） | `StreamMetrics` |
| `im_webhook_outbox_pending` | Gauge | 待投递/重试中的 outbox 事件数 | `WebhookMetrics` |
| `im_webhook_send_total{result}` | Counter | Webhook 投递次数，`result=success/failure` | `WebhookMetrics` |
| `im_capacity_online_used`、`im_capacity_online_limit`、`im_capacity_rejections_total{reason}`、`im_capacity_redis_fallback_total` | Gauge / Counter | 在线席位使用量、上限、拒绝与降级计数；容量治理阶段启用后输出 | 预留（第 14 节） |

框架自带指标直接复用：`http_server_requests_seconds`、`jvm_memory_used_bytes` / `jvm_memory_max_bytes`、`jvm_gc_pause_seconds`、`process_cpu_usage`、HikariCP 连接池、Lettuce Redis 等。

移除的指标：`simplechat_calls_active`、`simplechat_call_rejections_total`、`simplechat_call_timeouts_total`、`simplechat_capacity_call_*` 与全部 LiveKit 采集。

### 11.3 看板与告警

Grafana 置备 3 个核心看板：

- `im-capacity`：WS 活跃连接、握手成功率、Stream 积压、实例间流量分布。
- `im-runtime`：JVM 内存与 GC、HTTP 吞吐与延迟、连接池与线程。
- `im-stream`：Stream 长度、各消费组 pending 与消费速率。

生产可加 `im-host` 主机看板（node-exporter），替代原 `simple-chat-livekit-host`。

告警规则由 Prometheus 规则文件加载、`promtool check rules` 与 `promtool test rules` 校验，经 Alertmanager 投递到运维通知渠道（本地联调投递 `host.docker.internal:19093/webhook`，生产替换为实际通知网关），保留 simple-chat 已实测的阈值：

| 告警 | 规则 | 持续 |
| --- | --- | --- |
| WS 握手失败率过高 | 失败速率 / 总速率 > 20% 且总速率 > 0.1/s | 5m |
| HTTP P99 过高 | `http_server_requests_seconds` P99（排除 `/actuator.*`）> 1s | 5m |
| JVM 堆使用率过高 | 堆已用 / 堆上限 > 90% | 10m |
| GC 停顿占比过高 | `jvm_gc_pause_seconds_sum` 速率 > 0.1 | 10m |
| 进程 CPU 过高 | `process_cpu_usage` > 0.85 | 10m |
| Stream 消费组积压 | `im_redis_stream_group_pending` > 1000（按实例消费组；死实例组需清理） | 5m |
| Webhook 投递失败或积压 | `im_webhook_outbox_pending` > 100 或 `im_webhook_send_total{result="failure"}` 5 分钟增量 > 0 | 2m |
| 在线席位软水位（预留） | `im_capacity_online_used / im_capacity_online_limit >= 0.8` | 5m |
| 容量拒绝（预留） | `im_capacity_rejections_total` 5 分钟增量 > 0 | 2m |
| Redis 配额降级（预留） | `im_capacity_redis_fallback_total` 5 分钟增量 > 0 | 2m |

容量类告警规则随第 14 节容量治理阶段启用；去掉原 `SimpleChatCallCapacitySoftWatermark`。

### 11.4 压测与基线

- 工具沿用 `deploy/perf/`：`WsLoadClient.java`（JDK 17 原生 `HttpClient` WebSocket，自定义握手、等待 `ready`、每 5 秒 `ping` 并统计 `pong`）与 k6 脚本 `ws-baseline.js`、`http-baseline.js`、`message-baseline.js`。
- 压测账号通过测试夹具调用 `POST /internal/auth/token` 批量换取 IM Token，不再复用登录令牌；每条连接使用独立 Token 与连接。
- simple-chat 2026-12-25 在 6C/8.3G Docker Desktop、`app1/app2` 各 1024m 下的参考基线：500 WS 连接全部成功，握手 p50 80ms / p95 121ms，稳定后单实例 RSS 约 360 MiB、堆约 10%，CPU 低于 5%；HTTP 读接口 20 并发吞吐 1741 req/s、P99 42.4ms。该基线证明压测方法与连接通道可用，**im-platform 裁剪完成后须在目标环境重测并回填 `docs/capacity-baseline.md`**（HTTP 读基线改用 `/api/users/me` 等现有接口）。
- 找拐点时重点观察：JVM 堆与 GC、线程与文件描述符、Redis Stream 消费延迟与 PEL、MySQL 连接池与写入、Nginx 连接状态、宿主 CPU 与网络。
- 容量拒绝语义（容量治理启用后生效）：WS 握手返回 HTTP 503、错误码 `50300`、`Retry-After`；HTTP 接口返回 429、错误码 `42900`、`Retry-After`；Nginx 用 `limit_req` / `limit_conn` 做按 IP 的边缘防滥用。容量拒绝不主动踢已在线用户。
- 每个接入项目交付自己的 `docs/capacity-baseline.md`，记录环境、拓扑、压测结果与阈值调整。

## 12. 新项目接入步骤

1. 部署 `deploy/docker-compose.yml`（需要观测时加 `--profile obs`；生产用覆盖文件追加第三实例与 node-exporter），对业务 MySQL 执行 `db/schema.sql`。
2. 配置 `.env`（与 compose 文件同目录）：数据库、Redis、MinIO、`IM_TOKEN_SECRET`（≥32 字节）、`IM_INTERNAL_TOKEN`、`IM_WEBHOOK_SECRET`（未启用 Webhook 可不配）；多实例时每实例设置 `INSTANCE_ID` 并暴露内网 18080 给业务后端；测试/生产在 `.env` 覆盖 `*_MEM_LIMIT` / `*_CPU_LIMIT` 放宽容器资源上限。
3. 业务后端引入 `im-client-java`（或直接调 HTTP）：
   - 用户创建 / 资料修改时调用 `POST /internal/users:upsert`；
   - 客户端进入聊天功能前调用 `POST /internal/auth/token` 换取 IM Token 下发给客户端；
   - 用户注销时调用 `DELETE /internal/users/{externalUserId}`；
   - 需要关系副本时实现 Webhook 接收端。
4. Android 端引入 `im-android-sdk`，初始化 HTTP 地址、WS 地址与 Token 提供者，接入会话列表、单聊、群聊、图片与语音消息页面；`im-demo-android` 可作为参考实现。
5. 接入观测：确认容器网络内 `/actuator/prometheus` 返回 200、外部经 Nginx 访问返回 404；Prometheus 目标（各实例、redis_exporter）全部 up；Grafana 看板与告警规则加载成功；按第 11.4 节跑一轮单实例与两实例压测，生成该项目的 `capacity-baseline.md`。
6. 联调检查：换票成功、Token 刷新与撤销成功、WS 连接成功、双端文字/语音/图片收发（含系统消息）、离线重连后按会话 afterSeq 增量补齐、Webhook 签名校验通过且多实例不重复投递、删除或禁用用户后关系清理且在线 WS 被断开；两实例下 kill 一个实例，客户端重连后消息完整，死实例消费组被清理、监控无长期 pending。

## 13. 实施计划与验收

| 阶段 | 任务 | 验收标准 |
| --- | --- | --- |
| 1. 骨架与裁剪 | 新建 `im-platform` 仓库；迁移 simple-chat 的 common / framework / server 代码与部署、观测、压测资产；删除 auth、call、moment 包与 LiveKit、JCodec、auth-starter 依赖；按第 6 节调整表结构（含系统消息 `type=4`、`im_media_file.conversation_id`、`im_event_outbox` 索引）与 `im.*` 配置前缀；补齐 simple-chat 现状缺失能力：群成员管理（拉人/踢人/退群/转让/解散、群资料修改）、解除好友、`GET /api/users/me`、系统消息、`friend.changed`/`group.changed` 推送、按会话增量同步与未读（修正 `join_seq` 写入）、按用户频率限制、用户搜索改为昵称前缀或完整 `externalUserId` 精确匹配 | 工程可编译启动；双端文字、群聊（建群/拉人/踢人/转让/解散/改群资料）、好友申请与解除可用；系统消息正常；接口中不再出现视频、朋友圈、登录注册；无 LiveKit 配置与容器 |
| 2. 身份与数据归属 | 实现 Token 签发/刷新/撤销与主动断连、Internal API 独立内网端口（默认 18080，公网 Nginx 拒绝 `/internal/**`）、`external_user_id` 映射与恢复、Webhook 与 outbox（多实例 `SKIP LOCKED` 领取）、删除用户级联逻辑 | 用 curl 或 `im-client-java` 完成「同步用户 → 换票 → 客户端收发 → 删除/禁用用户后关系清理、Token 失效且在线 WS 被断开」；Token 刷新轮换与宽限期外重放撤销正常；公网经 Nginx 访问 `/internal/**` 返回 404；Webhook 接收端验签通过，多实例下同事件不重复投递，重复投递按 `eventId` 幂等 |
| 3. 媒体与 Android SDK | 媒体服务只保留图片与语音，语音时长由客户端上报 `durationMs`，上传写 `conversation_id`；拆分 `im-android-sdk` 与 `im-demo-android` | demo 仅依赖 SDK 即可完成换票、Token 刷新、连接 WS、收发文字/系统/语音/图片；媒体下载仅上传者或会话成员可访问；非法 MIME/大小/时长被拒绝 |
| 4. 可扩展部署与性能指标 | 整理 Compose（`app`/`obs` profile、生产覆盖文件、三实例 Nginx）、Dockerfile、Prometheus/Alertmanager/Grafana 配置与看板、压测脚本；指标前缀与告警改名、补 Webhook 指标与告警、移除 LiveKit 目标与通话指标；Nginx 屏蔽 `/internal/**`、body 限制 12MB；死实例消费组清理；产出 `docs/capacity-baseline.md` | 干净机器按 README 启动；容器内 `/actuator/prometheus` 为 200、经 Nginx 外部访问 `/actuator/**` 与 `/internal/**` 均为 404；Prometheus 目标全部 up；3 个看板与告警规则加载、`promtool` 校验通过；两实例 500 WS 连接基线跑通；kill 一个实例后死消费组被清理、监控无长期 pending，客户端重连后按会话 afterSeq 消息完整 |

## 14. 后续演进（不在本期实施）

- 容量治理（对应 simple-chat 容量治理计划 P1~P4）：Nacos 动态配置容量阈值与开关；WS 在线席位准入（Redis ZSET + Lua 租约，全局上限与单实例兜底）；Sentinel API 限流、熔断降级、系统自适应保护；Nginx `limit_req` / `limit_conn` 边缘限流；容量控制脚本与半自动扩缩容、动态调额；生产多实例压测与故障演练。触发条件：在线量或接口 QPS 接近按目标环境压测标定的阈值，或需要不重启调整阈值。不含视频通话并发配额。
- 多租户共享一套 IM（触发条件：需要统一运营多个业务项目的 IM 实例）。
- Spring Boot Starter 内嵌形态（触发条件：明确要求单进程部署且可接受依赖与配置耦合）。
- 朋友圈、一对一视频通话、视频消息（按产品需要逐项从 simple-chat 回迁）。
- 厂商离线推送（国内需接入各手机厂商通道）、Web 端 SDK、消息全文检索、业务透传字段 `extra`。

## 15. 相对 simple-chat 的改动清单

- 删除：`auth` 包（密码注册登录）、`call` 包、`moment` 包、好友二维码接口、媒体视频类型与 JCodec 校验、LiveKit 依赖与容器、auth-starter 依赖及 `app.auth.*` 配置。
- 改造：`im_user` 去掉认证字段并增加 `externalUserId`、`avatarUrl`；新增 Token 组件（签发/刷新/轮换/主动断连）、`/internal` 接口及独立内网端口、Webhook 与 `im_event_outbox`；配置前缀统一改为 `im.*`；WS 事件移除 `call.*` 并补充 `friend.changed`/`group.changed`；`im_media_file` 新增 `conversation_id`；用户搜索由 username/phone 改为昵称前缀或完整 externalUserId 精确匹配。
- 新增（simple-chat 现状没有）：群成员管理（拉人/踢人/退群/群主转让/解散）与群资料修改、解除好友、`GET /api/users/me`、`friend.changed`/`group.changed` 推送、Token 刷新/登出接口、按用户频率限制、语音时长客户端上报与媒体下载判权、Webhook outbox 多实例领取与清理、死实例消费组清理。
- 修正：`im_conversation_member.join_seq` 入群时写当前 `last_seq`（simple-chat 固定写 0）；系统消息保留 `type=4`，客户端发送拒绝；`POST /api/conversations/single` 取代有副作用的 `GET /api/conversations/single`，删除未实现的全局 `GET /api/sync`，改为按会话 `afterSeq` 增量同步。
- 保留并改名：Docker Compose（`app`/`obs` profile、生产覆盖文件）、Nginx 双协议转发、Prometheus/Grafana/Alertmanager/redis_exporter、`deploy/perf/` 压测脚本与 `capacity-baseline.md` 方法。指标前缀 `simplechat_` → `im_`，告警名 `SimpleChat*` → `Im*`，抓取 job 名改为 `im-server`；去掉 LiveKit 抓取目标、LiveKit 看板、通话相关指标与告警；压测 HTTP 接口由 `/api/auth/me` 改为 `/api/users/me` 等现有接口。
- 拆分：Android 端把模型、网络、WS、媒体压缩上传与 Token 刷新拆入 `im-android-sdk` 模块，`im-demo-android` 只保留界面与示例。
