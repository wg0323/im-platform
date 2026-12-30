package com.im.platform.sdk

import com.google.gson.Gson
import com.im.platform.sdk.internal.HttpSupport
import com.im.platform.sdk.model.CreateGroupBody
import com.im.platform.sdk.model.GroupDto
import com.im.platform.sdk.model.GroupMembersBody
import com.im.platform.sdk.model.GroupMemberDto
import com.im.platform.sdk.model.TransferOwnerBody
import com.im.platform.sdk.model.UpdateGroupBody
import com.im.platform.sdk.model.requireData
import com.im.platform.sdk.model.requireSuccess

/**
 * 群组数据访问：建群、群详情、成员管理、群资料、转让与解散。
 */
class GroupRepository(
    private val api: ApiService,
    private val gson: Gson,
) {

    suspend fun detail(groupId: String): GroupDto =
        HttpSupport.call { api.groupDetail(groupId).requireData() }

    suspend fun members(groupId: String): List<GroupMemberDto> =
        HttpSupport.call { api.groupMembers(groupId).requireData() }

    suspend fun create(name: String, memberIds: List<String>): GroupDto {
        val (body, digest) = HttpSupport.jsonBody(gson, CreateGroupBody(name, memberIds))
        return HttpSupport.call {
            api.createGroup(
                idempotencyKey = HttpSupport.idempotencyKey("group-create"),
                contentDigest = digest,
                body = body,
            ).requireData()
        }
    }

    suspend fun updateProfile(groupId: String, name: String?, avatarFileId: String?): GroupDto {
        val (body, digest) = HttpSupport.jsonBody(gson, UpdateGroupBody(name, avatarFileId))
        return HttpSupport.call {
            api.updateGroup(
                groupId = groupId,
                idempotencyKey = HttpSupport.idempotencyKey("group-update"),
                contentDigest = digest,
                body = body,
            ).requireData()
        }
    }

    suspend fun addMembers(groupId: String, userIds: List<String>) {
        val (body, digest) = HttpSupport.jsonBody(gson, GroupMembersBody(userIds))
        HttpSupport.call {
            api.addGroupMembers(
                groupId = groupId,
                idempotencyKey = HttpSupport.idempotencyKey("group-add"),
                contentDigest = digest,
                body = body,
            ).requireSuccess()
        }
    }

    suspend fun removeMember(groupId: String, userId: String) {
        HttpSupport.call { api.removeGroupMember(groupId, userId).requireSuccess() }
    }

    suspend fun transferOwner(groupId: String, newOwnerUserId: String) {
        val (body, digest) = HttpSupport.jsonBody(gson, TransferOwnerBody(newOwnerUserId))
        HttpSupport.call {
            api.transferGroupOwner(
                groupId = groupId,
                idempotencyKey = HttpSupport.idempotencyKey("group-owner"),
                contentDigest = digest,
                body = body,
            ).requireSuccess()
        }
    }

    suspend fun dissolve(groupId: String) {
        HttpSupport.call { api.dissolveGroup(groupId).requireSuccess() }
    }
}
