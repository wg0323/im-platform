# im-platform 容量基线

> 测量日期：2026-12-30（Asia/Shanghai）
> 对应设计：`docs/im-platform-design.md` §10、§11.4；实施计划：`docs/implementation-plan.md` 任务 4.6。

## 1. 测试环境与拓扑

| 项目 | 配置 |
| --- | --- |
| 宿主机 | Windows 11 Pro x64，宿主机可见 20 个逻辑处理器 |
| Docker 资源 | Docker Desktop VM 分配 6 vCPU / 7.76 GiB（`docker info`: NCPU=6, MemTotal=8332451840）；Docker Engine 27.1.1，Compose v2.29.1 |
| 应用镜像 | `im-server:1.0.0-SNAPSHOT`，`eclipse-temurin:17-jre-alpine`（OpenJDK 17.0.17），非 root 用户 10001 |
| 中间件 | MySQL 8.0（768m / 1.5 CPU）、Redis 6.2.6（256m / 0.5 CPU，`maxmemory 128mb`）、MinIO latest（384m / 0.5 CPU） |
| 网关 | Nginx 1.27.0（128m / 0.5 CPU，`worker_processes 2`），HTTP 8080 七层 + WS 8081 四层 `least_conn` |
| 应用实例 | `app1` / `app2` 各 640m / 1.0 CPU；`JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=75 -XX:InitialRAMPercentage=75 ...`，JVM 最大堆合计 486,539,264 B（约 464 MiB） |
| 观测 | Prometheus v3.17.0、Grafana 13.4.1、Alertmanager v0.28.1、redis-exporter（`obs` profile，均限制内存/CPU） |
| 压测客户端 | 宿主机回环访问 Nginx 8080/8081；WS 用 `deploy/perf/WsLoadClient.java`（JDK 17 源码模式，`java.net.http.WebSocket`）；HTTP 用 Node 24 内置 `http` keep-alive 客户端（20 并发） |
| 数据 | `db/schema.sql` + `db/seed.sql`；压测期间 500 条独立 Token/连接（`externalUserId=seed-user-a`，设备 `perf-ws-i`） |

说明：本环境为单机 Docker Desktop 回环环境，客户端、网关与容器共享宿主 CPU/内存，结果用于**同一环境内单实例 / 两实例对比与回归**，不等价于生产多机压测。

## 2. WebSocket 500 连接基线

工具：`deploy/perf/WsLoadClient.java`，每连接独立调用 `POST /internal/auth/token` 换票，等待 `ready` 记握手延迟，每 5 秒发送 `ping` 并统计服务端 `pong`，结束时关闭连接。

| 拓扑 | 连接数 | ready / 失败 | 保持 | pong 帧 | 握手 p50 | 握手 p95 | app 容器内存（RSS）峰值 | JVM 堆峰值（占最大堆） | 进程 CPU 峰值 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 两实例（app1+app2） | 500 | 500 / 0 | 25s | 2566 | 5 ms | 13 ms | app1 438.7 MiB、app2 429.3 MiB（limit 640 MiB） | app1 158.7 MB（32.6%）、app2 133.7 MB（27.5%） | app1 约 0.77 核（建连瞬时），app2 约 0.28 核（Prometheus 5s 采样）；稳态容器 CPU 约 3~5% / 2~4% |
| 两实例复测 | 500 | 500 / 0 | 20s | 2000 | 3 ms | 22 ms | app1 459.6 MiB、app2 431.1 MiB | app1 80.0 MB（16.4%）、app2 133.9 MB（27.5%） | app1 约 0.13 核、app2 约 0.61 核（5s 采样） |
| 单实例（仅 app1） | 500 | 500 / 0 | 25s | 2530 | 3 ms | 23 ms | app1 453.4 MiB（limit 640 MiB） | app1 174.1 MB（35.8%） | app1 约 0.54 核（5s 采样） |

结果解读：

- 两实例下 Nginx 四层 `least_conn` 将 500 条连接均分为 `app1=250`、`app2=250`；`im_ws_connections_active` 峰值与 `im_ws_handshakes_total` 计数一致。
- 单实例 500 连接时 app1 内存约 453 MiB，基线空载约 394 MiB，500 连接增量约 59 MiB；连接数未触及 640m limit（余量约 180 MiB）。
- 压测窗口内 `im_redis_stream_group_pending` 均为 0；`im_redis_stream_length` 约 70（历史测试事件，未增长）；GC 仅少量 Young GC，无 Full GC 异常；连接关闭后活跃连接回到 0。

## 3. HTTP 读接口基线

工具：Node 24 `http.Agent({ keepAlive: true, maxSockets: 20 })`，20 并发持续 10 秒，Nginx 8080 入口，`Authorization: Bearer <accessToken>`。

| 拓扑 | 接口 | 并发 | 时长 | 总请求 | 吞吐（req/s） | 错误 | p50 | p95 | p99 | max |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 两实例（预热后） | `GET /api/users/me` | 20 | 10.0s | 20679 | 2064.8 | 0 | 2.5 ms | 67.1 ms | 97.3 ms | 417.5 ms |
| 两实例（预热后） | `GET /api/conversations` | 20 | 10.0 s | 21383 | 2137.7 | 0 | 3.0 ms | 60.0 ms | 84.5 ms | 224.9 ms |
| 单实例 | `GET /api/users/me` | 20 | 10.0s | 12986 | 1292.5 | 0 | 4.7 ms | 78.6 ms | 86.3 ms | 98.5 ms |
| 单实例 | `GET /api/conversations` | 20 | 10.0s | 18530 | 1852.4 | 0 | 4.3 ms | 64.9 ms | 77.2 ms | 90.9 ms |

