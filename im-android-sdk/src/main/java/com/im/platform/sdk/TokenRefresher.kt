package com.im.platform.sdk

import com.google.gson.JsonParser
import com.im.platform.sdk.model.ApiException
import com.im.platform.sdk.model.RefreshRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

/**
 * refresh token 单飞刷新：成功写回新 token 对。
 * 只有服务端明确判定凭证失效（HTTP 401 或业务码 40100）时清空令牌并回调会话失效；
 * 网络错误、5xx、限流保留本地令牌。
 */
class TokenRefresher(
    private val tokenStore: TokenStorage,
    private val refreshApi: ApiService.RefreshApi,
    private val onSessionExpired: suspend () -> Unit = {},
) {

    private val mutex = Mutex()

    suspend fun refresh(expectedRefreshToken: String? = null): ImTokens? = mutex.withLock {
        val tokens = tokenStore.current ?: return@withLock null
        if (expectedRefreshToken != null && tokens.refreshToken != expectedRefreshToken) {
            return@withLock tokens
        }
        val response = try {
            refreshApi.refresh(RefreshRequest(tokens.refreshToken))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code() == HTTP_UNAUTHORIZED) {
                expireSession()
            }
            return@withLock null
        } catch (_: Exception) {
            return@withLock null
        }
        if (response.code != 0) {
            if (response.code == CODE_UNAUTHORIZED) {
                expireSession()
            }
            return@withLock null
        }
        val data = response.data
        if (data?.accessToken == null || data.refreshToken == null) {
            return@withLock null
        }
        val updated = tokens.copy(
            accessToken = data.accessToken,
            refreshToken = data.refreshToken,
            accessExpiresAt = System.currentTimeMillis() + (data.accessExpiresIn ?: 0L) * MILLIS_PER_SECOND,
        )
        tokenStore.save(updated)
        updated
    }

    fun refreshBlocking(expectedRefreshToken: String? = null): Boolean =
        runBlocking { refresh(expectedRefreshToken) != null }

    /**
     * 清空本地令牌并通知业务侧会话已失效，供刷新失败与 401 重试失败使用。
     */
    suspend fun expireSession() {
        tokenStore.clear()
        try {
            onSessionExpired()
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiException) {
            // 业务回调失败不影响令牌清理。
        }
    }

    companion object {
        private const val HTTP_UNAUTHORIZED = 401
        private const val CODE_UNAUTHORIZED = 40100
        private const val MILLIS_PER_SECOND = 1_000L
    }
}
