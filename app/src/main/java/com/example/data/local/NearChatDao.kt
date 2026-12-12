package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NearChatDao {

    @Query("SELECT * FROM conversations ORDER BY lastMessageAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE conversationId = :conversationId")
    fun observeConversation(conversationId: String): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE conversationId = :conversationId")
    suspend fun getConversation(conversationId: String): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE type = 'GROUP_ROOM' AND transportMode = 'NEARBY'")
    suspend fun getGroupRooms(): List<ConversationEntity>

    @Query("SELECT * FROM conversations WHERE transportMode = :transportMode")
    suspend fun getConversationsByTransport(transportMode: String): List<ConversationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Query("UPDATE conversations SET unreadCount = 0 WHERE conversationId = :conversationId")
    suspend fun markConversationRead(conversationId: String)

    @Query("UPDATE conversations SET ephemeralTtlSeconds = :ttlSeconds WHERE conversationId = :conversationId")
    suspend fun updateEphemeralTtl(conversationId: String, ttlSeconds: Int)

    @Query(
        "UPDATE conversations SET lastMessagePreview = :preview, lastMessageAt = :timestamp, " +
            "unreadCount = CASE WHEN :incrementUnread THEN unreadCount + 1 ELSE unreadCount END " +
            "WHERE conversationId = :conversationId"
    )
    suspend fun updateConversationPreview(
        conversationId: String,
        preview: String,
        timestamp: Long,
        incrementUnread: Boolean,
    )

    @Query("DELETE FROM conversations WHERE conversationId = :conversationId")
    suspend fun deleteConversation(conversationId: String)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE messageId = :messageId")
    suspend fun getMessageById(messageId: String): MessageEntity?

    @Query(
        "SELECT * FROM messages WHERE conversationId = :conversationId " +
            "AND isFromMe = 0 AND type != 'SYSTEM' AND readAt IS NULL"
    )
    suspend fun getUnreadIncomingMessages(conversationId: String): List<MessageEntity>

    @Query("UPDATE messages SET readAt = :readAt WHERE messageId IN (:messageIds)")
    suspend fun markIncomingMessagesAcked(messageIds: List<String>, readAt: Long)

    @Query("UPDATE messages SET status = :status, readAt = :readAt WHERE messageId = :messageId")
    suspend fun updateMessageStatusAndReadAt(messageId: String, status: String, readAt: Long?)

    @Query(
        "UPDATE messages SET status = 'READ', readAt = COALESCE(readAt, :readAt) " +
            "WHERE messageId IN (:messageIds) AND isFromMe = 1"
    )
    suspend fun markOutgoingMessagesRead(messageIds: List<String>, readAt: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Query("UPDATE messages SET transferProgress = :progress, status = :status WHERE messageId = :messageId")
    suspend fun updateTransferState(messageId: String, progress: Float, status: String)

    @Query(
        "UPDATE messages SET attachmentLocalPath = :localPath, transferProgress = 1.0, status = :status " +
            "WHERE messageId = :messageId"
    )
    suspend fun completeAttachment(messageId: String, localPath: String, status: String)

    @Query("SELECT * FROM messages WHERE expiresAt IS NOT NULL AND expiresAt <= :now")
    suspend fun getExpiredMessages(now: Long): List<MessageEntity>

    @Query("DELETE FROM messages WHERE expiresAt IS NOT NULL AND expiresAt <= :now")
    suspend fun deleteExpiredMessages(now: Long)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId AND ttlSeconds = -1")
    suspend fun getOnDisconnectMessages(conversationId: String): List<MessageEntity>

    @Query("DELETE FROM messages WHERE conversationId = :conversationId AND ttlSeconds = -1")
    suspend fun deleteOnDisconnectMessages(conversationId: String)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestMessage(conversationId: String): MessageEntity?

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun deleteMessagesForConversation(conversationId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPeer(peer: PeerEntity)

    @Query("SELECT * FROM peers ORDER BY lastSeenAt DESC")
    fun observePeers(): Flow<List<PeerEntity>>

    @Query("SELECT * FROM peers WHERE peerUuid = :peerUuid")
    suspend fun getPeer(peerUuid: String): PeerEntity?

    @Query("DELETE FROM messages")
    suspend fun deleteAllMessages()

    @Query("DELETE FROM conversations")
    suspend fun deleteAllConversations()

    @Query("DELETE FROM peers")
    suspend fun deleteAllPeers()
}
