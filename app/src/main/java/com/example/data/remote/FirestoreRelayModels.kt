package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.serialization.Serializable

@Keep
@IgnoreExtraProperties
data class DirectoryUser(
    @DocumentId val id: String = "",
    val uid: String = "",
    val userNumber: String = "",
    val nickname: String = "",
    val nicknameLower: String = "",
    val avatarEmoji: String = "",
    val avatarColorIndex: Int = 0,
    val avatarBorderId: String = "classic",
    val avatarThumbnailBase64: String? = null,
    val bannerThumbnailBase64: String? = null,
    val emailVerified: Boolean = false,
    val publicKeyBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class EmailLookupDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val userNumber: String = "",
    val nickname: String = "",
    val avatarEmoji: String = "",
    val avatarColorIndex: Int = 0,
    val avatarBorderId: String = "classic",
    val emailVerified: Boolean = false,
    val publicKeyBase64: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class NumberLookupDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val userNumber: String = "",
    val nickname: String = "",
    val avatarEmoji: String = "",
    val avatarColorIndex: Int = 0,
    val avatarBorderId: String = "classic",
    val avatarThumbnailBase64: String? = null,
    val bannerThumbnailBase64: String? = null,
    val emailVerified: Boolean = false,
    val publicKeyBase64: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RoomInviteDoc(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val conversationId: String = "",
    val title: String = "",
    val creatorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RelayConversationDoc(
    @DocumentId val id: String = "",
    val type: String = "DIRECT",
    val title: String = "",
    val roomCode: String? = null,
    val creatorUid: String = "",
    val memberUids: List<String> = emptyList(),
    val memberNicknames: Map<String, String> = emptyMap(),
    val memberEmojis: Map<String, String> = emptyMap(),
    val memberColors: Map<String, Int> = emptyMap(),
    val memberBorders: Map<String, String> = emptyMap(),
    val memberPublicKeys: Map<String, String> = emptyMap(),
    val wrappedRoomKeys: Map<String, String> = emptyMap(),
    val ephemeralTtlSeconds: Int = 0,
    val lastMessagePreview: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RelayMessageDoc(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val senderUid: String = "",
    val senderName: String = "",
    val senderAvatarEmoji: String = "",
    val senderAvatarColorIndex: Int = 0,
    val senderBorderId: String = "classic",
    val type: String = "TEXT",
    val ciphertextBase64: String = "",
    val ivBase64: String = "",
    val mediaCiphertextBase64: String? = null,
    val mediaIvBase64: String? = null,
    val readByUids: List<String> = emptyList(),
    val ttlSeconds: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Serializable
data class EncryptedMessageContent(
    val body: String,
    val attachmentName: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val stickerLabel: String? = null,
)
