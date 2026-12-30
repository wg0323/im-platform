package com.im.platform.sdk

import com.google.gson.Gson
import com.im.platform.sdk.internal.HttpSupport
import com.im.platform.sdk.model.ConversationDto
import com.im.platform.sdk.model.ImageMessagePayload
import com.im.platform.sdk.model.MarkReadBody
import com.im.platform.sdk.model.MessageDto
import com.im.platform.sdk.model.MessageImage
import com.im.platform.sdk.model.SendMessageBody
import com.im.platform.sdk.model.SingleConversationBody
import com.im.platform.sdk.model.VoiceMessagePayload
import com.im.platform.sdk.model.requireData
import com.im.platform.sdk.model.requireSuccess

/**
 * 会话与消息数据访问：统一为写接口生成 Idempotency-Key 与 Content-Digest。
 */
class ChatRepository(
    private val api: ApiService,
    private val gson: Gson,
) {

    suspend fun conversations(): List<ConversationDto> =
        HttpSupport.call { api.conversations().requireData() }

    suspend fun openSingleConversation(userId: String): ConversationDto {
        val (body, digest) = HttpSupport.jsonBody(gson, SingleConversationBody(userId))
        return HttpSupport.call {
            api.singleConversation(
                idempotencyKey = HttpSupport.idempotencyKey("single"),
                contentDigest = digest,
                body = body,
            ).requireData()
        }
    }

    suspend fun messages(conversationId: String, beforeSeq: String? = null): List<MessageDto> =
        HttpSupport.call { api.messages(conversationId, beforeSeq, null, PAGE_SIZE).requireData() }

    suspend fun syncMessages(conversationId: String, afterSeq: Long, limit: Int): List<MessageDto> =
        HttpSupport.call {
            api.messages(
                conversationId = conversationId,
                beforeSeq = null,
                afterSeq = afterSeq.toString(),
                limit = limit,
            ).requireData()
        }

    suspend fun sendText(conversationId: String, text: String, clientMsgId: String): MessageDto =
        send(
            conversationId = conversationId,
            type = TYPE_TEXT,
            content = gson.toJson(mapOf("text" to text)),
            clientMsgId = clientMsgId,
        )

    suspend fun sendImages(
        conversationId: String,
        images: List<MessageImage>,
        text: String?,
        clientMsgId: String,
    ): MessageDto = send(
        conversationId = conversationId,
        type = TYPE_IMAGE,
        content = gson.toJson(ImageMessagePayload(images = images, text = text?.takeIf { it.isNotBlank() })),
        clientMsgId = clientMsgId,
    )

    suspend fun sendVoice(
        conversationId: String,
        fileId: String,
        durationMs: Int,
        clientMsgId: String,
    ): MessageDto = send(
        conversationId = conversationId,
        type = TYPE_VOICE,
        content = gson.toJson(VoiceMessagePayload(fileId = fileId, durationMs = durationMs)),
        clientMsgId = clientMsgId,
    )

    suspend fun markRead(conversationId: String, seq: Long) {
        val (body, digest) = HttpSupport.jsonBody(gson, MarkReadBody(seq))
        HttpSupport.call {
            api.markRead(
                conversationId = conversationId,
                idempotencyKey = HttpSupport.idempotencyKey("read"),
                contentDigest = digest,
                body = body,
            ).requireSuccess()
        }
    }

    private suspend fun send(
        conversationId: String,
        type: Int,
        content: String,
        clientMsgId: String,
    ): MessageDto {
        val payload = SendMessageBody(
            conversationId = conversationId,
            type = type,
            content = content,
            clientMsgId = clientMsgId,
        )
        val (body, digest) = HttpSupport.jsonBody(gson, payload)
        return HttpSupport.call {
            api.sendMessage(
                idempotencyKey = HttpSupport.idempotencyKey("msg"),
                contentDigest = digest,
                body = body,
            ).requireData()
        }
    }

    companion object {
        private const val PAGE_SIZE = 50
        private const val TYPE_TEXT = 1
        private const val TYPE_IMAGE = 2
        private const val TYPE_VOICE = 3
    }
}
