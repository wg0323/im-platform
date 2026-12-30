package com.im.platform.sdk.media

import android.net.Uri
import com.im.platform.sdk.ApiService
import com.im.platform.sdk.internal.HttpSupport
import com.im.platform.sdk.model.MediaDto
import com.im.platform.sdk.model.requireData
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

/**
 * 媒体上传：图片先压缩，语音携带客户端记录的时长；聊天媒体必须绑定会话 ID。
 */
class MediaRepository(
    private val api: ApiService,
    private val imageCompressor: ImageCompressor,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    suspend fun prepareImage(uri: Uri): PreparedImage? = imageCompressor.compress(uri)

    suspend fun uploadImage(image: PreparedImage, conversationId: String?): MediaDto =
        upload(image.file, "image.jpg", IMAGE_MIME, TYPE_IMAGE, conversationId, null)

    suspend fun uploadVoice(file: File, durationMs: Int, conversationId: String): MediaDto =
        upload(file, "voice.m4a", VOICE_MIME, TYPE_VOICE, conversationId, durationMs)

    private suspend fun upload(
        file: File,
        fileName: String,
        mimeType: String,
        type: String,
        conversationId: String?,
        durationMs: Int?,
    ): MediaDto {
        val bytes = withContext(ioDispatcher) { file.readBytes() }
        val part = MultipartBody.Part.createFormData(
            name = "file",
            filename = fileName,
            body = bytes.toRequestBody(mimeType.toMediaType()),
        )
        return api.uploadMedia(
            idempotencyKey = HttpSupport.idempotencyKey("media"),
            contentDigest = HttpSupport.digest(bytes),
            type = type,
            conversationId = conversationId,
            durationMs = durationMs,
            file = part,
        ).requireData()
    }

    companion object {
        private const val IMAGE_MIME = "image/jpeg"
        private const val VOICE_MIME = "audio/mp4"
        private const val TYPE_IMAGE = "image"
        private const val TYPE_VOICE = "voice"
    }
}
