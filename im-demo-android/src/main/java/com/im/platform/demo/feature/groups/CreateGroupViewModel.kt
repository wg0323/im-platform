package com.im.platform.demo.feature.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.im.platform.demo.AppContainer
import com.im.platform.sdk.FriendRepository
import com.im.platform.sdk.GroupRepository
import com.im.platform.sdk.model.FriendDto
import com.im.platform.sdk.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreateGroupUiState(
    val loadingFriends: Boolean = true,
    val friends: List<FriendDto> = emptyList(),
    val name: String = "",
    val selectedIds: Set<String> = emptySet(),
    val submitting: Boolean = false,
    val message: String? = null,
    val createdGroupId: String? = null,
)

class CreateGroupViewModel(
    private val friendRepository: FriendRepository,
    private val groupRepository: GroupRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(CreateGroupUiState())
    val state: StateFlow<CreateGroupUiState> = _state.asStateFlow()

    init {
        loadFriends()
    }

    fun loadFriends() {
        viewModelScope.launch {
            _state.update { it.copy(loadingFriends = true) }
            try {
                val friends = friendRepository.friends()
                _state.update { it.copy(loadingFriends = false, friends = friends) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(loadingFriends = false, message = e.toUserMessage("加载好友失败"))
                }
            }
        }
    }

    fun onNameChange(name: String) {
        _state.update { it.copy(name = name) }
    }

    fun toggleMember(userId: String) {
        _state.update { current ->
            val selected = current.selectedIds.toMutableSet()
            if (!selected.add(userId)) {
                selected.remove(userId)
            }
            current.copy(selectedIds = selected)
        }
    }

    fun submit() {
        val current = _state.value
        if (current.submitting) {
            return
        }
        if (current.name.isBlank() || current.selectedIds.isEmpty()) {
            _state.update { it.copy(message = "请填写群名称并选择至少一位成员") }
            return
        }
        _state.update { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            try {
                val group = groupRepository.create(current.name.trim(), current.selectedIds.toList())
                _state.update {
                    it.copy(submitting = false, createdGroupId = group.id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(submitting = false, message = e.toUserMessage("创建群聊失败"))
                }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CreateGroupViewModel(container.friendRepository, container.groupRepository)
            }
        }
    }
}
