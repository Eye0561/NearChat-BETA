package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ConversationType
import com.example.data.local.EphemeralPreset
import com.example.data.local.MessageEntity
import com.example.data.local.MessageStatus
import com.example.data.local.MessageType
import com.example.data.local.TransportMode
import com.example.data.preferences.AvatarBordersCatalog
import com.example.media.VoiceAudioController
import com.example.media.VoicePlaybackState
import com.example.ui.components.PeerAvatar
import com.example.ui.components.ProfileViewDialog
import com.example.ui.components.ProfileViewPayload
import com.example.ui.components.SafetyFingerprintDialog
import com.example.ui.components.StickerDrawerPanel
import com.example.ui.components.StickerMakerDialog
import com.example.ui.components.StickerMessageContent
import com.example.ui.i18n.LocalAppResources
import com.example.ui.i18n.appStr
import com.example.ui.state.NearChatViewModel
import com.example.ui.theme.LocalNearChatColors
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    conversationId: String,
    viewModel: NearChatViewModel,
    showBackButton: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appResources = LocalAppResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val conversation by viewModel.observeConversation(conversationId)
        .collectAsStateWithLifecycle(initialValue = null)
    val messages by viewModel.observeMessages(conversationId)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val nowMillis by viewModel.clockTicker.collectAsStateWithLifecycle()
    val voiceRecordingState by viewModel.voiceRecordingState.collectAsStateWithLifecycle()
    val voicePlaybackState by viewModel.voicePlaybackState.collectAsStateWithLifecycle()

    var draftText by remember(conversationId) { mutableStateOf("") }
    var showEphemeralSheet by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSafetyDialog by remember { mutableStateOf(false) }
    var showPeerProfile by remember { mutableStateOf(false) }
    var safetyFingerprint by remember { mutableStateOf<String?>(null) }
    var previewImagePath by remember { mutableStateOf<String?>(null) }
    var showStickerDrawer by remember { mutableStateOf(false) }
    var showStickerMaker by remember { mutableStateOf(false) }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val listState = rememberLazyListState()

    val holdMicHintMsg = appStr(R.string.voice_hold_hint)
    val micPermissionDeniedMsg = appStr(R.string.voice_permission_denied)
    val micUnavailableMsg = appStr(R.string.voice_record_error)

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasAudioPermission = granted
            scope.launch {
                snackbarHostState.showSnackbar(if (granted) holdMicHintMsg else micPermissionDeniedMsg)
            }
        },
    )

    LaunchedEffect(conversationId, messages.size) {
        viewModel.markConversationRead(conversationId)
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    LaunchedEffect(uiState.relayStatusMessage) {
        val msg = uiState.relayStatusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissRelayStatusMessage()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.questUnlockedEvent.collect { borderId ->
            val spec = AvatarBordersCatalog.borderById(borderId)
            val borderName = appResources.getString(spec.nameRes)
            snackbarHostState.showSnackbar(
                appResources.getString(R.string.quest_unlocked_banner, borderName)
            )
        }
    }

    LaunchedEffect(showSafetyDialog || showPeerProfile, conversationId) {
        if (showSafetyDialog || showPeerProfile) {
            safetyFingerprint = viewModel.computeSafetyFingerprint(conversationId)
        }
    }

    DisposableEffect(conversationId) {
        viewModel.setActiveConversation(conversationId)
        onDispose {
            viewModel.setActiveConversation(null)
            viewModel.onConversationClosed(conversationId)
        }
    }

    if (showBackButton) {
        BackHandler(onBack = onBack)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri: Uri? ->
            if (uri != null) {
                viewModel.sendMediaAttachment(conversationId, uri, isImage = true)
            }
        },
    )

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri: Uri? ->
            if (uri != null) {
                viewModel.sendMediaAttachment(conversationId, uri, isImage = false)
            }
        },
    )

    val conv = conversation
    val isRoom = conv?.type == ConversationType.GROUP_ROOM
    val isInternet = conv?.transportMode == TransportMode.INTERNET
    val isConnected = when {
        conv == null -> false
        isInternet -> uiState.currentUser != null
        isRoom -> uiState.connectedSessions.isNotEmpty()
        else -> conv.peerUuid in uiState.onlinePeerUuids
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("chat_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = appStr(R.string.chat_back_cd),
                            )
                        }
                    }
                },
                title = {
                    if (conv != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showPeerProfile = true }
                                .padding(vertical = 2.dp, horizontal = 2.dp)
                                .testTag("chat_header_profile_button"),
                        ) {
                            PeerAvatar(
                                displayName = conv.title,
                                colorIndex = conv.avatarColorIndex,
                                size = 40.dp,
                                borderId = conv.avatarBorderId,
                                thumbnailBase64 = conv.avatarThumbnailBase64,
                                isOnline = isConnected,
                                isGroup = isRoom,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = conv.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = when {
                                        isInternet && isRoom && isConnected -> appStr(R.string.chat_e2ee_internet_room, conv.roomCode.orEmpty())
                                        isInternet && isConnected -> appStr(R.string.chat_e2ee_internet)
                                        isInternet -> appStr(R.string.chat_signin_to_send)
                                        isRoom && isConnected -> appStr(R.string.chat_room_peers, conv.roomCode.orEmpty(), uiState.connectedSessions.size)
                                        isRoom -> appStr(R.string.chat_room_no_peers, conv.roomCode.orEmpty())
                                        isConnected -> appStr(R.string.chat_connected_p2p)
                                        else -> appStr(R.string.chat_offline_saved)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isConnected) {
                                        LocalNearChatColors.current.connectedSignal
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    } else {
                        Text(appStr(R.string.chat_conversation_fallback))
                    }
                },
                actions = {
                    if (conv != null) {
                        val ttl = conv.ephemeralTtlSeconds
                        IconButton(
                            onClick = { showSafetyDialog = true },
                            modifier = Modifier.testTag("chat_e2ee_lock_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = appStr(R.string.chat_e2ee_verify_cd),
                                tint = LocalNearChatColors.current.connectedSignal,
                            )
                        }
                        IconButton(
                            onClick = { showEphemeralSheet = true },
                            modifier = Modifier.testTag("chat_ephemeral_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = appStr(R.string.action_ephemeral_timer),
                                tint = if (ttl != EphemeralPreset.OFF) {
                                    LocalNearChatColors.current.ephemeralAccent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = appStr(R.string.chat_options_cd),
                                )
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(appStr(R.string.profile_view_btn)) },
                                    leadingIcon = { Icon(Icons.Filled.VerifiedUser, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        showPeerProfile = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(appStr(R.string.chat_menu_safety)) },
                                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        showSafetyDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(appStr(R.string.chat_menu_timer)) },
                                    leadingIcon = { Icon(Icons.Filled.Timer, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        showEphemeralSheet = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(appStr(R.string.chat_menu_delete)) },
                                    leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        showDeleteConfirm = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                if (conv != null && !isConnected) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = when {
                                isInternet -> appStr(R.string.chat_banner_internet_signin)
                                isRoom -> appStr(R.string.chat_banner_room_empty)
                                else -> appStr(R.string.chat_banner_peer_offline, conv.title)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }

                AnimatedVisibility(visible = showStickerDrawer) {
                    StickerDrawerPanel(
                        customStickers = uiState.customStickers,
                        onSendBuiltInSticker = { stickerId ->
                            viewModel.sendBuiltInSticker(conversationId, stickerId)
                            showStickerDrawer = false
                        },
                        onSendCustomSticker = { custom ->
                            viewModel.sendCustomSticker(conversationId, custom)
                            showStickerDrawer = false
                        },
                        onDeleteCustomSticker = { custom ->
                            viewModel.deleteCustomSticker(custom)
                        },
                        onOpenStickerMaker = {
                            showStickerDrawer = false
                            showStickerMaker = true
                        },
                        onClose = { showStickerDrawer = false },
                    )
                }

                AnimatedVisibility(visible = voiceRecordingState.isRecording) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_recording_bar"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = VoiceAudioController.formatDurationMs(voiceRecordingState.elapsedMs),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Spacer(Modifier.width(10.dp))
                            LinearProgressIndicator(
                                progress = { voiceRecordingState.amplitudeNormalized },
                                color = MaterialTheme.colorScheme.error,
                                trackColor = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.2f),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(CircleShape),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = appStr(R.string.voice_slide_cancel_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Spacer(Modifier.width(6.dp))
                            IconButton(
                                onClick = { viewModel.cancelVoiceRecording() },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = appStr(R.string.action_cancel),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    IconButton(
                        onClick = { showStickerDrawer = !showStickerDrawer },
                        modifier = Modifier.testTag("chat_stickers_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EmojiEmotions,
                            contentDescription = appStr(R.string.stickers_drawer_title),
                            tint = if (showStickerDrawer) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("chat_attach_photo_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = appStr(R.string.chat_attach_photo_cd),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("chat_attach_file_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AttachFile,
                            contentDescription = appStr(R.string.chat_attach_file_cd),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }

                    TextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        placeholder = {
                            Text(
                                if (isInternet) appStr(R.string.chat_placeholder_internet)
                                else appStr(R.string.chat_placeholder_nearby),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input"),
                    )

                    Spacer(Modifier.width(6.dp))

                    if (draftText.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp),
                        ) {
                            IconButton(
                                onClick = {
                                    val text = draftText
                                    draftText = ""
                                    viewModel.sendTextMessage(conversationId, text)
                                },
                                modifier = Modifier.testTag("chat_send_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = appStr(R.string.chat_send_cd),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = if (voiceRecordingState.isRecording) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .pointerInput(conversationId, hasAudioPermission) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        if (!hasAudioPermission) {
                                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            return@awaitEachGesture
                                        }
                                        val started = viewModel.startVoiceRecording(conversationId)
                                        if (!started) {
                                            scope.launch { snackbarHostState.showSnackbar(micUnavailableMsg) }
                                            return@awaitEachGesture
                                        }
                                        var cancelledBySwipe = false
                                        val cancelThresholdPx = -84.dp.toPx()
                                        var totalDragX = 0f
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) {
                                                break
                                            }
                                            totalDragX += change.position.x - change.previousPosition.x
                                            if (totalDragX < cancelThresholdPx) {
                                                cancelledBySwipe = true
                                                viewModel.cancelVoiceRecording()
                                                break
                                            }
                                            change.consume()
                                        }
                                        if (!cancelledBySwipe) {
                                            val elapsed = viewModel.voiceRecordingState.value.elapsedMs
                                            if (elapsed < 400L) {
                                                viewModel.cancelVoiceRecording()
                                                scope.launch { snackbarHostState.showSnackbar(holdMicHintMsg) }
                                            } else {
                                                viewModel.stopAndSendVoiceRecording(conversationId)
                                            }
                                        }
                                    }
                                }
                                .testTag("mic_hold_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Mic,
                                    contentDescription = appStr(R.string.voice_mic_cd),
                                    tint = if (voiceRecordingState.isRecording) {
                                        MaterialTheme.colorScheme.onError
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            items(
                items = messages,
                key = { it.messageId },
            ) { msg ->
                when (msg.type) {
                    MessageType.SYSTEM -> {
                        SystemMessagePill(text = msg.body)
                    }
                    else -> {
                        ChatMessageBubble(
                            message = msg,
                            showSenderName = isRoom && !msg.isFromMe,
                            nowMillis = nowMillis,
                            playbackState = voicePlaybackState,
                            onToggleVoicePlay = { msgId, path ->
                                viewModel.toggleVoicePlayback(msgId, path)
                            },
                            onSeekVoice = { msgId, fraction ->
                                viewModel.seekVoicePlayback(msgId, fraction)
                            },
                            onImageClick = { path -> previewImagePath = path },
                            onFileClick = { fileMsg ->
                                openReceivedFile(
                                    context = context,
                                    appResources = appResources,
                                    message = fileMsg,
                                    onError = { err ->
                                        scope.launch { snackbarHostState.showSnackbar(err) }
                                    },
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    if (showStickerMaker) {
        StickerMakerDialog(
            onDismiss = { showStickerMaker = false },
            onCreateSticker = { croppedBitmap, label, isCircle ->
                showStickerMaker = false
                viewModel.createAndSendCustomSticker(
                    conversationId = conversationId,
                    croppedBitmap = croppedBitmap,
                    label = label,
                    isCircle = isCircle,
                )
            },
        )
    }

    if (showPeerProfile && conv != null) {
        ProfileViewDialog(
            payload = ProfileViewPayload(
                displayName = conv.title,
                userNumber = conv.peerUserNumber.orEmpty(),
                colorIndex = conv.avatarColorIndex,
                borderId = conv.avatarBorderId,
                avatarThumbnailBase64 = conv.avatarThumbnailBase64,
                bannerThumbnailBase64 = conv.bannerThumbnailBase64,
                isOnline = isConnected,
                isGroup = isRoom,
                isInternet = isInternet,
                safetyFingerprint = safetyFingerprint,
                roomCode = conv.roomCode,
            ),
            onDismiss = { showPeerProfile = false },
        )
    }

    if (showEphemeralSheet && conv != null) {
        EphemeralTimerBottomSheet(
            currentTtl = conv.ephemeralTtlSeconds,
            onDismiss = { showEphemeralSheet = false },
            onSelect = { ttl ->
                showEphemeralSheet = false
                viewModel.updateEphemeralSetting(conversationId, ttl)
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(appStr(R.string.chat_delete_title)) },
            text = { Text(appStr(R.string.chat_delete_desc)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteConversation(conversationId)
                        onBack()
                    }
                ) {
                    Text(appStr(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(appStr(R.string.action_cancel))
                }
            },
        )
    }

    if (showSafetyDialog && conv != null) {
        SafetyFingerprintDialog(
            peerTitle = conv.title,
            isRoom = isRoom,
            roomCode = conv.roomCode,
            fingerprint = safetyFingerprint,
            transportLabel = if (isInternet) appStr(R.string.internet_title) else appStr(R.string.nav_radar),
            onDismiss = { showSafetyDialog = false },
        )
    }

    if (previewImagePath != null) {
        Dialog(onDismissRequest = { previewImagePath = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Box {
                    AsyncImage(
                        model = File(previewImagePath!!),
                        contentDescription = appStr(R.string.chat_full_photo_cd),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp),
                    )
                    IconButton(
                        onClick = { previewImagePath = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = appStr(R.string.chat_close_photo_cd))
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemMessagePill(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(100.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: MessageEntity,
    showSenderName: Boolean,
    nowMillis: Long,
    playbackState: VoicePlaybackState,
    onToggleVoicePlay: (String, String) -> Unit,
    onSeekVoice: (String, Float) -> Unit,
    onImageClick: (String) -> Unit,
    onFileClick: (MessageEntity) -> Unit,
) {
    val context = LocalContext.current
    val extendedColors = LocalNearChatColors.current
    val isMe = message.isFromMe
    val isSticker = message.type == MessageType.STICKER

    val bubbleShape = if (isMe) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp)
    }
    val bubbleColor = when {
        isSticker -> Color.Transparent
        isMe -> extendedColors.outgoingBubble
        else -> extendedColors.incomingBubble
    }
    val textColor = when {
        isSticker -> MaterialTheme.colorScheme.onSurfaceVariant
        isMe -> extendedColors.onOutgoingBubble
        else -> extendedColors.onIncomingBubble
    }

    val remainingSeconds = message.expiresAt?.let { ((it - nowMillis) / 1000L).coerceAtLeast(0L) }
    val timeText = remember(message.createdAt) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(message.createdAt))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (showSenderName) {
            PeerAvatar(
                displayName = message.senderName,
                colorIndex = message.senderAvatarColorIndex,
                size = 32.dp,
                borderId = message.senderBorderId,
            )
            Spacer(Modifier.width(8.dp))
        }

        Surface(
            shape = bubbleShape,
            color = bubbleColor,
            tonalElevation = if (isMe || isSticker) 0.dp else 1.dp,
            modifier = Modifier.widthIn(max = 304.dp),
        ) {
            Column(
                modifier = if (isSticker) {
                    Modifier.padding(4.dp)
                } else {
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showSenderName && !isSticker) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                when (message.type) {
                    MessageType.IMAGE -> {
                        val path = message.attachmentLocalPath
                        if (!path.isNullOrBlank() && File(path).exists()) {
                            AsyncImage(
                                model = File(path),
                                contentDescription = appStr(R.string.chat_shared_photo_cd),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onImageClick(path) },
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoLibrary,
                                    contentDescription = null,
                                    tint = textColor,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = appStr(R.string.chat_receiving_photo),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textColor,
                                )
                            }
                        }
                        if (message.status == MessageStatus.SENDING) {
                            LinearProgressIndicator(
                                progress = { message.transferProgress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    MessageType.FILE -> {
                        val ext = (message.attachmentName ?: "")
                            .substringAfterLast('.', "")
                            .uppercase()
                            .take(4)
                            .ifBlank { "DOC" }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = textColor.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onFileClick(message) },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(10.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isMe) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(42.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.InsertDriveFile,
                                                contentDescription = null,
                                                tint = if (isMe) textColor else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = ext,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isMe) textColor else MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = message.attachmentName ?: message.body,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = textColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${Formatter.formatShortFileSize(context, message.attachmentSizeBytes)} · ${appStr(R.string.chat_tap_open_doc)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = textColor.copy(alpha = 0.78f),
                                    )
                                }
                            }
                        }
                        if (message.status == MessageStatus.SENDING) {
                            LinearProgressIndicator(
                                progress = { message.transferProgress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    MessageType.VOICE -> {
                        val isThisLoaded = playbackState.playingMessageId == message.messageId
                        val isThisPlaying = isThisLoaded && playbackState.isPlaying
                        val totalMs = if (isThisLoaded && playbackState.durationMs > 0L) {
                            playbackState.durationMs
                        } else {
                            message.durationMs
                        }
                        val progress = if (isThisLoaded) playbackState.progress else 0f
                        val path = message.attachmentLocalPath
                        val canPlay = !path.isNullOrBlank() && File(path).exists()

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isMe) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = canPlay) {
                                        if (path != null) {
                                            onToggleVoicePlay(message.messageId, path)
                                        }
                                    }
                                    .testTag("voice_play_button_${message.messageId}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isThisPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = appStr(
                                            if (isThisPlaying) R.string.voice_pause_cd else R.string.voice_play_cd
                                        ),
                                        tint = if (isMe) textColor else MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                VoiceWaveformStrip(
                                    progress = progress,
                                    activeColor = if (isMe) textColor else MaterialTheme.colorScheme.primary,
                                    inactiveColor = textColor.copy(alpha = 0.3f),
                                    seed = message.messageId.hashCode(),
                                )
                                if (isThisLoaded) {
                                    Slider(
                                        value = progress,
                                        onValueChange = { onSeekVoice(message.messageId, it) },
                                        modifier = Modifier.height(22.dp),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = if (isThisLoaded) {
                                            VoiceAudioController.formatDurationMs(playbackState.positionMs)
                                        } else {
                                            appStr(R.string.voice_note_label)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = textColor.copy(alpha = 0.8f),
                                    )
                                    Text(
                                        text = VoiceAudioController.formatDurationMs(totalMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = textColor.copy(alpha = 0.85f),
                                    )
                                }
                            }
                        }
                        if (message.status == MessageStatus.SENDING) {
                            LinearProgressIndicator(
                                progress = { message.transferProgress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    MessageType.STICKER -> {
                        StickerMessageContent(
                            stickerId = message.body,
                            localFilePath = message.attachmentLocalPath,
                            stickerLabel = message.stickerLabel,
                            size = 136.dp,
                        )
                    }

                    else -> {
                        Text(
                            text = message.body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor,
                        )
                    }
                }

                // Timestamp, E2EE Lock, TTL, & Read Receipt Checkmarks
                val metaContent: @Composable () -> Unit = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (message.encrypted) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = appStr(R.string.e2ee_badge_label),
                                tint = textColor.copy(alpha = 0.72f),
                                modifier = Modifier.size(11.dp),
                            )
                        }
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor.copy(alpha = 0.72f),
                        )
                        if (remainingSeconds != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Timer,
                                    contentDescription = appStr(R.string.action_ephemeral_timer),
                                    tint = if (isMe && !isSticker) textColor else extendedColors.ephemeralAccent,
                                    modifier = Modifier.size(12.dp),
                                )
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    text = "${remainingSeconds}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isMe && !isSticker) textColor else extendedColors.ephemeralAccent,
                                )
                            }
                        } else if (message.ttlSeconds == EphemeralPreset.ON_DISCONNECT) {
                            Text(
                                text = appStr(R.string.ephemeral_short_exit),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isMe && !isSticker) textColor.copy(alpha = 0.85f) else extendedColors.ephemeralAccent,
                            )
                        }
                        if (isMe) {
                            MessageStatusCheckIcon(
                                message = message,
                                mutedTint = textColor.copy(alpha = 0.72f),
                                readTint = Color(0xFF38BDF8),
                            )
                        }
                    }
                }

                if (isSticker) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.82f),
                        modifier = Modifier.align(if (isMe) Alignment.End else Alignment.Start),
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)) {
                            metaContent()
                        }
                    }
                } else {
                    metaContent()
                }
            }
        }
    }
}

@Composable
private fun VoiceWaveformStrip(
    progress: Float,
    activeColor: Color,
    inactiveColor: Color,
    seed: Int,
) {
    val heights = remember(seed) {
        List(24) { idx ->
            val v = abs((seed * 31 + idx * 17) % 100) / 100f
            0.28f + v * 0.72f
        }
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp),
    ) {
        val count = heights.size
        val step = size.width / count.toFloat()
        val barWidth = (step * 0.56f).coerceAtLeast(3f)
        val activeThreshold = (progress * count).toInt()
        heights.forEachIndexed { idx, hRatio ->
            val barH = size.height * hRatio
            val top = (size.height - barH) / 2f
            drawRoundRect(
                color = if (idx <= activeThreshold && progress > 0f) activeColor else inactiveColor,
                topLeft = Offset(idx * step, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
private fun MessageStatusCheckIcon(
    message: MessageEntity,
    mutedTint: Color,
    readTint: Color,
) {
    when (message.status) {
        MessageStatus.SENDING -> {
            Icon(
                imageVector = Icons.Filled.Schedule,
                contentDescription = appStr(R.string.status_sending_cd),
                tint = mutedTint,
                modifier = Modifier.size(13.dp),
            )
        }
        MessageStatus.SENT -> {
            Icon(
                imageVector = Icons.Filled.Done,
                contentDescription = appStr(R.string.status_sent_cd),
                tint = mutedTint,
                modifier = Modifier.size(14.dp),
            )
        }
        MessageStatus.DELIVERED -> {
            Icon(
                imageVector = Icons.Filled.DoneAll,
                contentDescription = appStr(R.string.status_delivered_cd),
                tint = mutedTint,
                modifier = Modifier.size(15.dp),
            )
        }
        MessageStatus.READ -> {
            Icon(
                imageVector = Icons.Filled.DoneAll,
                contentDescription = appStr(R.string.status_read_cd),
                tint = readTint,
                modifier = Modifier
                    .size(15.dp)
                    .testTag("msg_status_read_${message.messageId}"),
            )
        }
        MessageStatus.FAILED -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = appStr(R.string.chat_not_delivered),
                    tint = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = appStr(R.string.chat_not_delivered),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.errorContainer,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EphemeralTimerBottomSheet(
    currentTtl: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val options = listOf(
        Triple(EphemeralPreset.OFF, appStr(R.string.ephemeral_off_title), appStr(R.string.ephemeral_off_desc)),
        Triple(EphemeralPreset.TEN_SECONDS, appStr(R.string.ephemeral_10s_title), appStr(R.string.ephemeral_10s_desc)),
        Triple(EphemeralPreset.THIRTY_SECONDS, appStr(R.string.ephemeral_30s_title), appStr(R.string.ephemeral_30s_desc)),
        Triple(EphemeralPreset.FIVE_MINUTES, appStr(R.string.ephemeral_5m_title), appStr(R.string.ephemeral_5m_desc)),
        Triple(EphemeralPreset.ON_DISCONNECT, appStr(R.string.ephemeral_exit_title), appStr(R.string.ephemeral_exit_desc)),
    )

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = appStr(R.string.ephemeral_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = appStr(R.string.ephemeral_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            options.forEach { (ttl, title, subtitle) ->
                ListItem(
                    headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
                    supportingContent = { Text(subtitle) },
                    leadingContent = {
                        RadioButton(
                            selected = currentTtl == ttl,
                            onClick = { onSelect(ttl) },
                        )
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(ttl) },
                )
            }
        }
    }
}

private fun openReceivedFile(
    context: Context,
    appResources: android.content.res.Resources,
    message: MessageEntity,
    onError: (String) -> Unit,
) {
    val path = message.attachmentLocalPath
    if (path.isNullOrBlank()) {
        onError(appResources.getString(R.string.chat_file_transferring))
        return
    }
    val file = File(path)
    if (!file.exists()) {
        onError(appResources.getString(R.string.chat_file_missing))
        return
    }
    val authority = "${context.packageName}.fileprovider"
    val contentUri = runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrNull()
    if (contentUri == null) {
        onError(appResources.getString(R.string.chat_file_open_error))
        return
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(contentUri, message.attachmentMimeType ?: "*/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(
                intent,
                appResources.getString(R.string.chat_file_open_chooser, message.attachmentName ?: "file"),
            )
        )
    }.onFailure {
        onError(appResources.getString(R.string.chat_file_no_app))
    }
}
