package com.im.platform.sdk.internal

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.im.platform.sdk.model.ApiException
import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID

/**
 * 请求构造与错误转换的公共实现。
 */
internal object HttpSupport {

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    fun jsonBody(gson: Gson, body: Any): Pair<RequestBody, String> {
        val bytes = gson.toJson(body).toByteArray(StandardCharsets.UTF_8)
        return bytes.toRequestBody(JSON_MEDIA_TYPE) to digest(bytes)
    }

    fun digest(bytes: ByteArray): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes)
        return "sha-256=:" + Base64.getEncoder().encodeToString(hash) + ":"
    }

    fun idempotencyKey(prefix: String): String = prefix + "-" + UUID.randomUUID()

    suspend fun <T> call(block: suspend () -> T): T {
        return try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            throw e.toApiException()
        }
    }

    private fun HttpException.toApiException(): ApiException {
        val body = response()?.errorBody()?.string()
        val message = try {
            body?.let { JsonParser.parseString(it).asJsonObject.get("message")?.asString }
        } catch (_: Exception) {
            null
        }
        return ApiException(message?.takeIf { it.isNotBlank() } ?: "请求失败（${code()}）")
    }
}
