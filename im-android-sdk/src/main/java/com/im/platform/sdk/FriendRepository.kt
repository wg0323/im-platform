package com.im.platform.sdk

import com.google.gson.Gson
import com.im.platform.sdk.internal.HttpSupport
import com.im.platform.sdk.model.FriendDto
import com.im.platform.sdk.model.FriendRequestDto
import com.im.platform.sdk.model.SendFriendRequestBody
import com.im.platform.sdk.model.requireData
import com.im.platform.sdk.model.requireSuccess

/**
 * 好友数据访问：好友列表、申请与解除。
 */
class FriendRepository(
    private val api: ApiService,
    private val gson: Gson,
) {

    suspend fun friends(): List<FriendDto> =
        HttpSupport.call { api.friends().requireData() }

    suspend fun removeFriend(userId: String) {
        HttpSupport.call { api.removeFriend(userId).requireSuccess() }
    }

    suspend fun sendRequest(toUserId: String, message: String?) {
        val body = SendFriendRequestBody(toUserId, message?.takeIf { it.isNotBlank() })
        val (requestBody, digest) = HttpSupport.jsonBody(gson, body)
        HttpSupport.call {
            api.sendFriendRequest(
                idempotencyKey = HttpSupport.idempotencyKey("friend-request"),
                contentDigest = digest,
                body = requestBody,
            ).requireSuccess()
        }
    }

    suspend fun requests(type: String): List<FriendRequestDto> =
        HttpSupport.call { api.friendRequests(type).requireData() }

    suspend fun accept(requestId: String) {
        HttpSupport.call {
            api.acceptFriendRequest(HttpSupport.idempotencyKey("friend-accept"), requestId).requireSuccess()
        }
    }

    suspend fun reject(requestId: String) {
        HttpSupport.call {
            api.rejectFriendRequest(HttpSupport.idempotencyKey("friend-reject"), requestId).requireSuccess()
        }
    }
}
