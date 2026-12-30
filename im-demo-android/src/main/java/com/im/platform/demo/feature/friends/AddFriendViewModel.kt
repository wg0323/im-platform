package com.im.platform.demo.feature.friends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.im.platform.demo.AppContainer
import com.im.platform.sdk.FriendRepository
import com.im.platform.sdk.UserRepository
import com.im.platform.sdk.model.UserDto
import com.im.platform.sdk.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AddFriendUiState {
    data object Idle : AddFriendUiState
    data object Loading : AddFriendUiState
    data class Ready(
        val users: List<UserDto>,
        val sendingId: String? = null,
        val message: String? = null,
    ) : AddFriendUiState

    data class Error(val message: String) : AddFriendUiState
}

class AddFriendViewModel(
    private val userRepository: UserRepository,
    private val friendRepository: FriendRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<AddFriendUiState>(AddFriendUiState.Idle)
    val state: StateFlow<AddFriendUiState> = _state.asStateFlow()

    fun search(keyword: String) {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) {
            _state.value = AddFriendUiState.Error(EMPTY_KEYWORD_MESSAGE)
            return
        }
        viewModelScope.launch {
            _state.value = AddFriendUiState.Loading
            try {
                _state.value = AddFriendUiState.Ready(userRepository.searchUsers(trimmed))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = AddFriendUiState.Error(e.toUserMessage(SEARCH_FAILED_MESSAGE))
            }
        }
    }

    fun sendRequest(userId: String) {
        val current = _state.value as? AddFriendUiState.Ready ?: return
        if (current.sendingId != null) {
            return
        }
        _state.value = current.copy(sendingId = userId, message = null)
        viewModelScope.launch {
            try {
                friendRepository.sendRequest(userId, null)
                _state.value = current.copy(sendingId = null, message = REQUEST_SENT_MESSAGE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = current.copy(sendingId = null, message = e.toUserMessage(ACTION_FAILED_MESSAGE))
            }
        }
    }

    companion object {
        private const val EMPTY_KEYWORD_MESSAGE = "请输入昵称或完整用户标识"
        private const val SEARCH_FAILED_MESSAGE = "搜索失败，请重试"
        private const val REQUEST_SENT_MESSAGE = "好友申请已发送"
        private const val ACTION_FAILED_MESSAGE = "发送失败，请重试"

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AddFriendViewModel(container.userRepository, container.friendRepository)
            }
        }
    }
}
