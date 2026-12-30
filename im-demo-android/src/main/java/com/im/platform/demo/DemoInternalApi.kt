package com.im.platform.demo

import com.im.platform.sdk.model.ApiEnvelope
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

data class DemoUpsertRequest(
    val externalUserId: String,
    val nickname: String,
)

data class DemoImUserId(val imUserId: String)

data class DemoTokenRequest(
    val externalUserId: String,
    val clientType: String,
    val deviceId: String,
)

data class DemoTokenResponse(
    val imUserId: String,
    val accessToken: String,
    val accessTokenExpiresIn: Long,
    val refreshToken: String,
    val refreshTokenExpiresIn: Long,
)

/**
 * demo 专用：直接调用 Internal API 同步测试用户并换取 IM 令牌。
 * 正式项目中该流程由业务后端完成，客户端不接触 Internal Token。
 */
interface DemoInternalApi {

    @POST("internal/users:upsert")
    suspend fun upsert(
        @Header("X-Internal-Token") internalToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("Content-Digest") contentDigest: String,
        @Body body: DemoUpsertRequest,
    ): ApiEnvelope<DemoImUserId>

    @POST("internal/auth/token")
    suspend fun token(
        @Header("X-Internal-Token") internalToken: String,
        @Body body: DemoTokenRequest,
    ): ApiEnvelope<DemoTokenResponse>

    companion object {
        fun create(baseUrl: String): DemoInternalApi {
            val client = okhttp3.OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
            return Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(DemoInternalApi::class.java)
        }
    }
}
