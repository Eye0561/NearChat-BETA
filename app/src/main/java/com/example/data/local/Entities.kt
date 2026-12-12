package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object ConversationType {
    const val DIRECT = "DIRECT"
    const val GROUP_ROOM = "GROUP_ROOM"
}

object TransportMode {
    const val NEARBY = "NEARBY"
    const val INTERNET = "INTERNET"
}

object MessageType {
    const val TEXT = "TEXT"
    const val IMAGE = "IMAGE"
    const val FILE = "FILE"
    const val VOICE = "VOICE"
    const val STICKER = "STICKER"
    const val SYSTEM = "SYSTEM"
}

object MessageStatus {
    const val SENDING = "SENDING"
    const val SENT = "SENT"
    const val DELIVERED = "DELIVERED"
    const val READ = "READ"
    const val FAILED = "FAILED"
}

object EphemeralPreset {
    const val OFF = 0
    const val TEN_SECONDS = 10
    const val THIRTY_SECONDS = 30
    const val FIVE_MINUTES = 300
    const val ON_DISCONNECT = -1

    fun label(ttlSeconds: Int): String = when (ttlSeconds) {
        TEN_SECONDS -> "10s"
        THIRTY_SECONDS -> "30s"
        FIVE_MINUTES -> "5m"
        ON_DISCONNECT -> "On exit"
        else -> "Off"
    }
}

@Entity(tableName = "peers")
data class PeerEntity(
    @PrimaryKey val peerUuid: String,
    val nickname: String,
    val avatarEmoji: String = "",
    val avatarColorIndex: Int,
    val avatarThumbnailBase64: String? = null,
    val avatarBorderId: String = "classic",
    val bannerThumbnailBase64: String? = null,
    val publicKeyBase64: String? = null,
    val firebaseUid: String? = null,
    val userNumber: String? = null,
    val lastSeenAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val conversationId: String,
    val type: String,
    val transportMode: String = TransportMode.NEARBY,
    val title: String,
    val peerUuid: String? = null,
    val peerUserNumber: String? = null,
    val roomCode: String? = null,
    val avatarEmoji: String = "",
    val avatarColorIndex: Int = 0,
    val avatarThumbnailBase64: String? = null,
    val avatarBorderId: String = "classic",
    val bannerThumbnailBase64: String? = null,
    val peerPublicKeyBase64: String? = null,
    val roomKeyBase64: String? = null,
    val ephemeralTtlSeconds: Int = EphemeralPreset.OFF,
    val unreadCount: Int = 0,
    val lastMessagePreview: String = "",
    val lastMessageAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "messages",
    indices = [Index(value = ["conversationId", "createdAt"]), Index(value = ["expiresAt"])]
)
data class MessageEntity(
    @PrimaryKey val messageId: String,
    val conversationId: String,
    val senderPeerUuid: String,
    val senderName: String,
    val senderAvatarEmoji: String = "",
    val senderAvatarColorIndex: Int = 0,
    val senderBorderId: String = "classic",
    val isFromMe: Boolean,
    val type: String,
    val body: String,
    val attachmentLocalPath: String? = null,
    val attachmentName: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val stickerLabel: String? = null,
    val transferProgress: Float = 1f,
    val status: String = MessageStatus.SENT,
    val readAt: Long? = null,
    val encrypted: Boolean = false,
    val ttlSeconds: Int = EphemeralPreset.OFF,
    val expiresAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)
