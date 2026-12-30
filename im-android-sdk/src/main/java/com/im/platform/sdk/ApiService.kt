package com.im.platform.sdk

import com.im.platform.sdk.model.ApiEnvelope
import com.im.platform.sdk.model.ConversationDto
import com.im.platform.sdk.model.CreateGroupBody
import com.im.platform.sdk.model.FriendDto
import com.im.platform.sdk.model.FriendRequestDto
import com.im.platform.sdk.model.GroupDto
import com.im.platform.sdk.model.GroupMembersBody
import com.im.platform.sdk.model.GroupMemberDto
import com.im.platform.sdk.model.MarkReadBody
import com.im.platform.sdk.model.MediaDto
import com.im.platform.sdk.model.MessageDto
import com.im.platform.sdk.model.RefreshRequest
import com.im.platform.sdk.model.RefreshTokenResponse
import com.im.platform.sdk.model.SingleConversationBody
import com.im.platform.sdk.model.TransferOwnerBody
import com.im.platform.sdk.model.UpdateGroupBody
import com.im.platform.sdk.model.UserDto
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {

    @POST("api/auth/logout")
    suspend fun logout(): ApiEnvelope<Any>

    @GET("api/users/me")
    suspend fun me(): ApiEnvelope<UserDto>

    @GET("api/users/search")
    suspend fun searchUsers(@Query("keyword") keyword: String): ApiEnvelope<List<UserDto>>

    @GET("api/conversations")
    suspend fun conversations(): ApiEnvelope<List<ConversationDto>>

    @POST("api/conversations/single")
    suspend fun singleConversation(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("Content-Digest") contentDigest: String,
        @Body body: RequestBody,
    ): ApiEnvelope<ConversationDto>

    @GET("api/conversations/{id}/messages")
    suspend fun messages(
        @Path("id") conversationId: String,
        @Query("beforeSeq") beforeSeq: String?,
        @Query("afterSeq") afterSeq: String?,
        @Query("limit") limit: Int,
    ): ApiEnvelope<List<MessageDto>>

    @POST("api/messages")
    suspend fun sendMessage(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("Content-Digest") contentDigest: String,
        @Body body: RequestBody,
    ): ApiEnvelope<MessageDto>

    @POST("api/conversations/{id}/read")
    suspend fun markRead(
        @Path("id") conversationId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("Content-Digest") contentDigest: String,
        @Body body: RequestBody,
    ): ApiEnvelope<Any>

    @GET("api/friends")
    suspend fun friends(): ApiEnvelope<List<FriendDto>>

    @DELETE("api/friends/{userId}")
    suspend fun removeFriend(@Path("userId") userId: String): ApiEnvelope<Any>

    @POST("api/friends/requests")
    suspend fun sendFriendRequest(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("Content-Digest") contentDigest: String,
        @Body body: RequestBody,
    ): ApiEnvelope<Any>

    @GET("api/friends/requests")
    suspend fun friendRequests(@Query("type") type: String): ApiEnvelope<List<FriendRequestDto>>

    @POST("api/friends/requests/{id}/accept")
    suspend fun acceptFriendRequest(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Path("id") id: String,
    ): ApiEnvelope<Any>

    @POST("api/friends/requests/{id}/reject")
    suspend fun rejectFriendRequest(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Path("id") id: String,
    ): ApiEnvelope<Any>

    @Multipart
    @POST("api/media")
    suspend fun uploadMedia(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("Content-Digest") contentDigest: String,
        @Query("type") type: String,
        @Query("conversationId") conversationId: String?,
        @Query("durationMs") durationMs: Int?,
        @Part file: MultipartBody.Part,
    ): ApiEnvelope<MediaDto>

    @POST("api/groups")
    suspend fun createGroup(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("Content-Digest") contentDigest: String,
        @Body body: RequestBody,
    ): ApiEnvelope<GroupDto>

    @GET("api/groups/{id}")
    suspend fun groupDetail(@Path("id") groupId: String): ApiEnvelope<GroupDto>

    @PUT("api/groups/{id}")
    suspend fun updateGroup(
        @Path("id") groupId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("Content-Digest") contentDigest: String,
        @Body body: RequestBody,
    ): ApiEnvelope<GroupDto>

    @GET("api/groups/{id}/members")
    suspend fun groupMembers(@Path("id") groupId: String): ApiEnvelope<List<GroupMemberDto>>

    @POST("api/groups/{id}/members")
    suspend fun addGroupMembers(
        @Path("id") groupId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("Content-Digest") contentDigest: String,
        @Body body: RequestBody,
    ): ApiEnvelope<Any>

    @DELETE("api/groups/{id}/members/{userId}")
    suspend fun removeGroupMember(
        @Path("id") groupId: String,
        @Path("userId") userId: String,
    ): ApiEnvelope<Any>

    @POST("api/groups/{id}/owner")
    suspend fun transferGroupOwner(
        @Path("id") groupId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("Content-Digest") contentDigest: String,
        @Body body: RequestBody,
    ): ApiEnvelope<Any>

    @DELETE("api/groups/{id}")
    suspend fun dissolveGroup(@Path("id") groupId: String): ApiEnvelope<Any>

    /**
     * 刷新接口独立客户端，避免请求拦截器与 401 重试共用同一条链路。
     */
    interface RefreshApi {

        @POST("api/auth/refresh")
        suspend fun refresh(@Body body: RefreshRequest): ApiEnvelope<RefreshTokenResponse>
    }
}
