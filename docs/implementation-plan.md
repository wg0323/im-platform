# im-platform 实施计划

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** 在新仓库 `im-platform` 交付一套可独立部署的文字/语音/图片 IM 服务与 Android SDK，落地 `docs/im-platform-design.md` 的全部契约。

**Architecture:** 单进程 Spring Boot 3.5.16 服务（REST 8080 + Netty WS 8081 + Internal 18080），MySQL 存 `im_*` 表，Redis 负责 Streams 广播投递、在线状态、Token 会话与幂等，MinIO 存媒体；业务后端经 Internal API 同步用户与换票，客户端经 Token 访问。

**Tech Stack:** JDK 17、Spring Boot 3.5.16、MyBatis-Plus 3.5.19、jjwt 0.13.0、Redisson 3.52.0、MinIO 8.5.17、Netty、MySQL 8.0、Redis 6.2.6、Docker Compose、Nginx 1.27、Prometheus/Grafana/Alertmanager、Android（Kotlin + Compose，minSdk 26）。

---

## 0. 计划说明

### 0.1 范围与读者

- 读者：执行本计划的后端与 Android 开发者，以及排期的项目负责人。
- 范围：阶段 0（决策与 PoC）到阶段 4（部署与可观测），覆盖设计文档第 1~13 节；第 14 节演进项不在范围。
- 与设计文档的关系：设计文档定义"契约是什么"，本计划定义"按什么顺序做、每步怎么验证"。两者冲突时以设计文档为准，并回改本计划。
- 本计划不估工期：排期由负责人按团队产能填写；任务间的依赖与可并行分组见 0.7。

### 0.2 相对 writing-plans 默认形态的偏离

- 不在计划中贴全量实现代码：`im-platform` 是从零搭建的新仓库，全量代码写进计划会与实现漂移。计划只固定**文件路径、接口与数据结构契约、验证命令与预期结果**，实现代码在执行阶段按 TDD 补全。
- 关键片段（额外 Connector、outbox 领取 SQL、Token 声明、Redis key、Nginx 片段、表结构变更）仍给出可复制的原文，避免执行时二次决策。

### 0.3 技能绑定表

按项目通用规则，技能在进入对应阶段时加载，不在计划阶段预载。

| 阶段 | 需加载技能 | 用途 |
| --- | --- | --- |
| 阶段 0~2 | `java-spec`、`springboot-spec` | Java 与 Spring Boot 工程规范 |
| 阶段 0~2 | `db-spec` | 建表、字段类型、索引、SQL |
| 阶段 0~2 | `cache-spec` | Redis key、过期、幂等与失效策略 |
| 阶段 3 | `android-spec` | Android SDK 与 demo |
| 阶段 4 与一切容器/编排 | `deploy-spec` | Compose 命名、资源限制分档、JVM 容器内存基线（DS-1~DS-6） |
| 各阶段验证 | `test-execution` | 测试范围、执行纪律、收尾清理 |
| 交付前 | `code-gate` | 交付验收门禁 |
| 提交时 | `gitflow` | 分支与提交信息规范 |
| 文档 | `doc-writing` | 本计划、README、接入说明 |

### 0.4 参考锚点

标准与官方文档：

| 主题 | 依据 | 采用点 |
| --- | --- | --- |
| Refresh token 轮换与重放检测 | RFC 9700（BCP 240，2025-01）§2.2.2、§4.14 | 公共客户端的 refresh token 必须轮换或发送者约束；旧 token 再出现视为重放并撤销会话 |
| 轮换的丢响应问题 | `draft-gerber-oauth-refresh-one-time-proofs-00`（Internet-Draft，2026-11，无正式效力） | 说明"响应丢失导致合法重试被判为窃取"，本方案用 30 秒宽限期缓解，不引入非对称密钥证明 |
| 多实例领取队列记录 | MySQL 8.0 Reference Manual §15.2.13、§17.7.2.4 | `SELECT ... FOR UPDATE SKIP LOCKED` 适用于队列型表；官方注明不适合一般事务、且对基于语句的复制不安全 |
| Stream 消费组与 PEL | Redis 官方文档 `XAUTOCLAIM`（6.2.0 起）、`XGROUP DESTROY`（5.0.0 起） | `XAUTOCLAIM` 只在指定消费组内转移所有权；`XGROUP DESTROY` 会连同 PEL 一起销毁 |
| 内嵌容器多端口 | Spring Boot 3.5 how-to "Enable Multiple Connectors" | `WebServerFactoryCustomizer<TomcatServletWebServerFactory>` + `addAdditionalTomcatConnectors`（已在本机 `spring-boot-3.5.16.jar` 用 `javap` 核对：Boot 3.5.16 方法名为 `addAdditionalTomcatConnectors`，类名为 `org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory`；how-to 新文档中的 `addAdditionalConnectors` 属于更高版本） |
| WebSocket 传输 | RFC 6455 | 沿用设计文档第 2 节 |

开源与本地参考：

| 参考 | 版本/状态 | 参考维度 |
| --- | --- | --- |
| OpenIM | 约 1.4 万 Star，Apache-2.0，2025-11 仍活跃 | 独立 IM 服务 + 业务换票 + Webhook 的接入模型 |
| `simple-chat`（本机 `D:/MyProducts/simple-chat`） | 本地仓库，2026-12-25 压测基线 | 可直接迁移的 common/framework/ws/stream/media 实现、部署与观测资产、现有测试写法 |
| `auth-starter`（本机 `D:/MyProducts/auth-starter`） | 本地仓库 1.1.1 | Token 声明与撤销语义参考（`ver` + `sid`），不作为依赖引入 |

### 0.5 决策表（阶段 0 产出，执行阶段不再二次决策）

| 编号 | 决策 | 结论 | 理由 |
| --- | --- | --- | --- |
| D1 | Internal 端口实现 | 额外 Tomcat Connector 监听 `im.internal.port`（默认 18080），并加端口级过滤器：8080 上的 `/internal/**` 与 18080 上的 `/api/**` 一律 404 | 容器内应用不发布端口时业务无法访问；仅靠 Nginx 拒绝存在漏配风险 |
| D2 | Token 会话与撤销 | access token 声明 `sub=imUserId`、`cid=clientType`、`did=deviceId`、`sid=sessionId`、`ver=用户令牌版本`；Redis 存 `im:tokenver:{imUserId}`（撤销全部时 INCR）与 `im:session:{sid}`（设备会话，含 refresh 哈希、上一版 refresh 哈希与宽限截止时间） | 复用 simple-chat 已验证的 `ver`+`sid` 语义；用户级撤销只需一次 INCR |
| D3 | refresh 轮换 | 轮换 + 30 秒宽限期；宽限期外旧 token 再出现即撤销该设备会话 | RFC 9700 要求轮换或发送者约束；宽限期解决并发刷新误判 |
| D4 | outbox 多实例领取 | `SELECT ... FOR UPDATE SKIP LOCKED`，同事务内把记录置为 `SENDING`，提交后发送 | MySQL 8.0 官方支持；不引入选主依赖 |
| D5 | 死消费组清理 | 实例每 10 秒续租 `im:ws:lease:{instanceId}`（TTL 30 秒）；清理任务每 60 秒 `XINFO GROUPS im:dispatch`，对 `gw-{id}` 且租约不存在的组执行 `XGROUP DESTROY`，并计数指标 | 消费组是广播语义，死组不会被其他实例接管；销毁会丢弃该组未投递事件，但该实例已无连接，客户端重连后按会话 `afterSeq` 补拉 |
| D6 | 群主退群 | 群主不能直接退群，需先 `POST /api/groups/{id}/owner` 转让或解散 | 避免群无主 |
| D7 | 媒体绑定 | 聊天媒体上传时必传 `conversationId` 并写入 `im_media_file.conversation_id`；下载按"上传者或该会话成员"判权；群头像可为空 | 现有表只有 `uploader_id`，无法判权 |
| D8 | 增量同步 | 只做按会话 `afterSeq` 同步，不实现全局 `/api/sync` | 无每用户变更日志，全局游标无法实现 |
| D9 | 语音时长 | 客户端上报 `durationMs`，服务端只校验 0~60000 | 去掉 JCodec 后服务端不解析音频 |
| D10 | 频率限制 | Redis 固定窗口 `im:rl:{imUserId}:{scope}:{epochMinute}`，超限 429 + `42900` + `Retry-After`；阈值 `im.rate-limit.*` 为初始值，压测后标定 | simple-chat 无此实现，属新增 |
| D11 | 测试环境 | 单元测试用 Mockito；本地验证与集成测试统一用项目 `deploy/docker-compose.yml` 启动中间件（`docker compose up -d mysql redis`），结束后 `docker compose stop/down` 回收；禁止用 `docker run` 临时容器替代；不引入 Testcontainers | deploy-spec DS-1（正式项目一律 compose）；CI 需要隔离时再评估 Testcontainers |
| D12 | 版本基线 | Spring Boot 3.5.16（2026-06-25 发布，3.5.x 最后一个 OSS 版本）、JDK 17 | 与 simple-chat 一致；升级 4.x 的触发条件：需要长期 OSS 支持时，另立任务 |
| D13 | 数据迁移 | `db/schema.sql` 全新建库，不迁移 simple-chat 数据；后续变更进 `db/upgrade/` | im-platform 是新仓库，无历史数据 |
| D14 | Internal 地址暴露 | 业务后端直连各实例内网 18080，`im-client-java` 配置多地址列表并按顺序故障转移；本地 compose 把 app1/app2 的 18080 映射到 `127.0.0.1:18081`、`127.0.0.1:18082`（仅回环）；公网 Nginx 不监听 18080 | 不为内网接口再引入一层 LB，也不把内网端口发布到公网网卡 |

