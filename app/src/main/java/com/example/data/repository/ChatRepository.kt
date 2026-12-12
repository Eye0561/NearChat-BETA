package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.crypto.E2eeCryptoManager
import com.example.data.local.ConversationEntity
import com.example.data.local.ConversationType
import com.example.data.local.EphemeralPreset
import com.example.data.local.MessageEntity
import com.example.data.local.MessageStatus
import com.example.data.local.MessageType
import com.example.data.local.NearChatDao
import com.example.data.local.PeerEntity
import com.example.data.local.TransportMode
import com.example.data.p2p.ConnectedPeerSession
import com.example.data.p2p.DiscoveredRoom
import com.example.data.p2p.HostedRoomInfo
import com.example.data.p2p.MeshEvent
import com.example.data.p2p.NearbyMeshCoordinator
import com.example.data.p2p.P2pPacket
import com.example.data.p2p.PacketType
import com.example.data.preferences.BorderIds
import com.example.data.preferences.CustomStickerItem
import com.example.data.preferences.UserProfile
import com.example.data.preferences.UserProfileStore
import com.example.data.remote.DirectoryUser
import com.example.data.remote.EncryptedMessageContent
import com.example.data.remote.InternetRelayRepository
import com.example.data.remote.RelayConversationDoc
import com.example.data.remote.RelayMessageDoc
import com.example.data.remote.authStateFlow
import com.example.media.VoiceAudioController
import com.example.notifications.NearChatNotificationManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.SecretKey

