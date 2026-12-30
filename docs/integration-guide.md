# im-platform 接入说明

> 读者：业务后端与 Android 开发者。读完可按步骤把 IM 接入项目，并用清单完成联调验收。

## 1. 部署与初始化

1. 在 `deploy/` 准备 `.env`（参考 `.env.example`），启动编排或单独部署 `im-server`。
2. 对业务 MySQL 执行 `db/schema.sql`；业务系统如需读写隔离，可为 IM 单独建库并只授权 `im_*` 表。
3. 记录业务后端要访问的 Internal 地址：单实例 `http://<内网IP>:18080`；多实例配置实例地址列表（`im-client-java` 自动按顺序故障转移）。

## 2. 业务后端接入步骤

1. **用户同步**：用户创建或资料变更后调用 `POST /internal/users:upsert`（字段 `externalUserId`、`nickname`、`avatarUrl`）。`externalUserId` 必须稳定且全局唯一；用户被删除后再次同步会恢复为正常用户并沿用原 `imUserId`。
2. **换票**：客户端进入聊天前，业务后端调用 `POST /internal/auth/token`（`externalUserId`、`clientType`、`deviceId`），把返回的 `accessToken`、`refreshToken` 及过期秒数下发给客户端。同一 `(externalUserId, clientType, deviceId)` 重复换票会轮换同一设备会话。
3. **关系管理**：业务侧可调用好友与群组接口建立/解除关系（`PUT/DELETE /internal/friends`、`POST /internal/groups` 等）；写接口必须带 `Idempotency-Key` 与 `Content-Digest`，`im-client-java` 已自动处理。
4. **用户回收**：业务删除用户时调用 `DELETE /internal/users/{externalUserId}`，可选 `purge=true` 清理消息与会话成员、`transferOwnerTo` 指定群主转交对象。
5. **Webhook 接收端**：启用 `IM_WEBHOOK_ENABLED=true` 并配置 `IM_WEBHOOK_URL`、`IM_WEBHOOK_SECRET`；接收端按第 4 节验签与幂等，失败可用导出接口对账。

## 3. Android 接入要点

- 集成 `im-android-sdk`：业务后端换票后把令牌写入 SDK 的 `ImTokenStore`，之后由 SDK 自动附加 `Authorization`、401 时刷新并重放一次：

```kotlin
val sdk = ImSdk(
    context = applicationContext,
    config = ImSdkConfig(
        baseUrl = "http://<host>:8080/",
        wsUrl = "ws://<host>:8081/ws",
        enableHttpLogging = BuildConfig.DEBUG,
    ),
)
sdk.tokenStore.save(
    ImTokens(
        accessToken = token.accessToken,
        refreshToken = token.refreshToken,
        accessExpiresAt = System.currentTimeMillis() + token.accessTokenExpiresIn * 1000,
        imUserId = token.imUserId,
    ),
)
sdk.socket.connect() // 收到 ready 后调用 sdk.syncManager.sync() 按会话 afterSeq 补拉
```

- `im-demo-android` 仅用于联调：在登录页填写开发机地址、Internal 端口、Internal Token 与测试用户，demo 直接调用 Internal API 同步用户并换票；正式 App 不接触 Internal Token。
- 客户端请求 `/api/**` 带 `Authorization: Bearer <accessToken>`，WS 握手 `ws://<host>:8081/ws` 同样带该请求头。
- access token 30 分钟过期；收到 401 时用 refresh token 调 `POST /api/auth/refresh`（旧 refresh token 30 秒宽限期内可重试），刷新失败则回到业务后端重新换票。
- 断线重连带 1~30 秒随机抖动；重连成功、切前台时遍历会话列表，用本地最大 `seq` 调 `GET /api/conversations/{id}/messages?afterSeq=` 补齐。
- 发送消息带 `clientMsgId`（同一会话内幂等）；媒体先调 `POST /api/media`（聊天媒体必传 `conversationId`，语音必传 `durationMs`）再把返回的媒体 ID 拼进消息 `content`。
- WS 事件：`message.new`（含 `type=4` 系统消息）、`conversation.changed`、`friend.request`、`friend.changed`、`group.changed`、`error`；`error` 帧后连接可能被关闭（会话被撤销）。

## 4. Webhook 验签与幂等

- 请求头：`X-IM-Event-Id`、`X-IM-Timestamp`（毫秒）、`X-IM-Signature`。
- 签名：`HMAC-SHA256(secret, timestamp + "." + 原始请求体)` 的十六进制小写；校验时间戳偏差不超过 5 分钟。
- 幂等：以 `X-IM-Event-Id` 去重；重复投递不影响业务状态。
- 失败重试：1 秒、5 秒、30 秒、2 分钟、10 分钟共 5 次，仍失败标记 `FAILED` 并触发告警；业务侧可用 `/internal/groups`、`/internal/groups/{groupId}/members`、`/internal/friends/export` 游标对账。

## 5. 联调验收清单

- [ ] 同步两个用户 → 换票成功 → 客户端 `GET /api/users/me` 返回同步的昵称与头像 URL。
- [ ] 客户端建群、拉人、踢人、退群、转让、解散；系统消息 `type=4` 可见。
- [ ] 文字、图片、语音消息收发；非会话成员下载媒体返回 403；超过 10 MB 上传返回 400。
- [ ] 断网重连或切前台后，按 `afterSeq` 补齐离线期间消息。
- [ ] refresh token 轮换成功；宽限期外重放旧 refresh token 返回 401 且设备会话失效。
- [ ] 禁用或删除用户后：旧令牌立即 401、已连 WS 收到 `error` 并断开、新换票被拒。
- [ ] 公网经 Nginx 访问 `/internal/**`、`/actuator/**` 均返回 404；携带 `X-Internal-Token` 访问实例 18080 正常。
- [ ] Webhook 接收端验签通过；多实例运行时同一 `eventId` 不重复投递；停掉接收端后按退避重试并最终告警。
- [ ] 两实例下停止一个实例：其消费组被清理、无长期 pending，客户端重连后消息完整。
