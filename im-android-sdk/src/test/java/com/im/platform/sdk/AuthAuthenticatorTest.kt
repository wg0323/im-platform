package com.im.platform.sdk

import com.im.platform.sdk.model.ApiEnvelope
import com.im.platform.sdk.model.RefreshRequest
import com.im.platform.sdk.model.RefreshTokenResponse
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AuthAuthenticatorTest {

    private val storage = object : TokenStorage {
        override var current: ImTokens? = ImTokens(
            accessToken = "old-access",
            refreshToken = "old-refresh",
            accessExpiresAt = System.currentTimeMillis() + 60_000L,
            imUserId = "u1",
        )

        override suspend fun save(tokens: ImTokens) {
            current = tokens
        }

        override suspend fun clear() {
            current = null
        }
    }

    private val refreshApi = object : ApiService.RefreshApi {
        override suspend fun refresh(body: RefreshRequest): ApiEnvelope<RefreshTokenResponse> =
            ApiEnvelope(
                code = 0,
                data = RefreshTokenResponse(
                    accessToken = "new-access",
                    accessExpiresIn = 1800L,
                    refreshToken = "new-refresh",
                    refreshExpiresIn = 604800L,
                ),
            )
    }

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun should_refreshAndRetryOnce_when_response401() {
        server.enqueue(MockResponse().setResponseCode(401).setBody("{\"code\":40100,\"message\":\"expired\"}"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"code\":0,\"message\":\"ok\",\"data\":null}"))
        val refresher = TokenRefresher(storage, refreshApi)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val token = storage.current?.accessToken
                val request = if (token == null) chain.request() else chain.request().newBuilder()
                    .header("Authorization", "Bearer $token").build()
                chain.proceed(request)
            }
            .authenticator(AuthAuthenticator(storage, refresher))
            .build()

        client.newCall(Request.Builder().url(server.url("/api/test")).build()).execute().use { response ->
            assertEquals(200, response.code)
            assertTrue(server.requestCount == 2)
        }

        val first = server.takeRequest()
        assertEquals("Bearer old-access", first.getHeader("Authorization"))
        val second = server.takeRequest()
        assertEquals("Bearer new-access", second.getHeader("Authorization"))
        assertEquals("new-refresh", storage.current?.refreshToken)
    }

    @Test
    fun should_notRetry_when_refreshPathReturns401() {
        server.enqueue(MockResponse().setResponseCode(401).setBody("{\"code\":40100,\"message\":\"expired\"}"))
        val refresher = TokenRefresher(storage, refreshApi)
        val client = OkHttpClient.Builder()
            .authenticator(AuthAuthenticator(storage, refresher))
            .build()

        client.newCall(Request.Builder().url(server.url("/api/auth/refresh")).build()).execute().use { response ->
            assertEquals(401, response.code)
            assertEquals(1, server.requestCount)
        }
    }
}