class ChatRepository(
    private val context: Context,
    private val dao: NearChatDao,
    val profileStore: UserProfileStore,
    val mesh: NearbyMeshCoordinator,
    val crypto: E2eeCryptoManager,
    val notificationManager: NearChatNotificationManager,
    relayLazy: Lazy<InternetRelayRepository>,
) {
    private val relay: InternetRelayRepository by relayLazy
    val audioController: VoiceAudioController = VoiceAudioController(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val seenMessageIds = LinkedHashSet<String>()
    private val payloadToIncomingMedia = ConcurrentHashMap<Long, IncomingMediaMeta>()

    private data class IncomingMediaMeta(
        val messageId: String,
        val conversationId: String,
        val encrypted: Boolean,
        val conversationType: String,
        val senderPeerUuid: String,
        val senderPublicKeyBase64: String?,
        val fileName: String,
    )

    private val _currentUser = MutableStateFlow<FirebaseUser?>(null)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val _relayStatusMessage = MutableStateFlow<String?>(null)
    val relayStatusMessage: StateFlow<String?> = _relayStatusMessage.asStateFlow()

    private val _questUnlockedEvent = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val questUnlockedEvent: SharedFlow<String> = _questUnlockedEvent.asSharedFlow()

    private val relayConversationsById = ConcurrentHashMap<String, RelayConversationDoc>()
    private val messageListenerJobs = ConcurrentHashMap<String, Job>()
    private var conversationsListenerJob: Job? = null

    @Volatile
    private var isAppInForeground: Boolean = true

    @Volatile
    private var activeConversationId: String? = null

    val userProfile: StateFlow<UserProfile> = profileStore.profileFlow
        .stateIn(scope, SharingStarted.Eagerly, UserProfile())

    val conversations: Flow<List<ConversationEntity>> = dao.observeConversations()

    val onlinePeerUuids: StateFlow<Set<String>> = mesh.connectedSessions
        .map { sessions -> sessions.values.mapNotNull { it.peerUuid }.toSet() }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    val discoveredRooms: StateFlow<List<DiscoveredRoom>> = combine(
        mesh.connectedSessions,
        dao.observeConversations(),
    ) { sessions, existingConversations ->
        val joinedCodes = existingConversations.mapNotNull { it.roomCode }.toSet()
        sessions.values
            .flatMap { session ->
                session.hostedRooms.map { room ->
                    DiscoveredRoom(
                        roomCode = room.roomCode,
                        title = room.title,
                        hostName = session.nickname,
                        hostEndpointId = session.endpointId,
                        ephemeralTtlSeconds = room.ephemeralTtlSeconds,
                    )
                }
            }
            .distinctBy { it.roomCode }
            .filterNot { it.roomCode in joinedCodes }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        scope.launch {
            profileStore.ensurePeerUuid()
            profileStore.ensureUserNumber()
            crypto.getOrCreateIdentityPublicKeyBase64()
            val lang = profileStore.profileFlow.first().appLanguageTag
            notificationManager.ensureChannels(lang.ifBlank { "en" })
        }
        observeMeshEvents()
        observeAuthAndRelay()
        startEphemeralSweeper()
    }

    fun setAppForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
    }

    fun setActiveConversation(conversationId: String?) {
        activeConversationId = conversationId
        if (!conversationId.isNullOrBlank()) {
            notificationManager.cancelConversationNotification(conversationId)
        }
    }

    fun clearRelayStatusMessage() {
        _relayStatusMessage.value = null
    }

    fun observeConversation(conversationId: String): Flow<ConversationEntity?> =
        dao.observeConversation(conversationId)

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        dao.observeMessages(conversationId)

    suspend fun markConversationRead(conversationId: String) = withContext(Dispatchers.IO) {
        dao.markConversationRead(conversationId)
        notificationManager.cancelConversationNotification(conversationId)
        val unreadIncoming = dao.getUnreadIncomingMessages(conversationId)
        if (unreadIncoming.isEmpty()) return@withContext
        val unreadIds = unreadIncoming.map { it.messageId }
        val now = System.currentTimeMillis()
        dao.markIncomingMessagesAcked(unreadIds, now)

        val conv = dao.getConversation(conversationId) ?: return@withContext
        if (conv.transportMode == TransportMode.INTERNET) {
            relay.markMessagesAsRead(conversationId, unreadIds)
        } else {
            val targets = resolveTargetEndpoints(conv)
            if (targets.isNotEmpty()) {
                val profile = profileStore.profileFlow.first()
                val packet = P2pPacket(
                    packetType = PacketType.READ_RECEIPT,
                    messageId = UUID.randomUUID().toString(),
                    senderPeerUuid = profile.peerUuid,
                    senderNickname = profile.nickname.ifBlank { "NearChat User" },
                    conversationType = conv.type,
                    roomCode = conv.roomCode,
                    body = unreadIds.joinToString(","),
                    createdAt = now,
                )
                mesh.sendPacketBytes(targets, packet)
            }
        }
    }

    suspend fun recordStickerCreatedQuest() = withContext(Dispatchers.IO) {
        recordQuest(stickersCreated = 1)
    }

    suspend fun recordStoriesSharedQuest() = withContext(Dispatchers.IO) {
        recordQuest(storiesShared = 1)
    }

    suspend fun sendEmailVerificationLink(): Result<Unit> = withContext(Dispatchers.IO) {
        relay.sendEmailVerificationLink()
    }

    suspend fun refreshEmailVerificationStatus(): Result<Boolean> = withContext(Dispatchers.IO) {
        val result = relay.reloadAndCheckEmailVerified()
        if (result.getOrDefault(false)) {
            val profile = profileStore.profileFlow.first()
            relay.publishSignedInIdentity(profile)
        }
        result
    }

    private suspend fun recordQuest(
        voiceSent: Int = 0,
        stickersCreated: Int = 0,
        documentsSent: Int = 0,
        encryptedMessagesSent: Int = 0,
        roomsJoinedOrCreated: Int = 0,
        storiesShared: Int = 0,
        voiceCallsCompleted: Int = 0,
    ) {
        val unlocked = profileStore.recordQuestEvent(
            voiceSent = voiceSent,
            stickersCreated = stickersCreated,
            documentsSent = documentsSent,
            encryptedMessagesSent = encryptedMessagesSent,
            roomsJoinedOrCreated = roomsJoinedOrCreated,
            storiesShared = storiesShared,
            voiceCallsCompleted = voiceCallsCompleted,
        )
        unlocked.forEach { borderId ->
            _questUnlockedEvent.tryEmit(borderId)
        }
    }

    suspend fun getLocalPublicKeyFingerprint(): String = withContext(Dispatchers.IO) {
        val pub = crypto.getOrCreateIdentityPublicKeyBase64()
        crypto.sha256Hex(pub).take(16).chunked(4).joinToString(" ")
    }

    suspend fun getSafetyFingerprint(conversationId: String): String? = withContext(Dispatchers.IO) {
        val conv = dao.getConversation(conversationId) ?: return@withContext null
        if (conv.type != ConversationType.DIRECT) return@withContext null
        val myPub = crypto.getOrCreateIdentityPublicKeyBase64()
        val peerPub = conv.peerPublicKeyBase64
            ?: conv.peerUuid?.let { dao.getPeer(it)?.publicKeyBase64 }
            ?: return@withContext null
        crypto.computeSafetyFingerprint(myPub, peerPub)
    }

    suspend fun startDiscoveryAndAdvertising() = withContext(Dispatchers.IO) {
        val profile = profileStore.profileFlow.first()
        mesh.startMesh(profile.nickname.ifBlank { "NearChat User" })
    }

    fun stopDiscoveryAndAdvertising() {
        scope.launch { mesh.stopMesh() }
    }

    suspend fun connectToPeer(endpointId: String) = withContext(Dispatchers.IO) {
        val profile = profileStore.profileFlow.first()
        mesh.requestConnection(endpointId, profile.nickname.ifBlank { "NearChat User" })
    }

    suspend fun createGroupRoom(title: String, ephemeralTtlSeconds: Int): String = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifBlank { "Local Room" }.take(32)
        val roomCode = UUID.randomUUID().toString().substring(0, 6).uppercase()
        val conversationId = "room_$roomCode"
        val now = System.currentTimeMillis()
        val roomKey = crypto.generateRoomKey()
        val roomKeyB64 = crypto.roomKeyToBase64(roomKey)

        dao.upsertConversation(
            ConversationEntity(
                conversationId = conversationId,
                type = ConversationType.GROUP_ROOM,
                transportMode = TransportMode.NEARBY,
                title = cleanTitle,
                roomCode = roomCode,
                avatarEmoji = "🛰️",
                avatarColorIndex = (cleanTitle.hashCode().let { if (it < 0) -it else it }) % 8,
                roomKeyBase64 = roomKeyB64,
                ephemeralTtlSeconds = ephemeralTtlSeconds,
                lastMessagePreview = "Room created · Code $roomCode",
                lastMessageAt = now,
            )
        )
        dao.upsertMessage(
            MessageEntity(
                messageId = UUID.randomUUID().toString(),
                conversationId = conversationId,
                senderPeerUuid = userProfile.value.peerUuid,
                senderName = "System",
                isFromMe = false,
                type = MessageType.SYSTEM,
                body = "Encrypted local room created. Nearby connected peers can join with code $roomCode.",
                encrypted = true,
                createdAt = now,
            )
        )
        broadcastRoomAnnouncement(roomCode, cleanTitle, ephemeralTtlSeconds)
        recordQuest(roomsJoinedOrCreated = 1)
        conversationId
    }

    suspend fun joinGroupRoom(room: DiscoveredRoom): String = withContext(Dispatchers.IO) {
        val conversationId = "room_${room.roomCode}"
        val now = System.currentTimeMillis()
        val existing = dao.getConversation(conversationId)
        val myPub = crypto.getOrCreateIdentityPublicKeyBase64()
        if (existing == null) {
            dao.upsertConversation(
                ConversationEntity(
                    conversationId = conversationId,
                    type = ConversationType.GROUP_ROOM,
                    transportMode = TransportMode.NEARBY,
                    title = room.title,
                    roomCode = room.roomCode,
                    avatarEmoji = "🛰️",
                    avatarColorIndex = (room.title.hashCode().let { if (it < 0) -it else it }) % 8,
                    ephemeralTtlSeconds = room.ephemeralTtlSeconds,
                    lastMessagePreview = "Joined ${room.title}",
                    lastMessageAt = now,
                )
            )
            dao.upsertMessage(
                MessageEntity(
                    messageId = UUID.randomUUID().toString(),
                    conversationId = conversationId,
                    senderPeerUuid = userProfile.value.peerUuid,
                    senderName = "System",
                    isFromMe = false,
                    type = MessageType.SYSTEM,
                    body = "Joined local room \"${room.title}\" hosted nearby.",
                    createdAt = now,
                )
            )
        }
        val profile = profileStore.profileFlow.first()
        val packet = P2pPacket(
            packetType = PacketType.ROOM_JOIN,
            messageId = UUID.randomUUID().toString(),
            senderPeerUuid = profile.peerUuid,
            senderUserNumber = profile.userNumber.ifBlank { null },
            senderNickname = profile.nickname.ifBlank { "NearChat User" },
            senderAvatarEmoji = "",
            senderAvatarColorIndex = profile.avatarColorIndex,
            senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
            senderPublicKeyBase64 = myPub,
            conversationType = ConversationType.GROUP_ROOM,
            roomCode = room.roomCode,
            roomTitle = room.title,
            ttlSeconds = room.ephemeralTtlSeconds,
            createdAt = now,
        )
        recordSeenMessage(packet.messageId)
        mesh.sendPacketBytes(mesh.connectedSessions.value.keys.toList(), packet)
        recordQuest(roomsJoinedOrCreated = 1)
        conversationId
    }

    suspend fun openOrCreateDirectChat(session: ConnectedPeerSession): String? = withContext(Dispatchers.IO) {
        val peerUuid = session.peerUuid ?: return@withContext null
        val conversationId = "dm_$peerUuid"
        val existing = dao.getConversation(conversationId)
        val borderId = BorderIds.sanitize(session.avatarBorderId)
        if (existing == null) {
            dao.upsertConversation(
                ConversationEntity(
                    conversationId = conversationId,
                    type = ConversationType.DIRECT,
                    transportMode = TransportMode.NEARBY,
                    title = session.nickname,
                    peerUuid = peerUuid,
                    peerUserNumber = session.userNumber,
                    avatarEmoji = "",
                    avatarColorIndex = session.avatarColorIndex,
                    avatarBorderId = borderId,
                    avatarThumbnailBase64 = session.avatarBase64,
                    bannerThumbnailBase64 = session.bannerBase64,
                    peerPublicKeyBase64 = session.publicKeyBase64,
                    lastMessagePreview = "E2EE Nearby chat ready",
                    lastMessageAt = System.currentTimeMillis(),
                )
            )
        } else {
            val updatedNum = session.userNumber ?: existing.peerUserNumber
            val updatedPub = session.publicKeyBase64 ?: existing.peerPublicKeyBase64
            val updatedBanner = session.bannerBase64 ?: existing.bannerThumbnailBase64
            if (updatedNum != existing.peerUserNumber ||
                updatedPub != existing.peerPublicKeyBase64 ||
                borderId != existing.avatarBorderId ||
                updatedBanner != existing.bannerThumbnailBase64
            ) {
                dao.upsertConversation(
                    existing.copy(
                        peerUserNumber = updatedNum,
                        peerPublicKeyBase64 = updatedPub,
                        avatarBorderId = borderId,
                        bannerThumbnailBase64 = updatedBanner,
                    )
                )
            }
        }
        conversationId
    }

    // --- Internet Relay Actions ---

    suspend fun searchInternetUsers(query: String): Result<List<DirectoryUser>> = withContext(Dispatchers.IO) {
        relay.searchUsersByEmailOrNickname(query)
    }

    suspend fun openOrCreateInternetDirectChat(peer: DirectoryUser): Result<String> = withContext(Dispatchers.IO) {
        val profile = profileStore.profileFlow.first()
        val result = relay.openOrCreateDirectConversation(profile, peer)
        result.map { doc ->
            syncRelayConversationToRoom(
                doc = doc,
                explicitPeerUserNumber = peer.userNumber.ifBlank { null },
            )
            doc.id
        }.onFailure { err ->
            _relayStatusMessage.value = err.localizedMessage ?: "Failed to open Internet chat."
        }
    }

    suspend fun createInternetGroupRoom(
        title: String,
        ttlSeconds: Int,
        invitedPeers: List<DirectoryUser>,
    ): Result<String> = withContext(Dispatchers.IO) {
        val profile = profileStore.profileFlow.first()
        val result = relay.createInternetGroupRoom(profile, title, ttlSeconds, invitedPeers)
        result.map { (doc, roomKeyB64) ->
            syncRelayConversationToRoom(doc, explicitRoomKeyB64 = roomKeyB64)
            recordQuest(roomsJoinedOrCreated = 1)
            doc.id
        }.onFailure { err ->
            _relayStatusMessage.value = err.localizedMessage ?: "Failed to create Internet room."
        }
    }

    suspend fun joinInternetGroupRoomByCode(roomCode: String): Result<String> = withContext(Dispatchers.IO) {
        val profile = profileStore.profileFlow.first()
        val result = relay.joinInternetGroupRoomByCode(profile, roomCode)
        result.map { doc ->
            syncRelayConversationToRoom(doc)
            recordQuest(roomsJoinedOrCreated = 1)
            doc.id
        }.onFailure { err ->
            _relayStatusMessage.value = err.localizedMessage ?: "Could not join room."
        }
    }

    suspend fun sendTextMessage(conversationId: String, text: String) = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return@withContext
        val conversation = dao.getConversation(conversationId) ?: return@withContext
        val profile = profileStore.profileFlow.first()

        if (conversation.transportMode == TransportMode.INTERNET) {
            sendInternetTextMessage(conversation, profile, trimmed)
            return@withContext
        }

        val now = System.currentTimeMillis()
        val msgId = UUID.randomUUID().toString()
        val ttl = conversation.ephemeralTtlSeconds
        val expiresAt = if (ttl > 0) now + ttl * 1000L else null
        val targets = resolveTargetEndpoints(conversation)
        val status = if (targets.isNotEmpty()) MessageStatus.SENT else MessageStatus.FAILED

        val aesKey = resolveNearbyAesKey(conversation, profile.peerUuid)
        val myPub = crypto.getOrCreateIdentityPublicKeyBase64()
        val encrypted = aesKey?.let { crypto.encryptText(it, trimmed, aad = "$conversationId|$msgId") }

        val message = MessageEntity(
            messageId = msgId,
            conversationId = conversationId,
            senderPeerUuid = profile.peerUuid,
            senderName = profile.nickname.ifBlank { "Me" },
            senderAvatarEmoji = "",
            senderAvatarColorIndex = profile.avatarColorIndex,
            senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
            isFromMe = true,
            type = MessageType.TEXT,
            body = trimmed,
            status = status,
            encrypted = encrypted != null,
            ttlSeconds = ttl,
            expiresAt = expiresAt,
            createdAt = now,
        )
        recordSeenMessage(msgId)
        dao.upsertMessage(message)
        dao.updateConversationPreview(conversationId, trimmed, now, incrementUnread = false)

        if (targets.isNotEmpty()) {
            val packet = P2pPacket(
                packetType = PacketType.CHAT_TEXT,
                messageId = msgId,
                senderPeerUuid = profile.peerUuid,
                senderUserNumber = profile.userNumber.ifBlank { null },
                senderNickname = profile.nickname.ifBlank { "NearChat User" },
                senderAvatarEmoji = "",
                senderAvatarColorIndex = profile.avatarColorIndex,
                senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
                senderPublicKeyBase64 = myPub,
                conversationType = conversation.type,
                roomCode = conversation.roomCode,
                roomTitle = if (conversation.type == ConversationType.GROUP_ROOM) conversation.title else null,
                body = encrypted?.ciphertextBase64 ?: trimmed,
                ivBase64 = encrypted?.ivBase64,
                encrypted = encrypted != null,
                ttlSeconds = ttl,
                createdAt = now,
            )
            mesh.sendPacketBytes(targets, packet)
            recordQuest(encryptedMessagesSent = 1)
        }
    }

    private suspend fun sendInternetTextMessage(
        conversation: ConversationEntity,
        profile: UserProfile,
        trimmed: String,
    ) {
        val myUid = relay.currentUserUid() ?: run {
            _relayStatusMessage.value = "Sign in with Google on the Internet tab to send messages."
            return
        }
        val relayDoc = relayConversationsById[conversation.conversationId]
        val memberUids = relayDoc?.memberUids
            ?: listOfNotNull(myUid, conversation.peerUuid).distinct()
        val aesKey = resolveInternetAesKey(conversation, relayDoc, myUid) ?: run {
            _relayStatusMessage.value = "Waiting for peer's encryption key to finish syncing."
            return
        }

        val now = System.currentTimeMillis()
        val msgId = UUID.randomUUID().toString()
        val ttl = conversation.ephemeralTtlSeconds
        val expiresAt = if (ttl > 0) now + ttl * 1000L else null

        val localEntity = MessageEntity(
            messageId = msgId,
            conversationId = conversation.conversationId,
            senderPeerUuid = myUid,
            senderName = profile.nickname.ifBlank { "Me" },
            senderAvatarEmoji = "",
            senderAvatarColorIndex = profile.avatarColorIndex,
            senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
            isFromMe = true,
            type = MessageType.TEXT,
            body = trimmed,
            status = MessageStatus.SENDING,
            encrypted = true,
            ttlSeconds = ttl,
            expiresAt = expiresAt,
            createdAt = now,
        )
        recordSeenMessage(msgId)
        dao.upsertMessage(localEntity)
        dao.updateConversationPreview(conversation.conversationId, trimmed, now, incrementUnread = false)

        val result = relay.sendEncryptedMessage(
            conversationId = conversation.conversationId,
            messageId = msgId,
            localProfile = profile,
            memberUids = memberUids,
            aesKey = aesKey,
            messageType = MessageType.TEXT,
            content = EncryptedMessageContent(body = trimmed),
            ttlSeconds = ttl,
        )
        if (result.isSuccess) {
            dao.updateTransferState(msgId, 1f, MessageStatus.DELIVERED)
            recordQuest(encryptedMessagesSent = 1)
        } else {
            dao.updateTransferState(msgId, 0f, MessageStatus.FAILED)
            _relayStatusMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to send message."
        }
    }

    suspend fun sendMediaAttachment(conversationId: String, sourceUri: Uri, isImage: Boolean) = withContext(Dispatchers.IO) {
        val conversation = dao.getConversation(conversationId) ?: return@withContext
        val profile = profileStore.profileFlow.first()
        val copied = copyUriToChatMedia(sourceUri, isImage) ?: return@withContext

        if (conversation.transportMode == TransportMode.INTERNET) {
            sendInternetMediaAttachment(conversation, profile, copied, isImage)
            return@withContext
        }

        val now = System.currentTimeMillis()
        val msgId = UUID.randomUUID().toString()
        val ttl = conversation.ephemeralTtlSeconds
        val expiresAt = if (ttl > 0) now + ttl * 1000L else null
        val targets = resolveTargetEndpoints(conversation)
        val aesKey = resolveNearbyAesKey(conversation, profile.peerUuid)
        val myPub = crypto.getOrCreateIdentityPublicKeyBase64()

        val messageType = if (isImage) MessageType.IMAGE else MessageType.FILE
        val preview = if (isImage) "📷 Photo" else "📎 ${copied.displayName}"

        val encryptedFile = if (aesKey != null) {
            val encTarget = File(context.cacheDir, "enc_tx_$msgId.bin")
            if (crypto.encryptFile(aesKey, copied.file, encTarget, aad = "$conversationId|$msgId|file")) {
                encTarget
            } else {
                null
            }
        } else {
            null
        }
        val encryptedTitle = aesKey?.let {
            crypto.encryptText(it, copied.displayName, aad = "$conversationId|$msgId|name")
        }

        val entity = MessageEntity(
            messageId = msgId,
            conversationId = conversationId,
            senderPeerUuid = profile.peerUuid,
            senderName = profile.nickname.ifBlank { "Me" },
            senderAvatarEmoji = "",
            senderAvatarColorIndex = profile.avatarColorIndex,
            senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
            isFromMe = true,
            type = messageType,
            body = copied.displayName,
            attachmentLocalPath = copied.file.absolutePath,
            attachmentName = copied.displayName,
            attachmentMimeType = copied.mimeType,
            attachmentSizeBytes = copied.file.length(),
            transferProgress = if (targets.isNotEmpty()) 0.05f else 1f,
            status = if (targets.isNotEmpty()) MessageStatus.SENDING else MessageStatus.FAILED,
            encrypted = encryptedFile != null && encryptedTitle != null,
            ttlSeconds = ttl,
            expiresAt = expiresAt,
            createdAt = now,
        )
        recordSeenMessage(msgId)
        dao.upsertMessage(entity)
        dao.updateConversationPreview(conversationId, preview, now, incrementUnread = false)

        if (targets.isNotEmpty()) {
            val fileToSend = encryptedFile ?: copied.file
            val payloadId = mesh.sendFilePayload(targets, fileToSend) { pid ->
                P2pPacket(
                    packetType = PacketType.MEDIA_HEADER,
                    messageId = msgId,
                    senderPeerUuid = profile.peerUuid,
                    senderNickname = profile.nickname.ifBlank { "NearChat User" },
                    senderAvatarEmoji = "",
                    senderAvatarColorIndex = profile.avatarColorIndex,
                    senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
                    senderPublicKeyBase64 = myPub,
                    conversationType = conversation.type,
                    roomCode = conversation.roomCode,
                    roomTitle = if (conversation.type == ConversationType.GROUP_ROOM) conversation.title else null,
                    body = encryptedTitle?.ciphertextBase64 ?: copied.displayName,
                    ivBase64 = encryptedTitle?.ivBase64,
                    encrypted = encryptedFile != null && encryptedTitle != null,
                    ttlSeconds = ttl,
                    payloadId = pid,
                    attachmentName = copied.displayName,
                    attachmentMimeType = copied.mimeType,
                    attachmentSizeBytes = copied.file.length(),
                    isImage = isImage,
                    createdAt = now,
                )
            }
            if (payloadId != null) {
                payloadToIncomingMedia[payloadId] = IncomingMediaMeta(
                    messageId = msgId,
                    conversationId = conversationId,
                    encrypted = false,
                    conversationType = conversation.type,
                    senderPeerUuid = profile.peerUuid,
                    senderPublicKeyBase64 = myPub,
                    fileName = copied.displayName,
                )
            }
            recordQuest(
                documentsSent = if (!isImage) 1 else 0,
                encryptedMessagesSent = 1,
            )
        }
    }

    private suspend fun sendInternetMediaAttachment(
        conversation: ConversationEntity,
        profile: UserProfile,
        copied: CopiedMedia,
        isImage: Boolean,
    ) {
        val myUid = relay.currentUserUid() ?: run {
            _relayStatusMessage.value = "Sign in with Google on the Internet tab to send attachments."
            copied.file.delete()
            return
        }
        val relayDoc = relayConversationsById[conversation.conversationId]
        val memberUids = relayDoc?.memberUids
            ?: listOfNotNull(myUid, conversation.peerUuid).distinct()
        val aesKey = resolveInternetAesKey(conversation, relayDoc, myUid) ?: run {
            _relayStatusMessage.value = "Waiting for peer's encryption key before sending media."
            copied.file.delete()
            return
        }

        val mediaBytes = if (isImage) {
            compressImageForRelay(copied.file) ?: copied.file.readBytes()
        } else {
            copied.file.readBytes()
        }
        if (mediaBytes.size > InternetRelayRepository.MAX_RELAY_MEDIA_RAW_BYTES) {
            copied.file.delete()
            _relayStatusMessage.value = "Internet Relay supports attachments up to 600 KB. Use Nearby P2P for large files."
            return
        }
        if (isImage) {
            runCatching { copied.file.writeBytes(mediaBytes) }
        }

        val now = System.currentTimeMillis()
        val msgId = UUID.randomUUID().toString()
        val ttl = conversation.ephemeralTtlSeconds
        val expiresAt = if (ttl > 0) now + ttl * 1000L else null
        val messageType = if (isImage) MessageType.IMAGE else MessageType.FILE
        val preview = if (isImage) "📷 Photo" else "📎 ${copied.displayName}"

        val entity = MessageEntity(
            messageId = msgId,
            conversationId = conversation.conversationId,
            senderPeerUuid = myUid,
            senderName = profile.nickname.ifBlank { "Me" },
            senderAvatarEmoji = "",
            senderAvatarColorIndex = profile.avatarColorIndex,
            senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
            isFromMe = true,
            type = messageType,
            body = copied.displayName,
            attachmentLocalPath = copied.file.absolutePath,
            attachmentName = copied.displayName,
            attachmentMimeType = copied.mimeType,
            attachmentSizeBytes = copied.file.length(),
            transferProgress = 0.25f,
            status = MessageStatus.SENDING,
            encrypted = true,
            ttlSeconds = ttl,
            expiresAt = expiresAt,
            createdAt = now,
        )
        recordSeenMessage(msgId)
        dao.upsertMessage(entity)
        dao.updateConversationPreview(conversation.conversationId, preview, now, incrementUnread = false)

        val result = relay.sendEncryptedMessage(
            conversationId = conversation.conversationId,
            messageId = msgId,
            localProfile = profile,
            memberUids = memberUids,
            aesKey = aesKey,
            messageType = messageType,
            content = EncryptedMessageContent(
                body = copied.displayName,
                attachmentName = copied.displayName,
                attachmentMimeType = copied.mimeType,
                attachmentSizeBytes = mediaBytes.size.toLong(),
            ),
            ttlSeconds = ttl,
            mediaBytes = mediaBytes,
        )
        if (result.isSuccess) {
            dao.updateTransferState(msgId, 1f, MessageStatus.DELIVERED)
            recordQuest(
                documentsSent = if (!isImage) 1 else 0,
                encryptedMessagesSent = 1,
            )
        } else {
            dao.updateTransferState(msgId, 0f, MessageStatus.FAILED)
            _relayStatusMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Attachment failed to send."
        }
    }

    suspend fun sendVoiceNote(conversationId: String, audioFile: File, durationMs: Long) = withContext(Dispatchers.IO) {
        if (!audioFile.exists()) return@withContext
        val conversation = dao.getConversation(conversationId) ?: return@withContext
        val profile = profileStore.profileFlow.first()

        val mediaDir = File(context.filesDir, "chat_media").apply { mkdirs() }
        val localFile = File(mediaDir, "voice_${System.currentTimeMillis()}.m4a")
        runCatching { audioFile.copyTo(localFile, overwrite = true) }
        runCatching { audioFile.delete() }

        val now = System.currentTimeMillis()
        val msgId = UUID.randomUUID().toString()
        val ttl = conversation.ephemeralTtlSeconds
        val expiresAt = if (ttl > 0) now + ttl * 1000L else null
        val preview = "🎤 Voice note"

        if (conversation.transportMode == TransportMode.INTERNET) {
            val myUid = relay.currentUserUid() ?: run {
                _relayStatusMessage.value = "Sign in with Google on the Internet tab to send voice notes."
                localFile.delete()
                return@withContext
            }
            val relayDoc = relayConversationsById[conversationId]
            val memberUids = relayDoc?.memberUids ?: listOfNotNull(myUid, conversation.peerUuid).distinct()
            val aesKey = resolveInternetAesKey(conversation, relayDoc, myUid) ?: run {
                _relayStatusMessage.value = "Waiting for peer's encryption key."
                localFile.delete()
                return@withContext
            }
            val audioBytes = localFile.readBytes()
            if (audioBytes.size > InternetRelayRepository.MAX_RELAY_MEDIA_RAW_BYTES) {
                localFile.delete()
                _relayStatusMessage.value = "Voice note exceeds 600 KB relay limit."
                return@withContext
            }

            val entity = MessageEntity(
                messageId = msgId,
                conversationId = conversationId,
                senderPeerUuid = myUid,
                senderName = profile.nickname.ifBlank { "Me" },
                senderAvatarColorIndex = profile.avatarColorIndex,
                senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
                isFromMe = true,
                type = MessageType.VOICE,
                body = preview,
                attachmentLocalPath = localFile.absolutePath,
                attachmentName = localFile.name,
                attachmentMimeType = "audio/mp4",
                attachmentSizeBytes = localFile.length(),
                durationMs = durationMs,
                transferProgress = 0.2f,
                status = MessageStatus.SENDING,
                encrypted = true,
                ttlSeconds = ttl,
                expiresAt = expiresAt,
                createdAt = now,
            )
            recordSeenMessage(msgId)
            dao.upsertMessage(entity)
            dao.updateConversationPreview(conversationId, preview, now, incrementUnread = false)

            val res = relay.sendEncryptedMessage(
                conversationId = conversationId,
                messageId = msgId,
                localProfile = profile,
                memberUids = memberUids,
                aesKey = aesKey,
                messageType = MessageType.VOICE,
                content = EncryptedMessageContent(
                    body = preview,
                    attachmentName = localFile.name,
                    attachmentMimeType = "audio/mp4",
                    attachmentSizeBytes = localFile.length(),
                    durationMs = durationMs,
                ),
                ttlSeconds = ttl,
                mediaBytes = audioBytes,
            )
            if (res.isSuccess) {
                dao.updateTransferState(msgId, 1f, MessageStatus.DELIVERED)
                recordQuest(voiceSent = 1, encryptedMessagesSent = 1)
            } else {
                dao.updateTransferState(msgId, 0f, MessageStatus.FAILED)
                _relayStatusMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Voice note failed."
            }
            return@withContext
        }

        // Nearby P2P Voice Note
        val targets = resolveTargetEndpoints(conversation)
        val aesKey = resolveNearbyAesKey(conversation, profile.peerUuid)
        val myPub = crypto.getOrCreateIdentityPublicKeyBase64()
        val encryptedFile = aesKey?.let {
            val encTarget = File(context.cacheDir, "enc_voice_$msgId.bin")
            if (crypto.encryptFile(it, localFile, encTarget, aad = "$conversationId|$msgId|file")) encTarget else null
        }
        val encryptedTitle = aesKey?.let {
            crypto.encryptText(it, localFile.name, aad = "$conversationId|$msgId|name")
        }

        val entity = MessageEntity(
            messageId = msgId,
            conversationId = conversationId,
            senderPeerUuid = profile.peerUuid,
            senderName = profile.nickname.ifBlank { "Me" },
            senderAvatarColorIndex = profile.avatarColorIndex,
            senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
            isFromMe = true,
            type = MessageType.VOICE,
            body = preview,
            attachmentLocalPath = localFile.absolutePath,
            attachmentName = localFile.name,
            attachmentMimeType = "audio/mp4",
            attachmentSizeBytes = localFile.length(),
            durationMs = durationMs,
            transferProgress = if (targets.isNotEmpty()) 0.05f else 1f,
            status = if (targets.isNotEmpty()) MessageStatus.SENDING else MessageStatus.FAILED,
            encrypted = encryptedFile != null && encryptedTitle != null,
            ttlSeconds = ttl,
            expiresAt = expiresAt,
            createdAt = now,
        )
        recordSeenMessage(msgId)
        dao.upsertMessage(entity)
        dao.updateConversationPreview(conversationId, preview, now, incrementUnread = false)

        if (targets.isNotEmpty()) {
            val fileToSend = encryptedFile ?: localFile
            val payloadId = mesh.sendFilePayload(targets, fileToSend) { pid ->
                P2pPacket(
                    packetType = PacketType.MEDIA_HEADER,
                    messageId = msgId,
                    senderPeerUuid = profile.peerUuid,
                    senderNickname = profile.nickname.ifBlank { "NearChat User" },
                    senderAvatarColorIndex = profile.avatarColorIndex,
                    senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
                    senderPublicKeyBase64 = myPub,
                    conversationType = conversation.type,
                    roomCode = conversation.roomCode,
                    roomTitle = if (conversation.type == ConversationType.GROUP_ROOM) conversation.title else null,
                    body = encryptedTitle?.ciphertextBase64 ?: localFile.name,
                    ivBase64 = encryptedTitle?.ivBase64,
                    encrypted = encryptedFile != null && encryptedTitle != null,
                    ttlSeconds = ttl,
                    payloadId = pid,
                    attachmentName = localFile.name,
                    attachmentMimeType = "audio/mp4",
                    attachmentSizeBytes = localFile.length(),
                    isVoiceNote = true,
                    audioDurationMs = durationMs,
                    createdAt = now,
                )
            }
            if (payloadId != null) {
                payloadToIncomingMedia[payloadId] = IncomingMediaMeta(
                    messageId = msgId,
                    conversationId = conversationId,
                    encrypted = false,
                    conversationType = conversation.type,
                    senderPeerUuid = profile.peerUuid,
                    senderPublicKeyBase64 = myPub,
                    fileName = localFile.name,
                )
            }
            recordQuest(voiceSent = 1, encryptedMessagesSent = 1)
        }
    }

    suspend fun sendBuiltInSticker(conversationId: String, stickerId: String) = withContext(Dispatchers.IO) {
        val conversation = dao.getConversation(conversationId) ?: return@withContext
        val profile = profileStore.profileFlow.first()
        val now = System.currentTimeMillis()
        val msgId = UUID.randomUUID().toString()
        val ttl = conversation.ephemeralTtlSeconds
        val expiresAt = if (ttl > 0) now + ttl * 1000L else null
        val preview = "✨ Sticker"

        if (conversation.transportMode == TransportMode.INTERNET) {
            val myUid = relay.currentUserUid() ?: return@withContext
            val relayDoc = relayConversationsById[conversationId]
            val memberUids = relayDoc?.memberUids ?: listOfNotNull(myUid, conversation.peerUuid).distinct()
            val aesKey = resolveInternetAesKey(conversation, relayDoc, myUid) ?: return@withContext

            dao.upsertMessage(
                MessageEntity(
                    messageId = msgId,
                    conversationId = conversationId,
                    senderPeerUuid = myUid,
                    senderName = profile.nickname.ifBlank { "Me" },
                    senderAvatarColorIndex = profile.avatarColorIndex,
                    senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
                    isFromMe = true,
                    type = MessageType.STICKER,
                    body = stickerId,
                    status = MessageStatus.SENDING,
                    encrypted = true,
                    ttlSeconds = ttl,
                    expiresAt = expiresAt,
                    createdAt = now,
                )
            )
            recordSeenMessage(msgId)
            dao.updateConversationPreview(conversationId, preview, now, incrementUnread = false)

            val res = relay.sendEncryptedMessage(
                conversationId = conversationId,
                messageId = msgId,
                localProfile = profile,
                memberUids = memberUids,
                aesKey = aesKey,
                messageType = MessageType.STICKER,
                content = EncryptedMessageContent(body = stickerId),
                ttlSeconds = ttl,
            )
            if (res.isSuccess) {
                dao.updateTransferState(msgId, 1f, MessageStatus.DELIVERED)
                recordQuest(encryptedMessagesSent = 1)
            } else {
                dao.updateTransferState(msgId, 0f, MessageStatus.FAILED)
            }
            return@withContext
        }

        val targets = resolveTargetEndpoints(conversation)
        val aesKey = resolveNearbyAesKey(conversation, profile.peerUuid)
        val myPub = crypto.getOrCreateIdentityPublicKeyBase64()
        val encrypted = aesKey?.let { crypto.encryptText(it, stickerId, aad = "$conversationId|$msgId") }

        dao.upsertMessage(
            MessageEntity(
                messageId = msgId,
                conversationId = conversationId,
                senderPeerUuid = profile.peerUuid,
                senderName = profile.nickname.ifBlank { "Me" },
                senderAvatarColorIndex = profile.avatarColorIndex,
                senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
                isFromMe = true,
                type = MessageType.STICKER,
                body = stickerId,
                status = if (targets.isNotEmpty()) MessageStatus.SENT else MessageStatus.FAILED,
                encrypted = encrypted != null,
                ttlSeconds = ttl,
                expiresAt = expiresAt,
                createdAt = now,
            )
        )
        recordSeenMessage(msgId)
        dao.updateConversationPreview(conversationId, preview, now, incrementUnread = false)

        if (targets.isNotEmpty()) {
            val packet = P2pPacket(
                packetType = PacketType.CHAT_TEXT,
                messageId = msgId,
                senderPeerUuid = profile.peerUuid,
                senderUserNumber = profile.userNumber.ifBlank { null },
                senderNickname = profile.nickname.ifBlank { "NearChat User" },
                senderAvatarColorIndex = profile.avatarColorIndex,
                senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
                senderPublicKeyBase64 = myPub,
                conversationType = conversation.type,
                roomCode = conversation.roomCode,
                roomTitle = if (conversation.type == ConversationType.GROUP_ROOM) conversation.title else null,
                body = encrypted?.ciphertextBase64 ?: stickerId,
                ivBase64 = encrypted?.ivBase64,
                encrypted = encrypted != null,
                ttlSeconds = ttl,
                isSticker = true,
                createdAt = now,
            )
            mesh.sendPacketBytes(targets, packet)
            recordQuest(encryptedMessagesSent = 1)
        }
    }

    suspend fun sendCustomSticker(conversationId: String, stickerItem: CustomStickerItem) = withContext(Dispatchers.IO) {
        val srcFile = File(stickerItem.filePath)
        if (!srcFile.exists()) return@withContext
        val conversation = dao.getConversation(conversationId) ?: return@withContext
        val profile = profileStore.profileFlow.first()

        val mediaDir = File(context.filesDir, "chat_media").apply { mkdirs() }
        val localFile = File(mediaDir, "stk_tx_${System.currentTimeMillis()}_${stickerItem.id}.png")
        runCatching { srcFile.copyTo(localFile, overwrite = true) }.getOrElse { return@withContext }

        val now = System.currentTimeMillis()
        val msgId = UUID.randomUUID().toString()
        val ttl = conversation.ephemeralTtlSeconds
        val expiresAt = if (ttl > 0) now + ttl * 1000L else null
        val preview = "✨ Sticker"

        if (conversation.transportMode == TransportMode.INTERNET) {
            val myUid = relay.currentUserUid() ?: return@withContext
            val relayDoc = relayConversationsById[conversationId]
            val memberUids = relayDoc?.memberUids ?: listOfNotNull(myUid, conversation.peerUuid).distinct()
            val aesKey = resolveInternetAesKey(conversation, relayDoc, myUid) ?: return@withContext
            val pngBytes = localFile.readBytes()
            if (pngBytes.size > InternetRelayRepository.MAX_RELAY_MEDIA_RAW_BYTES) {
                localFile.delete()
                return@withContext
            }

            dao.upsertMessage(
                MessageEntity(
                    messageId = msgId,
                    conversationId = conversationId,
                    senderPeerUuid = myUid,
                    senderName = profile.nickname.ifBlank { "Me" },
                    senderAvatarColorIndex = profile.avatarColorIndex,
                    senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
                    isFromMe = true,
                    type = MessageType.STICKER,
                    body = "custom:${stickerItem.id}",
                    attachmentLocalPath = localFile.absolutePath,
                    attachmentName = localFile.name,
                    attachmentMimeType = "image/png",
                    attachmentSizeBytes = localFile.length(),
                    stickerLabel = stickerItem.label.ifBlank { null },
                    transferProgress = 0.25f,
                    status = MessageStatus.SENDING,
                    encrypted = true,
                    ttlSeconds = ttl,
                    expiresAt = expiresAt,
                    createdAt = now,
                )
            )
            recordSeenMessage(msgId)
            dao.updateConversationPreview(conversationId, preview, now, incrementUnread = false)

            val res = relay.sendEncryptedMessage(
                conversationId = conversationId,
                messageId = msgId,
                localProfile = profile,
                memberUids = memberUids,
                aesKey = aesKey,
                messageType = MessageType.STICKER,
                content = EncryptedMessageContent(
                    body = "custom:${stickerItem.id}",
                    attachmentName = localFile.name,
                    attachmentMimeType = "image/png",
                    attachmentSizeBytes = localFile.length(),
                    stickerLabel = stickerItem.label.ifBlank { null },
                ),
                ttlSeconds = ttl,
                mediaBytes = pngBytes,
            )
            if (res.isSuccess) {
                dao.updateTransferState(msgId, 1f, MessageStatus.DELIVERED)
                recordQuest(encryptedMessagesSent = 1)
            } else {
                dao.updateTransferState(msgId, 0f, MessageStatus.FAILED)
            }
            return@withContext
        }

        val targets = resolveTargetEndpoints(conversation)
        val aesKey = resolveNearbyAesKey(conversation, profile.peerUuid)
        val myPub = crypto.getOrCreateIdentityPublicKeyBase64()
        val encryptedFile = aesKey?.let {
            val encTarget = File(context.cacheDir, "enc_stk_$msgId.bin")
            if (crypto.encryptFile(it, localFile, encTarget, aad = "$conversationId|$msgId|file")) encTarget else null
        }
        val encryptedTitle = aesKey?.let {
            crypto.encryptText(it, localFile.name, aad = "$conversationId|$msgId|name")
        }

        dao.upsertMessage(
            MessageEntity(
                messageId = msgId,
                conversationId = conversationId,
                senderPeerUuid = profile.peerUuid,
                senderName = profile.nickname.ifBlank { "Me" },
                senderAvatarColorIndex = profile.avatarColorIndex,
                senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
                isFromMe = true,
                type = MessageType.STICKER,
                body = "custom:${stickerItem.id}",
                attachmentLocalPath = localFile.absolutePath,
                attachmentName = localFile.name,
                attachmentMimeType = "image/png",
                attachmentSizeBytes = localFile.length(),
                stickerLabel = stickerItem.label.ifBlank { null },
                transferProgress = if (targets.isNotEmpty()) 0.05f else 1f,
                status = if (targets.isNotEmpty()) MessageStatus.SENDING else MessageStatus.FAILED,
                encrypted = encryptedFile != null && encryptedTitle != null,
                ttlSeconds = ttl,
                expiresAt = expiresAt,
                createdAt = now,
            )
        )
        recordSeenMessage(msgId)
        dao.updateConversationPreview(conversationId, preview, now, incrementUnread = false)

        if (targets.isNotEmpty()) {
            val fileToSend = encryptedFile ?: localFile
            val payloadId = mesh.sendFilePayload(targets, fileToSend) { pid ->
                P2pPacket(
                    packetType = PacketType.MEDIA_HEADER,
                    messageId = msgId,
                    senderPeerUuid = profile.peerUuid,
                    senderNickname = profile.nickname.ifBlank { "NearChat User" },
                    senderAvatarColorIndex = profile.avatarColorIndex,
                    senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
                    senderPublicKeyBase64 = myPub,
                    conversationType = conversation.type,
                    roomCode = conversation.roomCode,
                    roomTitle = if (conversation.type == ConversationType.GROUP_ROOM) conversation.title else null,
                    body = encryptedTitle?.ciphertextBase64 ?: localFile.name,
                    ivBase64 = encryptedTitle?.ivBase64,
                    encrypted = encryptedFile != null && encryptedTitle != null,
                    ttlSeconds = ttl,
                    payloadId = pid,
                    attachmentName = localFile.name,
                    attachmentMimeType = "image/png",
                    attachmentSizeBytes = localFile.length(),
                    isSticker = true,
                    stickerLabel = stickerItem.label.ifBlank { null },
                    createdAt = now,
                )
            }
            if (payloadId != null) {
                payloadToIncomingMedia[payloadId] = IncomingMediaMeta(
                    messageId = msgId,
                    conversationId = conversationId,
                    encrypted = false,
                    conversationType = conversation.type,
                    senderPeerUuid = profile.peerUuid,
                    senderPublicKeyBase64 = myPub,
                    fileName = localFile.name,
                )
            }
            recordQuest(encryptedMessagesSent = 1)
        }
    }

    suspend fun updateEphemeralSetting(conversationId: String, ttlSeconds: Int) = withContext(Dispatchers.IO) {
        val conversation = dao.getConversation(conversationId) ?: return@withContext
        dao.updateEphemeralTtl(conversationId, ttlSeconds)
        val profile = profileStore.profileFlow.first()

        if (conversation.transportMode == TransportMode.INTERNET) {
            val myUid = relay.currentUserUid() ?: return@withContext
            val relayDoc = relayConversationsById[conversationId]
            val memberUids = relayDoc?.memberUids ?: listOfNotNull(myUid, conversation.peerUuid).distinct()
            val aesKey = resolveInternetAesKey(conversation, relayDoc, myUid)
            relay.updateEphemeralSetting(conversationId, ttlSeconds, profile, memberUids, aesKey)
            return@withContext
        }

        val now = System.currentTimeMillis()
        val label = if (ttlSeconds == EphemeralPreset.OFF) {
            "Disappearing messages turned off."
        } else {
            "Disappearing messages set to ${EphemeralPreset.label(ttlSeconds)}."
        }
        dao.upsertMessage(
            MessageEntity(
                messageId = UUID.randomUUID().toString(),
                conversationId = conversationId,
                senderPeerUuid = profile.peerUuid,
                senderName = "System",
                isFromMe = false,
                type = MessageType.SYSTEM,
                body = label,
                createdAt = now,
            )
        )
        val targets = resolveTargetEndpoints(conversation)
        if (targets.isNotEmpty()) {
            val packet = P2pPacket(
                packetType = PacketType.EPHEMERAL_SETTING,
                messageId = UUID.randomUUID().toString(),
                senderPeerUuid = profile.peerUuid,
                senderNickname = profile.nickname.ifBlank { "NearChat User" },
                conversationType = conversation.type,
                roomCode = conversation.roomCode,
                roomTitle = if (conversation.type == ConversationType.GROUP_ROOM) conversation.title else null,
                body = label,
                ttlSeconds = ttlSeconds,
                createdAt = now,
            )
            recordSeenMessage(packet.messageId)
            mesh.sendPacketBytes(targets, packet)
        }
    }

    suspend fun deleteConversation(conversationId: String) = withContext(Dispatchers.IO) {
        val messages = dao.observeMessages(conversationId).first()
        messages.forEach { deleteAttachmentFile(it.attachmentLocalPath) }
        dao.deleteMessagesForConversation(conversationId)
        dao.deleteConversation(conversationId)
    }

    suspend fun clearAllHistory() = withContext(Dispatchers.IO) {
        dao.deleteAllMessages()
        dao.deleteAllConversations()
        dao.deleteAllPeers()
        File(context.filesDir, "chat_media").deleteRecursively()
    }

    suspend fun broadcastUpdatedProfile() = withContext(Dispatchers.IO) {
        val profile = profileStore.profileFlow.first()
        val endpoints = mesh.connectedSessions.value.keys.toList()
        endpoints.forEach { sendHandshake(it) }
        if (relay.isSignedIn()) {
            relay.publishSignedInIdentity(profile).onSuccess { (_, claimedNumber) ->
                if (claimedNumber != profile.userNumber) {
                    profileStore.updateUserNumber(claimedNumber)
                }
            }
        }
    }

    suspend fun onConversationClosed(conversationId: String) = withContext(Dispatchers.IO) {
        val conv = dao.getConversation(conversationId) ?: return@withContext
        if (conv.transportMode == TransportMode.INTERNET) {
            val toDelete = dao.getOnDisconnectMessages(conversationId)
            if (toDelete.isNotEmpty()) {
                toDelete.forEach { msg ->
                    deleteAttachmentFile(msg.attachmentLocalPath)
                    relay.deleteRelayMessage(conversationId, msg.messageId)
                }
                dao.deleteOnDisconnectMessages(conversationId)
                refreshConversationPreview(conversationId)
            }
        }
    }

    // --- Auth & Internet Relay Sync ---

    private fun observeAuthAndRelay() {
        scope.launch {
            Firebase.auth.authStateFlow().collect { user ->
                _currentUser.value = user
                stopInternetRelayListeners()
                if (user != null) {
                    profileStore.ensureUserNumber()
                    profileStore.grantDiamondVipIfEligible(user.email)
                    val profile = profileStore.profileFlow.first()
                    relay.publishSignedInIdentity(profile).onSuccess { (_, claimedNumber) ->
                        if (claimedNumber != profile.userNumber) {
                            profileStore.updateUserNumber(claimedNumber)
                        }
                    }
                    startInternetRelayListeners(user.uid)
                }
            }
        }
    }

    private fun startInternetRelayListeners(uid: String) {
        conversationsListenerJob = scope.launch {
            relay.observeConversations(uid).collect { remoteConvs ->
                val activeIds = remoteConvs.map { it.id }.toSet()
                remoteConvs.forEach { doc ->
                    relayConversationsById[doc.id] = doc
                    syncRelayConversationToRoom(doc)
                    ensureMessageListenerForConversation(uid, doc.id)
                }
                val staleIds = messageListenerJobs.keys.filterNot { it in activeIds }
                staleIds.forEach { id ->
                    messageListenerJobs.remove(id)?.cancel()
                    relayConversationsById.remove(id)
                }
            }
        }
    }

    private fun stopInternetRelayListeners() {
        conversationsListenerJob?.cancel()
        conversationsListenerJob = null
        messageListenerJobs.values.forEach { it.cancel() }
        messageListenerJobs.clear()
        relayConversationsById.clear()
    }

    private suspend fun syncRelayConversationToRoom(
        doc: RelayConversationDoc,
        explicitRoomKeyB64: String? = null,
        explicitPeerUserNumber: String? = null,
    ) {
        val myUid = relay.currentUserUid() ?: return
        val existing = dao.getConversation(doc.id)
        val isRoom = doc.type == ConversationType.GROUP_ROOM
        val peerUid = if (isRoom) null else doc.memberUids.firstOrNull { it != myUid }
        val peerDirUser = peerUid?.let { uid -> relay.fetchDirectoryUser(uid) }
        val peerNick = peerUid?.let { doc.memberNicknames[it] } ?: peerDirUser?.nickname
        val peerColor = peerUid?.let { doc.memberColors[it] }
            ?: peerDirUser?.avatarColorIndex
            ?: ((doc.title.hashCode().let { if (it < 0) -it else it }) % 8)
        val peerBorder = BorderIds.sanitize(
            peerUid?.let { doc.memberBorders[it] } ?: peerDirUser?.avatarBorderId
        )
        val peerAvatarThumb = peerDirUser?.avatarThumbnailBase64 ?: existing?.avatarThumbnailBase64
        val peerBannerThumb = peerDirUser?.bannerThumbnailBase64 ?: existing?.bannerThumbnailBase64
        val peerPub = peerUid?.let { doc.memberPublicKeys[it] } ?: peerDirUser?.publicKeyBase64
        val resolvedPeerNumber = explicitPeerUserNumber
            ?: peerDirUser?.userNumber?.ifBlank { null }
            ?: existing?.peerUserNumber
            ?: peerUid?.let { dao.getPeer(it)?.userNumber }

        if (peerDirUser != null) {
            dao.upsertPeer(
                PeerEntity(
                    peerUuid = peerDirUser.uid,
                    nickname = peerDirUser.nickname,
                    avatarEmoji = "",
                    avatarColorIndex = peerDirUser.avatarColorIndex,
                    avatarThumbnailBase64 = peerDirUser.avatarThumbnailBase64,
                    avatarBorderId = BorderIds.sanitize(peerDirUser.avatarBorderId),
                    bannerThumbnailBase64 = peerDirUser.bannerThumbnailBase64,
                    publicKeyBase64 = peerDirUser.publicKeyBase64,
                    firebaseUid = peerDirUser.uid,
                    userNumber = peerDirUser.userNumber.ifBlank { null },
                    lastSeenAt = System.currentTimeMillis(),
                )
            )
        }

        var resolvedRoomKeyB64 = explicitRoomKeyB64 ?: existing?.roomKeyBase64
        if (isRoom && resolvedRoomKeyB64 == null) {
            val wrappedForMe = doc.wrappedRoomKeys[myUid]
            if (!wrappedForMe.isNullOrBlank()) {
                val creatorPub = doc.memberPublicKeys[doc.creatorUid]
                    ?: doc.memberPublicKeys.entries.firstOrNull { it.key != myUid }?.value
                val peerIdForUnwrap = if (doc.creatorUid in doc.memberPublicKeys) doc.creatorUid else myUid
                if (!creatorPub.isNullOrBlank()) {
                    val unwrapped = crypto.unwrapRoomKeyFromPeer(wrappedForMe, creatorPub, myUid, peerIdForUnwrap)
                    if (unwrapped != null) {
                        resolvedRoomKeyB64 = crypto.roomKeyToBase64(unwrapped)
                    }
                }
            }
        }

        if (isRoom && resolvedRoomKeyB64 != null) {
            val needsWrap = doc.memberUids.any { !doc.wrappedRoomKeys.containsKey(it) && !doc.memberPublicKeys[it].isNullOrBlank() }
            if (needsWrap) {
                relay.fulfillPendingRoomKeys(doc, crypto.roomKeyFromBase64(resolvedRoomKeyB64))
            }
        }

        val resolvedTitle = if (isRoom) {
            doc.title.ifBlank { "Room ${doc.roomCode.orEmpty()}" }
        } else {
            peerNick?.takeIf { it.isNotBlank() } ?: doc.title.ifBlank { "Internet Chat" }
        }
        val remoteUpdatedMs = doc.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        val preservedPreview = existing?.lastMessagePreview?.takeIf {
            it.isNotBlank() && it != "End-to-end encrypted chat"
        } ?: doc.lastMessagePreview

        dao.upsertConversation(
            ConversationEntity(
                conversationId = doc.id,
                type = doc.type,
                transportMode = TransportMode.INTERNET,
                title = resolvedTitle,
                peerUuid = peerUid,
                peerUserNumber = resolvedPeerNumber,
                roomCode = doc.roomCode,
                avatarEmoji = "",
                avatarColorIndex = peerColor,
                avatarThumbnailBase64 = peerAvatarThumb,
                avatarBorderId = peerBorder,
                bannerThumbnailBase64 = peerBannerThumb,
                peerPublicKeyBase64 = peerPub ?: existing?.peerPublicKeyBase64,
                roomKeyBase64 = resolvedRoomKeyB64,
                ephemeralTtlSeconds = doc.ephemeralTtlSeconds,
                unreadCount = existing?.unreadCount ?: 0,
                lastMessagePreview = preservedPreview,
                lastMessageAt = maxOf(existing?.lastMessageAt ?: 0L, remoteUpdatedMs),
            )
        )
    }

    private fun ensureMessageListenerForConversation(uid: String, conversationId: String) {
        if (messageListenerJobs.containsKey(conversationId)) return
        val listenerAttachedAtMs = System.currentTimeMillis()
        messageListenerJobs[conversationId] = scope.launch {
            relay.observeMessages(uid, conversationId).collect { remoteMsgs ->
                val conv = dao.getConversation(conversationId) ?: return@collect
                val relayDoc = relayConversationsById[conversationId]
                val aesKey = resolveInternetAesKey(conv, relayDoc, uid) ?: return@collect

                var latestLocalPreview: String? = null
                var latestTimestamp = conv.lastMessageAt
                var addedIncoming = false
                var newestIncomingSender = ""
                var newestIncomingPreview = ""
                val autoReadAckIds = mutableListOf<String>()
                val isCurrentlyViewing = isAppInForeground && activeConversationId == conversationId

                remoteMsgs.forEach { doc ->
                    val isReadByOther = doc.readByUids.any { it != doc.senderUid }
                    val existingMsg = dao.getMessageById(doc.id)
                    if (existingMsg != null) {
                        if (doc.senderUid == uid) {
                            if (isReadByOther && existingMsg.status != MessageStatus.READ) {
                                dao.updateMessageStatusAndReadAt(
                                    doc.id,
                                    MessageStatus.READ,
                                    existingMsg.readAt ?: System.currentTimeMillis(),
                                )
                            } else if (existingMsg.status != MessageStatus.DELIVERED && existingMsg.status != MessageStatus.READ) {
                                dao.updateTransferState(doc.id, 1f, MessageStatus.DELIVERED)
                            }
                        } else if (isCurrentlyViewing && existingMsg.readAt == null && doc.type != MessageType.SYSTEM) {
                            autoReadAckIds.add(doc.id)
                        }
                        return@forEach
                    }

                    val decrypted = relay.decryptMessageContent(aesKey, conversationId, doc)
                    val createdMs = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                    val expiresAt = if (doc.ttlSeconds > 0) createdMs + doc.ttlSeconds * 1000L else null
                    if (expiresAt != null && expiresAt <= System.currentTimeMillis()) {
                        relay.deleteRelayMessage(conversationId, doc.id)
                        return@forEach
                    }

                    var localAttachmentPath: String? = null
                    if (doc.mediaCiphertextBase64 != null) {
                        val plainMedia = relay.decryptMessageMedia(aesKey, conversationId, doc)
                        if (plainMedia != null) {
                            localAttachmentPath = saveDecryptedBytesToChatMedia(
                                bytes = plainMedia,
                                preferredName = decrypted?.attachmentName ?: "media_${doc.id}",
                            )
                        }
                    }

                    val isMe = doc.senderUid == uid
                    val bodyText = decrypted?.body ?: "Unable to decrypt message"
                    val msgStatus = when {
                        isMe && isReadByOther -> MessageStatus.READ
                        else -> MessageStatus.DELIVERED
                    }
                    val readTimestamp = when {
                        isMe && isReadByOther -> System.currentTimeMillis()
                        !isMe && isCurrentlyViewing && doc.type != MessageType.SYSTEM -> System.currentTimeMillis()
                        else -> null
                    }

                    val entity = MessageEntity(
                        messageId = doc.id,
                        conversationId = conversationId,
                        senderPeerUuid = doc.senderUid,
                        senderName = doc.senderName,
                        senderAvatarEmoji = "",
                        senderAvatarColorIndex = doc.senderAvatarColorIndex,
                        senderBorderId = BorderIds.sanitize(doc.senderBorderId),
                        isFromMe = isMe,
                        type = doc.type,
                        body = bodyText,
                        attachmentLocalPath = localAttachmentPath,
                        attachmentName = decrypted?.attachmentName,
                        attachmentMimeType = decrypted?.attachmentMimeType,
                        attachmentSizeBytes = decrypted?.attachmentSizeBytes ?: 0L,
                        durationMs = decrypted?.durationMs ?: 0L,
                        stickerLabel = decrypted?.stickerLabel,
                        transferProgress = 1f,
                        status = msgStatus,
                        readAt = readTimestamp,
                        encrypted = decrypted != null,
                        ttlSeconds = doc.ttlSeconds,
                        expiresAt = expiresAt,
                        createdAt = createdMs,
                    )
                    dao.upsertMessage(entity)
                    val previewForMsg = when (doc.type) {
                        MessageType.IMAGE -> "📷 Photo"
                        MessageType.FILE -> "📎 ${decrypted?.attachmentName ?: "Document"}"
                        MessageType.VOICE -> "🎤 Voice note"
                        MessageType.STICKER -> "✨ Sticker"
                        else -> bodyText
                    }
                    if (!isMe) {
                        addedIncoming = true
                        if (isCurrentlyViewing && doc.type != MessageType.SYSTEM) {
                            autoReadAckIds.add(doc.id)
                        }
                        if (createdMs >= listenerAttachedAtMs - 15_000L) {
                            newestIncomingSender = doc.senderName
                            newestIncomingPreview = previewForMsg
                        }
                    }
                    if (createdMs >= latestTimestamp) {
                        latestTimestamp = createdMs
                        latestLocalPreview = previewForMsg
                    }
                }

                if (autoReadAckIds.isNotEmpty()) {
                    dao.markIncomingMessagesAcked(autoReadAckIds, System.currentTimeMillis())
                    relay.markMessagesAsRead(conversationId, autoReadAckIds)
                }

                latestLocalPreview?.let { preview ->
                    dao.updateConversationPreview(
                        conversationId = conversationId,
                        preview = preview,
                        timestamp = latestTimestamp,
                        incrementUnread = addedIncoming && !isCurrentlyViewing,
                    )
                }

                if (addedIncoming && newestIncomingPreview.isNotBlank()) {
                    maybeNotifyNewMessage(
                        conversationId = conversationId,
                        conversationTitle = conv.title,
                        senderName = newestIncomingSender,
                        bodyPreview = newestIncomingPreview,
                        isRoom = conv.type == ConversationType.GROUP_ROOM,
                    )
                }
            }
        }
    }

    // --- Nearby P2P Internal Helpers ---

    private suspend fun resolveNearbyAesKey(
        conversation: ConversationEntity,
        myPeerUuid: String,
    ): SecretKey? {
        return if (conversation.type == ConversationType.GROUP_ROOM) {
            conversation.roomKeyBase64?.let { crypto.roomKeyFromBase64(it) }
        } else {
            val peerUuid = conversation.peerUuid ?: return null
            val peerPub = conversation.peerPublicKeyBase64
                ?: dao.getPeer(peerUuid)?.publicKeyBase64
                ?: mesh.connectedSessions.value.values.firstOrNull { it.peerUuid == peerUuid }?.publicKeyBase64
                ?: return null
            crypto.deriveSharedAesKey(peerPub, myPeerUuid, peerUuid)
        }
    }

    private suspend fun resolveInternetAesKey(
        conversation: ConversationEntity,
        relayDoc: RelayConversationDoc?,
        myUid: String,
    ): SecretKey? {
        if (conversation.type == ConversationType.GROUP_ROOM) {
            conversation.roomKeyBase64?.let { return crypto.roomKeyFromBase64(it) }
            val wrapped = relayDoc?.wrappedRoomKeys?.get(myUid) ?: return null
            val creatorUid = relayDoc.creatorUid
            val creatorPub = relayDoc.memberPublicKeys[creatorUid] ?: return null
            val unwrapped = crypto.unwrapRoomKeyFromPeer(wrapped, creatorPub, myUid, creatorUid) ?: return null
            dao.upsertConversation(conversation.copy(roomKeyBase64 = crypto.roomKeyToBase64(unwrapped)))
            return unwrapped
        } else {
            val peerUid = conversation.peerUuid
                ?: relayDoc?.memberUids?.firstOrNull { it != myUid }
                ?: return null
            val peerPub = relayDoc?.memberPublicKeys?.get(peerUid)
                ?: conversation.peerPublicKeyBase64
                ?: return null
            return crypto.deriveSharedAesKey(peerPub, myUid, peerUid)
        }
    }

    private fun resolveTargetEndpoints(conversation: ConversationEntity): List<String> {
        val sessions = mesh.connectedSessions.value
        return if (conversation.type == ConversationType.DIRECT) {
            sessions.values
                .filter { it.peerUuid == conversation.peerUuid }
                .map { it.endpointId }
        } else {
            sessions.keys.toList()
        }
    }

    private suspend fun sendHandshake(endpointId: String) {
        val profile = profileStore.profileFlow.first()
        val myPub = crypto.getOrCreateIdentityPublicKeyBase64()
        val hostedRooms = dao.getGroupRooms().mapNotNull { room ->
            room.roomCode?.let { code ->
                HostedRoomInfo(
                    roomCode = code,
                    title = room.title,
                    ephemeralTtlSeconds = room.ephemeralTtlSeconds,
                )
            }
        }
        val packet = P2pPacket(
            packetType = PacketType.HANDSHAKE,
            messageId = UUID.randomUUID().toString(),
            senderPeerUuid = profile.peerUuid,
            senderUserNumber = profile.userNumber.ifBlank { null },
            senderNickname = profile.nickname.ifBlank { "NearChat User" },
            senderAvatarEmoji = "",
            senderAvatarColorIndex = profile.avatarColorIndex,
            senderBorderId = BorderIds.sanitize(profile.avatarBorderId),
            senderAvatarBase64 = profile.avatarThumbnailBase64,
            senderBannerBase64 = profile.bannerThumbnailBase64,
            senderPublicKeyBase64 = myPub,
            hostedRooms = hostedRooms,
        )
        mesh.sendPacketBytes(listOf(endpointId), packet)
    }

    private suspend fun broadcastRoomAnnouncement(roomCode: String, title: String, ttlSeconds: Int) {
        val endpoints = mesh.connectedSessions.value.keys.toList()
        if (endpoints.isEmpty()) return
        val profile = profileStore.profileFlow.first()
        val hostedRooms = dao.getGroupRooms().mapNotNull { room ->
            room.roomCode?.let { code ->
                HostedRoomInfo(code, room.title, room.ephemeralTtlSeconds)
            }
        }
        val packet = P2pPacket(
            packetType = PacketType.ROOM_ANNOUNCE,
            messageId = UUID.randomUUID().toString(),
            senderPeerUuid = profile.peerUuid,
            senderUserNumber = profile.userNumber.ifBlank { null },
            senderNickname = profile.nickname.ifBlank { "NearChat User" },
            conversationType = ConversationType.GROUP_ROOM,
            roomCode = roomCode,
            roomTitle = title,
            ttlSeconds = ttlSeconds,
            hostedRooms = hostedRooms,
        )
        mesh.sendPacketBytes(endpoints, packet)
    }

    private fun observeMeshEvents() {
        scope.launch {
            mesh.events.collect { event ->
                when (event) {
                    is MeshEvent.PairingRequested -> {
                        val profile = profileStore.profileFlow.first()
                        if (profile.notificationsEnabled && !isAppInForeground) {
                            notificationManager.notifyPairingRequest(
                                endpointId = event.pending.endpointId,
                                peerName = event.pending.endpointName,
                                authDigits = event.pending.authDigits,
                                languageTag = profile.appLanguageTag.ifBlank { "en" },
                            )
                        }
                    }
                    is MeshEvent.HandshakeReady -> {
                        notificationManager.cancelPairingNotification(event.endpointId)
                        sendHandshake(event.endpointId)
                    }
                    is MeshEvent.PacketReceived -> {
                        handleIncomingPacket(event.endpointId, event.packet)
                    }
                    is MeshEvent.FileTransferProgress -> {
                        val meta = payloadToIncomingMedia[event.payloadId] ?: return@collect
                        val progress = (event.bytesTransferred.toFloat() / event.totalBytes.coerceAtLeast(1L)).coerceIn(0f, 1f)
                        val status = if (progress >= 1f) MessageStatus.DELIVERED else MessageStatus.SENDING
                        dao.updateTransferState(meta.messageId, progress, status)
                    }
                    is MeshEvent.FileReceived -> {
                        val meta = payloadToIncomingMedia.remove(event.payloadId) ?: return@collect
                        val finalPath = decryptIncomingNearbyFileIfNeeded(meta, event.localFilePath)
                        dao.completeAttachment(meta.messageId, finalPath, MessageStatus.DELIVERED)
                    }
                    is MeshEvent.FileTransferFailed -> {
                        val meta = payloadToIncomingMedia.remove(event.payloadId) ?: return@collect
                        dao.updateTransferState(meta.messageId, 0f, MessageStatus.FAILED)
                    }
                    is MeshEvent.EndpointDisconnected -> {
                        notificationManager.cancelPairingNotification(event.endpointId)
                        val peerUuid = event.peerUuid ?: return@collect
                        val dmId = "dm_$peerUuid"
                        val toDelete = dao.getOnDisconnectMessages(dmId)
                        toDelete.forEach { msg -> deleteAttachmentFile(msg.attachmentLocalPath) }
                        dao.deleteOnDisconnectMessages(dmId)
                        refreshConversationPreview(dmId)
                    }
                }
            }
        }
    }

    private suspend fun decryptIncomingNearbyFileIfNeeded(
        meta: IncomingMediaMeta,
        rawSavedPath: String,
    ): String {
        if (!meta.encrypted) return rawSavedPath
        val conv = dao.getConversation(meta.conversationId) ?: return rawSavedPath
        val profile = profileStore.profileFlow.first()
        val aesKey = if (meta.conversationType == ConversationType.GROUP_ROOM) {
            conv.roomKeyBase64?.let { crypto.roomKeyFromBase64(it) }
        } else {
            val peerPub = meta.senderPublicKeyBase64
                ?: conv.peerPublicKeyBase64
                ?: dao.getPeer(meta.senderPeerUuid)?.publicKeyBase64
            peerPub?.let { crypto.deriveSharedAesKey(it, profile.peerUuid, meta.senderPeerUuid) }
        } ?: return rawSavedPath

        val rawFile = File(rawSavedPath)
        val safeName = meta.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val decryptedFile = File(rawFile.parentFile, "dec_${meta.messageId}_$safeName")
        val ok = crypto.decryptFile(aesKey, rawFile, decryptedFile, aad = "${meta.conversationId}|${meta.messageId}|file")
        return if (ok) {
            rawFile.delete()
            decryptedFile.absolutePath
        } else {
            rawSavedPath
        }
    }

    private suspend fun handleIncomingPacket(endpointId: String, packet: P2pPacket) {
        when (packet.packetType) {
            PacketType.HANDSHAKE -> {
                mesh.updateSessionFromHandshake(endpointId, packet)
                val peerBorder = BorderIds.sanitize(packet.senderBorderId)
                dao.upsertPeer(
                    PeerEntity(
                        peerUuid = packet.senderPeerUuid,
                        nickname = packet.senderNickname,
                        avatarEmoji = "",
                        avatarColorIndex = packet.senderAvatarColorIndex,
                        avatarThumbnailBase64 = packet.senderAvatarBase64,
                        avatarBorderId = peerBorder,
                        bannerThumbnailBase64 = packet.senderBannerBase64,
                        publicKeyBase64 = packet.senderPublicKeyBase64,
                        userNumber = packet.senderUserNumber,
                        lastSeenAt = System.currentTimeMillis(),
                    )
                )
                val dmId = "dm_${packet.senderPeerUuid}"
                val existingDm = dao.getConversation(dmId)
                if (existingDm != null) {
                    dao.upsertConversation(
                        existingDm.copy(
                            title = packet.senderNickname,
                            peerUserNumber = packet.senderUserNumber ?: existingDm.peerUserNumber,
                            avatarEmoji = "",
                            avatarColorIndex = packet.senderAvatarColorIndex,
                            avatarThumbnailBase64 = packet.senderAvatarBase64 ?: existingDm.avatarThumbnailBase64,
                            avatarBorderId = peerBorder,
                            bannerThumbnailBase64 = packet.senderBannerBase64 ?: existingDm.bannerThumbnailBase64,
                            peerPublicKeyBase64 = packet.senderPublicKeyBase64 ?: existingDm.peerPublicKeyBase64,
                        )
                    )
                } else {
                    dao.upsertConversation(
                        ConversationEntity(
                            conversationId = dmId,
                            type = ConversationType.DIRECT,
                            transportMode = TransportMode.NEARBY,
                            title = packet.senderNickname,
                            peerUuid = packet.senderPeerUuid,
                            peerUserNumber = packet.senderUserNumber,
                            avatarEmoji = "",
                            avatarColorIndex = packet.senderAvatarColorIndex,
                            avatarThumbnailBase64 = packet.senderAvatarBase64,
                            avatarBorderId = peerBorder,
                            bannerThumbnailBase64 = packet.senderBannerBase64,
                            peerPublicKeyBase64 = packet.senderPublicKeyBase64,
                            lastMessagePreview = "E2EE Nearby chat ready",
                            lastMessageAt = System.currentTimeMillis(),
                        )
                    )
                }
            }

            PacketType.ROOM_ANNOUNCE -> {
                mesh.updateSessionRooms(endpointId, packet.hostedRooms)
            }

            PacketType.ROOM_JOIN -> {
                if (!recordSeenMessage(packet.messageId)) return
                val roomCode = packet.roomCode ?: return
                val convId = "room_$roomCode"
                val existing = dao.getConversation(convId)
                if (existing != null) {
                    dao.upsertMessage(
                        MessageEntity(
                            messageId = packet.messageId,
                            conversationId = convId,
                            senderPeerUuid = packet.senderPeerUuid,
                            senderName = "System",
                            isFromMe = false,
                            type = MessageType.SYSTEM,
                            body = "${packet.senderNickname} joined the room.",
                            createdAt = packet.createdAt,
                        )
                    )
                    val peerPub = packet.senderPublicKeyBase64 ?: dao.getPeer(packet.senderPeerUuid)?.publicKeyBase64
                    val roomKeyB64 = existing.roomKeyBase64
                    if (peerPub != null && roomKeyB64 != null) {
                        val profile = profileStore.profileFlow.first()
                        val myPub = crypto.getOrCreateIdentityPublicKeyBase64()
                        val wrapped = crypto.wrapRoomKeyForPeer(
                            roomKey = crypto.roomKeyFromBase64(roomKeyB64),
                            peerPublicKeyBase64 = peerPub,
                            localId = profile.peerUuid,
                            peerId = packet.senderPeerUuid,
                        )
                        val sharePacket = P2pPacket(
                            packetType = PacketType.ROOM_KEY_SHARE,
                            messageId = UUID.randomUUID().toString(),
                            senderPeerUuid = profile.peerUuid,
                            senderNickname = profile.nickname.ifBlank { "NearChat User" },
                            senderPublicKeyBase64 = myPub,
                            conversationType = ConversationType.GROUP_ROOM,
                            roomCode = roomCode,
                            roomTitle = existing.title,
                            wrappedRoomKeyBase64 = wrapped,
                            encrypted = true,
                        )
                        mesh.sendPacketBytes(listOf(endpointId), sharePacket)
                    }
                    forwardRoomPacketIfNeeded(endpointId, packet)
                }
            }

            PacketType.ROOM_KEY_SHARE -> {
                val roomCode = packet.roomCode ?: return
                val wrapped = packet.wrappedRoomKeyBase64 ?: return
                val convId = "room_$roomCode"
                val conv = dao.getConversation(convId) ?: return
                if (conv.roomKeyBase64 != null) return
                val senderPub = packet.senderPublicKeyBase64 ?: dao.getPeer(packet.senderPeerUuid)?.publicKeyBase64 ?: return
                val profile = profileStore.profileFlow.first()
                val unwrapped = crypto.unwrapRoomKeyFromPeer(wrapped, senderPub, profile.peerUuid, packet.senderPeerUuid)
                    ?: return
                dao.upsertConversation(conv.copy(roomKeyBase64 = crypto.roomKeyToBase64(unwrapped)))
            }

            PacketType.EPHEMERAL_SETTING -> {
                if (!recordSeenMessage(packet.messageId)) return
                val convId = resolveConversationId(packet) ?: return
                ensureConversationExists(convId, packet)
                dao.updateEphemeralTtl(convId, packet.ttlSeconds)
                dao.upsertMessage(
                    MessageEntity(
                        messageId = packet.messageId,
                        conversationId = convId,
                        senderPeerUuid = packet.senderPeerUuid,
                        senderName = "System",
                        isFromMe = false,
                        type = MessageType.SYSTEM,
                        body = "${packet.senderNickname}: ${packet.body}",
                        createdAt = packet.createdAt,
                    )
                )
                if (packet.conversationType == ConversationType.GROUP_ROOM) {
                    forwardRoomPacketIfNeeded(endpointId, packet)
                }
            }

            PacketType.READ_RECEIPT -> {
                val ids = packet.body.split(",").map { it.trim() }.filter { it.isNotBlank() }
                if (ids.isNotEmpty()) {
                    dao.markOutgoingMessagesRead(ids, packet.createdAt)
                }
            }

            PacketType.CHAT_TEXT -> {
                if (!recordSeenMessage(packet.messageId)) return
                val convId = resolveConversationId(packet) ?: return
                ensureConversationExists(convId, packet)
                val conv = dao.getConversation(convId) ?: return
                val profile = profileStore.profileFlow.first()
                val now = System.currentTimeMillis()
                val expiresAt = if (packet.ttlSeconds > 0) now + packet.ttlSeconds * 1000L else null

                val bodyText = if (packet.encrypted && packet.ivBase64 != null) {
                    val aesKey = if (packet.conversationType == ConversationType.GROUP_ROOM) {
                        conv.roomKeyBase64?.let { crypto.roomKeyFromBase64(it) }
                    } else {
                        val peerPub = packet.senderPublicKeyBase64
                            ?: conv.peerPublicKeyBase64
                            ?: dao.getPeer(packet.senderPeerUuid)?.publicKeyBase64
                        peerPub?.let { crypto.deriveSharedAesKey(it, profile.peerUuid, packet.senderPeerUuid) }
                    }
                    aesKey?.let {
                        crypto.decryptText(it, packet.body, packet.ivBase64, aad = "$convId|${packet.messageId}")
                    } ?: "Encrypted message (key pending)"
                } else {
                    packet.body
                }

                val isViewing = isAppInForeground && activeConversationId == convId
                val msgType = if (packet.isSticker) MessageType.STICKER else MessageType.TEXT
                val preview = if (packet.isSticker) "✨ Sticker" else bodyText

                dao.upsertMessage(
                    MessageEntity(
                        messageId = packet.messageId,
                        conversationId = convId,
                        senderPeerUuid = packet.senderPeerUuid,
                        senderName = packet.senderNickname,
                        senderAvatarEmoji = "",
                        senderAvatarColorIndex = packet.senderAvatarColorIndex,
                        senderBorderId = BorderIds.sanitize(packet.senderBorderId),
                        isFromMe = false,
                        type = msgType,
                        body = bodyText,
                        stickerLabel = packet.stickerLabel,
                        status = MessageStatus.DELIVERED,
                        readAt = if (isViewing) now else null,
                        encrypted = packet.encrypted,
                        ttlSeconds = packet.ttlSeconds,
                        expiresAt = expiresAt,
                        createdAt = packet.createdAt,
                    )
                )
                dao.updateConversationPreview(convId, preview, packet.createdAt, incrementUnread = !isViewing)
                if (isViewing) {
                    mesh.sendPacketBytes(
                        listOf(endpointId),
                        P2pPacket(
                            packetType = PacketType.READ_RECEIPT,
                            messageId = UUID.randomUUID().toString(),
                            senderPeerUuid = profile.peerUuid,
                            senderNickname = profile.nickname.ifBlank { "NearChat User" },
                            conversationType = conv.type,
                            roomCode = conv.roomCode,
                            body = packet.messageId,
                            createdAt = now,
                        )
                    )
                }
                maybeNotifyNewMessage(
                    conversationId = convId,
                    conversationTitle = conv.title,
                    senderName = packet.senderNickname,
                    bodyPreview = preview,
                    isRoom = packet.conversationType == ConversationType.GROUP_ROOM,
                )
                if (packet.conversationType == ConversationType.GROUP_ROOM) {
                    forwardRoomPacketIfNeeded(endpointId, packet)
                }
            }

            PacketType.MEDIA_HEADER -> {
                if (!recordSeenMessage(packet.messageId)) return
                val convId = resolveConversationId(packet) ?: return
                ensureConversationExists(convId, packet)
                val conv = dao.getConversation(convId) ?: return
                val profile = profileStore.profileFlow.first()
                val now = System.currentTimeMillis()
                val expiresAt = if (packet.ttlSeconds > 0) now + packet.ttlSeconds * 1000L else null

                val fileName = if (packet.encrypted && packet.ivBase64 != null) {
                    val aesKey = if (packet.conversationType == ConversationType.GROUP_ROOM) {
                        conv.roomKeyBase64?.let { crypto.roomKeyFromBase64(it) }
                    } else {
                        val peerPub = packet.senderPublicKeyBase64
                            ?: conv.peerPublicKeyBase64
                            ?: dao.getPeer(packet.senderPeerUuid)?.publicKeyBase64
                        peerPub?.let { crypto.deriveSharedAesKey(it, profile.peerUuid, packet.senderPeerUuid) }
                    }
                    aesKey?.let {
                        crypto.decryptText(it, packet.body, packet.ivBase64, aad = "$convId|${packet.messageId}|name")
                    } ?: packet.attachmentName ?: "Encrypted file"
                } else {
                    packet.attachmentName ?: packet.body
                }

                val payloadId = packet.payloadId
                if (payloadId != null) {
                    payloadToIncomingMedia[payloadId] = IncomingMediaMeta(
                        messageId = packet.messageId,
                        conversationId = convId,
                        encrypted = packet.encrypted,
                        conversationType = packet.conversationType,
                        senderPeerUuid = packet.senderPeerUuid,
                        senderPublicKeyBase64 = packet.senderPublicKeyBase64,
                        fileName = fileName,
                    )
                }
                val type = when {
                    packet.isVoiceNote -> MessageType.VOICE
                    packet.isSticker -> MessageType.STICKER
                    packet.isImage -> MessageType.IMAGE
                    else -> MessageType.FILE
                }
                val preview = when (type) {
                    MessageType.VOICE -> "🎤 Voice note"
                    MessageType.STICKER -> "✨ Sticker"
                    MessageType.IMAGE -> "📷 Photo"
                    else -> "📎 $fileName"
                }
                val isViewing = isAppInForeground && activeConversationId == convId
                dao.upsertMessage(
                    MessageEntity(
                        messageId = packet.messageId,
                        conversationId = convId,
                        senderPeerUuid = packet.senderPeerUuid,
                        senderName = packet.senderNickname,
                        senderAvatarEmoji = "",
                        senderAvatarColorIndex = packet.senderAvatarColorIndex,
                        senderBorderId = BorderIds.sanitize(packet.senderBorderId),
                        isFromMe = false,
                        type = type,
                        body = fileName,
                        attachmentName = fileName,
                        attachmentMimeType = packet.attachmentMimeType,
                        attachmentSizeBytes = packet.attachmentSizeBytes,
                        durationMs = packet.audioDurationMs,
                        stickerLabel = packet.stickerLabel,
                        transferProgress = 0.05f,
                        status = MessageStatus.SENDING,
                        readAt = if (isViewing) now else null,
                        encrypted = packet.encrypted,
                        ttlSeconds = packet.ttlSeconds,
                        expiresAt = expiresAt,
                        createdAt = packet.createdAt,
                    )
                )
                dao.updateConversationPreview(convId, preview, packet.createdAt, incrementUnread = !isViewing)
                if (isViewing) {
                    mesh.sendPacketBytes(
                        listOf(endpointId),
                        P2pPacket(
                            packetType = PacketType.READ_RECEIPT,
                            messageId = UUID.randomUUID().toString(),
                            senderPeerUuid = profile.peerUuid,
                            senderNickname = profile.nickname.ifBlank { "NearChat User" },
                            conversationType = conv.type,
                            roomCode = conv.roomCode,
                            body = packet.messageId,
                            createdAt = now,
                        )
                    )
                }
                maybeNotifyNewMessage(
                    conversationId = convId,
                    conversationTitle = conv.title,
                    senderName = packet.senderNickname,
                    bodyPreview = preview,
                    isRoom = packet.conversationType == ConversationType.GROUP_ROOM,
                )
            }
        }
    }

    private suspend fun maybeNotifyNewMessage(
        conversationId: String,
        conversationTitle: String,
        senderName: String,
        bodyPreview: String,
        isRoom: Boolean,
    ) {
        val profile = profileStore.profileFlow.first()
        if (!profile.notificationsEnabled) return
        if (isAppInForeground && activeConversationId == conversationId) return
        notificationManager.notifyNewMessage(
            conversationId = conversationId,
            conversationTitle = conversationTitle,
            senderName = senderName,
            bodyPreview = bodyPreview,
            isRoom = isRoom,
            languageTag = profile.appLanguageTag.ifBlank { "en" },
        )
    }

    private fun forwardRoomPacketIfNeeded(sourceEndpointId: String, packet: P2pPacket) {
        val otherEndpoints = mesh.connectedSessions.value.keys.filter { it != sourceEndpointId }
        if (otherEndpoints.isNotEmpty()) {
            mesh.sendPacketBytes(otherEndpoints, packet)
        }
    }

    private fun resolveConversationId(packet: P2pPacket): String? {
        return if (packet.conversationType == ConversationType.GROUP_ROOM) {
            packet.roomCode?.let { "room_$it" }
        } else {
            "dm_${packet.senderPeerUuid}"
        }
    }

    private suspend fun ensureConversationExists(conversationId: String, packet: P2pPacket) {
        val existing = dao.getConversation(conversationId)
        if (existing != null) {
            if (packet.senderPublicKeyBase64 != null &&
                existing.type == ConversationType.DIRECT &&
                existing.peerPublicKeyBase64 == null
            ) {
                dao.upsertConversation(existing.copy(peerPublicKeyBase64 = packet.senderPublicKeyBase64))
            }
            return
        }
        if (packet.conversationType == ConversationType.GROUP_ROOM) {
            dao.upsertConversation(
                ConversationEntity(
                    conversationId = conversationId,
                    type = ConversationType.GROUP_ROOM,
                    transportMode = TransportMode.NEARBY,
                    title = packet.roomTitle ?: "Room ${packet.roomCode.orEmpty()}",
                    roomCode = packet.roomCode,
                    avatarEmoji = "🛰️",
                    avatarColorIndex = ((packet.roomTitle ?: "R").hashCode().let { if (it < 0) -it else it }) % 8,
                    ephemeralTtlSeconds = packet.ttlSeconds,
                    lastMessageAt = packet.createdAt,
                )
            )
        } else {
            dao.upsertConversation(
                ConversationEntity(
                    conversationId = conversationId,
                    type = ConversationType.DIRECT,
                    transportMode = TransportMode.NEARBY,
                    title = packet.senderNickname,
                    peerUuid = packet.senderPeerUuid,
                    avatarEmoji = packet.senderAvatarEmoji,
                    avatarColorIndex = packet.senderAvatarColorIndex,
                    avatarThumbnailBase64 = packet.senderAvatarBase64,
                    peerPublicKeyBase64 = packet.senderPublicKeyBase64,
                    ephemeralTtlSeconds = packet.ttlSeconds,
                    lastMessageAt = packet.createdAt,
                )
            )
        }
    }

    private fun startEphemeralSweeper() {
        scope.launch {
            while (isActive) {
                delay(1000L)
                val now = System.currentTimeMillis()
                val expired = dao.getExpiredMessages(now)
                if (expired.isNotEmpty()) {
                    val affectedConvs = expired.map { it.conversationId }.distinct()
                    expired.forEach { msg ->
                        deleteAttachmentFile(msg.attachmentLocalPath)
                        val conv = dao.getConversation(msg.conversationId)
                        if (conv?.transportMode == TransportMode.INTERNET) {
                            relay.deleteRelayMessage(msg.conversationId, msg.messageId)
                        }
                    }
                    dao.deleteExpiredMessages(now)
                    affectedConvs.forEach { refreshConversationPreview(it) }
                }
            }
        }
    }

    private suspend fun refreshConversationPreview(conversationId: String) {
        val conv = dao.getConversation(conversationId) ?: return
        val latest = dao.getLatestMessage(conversationId)
        val preview = when {
            latest == null -> "Disappeared · No messages"
            latest.type == MessageType.IMAGE -> "📷 Photo"
            latest.type == MessageType.FILE -> "📎 ${latest.attachmentName ?: "File"}"
            latest.type == MessageType.VOICE -> "🎤 Voice note"
            latest.type == MessageType.STICKER -> "✨ Sticker"
            else -> latest.body
        }
        dao.updateConversationPreview(
            conversationId = conversationId,
            preview = preview,
            timestamp = latest?.createdAt ?: conv.lastMessageAt,
            incrementUnread = false,
        )
    }

    private fun deleteAttachmentFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    private fun saveDecryptedBytesToChatMedia(bytes: ByteArray, preferredName: String): String? {
        val mediaDir = File(context.filesDir, "chat_media").apply { mkdirs() }
        val safeName = preferredName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destFile = File(mediaDir, "inet_${System.currentTimeMillis()}_$safeName")
        return runCatching {
            destFile.writeBytes(bytes)
            destFile.absolutePath
        }.getOrNull()
    }

    private fun compressImageForRelay(file: File): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > 1080 || bounds.outHeight / sampleSize > 1080) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val baos = ByteArrayOutputStream()
        var quality = 82
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        while (baos.size() > 540_000 && quality > 35) {
            baos.reset()
            quality -= 12
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        }
        bitmap.recycle()
        baos.toByteArray()
    }.getOrNull()

    @Synchronized
    private fun recordSeenMessage(messageId: String): Boolean {
        if (seenMessageIds.contains(messageId)) return false
        seenMessageIds.add(messageId)
        if (seenMessageIds.size > 1000) {
            val iterator = seenMessageIds.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }
        return true
    }

    private data class CopiedMedia(
        val file: File,
        val displayName: String,
        val mimeType: String?,
    )

    private fun copyUriToChatMedia(uri: Uri, isImage: Boolean): CopiedMedia? {
        val cr = context.contentResolver
        var displayName = if (isImage) "photo_${System.currentTimeMillis()}.jpg" else "file_${System.currentTimeMillis()}"
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                }
            }
        }
        val mimeType = cr.getType(uri)
        val mediaDir = File(context.filesDir, "chat_media").apply { mkdirs() }
        val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destFile = File(mediaDir, "tx_${System.currentTimeMillis()}_$safeName")
        return runCatching {
            cr.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output -> input.copyTo(output) }
            } ?: return null
            CopiedMedia(file = destFile, displayName = displayName, mimeType = mimeType)
        }.getOrNull()
    }
}
