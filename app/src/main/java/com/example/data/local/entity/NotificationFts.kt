package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Fts4

@Entity(tableName = "notifications_fts")
@Fts4(contentEntity = NotificationEntity::class)
data class NotificationFts(
    val title: String,
    val text: String,
    val sender: String?,
    val conversationName: String?,
    val appName: String
)
