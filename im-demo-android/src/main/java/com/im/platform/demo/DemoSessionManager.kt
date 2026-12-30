package com.im.platform.demo

import com.google.gson.Gson
import com.im.platform.sdk.ImTokens
import com.im.platform.sdk.model.ApiEnvelope
import com.im.platform.sdk.model.ApiException
import com.im.platform.sdk.model.requireData
import com.im.platform.sdk.model.requireSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID

sealed interface DemoSessionState {
    data object Loading : DemoSessionState
    data object LoggedOut : DemoSessionState
    data class LoggedIn(val imUserId: String) : DemoSessionState
}

/**
 * demo 会话管理：登录时用开发机的 Internal API 同步用户并换取 IM 令牌，之后由 SDK 负责刷新与长连接。
 */
class DemoSessionManager(private val container: AppContainer) {

    private val _state = MutableStateFlow<DemoSessionState>(DemoSessionState.Loading)
    val state: StateFlow<DemoSessionState> = _state.asStateFlow()

    private val gson = Gson()

    suspend fun restore() {
        val tokens = try {
            container.sdk.tokenStore.load()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        _state.value = if (tokens != null) {
            DemoSessionState.LoggedIn(tokens.imUserId.orEmpty())
        } else {
            DemoSessionState.LoggedOut
        }
    }

    /**
     * 同步用户并换取令牌；host 变化时先重建 SDK。
     */
    suspend fun login(
        host: String,
        port: String,
        internalToken: String,
        externalUserId: String,
        nickname: String,
    ) {
        val normalizedHost = host.trim()
        val normalizedPort = port.trim()
        val normalizedToken = internalToken.trim()
        val normalizedExternalId = externalUserId.trim()
        val normalizedNickname = nickname.trim()
        if (normalizedHost.isEmpty() || normalizedPort.isEmpty() || normalizedToken.isEmpty()
            || normalizedExternalId.isEmpty() || normalizedNickname.isEmpty()
        ) {
            throw ApiException("请完整填写服务器地址、Internal Token、用户标识与昵称")
        }
        container.updateHost(normalizedHost)
        val api = DemoInternalApi.create("http://$normalizedHost:$normalizedPort/")
        val upsertBody = DemoUpsertRequest(normalizedExternalId, normalizedNickname)
        val upsertBytes = gson.toJson(upsertBody).toByteArray(StandardCharsets.UTF_8)
        val upsertResponse = api.upsert(
            internalToken = normalizedToken,
            idempotencyKey = "demo-upsert-" + UUID.randomUUID(),
            contentDigest = contentDigest(upsertBytes),
            body = upsertBody,
        )
        upsertResponse.requireSuccess()
        val tokenResponse = api.token(
            internalToken = normalizedToken,
            body = DemoTokenRequest(
                externalUserId = normalizedExternalId,
                clientType = CLIENT_TYPE,
                deviceId = container.configStore.deviceId(),
            ),
        )
        val token = tokenResponse.requireData()
        container.configStore.internalPort = normalizedPort
        container.configStore.internalToken = normalizedToken
        container.configStore.externalUserId = normalizedExternalId
        container.configStore.nickname = normalizedNickname
        container.sdk.tokenStore.save(
            ImTokens(
                accessToken = token.accessToken,
                refreshToken = token.refreshToken,
                accessExpiresAt = System.currentTimeMillis() + token.accessTokenExpiresIn * MILLIS_PER_SECOND,
                imUserId = token.imUserId,
            ),
        )
        _state.value = DemoSessionState.LoggedIn(token.imUserId)
    }

    suspend fun logout() {
        try {
            val response: ApiEnvelope<Any> = container.sdk.apiClient.api.logout()
            response.requireSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 登出接口失败仍清空本地令牌与会话。
        }
        container.sdk.socket.disconnect()
        container.sdk.clearLocalData()
        _state.value = DemoSessionState.LoggedOut
    }

    private fun contentDigest(bytes: ByteArray): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes)
        return "sha-256=:" + Base64.getEncoder().encodeToString(hash) + ":"
    }

    companion object {
        private const val CLIENT_TYPE = "android"
        private const val MILLIS_PER_SECOND = 1_000L
    }
}
