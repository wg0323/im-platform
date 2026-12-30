package com.im.platform.demo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.im.platform.sdk.SocketEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 应用级会话与长连接协调：登录后连接 WS、收到 ready 触发补拉、消息事件落本地缓存并通知。
 */
class DemoViewModel(private val container: AppContainer) : ViewModel() {

    val sessionState: StateFlow<DemoSessionState> = container.sessionManager.state

    private var connectedUserId: String? = null
    private var syncJob: Job? = null

    init {
        viewModelScope.launch {
            container.sessionManager.restore()
        }
        viewModelScope.launch {
            container.sessionManager.state.collect { state ->
                when (state) {
                    is DemoSessionState.LoggedIn -> {
                        if (state.imUserId != connectedUserId) {
                            connectedUserId = state.imUserId
                            syncJob?.cancel()
                            container.sdk.localMessageStore.clear()
                            container.sdk.conversationStore.load()
                            container.sdk.socket.connect()
                        }
                    }
                    DemoSessionState.LoggedOut -> {
                        connectedUserId = null
                        syncJob?.cancel()
                        container.sdk.socket.disconnect()
                        container.messageNotifier.cancelAll()
                    }
                    DemoSessionState.Loading -> Unit
                }
            }
        }
        viewModelScope.launch {
            container.sdkFlow.flatMapLatest { sdk ->
                sdk.socket.events.map { event -> sdk to event }
            }.collect { (sdk, event) ->
                when (event) {
                    is SocketEvent.MessageNew -> {
                        container.messageNotifier.notifyMessage(event)
                        sdk.localMessageStore.merge(event.conversationId, listOf(event.message))
                    }
                    is SocketEvent.Ready -> {
                        sdk.conversationStore.load()
                        triggerSync()
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun triggerSync() {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            try {
                container.sdk.syncManager.sync()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 补拉失败不打断连接，下次 ready 或进入会话页再补。
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { DemoViewModel(container) }
        }
    }
}
