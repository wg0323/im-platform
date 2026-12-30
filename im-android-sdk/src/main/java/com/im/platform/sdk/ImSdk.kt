package com.im.platform.sdk

import android.content.Context
import coil.ImageLoader
import com.im.platform.sdk.media.ImageCompressor
import com.im.platform.sdk.media.MediaRepository
import okhttp3.OkHttpClient

/**
 * im-android-sdk 入口：装配网络、令牌、仓库、本地缓存与长连接。
 * 每个进程创建一个实例，由宿主应用持有（禁止静态字段持有 Activity）。
 */
class ImSdk(context: Context, val config: ImSdkConfig) {

    private val appContext = context.applicationContext

    val tokenStore = ImTokenStore(appContext)

    val apiClient = ImApiClient(config, tokenStore)

    val gson = apiClient.gson

    val httpClient: OkHttpClient
        get() = apiClient.okHttpClient

    val chatRepository = ChatRepository(apiClient.api, gson)

    val friendRepository = FriendRepository(apiClient.api, gson)

    val userRepository = UserRepository(apiClient.api)

    val groupRepository = GroupRepository(apiClient.api, gson)

    private val imageCompressor = ImageCompressor(appContext, ImageLoader.Builder(appContext).build())

    val mediaRepository = MediaRepository(apiClient.api, imageCompressor)

    val conversationStore = ConversationStore(appContext, gson) { tokenStore.current?.imUserId }

    val localMessageStore = LocalMessageStore()

    val titleCache = ConversationTitleCache()

    val syncManager = SyncManager(chatRepository, localMessageStore)

    val socket = ChatSocket(
        gson = gson,
        tokenProvider = { forceRefresh -> apiClient.ensureValidAccessToken(forceRefresh) },
        hasSession = { tokenStore.current != null },
        onAuthFailure = { tokenStore.clear() },
        url = config.wsUrl,
    )

    /**
     * 媒体下载地址（需携带 Authorization 头访问）。
     */
    fun mediaUrl(fileId: String): String = apiClient.mediaUrl(fileId)

    /**
     * 清除本地缓存与令牌（登出或切换账号时调用）。
     */
    suspend fun clearLocalData() {
        conversationStore.clear()
        localMessageStore.clear()
        titleCache.clear()
        tokenStore.clear()
    }
}
