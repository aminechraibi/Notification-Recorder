package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.CaptureGapDao
import com.example.data.local.dao.ExclusionRuleDao
import com.example.data.local.dao.NotificationDao
import com.example.data.local.dao.PolicyDao
import com.example.data.local.entity.AppPolicyEntity
import com.example.data.local.entity.CaptureGapEntity
import com.example.data.local.entity.ChatPolicyEntity
import com.example.data.local.entity.ExclusionRuleEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.NotificationFts

@Database(
    entities = [
        NotificationEntity::class,
        NotificationFts::class,
        AppPolicyEntity::class,
        ChatPolicyEntity::class,
        CaptureGapEntity::class,
        ExclusionRuleEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun notificationDao(): NotificationDao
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "notification_recorder.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
