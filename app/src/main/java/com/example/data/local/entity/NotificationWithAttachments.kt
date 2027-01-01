package com.example.data.local.entity

import androidx.room.Embedded
import androidx.room.Relation
import com.example.domain.model.NotificationItem

data class NotificationWithAttachments(
    @Embedded
    val notification: NotificationEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "notificationId"
    )
    val attachments: List<NotificationAttachmentEntity> = emptyList()
) {
    fun toDomain(): NotificationItem {
        return notification.toDomain().copy(
            attachments = attachments
                .sortedBy { it.capturedAt }
                .map { it.toDomain() }
        )
    }
}
