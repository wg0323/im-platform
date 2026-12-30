package com.im.platform.demo.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.im.platform.demo.AppContainer
import com.im.platform.demo.R
import com.im.platform.demo.ui.components.AvatarCatalog
import com.im.platform.demo.ui.components.DarkTopBar
import com.im.platform.demo.ui.components.StatusBarAppearance
import com.im.platform.demo.ui.components.UserAvatar
import com.im.platform.demo.ui.theme.Ink
import com.im.platform.demo.ui.theme.LightDivider
import com.im.platform.demo.ui.theme.SurfaceGray
import com.im.platform.demo.ui.theme.Teal
import com.im.platform.demo.ui.theme.TextPrimary
import com.im.platform.demo.ui.theme.TextSecondary
import com.im.platform.demo.ui.theme.UnreadRed
import com.im.platform.sdk.model.UserDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SettingsRoute(container: AppContainer) {
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf<UserDto?>(null) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    LaunchedEffect(container) {
        profile = try {
            container.userRepository.me()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    SettingsScreen(
        profile = profile,
        serverHost = container.configStore.serverHost,
        internalPort = container.configStore.internalPort,
        onLogoutClick = { showLogoutDialog = true },
    )
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text(text = stringResource(R.string.logout_confirm_title)) },
            text = { Text(text = stringResource(R.string.logout_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        scope.launch { container.sessionManager.logout() }
                    },
                ) {
                    Text(text = stringResource(R.string.logout), color = UnreadRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(text = stringResource(R.string.cancel), color = TextSecondary)
                }
            },
        )
    }
}

@Composable
fun SettingsScreen(
    profile: UserDto?,
    serverHost: String,
    internalPort: String,
    onLogoutClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StatusBarAppearance(useLightIcons = true)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Ink),
    ) {
        DarkTopBar(title = stringResource(R.string.settings_title))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.White)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (profile?.avatarUrl.isNullOrBlank()) {
                    UserAvatar(
                        avatarUrl = null,
                        fallbackRes = AvatarCatalog.self,
                        size = 56.dp,
                    )
                } else {
                    SubcomposeAsyncImage(
                        model = profile?.avatarUrl,
                        contentDescription = null,
                        modifier = Modifier.height(56.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = profile?.nickname?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.demo_nickname),
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    profile?.externalUserId?.let { externalId ->
                        Text(text = externalId, color = TextSecondary, fontSize = 13.sp)
                    }
                }
            }
            HorizontalDivider(color = LightDivider)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceGray)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_server),
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
                Text(
                    text = "HTTP http://$serverHost:8080  ·  WS ws://$serverHost:8081/ws",
                    color = TextPrimary,
                    fontSize = 13.sp,
                )
                Text(
                    text = "Internal http://$serverHost:$internalPort",
                    color = TextPrimary,
                    fontSize = 13.sp,
                )
            }
            Button(
                onClick = onLogoutClick,
                colors = ButtonDefaults.buttonColors(containerColor = UnreadRed),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.logout), color = Color.White)
            }
        }
    }
}
