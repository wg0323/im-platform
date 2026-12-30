package com.im.platform.demo.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.im.platform.demo.AppContainer
import com.im.platform.demo.DemoSessionState
import com.im.platform.demo.DemoViewModel
import com.im.platform.demo.R
import com.im.platform.demo.feature.chats.ChatRoute
import com.im.platform.demo.feature.chats.ConversationListRoute
import com.im.platform.demo.feature.contacts.ContactsRoute
import com.im.platform.demo.feature.friends.AddFriendRoute
import com.im.platform.demo.feature.friends.NewFriendsRoute
import com.im.platform.demo.feature.groups.CreateGroupRoute
import com.im.platform.demo.feature.groups.GroupDetailRoute
import com.im.platform.demo.feature.profile.SettingsRoute
import com.im.platform.demo.feature.session.LoginRoute
import com.im.platform.demo.ui.components.HomeBottomBar
import com.im.platform.demo.ui.components.HomeTab
import com.im.platform.demo.ui.components.StatusBarAppearance
import com.im.platform.demo.ui.theme.Ink
import com.im.platform.demo.ui.theme.Teal

@Composable
fun AppRoot(container: AppContainer) {
    val viewModel: DemoViewModel = viewModel(factory = DemoViewModel.factory(container))
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()

    when (sessionState) {
        DemoSessionState.Loading -> SplashScreen()
        DemoSessionState.LoggedOut -> LoginRoute(container)
        is DemoSessionState.LoggedIn -> MainNav(container)
    }
}

@Composable
private fun SplashScreen() {
    StatusBarAppearance(useLightIcons = true)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.brand_name),
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(20.dp))
            CircularProgressIndicator(
                color = Teal,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun MainNav(container: AppContainer) {
    val navController = rememberNavController()
    val pendingChat by container.pendingChat.collectAsStateWithLifecycle()

    LaunchedEffect(pendingChat) {
        val target = pendingChat ?: return@LaunchedEffect
        container.pendingChat.value = null
        navController.navigate(
            "chat/${target.conversationId}?title=${Uri.encode(target.title)}&group=${target.isGroup}"
        ) {
            launchSingleTop = true
        }
    }
    NotificationPermissionGate()

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeRoute(
                container = container,
                onOpenChat = { conversationId, title, isGroup ->
                    navController.navigate("chat/$conversationId?title=${Uri.encode(title)}&group=$isGroup")
                },
                onOpenAddFriend = { navController.navigate("friends/add") },
                onOpenNewFriends = { navController.navigate("friends/new") },
                onOpenCreateGroup = { navController.navigate("groups/create") },
            )
        }
        composable("friends/add") {
            AddFriendRoute(container = container, onBack = { navController.popBackStack() })
        }
        composable("friends/new") {
            NewFriendsRoute(container = container, onBack = { navController.popBackStack() })
        }
        composable("groups/create") {
            CreateGroupRoute(
                container = container,
                onBack = { navController.popBackStack() },
                onCreated = { navController.popBackStack() },
            )
        }
        composable(
            route = "group/{groupId}?title={title}",
            arguments = listOf(
                navArgument("groupId") { type = NavType.StringType },
                navArgument("title") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            GroupDetailRoute(
                container = container,
                groupId = entry.arguments?.getString("groupId").orEmpty(),
                title = entry.arguments?.getString("title").orEmpty(),
                onBack = { navController.popBackStack() },
            )
        }
        composable(
            route = "chat/{conversationId}?title={title}&group={group}",
            arguments = listOf(
                navArgument("conversationId") { type = NavType.StringType },
                navArgument("title") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("group") {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
        ) { entry ->
            val title = entry.arguments?.getString("title").orEmpty()
            ChatRoute(
                container = container,
                conversationId = entry.arguments?.getString("conversationId").orEmpty(),
                title = title,
                isGroup = entry.arguments?.getBoolean("group") ?: false,
                onBack = { navController.popBackStack() },
                onOpenGroup = { groupId ->
                    navController.navigate("group/$groupId?title=${Uri.encode(title)}")
                },
            )
        }
    }
}

@Composable
private fun NotificationPermissionGate() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return
    }
    val context = LocalContext.current
    var requested by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}
    LaunchedEffect(Unit) {
        if (requested) {
            return@LaunchedEffect
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            requested = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun HomeRoute(
    container: AppContainer,
    onOpenChat: (String, String, Boolean) -> Unit,
    onOpenAddFriend: () -> Unit,
    onOpenNewFriends: () -> Unit,
    onOpenCreateGroup: () -> Unit,
) {
    var selectedTab by rememberSaveable { mutableStateOf(HomeTab.Messages) }
    Scaffold(
        containerColor = Ink,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            HomeBottomBar(selected = selectedTab, onSelect = { selectedTab = it })
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (selectedTab) {
                HomeTab.Messages -> ConversationListRoute(
                    container = container,
                    onOpenChat = onOpenChat,
                    onCreateGroup = onOpenCreateGroup,
                )
                HomeTab.Contacts -> ContactsRoute(
                    container = container,
                    onOpenAddFriend = onOpenAddFriend,
                    onOpenNewFriends = onOpenNewFriends,
                    onOpenCreateGroup = onOpenCreateGroup,
                )
                HomeTab.Settings -> SettingsRoute(container = container)
            }
        }
    }
}
