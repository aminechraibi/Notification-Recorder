package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.AttachmentDao
import com.example.data.local.dao.CaptureGapDao
import com.example.data.local.dao.ExclusionRuleDao
import com.example.data.local.dao.NotificationDao
import com.example.data.local.dao.PolicyDao
import com.example.data.local.entity.AppPolicyEntity
import com.example.data.local.entity.CaptureGapEntity
import com.example.data.local.entity.ChatPolicyEntity
import com.example.data.local.entity.ExclusionRuleEntity
import com.example.data.local.entity.NotificationAttachmentEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.NotificationFts

@Database(
    entities = [
        NotificationEntity::class,
        NotificationFts::class,
        NotificationAttachmentEntity::class,
        AppPolicyEntity::class,
        ChatPolicyEntity::class,
        CaptureGapEntity::class,
        ExclusionRuleEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun notificationDao(): NotificationDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun policyDao(): PolicyDao
    abstract fun captureGapDao(): CaptureGapDao
    abstract fun exclusionRuleDao(): ExclusionRuleDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Non-destructive migration from v1 to v2 adding custom exclusion rules table.
         * Preserves all existing recorded notifications, policies, and capture gaps.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `exclusion_rules` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `pattern` TEXT NOT NULL,
                        `matchType` TEXT NOT NULL,
                        `packageName` TEXT,
                        `description` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_exclusion_rules_packageName` ON `exclusion_rules` (`packageName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_exclusion_rules_isEnabled` ON `exclusion_rules` (`isEnabled`)")
            }
        }

        /**
         * Non-destructive migration from v2 to v3 adding media attachment metadata table
         * (with ON DELETE SET NULL so captured files survive notification deletion) and
         * composite indexes for fast Paging 3 queries.
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notification_attachments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `notificationId` INTEGER,
                        `mediaType` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `sha256` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `displayName` TEXT,
                        `width` INTEGER,
                        `height` INTEGER,
                        `durationMs` INTEGER,
                        `sourceExtra` TEXT NOT NULL,
                        `capturedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`notificationId`) REFERENCES `notifications`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notification_attachments_notificationId` ON `notification_attachments` (`notificationId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notification_attachments_sha256` ON `notification_attachments` (`sha256`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notification_attachments_mediaType` ON `notification_attachments` (`mediaType`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notification_attachments_capturedAt` ON `notification_attachments` (`capturedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_packageName_timestamp` ON `notifications` (`packageName`, `timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_packageName_conversationId_timestamp` ON `notifications` (`packageName`, `conversationId`, `timestamp`)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "notification_recorder.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
