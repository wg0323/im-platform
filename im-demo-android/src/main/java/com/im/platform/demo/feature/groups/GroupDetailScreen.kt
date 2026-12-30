package com.im.platform.demo.feature.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.im.platform.demo.AppContainer
import com.im.platform.demo.R
import com.im.platform.demo.ui.components.AvatarCatalog
import com.im.platform.demo.ui.components.DarkBackHeader
import com.im.platform.demo.ui.components.StatusBarAppearance
import com.im.platform.demo.ui.components.UserAvatar
import com.im.platform.demo.ui.theme.Ink
import com.im.platform.demo.ui.theme.LightDivider
import com.im.platform.demo.ui.theme.TextSecondary
import com.im.platform.demo.ui.theme.UnreadRed
import com.im.platform.sdk.model.FriendDto
import com.im.platform.sdk.model.GroupDto

@Composable
fun GroupDetailRoute(
    container: AppContainer,
    groupId: String,
    title: String,
    onBack: () -> Unit,
) {
    val viewModel: GroupDetailViewModel = viewModel(
        key = "group-$groupId",
        factory = GroupDetailViewModel.factory(container, groupId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect((state as? GroupDetailUiState.Ready)?.closed) {
        if ((state as? GroupDetailUiState.Ready)?.closed == true) {
            onBack()
        }
    }
    StatusBarAppearance(useLightIcons = true)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink),
    ) {
        DarkBackHeader(title = title, onBack = onBack)
        GroupDetailScreen(
            state = state,
            myUserId = container.currentUserId(),
            onRetry = viewModel::retry,
            onRename = viewModel::rename,
            onAddMembers = viewModel::addMembers,
            onRemoveMember = { userId -> viewModel.removeMember(userId) },
            onTransferOwner = viewModel::transferOwner,
            onDissolve = viewModel::dissolve,
            onLeave = { viewModel.removeMember(container.currentUserId(), leavingSelf = true) },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.White),
        )
    }
}

@Composable
fun GroupDetailScreen(
    state: GroupDetailUiState,
    myUserId: String,
    onRetry: () -> Unit,
    onRename: (String) -> Unit,
    onAddMembers: (List<String>) -> Unit,
    onRemoveMember: (String) -> Unit,
    onTransferOwner: (String) -> Unit,
    onDissolve: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        GroupDetailUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(strokeWidth = 2.dp)
        }

        is GroupDetailUiState.Error -> Column(
            modifier = modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(text = state.message, color = TextSecondary)
            TextButton(onClick = onRetry) { Text(text = stringResource(R.string.retry)) }
        }

        is GroupDetailUiState.Ready -> GroupDetailContent(
            state = state,
            myUserId = myUserId,
            onRename = onRename,
            onAddMembers = onAddMembers,
            onRemoveMember = onRemoveMember,
            onTransferOwner = onTransferOwner,
            onDissolve = onDissolve,
            onLeave = onLeave,
            modifier = modifier,
        )
    }
}

