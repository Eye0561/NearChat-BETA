package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [PeerEntity::class, ConversationEntity::class, MessageEntity::class],
    version = 4,
    exportSchema = false,
)
abstract class NearChatDatabase : RoomDatabase() {
    abstract fun nearChatDao(): NearChatDao

    companion object {
        @Volatile
        private var INSTANCE: NearChatDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE peers ADD COLUMN publicKeyBase64 TEXT")
                db.execSQL("ALTER TABLE peers ADD COLUMN firebaseUid TEXT")
                db.execSQL("ALTER TABLE conversations ADD COLUMN transportMode TEXT NOT NULL DEFAULT 'NEARBY'")
                db.execSQL("ALTER TABLE conversations ADD COLUMN peerPublicKeyBase64 TEXT")
                db.execSQL("ALTER TABLE conversations ADD COLUMN roomKeyBase64 TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN encrypted INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE peers ADD COLUMN userNumber TEXT")
                db.execSQL("ALTER TABLE conversations ADD COLUMN peerUserNumber TEXT")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE peers ADD COLUMN avatarBorderId TEXT NOT NULL DEFAULT 'classic'")
                db.execSQL("ALTER TABLE peers ADD COLUMN bannerThumbnailBase64 TEXT")
                db.execSQL("ALTER TABLE conversations ADD COLUMN avatarBorderId TEXT NOT NULL DEFAULT 'classic'")
                db.execSQL("ALTER TABLE conversations ADD COLUMN bannerThumbnailBase64 TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN senderBorderId TEXT NOT NULL DEFAULT 'classic'")
                db.execSQL("ALTER TABLE messages ADD COLUMN durationMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN stickerLabel TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN readAt INTEGER")
            }
        }

        fun getInstance(context: Context): NearChatDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NearChatDatabase::class.java,
                    "nearchat.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
