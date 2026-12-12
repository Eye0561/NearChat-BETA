package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PermDeviceInformation
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.data.p2p.ConnectedPeerSession
import com.example.data.p2p.DiscoveredPeer
import com.example.data.p2p.DiscoveredRoom
import com.example.data.p2p.NearbyMeshCoordinator
import com.example.ui.components.PeerAvatar
import com.example.ui.components.ProfileViewDialog
import com.example.ui.components.ProfileViewPayload
import com.example.ui.i18n.appStr
import com.example.ui.state.NearChatUiState
import com.example.ui.theme.LocalNearChatColors

@Composable
fun NearbyRadarScreen(
    uiState: NearChatUiState,
    onRefreshEnvironment: () -> Unit,
    onToggleRadar: () -> Unit,
    onStartRadarIfPermitted: () -> Unit,
    onConnectToPeer: (String) -> Unit,
    onDisconnectEndpoint: (String) -> Unit,
    onOpenDirectChat: (ConnectedPeerSession) -> Unit,
    onJoinRoom: (DiscoveredRoom) -> Unit,
    onCreateRoomClick: () -> Unit,
    onDismissStatus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val extendedColors = LocalNearChatColors.current
    var inspectedSession by remember { mutableStateOf<ConnectedPeerSession?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshEnvironment()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = {
            onRefreshEnvironment()
            onStartRadarIfPermitted()
        },
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = appStr(R.string.radar_title),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = appStr(R.string.radar_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalButton(
                        onClick = onCreateRoomClick,
                        modifier = Modifier.testTag("radar_create_room_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(appStr(R.string.radar_host_room))
                    }
                }
            }

            if (!uiState.hasNearbyPermissions) {
                item {
                    PermissionRationaleCard(
                        onGrantClick = {
                            permissionLauncher.launch(NearbyMeshCoordinator.requiredPermissions())
                        }
                    )
                }
            }

            if (!uiState.radioStatus.bluetoothEnabled || !uiState.radioStatus.wifiEnabled) {
                item {
                    RadioWarningBanner(
                        bluetoothOn = uiState.radioStatus.bluetoothEnabled,
                        wifiOn = uiState.radioStatus.wifiEnabled,
                        onOpenBluetoothSettings = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                            }
                        },
                        onOpenWifiSettings = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                            }
                        },
                    )
                }
            }

            if (!uiState.statusMessage.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = uiState.statusMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onDismissStatus) {
                                Icon(Icons.Filled.Close, contentDescription = appStr(R.string.radar_dismiss_cd))
                            }
                        }
                    }
                }
            }

            item {
                RadarHeroCard(
                    isRadarActive = uiState.isRadarActive,
                    hasPermissions = uiState.hasNearbyPermissions,
                    localNickname = uiState.profile.nickname.ifBlank { appStr(R.string.onboarding_default_name) },
                    connectedCount = uiState.connectedSessions.size,
                    discoveredCount = uiState.discoveredPeers.size,
                    onToggleRadar = {
                        if (!uiState.hasNearbyPermissions) {
                            permissionLauncher.launch(NearbyMeshCoordinator.requiredPermissions())
                        } else {
                            onToggleRadar()
                        }
                    },
                )
            }

            if (uiState.connectedSessions.isNotEmpty()) {
                item {
                    SectionTitle(
                        title = appStr(R.string.radar_connected_peers, uiState.connectedSessions.size),
                        accentColor = extendedColors.connectedSignal,
                    )
                }
                items(
                    items = uiState.connectedSessions.values.toList(),
                    key = { "conn_${it.endpointId}" },
                ) { session ->
                    ConnectedPeerCard(
                        session = session,
                        onInspectProfile = { inspectedSession = session },
                        onMessageClick = { onOpenDirectChat(session) },
                        onDisconnectClick = { onDisconnectEndpoint(session.endpointId) },
                    )
                }
            }

            if (uiState.discoveredRooms.isNotEmpty()) {
                item {
                    SectionTitle(
                        title = appStr(R.string.radar_local_rooms, uiState.discoveredRooms.size),
                        accentColor = MaterialTheme.colorScheme.primary,
                    )
                }
                items(
                    items = uiState.discoveredRooms,
                    key = { "room_${it.roomCode}" },
                ) { room ->
                    DiscoveredRoomCard(
                        room = room,
                        onJoinClick = { onJoinRoom(room) },
                    )
                }
            }

            item {
                SectionTitle(
                    title = appStr(R.string.radar_nearby_devices, uiState.discoveredPeers.size),
                    accentColor = MaterialTheme.colorScheme.primary,
                )
            }

            if (uiState.discoveredPeers.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = if (uiState.isRadarActive) {
                                    appStr(R.string.radar_listening)
                                } else {
                                    appStr(R.string.radar_paused_title)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (uiState.isRadarActive) {
                                    appStr(R.string.radar_listening_hint)
                                } else {
                                    appStr(R.string.radar_paused_hint)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(
                    items = uiState.discoveredPeers,
                    key = { "disc_${it.endpointId}" },
                ) { peer ->
                    DiscoveredPeerCard(
                        peer = peer,
                        onConnectClick = { onConnectToPeer(peer.endpointId) },
                    )
                }
            }
        }
    }

    val sessionToView = inspectedSession
    if (sessionToView != null) {
        ProfileViewDialog(
            payload = ProfileViewPayload(
                displayName = sessionToView.nickname,
                userNumber = sessionToView.userNumber.orEmpty(),
                colorIndex = sessionToView.avatarColorIndex,
                borderId = sessionToView.avatarBorderId,
                avatarThumbnailBase64 = sessionToView.avatarBase64,
                bannerThumbnailBase64 = sessionToView.bannerBase64,
                isOnline = true,
                isInternet = false,
            ),
            onDismiss = { inspectedSession = null },
            onPrimaryAction = if (sessionToView.peerUuid != null) {
                {
                    inspectedSession = null
                    onOpenDirectChat(sessionToView)
                }
            } else {
                null
            },
            primaryActionLabel = appStr(R.string.action_chat),
        )
    }
}

