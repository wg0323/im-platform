# im-platform

> 独立的即时通讯服务与 Android SDK：供多个业务项目各自独立部署，支持文字、语音、图片消息、单聊、群聊、好友关系与未读同步。

## 📋 目录

- [项目简介](#项目简介)
- [技术栈](#技术栈)
- [项目结构](#项目结构)
- [环境要求](#环境要求)
- [快速开始](#快速开始)
- [配置说明](#配置说明)
- [部署指南](#部署指南)
- [常见问题](#常见问题)

## 项目简介

im-platform 是把 simple-chat 的聊天能力裁剪成可复用的一份实现：每个业务项目独立部署一套服务与数据，业务系统通过 Internal API 同步用户、换取 IM Token、管理关系并接收 Webhook；客户端通过 REST 与 WebSocket 接入，数据落在业务项目的 MySQL 实例中。

### 核心功能

- √ 文字、图片、语音消息收发与系统消息
- √ 单聊、群聊（建群、拉人、踢人、退群、转让群主、解散、改群资料）
- √ 好友申请、同意、拒绝、解除好友
- √ 未读计数、按会话 `afterSeq` 增量同步（游标分页）
- √ 业务后端专用 Internal API：用户同步与回收、换票与撤销、关系管理、游标导出
- √ JWT 访问令牌 + 设备会话刷新轮换 + 用户级/设备级撤销与跨实例断连
- √ Webhook 事件（outbox + 签名 + 退避重试 + 多实例不重复投递）
- √ 多实例部署（Nginx + Redis Streams 广播投递）、Prometheus/Grafana/Alertmanager 观测与告警
- √ im-client-java 轻量客户端（JDK HttpClient + Jackson）
- √ Android SDK（`im-android-sdk`）与示例 App（`im-demo-android`）：会话/消息/图片/语音/群管理与好友流程

## 技术栈

| 分类 | 技术 | 版本 |
| ---- | ---- | ---- |
| 运行时 | JDK | 17 |
| 后端框架 | Spring Boot | 3.5.16 |
| ORM | MyBatis-Plus | 3.5.19 |
| 数据库 | MySQL | 8.0 |
| 缓存 / Streams | Redis | 6.2.6 |
| 令牌 | jjwt | 0.13.0 |
| 对象存储 | MinIO | 8.5.17 |
| WebSocket | Netty | Spring Boot 管理版本 |
| 网关 | Nginx | 1.27.0 |
| 观测 | Prometheus / Grafana / Alertmanager | 3.17.0 / 13.4.1 / 0.28.1 |
| 客户端封装 | im-client-java（JDK HttpClient + Jackson） | 1.0.0-SNAPSHOT |
| Android | Kotlin / Jetpack Compose | 2.2.10 / BOM 2025.09.00 |
| Android 构建 | AGP / Gradle | 9.5.0 / 9.6.0 |
| Android SDK | compileSdk / minSdk / targetSdk | 36 / 26 / 36 |

## 项目结构

```text
im-platform/
├── im-parent/                  # 后端 Maven 聚合根
│   ├── im-common/              # 响应体、错误码、游标分页、工具
│   ├── im-framework/           # 令牌、安全过滤、幂等、限流、MinIO 存储、全局异常
│   └── im-server/              # 启动类与 user/friend/group/chat/media/ws/internal/webhook/auth 模块
├── im-client-java/             # 业务后端调用 IM 的 HTTP 客户端（独立 Maven 模块）
├── im-android-sdk/             # Android library：模型、Retrofit、WS 重连、令牌刷新、媒体与同步
├── im-demo-android/            # 示例 App：换票登录、会话、聊天、语音/图片、群与好友管理
├── db/                         # schema.sql、seed.sql、后续 upgrade/
├── deploy/                     # compose、Nginx、observability、perf 压测脚本
├── docs/                       # 设计方案、实施计划、接入说明
└── README.md
```

## 环境要求

- JDK 17
- Maven 3.8+（本机验证用 3.9.8）
- MySQL 8.0（需支持 `FOR UPDATE SKIP LOCKED`）
- Redis 6.2+（使用 `XAUTOCLAIM` 需要 6.2.0+）
- MinIO（图片与语音）
- Docker 24+ 与 Docker Compose v2（使用 `deploy/` 编排时）
- 可选：k6（运行 HTTP/消息压测脚本）
- Android 构建：Android SDK（compileSdk 36）与 JDK 17；Gradle Wrapper 9.6.0 已随仓库提供

## 快速开始

### 后端本地启动

```bash
# 1. 准备中间件（MySQL 43306 / Redis 46379 / MinIO 39000），只起中间件
cd deploy
docker compose up -d mysql redis minio

# 2. 初始化表结构（首次执行，UTF-8 字符集保证中文注释正确写入）
mysql -h127.0.0.1 -P43306 -uroot -p123456 --default-character-set=utf8mb4 < ../db/schema.sql

# 3. 打包（打包默认跳过测试）
mvn -f ../im-parent/pom.xml -DskipTests package

# 4. 启动服务（HTTP 8080、WS 8081、Internal 18080）
MYSQL_PORT=43306 REDIS_PORT=46379 MINIO_ENDPOINT=http://127.0.0.1:39000 \
IM_INTERNAL_TOKEN=dev-internal-token \
java -jar ../im-parent/im-server/target/im-server-1.0.0-SNAPSHOT.jar

# 5. 健康检查，返回 {"status":"UP"} 即启动成功
curl http://127.0.0.1:8080/actuator/health

# 6. 接口文档（仅本地开发；生产环境通过 KNIFE4J_PRODUCTION=true 关闭）
# 浏览器打开 http://127.0.0.1:8080/doc.html
```

### 全量容器编排

```bash
# 在 deploy/ 目录执行；首次会构建应用镜像并启动中间件、app1/app2、Nginx、观测组件
cd deploy
docker compose --profile app --profile obs up -d --build

# 查看容器状态；数据保存在命名卷 im-platform_{volume}（mysql-data/redis-data/minio-data 等）
docker compose ps

# 验证容器资源上限生效：LIMIT 列应显示设定的内存上限，而非宿主机总内存
docker stats --no-stream
```

### 运行测试

```bash
# 打包默认跳过测试，运行测试必须显式关闭 maven.test.skip
mvn -f im-parent/pom.xml test -Dmaven.test.skip=false

# 客户端模块测试
mvn -f im-client-java/pom.xml test -Dmaven.test.skip=false
```

### Android 构建与运行

```bash
# 1. 在仓库根执行：SDK 单元测试 + demo 单元测试
./gradlew :im-android-sdk:testDebugUnitTest :im-demo-android:testDebugUnitTest

# 2. 构建 demo Debug APK（产物：im-demo-android/build/outputs/apk/debug/im-demo-android-debug.apk）
./gradlew :im-demo-android:assembleDebug

# 3. 修改默认开发机地址（gradle.properties 的 serverHost / internalPort，或在 demo 登录页填写）
# 4. 真机/模拟器安装后，在登录页填写 Internal Token 与测试用户标识、昵称即可换票进入聊天（仅 demo 调试用）
```

### 业务后端接入

```xml
<dependency>
    <groupId>com.im.platform</groupId>
    <artifactId>im-client-java</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

```java
ImClientProperties properties = new ImClientProperties();
properties.setInternalEndpoints(List.of("http://127.0.0.1:18081", "http://127.0.0.1:18082"));
properties.setInternalToken("dev-internal-token");
ImClient client = new ImClient(properties);

Long imUserId = client.upsertUser("biz-1001", "Alice", "https://cdn.example.com/a.png");
ImModels.ImToken token = client.issueToken("biz-1001", "android", "device-01");
```

完整接入步骤见 `docs/integration-guide.md`。

## 配置说明

| 配置项 | 说明 | 默认值 |
| ---- | ---- | ---- |
| `MYSQL_HOST` / `MYSQL_PORT` / `MYSQL_DATABASE` | 业务库地址、端口、库名 | `127.0.0.1` / `3306` / `im_platform` |
| `MYSQL_USERNAME` / `MYSQL_PASSWORD` | 数据库账号密码 | `root` / `123456` |
| `REDIS_HOST` / `REDIS_PORT` | Redis 地址与端口 | `127.0.0.1` / `6379` |
| `MINIO_ENDPOINT` / `MINIO_ACCESS_KEY` / `MINIO_SECRET_KEY` / `MINIO_BUCKET` | MinIO 与桶名 | `http://127.0.0.1:9000` / `admin` / `12345678` / `im-platform` |
| `IM_TOKEN_SECRET` | JWT 签名密钥，不少于 32 字节 | 开发默认值（生产必须替换） |
| `IM_INTERNAL_TOKEN` | Internal 接口鉴权令牌，请求头 `X-Internal-Token` | `dev-internal-token` |
| `IM_INTERNAL_PORT` | Internal 接口监听端口 | `18080` |
| `WS_PORT` | Netty WebSocket 监听端口 | `8081` |
| `INSTANCE_ID` | 实例标识，多实例必须唯一 | `node-8080` |
| `IM_WEBHOOK_ENABLED` / `IM_WEBHOOK_URL` / `IM_WEBHOOK_SECRET` | Webhook 开关、接收地址、签名密钥 | `false` / 空 / 空 |
| `im.rate-limit.message-per-minute` | 消息发送每用户每分钟上限 | `60` |
| `im.rate-limit.friend-per-minute` | 好友申请每用户每分钟上限 | `20` |
| `im.rate-limit.media-per-minute` | 媒体上传每用户每分钟上限 | `30` |
| `KNIFE4J_PRODUCTION` | 生产关闭在线接口文档 | `false` |
| `serverHost` / `internalPort`（`gradle.properties`） | demo 默认连接的开发机地址与 Internal 端口（`im-demo-android` 的 BuildConfig 字段） | `192.168.0.150` / `18081` |
| `MYSQL_MEM_LIMIT` / `MYSQL_CPU_LIMIT` 等 `*_MEM_LIMIT` / `*_CPU_LIMIT` | 容器 `deploy.resources.limits` 的覆盖值，写在 `deploy/.env`；开发档默认值已写在 compose（mysql 768m、redis 256m、app 640m 等，全部容器合计约 3.75G） | 见 `deploy/.env.example` |
| `JAVA_TOOL_OPTIONS` | 容器内 JVM 内存基线（堆为容器 limit 的 75%、初始堆同最大堆、OOM 堆转储到 `/logs/heapdump.hprof`） | 见 `deploy/docker-compose.yml` 与 Dockerfile |

## 部署指南

```bash
# 1. 准备 deploy/.env（复制 .env.example 后填写密钥、Webhook、数据目录）
cp deploy/.env.example deploy/.env

# 2. 打包应用 jar（镜像复用本地构建产物）
mvn -f im-parent/pom.xml -DskipTests package

# 3. 启动生产编排：三实例（app3）+ 三实例 Nginx + node-exporter
cd deploy
docker compose -f docker-compose.yml -f compose/docker-compose.prod.yml \
  --profile app --profile obs up -d --build

# 4. 对业务库执行建表脚本
mysql -h127.0.0.1 -P43306 -uroot -p123456 --default-character-set=utf8mb4 < ../db/schema.sql
```

- 对外只发布 Nginx 的 8080（HTTP）与 8081（WS）；`/internal/**` 由实例 18080 提供，仅内网可达，公网 Nginx 对 `/internal/**` 与 `/actuator/**` 均返回 404。
- 每个服务通过 `deploy.resources.limits` 设置内存与 CPU 上限（仅 `docker compose` v2 生效，用 `docker stats --no-stream` 的 LIMIT 列核对）；测试/生产在部署机 `deploy/.env` 覆盖 `*_MEM_LIMIT` / `*_CPU_LIMIT`，不改 compose 文件。
- 日志与 OOM 堆转储落容器 `/logs`（命名卷 `im-platform_app1-logs` 等，`LOG_DIR=/logs`、`HeapDumpPath=/logs/heapdump.hprof`）；Prometheus 每 10 秒抓取各实例 `/actuator/prometheus`。
- 生产高可用需为 MySQL、Redis、MinIO、Nginx 做主从/集群，当前编排为单节点基线。

## 常见问题

**Q：写接口调用返回 4000x，提示 `Idempotency-Key 需为 8~128 位`？**
A：所有业务 `POST`/`PUT`/`PATCH` 接口都要求 `Idempotency-Key` 与 `Content-Digest`（无 body 可省）。`im-client-java` 会自动生成；手工 curl 时需自行计算 `Content-Digest: sha-256=:<base64>:`。

**Q：调用 Internal 接口返回 401？**
A：确认请求发往实例的 18080 端口并携带 `X-Internal-Token`（与 `IM_INTERNAL_TOKEN` 一致）；发往 Nginx 8080 的 `/internal/**` 会被直接返回 404。

**Q：刷新令牌报 401「刷新令牌已失效」？**
A：旧 refresh token 的宽限期为 30 秒；超过宽限期再次使用同一 refresh token 会被判定为重放并撤销整个设备会话，需重新调用 `POST /internal/auth/token` 换取。

**Q：群成员加入后未读数包含入群前的历史消息？**
A：检查 `im_conversation_member.join_seq` 是否为加入时的 `last_seq`；本实现已在 `ConversationServiceImpl.addMembers` 中写入。

**Q：`mvn test` 没有执行任何测试？**
A：父 POM 按规范配置了 `maven.test.skip=true`，运行测试请使用 `mvn test -Dmaven.test.skip=false`。
