package com.im.platform.demo.feature.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.im.platform.demo.AppContainer
import com.im.platform.demo.DemoSessionManager
import com.im.platform.sdk.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LoginForm(
    val host: String,
    val port: String,
    val internalToken: String,
    val externalUserId: String,
    val nickname: String,
)

sealed interface LoginStatus {
    data object Idle : LoginStatus
    data object Submitting : LoginStatus
    data class Error(val message: String) : LoginStatus
}

/**
 * demo 登录：填写开发机地址、Internal Token 与测试用户信息，换取 IM 令牌后进入会话列表。
 */
class LoginViewModel(
    private val sessionManager: DemoSessionManager,
    container: AppContainer,
) : ViewModel() {

    private val _form = MutableStateFlow(
        LoginForm(
            host = container.configStore.serverHost,
            port = container.configStore.internalPort,
            internalToken = container.configStore.internalToken,
            externalUserId = container.configStore.externalUserId,
            nickname = container.configStore.nickname,
        ),
    )
    val form: StateFlow<LoginForm> = _form.asStateFlow()

    private val _status = MutableStateFlow<LoginStatus>(LoginStatus.Idle)
    val status: StateFlow<LoginStatus> = _status.asStateFlow()

    fun updateForm(transform: (LoginForm) -> LoginForm) {
        _form.value = transform(_form.value)
        if (_status.value is LoginStatus.Error) {
            _status.value = LoginStatus.Idle
        }
    }

    fun submit() {
        if (_status.value is LoginStatus.Submitting) {
            return
        }
        _status.value = LoginStatus.Submitting
        val current = _form.value
        viewModelScope.launch {
            try {
                sessionManager.login(
                    host = current.host,
                    port = current.port,
                    internalToken = current.internalToken,
                    externalUserId = current.externalUserId,
                    nickname = current.nickname,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _status.value = LoginStatus.Error(e.toUserMessage("登录失败，请检查服务器地址与 Internal Token"))
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { LoginViewModel(container.sessionManager, container) }
        }
    }
}
