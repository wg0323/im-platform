package com.im.platform.sdk

import com.google.gson.Gson
import com.im.platform.sdk.model.ApiEnvelope
import com.im.platform.sdk.model.ConversationDto
import com.im.platform.sdk.model.FriendDto
import com.im.platform.sdk.model.FriendRequestDto
import com.im.platform.sdk.model.GroupDto
import com.im.platform.sdk.model.GroupMemberDto
import com.im.platform.sdk.model.MediaDto
import com.im.platform.sdk.model.MessageDto
import com.im.platform.sdk.model.UserDto
import kotlinx.coroutines.runBlocking
import okhttp3.MultipartBody
import okhttp3.RequestBody
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncManagerTest {

    @Test
    fun should_pullFromLocalWatermark_when_serverLastSeqAhead() = runBlocking {
        val api = FakeApi()
        api.conversationList = listOf(ConversationDto(id = "c1", lastSeq = "5"))
        api.pages = { _, afterSeq, _ ->
            if (afterSeq == "2") {
                listOf(message("m3", "3"), message("m4", "4"), message("m5", "5"))
            } else {
                emptyList()
            }
        }
        val store = LocalMessageStore().apply { mergeHistory("c1", listOf(message("m2", "2"))) }
        val manager = SyncManager(ChatRepository(api, Gson()), store)

        manager.sync()

        assertEquals(listOf("c1" to "2"), api.afterSeqRequests)
        assertEquals(listOf(200), api.limits)
        assertEquals(listOf("2", "3", "4", "5"), store.messages("c1").map { it.seq })
        assertEquals(5L, store.syncedSeq("c1"))
    }

    @Test
    fun should_pageUntilBatchSmallerThanLimit_when_gapLargerThanPage() = runBlocking {
        val api = FakeApi()
        api.conversationList = listOf(ConversationDto(id = "c1", lastSeq = "202"))
        api.pages = { _, afterSeq, _ ->
            when (afterSeq) {
                "1" -> (2..201).map { message("m$it", "$it") }
                "201" -> listOf(message("m202", "202"))
                else -> emptyList()
            }
        }
        val store = LocalMessageStore().apply { mergeHistory("c1", listOf(message("m1", "1"))) }
        val manager = SyncManager(ChatRepository(api, Gson()), store)

        manager.sync()

        assertEquals(listOf("c1" to "1", "c1" to "201"), api.afterSeqRequests)
        assertEquals(listOf(200, 200), api.limits)
        assertEquals(202, store.messages("c1").size)
        assertEquals(202L, store.syncedSeq("c1"))
    }

    @Test
    fun should_skipConversation_when_noLocalWatermark() = runBlocking {
        val api = FakeApi()
        api.conversationList = listOf(ConversationDto(id = "c1", lastSeq = "5"))
        val manager = SyncManager(ChatRepository(api, Gson()), LocalMessageStore())

        manager.sync()

        assertEquals(emptyList<Pair<String, String?>>(), api.afterSeqRequests)
    }

    @Test
    fun should_skipConversation_when_localAlreadyCaughtUp() = runBlocking {
        val api = FakeApi()
        api.conversationList = listOf(ConversationDto(id = "c1", lastSeq = "5"))
        val store = LocalMessageStore().apply { mergeHistory("c1", listOf(message("m5", "5"))) }
        val manager = SyncManager(ChatRepository(api, Gson()), store)

        manager.sync()

        assertEquals(emptyList<Pair<String, String?>>(), api.afterSeqRequests)
    }

    @Test
    fun should_pull_when_conversationLastSeqMissing() = runBlocking {
        val api = FakeApi()
        api.conversationList = listOf(ConversationDto(id = "c1", lastSeq = null))
        api.pages = { _, afterSeq, _ ->
            if (afterSeq == "1") listOf(message("m2", "2")) else emptyList()
        }
        val store = LocalMessageStore().apply { mergeHistory("c1", listOf(message("m1", "1"))) }
        val manager = SyncManager(ChatRepository(api, Gson()), store)

        manager.sync()

        assertEquals(listOf("1", "2"), store.messages("c1").map { it.seq })
    }

    @Test
    fun should_continueNextConversation_when_oneConversationFails() = runBlocking {
        val api = FakeApi()
        api.conversationList = listOf(
            ConversationDto(id = "c1", lastSeq = "5"),
            ConversationDto(id = "c2", lastSeq = "3"),
        )
        api.pages = { conversationId, afterSeq, _ ->
            if (conversationId == "c1") {
                throw IllegalStateException("network error")
            }
            if (afterSeq == "1") {
                listOf(message("c2m2", "2"), message("c2m3", "3"))
            } else {
                emptyList()
            }
        }
        val store = LocalMessageStore().apply {
            mergeHistory("c1", listOf(message("c1m1", "1")))
            mergeHistory("c2", listOf(message("c2m1", "1")))
        }
        val manager = SyncManager(ChatRepository(api, Gson()), store)

        manager.sync()

        assertEquals(listOf("1"), store.messages("c1").map { it.seq })
        assertEquals(1L, store.syncedSeq("c1"))
        assertEquals(listOf("1", "2", "3"), store.messages("c2").map { it.seq })
        assertEquals(3L, store.syncedSeq("c2"))
    }

    @Test
    fun should_stop_when_fullPageDoesNotAdvanceSeq() = runBlocking {
        val api = FakeApi()
        api.conversationList = listOf(ConversationDto(id = "c1", lastSeq = "5"))
        api.pages = { _, _, _ -> (1..200).map { message("m$it", "1") } }
        val store = LocalMessageStore().apply { mergeHistory("c1", listOf(message("m1", "1"))) }
        val manager = SyncManager(ChatRepository(api, Gson()), store)

        manager.sync()

        assertEquals(1, api.afterSeqRequests.size)
    }

    @Test
    fun should_fillGap_when_singleConversationSyncCalled() = runBlocking {
        val api = FakeApi()
        api.pages = { _, afterSeq, _ ->
            if (afterSeq == "1") listOf(message("m2", "2"), message("m3", "3")) else emptyList()
        }
        val store = LocalMessageStore().apply { mergeHistory("c1", listOf(message("m1", "1"))) }
        val manager = SyncManager(ChatRepository(api, Gson()), store)

        manager.syncConversation("c1")

        assertEquals(listOf("c1" to "1"), api.afterSeqRequests)
        assertEquals(3L, store.syncedSeq("c1"))
    }

    private fun message(id: String, seq: String): MessageDto =
        MessageDto(id = id, seq = seq, conversationId = "c1")

    private class FakeApi : ApiService {
        var conversationList: List<ConversationDto> = emptyList()
        val afterSeqRequests = mutableListOf<Pair<String, String?>>()
        val limits = mutableListOf<Int>()
        var pages: (String, String?, Int) -> List<MessageDto> = { _, _, _ -> emptyList() }

        override suspend fun conversations(): ApiEnvelope<List<ConversationDto>> =
            ApiEnvelope(code = 0, data = conversationList)

        override suspend fun messages(
            conversationId: String,
            beforeSeq: String?,
            afterSeq: String?,
            limit: Int,
        ): ApiEnvelope<List<MessageDto>> {
            afterSeqRequests += conversationId to afterSeq
            limits += limit
            return ApiEnvelope(code = 0, data = pages(conversationId, afterSeq, limit))
        }

        override suspend fun logout(): ApiEnvelope<Any> = error("unused")
        override suspend fun me(): ApiEnvelope<UserDto> = error("unused")
        override suspend fun searchUsers(keyword: String): ApiEnvelope<List<UserDto>> = error("unused")
        override suspend fun singleConversation(
            idempotencyKey: String,
            contentDigest: String,
            body: RequestBody,
        ): ApiEnvelope<ConversationDto> = error("unused")
        override suspend fun sendMessage(
            idempotencyKey: String,
            contentDigest: String,
            body: RequestBody,
        ): ApiEnvelope<MessageDto> = error("unused")
        override suspend fun markRead(
            conversationId: String,
            idempotencyKey: String,
            contentDigest: String,
            body: RequestBody,
        ): ApiEnvelope<Any> = error("unused")
        override suspend fun friends(): ApiEnvelope<List<FriendDto>> = error("unused")
        override suspend fun removeFriend(userId: String): ApiEnvelope<Any> = error("unused")
        override suspend fun sendFriendRequest(
            idempotencyKey: String,
            contentDigest: String,
            body: RequestBody,
        ): ApiEnvelope<Any> = error("unused")
        override suspend fun friendRequests(type: String): ApiEnvelope<List<FriendRequestDto>> = error("unused")
        override suspend fun acceptFriendRequest(idempotencyKey: String, id: String): ApiEnvelope<Any> =
            error("unused")
        override suspend fun rejectFriendRequest(idempotencyKey: String, id: String): ApiEnvelope<Any> =
            error("unused")
        override suspend fun uploadMedia(
            idempotencyKey: String,
            contentDigest: String,
            type: String,
            conversationId: String?,
            durationMs: Int?,
            file: MultipartBody.Part,
        ): ApiEnvelope<MediaDto> = error("unused")
        override suspend fun createGroup(
            idempotencyKey: String,
            contentDigest: String,
            body: RequestBody,
        ): ApiEnvelope<GroupDto> = error("unused")
        override suspend fun groupDetail(groupId: String): ApiEnvelope<GroupDto> = error("unused")
        override suspend fun updateGroup(
            groupId: String,
            idempotencyKey: String,
            contentDigest: String,
            body: RequestBody,
        ): ApiEnvelope<GroupDto> = error("unused")
        override suspend fun groupMembers(groupId: String): ApiEnvelope<List<GroupMemberDto>> = error("unused")
        override suspend fun addGroupMembers(
            groupId: String,
            idempotencyKey: String,
            contentDigest: String,
            body: RequestBody,
        ): ApiEnvelope<Any> = error("unused")
        override suspend fun removeGroupMember(groupId: String, userId: String): ApiEnvelope<Any> = error("unused")
        override suspend fun transferGroupOwner(
            groupId: String,
            idempotencyKey: String,
            contentDigest: String,
            body: RequestBody,
        ): ApiEnvelope<Any> = error("unused")
        override suspend fun dissolveGroup(groupId: String): ApiEnvelope<Any> = error("unused")
    }
}
