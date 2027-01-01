package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.NotificationAttachmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AttachmentDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachment(attachment: NotificationAttachmentEntity): Long

    @Query("SELECT * FROM notification_attachments WHERE sha256 = :sha256 LIMIT 1")
    suspend fun findBySha256(sha256: String): NotificationAttachmentEntity?

    @Query("SELECT * FROM notification_attachments WHERE notificationId = :notificationId AND sha256 = :sha256 LIMIT 1")
    suspend fun findForNotificationBySha256(notificationId: Long, sha256: String): NotificationAttachmentEntity?

    @Query("SELECT * FROM notification_attachments WHERE notificationId = :notificationId ORDER BY capturedAt ASC")
    suspend fun getByNotificationId(notificationId: Long): List<NotificationAttachmentEntity>

    @Query("SELECT * FROM notification_attachments WHERE notificationId = :notificationId ORDER BY capturedAt ASC")
    fun observeByNotificationId(notificationId: Long): Flow<List<NotificationAttachmentEntity>>

    @Query("SELECT * FROM notification_attachments ORDER BY capturedAt DESC")
    fun observeAllAttachments(): Flow<List<NotificationAttachmentEntity>>

    @Query("SELECT COUNT(*) FROM notification_attachments")
    fun observeAttachmentCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM notification_attachments")
    fun observeTotalSizeBytes(): Flow<Long>

    @Query("SELECT * FROM notification_attachments WHERE notificationId IS NULL ORDER BY capturedAt DESC")
    suspend fun getPreservedOrphanAttachments(): List<NotificationAttachmentEntity>

    @Query("UPDATE notification_attachments SET notificationId = :notificationId WHERE id = :attachmentId")
    suspend fun linkToNotification(attachmentId: Long, notificationId: Long): Int
}
