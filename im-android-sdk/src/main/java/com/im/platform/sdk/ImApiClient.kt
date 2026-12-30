package com.im.platform.sdk

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * REST 与媒体客户端：自动附加访问令牌，401 时刷新并重放一次。
 */
class ImApiClient(
    private val config: ImSdkConfig,
    val tokenStore: TokenStorage,
    onSessionExpired: suspend () -> Unit = {},
) {

    val gson: Gson = GsonBuilder().create()

    private val refreshApi: ApiService.RefreshApi = Retrofit.Builder()
        .baseUrl(config.baseUrl)
        .client(
            OkHttpClient.Builder()
                .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()
        )
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(ApiService.RefreshApi::class.java)

    val tokenRefresher = TokenRefresher(tokenStore, refreshApi, onSessionExpired)

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val token = tokenStore.current?.accessToken
            val request = if (token.isNullOrBlank()) {
                chain.request()
            } else {
                chain.request().newBuilder()
                    .header("Authorization", "Bearer $token")
                    .build()
            }
            chain.proceed(request)
        }
        .apply {
            if (config.enableHttpLogging) {
                addInterceptor(HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                })
            }
        }
        .authenticator(AuthAuthenticator(tokenStore, tokenRefresher))
        .build()

    val api: ApiService = Retrofit.Builder()
        .baseUrl(config.baseUrl)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(ApiService::class.java)

    fun mediaUrl(fileId: String): String = config.baseUrl + "api/media/" + fileId

    /**
     * 取可用的 access token；临近过期或强制时先刷新。
     */
    suspend fun ensureValidAccessToken(forceRefresh: Boolean = false): String? {
        val tokens = tokenStore.current ?: return null
        if (!forceRefresh && tokens.accessExpiresAt - System.currentTimeMillis() > EXPIRY_SKEW_MILLIS) {
            return tokens.accessToken
        }
        return tokenRefresher.refresh()?.accessToken
    }

    companion object {
        private const val CONNECT_TIMEOUT_SECONDS = 10L
        private const val READ_TIMEOUT_SECONDS = 20L
        private const val EXPIRY_SKEW_MILLIS = 60_000L
    }
}