说明：两实例首次冷启动后的首轮 HTTP 读基线为 857.3 req/s（`/api/users/me`，p99 89.0 ms）与 1023.6 req/s（`/api/conversations`，p99 81.4 ms），JIT/连接池预热后复测为上表数据；两实例相对单实例在 `/api/users/me` 上吞吐约 1.6 倍。Node 客户端与 k6 的计时口径不同，p99 不直接与 simple-chat 的 k6 基线数值对比。

## 4. 与 simple-chat 2026-12-25 基线的差异

| 维度 | simple-chat 2026-12-25 | im-platform 2026-12-30 | 差异原因 |
| --- | --- | --- | --- |
| 环境 | 6C / 8.3G Docker Desktop，`app1/app2` 各 1024m | Docker VM 6 vCPU / 7.76 GiB，`app1/app2` 各 640m | 本环境按 deploy-spec 开发档收紧容器 limit |
| 500 WS 连接 | 全部 ready；握手 p50 80 ms / p95 121 ms | 全部 ready（两实例 250/250 与单实例均验证）；p50 3~5 ms / p95 13~23 ms | JDK 客户端在宿主机回环直连，无跨机网络与 TLS 开销；与 simple-chat 测量客户端/网络路径不同 |
| WS 内存 / 堆 | RSS 约 360 MiB，堆约 10%，CPU < 5% | RSS 约 429~460 MiB（limit 640m），堆峰值 16~36%，进程 CPU 峰值 < 1 核 | 容器 JVM `InitialRAMPercentage=75` / `MaxRAMPercentage=75` 提交更高初始堆；limit 更小 |
| HTTP 读接口 | k6 20 VU，1741 req/s，P99 42.4 ms | Node 20 并发，两实例 2064.8 / 2137.7 req/s，P99 97.3 / 84.5 ms；单实例 1292.5 / 1852.4 req/s，P99 86.3 / 77.2 ms | 压力工具（Node vs k6）与接口（`/api/users/me`、`/api/conversations`）不同；单机回环下 Node 客户端事件循环与 GC 抬高了 p99 尾部 |
| 死实例消费组 | 人工清理 | 实例租约 30s + 清理任务 60s；实测 `docker compose stop app2` 后 33s 完成 `gw-app2` 销毁，`gw-app1` 保留且 pending 为 0，指标 `im_ws_dead_groups_destroyed_total` +1 | im-platform 新增 D5 自动清理 |
| 可观测 | LiveKit / 通话指标 | 移除通话与 LiveKit；新增 `im_webhook_outbox_pending` / `im_webhook_send_total` 与告警；10 条规则 `promtool check rules` 与 `promtool test rules` 通过 | 按设计 §11 裁剪与新增 |

## 5. 阈值与配置结论

- 本轮**不修改生产配置阈值**：`im.rate-limit.*`（消息 60/分钟/用户、好友申请 20、媒体上传 30）、告警阈值（握手失败率 20%、HTTP P99 > 1s、堆 > 90%、GC > 0.1、CPU > 0.85、Stream pending > 1000、Webhook pending > 100 或 5 分钟失败增量 > 0）维持初始值；compose 开发档资源上限维持 640m/实例等默认值（全部容器合计 3840 MiB ≤ 8G，核心栈 2304 MiB ≤ 2.5G）。
- 本机实测显示 500 连接/实例时仍有约 180 MiB 内存余量、CPU 峰值低于 1 核、PEL 为 0；按设计 §10.3，连接数/网关 CPU 是第一扩容触发点，建议后续在测试/生产档位补测 1k、2k 连接与真实消息推送吞吐后再标定 `im.rate-limit.*` 与告警阈值。
- 未测项：`deploy/perf/message-baseline.js`（k6 消息发送基线）因本机未安装 k6 且默认每用户每分钟 60 条限流会主导写入结果，本轮未纳入；压测脚本已按 internal 换票与 `/api/users/me` 更新，可在具备 k6 的目标环境执行。压测产生的临时接收端、脚本与 compose 栈在验证后已清理。

## 6. 关联验证记录

- Webhook 真实接收端（签名/退避/FAILED/告警）：5 次投递间隔约 2s、6s、30s、120s（调度轮询 2s），第 5 次失败后 outbox 置 `FAILED`、`retry_count=5`，`im_webhook_send_total{result="failure"}` 递增，`ImWebhookFailureOrBacklog` 告警 firing 并经 Alertmanager 投递到宿主机接收端。
- 媒体链路：MinIO 上传/下载、会话成员 200 / 非成员 403 / 匿名 401、Range 206、11 MB 应用 413、13 MB Nginx 413、语音时长校验均在真实 compose 栈验证，详见 `docs/implementation-plan.md` §8。
- Android 端到端（AVD Pixel_10_Pro_XL，Android 17）：换票登录、WS 实时消息、文字/图片/语音上传、后台通知点击、飞行模式断网重连 `afterSeq` 补拉均通过；图片 1200×1600 JPEG 24,205 B、语音 2,341 ms `audio/mp4` 12,654 B 均已写入 MinIO 并生成消息。