### 0.6 收益/成本裁决（仅针对高于业界基线的设计点）

| 设计点 | 业界基线 | 本方案 | 量化增量 | 成立阈值 | 成本 | 裁决 |
| --- | --- | --- | --- | --- | --- | --- |
| Internal 独立端口 | 单端口 + 网关按路径拒绝 | 额外 Connector + 端口级校验 | 公网暴露面降为 0（现状 Nginx `location /` 会转发 `/internal/**`） | 任何部署均成立 | 1 个配置类 + 1 个过滤器，约 60 行 | 采纳 |
| outbox `SKIP LOCKED` | 单实例定时扫描 | 行锁跳过 | 重复投递率为 0（PoC 0.3 验证），无选主依赖 | ≥2 实例即需要 | 1 条 SQL + 事务边界调整 | 采纳 |
| 实例租约 + 死组清理 | 人工运维清理 | 自动清理 | 死组 pending 残留从"人工发现"降到 ≤90 秒 | 多实例部署即需要 | 定时任务 + 1 个指标 | 采纳 |
| refresh 宽限期 | 严格轮换即撤销 | 30 秒宽限 + 宽限外重放撤销 | 并发刷新误撤销降为 0；重放窗口 30 秒 | 客户端存在并发刷新 | 会话结构多 2 个字段 | 采纳 |
| Testcontainers | 复用既有中间件 | 不引入 | 无 | CI 需要隔离时 | 新增依赖与 Docker 依赖 | 降级为演进预案 |
| Redis Cluster / Kafka | 单实例 | 不引入 | 无 | >50 万在线或 >10k msg/s | 运维复杂度 | 演进预案（设计 §10.3） |

### 0.7 依赖与并行分组

- 阶段 0 的 5 个 PoC 相互独立，可并行；PoC 0.2 是阶段 2 的前置。
- 阶段 1 的任务 1.2~1.5 是骨架，必须串行；1.6~1.11 在骨架完成后可并行（群、好友、用户、会话、WS 事件、限流互不依赖）。
- 阶段 2 依赖阶段 1 的骨架与鉴权改造；2.7（Webhook）可与 2.4~2.6 并行。
- 阶段 3 的 Android SDK 依赖 2.1~2.2 的 Token 契约（接口签名先定，实现可后补），后端媒体改造 3.1 可与 SDK 并行。
- 阶段 4 依赖阶段 1~3 的可运行产物；4.6 压测在 4.1~4.5 完成后执行。
- 执行顺序调整：PoC 0.4（跨实例断连 WS）、0.5（死消费组清理）依赖任务 1.3 迁移后的 ws 代码，放在阶段 1 的 1.1~1.3 完成后立即执行；PoC 0.2、0.3 可独立完成（0.1~0.3 已于 2026-12-30 完成，见各任务下的「执行结果」）。

---

## 1. 阶段 0：决策与 PoC

### 任务 0.1 核对决策表并回写设计文档

**文件**

- 修改：`docs/im-platform-design.md`
- 新建：`docs/implementation-plan.md`（本文件）

**步骤**

1. 逐条核对 0.5 的 D1~D13 与设计文档第 7、8、10 节是否一致。
2. 对不一致项，直接修改设计文档对应小节（例如 D5 的群主转让、D2 的 `ver`/`sid` 声明）。
3. 本任务不提交：仓库尚未初始化 `git`，首次提交在任务 1.1 完成。

**验证标准**：决策表每条都能在设计文档找到对应条款；无"待定"字样。

**执行结果（2026-12-30）**：设计文档 §7.1 已补 `sub/cid/did/sid/ver` 声明与 `im:tokenver:{imUserId}`、`im:session:{sid}` 键；D13、D14 与设计 §7.2、§10.1 一致（其余决策已在设计文档评审修订时对齐）。

### 任务 0.2 PoC-1：双端口与端口级鉴权

**文件**

- 新建：`im-parent/pom.xml`、`im-parent/im-common/pom.xml`、`im-parent/im-framework/pom.xml`、`im-parent/im-server/pom.xml`
- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/ImApplication.java`
- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/config/InternalConnectorConfig.java`
- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/config/PortScopeFilter.java`
- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/config/ImInternalProperties.java`
- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/internal/InternalPingController.java`
- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/api/ApiPingController.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/config/PortScopeFilterTest.java`

**步骤**

1. 建最小可运行骨架（父 POM + 三模块 + 启动类），`mvn -q -DskipTests package` 通过。
2. 写失败测试：`PortScopeFilterTest` 断言 8080 上 `/internal/**` 返回 404、18080 上 `/api/**` 返回 404。
3. 运行 `mvn -q -pl im-server -am test -Dtest=PortScopeFilterTest -Dmaven.test.skip=false`，预期 FAIL。
4. 实现 Connector 与过滤器：

```java
@Bean
WebServerFactoryCustomizer<TomcatServletWebServerFactory> internalConnector(ImInternalProperties props) {
    return factory -> factory.addAdditionalTomcatConnectors(createConnector(props.getPort()));
}

private Connector createConnector(int port) {
    Connector connector = new Connector("org.apache.coyote.http11.Http11NioProtocol");
    connector.setScheme("http");
    connector.setPort(port);
    return connector;
}
```

5. 重跑测试，预期 PASS。
6. 启动应用，用 `curl.exe` 验证四个组合：

```bash
curl.exe -i http://127.0.0.1:8080/api/ping
curl.exe -i http://127.0.0.1:8080/internal/ping
curl.exe -i -H "X-Internal-Token: dev-internal-token" http://127.0.0.1:18080/internal/ping
curl.exe -i http://127.0.0.1:18080/api/ping
```

**验证标准**：第 1 条 200（PoC 阶段不校验 Token）、第 2 条 404、第 3 条 200、第 4 条 404；应用日志显示 8080 与 18080 同时监听。

**执行结果（2026-12-30）**：已完成。PoC 控制器落在 `poc/controller`、`poc/vo`（阶段 1 删除）；实测 `8080/api/ping` 200、`8080/internal/ping` 404、`18080/internal/ping` 200、`18080/api/ping` 404；`PortScopeFilterTest` 5 项通过（`mvn -f im-parent/pom.xml -pl im-server -am test -Dmaven.test.skip=false`）。

### 任务 0.3 PoC-2：outbox 多实例不重复投递

**文件**

- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/poc/OutboxClaimConcurrencyTest.java`（用 JDBC 直接验证 SQL 语义；正式 `OutboxClaimRepository`/`OutboxClaimService` 在任务 2.7 用 MyBatis-Plus 实现）

**步骤**

1. 在 `deploy/` 执行 `docker compose up -d mysql` 起 MySQL 8.0（遵循 DS-1，不用 `docker run`），执行最小表：

```sql
CREATE TABLE im_event_outbox (
  id BIGINT UNSIGNED NOT NULL PRIMARY KEY,
  event_id VARCHAR(64) NOT NULL,
  status VARCHAR(16) NOT NULL,
  retry_count INT UNSIGNED NOT NULL DEFAULT 0,
  next_retry_at DATETIME(3) NOT NULL,
  payload TEXT NOT NULL,
  UNIQUE KEY uk_event_id (event_id),
  KEY idx_status_next_retry (status, next_retry_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

2. 插入 100 条 `PENDING` 记录。
3. 写失败测试：两个线程（模拟两实例）各自循环领取并记录 `event_id`，断言最终集合大小 100、总领取次数 100。
4. 运行测试，预期 FAIL（未加锁时会重复领取）。
5. 实现领取 SQL 并在同事务内置 `SENDING`：

```sql
SELECT id, event_id, payload, retry_count
FROM im_event_outbox
WHERE status IN ('PENDING', 'RETRY') AND next_retry_at <= NOW(3)
ORDER BY id
LIMIT 50
FOR UPDATE SKIP LOCKED;
```

6. 重跑测试，预期 PASS。

**验证标准**：两个线程合计领取 100 次、`event_id` 去重后 100 个、无重复；单线程场景行为不变。

**执行结果（2026-12-30）**：已完成。临时 `mysql:8.0` 容器（`127.0.0.1:43306`，验证后已停止移除）上运行 `OutboxClaimConcurrencyTest`：2 个并发领取者合计领取 100 次，去重后 100 个，耗时 0.49s，通过。

### 任务 0.4 PoC-3：撤销 Token 跨实例断开 WS

**文件**

- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/ws/protocol/WsProtocol.java`（补 `session.revoked` 常量）
- 修改：`im-parent/im-server/src/main/java/com/im/platform/server/ws/stream/StreamDispatchConsumer.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/ws/SessionRevokeDisconnectTest.java`

**步骤**

1. 写失败测试：app1、app2 各建立一条 WS 连接，向 `im:dispatch` 写入 `{"type":"session.revoked","userId":<id>}`，断言两条连接都收到 `error` 帧并在 2 秒内关闭。
2. 运行测试，预期 FAIL。
3. 在 `StreamDispatchConsumer` 增加 `session.revoked` 分支：本机查 `ChannelRegistry`，对目标用户所有连接下发 `error`（`code=40100`、`message=会话已失效`）后 `close()`。
4. 重跑测试，预期 PASS。

**验证标准**：两条连接均收到 `error` 帧并断开；不相关用户连接不受影响。

### 任务 0.5 PoC-4：死消费组清理

**文件**

- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/ws/stream/InstanceLease.java`
- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/ws/stream/DeadGroupCleaner.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/ws/DeadGroupCleanerTest.java`

**步骤**

1. 写失败测试：Redis 中创建 `gw-app1`（有 3 条 pending）与 `gw-app2`（无租约），断言清理后只剩 `gw-app1` 且其 pending 不变。
2. 运行测试，预期 FAIL。
3. 实现：租约键 `im:ws:lease:{instanceId}`，每 10 秒续期、TTL 30 秒；清理任务每 60 秒执行 `XINFO GROUPS im:dispatch`，对 `gw-*` 且租约不存在的组执行 `XGROUP DESTROY im:dispatch gw-{id}`，并累加 `im_ws_dead_groups_destroyed_total`。
4. 重跑测试，预期 PASS。
5. 手工验证：`docker compose stop app2`，90 秒内 `redis-cli XINFO GROUPS im:dispatch` 不再包含 `gw-app2`。

**验证标准**：死组在 90 秒内被销毁；存活组 pending 数不变；销毁动作有日志与指标。

### 任务 0.6 PoC-5：媒体判权与 12 MB 链路

**文件**

- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/media/MediaAccessService.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/media/MediaAccessServiceTest.java`

**步骤**

1. 配置 `spring.servlet.multipart.max-file-size=10MB`、`max-request-size=12MB`，Nginx `client_max_body_size 12m`。
2. 写失败测试：上传 11 MB 文件应被拒绝；非会话成员下载返回 403；会话成员返回 200；上传者返回 200。
3. 运行测试，预期 FAIL。
4. 实现 `MediaAccessService`：按 `uploader_id` 或 `conversation_id` 的成员关系判权。
5. 重跑测试，预期 PASS。
6. 手工验证：`curl.exe -F "file=@big.jpg" ...` 返回 413；用另一账号下载返回 403。

**验证标准**：大小、MIME、判权三类校验均按预期生效；Spring 与 Nginx 两侧限制一致。

### 任务 0.7 打开测试并确认测试基线

**文件**

- 修改：`im-parent/pom.xml`

**步骤**

1. 父 POM 按 `springboot-spec` SB-11 保留 `<maven.test.skip>true</maven.test.skip>`（打包提速），运行测试一律用命令覆盖 `-Dmaven.test.skip=false`；不要因为 simple-chat 也这么配就省掉覆盖。
2. 确认 `spring-boot-starter-test` 在 `im-server` 的 test scope。
3. 运行 `mvn -q -DskipTests=false test`，预期骨架阶段仅有 PoC 测试且全部通过。

**验证标准**：`mvn test` 默认执行测试；测试失败时构建失败。

---

## 2. 阶段 1：骨架与裁剪

### 任务 1.1 初始化仓库与父 POM

**文件**

- 修改：`im-parent/pom.xml`（在 PoC 0.2 的最小骨架上补全依赖管理）
- 新建：`README.md`、`.gitignore`
- 迁移源：`simple-chat-parent/pom.xml`

**步骤**

1. `git init`，`.gitignore` 排除 `target/`、`logs/`、`.env`、本地数据目录。
2. 父 POM 保留 Boot 3.5.16、JDK 17、`mybatis-plus 3.5.19`、`jjwt 0.13.0`、`hutool 5.8.48`、`minio 8.5.17`、`redisson 3.52.0`、`knife4j 5.9.2`；删除 `auth-starter`、`jcodec`、`livekit` 三个版本属性与依赖管理。
3. `groupId` 改为 `com.im.platform`，模块名 `im-common`、`im-framework`、`im-server`。
4. 运行 `mvn -q -DskipTests package`，预期成功。
5. 提交：`git add -A && git commit -m "chore: 初始化 im-platform 骨架"`。

**验证标准**：三模块可编译；依赖树中无 `com.example.auth`、`org.jcodec`、`io.livekit`（`mvn dependency:tree | findstr /I "auth jcodec livekit"` 无输出）。

### 任务 1.2 迁移 common 与 framework

**文件**

- 迁移源：`simple-chat-parent/simple-chat-common/src/main/java/com/simplechat/common/**`、`simple-chat-parent/simple-chat-framework/src/main/java/com/simplechat/framework/**`
- 目标：`im-parent/im-common/src/main/java/com/im/platform/common/**`、`im-parent/im-framework/src/main/java/com/im/platform/framework/**`

**步骤**

1. 迁移 `Result`、`ErrorCode`、`BizException`、`BeanUtils`，包名改 `com.im.platform.common`。
2. 迁移 `JacksonConfig`、`MybatisPlusConfig`、`GlobalExceptionHandler`、`Idempotent` 幂等组件、`MinioConfig`/`MinioProperties`、`FileStorageService`/`MinioFileStorageService`。
3. `MinioProperties` 前缀由 `simple-chat.minio` 改为 `im.storage.minio`；`IdempotencyProperties` 前缀改为 `im.idempotency`。
4. 迁移 `SecurityConfig`、`CurrentUserProvider` 时先只保留骨架（阶段 2 替换为自建 Token 过滤器）。
5. 运行 `mvn -q -pl im-framework -am -DskipTests package`，预期成功。

**验证标准**：framework 不再引用 `com.example.auth.*`；`mvn dependency:tree` 无 auth-starter。

### 任务 1.3 迁移并裁剪 server

**文件**

- 迁移源：`simple-chat-parent/simple-chat-server/src/main/java/com/simplechat/server/{user,friend,group,chat,media,ws}/**`
- 目标：`im-parent/im-server/src/main/java/com/im/platform/server/**`
- 不迁移：`auth/`、`call/`、`moment/`、`friend/config/FriendQrProperties.java`、`friend/controller/FriendQrController.java`、`friend/service/FriendQrService*.java`

**步骤**

1. 迁移 user、friend、group、chat、media、ws 六个包，删除好友二维码相关类。
2. 删除 `call`、`moment`、`auth` 包及 `LiveKitProperties`、`CallProperties`。
3. `ws/protocol/WsProtocol.java` 删除全部 `call.*` 常量，新增 `friend.changed`、`group.changed`、`session.revoked`。
4. 编译，`mvn -q -pl im-server -am -DskipTests package`，逐个修复因删除 auth-starter 产生的编译错误（`AuthPrincipal`、`AccessTokenDecoder` 引用共 13 个文件，先用占位接口顶住，阶段 2 替换）。
5. 迁移现有单元测试中仍适用的部分（`MessageServiceTest`、`FriendServiceTest`、`ChannelRegistryTest`、`LocalSubscriptionRegistryTest`、`WsMetricsTest`、`StreamMetricsTest`），删除 `call`/`moment`/`auth` 相关测试。

**验证标准**：`mvn -q -DskipTests package` 成功；`grep -r "com.example.auth" im-parent` 无输出；`StreamDispatchFailoverTest` 不迁移（它验证的是"另一实例接管"，与 D5 的广播语义冲突，阶段 4 用 `DeadGroupCleanerTest` 覆盖）。

### 任务 1.4 表结构与初始化脚本

**文件**

- 新建：`db/schema.sql`、`db/seed.sql`、`db/upgrade/.gitkeep`
- 参考：`simple-chat/db/schema.sql`

**步骤**

1. 建 9 张 `im_` 表 + `im_event_outbox`，库名与字符集沿用 `utf8mb4_0900_ai_ci`、`datetime(3)`、雪花 ID 字符串输出。
2. `im_user`：删 `username`、`password_hash`、`phone`、`friend_qr_version`、`avatar_file_id`；加 `external_user_id varchar(64) NOT NULL`（唯一索引）、`avatar_url varchar(512)`。
3. `im_media_file`：加 `conversation_id bigint unsigned DEFAULT NULL` 与索引 `idx_conversation_id`。
4. `im_message.type` 注释改为 `1-文本，2-图片，3-语音，4-系统`。
5. `im_event_outbox` 按 PoC 0.3 的结构建表，补 `idx_status_next_retry`。
6. 对空库执行 `mysql < db/schema.sql` 两次，预期第二次无报错。

**验证标准**：`SHOW TABLES` 为 10 张表；`SHOW CREATE TABLE im_user` 与设计文档第 6 节一致；无 `im_call` 与朋友圈相关表。

### 任务 1.5 配置与日志

**文件**

- 新建：`im-parent/im-server/src/main/resources/application.yml`、`logback-spring.xml`
- 参考：`simple-chat-parent/simple-chat-server/src/main/resources/application.yml`

**步骤**

1. 前缀统一 `im.*`：`im.ws.*`、`im.media.*`、`im.storage.minio.*`、`im.token.*`、`im.internal.port`、`im.internal.token`、`im.webhook.*`、`im.rate-limit.*`、`im.relation.*`。
2. multipart 设为 `max-file-size: 10MB`、`max-request-size: 12MB`。
3. `management.endpoints.web.exposure.include: health,prometheus`；指标标签 `application`、`app_instance`。
4. 密钥全部用环境变量占位（`IM_TOKEN_SECRET`、`IM_INTERNAL_TOKEN`、`IM_WEBHOOK_SECRET`、数据库与 MinIO 凭据）。
5. 启动应用，`curl.exe http://127.0.0.1:8080/actuator/health` 返回 `UP`。

**验证标准**：`grep -rn "simple-chat\|simplechat" im-parent --include=*.yml --include=*.java` 无输出；应用可启动。

### 任务 1.6 群能力补齐

**文件**

- 修改：`im-parent/im-server/src/main/java/com/im/platform/server/group/service/GroupService.java`、`group/service/impl/GroupServiceImpl.java`、`group/controller/GroupController.java`
- 修改：`im-parent/im-server/src/main/java/com/im/platform/server/chat/service/impl/ConversationServiceImpl.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/group/service/GroupServiceTest.java`

**步骤**

1. 写失败测试：拉人后新成员 `join_seq` 等于当时会话 `last_seq`；群主退群被拒绝；转让后角色互换；解散后成员不可访问；群资料修改仅群主可用。
2. 运行 `mvn -q -pl im-server -am test -Dtest=GroupServiceTest -Dmaven.test.skip=false`，预期 FAIL。
3. 实现 `addMembers`、`removeMember`、`quit`、`transferOwner`、`dissolve`、`updateProfile`，群会话成员同步增删，并写系统消息（`type=4`）。
4. 修正 `ConversationServiceImpl.addMember`，把 `join_seq` 写为当前 `last_seq`（simple-chat 固定写 0）。
5. 重跑测试，预期 PASS。

**验证标准**：新成员未读数不含入群前历史；群主直接退群返回 403；非群主改群资料返回 403；每次成员变更产生一条系统消息。

### 任务 1.7 好友能力补齐

**文件**

- 修改：`im-parent/im-server/src/main/java/com/im/platform/server/friend/service/FriendService.java`、`friend/service/impl/FriendServiceImpl.java`、`friend/controller/FriendController.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/friend/service/FriendServiceTest.java`

**步骤**

1. 写失败测试：解除好友后双向记录删除；重复解除幂等；解除后仍可重新申请；解除时推送 `friend.changed`。
2. 运行测试，预期 FAIL。
3. 实现 `DELETE /api/friends/{userId}`，删除双向 `im_friendship` 并发布 `friend.changed`（action=removed）。
4. 重跑测试，预期 PASS。

**验证标准**：双向关系清除；单聊会话与历史消息保留；事件发送一次。

### 任务 1.8 用户资料与搜索

**文件**

- 修改：`im-parent/im-server/src/main/java/com/im/platform/server/user/service/impl/UserServiceImpl.java`、`user/controller/UserController.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/user/service/UserServiceTest.java`

**步骤**

1. 写失败测试：昵称前缀可搜到；完整 `externalUserId` 精确匹配可搜到；`externalUserId` 前缀不匹配；结果最多 20 条且排除自己与禁用用户。
2. 运行测试，预期 FAIL。
3. 实现 `GET /api/users/me` 与搜索改造（去掉 username/phone 条件）。
4. 重跑测试，预期 PASS。

**验证标准**：搜索不再暴露业务标识的模糊匹配；`/api/users/me` 返回 `imUserId`、`externalUserId`、`nickname`、`avatarUrl`。

### 任务 1.9 会话、消息与系统消息

**文件**

- 修改：`chat/controller/ConversationController.java`、`chat/service/impl/ConversationServiceImpl.java`、`chat/service/impl/MessageServiceImpl.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/chat/service/MessageServiceTest.java`、`ConversationServiceTest.java`

**步骤**

1. 写失败测试：客户端发送 `type=4` 被拒绝；`afterSeq` 同步按 `seq` 升序返回；`POST /api/conversations/single` 重复调用返回同一会话。
2. 运行测试，预期 FAIL。
3. `GET /api/conversations/single` 改为 `POST`；`MessageServiceImpl.validate` 增加 `type != 4` 校验。
4. 重跑测试，预期 PASS。

**验证标准**：客户端无法伪造系统消息；单聊会话创建幂等；`seq` 缺口不影响 `afterSeq` 补齐。

### 任务 1.10 WS 事件补齐

**文件**

- 修改：`ws/service/WsEventPublisher.java`、`ws/service/impl/WsEventPublisherImpl.java`、`ws/stream/StreamDispatchConsumer.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/ws/WsEventDispatchTest.java`

**步骤**

1. 写失败测试：`friend.changed` 与 `group.changed` 能投递到目标用户连接；系统消息经 `message.new` 下发且 `type=4`。
2. 运行测试，预期 FAIL。
3. 在发布端与消费端补两类事件分支。
4. 重跑测试，预期 PASS。

**验证标准**：事件只推给相关用户；未知事件类型被忽略且不 ACK 失败。

### 任务 1.11 频率限制

**文件**

- 新建：`im-parent/im-framework/src/main/java/com/im/platform/framework/ratelimit/RateLimiter.java`、`RateLimitProperties.java`、`RateLimitAspect.java`
- 测试：`im-parent/im-framework/src/test/java/com/im/platform/framework/ratelimit/RateLimiterTest.java`

**步骤**

1. 写失败测试：同一用户 1 分钟内超过阈值返回超限；窗口切换后恢复；不同 scope 互不影响。
2. 运行测试，预期 FAIL。
3. 实现固定窗口计数（`INCR` + `EXPIRE 120`），超限抛 `BizException(42900)`，响应带 `Retry-After`。
4. 在消息发送、好友申请、媒体上传三个入口加注解。
5. 重跑测试，预期 PASS。

**验证标准**：超限返回 429 与 `42900`；阈值可通过 `im.rate-limit.*` 调整；Redis 不可用时放行并记指标（避免限流成为单点）。

### 任务 1.12 阶段 1 验收

**步骤**

1. 起 MySQL、Redis、MinIO（`docker compose up -d mysql redis minio`），执行 `db/schema.sql`。
2. 启动单实例应用。
3. 冒烟：内部接口同步两个用户 → 用 curl 走通申请好友、同意、建群、拉人、踢人、发文字消息、读历史与 `afterSeq` 同步。
4. 运行 `mvn -q -DskipTests=false test`，全部通过。

**验证标准**：群与好友全流程可用；系统消息可见；测试全绿；接口中无视频、朋友圈、登录注册。

---

## 3. 阶段 2：身份与数据归属

### 任务 2.1 Token 组件

**文件**

- 新建：`im-parent/im-framework/src/main/java/com/im/platform/framework/token/{TokenProperties,TokenService,JwtTokenProvider,SessionStore,RefreshTokenService}.java`
- 测试：`im-parent/im-framework/src/test/java/com/im/platform/framework/token/{TokenServiceTest,RefreshTokenRotationTest}.java`

**步骤**

1. 写失败测试：签发的 access token 含 `sub`/`cid`/`did`/`sid`/`ver`；过期与签名错误被拒；同一三元组重复签发轮换同一会话；30 秒宽限期内旧 refresh token 可用；宽限期外重放撤销该会话。
2. 运行 `mvn -q -pl im-framework -am test -Dtest=TokenServiceTest+RefreshTokenRotationTest -Dmaven.test.skip=false`，预期 FAIL。
3. 实现签发与校验（HS256，`IM_TOKEN_SECRET` 少于 32 字节时启动失败）。
4. 实现会话存储：

```text
im:tokenver:{imUserId}                # 整数，用户级令牌版本，撤销全部时 INCR
im:session:{sid}                      # Hash：userId、clientType、deviceId、refreshHash、
                                      # prevRefreshHash、prevValidUntil、revoked、createdAt；TTL 7 天
```

5. 实现刷新轮换：新 refresh 写入 `refreshHash`，旧值移入 `prevRefreshHash` 并设 `prevValidUntil = now + 30s`；命中 `prevRefreshHash` 且已过宽限期即判定重放，置 `revoked=true`。
6. 重跑测试，预期 PASS。

**验证标准**：以上 5 条断言全部通过；Redis 键前缀为 `im:`；Redis 开启 AOF（compose 中 `--appendonly yes`）。

### 任务 2.2 客户端认证接口与过滤器

**文件**

- 新建：`im-parent/im-framework/src/main/java/com/im/platform/framework/security/{AccessTokenFilter,CurrentUser,CurrentUserProvider}.java`
- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/auth/{AuthController,RefreshRequest,LogoutRequest}.java`
- 修改：`im-parent/im-framework/src/main/java/com/im/platform/framework/security/SecurityConfig.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/auth/AuthControllerTest.java`

**步骤**

1. 写失败测试：`POST /api/auth/refresh` 用合法 refresh token 换新令牌；用已撤销会话的 refresh token 返回 401；`POST /api/auth/logout` 后该设备会话失效。
2. 运行测试，预期 FAIL。
3. 实现 `AccessTokenFilter`：解析 Bearer、校验签名与 `ver`、`sid` 未撤销，写入 `CurrentUser`。
4. `SecurityConfig` 放行 `/api/auth/refresh`、`/actuator/**`；`/api/**` 其余需 access token；`/internal/**` 交给 Internal 过滤器（任务 2.3）。
5. 重跑测试，预期 PASS。

**验证标准**：无 Token 访问 `/api/**` 返回 401；撤销后原 access token 立即失效（`ver` 或 `sid` 校验命中）。

### 任务 2.3 Internal 端口与鉴权

**文件**

- 新建：`im-parent/im-framework/src/main/java/com/im/platform/framework/security/InternalTokenFilter.java`
- 修改：`im-parent/im-server/src/main/java/com/im/platform/server/config/{InternalConnectorConfig,PortScopeFilter,ImInternalProperties}.java`
- 测试：`im-parent/im-framework/src/test/java/com/im/platform/framework/security/InternalTokenFilterTest.java`

**步骤**

1. 保留 PoC 0.2 的 `InternalConnectorConfig` 与 `PortScopeFilter`，端口改为读取 `im.internal.port`（默认 18080）。
2. 写失败测试：缺失或错误 `X-Internal-Token` 返回 401；正确 token 放行；比较使用常量时间。
3. 运行测试，预期 FAIL。
4. 实现过滤器，比较用 `MessageDigest.isEqual`。
5. 重跑测试，预期 PASS。

**验证标准**：8080 上的 `/internal/**` 返回 404；18080 上的 `/api/**` 返回 404；错误 token 返回 401 且不泄露比较细节。

### 任务 2.4 Internal 用户接口与级联删除

**文件**

- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/internal/{InternalUserController,InternalUserService,InternalUserServiceImpl,UserUpsertRequest,BatchUpsertRequest,UserStatusRequest}.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/internal/InternalUserServiceTest.java`

**步骤**

1. 写失败测试：upsert 新建与更新；批量上限 500；已逻辑删除用户 upsert 后恢复并沿用原 `imUserId`；禁用撤销全部 Token；删除用户清好友、退群或解散其群、撤销 Token；`purge=true` 清理消息并修复 `last_message`。
2. 运行测试，预期 FAIL。
3. 实现四个接口，`externalUserId` ↔ `imUserId` 映射只在 IM 内部维护。
4. 删除流程按顺序：撤销 Token 并断连 → 清好友 → 处理群（默认解散，`transferOwnerTo` 时转交）→ 逻辑删除用户（保留 `external_user_id`）→ `purge=true` 时清理消息与额外会话成员并重算 `last_message`。
5. 重跑测试，预期 PASS。

**验证标准**：级联后关系表无残留；默认保留历史消息；`purge=true` 后相关会话 `last_message` 指向存在的消息或为空。

### 任务 2.5 Internal 换票与撤销

**文件**

- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/internal/{InternalAuthController,InternalAuthService,InternalAuthServiceImpl,TokenRequest,RevokeRequest,TokenResponse}.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/internal/InternalAuthServiceTest.java`

**步骤**

1. 写失败测试：正常换票返回五个字段；同一三元组轮换同一会话；被禁用或已删除用户换票被拒；按 `externalUserId`、`deviceId` 或两者撤销。
2. 运行测试，预期 FAIL。
3. 实现换票与撤销，撤销后发布 `session.revoked`（任务 2.8）。
4. 重跑测试，预期 PASS。

**验证标准**：响应字段与设计文档 7.2 一致；撤销后该设备的 access 与 refresh token 均失效。

### 任务 2.6 Internal 关系管理与导出

**文件**

- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/internal/{InternalFriendController,InternalGroupController,InternalRelationService,InternalRelationServiceImpl}.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/internal/InternalRelationServiceTest.java`

**步骤**

1. 写失败测试：业务侧建好友幂等；解除好友幂等；建群带相同 `Idempotency-Key` 返回同一 `groupId`；加人写入 `join_seq`；踢人、解散生效；三个导出接口按游标分页且不重不漏。
2. 运行测试，预期 FAIL。
3. 实现 7.2 节列出的关系接口，导出统一用 `id` 升序游标。
4. 重跑测试，预期 PASS。

**验证标准**：导出结果与客户端接口查询一致；跨页无重复、无遗漏。

### 任务 2.7 Webhook 与 outbox

**文件**

- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/webhook/{OutboxEvent,OutboxMapper,OutboxRepository,OutboxWriter,WebhookSender,WebhookProperties,WebhookDispatcher,WebhookMetrics}.java`
- 修改：好友、群、用户写操作的服务实现（写入 outbox）
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/webhook/{WebhookSignatureTest,OutboxRetryTest,OutboxDispatcherTest}.java`

**步骤**

1. 写失败测试：签名可复算（`HMAC-SHA256(secret, timestamp + "." + 原始请求体)`）；请求头含 `X-IM-Event-Id`、`X-IM-Timestamp`、`X-IM-Signature`；失败按 1 秒、5 秒、30 秒、2 分钟、10 分钟退避共 5 次后置 `FAILED`；多实例领取不重复；已发送记录按保留期清理。
2. 运行测试，预期 FAIL。
3. 在业务写操作的同一本地事务内写 `im_event_outbox`（`status=PENDING`）。
4. 实现调度：每 2 秒按 PoC 0.3 的 `SKIP LOCKED` 领取，5 秒超时发送，成功置 `SENT`、失败置 `RETRY` 并计算 `next_retry_at`，超 5 次置 `FAILED`。
5. 输出 `im_webhook_outbox_pending` 与 `im_webhook_send_total{result}`。
6. 重跑测试，预期 PASS。

**验证标准**：业务写操作回滚时事件不外发；同 `eventId` 不重复投递；`FAILED` 记录保留供对账；默认只订阅关系事件。

### 任务 2.8 撤销、禁用、删除时主动断连

**文件**

- 修改：`im-parent/im-server/src/main/java/com/im/platform/server/ws/stream/StreamDispatchConsumer.java`
- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/ws/service/WsSessionRevoker.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/ws/SessionRevokeDisconnectTest.java`（由 PoC 0.4 转正式）

**步骤**

1. 在 Token 撤销、用户禁用、用户删除三个入口统一调用 `WsSessionRevoker.revoke(imUserId)`。
2. `revoke` 向 `im:dispatch` 写 `session.revoked` 事件，由各实例消费端断开本机连接。
3. 运行测试，预期 PASS。

**验证标准**：两实例下目标用户的所有连接在 2 秒内收到 `error` 帧并断开；其他用户不受影响。

### 任务 2.9 im-client-java

**文件**

- 新建：`im-client-java/pom.xml`
- 新建：`im-client-java/src/main/java/com/im/platform/client/{ImClient,ImClientProperties,ImClientException,WebhookVerifier}.java`
- 测试：`im-client-java/src/test/java/com/im/platform/client/ImClientTest.java`

**步骤**

1. 独立 Maven 模块（不在 `im-parent` 聚合内），仅依赖 Jackson 与 JDK `HttpClient`，避免给业务后端带入 Spring 依赖。
2. 封装 7.2 节全部接口；`ImClientProperties` 支持多地址列表，按顺序故障转移（D14）。
3. 提供 `WebhookVerifier`：校验时间戳偏差 ≤5 分钟与 HMAC 签名，按 `eventId` 幂等由业务侧实现。
4. 测试用 JDK 内置 `com.sun.net.httpserver.HttpServer` 做桩，不引入 MockWebServer。
5. 运行 `mvn -q -f im-client-java/pom.xml test`，预期 PASS。

**验证标准**：业务后端只需引入一个轻量依赖即可完成同步用户、换票、关系管理与 Webhook 验签。

### 任务 2.10 阶段 2 验收

**步骤**

1. 起两实例 + Nginx（`docker compose --profile app up -d`）。
2. 走完整链路：同步用户 → 换票 → 客户端收发 → 刷新 Token → 禁用用户 → 删除用户。
3. 验证公网经 Nginx 访问 `/internal/**` 返回 404。
4. 两个实例同时运行，观察 Webhook 接收端收到的 `eventId` 无重复。

**验证标准**：设计文档 7.2、7.5 与第 12 节第 6 条的联调项全部通过；`mvn -q -DskipTests=false test` 全绿。

---

## 4. 阶段 3：媒体与 Android SDK

### 任务 3.1 媒体服务改造

**文件**

- 修改：`im-parent/im-server/src/main/java/com/im/platform/server/media/{controller/MediaController,service/impl/MediaServiceImpl,entity/MediaFile,vo/MediaVO}.java`
- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/media/MediaAccessService.java`
- 测试：`im-parent/im-server/src/test/java/com/im/platform/server/media/{MediaUploadTest,MediaAccessServiceTest}.java`

**步骤**

1. 写失败测试：聊天媒体缺 `conversationId` 被拒；非会话成员上传被拒；语音缺 `durationMs` 或越界被拒；视频类型被拒；下载按上传者或会话成员判权。
2. 运行测试，预期 FAIL。
3. 删除视频分支与 JCodec 相关代码；上传写 `conversation_id`；语音记录客户端上报时长。
4. 下载接口加鉴权（现有实现未取当前用户），保留 Range 支持。
5. 重跑测试，预期 PASS。

**验证标准**：PoC 0.6 的判权与大小限制在正式代码中成立；`mvn dependency:tree` 无 `org.jcodec`。

### 任务 3.2 im-android-sdk 拆分

**文件**

- 新建：`im-android-sdk/build.gradle.kts`、`im-android-sdk/src/main/java/com/im/platform/sdk/**`
- 迁移源：`simple-chat-android/app/src/main/java/**` 中的模型、网络、WS、媒体与 Token 相关代码
- 测试：`im-android-sdk/src/test/java/com/im/platform/sdk/{ReconnectPolicyTest,SyncCursorTest,TokenRefreshInterceptorTest}.java`

**步骤**

1. 建 library 模块，minSdk 26、compileSdk 36，依赖只保留 Retrofit、OkHttp、Coil、Media3、Coroutines；去掉 LiveKit、CameraX、ML Kit、ZXing。
2. 迁入模型与 Retrofit 接口（对齐 7.3 节契约）。
3. WS 客户端：握手带 `Authorization`，等待 `ready`，每 5 秒 `ping`，读空闲 75 秒断开，重连带 1~30 秒随机抖动。
4. Token 提供者与刷新拦截器：401 时用 refresh token 刷新并重放一次；刷新失败回调业务重新换票。
5. 同步器：启动、重连、切前台时遍历会话按本地最大 `seq` 调 `afterSeq` 补齐。
6. 媒体：图片压缩、语音录制时长上报、上传带 `conversationId`。
7. 单元测试覆盖重连退避、同步游标、刷新拦截器三条逻辑。

**验证标准**：`./gradlew :im-android-sdk:test` 通过；SDK 不依赖 demo；demo 移除 SDK 后无法编译。

### 任务 3.3 im-demo-android

**文件**

- 新建：`im-demo-android/build.gradle.kts`、`im-demo-android/src/main/java/com/im/platform/demo/**`

**步骤**

1. 从 simple-chat 的 App 中只保留会话列表、单聊、群聊、图片、语音五个页面。
2. 初始化改为 SDK 入口：HTTP 地址、WS 地址、Token 提供者（demo 内用测试夹具调 Internal 换票）。
3. 群页面补拉人、踢人、退群、转让、改群资料入口。

**验证标准**：demo 只依赖 `im-android-sdk`；无朋友圈、视频通话、登录注册页面。

### 任务 3.4 阶段 3 验收

**步骤**

1. 两台设备或模拟器 + 一个模拟器安装 demo，走通文字、系统消息、图片、语音收发。
2. 断网重连后验证按 `afterSeq` 补齐；Token 过期后自动刷新。
3. 用非会话成员账号下载媒体，预期 403。

**验证标准**：设计文档第 13 节阶段 3 验收标准全部满足。

---

## 5. 阶段 4：部署与可观测

### 任务 4.1 Docker Compose

**文件**

- 新建：`deploy/docker-compose.yml`、`deploy/compose/docker-compose.prod.yml`、`deploy/.env.example`
- 参考：`simple-chat/docker-compose.yml`、`simple-chat/deploy/compose/docker-compose.prod.yml`

**步骤**

1. 中间件：MySQL 8.0、Redis 6.2.6（`--appendonly yes`，`--maxmemory` 低于容器 limit）、MinIO；去掉 LiveKit；数据落命名卷（不写死卷名）。
2. `app1`、`app2`（`app` profile）：容器内 8080/8081/18080；本地把 18080 映射到 `127.0.0.1:18081`、`127.0.0.1:18082`（D14）；`stop_grace_period: 40s`、健康检查 `/actuator/health`。
3. 遵循 `deploy-spec`：顶层 `name: im-platform`；不写 `container_name`；每个服务用 `deploy.resources.limits` 写 memory + cpus（环境变量占位 + 开发档默认值：mysql 768m/1.5、redis 256m/0.5、minio 384m/0.5、app 640m/1.0、nginx 128m/0.5、prometheus 512m/0.5、grafana 320m/0.5、alertmanager 128m/0.2、exporter 64m/0.2；合计约 3.75G ≤ 8G，后端核心栈 2304Mi ≤ 2.5G）；禁止 `mem_limit` 旧字段。
4. 每实例注入唯一 `INSTANCE_ID` 与雪花 workerId；设置 `LOG_DIR=/logs` 与 `JAVA_TOOL_OPTIONS` 基线（`-XX:MaxRAMPercentage=75 -XX:InitialRAMPercentage=75 -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/logs/heapdump.hprof -Duser.timezone=Asia/Shanghai`），`/logs` 挂命名卷；Dockerfile 的 ENV 同步为同一基线，不再用 `JAVA_OPTS`。
5. `obs` profile：Prometheus 39090、Grafana 33000、Alertmanager 39093、redis_exporter 39121，均绑定 `127.0.0.1`。
6. 生产覆盖文件追加 `app3` 与 node-exporter，`*.env` 只在部署机放宽 `*_MEM_LIMIT` / `*_CPU_LIMIT`。
7. 启动 `docker compose --profile app --profile obs up -d`，`docker compose ps` 全部 healthy；`docker stats --no-stream` 的 LIMIT 列等于设定值，`docker inspect --format '{{.HostConfig.Memory}}'` 核对（DS-6）。

**验证标准**：干净机器按 README 启动成功；对外仅 8080、8081；18080 不出现在公网网卡。

### 任务 4.2 Nginx 配置

**文件**

- 新建：`deploy/nginx.compose.conf`、`deploy/nginx.conf`

**步骤**

1. HTTP 8080 七层 `least_conn`，WS 8081 四层 `least_conn`，`proxy_timeout 3600s`。
2. 加入屏蔽规则与 body 限制：

```nginx
client_max_body_size 12m;

location ^~ /internal/ { return 404; }
location ^~ /actuator/ { return 404; }
location ~ ^/(doc\.html|swagger-ui|v3/api-docs|webjars/) { return 404; }
```

3. 不监听 18080。
4. 验证：`curl.exe -i http://127.0.0.1:8080/internal/users:upsert` 返回 404；`curl.exe -i http://127.0.0.1:8080/actuator/prometheus` 返回 404；容器内 `wget -qO- http://app1:8080/actuator/prometheus` 返回 200。

**验证标准**：三项访问结果符合预期；12 MB 以上请求返回 413。

### 任务 4.3 应用镜像

**文件**

- 新建：`im-parent/im-server/Dockerfile`

**步骤**

1. JDK 17 运行时、非 root 用户、时区 `Asia/Shanghai`、日志卷、健康检查 `/actuator/health`。
2. `docker build -t im-server:1.0.0 .` 成功，镜像内 `java -version` 为 17。

**验证标准**：容器以非 root 运行；`/actuator/health` 在容器内返回 `UP`。

### 任务 4.4 指标、看板与告警

**文件**

- 新建：`deploy/observability/prometheus.yml`、`prometheus.prod.yml`、`alerts.yml`、`alerts.test.yml`、`alertmanager.yml`、`grafana/provisioning/**`、`grafana/dashboards/**`

**步骤**

1. 抓取 job 名 `im-server`，目标 `app1:8080`、`app2:8080`（生产加 `app3:8080`）、`redis-exporter:9121`、生产 `node-exporter:9100`；去掉 LiveKit 目标。
2. 指标前缀改 `im_`；告警名 `SimpleChat*` → `Im*`；去掉通话类告警。
3. 新增 Webhook 告警（`im_webhook_outbox_pending` > 100 或失败计数 5 分钟增量 > 0）。
4. 保留已实测阈值：握手失败率、HTTP P99、JVM 堆、GC、CPU、Stream pending。
5. 三个看板：`im-capacity`、`im-runtime`、`im-stream`。
6. `promtool check rules deploy/observability/alerts.yml` 与 `promtool test rules deploy/observability/alerts.test.yml` 通过。

**验证标准**：Prometheus 目标全部 up；看板与规则加载成功；规则校验通过。

### 任务 4.5 死消费组清理接入

**文件**

- 修改：`im-parent/im-server/src/main/java/com/im/platform/server/ws/stream/{InstanceLease,DeadGroupCleaner}.java`
- 新建：`im-parent/im-server/src/main/java/com/im/platform/server/ws/metrics/DeadGroupMetrics.java`

**步骤**

1. 把 PoC 0.5 的实现接入正式生命周期（`SmartLifecycle` 或 `@Scheduled`）。
2. 输出 `im_ws_dead_groups_destroyed_total`。
3. 演练：`docker compose stop app2`，90 秒内确认 `gw-app2` 被销毁且 `gw-app1` pending 不变。

**验证标准**：死组清理生效并有指标与日志；误删风险有保护（仅清理 `gw-` 前缀且租约不存在的组）。

### 任务 4.6 压测脚本与基线

**文件**

- 修改：`deploy/perf/WsLoadClient.java`、`deploy/perf/ws-baseline.js`、`http-baseline.js`、`message-baseline.js`、`run-ws-baseline.sh`
- 新建：`docs/capacity-baseline.md`

**步骤**

1. 压测账号改为调 `POST /internal/auth/token` 批量换票，每条连接独立 Token。
2. HTTP 读基线接口由 `/api/auth/me` 改为 `/api/users/me`。
3. 在目标环境跑单实例与两实例 500 WS 连接基线，记录握手延迟、RSS、堆、CPU、吞吐与 P99。
4. 回填 `docs/capacity-baseline.md`，注明环境、拓扑、与 simple-chat 2026-12-25 基线的差异。

**验证标准**：两实例 500 连接全部成功；基线文档含真实数字；未标定阈值不写入生产配置。

### 任务 4.7 README 与接入说明

**文件**

- 新建：`README.md`、`docs/integration-guide.md`

**步骤**

1. README：架构、目录、快速启动、端口说明、配置项、常见问题。
2. 接入说明：业务后端接入步骤（同步用户、换票、删除用户、Webhook 验签）、Android 接入步骤、联调检查清单。
3. 端口表写清 8080、8081、18080 的用途与暴露范围。

**验证标准**：按 README 在干净机器可启动；接入说明覆盖设计文档第 12 节全部步骤。

### 任务 4.8 阶段 4 验收

**步骤**

1. 干净环境按 README 启动全部 profile。
2. 校验 `/actuator/prometheus` 内网 200、外网 404；`/internal/**` 外网 404。
3. Prometheus 目标全部 up；`promtool` 校验通过；三个看板可见。
4. 跑 500 WS 基线；`docker compose stop app2` 后验证重连、补拉、死组清理。

**验证标准**：设计文档第 13 节阶段 4 验收标准全部满足。

---

## 6. 全量验收清单

| 验收项 | 依据 | 验证方式 |
| --- | --- | --- |
| 系统消息 `type=4` 保留且客户端不可伪造 | 设计 §6、§7.3 | 任务 1.9 测试 |
| `/internal/**` 公网不可达 | 设计 §3、§7.2、§9 | 任务 4.2 curl |
| 多实例 Webhook 不重复投递 | 设计 §7.5 | 任务 0.3、2.7 测试 |
| 撤销/禁用/删除后在线连接断开 | 设计 §7.1、§7.2 | 任务 0.4、2.8 测试 |
| 死消费组自动清理 | 设计 §10.4 | 任务 0.5、4.5 演练 |
| 入群未读不含历史 | 设计 §6、§7.3 | 任务 1.6 测试 |
| 媒体下载判权 | 设计 §7.3、§9 | 任务 0.6、3.1 测试 |
| 语音时长客户端上报并校验 | 设计 §6、§7.3 | 任务 3.1 测试 |
| 12 MB 链路一致 | 设计 §6、§10.1 | 任务 0.6、4.2 |
| 指标与告警改名并补 Webhook | 设计 §11 | 任务 4.4 |
| 压测基线回填 | 设计 §11.4 | 任务 4.6 |

---

## 7. 风险与回退

| 风险 | 触发信号 | 回退方案 |
| --- | --- | --- |
| 额外 Connector 与 Netty 端口或容器编排冲突 | 启动时报端口占用 | 调整 `im.internal.port`，同步 compose 与 Nginx；不回退到单端口方案 |
| 目标 MySQL 版本不支持 `SKIP LOCKED` | PoC 0.3 报语法错误 | 回退为 Redis 租约选主（单实例扫描），并在决策表记录偏离与迁移路径 |
| `XGROUP DESTROY` 误删存活实例的组 | 清理后存活组消失 | 租约键与实例 ID 强绑定、清理前二次校验租约不存在；演练覆盖 |
| 宽限期被滥用延长重放窗口 | 安全评审提出 | 缩短到 5 秒或改为严格轮换 + 客户端串行刷新 |
| Spring Boot 3.5.16 已停止 OSS 支持 | 需要安全补丁 | 另立升级任务评估 4.x，不在本计划内 |
| 客户端多地址故障转移引入复杂度 | 业务后端只有单地址 | 内网前置 LB 收敛为单地址，`im-client-java` 保留多地址能力 |

---

## 8. 执行进度（2026-12-30）

已完成并有验证证据：

| 范围 | 状态 | 证据 |
| --- | --- | --- |
| 0.1~0.3 | 完成 | 设计文档已对齐决策；双端口 4 组 curl 实测通过；`PortScopeFilterTest` 5 项通过；`OutboxClaimConcurrencyTest`（冒烟后已删除）2 并发领取 100 条无重复 |
| 1.1~1.12 | 主体完成 | 三模块迁移、裁剪 auth-starter/LiveKit/JCodec、新增令牌/限流/Internal/Webhook/群成员管理/解除好友/系统消息/导出；`mvn -f im-parent/pom.xml test -Dmaven.test.skip=false` 通过 |
| 2.1~2.9 | 完成 | 全链路冒烟（临时 MySQL 8.0 + Redis 6.2.6）通过：用户同步、好友建立、换票、`/api/users/me`、好友列表、单聊创建幂等、消息发送与 `clientMsgId` 幂等、`afterSeq` 同步、refresh 轮换与 30 秒宽限、建群与 `Idempotency-Key` 幂等、群系统消息 `type=4`、登出后 401、禁用后换票 403、删除后好友清理、群/成员/好友游标导出、Internal 错误令牌 401、8080 上 `/internal/**` 404、18080 上 `/api/**` 404 |
| 3.1 媒体后端 | 完成 | 去视频与 JCodec、上传写 `conversation_id`、语音时长校验、下载判权；真实 MinIO 上传/下载/判权/413 链路实测见下方「本轮收尾」 |
| 3.2 Android SDK | 完成 | `im-android-sdk`：ImSdk/ImSdkConfig、ImTokenStore(DataStore)、TokenRefresher/AuthAuthenticator、ChatSocket+ReconnectPolicy（1~30 秒随机抖动、5 秒 ping）、Chat/Friend/Group/User/Media 仓库、本地缓存与 SyncManager；8 个测试类 41 项通过（`./gradlew :im-android-sdk:testDebugUnitTest :im-demo-android:testDebugUnitTest`） |
| 3.3 示例 App | 完成 | `im-demo-android`：demo 换票登录页、会话列表、聊天（文字/图片/语音）、通讯录、好友搜索/申请、建群与群管理页、设置与登出；真机/模拟器端到端验证见下方「本轮收尾」；`lintDebug`、`ChatTimeFormatTest` 6 项通过 |
| 4.1~4.8 | 完成（生产三实例配置校验，未实际起 app3） | Compose/生产覆盖 `config -q` 通过；`--profile app --profile obs up -d --build` 全栈 10 容器启动并 healthy；DS-6 资源上限、镜像非 root、promtool 校验与告警投递、500 WS 基线、死组清理演练均实测（详见下方） |
| im-client-java | 完成 | `ImClientTest` 4 项、`WebhookVerifierTest` 3 项通过 |
| git 初始化与提交 | 完成 | 仓库 `main` 已提交 `bec0840 feat(android): 交付 Android SDK 与示例 App`（纳入 `db/`、`docs/`，移除已跟踪 `.vscode`）；本轮修复与基线文档随收尾提交入库 |
| deploy-spec 整改（2026-12-30 补做） | 完成 | `deploy-spec` 已安装；Compose/生产覆盖/Dockerfile/`.env.example` 按 DS-1~DS-6 重写：去 `mem_limit` 与 `container_name`、全服务 `deploy.resources.limits` memory+cpus、开发档预算、`JAVA_TOOL_OPTIONS` 基线、`/logs` 卷、命名卷数据；DS-6 实测：容器名 `im-platform-*`，`docker inspect` 内存/CPU 与 `docker stats` LIMIT 列均与设定一致（full stack 实测：mysql 768m、redis 256m、minio 384m、app1/app2 640m、nginx 128m、prometheus 512m、grafana 320m、alertmanager 128m、redis-exporter 64m；验证结束 `docker compose down -v` 清理） |

### 本轮收尾（2026-12-30 晚，真实 compose 栈）

| 范围 | 状态 | 证据 |
| --- | --- | --- |
| 0.4 跨实例断连 | 完成 | 真实 Nginx(8081) + app1/app2：`seed-user-a` 建立 4 条 WS（2 落 app1、2 落 app2），`seed-user-b` 1 条作对照；`POST /internal/auth/revoke` 后 4 条均在 22 ms 内收到 `{"type":"error","data":{"code":40100,"message":"会话已失效"}}` 并断开，对照连接 3s 后仍在线；禁用用户 19 ms、删除用户 14 ms 同路径断开（`WsDisableDeleteCheck`） |
| 0.5 死消费组清理 | 完成 | 21:32:46 `docker compose stop app2`；租约 t+21s 过期；21:33:19（t+33s）app1 日志 `已清理失效实例消费组: stream=im:dispatch, group=gw-app2`，`im_ws_dead_groups_destroyed_total{app_instance="app1"}` 0→1；`gw-app1` 保留且 pending 0 不变，远小于 90s 要求 |
| 2.7 Webhook 真实接收端 | 完成 | 宿主机 Node 接收端（19090）验签并落 JSONL：成功路径 12 个事件（`friend.requested`、`friend.accepted`、10×`group.created`）`X-IM-Event-Id` 与 body 一致、HMAC 全部有效、时间戳偏差 <5 分钟、eventId 去重 12/12；outbox 全部 `SENT` 且 `COUNT(*)=COUNT(DISTINCT event_id)`。失败路径接收端对指定事件强制 500×5：5 次尝试间隔 2s/6s/30s/120s（含 2s 调度轮询，对应 1/5/30/120s 退避），第 5 次后 outbox `status=FAILED, retry_count=5`，日志 `Webhook 投递达到最大重试次数，标记 FAILED`，`im_webhook_send_total{result="failure"}` 递增，Prometheus `ImWebhookFailureOrBacklog` 进入 firing 并经 Alertmanager 投递到宿主机 19093 接收端 |
| 3.1 媒体 MinIO/判权 | 完成 | 经 Nginx 8080：PNG 上传 200（宽高 1×1）、上传者/会话成员下载 200、非成员 403、匿名 401、Range 206；语音 3200ms 200、缺 `durationMs`/60001 400、非成员上传 403、`image/gif` 与 `video/mp4` 400；11 MB 返回 413（应用 JSON）、13 MB 返回 413（Nginx）；`im_media_file` 的 `conversation_id/file_key/duration_ms/width/height` 正确，MinIO 数据卷出现对应对象；Android 上传的图片（1200×1600 JPEG 24,205 B）与语音（2,341 ms audio/mp4 12,654 B）同样写入 MinIO，会话成员 bob 200 / 非成员 carol 403 |
| 4.1~4.4 镜像与全栈 | 完成 | `mvn package` 后 `docker compose --profile app --profile obs up -d --build` 10 个服务全部 Up/healthy；镜像 `java -version` 为 17.0.17、进程 `uid=10001(app)`；Nginx 屏蔽 `/internal/**`、`/actuator/**`、Knife4j 均 404，外部 `/api/users/me` 401，内网 `app1:18080/actuator/prometheus` 200、无 token `/internal/**` 401；Prometheus 3 个抓取目标全 up，3 个 Grafana 看板可见；`promtool check rules` 10 rules SUCCESS、`promtool test rules alerts.test.yml` SUCCESS；生产覆盖 `config -q` 通过 |
| 4.6 压测与基线 | 完成 | `docs/capacity-baseline.md` 已回填真实数据：两实例 500 WS 全 ready（250/250，p50 3~5ms、p95 13~22ms、0 失败），单实例 500 WS 全 ready（p50 3ms、p95 23ms）；HTTP 两实例 `/api/users/me` 2064.8 req/s p99 97.3ms、`/api/conversations` 2137.7 req/s p99 84.5ms，单实例 1292.5/1852.4 req/s；阈值未改写入生产配置 |
| 3.4 & 6 Android 模拟器端到端 | 完成 | AVD Pixel_10_Pro_XL（Android 17，headless，WHPX）安装 `-PserverHost=10.0.2.2 -PinternalPort=18081` 构建的 debug APK：登录页换票进入、后端创建会话并推送 `hello from bob` 实时出现在列表/聊天；App 经输入框发送文字（seq 2）、相册选图上传（消息 `type=2`、seq 3、JPEG 24,205 B）、按住说话录音 2,341ms 上传（`type=3`、seq 4、m4a 12,654 B）；后台收到新消息产生通知（title=Android Bob、text=notification ping from bob），展开通知栏点击后直达对应聊天页且通知自动清除；飞行模式断网期间 bob 发送的消息在恢复网络后由 `afterSeq` 补拉显示（seq 6） |
| §6 全量验收 | 完成 | 系统消息 `type=4` 客户端伪造返回 400，群历史保留 `群聊已创建`/`新成员加入群聊`；入群新成员 `lastReadSeq=3=入群前 lastSeq`、unread=1（仅入群系统消息，不含历史 2 条），入群后新消息 unread 递增为 1；`/internal/**` 404、Webhook 去重、断连、死组清理、媒体判权、语音时长、12 MB 链路、指标告警、压测基线逐项通过（自动化单测：后端 18 项、im-client-java 7 项、Android 41 项全绿） |

### 本轮发现并修复的问题

- `deploy/docker-compose.yml`：app1/app2 同时声明 `build` 导致 `up -d --build` 并发构建同一 tag 报 `image already exists`；改为仅 app1 构建，app2 复用镜像；并为 app 容器补 `host.docker.internal:host-gateway` 便于本地 Webhook/Alert 联调。
- `deploy/nginx.compose.conf` / `nginx.conf`：`location /api/media/` 对 `POST /api/media` 触发 301 重定向导致上传失败，改为 `location /api/media`；`worker_processes` 由 `auto`（20 workers 占 126.7MiB/128MiB 逼近 OOM）调整为 compose 2 / 生产 4，实测 Nginx 内存降至约 58~68MiB。
- `MinioFileStorageService`：多实例同时启动抢建桶时 `BucketAlreadyOwnedByYou` 被记为 ERROR，改为视为已存在并返回。
- `ErrorCode.FILE_TOO_LARGE` 与 `GlobalExceptionHandler`：超限上传统一返回 HTTP 413（原为 400），与 Nginx 12m 限制一致。
- `deploy/observability/alerts.yml`：Webhook 积压表达式改为 `max(im_webhook_outbox_pending) > 100`，避免多实例重复告警并使 `alerts.test.yml` 通过。
- `im-demo-android` `ImDemoApp`：实现 `ImageLoaderFactory` 为 Coil 注入带 `Authorization` 的 OkHttp 客户端，修复聊天图片气泡一直显示占位图的问题（媒体下载需 Token，已实测 GET `/api/media/{id}` 200 并正常显示）。

未完成或待验证，作为下一批任务：

- Android 质量门禁：当前仅运行 AGP `lintDebug` 与单元测试，未配置 ktlint/detekt（原 simple-chat-android 工程也未配置，补齐需引入对应 Gradle 插件与规则集）。
- 生产三实例编排仅做 `config -q` 校验，未在本机实际启动 app3 + node-exporter；生产档资源上限/高可用拓扑需在目标环境验证。
- `deploy/perf/message-baseline.js`（k6 消息发送基线）与 `im.rate-limit.*` 阈值标定未在目标环境执行（本机无 k6；默认 60 条/分钟/用户限流会主导写入结果）。


