package com.im.platform.demo

import android.content.Context
import com.im.platform.demo.navigation.ChatTarget
import com.im.platform.demo.notification.MessageNotifier
import com.im.platform.sdk.ImSdk
import com.im.platform.sdk.ImSdkConfig
import com.im.platform.sdk.media.VoicePlayer
import com.im.platform.sdk.media.VoiceRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * demo 手写依赖容器：持有 SDK 实例与页面级共享状态。
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    val configStore = DemoConfigStore(appContext.getSharedPreferences("im_demo", Context.MODE_PRIVATE))

    private var activeHost: String = configStore.serverHost

    private val _sdkFlow = MutableStateFlow(buildSdk(activeHost))

    val sdkFlow: StateFlow<ImSdk> = _sdkFlow.asStateFlow()

    val sdk: ImSdk get() = _sdkFlow.value

    val sessionManager = DemoSessionManager(this)

    val activeConversation = MutableStateFlow<String?>(null)

    val pendingChat = MutableStateFlow<ChatTarget?>(null)

    val messageNotifier = MessageNotifier(
        context = appContext,
        conversationCache = { sdk.titleCache },
        activeConversation = activeConversation,
        myUserIdProvider = { sdk.tokenStore.current?.imUserId },
    )

    val voiceRecorder: VoiceRecorder by lazy { VoiceRecorder(appContext) }

    val voicePlayer: VoicePlayer by lazy { VoicePlayer(appContext, sdk.httpClient) }

    val chatRepository get() = sdk.chatRepository
    val friendRepository get() = sdk.friendRepository
    val groupRepository get() = sdk.groupRepository
    val userRepository get() = sdk.userRepository
    val mediaRepository get() = sdk.mediaRepository
    val chatSocket get() = sdk.socket
    val conversationStore get() = sdk.conversationStore
    val conversationCache get() = sdk.titleCache
    val localMessageStore get() = sdk.localMessageStore
    val syncManager get() = sdk.syncManager

    fun mediaUrl(fileId: String): String = sdk.mediaUrl(fileId)

    fun currentUserId(): String = sdk.tokenStore.current?.imUserId.orEmpty()

    /**
     * 切换服务器主机后重建 SDK（仅在未登录时调用）。
     */
    fun updateHost(host: String) {
        val normalized = host.trim()
        if (normalized.isEmpty() || normalized == activeHost) {
            return
        }
        activeHost = normalized
        configStore.serverHost = normalized
        _sdkFlow.value = buildSdk(normalized)
    }

    private fun buildSdk(host: String): ImSdk = ImSdk(
        context = appContext,
        config = ImSdkConfig(
            baseUrl = "http://$host:8080/",
            wsUrl = "ws://$host:8081/ws",
            enableHttpLogging = BuildConfig.DEBUG,
        ),
    )
}
