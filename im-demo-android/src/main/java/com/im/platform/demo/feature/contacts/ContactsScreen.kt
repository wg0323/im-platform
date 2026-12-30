package com.im.platform.demo.feature.contacts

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.im.platform.demo.AppContainer
import com.im.platform.demo.R
import com.im.platform.demo.ui.components.AvatarCatalog
import com.im.platform.demo.ui.components.CircleIconButton
import com.im.platform.demo.ui.components.DarkTopBar
import com.im.platform.demo.ui.components.StatusBarAppearance
import com.im.platform.demo.ui.components.UserAvatar
import com.im.platform.demo.ui.theme.Ink
import com.im.platform.demo.ui.theme.LightDivider
import com.im.platform.demo.ui.theme.SurfaceGray
import com.im.platform.demo.ui.theme.Teal
import com.im.platform.demo.ui.theme.TextPrimary
import com.im.platform.demo.ui.theme.TextSecondary
import com.im.platform.sdk.model.FriendDto

@Composable
fun ContactsRoute(
    container: AppContainer,
    onOpenAddFriend: () -> Unit,
    onOpenNewFriends: () -> Unit,
    onOpenCreateGroup: () -> Unit,
) {
    val viewModel: ContactsViewModel = viewModel(factory = ContactsViewModel.factory(container))
    val state by viewModel.state.collectAsStateWithLifecycle()
    ContactsScreen(
        state = state,
        onRetry = viewModel::retry,
        onOpenAddFriend = onOpenAddFriend,
        onOpenNewFriends = onOpenNewFriends,
        onOpenCreateGroup = onOpenCreateGroup,
    )
}

@Composable
fun ContactsScreen(
    state: ContactsUiState,
    onRetry: () -> Unit,
    onOpenAddFriend: () -> Unit,
    onOpenNewFriends: () -> Unit,
    onOpenCreateGroup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StatusBarAppearance(useLightIcons = true)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Ink),
    ) {
        DarkTopBar(
            title = stringResource(R.string.contacts_title),
            leading = {
                CircleIconButton(
                    icon = Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.add),
                    onClick = onOpenAddFriend,
                )
            },
            trailing = {
                CircleIconButton(
                    icon = Icons.Outlined.GroupAdd,
                    contentDescription = stringResource(R.string.group_create_title),
                    onClick = onOpenCreateGroup,
                )
            },
        )
        Surface(
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when (state) {
                    ContactsUiState.Loading -> Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = Teal, strokeWidth = 2.dp)
                    }

                    is ContactsUiState.Error -> Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = state.message, color = TextSecondary, fontSize = 12.sp)
                            TextButton(onClick = onRetry) {
                                Text(text = stringResource(R.string.retry), color = Teal)
                            }
                        }
                    }

                    is ContactsUiState.Ready -> {
                        val grouped = remember(state.friends) {
                            state.friends
                                .sortedBy { displayName(it).lowercase() }
                                .groupBy { displayName(it).firstOrNull()?.uppercaseChar()?.toString() ?: "#" }
                                .toSortedMap()
                        }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                        ) {
                            item(key = "new-friends") {
                                EntryRow(
                                    icon = Icons.Outlined.PersonAdd,
                                    title = stringResource(R.string.friend_new),
                                    onClick = onOpenNewFriends,
                                )
                            }
                            item(key = "contact-title") {
                                Text(
                                    text = stringResource(R.string.my_contact),
                                    color = TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 8.dp),
                                )
                            }
                            if (state.friends.isEmpty()) {
                                item(key = "empty") {
                                    Text(
                                        text = stringResource(R.string.no_friends),
                                        color = TextSecondary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                                    )
                                }
                            } else {
                                grouped.forEach { (letter, friends) ->
                                    item(key = "section-$letter") {
                                        Text(
                                            text = letter,
                                            color = TextPrimary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(start = 12.dp, top = 20.dp, bottom = 6.dp),
                                        )
                                    }
                                    items(
                                        items = friends,
                                        key = { friend -> friend.userId ?: friend.nickname ?: friend.hashCode().toString() },
                                    ) { friend ->
                                        FriendRow(friend)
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

private fun displayName(friend: FriendDto): String =
    friend.nickname?.takeIf { it.isNotBlank() } ?: friend.userId.orEmpty()

@Composable
private fun FriendRow(friend: FriendDto) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        UserAvatar(
            avatarUrl = friend.avatarUrl,
            fallbackRes = AvatarCatalog.forTitle(friend.nickname, false),
            size = 40.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = displayName(friend), color = TextPrimary, fontSize = 15.sp)
            val signature = friend.signature
            if (!signature.isNullOrBlank()) {
                Text(text = signature, color = TextSecondary, fontSize = 12.sp, maxLines = 1)
            }
        }
        HorizontalDivider(color = LightDivider)
    }
}

@Composable
private fun EntryRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .background(SurfaceGray)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = Teal)
        Text(text = title, color = TextPrimary, modifier = Modifier.weight(1f))
        TextButton(onClick = onClick) {
            Text(text = stringResource(R.string.add), color = Teal)
        }
    }
    Spacer(Modifier.height(4.dp))
}
