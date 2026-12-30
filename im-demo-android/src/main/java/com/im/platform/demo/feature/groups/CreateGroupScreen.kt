package com.im.platform.demo.feature.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.im.platform.demo.ui.theme.TextSecondary

@Composable
fun CreateGroupRoute(
    container: AppContainer,
    onBack: () -> Unit,
    onCreated: () -> Unit,
) {
    val viewModel: CreateGroupViewModel = viewModel(factory = CreateGroupViewModel.factory(container))
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.createdGroupId) {
        if (state.createdGroupId != null) {
            onCreated()
        }
    }
    StatusBarAppearance(useLightIcons = true)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink),
    ) {
        DarkBackHeader(title = stringResource(R.string.group_create_title), onBack = onBack)
        CreateGroupScreen(
            state = state,
            onNameChange = viewModel::onNameChange,
            onToggleMember = viewModel::toggleMember,
            onSubmit = viewModel::submit,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.White),
        )
    }
}

@Composable
fun CreateGroupScreen(
    state: CreateGroupUiState,
    onNameChange: (String) -> Unit,
    onToggleMember: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        OutlinedTextField(
            value = state.name,
            onValueChange = onNameChange,
            label = { Text(stringResource(R.string.group_name_hint)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
        if (state.message != null) {
            Text(
                text = state.message,
                color = TextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (state.loadingFriends) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(16.dp),
            ) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.height(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(text = stringResource(R.string.loading), color = TextSecondary, fontSize = 13.sp)
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(state.friends, key = { friend -> friend.userId ?: friend.hashCode().toString() }) { friend ->
                    val userId = friend.userId ?: return@items
                    val selected = userId in state.selectedIds
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleMember(userId) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Checkbox(checked = selected, onCheckedChange = { onToggleMember(userId) })
                        UserAvatar(
                            avatarUrl = friend.avatarUrl,
                            fallbackRes = AvatarCatalog.forTitle(friend.nickname, false),
                            size = 40.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = friend.nickname?.takeIf { it.isNotBlank() } ?: userId,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        Button(
            onClick = onSubmit,
            enabled = !state.submitting,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp),
        ) {
            Text(
                text = stringResource(
                    if (state.submitting) R.string.loading else R.string.group_create_action
                ),
            )
        }
    }
}
