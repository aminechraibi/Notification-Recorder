package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.local.dao.CaptureGapDao
import com.example.data.local.dao.NotificationDao
import com.example.data.local.dao.PolicyDao
import com.example.data.local.entity.AppPolicyEntity
import com.example.data.local.entity.CaptureGapEntity
import com.example.data.local.entity.ChatPolicyEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.NotificationFts

@Database(
    entities = [
        NotificationEntity::class,
        NotificationFts::class,
        AppPolicyEntity::class,
        ChatPolicyEntity::class,
        CaptureGapEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun notificationDao(): NotificationDao
    abstract fun policyDao(): PolicyDao
    abstract fun captureGapDao(): CaptureGapDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "notification_recorder.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
