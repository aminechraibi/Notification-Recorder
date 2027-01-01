package com.example.data.local.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.NotificationWithAttachments
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {

    @Query("SELECT * FROM notifications ORDER BY timestamp DESC")
    fun getAllNotifications(): Flow<List<NotificationEntity>>

    @Transaction
    @Query("SELECT * FROM notifications ORDER BY timestamp DESC")
    fun getAllNotificationsWithAttachments(): Flow<List<NotificationWithAttachments>>

    @Transaction
    @Query("""
        SELECT * FROM notifications
        WHERE (:query = '' OR title LIKE '%' || :query || '%'
            OR text LIKE '%' || :query || '%'
            OR appName LIKE '%' || :query || '%'
            OR sender LIKE '%' || :query || '%'
            OR conversationName LIKE '%' || :query || '%')
          AND (:type IS NULL OR type = :type)
          AND (:packageName IS NULL OR packageName = :packageName)
          AND (:conversationId IS NULL OR conversationId = :conversationId)
          AND (:sender IS NULL OR LOWER(COALESCE(sender, '')) = LOWER(:sender))
          AND (:minTimestamp IS NULL OR timestamp >= :minTimestamp)
          AND (:maxTimestamp IS NULL OR timestamp < :maxTimestamp)
          AND TRIM(COALESCE(text, '')) != ''
        ORDER BY timestamp DESC, id DESC
    """)
    fun getPagedNotificationsDesc(
        query: String,
        type: String?,
        packageName: String?,
        conversationId: String?,
        sender: String?,
        minTimestamp: Long?,
        maxTimestamp: Long?
    ): PagingSource<Int, NotificationWithAttachments>

    @Transaction
    @Query("""
        SELECT * FROM notifications
        WHERE (:query = '' OR title LIKE '%' || :query || '%'
            OR text LIKE '%' || :query || '%'
            OR appName LIKE '%' || :query || '%'
            OR sender LIKE '%' || :query || '%'
            OR conversationName LIKE '%' || :query || '%')
          AND (:type IS NULL OR type = :type)
          AND (:packageName IS NULL OR packageName = :packageName)
          AND (:conversationId IS NULL OR conversationId = :conversationId)
          AND (:sender IS NULL OR LOWER(COALESCE(sender, '')) = LOWER(:sender))
          AND (:minTimestamp IS NULL OR timestamp >= :minTimestamp)
          AND (:maxTimestamp IS NULL OR timestamp < :maxTimestamp)
          AND TRIM(COALESCE(text, '')) != ''
        ORDER BY timestamp ASC, id ASC
    """)
    fun getPagedNotificationsAsc(
        query: String,
        type: String?,
        packageName: String?,
        conversationId: String?,
        sender: String?,
        minTimestamp: Long?,
        maxTimestamp: Long?
    ): PagingSource<Int, NotificationWithAttachments>

    @Transaction
    @Query("""
        SELECT * FROM notifications
        WHERE (:query = '' OR title LIKE '%' || :query || '%'
            OR text LIKE '%' || :query || '%'
            OR appName LIKE '%' || :query || '%'
            OR sender LIKE '%' || :query || '%'
            OR conversationName LIKE '%' || :query || '%')
          AND (:type IS NULL OR type = :type)
          AND (:packageName IS NULL OR packageName = :packageName)
          AND (:conversationId IS NULL OR conversationId = :conversationId)
          AND (:sender IS NULL OR LOWER(COALESCE(sender, '')) = LOWER(:sender))
          AND (:minTimestamp IS NULL OR timestamp >= :minTimestamp)
          AND (:maxTimestamp IS NULL OR timestamp < :maxTimestamp)
          AND TRIM(COALESCE(text, '')) != ''
        ORDER BY timestamp DESC, id DESC
    """)
    suspend fun getFilteredNotificationsOnce(
        query: String,
        type: String?,
        packageName: String?,
        conversationId: String?,
        sender: String?,
        minTimestamp: Long?,
        maxTimestamp: Long?
    ): List<NotificationWithAttachments>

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

    @Query("SELECT DISTINCT sender FROM notifications WHERE sender IS NOT NULL AND TRIM(sender) != '' ORDER BY sender ASC")
    fun observeDistinctSenders(): Flow<List<String>>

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

    @Query("""
        SELECT
            n.packageName AS packageName,
            MAX(n.appName) AS appName,
            COUNT(*) AS messageCount,
            COUNT(DISTINCT CASE WHEN n.conversationId IS NOT NULL AND TRIM(n.conversationId) != '' THEN n.conversationId END) AS chatCount,
            MAX(n.timestamp) AS latestTimestamp
        FROM notifications n
        WHERE TRIM(COALESCE(n.text, '')) != ''
          AND (:query = '' OR n.appName LIKE '%' || :query || '%' OR n.packageName LIKE '%' || :query || '%')
          AND (:onlyFavorites = 0 OR n.packageName IN (:favoritePackages))
        GROUP BY n.packageName
        ORDER BY
            CASE WHEN n.packageName IN (:favoritePackages) THEN 1 ELSE 0 END DESC,
            MAX(n.timestamp) DESC,
            LOWER(MAX(n.appName)) ASC
    """)
    fun getPagedApps(
        query: String,
        onlyFavorites: Boolean,
        favoritePackages: List<String>
    ): PagingSource<Int, AppGroupSummary>

    @Query("""
        SELECT
            n.packageName AS packageName,
            n.appName AS appName,
            n.conversationId AS conversationId,
            COALESCE(NULLIF(TRIM(n.conversationName), ''), NULLIF(TRIM(n.sender), ''), n.title) AS conversationName,
            agg.messageCount AS messageCount,
            n.text AS latestMessage,
            n.timestamp AS latestTimestamp
        FROM notifications n
        INNER JOIN (
            SELECT
                packageName,
                conversationId,
                COUNT(*) AS messageCount,
                MAX(timestamp) AS maxTs
            FROM notifications
            WHERE packageName = :packageName
              AND conversationId IS NOT NULL
              AND TRIM(conversationId) != ''
              AND TRIM(COALESCE(text, '')) != ''
            GROUP BY packageName, conversationId
        ) agg ON n.packageName = agg.packageName
             AND n.conversationId = agg.conversationId
             AND n.timestamp = agg.maxTs
        WHERE n.id = (
            SELECT MAX(n2.id) FROM notifications n2
            WHERE n2.packageName = n.packageName
              AND n2.conversationId = n.conversationId
              AND n2.timestamp = agg.maxTs
              AND TRIM(COALESCE(n2.text, '')) != ''
        )
          AND (:query = '' OR COALESCE(n.conversationName, '') LIKE '%' || :query || '%'
            OR COALESCE(n.sender, '') LIKE '%' || :query || '%'
            OR n.title LIKE '%' || :query || '%'
            OR n.text LIKE '%' || :query || '%')
        ORDER BY n.timestamp DESC, n.id DESC
    """)
    fun getPagedConversationsForAppDesc(
        packageName: String,
        query: String
    ): PagingSource<Int, ConversationGroupSummary>

    @Query("""
        SELECT
            n.packageName AS packageName,
            n.appName AS appName,
            n.conversationId AS conversationId,
            COALESCE(NULLIF(TRIM(n.conversationName), ''), NULLIF(TRIM(n.sender), ''), n.title) AS conversationName,
            agg.messageCount AS messageCount,
            n.text AS latestMessage,
            n.timestamp AS latestTimestamp
        FROM notifications n
        INNER JOIN (
            SELECT
                packageName,
                conversationId,
                COUNT(*) AS messageCount,
                MAX(timestamp) AS maxTs
            FROM notifications
            WHERE packageName = :packageName
              AND conversationId IS NOT NULL
              AND TRIM(conversationId) != ''
              AND TRIM(COALESCE(text, '')) != ''
            GROUP BY packageName, conversationId
        ) agg ON n.packageName = agg.packageName
             AND n.conversationId = agg.conversationId
             AND n.timestamp = agg.maxTs
        WHERE n.id = (
            SELECT MAX(n2.id) FROM notifications n2
            WHERE n2.packageName = n.packageName
              AND n2.conversationId = n.conversationId
              AND n2.timestamp = agg.maxTs
              AND TRIM(COALESCE(n2.text, '')) != ''
        )
          AND (:query = '' OR COALESCE(n.conversationName, '') LIKE '%' || :query || '%'
            OR COALESCE(n.sender, '') LIKE '%' || :query || '%'
            OR n.title LIKE '%' || :query || '%'
            OR n.text LIKE '%' || :query || '%')
        ORDER BY n.timestamp ASC, n.id ASC
    """)
    fun getPagedConversationsForAppAsc(
        packageName: String,
        query: String
    ): PagingSource<Int, ConversationGroupSummary>
}

data class AppGroupSummary(
    val packageName: String,
    val appName: String,
    val messageCount: Int,
    val chatCount: Int,
    val latestTimestamp: Long
)

data class ConversationGroupSummary(
    val packageName: String,
    val appName: String,
    val conversationId: String,
    val conversationName: String,
    val messageCount: Int,
    val latestMessage: String,
    val latestTimestamp: Long
)