@Composable
private fun RadarHeroCard(
    isRadarActive: Boolean,
    hasPermissions: Boolean,
    localNickname: String,
    connectedCount: Int,
    discoveredCount: Int,
    onToggleRadar: () -> Unit,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "radar_pulse")
    val pulseProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_progress",
    )

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(84.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = this.center
                    val maxR = size.minDimension / 2f
                    if (isRadarActive) {
                        val r1 = maxR * (0.35f + 0.65f * pulseProgress)
                        val r2 = maxR * (0.35f + 0.65f * ((pulseProgress + 0.5f) % 1f))
                        drawCircle(
                            color = primaryColor.copy(alpha = (1f - pulseProgress) * 0.45f),
                            radius = r1,
                            center = center,
                            style = Stroke(width = 3.dp.toPx()),
                        )
                        drawCircle(
                            color = primaryColor.copy(alpha = (1f - ((pulseProgress + 0.5f) % 1f)) * 0.45f),
                            radius = r2,
                            center = center,
                            style = Stroke(width = 3.dp.toPx()),
                        )
                    } else {
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.2f),
                            radius = maxR * 0.72f,
                            center = center,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = if (isRadarActive) primaryColor else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Radar,
                            contentDescription = null,
                            tint = if (isRadarActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isRadarActive) {
                        appStr(R.string.radar_visible_as, localNickname)
                    } else {
                        appStr(R.string.radar_paused)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = appStr(R.string.radar_stats, connectedCount, discoveredCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onToggleRadar,
                    colors = if (isRadarActive) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    modifier = Modifier.testTag("radar_toggle_button"),
                ) {
                    Text(
                        when {
                            !hasPermissions -> appStr(R.string.radar_enable_nearby)
                            isRadarActive -> appStr(R.string.radar_pause)
                            else -> appStr(R.string.radar_go_discoverable)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRationaleCard(onGrantClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.PermDeviceInformation,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = appStr(R.string.radar_perm_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Text(
                text = appStr(R.string.radar_perm_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Button(
                onClick = onGrantClick,
                modifier = Modifier.testTag("grant_nearby_permissions_button"),
            ) {
                Text(appStr(R.string.radar_perm_cta))
            }
        }
    }
}

@Composable
private fun RadioWarningBanner(
    bluetoothOn: Boolean,
    wifiOn: Boolean,
    onOpenBluetoothSettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
) {
    val extendedColors = LocalNearChatColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = extendedColors.ephemeralContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (!bluetoothOn) Icons.Filled.BluetoothDisabled else Icons.Filled.WifiOff,
                    contentDescription = null,
                    tint = extendedColors.ephemeralAccent,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        !bluetoothOn && !wifiOn -> appStr(R.string.radar_bt_wifi_off)
                        !bluetoothOn -> appStr(R.string.radar_bt_off)
                        else -> appStr(R.string.radar_wifi_off)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = extendedColors.ephemeralAccent,
                )
            }
            Text(
                text = appStr(R.string.radar_radios_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!bluetoothOn) {
                    OutlinedButton(onClick = onOpenBluetoothSettings) {
                        Text(appStr(R.string.radar_bt_settings))
                    }
                }
                if (!wifiOn) {
                    OutlinedButton(onClick = onOpenWifiSettings) {
                        Text(appStr(R.string.radar_wifi_settings))
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectedPeerCard(
    session: ConnectedPeerSession,
    onInspectProfile: () -> Unit,
    onMessageClick: () -> Unit,
    onDisconnectClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PeerAvatar(
                displayName = session.nickname,
                colorIndex = session.avatarColorIndex,
                size = 48.dp,
                borderId = session.avatarBorderId,
                thumbnailBase64 = session.avatarBase64,
                isOnline = true,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onInspectProfile),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.nickname,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = appStr(R.string.radar_connected_via_p2p),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalNearChatColors.current.connectedSignal,
                )
            }
            Button(
                onClick = onMessageClick,
                enabled = session.peerUuid != null,
                modifier = Modifier.testTag("message_peer_${session.endpointId}"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(appStr(R.string.action_chat))
            }
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = onDisconnectClick) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = appStr(R.string.radar_disconnect_cd),
                )
            }
        }
    }
}

@Composable
private fun DiscoveredPeerCard(
    peer: DiscoveredPeer,
    onConnectClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PeerAvatar(
                displayName = peer.endpointName,
                colorIndex = peer.endpointName.hashCode().let { if (it < 0) -it else it },
                size = 46.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.endpointName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = appStr(R.string.radar_tap_connect),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                onClick = onConnectClick,
                modifier = Modifier.testTag("connect_peer_${peer.endpointId}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Link,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(appStr(R.string.action_connect))
            }
        }
    }
}

@Composable
private fun DiscoveredRoomCard(
    room: DiscoveredRoom,
    onJoinClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PeerAvatar(
                displayName = room.title,
                colorIndex = room.title.hashCode().let { if (it < 0) -it else it },
                size = 46.dp,
                isGroup = true,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = room.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = appStr(R.string.radar_hosted_by, room.hostName, room.roomCode),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = onJoinClick,
                modifier = Modifier.testTag("join_room_${room.roomCode}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Groups,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(appStr(R.string.action_join))
            }
        }
    }
}

@Composable
private fun SectionTitle(
    title: String,
    accentColor: androidx.compose.ui.graphics.Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
