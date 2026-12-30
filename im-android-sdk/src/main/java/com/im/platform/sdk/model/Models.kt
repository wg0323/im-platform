package com.im.platform.sdk.model

/**
 * 统一响应体：code 为 0 表示成功。
 */
data class ApiEnvelope<T>(
    val code: Int = -1,
    val message: String? = null,
    val data: T? = null,
)

class ApiException(message: String) : Exception(message)

fun <T> ApiEnvelope<T>.requireData(): T {
    if (code != 0) {
        throw ApiException(message?.takeIf { it.isNotBlank() } ?: "请求失败（$code）")
    }
    return data ?: throw ApiException("响应缺少数据")
}

fun ApiEnvelope<*>.requireSuccess() {
    if (code != 0) {
        throw ApiException(message?.takeIf { it.isNotBlank() } ?: "请求失败（$code）")
    }
}

data class RefreshRequest(val refreshToken: String)

data class RefreshTokenResponse(
    val accessToken: String? = null,
    val accessExpiresIn: Long? = null,
    val refreshToken: String? = null,
    val refreshExpiresIn: Long? = null,
)

data class UserDto(
    val id: String? = null,
    val externalUserId: String? = null,
    val nickname: String? = null,
    val avatarUrl: String? = null,
    val signature: String? = null,
    val status: Int? = null,
    val createTime: String? = null,
)

data class MessageDto(
    val id: String? = null,
    val conversationId: String? = null,
    val seq: String? = null,
    val senderId: String? = null,
    val type: Int = 1,
    val content: String? = null,
    val clientMsgId: String? = null,
    val createTime: String? = null,
)

data class ConversationDto(
    val id: String? = null,
    val type: Int = 1,
    val title: String? = null,
    val avatarUrl: String? = null,
    val groupId: String? = null,
    val groupAvatarFileId: String? = null,
    val lastMessage: MessageDto? = null,
    val unread: Int = 0,
    val lastSeq: String? = null,
    val lastReadSeq: String? = null,
    val lastMessageTime: String? = null,
)

data class SingleConversationBody(val userId: String)

data class SendMessageBody(
    val conversationId: String,
    val type: Int = 1,
    val content: String,
    val clientMsgId: String,
)

data class MarkReadBody(val seq: Long)

data class MediaDto(
    val id: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Int? = null,
    val url: String? = null,
    val durationMs: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
)

data class FriendDto(
    val userId: String? = null,
    val nickname: String? = null,
    val avatarUrl: String? = null,
    val signature: String? = null,
    val remark: String? = null,
)

data class FriendRequestDto(
    val id: String? = null,
    val fromUser: UserDto? = null,
    val toUser: UserDto? = null,
    val applyMessage: String? = null,
    val status: Int = 0,
    val createTime: String? = null,
)

data class SendFriendRequestBody(
    val toUserId: String,
    val message: String? = null,
)

data class GroupMemberDto(
    val userId: String? = null,
    val nickname: String? = null,
    val avatarUrl: String? = null,
    val role: Int = 0,
)

data class GroupDto(
    val id: String? = null,
    val name: String? = null,
    val avatarFileId: String? = null,
    val ownerId: String? = null,
    val memberCount: Int = 0,
    val createTime: String? = null,
    val members: List<GroupMemberDto>? = null,
)

data class CreateGroupBody(
    val name: String,
    val memberIds: List<String>,
)

data class UpdateGroupBody(
    val name: String? = null,
    val avatarFileId: String? = null,
)

data class GroupMembersBody(val userIds: List<String>)

data class TransferOwnerBody(val newOwnerUserId: String)
