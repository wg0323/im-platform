package com.im.platform.sdk

import com.im.platform.sdk.model.ApiEnvelope
import com.im.platform.sdk.model.RefreshRequest
import com.im.platform.sdk.model.RefreshTokenResponse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class TokenRefresherTest {

    @Test
    fun should_rotateTokens_when_refreshSucceeds() = runBlocking {
        val storage = MemoryTokenStorage(
            ImTokens(accessToken = "old-access", refreshToken = "old-refresh", accessExpiresAt = 0L, imUserId = "u1"),
        )
        val api = FakeRefreshApi(
            ApiEnvelope(
                code = 0,
                data = RefreshTokenResponse(
                    accessToken = "new-access",
                    accessExpiresIn = 1800L,
                    refreshToken = "new-refresh",
                    refreshExpiresIn = 604800L,
                ),
            ),
        )
        val refresher = TokenRefresher(storage, api)

        val updated = refresher.refresh()

        assertEquals("new-access", updated?.accessToken)
        assertEquals("new-refresh", storage.current?.refreshToken)
        assertEquals("u1", storage.current?.imUserId)
        assertTrue((storage.current?.accessExpiresAt ?: 0L) > System.currentTimeMillis())
    }

    @Test
    fun should_clearTokensAndNotify_when_refreshReturnsUnauthorizedCode() = runBlocking {
        val storage = MemoryTokenStorage(
            ImTokens(accessToken = "a", refreshToken = "r", accessExpiresAt = 0L),
        )
        var expired = false
        val api = FakeRefreshApi(ApiEnvelope(code = 40100, message = "会话已失效"))
        val refresher = TokenRefresher(storage, api) { expired = true }

        val updated = refresher.refresh()

        assertNull(updated)
        assertNull(storage.current)
        assertTrue(expired)
    }

    @Test
    fun should_keepTokens_when_refreshFailsByNetwork() = runBlocking {
        val storage = MemoryTokenStorage(
            ImTokens(accessToken = "a", refreshToken = "r", accessExpiresAt = 0L),
        )
        var expired = false
        val refresher = TokenRefresher(storage, FakeRefreshApi(error = IOException("timeout"))) {
            expired = true
        }

        assertNull(refresher.refresh())
        assertEquals("r", storage.current?.refreshToken)
        assertFalse(expired)
    }

    private class MemoryTokenStorage(initial: ImTokens?) : TokenStorage {
        override var current: ImTokens? = initial
        override suspend fun save(tokens: ImTokens) {
            current = tokens
        }

        override suspend fun clear() {
            current = null
        }
    }

    private class FakeRefreshApi(
        private val response: ApiEnvelope<RefreshTokenResponse>? = null,
        private val error: Exception? = null,
    ) : ApiService.RefreshApi {
        override suspend fun refresh(body: RefreshRequest): ApiEnvelope<RefreshTokenResponse> {
            error?.let { throw it }
            return response ?: error("response missing")
        }
    }
}
