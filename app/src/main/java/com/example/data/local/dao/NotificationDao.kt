package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.NotificationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {

    @Query("SELECT * FROM notifications ORDER BY timestamp DESC")
    fun getAllNotifications(): Flow<List<NotificationEntity>>

    @Query("""
        SELECT n.* FROM notifications n
        JOIN notifications_fts f ON n.id = f.rowid
        WHERE notifications_fts MATCH :query
        ORDER BY n.timestamp DESC
    """)
    fun searchNotificationsFts(query: String): Flow<List<NotificationEntity>>

    @Query("""
        SELECT * FROM notifications 
        WHERE title LIKE '%' || :query || '%' 
           OR text LIKE '%' || :query || '%' 
           OR appName LIKE '%' || :query || '%' 
           OR sender LIKE '%' || :query || '%'
           OR conversationName LIKE '%' || :query || '%'
        ORDER BY timestamp DESC
    """)
    fun searchNotificationsLike(query: String): Flow<List<NotificationEntity>>

    @Query("SELECT * FROM notifications WHERE packageName = :packageName ORDER BY timestamp DESC")
    fun getNotificationsByPackage(packageName: String): Flow<List<NotificationEntity>>

    @Query("SELECT * FROM notifications WHERE packageName = :packageName AND conversationId = :conversationId ORDER BY timestamp DESC")
    fun getNotificationsByConversation(packageName: String, conversationId: String): Flow<List<NotificationEntity>>

    @Query("SELECT * FROM notifications WHERE type = :type ORDER BY timestamp DESC")
    fun getNotificationsByType(type: String): Flow<List<NotificationEntity>>

    @Query("SELECT DISTINCT packageName FROM notifications ORDER BY packageName ASC")
    fun getRecordedPackages(): Flow<List<String>>

    @Query("SELECT * FROM notifications WHERE fingerprint = :fingerprint LIMIT 1")
    suspend fun findByFingerprint(fingerprint: String): NotificationEntity?

    @Query("SELECT * FROM notifications WHERE notificationKey = :key ORDER BY timestamp DESC LIMIT 1")
    suspend fun findByNotificationKey(key: String): NotificationEntity?

    @Query("SELECT * FROM notifications WHERE packageName = :packageName AND timestamp BETWEEN :minTimestamp AND :maxTimestamp")
    suspend fun getRecentByPackageInWindow(
        packageName: String,
        minTimestamp: Long,
        maxTimestamp: Long
    ): List<NotificationEntity>

    @Query("SELECT * FROM notifications ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestNotification(): NotificationEntity?

    @Query("SELECT * FROM notifications ORDER BY timestamp DESC LIMIT 1")
    fun observeLatestNotification(): Flow<NotificationEntity?>

    @Query("SELECT COUNT(*) FROM notifications")
    fun observeNotificationCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM notifications")
    suspend fun getNotificationCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: NotificationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotifications(notifications: List<NotificationEntity>): List<Long>

    @Query("DELETE FROM notifications WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM notifications WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>): Int

    @Query("DELETE FROM notifications WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String): Int

    @Query("DELETE FROM notifications WHERE packageName = :packageName AND conversationId = :conversationId")
    suspend fun deleteByConversation(packageName: String, conversationId: String): Int

    @Query("DELETE FROM notifications")
    suspend fun deleteAll(): Int

    @Query("DELETE FROM notifications WHERE expiresAt IS NOT NULL AND expiresAt <= :currentTime")
    suspend fun deleteExpired(currentTime: Long): Int
}
