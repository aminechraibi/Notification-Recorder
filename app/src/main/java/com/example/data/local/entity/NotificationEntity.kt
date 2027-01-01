package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationType
import com.example.domain.model.RecordingPolicy

@Entity(
    tableName = "notifications",
    indices = [
        Index("packageName"),
        Index("timestamp"),
        Index("conversationId"),
        Index("notificationKey"),
        Index("fingerprint"),
        Index("expiresAt"),
        Index(value = ["packageName", "timestamp"]),
        Index(value = ["packageName", "conversationId", "timestamp"])
    ]
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val packageName: String,
    val appName: String,
    val notificationKey: String,
    val timestamp: Long,
    val title: String,
    val text: String,
    val sender: String? = null,
    val conversationId: String? = null,
    val conversationName: String? = null,
    val type: String,
    val fingerprint: String,
    val retentionType: String,
    val expiresAt: Long? = null,
    val isOngoing: Boolean = false
) {
    fun toDomain(): NotificationItem {
        return NotificationItem(
            id = id,
            packageName = packageName,
            appName = appName,
            notificationKey = notificationKey,
            timestamp = timestamp,
            title = title,
            text = text,
            sender = sender,
            conversationId = conversationId,
            conversationName = conversationName,
            type = NotificationType.fromString(type),
            fingerprint = fingerprint,
            retentionType = RecordingPolicy.fromString(retentionType),
            expiresAt = expiresAt,
            isOngoing = isOngoing
        )
    }

    companion object {
        fun fromDomain(item: NotificationItem): NotificationEntity {
            return NotificationEntity(
                id = item.id,
                packageName = item.packageName,
                appName = item.appName,
                notificationKey = item.notificationKey,
                timestamp = item.timestamp,
                title = item.title,
                text = item.text,
                sender = item.sender,
                conversationId = item.conversationId,
                conversationName = item.conversationName,
                type = item.type.name,
                fingerprint = item.fingerprint,
                retentionType = item.retentionType.name,
                expiresAt = item.expiresAt,
                isOngoing = item.isOngoing
            )
        }
    }
}
