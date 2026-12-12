package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.DeepLinkRequest
import com.example.R
import com.example.data.local.TransportMode
import com.example.data.remote.attemptAutoSignIn
import com.example.notifications.NearChatNotificationManager
import com.example.ui.components.AddPersonDialog
import com.example.ui.components.CreateGroupRoomDialog
import com.example.ui.components.CreateInternetRoomDialog
import com.example.ui.components.JoinRoomByCodeDialog
import com.example.ui.components.QuickActionsBottomSheet
import com.example.ui.components.VerificationPairingDialog
import com.example.ui.i18n.LocalAppResources
import com.example.ui.i18n.SupportedLanguages
import com.example.ui.i18n.appStr
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.InternetChatScreen
import com.example.ui.screens.LanguageSelectionScreen
import com.example.ui.screens.NearbyRadarScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.state.NearChatViewModel
import com.example.ui.theme.NearChatTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
object LanguageSelectionRoute

@Serializable
object OnboardingRoute

@Serializable
object WorkspaceRoute

@Serializable
data class ChatDetailRoute(val conversationId: String)

enum class TopTab {
    CHATS,
    RADAR,
    INTERNET,
    PROFILE,
}

@Composable
fun NearChatApp(
    viewModel: NearChatViewModel,
    deepLinkRequest: DeepLinkRequest? = null,
    onConsumeDeepLink: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val rootSnackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setAppForeground(true)
                Lifecycle.Event.ON_STOP -> viewModel.setAppForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val effectiveLanguageTag = uiState.profile.appLanguageTag.ifBlank {
        SupportedLanguages.systemDefaultOrFallback()
    }
    val localizedResources = remember(context, effectiveLanguageTag) {
        SupportedLanguages.localizedContext(context, effectiveLanguageTag).resources
    }
    val isRtl = remember(effectiveLanguageTag) {
        SupportedLanguages.findByTag(effectiveLanguageTag).isRtl
    }

    CompositionLocalProvider(
        LocalAppResources provides localizedResources,
        LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) {
        NearChatTheme(dynamicColor = uiState.profile.dynamicColor) {
            if (!uiState.profile.isLoaded) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                return@NearChatTheme
            }

            val navController = rememberNavController()
            var currentTab by rememberSaveable { mutableStateOf(TopTab.CHATS) }
            var selectedSplitConversationId by rememberSaveable { mutableStateOf<String?>(null) }

            var showQuickActionsSheet by remember { mutableStateOf(false) }
            var showAddPersonDialog by remember { mutableStateOf(false) }
            var showCreateRoomDialog by remember { mutableStateOf(false) }
            var showCreateInternetRoomDialog by remember { mutableStateOf(false) }
            var showJoinInternetRoomDialog by remember { mutableStateOf(false) }

            val initialStartDestination: Any = remember {
                when {
                    uiState.profile.appLanguageTag.isBlank() -> LanguageSelectionRoute
                    uiState.profile.hasCompletedOnboarding -> WorkspaceRoute
                    else -> OnboardingRoute
                }
            }
            var openCreatedConversation by remember { mutableStateOf<((String) -> Unit)?>(null) }

            var hasRequestedNotifPermission by rememberSaveable { mutableStateOf(false) }
            val notifPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
                onResult = { granted ->
                    if (!granted) {
                        viewModel.setNotificationsEnabled(false)
                    }
                },
            )

            LaunchedEffect(uiState.profile.hasCompletedOnboarding, uiState.profile.notificationsEnabled) {
                if (uiState.profile.hasCompletedOnboarding) {
                    if (uiState.profile.notificationsEnabled &&
                        !hasRequestedNotifPermission &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS,
                        ) == PackageManager.PERMISSION_GRANTED
                        hasRequestedNotifPermission = true
                        if (!granted) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    kotlinx.coroutines.delay(350L)
                    viewModel.startRadarIfPermitted()
                    attemptAutoSignIn(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {},
                        onUnauthenticated = {},
                        scope = scope,
                    )
                }
            }

            LaunchedEffect(Unit) {
                viewModel.questUnlockedEvent.collect { borderId ->
                    val spec = com.example.data.preferences.AvatarBordersCatalog.borderById(borderId)
                    val borderName = localizedResources.getString(spec.nameRes)
                    rootSnackbarHostState.showSnackbar(
                        localizedResources.getString(R.string.quest_unlocked_banner, borderName)
                    )
                }
            }

            LaunchedEffect(deepLinkRequest?.id, uiState.profile.isLoaded) {
                val req = deepLinkRequest ?: return@LaunchedEffect
                if (!uiState.profile.isLoaded) return@LaunchedEffect
                if (!req.conversationId.isNullOrBlank()) {
                    currentTab = TopTab.CHATS
                    val opener = openCreatedConversation
                    if (opener != null) {
                        opener(req.conversationId)
                    } else {
                        navController.navigate(ChatDetailRoute(req.conversationId))
                    }
                } else if (req.openTab == NearChatNotificationManager.TAB_RADAR) {
                    currentTab = TopTab.RADAR
                }
                onConsumeDeepLink()
            }

            Box(modifier = Modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = initialStartDestination,
                ) {
                    composable<LanguageSelectionRoute> {
                        LanguageSelectionScreen(
                            initialLanguageTag = uiState.profile.appLanguageTag,
                            onContinue = { selectedTag ->
                                viewModel.setAppLanguageTag(selectedTag)
                                val next: Any = if (uiState.profile.hasCompletedOnboarding) {
                                    WorkspaceRoute
                                } else {
                                    OnboardingRoute
                                }
                                navController.navigate(next) {
                                    popUpTo<LanguageSelectionRoute> { inclusive = true }
                                }
                            },
                        )
                    }

                    composable<OnboardingRoute> {
                        OnboardingScreen(
                            profile = uiState.profile,
                            onSaveCroppedAvatar = viewModel::saveCroppedAvatarBitmap,
                            onClearPhoto = viewModel::clearAvatarPhoto,
                            onComplete = { nickname, borderId, colorIndex ->
                                viewModel.saveProfile(nickname, borderId, colorIndex, completeOnboarding = true)
                                navController.navigate(WorkspaceRoute) {
                                    popUpTo<OnboardingRoute> { inclusive = true }
                                }
                            },
                        )
                    }

                    composable<WorkspaceRoute> {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val isExpanded = maxWidth >= 600.dp
                            val totalUnread = uiState.conversations.sumOf { it.unreadCount }
                            val nearbyCount = uiState.discoveredPeers.size + uiState.connectedSessions.size
                            val internetUnread = uiState.conversations
                                .filter { it.transportMode == TransportMode.INTERNET }
                                .sumOf { it.unreadCount }

                            val openConversation: (String) -> Unit = { convId ->
                                if (isExpanded) {
                                    selectedSplitConversationId = convId
                                    currentTab = TopTab.CHATS
                                } else {
                                    navController.navigate(ChatDetailRoute(convId))
                                }
                            }
                            LaunchedEffect(isExpanded) {
                                openCreatedConversation = openConversation
                            }

                            if (isExpanded) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    NavigationRail(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        windowInsets = WindowInsets(0, 0, 0, 0),
                                        modifier = Modifier.fillMaxHeight(),
                                    ) {
                                        Spacer(Modifier.size(16.dp))
                                        TopTab.entries.forEach { tab ->
                                            val selected = currentTab == tab
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = { currentTab = tab },
                                                icon = {
                                                    TabIcon(
                                                        tab = tab,
                                                        selected = selected,
                                                        totalUnread = totalUnread,
                                                        nearbyCount = nearbyCount,
                                                        internetUnread = internetUnread,
                                                    )
                                                },
                                                label = { Text(tabLabel(tab)) },
                                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                            )
                                        }
                                    }
                                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                    Box(modifier = Modifier.weight(1f)) {
                                        when (currentTab) {
                                            TopTab.CHATS -> {
                                                Row(modifier = Modifier.fillMaxSize()) {
                                                    ChatsListScreen(
                                                        uiState = uiState,
                                                        selectedConversationId = selectedSplitConversationId,
                                                        onSelectConversation = openConversation,
                                                        onSearchQueryChange = viewModel::onSearchQueryChange,
                                                        onFilterChange = viewModel::onFilterChange,
                                                        onOpenRadar = { currentTab = TopTab.RADAR },
                                                        onOpenQuickActions = { showQuickActionsSheet = true },
                                                        onOpenAddPerson = { showAddPersonDialog = true },
                                                        modifier = Modifier.width(360.dp),
                                                    )
                                                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                                    val activeId = selectedSplitConversationId
                                                    if (activeId != null) {
                                                        ChatDetailScreen(
                                                            conversationId = activeId,
                                                            viewModel = viewModel,
                                                            showBackButton = false,
                                                            onBack = { selectedSplitConversationId = null },
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                    } else {
                                                        Box(
                                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Text(
                                                                text = appStr(R.string.split_pane_empty),
                                                                style = MaterialTheme.typography.titleMedium,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            TopTab.RADAR -> {
                                                NearbyRadarScreen(
                                                    uiState = uiState,
                                                    onRefreshEnvironment = viewModel::refreshPermissionsAndRadios,
                                                    onToggleRadar = viewModel::toggleRadar,
                                                    onStartRadarIfPermitted = viewModel::startRadarIfPermitted,
                                                    onConnectToPeer = viewModel::connectToPeer,
                                                    onDisconnectEndpoint = viewModel::disconnectEndpoint,
                                                    onOpenDirectChat = { session ->
                                                        viewModel.openDirectChat(session, openConversation)
                                                    },
                                                    onJoinRoom = { room ->
                                                        viewModel.joinGroupRoom(room, openConversation)
                                                    },
                                                    onCreateRoomClick = { showCreateRoomDialog = true },
                                                    onDismissStatus = viewModel::dismissStatusMessage,
                                                )
                                            }
                                            TopTab.INTERNET -> {
                                                InternetChatScreen(
                                                    uiState = uiState,
                                                    onSearchQueryChange = viewModel::onSearchQueryChange,
                                                    onOpenQuickActions = { showQuickActionsSheet = true },
                                                    onCreateInternetRoomClick = { showCreateInternetRoomDialog = true },
                                                    onJoinInternetRoomClick = { showJoinInternetRoomDialog = true },
                                                    onOpenConversation = openConversation,
                                                )
                                            }
                                            TopTab.PROFILE -> {
                                                ProfileSettingsScreen(
                                                    profile = uiState.profile,
                                                    currentUser = uiState.currentUser,
                                                    isEmailVerified = uiState.isEmailVerified,
                                                    isCheckingVerification = uiState.isCheckingVerification,
                                                    localKeyFingerprint = uiState.localKeyFingerprint,
                                                    onSaveProfile = { name, borderId, color ->
                                                        viewModel.saveProfile(name, borderId, color, completeOnboarding = true)
                                                    },
                                                    onSelectBorder = viewModel::selectAvatarBorder,
                                                    onSaveCroppedAvatar = viewModel::saveCroppedAvatarBitmap,
                                                    onClearPhoto = viewModel::clearAvatarPhoto,
                                                    onSaveCroppedBanner = viewModel::saveCroppedBannerBitmap,
                                                    onClearBanner = viewModel::clearBannerPhoto,
                                                    onSendVerificationEmail = viewModel::sendVerificationEmail,
                                                    onRefreshVerificationStatus = viewModel::refreshEmailVerificationStatus,
                                                    onToggleDynamicColor = viewModel::setDynamicColor,
                                                    onChangeLanguage = viewModel::setAppLanguageTag,
                                                    onToggleNotifications = viewModel::setNotificationsEnabled,
                                                    onClearAllHistory = {
                                                        selectedSplitConversationId = null
                                                        viewModel.clearAllHistory()
                                                    },
                                                    onSignedOut = viewModel::clearInternetSearchState,
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Scaffold(
                                    bottomBar = {
                                        NavigationBar(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                        ) {
                                            TopTab.entries.forEach { tab ->
                                                val selected = currentTab == tab
                                                NavigationBarItem(
                                                    selected = selected,
                                                    onClick = { currentTab = tab },
                                                    icon = {
                                                        TabIcon(
                                                            tab = tab,
                                                            selected = selected,
                                                            totalUnread = totalUnread,
                                                            nearbyCount = nearbyCount,
                                                            internetUnread = internetUnread,
                                                        )
                                                    },
                                                    label = { Text(tabLabel(tab)) },
                                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                                )
                                            }
                                        }
                                    },
                                ) { innerPadding ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(bottom = innerPadding.calculateBottomPadding())
                                    ) {
                                        when (currentTab) {
                                            TopTab.CHATS -> {
                                                ChatsListScreen(
                                                    uiState = uiState,
                                                    selectedConversationId = null,
                                                    onSelectConversation = openConversation,
                                                    onSearchQueryChange = viewModel::onSearchQueryChange,
                                                    onFilterChange = viewModel::onFilterChange,
                                                    onOpenRadar = { currentTab = TopTab.RADAR },
                                                    onOpenQuickActions = { showQuickActionsSheet = true },
                                                    onOpenAddPerson = { showAddPersonDialog = true },
                                                )
                                            }
                                            TopTab.RADAR -> {
                                                NearbyRadarScreen(
                                                    uiState = uiState,
                                                    onRefreshEnvironment = viewModel::refreshPermissionsAndRadios,
                                                    onToggleRadar = viewModel::toggleRadar,
                                                    onStartRadarIfPermitted = viewModel::startRadarIfPermitted,
                                                    onConnectToPeer = viewModel::connectToPeer,
                                                    onDisconnectEndpoint = viewModel::disconnectEndpoint,
                                                    onOpenDirectChat = { session ->
                                                        viewModel.openDirectChat(session, openConversation)
                                                    },
                                                    onJoinRoom = { room ->
                                                        viewModel.joinGroupRoom(room, openConversation)
                                                    },
                                                    onCreateRoomClick = { showCreateRoomDialog = true },
                                                    onDismissStatus = viewModel::dismissStatusMessage,
                                                )
                                            }
                                            TopTab.INTERNET -> {
                                                InternetChatScreen(
                                                    uiState = uiState,
                                                    onSearchQueryChange = viewModel::onSearchQueryChange,
                                                    onOpenQuickActions = { showQuickActionsSheet = true },
                                                    onCreateInternetRoomClick = { showCreateInternetRoomDialog = true },
                                                    onJoinInternetRoomClick = { showJoinInternetRoomDialog = true },
                                                    onOpenConversation = openConversation,
                                                )
                                            }
                                            TopTab.PROFILE -> {
                                                ProfileSettingsScreen(
                                                    profile = uiState.profile,
                                                    currentUser = uiState.currentUser,
                                                    isEmailVerified = uiState.isEmailVerified,
                                                    isCheckingVerification = uiState.isCheckingVerification,
                                                    localKeyFingerprint = uiState.localKeyFingerprint,
                                                    onSaveProfile = { name, borderId, color ->
                                                        viewModel.saveProfile(name, borderId, color, completeOnboarding = true)
                                                    },
                                                    onSelectBorder = viewModel::selectAvatarBorder,
                                                    onSaveCroppedAvatar = viewModel::saveCroppedAvatarBitmap,
                                                    onClearPhoto = viewModel::clearAvatarPhoto,
                                                    onSaveCroppedBanner = viewModel::saveCroppedBannerBitmap,
                                                    onClearBanner = viewModel::clearBannerPhoto,
                                                    onSendVerificationEmail = viewModel::sendVerificationEmail,
                                                    onRefreshVerificationStatus = viewModel::refreshEmailVerificationStatus,
                                                    onToggleDynamicColor = viewModel::setDynamicColor,
                                                    onChangeLanguage = viewModel::setAppLanguageTag,
                                                    onToggleNotifications = viewModel::setNotificationsEnabled,
                                                    onClearAllHistory = viewModel::clearAllHistory,
                                                    onSignedOut = viewModel::clearInternetSearchState,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    composable<ChatDetailRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<ChatDetailRoute>()
                        ChatDetailScreen(
                            conversationId = route.conversationId,
                            viewModel = viewModel,
                            showBackButton = true,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                SnackbarHost(
                    hostState = rootSnackbarHostState,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            val navigateToConversation: (String) -> Unit = { convId ->
                currentTab = TopTab.CHATS
                val opener = openCreatedConversation
                if (opener != null) {
                    opener(convId)
                } else {
                    navController.navigate(ChatDetailRoute(convId))
                }
            }

            val pending = uiState.pendingConnections.firstOrNull()
            if (pending != null) {
                VerificationPairingDialog(
                    pending = pending,
                    onAccept = { viewModel.acceptPendingConnection(pending.endpointId) },
                    onReject = { viewModel.rejectPendingConnection(pending.endpointId) },
                )
            }

            if (showQuickActionsSheet) {
                QuickActionsBottomSheet(
                    onDismiss = { showQuickActionsSheet = false },
                    onAddPersonClick = { showAddPersonDialog = true },
                    onFindNearbyClick = { currentTab = TopTab.RADAR },
                    onNewLocalRoomClick = { showCreateRoomDialog = true },
                    onNewInternetRoomClick = {
                        if (uiState.currentUser == null) {
                            showAddPersonDialog = true
                        } else {
                            showCreateInternetRoomDialog = true
                        }
                    },
                    onJoinRoomCodeClick = {
                        if (uiState.currentUser == null) {
                            showAddPersonDialog = true
                        } else {
                            showJoinInternetRoomDialog = true
                        }
                    },
                )
            }

            if (showAddPersonDialog) {
                AddPersonDialog(
                    userNumber = uiState.profile.userNumber,
                    isSignedIn = uiState.currentUser != null,
                    isEmailVerified = uiState.isEmailVerified,
                    isCheckingVerification = uiState.isCheckingVerification,
                    searchQuery = uiState.internetSearchQuery,
                    searchResults = uiState.internetSearchResults,
                    isSearching = uiState.isSearchingInternetUsers,
                    searchError = uiState.internetSearchError,
                    onSearchQueryChange = viewModel::onInternetSearchQueryChange,
                    onRunSearch = { viewModel.searchInternetUsers() },
                    onSendVerificationEmail = viewModel::sendVerificationEmail,
                    onRefreshVerificationStatus = viewModel::refreshEmailVerificationStatus,
                    onSelectPeer = { peer ->
                        viewModel.openInternetDirectChat(
                            peer = peer,
                            onReady = { convId ->
                                showAddPersonDialog = false
                                viewModel.clearInternetSearchState()
                                navigateToConversation(convId)
                            },
                            onError = { err ->
                                scope.launch { rootSnackbarHostState.showSnackbar(err) }
                            },
                        )
                    },
                    onDismiss = { showAddPersonDialog = false },
                )
            }

            if (showCreateRoomDialog) {
                CreateGroupRoomDialog(
                    onDismiss = { showCreateRoomDialog = false },
                    onCreate = { title, ttlSeconds ->
                        showCreateRoomDialog = false
                        viewModel.createGroupRoom(title, ttlSeconds, navigateToConversation)
                    },
                )
            }

            if (showCreateInternetRoomDialog) {
                CreateInternetRoomDialog(
                    suggestedPeers = uiState.internetSearchResults,
                    onDismiss = { showCreateInternetRoomDialog = false },
                    onCreate = { title, ttl, invited ->
                        showCreateInternetRoomDialog = false
                        viewModel.createInternetGroupRoom(
                            title = title,
                            ttlSeconds = ttl,
                            invitedPeers = invited,
                            onCreated = navigateToConversation,
                            onError = { err ->
                                scope.launch { rootSnackbarHostState.showSnackbar(err) }
                            },
                        )
                    },
                )
            }

            if (showJoinInternetRoomDialog) {
                JoinRoomByCodeDialog(
                    onDismiss = { showJoinInternetRoomDialog = false },
                    onJoin = { code ->
                        showJoinInternetRoomDialog = false
                        viewModel.joinInternetGroupRoomByCode(
                            roomCode = code,
                            onJoined = navigateToConversation,
                            onError = { err ->
                                scope.launch { rootSnackbarHostState.showSnackbar(err) }
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun TabIcon(
    tab: TopTab,
    selected: Boolean,
    totalUnread: Int,
    nearbyCount: Int,
    internetUnread: Int,
) {
    val icon = when (tab) {
        TopTab.CHATS -> if (selected) Icons.AutoMirrored.Filled.Chat else Icons.AutoMirrored.Outlined.Chat
        TopTab.RADAR -> if (selected) Icons.Filled.Radar else Icons.Outlined.Radar
        TopTab.INTERNET -> if (selected) Icons.Filled.Cloud else Icons.Outlined.Cloud
        TopTab.PROFILE -> if (selected) Icons.Filled.Person else Icons.Outlined.Person
    }
    val badgeCount = when (tab) {
        TopTab.CHATS -> totalUnread
        TopTab.RADAR -> nearbyCount
        TopTab.INTERNET -> internetUnread
        TopTab.PROFILE -> 0
    }

    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(badgeCount.coerceAtMost(99).toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tabLabel(tab))
        }
    } else {
        Icon(imageVector = icon, contentDescription = tabLabel(tab))
    }
}

@Composable
private fun tabLabel(tab: TopTab): String = when (tab) {
    TopTab.CHATS -> appStr(R.string.nav_chats)
    TopTab.RADAR -> appStr(R.string.nav_radar)
    TopTab.INTERNET -> appStr(R.string.nav_internet)
    TopTab.PROFILE -> appStr(R.string.nav_profile)
}
