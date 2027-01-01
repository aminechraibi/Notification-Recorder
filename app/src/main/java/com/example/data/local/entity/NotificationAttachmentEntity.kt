package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.MediaAttachment
import com.example.domain.model.MediaType

/**
 * Metadata for captured image/video files stored in app-private storage (`filesDir/captured_media/`).
 * Uses ON DELETE SET NULL on [notificationId] so captured media is preserved even if the original
 * notification record is later deleted or expires.
 */
@Entity(
    tableName = "notification_attachments",
    foreignKeys = [
        ForeignKey(
            entity = NotificationEntity::class,
            parentColumns = ["id"],
            childColumns = ["notificationId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("notificationId"),
        Index("sha256"),
        Index("mediaType"),
        Index("capturedAt")
    ]
)
data class NotificationAttachmentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val notificationId: Long? = null,
    val mediaType: String,
    val mimeType: String,
    val filePath: String,
    val sha256: String,
    val sizeBytes: Long,
    val displayName: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Long? = null,
    val sourceExtra: String,
    val capturedAt: Long
) {
    fun toDomain(): MediaAttachment {
        return MediaAttachment(
            id = id,
            notificationId = notificationId,
            mediaType = MediaType.fromString(mediaType),
            mimeType = mimeType,
            filePath = filePath,
            sha256 = sha256,
            sizeBytes = sizeBytes,
            displayName = displayName,
            width = width,
            height = height,
            durationMs = durationMs,
            sourceExtra = sourceExtra,
            capturedAt = capturedAt
        )
    }

    companion object {
        fun fromDomain(attachment: MediaAttachment): NotificationAttachmentEntity {
            return NotificationAttachmentEntity(
                id = attachment.id,
                notificationId = attachment.notificationId,
                mediaType = attachment.mediaType.name,
                mimeType = attachment.mimeType,
                filePath = attachment.filePath,
                sha256 = attachment.sha256,
                sizeBytes = attachment.sizeBytes,
                displayName = attachment.displayName,
                width = attachment.width,
                height = attachment.height,
                durationMs = attachment.durationMs,
                sourceExtra = attachment.sourceExtra,
                capturedAt = attachment.capturedAt
            )
        }
    }
}