@Composable
private fun GroupDetailContent(
    state: GroupDetailUiState.Ready,
    myUserId: String,
    onRename: (String) -> Unit,
    onAddMembers: (List<String>) -> Unit,
    onRemoveMember: (String) -> Unit,
    onTransferOwner: (String) -> Unit,
    onDissolve: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val group = state.group
    val isOwner = group.ownerId == myUserId
    var showRename by rememberSaveable { mutableStateOf(false) }
    var showAddMembers by rememberSaveable { mutableStateOf(false) }
    var showDissolve by rememberSaveable { mutableStateOf(false) }
    var showLeave by rememberSaveable { mutableStateOf(false) }
    var renameText by rememberSaveable { mutableStateOf(group.name.orEmpty()) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = group.name.orEmpty(),
                fontSize = 18.sp,
                modifier = Modifier.weight(1f),
            )
            if (isOwner) {
                OutlinedButton(onClick = {
                    renameText = group.name.orEmpty()
                    showRename = true
                }) { Text(text = stringResource(R.string.group_rename)) }
            }
        }
        if (state.message != null) {
            Text(text = state.message, color = UnreadRed, fontSize = 13.sp)
        }
        HorizontalDivider(color = LightDivider)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.group_members_title) + "（" + group.memberCount + "）",
                fontSize = 15.sp,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = { showAddMembers = true }, enabled = state.friendsToAdd.isNotEmpty()) {
                Text(text = stringResource(R.string.group_add_member))
            }
        }
        group.members.orEmpty().forEach { member ->
            val memberId = member.userId ?: return@forEach
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            ) {
                UserAvatar(
                    avatarUrl = member.avatarUrl,
                    fallbackRes = AvatarCatalog.forTitle(member.nickname, false),
                    size = 40.dp,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = member.nickname?.takeIf { it.isNotBlank() } ?: memberId)
                    if (member.role == ROLE_OWNER) {
                        Text(text = stringResource(R.string.group_owner), color = TextSecondary, fontSize = 12.sp)
                    }
                }
                if (isOwner && memberId != myUserId) {
                    TextButton(onClick = { onTransferOwner(memberId) }) {
                        Text(text = stringResource(R.string.group_transfer_owner))
                    }
                    TextButton(onClick = { onRemoveMember(memberId) }) {
                        Text(text = stringResource(R.string.group_remove_member), color = UnreadRed)
                    }
                }
            }
        }
        HorizontalDivider(color = LightDivider)
        if (isOwner) {
            Button(
                onClick = { showDissolve = true },
                enabled = !state.submitting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.group_dissolve), color = Color.White)
            }
        } else {
            Button(
                onClick = { showLeave = true },
                enabled = !state.submitting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.group_leave), color = Color.White)
            }
        }
    }

    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text(text = stringResource(R.string.group_rename)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text(stringResource(R.string.group_name_hint)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRename = false
                        if (renameText.isNotBlank()) {
                            onRename(renameText)
                        }
                    },
                ) { Text(text = stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text(text = stringResource(R.string.cancel)) }
            },
        )
    }
    if (showAddMembers) {
        AddMemberDialog(
            friends = state.friendsToAdd,
            onDismiss = { showAddMembers = false },
            onConfirm = { ids ->
                showAddMembers = false
                onAddMembers(ids)
            },
        )
    }
    if (showDissolve) {
        AlertDialog(
            onDismissRequest = { showDissolve = false },
            title = { Text(text = stringResource(R.string.group_dissolve)) },
            text = { Text(text = stringResource(R.string.group_dissolve_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    showDissolve = false
                    onDissolve()
                }) { Text(text = stringResource(R.string.confirm), color = UnreadRed) }
            },
            dismissButton = {
                TextButton(onClick = { showDissolve = false }) { Text(text = stringResource(R.string.cancel)) }
            },
        )
    }
    if (showLeave) {
        AlertDialog(
            onDismissRequest = { showLeave = false },
            title = { Text(text = stringResource(R.string.group_leave)) },
            text = { Text(text = stringResource(R.string.group_leave_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    showLeave = false
                    onLeave()
                }) { Text(text = stringResource(R.string.confirm), color = UnreadRed) }
            },
            dismissButton = {
                TextButton(onClick = { showLeave = false }) { Text(text = stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun AddMemberDialog(
    friends: List<FriendDto>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    val selected = remember { mutableStateOf(emptySet<String>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.group_add_member)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                friends.forEach { friend ->
                    val userId = friend.userId ?: return@forEach
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    ) {
                        Checkbox(
                            checked = userId in selected.value,
                            onCheckedChange = { checked ->
                                selected.value = if (checked) {
                                    selected.value + userId
                                } else {
                                    selected.value - userId
                                }
                            },
                        )
                        Text(text = friend.nickname?.takeIf { it.isNotBlank() } ?: userId)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected.value.toList()) }) {
                Text(text = stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.cancel)) }
        },
    )
}

private const val ROLE_OWNER = 1
