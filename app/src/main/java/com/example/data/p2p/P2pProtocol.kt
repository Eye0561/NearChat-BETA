package com.example.data.p2p

import kotlinx.serialization.Serializable

object PacketType {
    const val HANDSHAKE = "HANDSHAKE"
    const val CHAT_TEXT = "CHAT_TEXT"
    const val MEDIA_HEADER = "MEDIA_HEADER"
    const val EPHEMERAL_SETTING = "EPHEMERAL_SETTING"
    const val ROOM_ANNOUNCE = "ROOM_ANNOUNCE"
    const val ROOM_JOIN = "ROOM_JOIN"
    const val ROOM_KEY_SHARE = "ROOM_KEY_SHARE"
    const val READ_RECEIPT = "READ_RECEIPT"
}

@Serializable
data class HostedRoomInfo(
    val roomCode: String,
    val title: String,
    val ephemeralTtlSeconds: Int = 0,
)

@Serializable
data class P2pPacket(
    val packetType: String,
    val messageId: String,
    val senderPeerUuid: String,
    val senderUserNumber: String? = null,
    val senderNickname: String,
    val senderAvatarEmoji: String = "",
    val senderAvatarColorIndex: Int = 0,
    val senderBorderId: String = "classic",
    val senderAvatarBase64: String? = null,
    val senderBannerBase64: String? = null,
    val senderPublicKeyBase64: String? = null,
    val conversationType: String = "DIRECT",
    val roomCode: String? = null,
    val roomTitle: String? = null,
    val body: String = "",
    val ivBase64: String? = null,
    val wrappedRoomKeyBase64: String? = null,
    val encrypted: Boolean = false,
    val ttlSeconds: Int = 0,
    val payloadId: Long? = null,
    val attachmentName: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentSizeBytes: Long = 0L,
    val isImage: Boolean = false,
    val isVoiceNote: Boolean = false,
    val isSticker: Boolean = false,
    val audioDurationMs: Long = 0L,
    val stickerLabel: String? = null,
    val hostedRooms: List<HostedRoomInfo> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
)

data class DiscoveredPeer(
    val endpointId: String,
    val endpointName: String,
    val discoveredAt: Long = System.currentTimeMillis(),
)

data class PendingConnection(
    val endpointId: String,
    val endpointName: String,
    val authDigits: String,
    val isIncoming: Boolean,
)

data class ConnectedPeerSession(
    val endpointId: String,
    val endpointName: String,
    val peerUuid: String? = null,
    val userNumber: String? = null,
    val nickname: String = endpointName,
    val avatarEmoji: String = "",
    val avatarColorIndex: Int = 0,
    val avatarBorderId: String = "classic",
    val avatarBase64: String? = null,
    val bannerBase64: String? = null,
    val publicKeyBase64: String? = null,
    val hostedRooms: List<HostedRoomInfo> = emptyList(),
    val connectedAt: Long = System.currentTimeMillis(),
)

data class DiscoveredRoom(
    val roomCode: String,
    val title: String,
    val hostName: String,
    val hostEndpointId: String,
    val ephemeralTtlSeconds: Int,
)

sealed interface MeshEvent {
    data class PairingRequested(val pending: PendingConnection) : MeshEvent
    data class HandshakeReady(val endpointId: String) : MeshEvent
    data class PacketReceived(val endpointId: String, val packet: P2pPacket) : MeshEvent
    data class FileTransferProgress(
        val payloadId: Long,
        val bytesTransferred: Long,
        val totalBytes: Long,
    ) : MeshEvent
    data class FileReceived(val payloadId: Long, val localFilePath: String) : MeshEvent
    data class FileTransferFailed(val payloadId: Long) : MeshEvent
    data class EndpointDisconnected(val endpointId: String, val peerUuid: String?) : MeshEvent
}
