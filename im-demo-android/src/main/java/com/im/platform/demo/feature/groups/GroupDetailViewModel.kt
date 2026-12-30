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
import com.im.platform.sdk.model.GroupDto
import com.im.platform.sdk.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface GroupDetailUiState {
    data object Loading : GroupDetailUiState
    data class Error(val message: String) : GroupDetailUiState
    data class Ready(
        val group: GroupDto,
        val friendsToAdd: List<FriendDto>,
        val submitting: Boolean = false,
        val message: String? = null,
        val closed: Boolean = false,
    ) : GroupDetailUiState
}

class GroupDetailViewModel(
    private val groupId: String,
    private val myUserId: String,
    private val friendRepository: FriendRepository,
    private val groupRepository: GroupRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<GroupDetailUiState>(GroupDetailUiState.Loading)
    val state: StateFlow<GroupDetailUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    fun rename(name: String) = runAction(successMessage = "群名称已更新") {
        groupRepository.updateProfile(groupId, name.trim(), null)
    }

    fun addMembers(userIds: List<String>) {
        if (userIds.isEmpty()) {
            return
        }
        runAction(successMessage = "已添加成员") { groupRepository.addMembers(groupId, userIds) }
    }

    fun removeMember(userId: String, leavingSelf: Boolean = false) = runAction(
        successMessage = if (leavingSelf) "已退出群聊" else "已移出成员",
        closeOnSuccess = leavingSelf,
    ) {
        groupRepository.removeMember(groupId, userId)
    }

    fun transferOwner(newOwnerUserId: String) = runAction(successMessage = "已转让群主") {
        groupRepository.transferOwner(groupId, newOwnerUserId)
    }

    fun dissolve() = runAction(successMessage = "群已解散", closeOnSuccess = true) {
        groupRepository.dissolve(groupId)
    }

    private fun runAction(successMessage: String, closeOnSuccess: Boolean = false, action: suspend () -> Unit) {
        val current = _state.value as? GroupDetailUiState.Ready ?: return
        if (current.submitting) {
            return
        }
        _state.value = current.copy(submitting = true, message = null)
        viewModelScope.launch {
            try {
                action()
                if (closeOnSuccess) {
                    _state.value = current.copy(submitting = false, closed = true, message = successMessage)
                } else {
                    load(message = successMessage)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = current.copy(submitting = false, message = e.toUserMessage("操作失败，请重试"))
            }
        }
    }

    private fun load(message: String? = null) {
        viewModelScope.launch {
            if (_state.value !is GroupDetailUiState.Ready) {
                _state.value = GroupDetailUiState.Loading
            }
            try {
                val result = coroutineScope {
                    val group = async { groupRepository.detail(groupId) }
                    val friends = async { friendRepository.friends() }
                    group.await() to friends.await()
                }
                val (group, friends) = result
                val memberIds = group.members.orEmpty().mapNotNull { it.userId }.toSet()
                _state.value = GroupDetailUiState.Ready(
                    group = group,
                    friendsToAdd = friends.filter { it.userId != null && it.userId !in memberIds },
                    message = message,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = GroupDetailUiState.Error(e.toUserMessage("加载群信息失败"))
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, groupId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                GroupDetailViewModel(
                    groupId = groupId,
                    myUserId = container.currentUserId(),
                    friendRepository = container.friendRepository,
                    groupRepository = container.groupRepository,
                )
            }
        }
    }
}
