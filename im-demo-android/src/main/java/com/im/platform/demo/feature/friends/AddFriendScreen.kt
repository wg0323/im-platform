package com.im.platform.demo.feature.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.im.platform.demo.ui.theme.SurfaceGray
import com.im.platform.demo.ui.theme.Teal
import com.im.platform.demo.ui.theme.TextPrimary
import com.im.platform.demo.ui.theme.TextSecondary
import com.im.platform.sdk.model.UserDto

@Composable
fun AddFriendRoute(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val viewModel: AddFriendViewModel = viewModel(factory = AddFriendViewModel.factory(container))
    val state by viewModel.state.collectAsStateWithLifecycle()
    AddFriendScreen(
        state = state,
        onBack = onBack,
        onSearch = viewModel::search,
        onSendRequest = viewModel::sendRequest,
    )
}

@Composable
fun AddFriendScreen(
    state: AddFriendUiState,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onSendRequest: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    StatusBarAppearance(useLightIcons = true)
    var query by rememberSaveable { mutableStateOf("") }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Ink),
    ) {
        DarkBackHeader(title = stringResource(R.string.friend_add_title), onBack = onBack)
        Surface(
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .background(SurfaceGray, RoundedCornerShape(22.dp))
                            .padding(horizontal = 14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp),
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.friend_search_hint),
                                    color = TextSecondary,
                                    fontSize = 14.sp,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(color = TextPrimary, fontSize = 14.sp),
                                cursorBrush = SolidColor(Teal),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    TextButton(
                        onClick = { if (state !is AddFriendUiState.Loading) onSearch(query) },
                    ) {
                        Text(
                            text = stringResource(R.string.friend_search_action),
                            color = Teal,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                when (val current = state) {
                    AddFriendUiState.Idle -> Unit
                    AddFriendUiState.Loading -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = Teal,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    is AddFriendUiState.Error -> Text(
                        text = current.message,
                        color = TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )

                    is AddFriendUiState.Ready -> {
                        if (current.message != null) {
                            Text(
                                text = current.message,
                                color = Teal,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        if (current.users.isEmpty()) {
                            Text(
                                text = stringResource(R.string.friend_search_empty),
                                color = TextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                current.users.forEach { user ->
                                    val userId = user.id
                                    if (userId != null) {
                                        SearchResultRow(
                                            user = user,
                                            sending = current.sendingId == userId,
                                            onAdd = { onSendRequest(userId) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    user: UserDto,
    sending: Boolean,
    onAdd: () -> Unit,
) {
    val name = user.nickname?.takeIf { it.isNotBlank() } ?: user.externalUserId.orEmpty()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        UserAvatar(
            avatarUrl = user.avatarUrl,
            fallbackRes = AvatarCatalog.forTitle(name, isGroup = false),
            size = 44.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            val externalId = user.externalUserId
            if (!externalId.isNullOrBlank()) {
                Text(text = externalId, color = TextSecondary, fontSize = 12.sp)
            }
        }
        TextButton(onClick = onAdd, enabled = !sending) {
            Text(
                text = stringResource(R.string.friend_profile_add),
                color = if (sending) TextSecondary else Teal,
            )
        }
    }
}
