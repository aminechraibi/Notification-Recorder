package com.example.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.example.data.local.AppDatabase
import com.example.data.local.dao.AppGroupSummary
import com.example.data.local.dao.ConversationGroupSummary
import com.example.data.local.entity.AppPolicyEntity
import com.example.data.local.entity.CaptureGapEntity
import com.example.data.local.entity.ChatPolicyEntity
import com.example.data.local.entity.NotificationEntity
import com.example.domain.model.AppPolicy
import com.example.domain.model.CaptureGap
import com.example.domain.model.ChatPolicy
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationType
import com.example.domain.model.RecordingPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import com.example.data.local.entity.ExclusionRuleEntity
import com.example.domain.model.ExclusionMatchType
import com.example.domain.model.ExclusionRule
import kotlinx.coroutines.flow.first

class NotificationRepository(private val database: AppDatabase) {

    private val notificationDao = database.notificationDao()
    private val attachmentDao = database.attachmentDao()
    private val policyDao = database.policyDao()
    private val captureGapDao = database.captureGapDao()
    private val exclusionRuleDao = database.exclusionRuleDao()

    val allNotifications: Flow<List<NotificationItem>> = notificationDao.getAllNotificationsWithAttachments()
        .map { list -> list.map { it.toDomain() } }

    val recordedPackages: Flow<List<String>> = notificationDao.getRecordedPackages()

    val distinctSenders: Flow<List<String>> = notificationDao.observeDistinctSenders()

    val notificationCount: Flow<Int> = notificationDao.observeNotificationCount()

    val attachmentCount: Flow<Int> = attachmentDao.observeAttachmentCount()

    val totalMediaSizeBytes: Flow<Long> = attachmentDao.observeTotalSizeBytes()

    val latestNotification: Flow<NotificationItem?> = notificationDao.observeLatestNotification()
        .map { it?.toDomain() }

    val allAppPolicies: Flow<List<AppPolicy>> = policyDao.getAllAppPolicies()
        .map { list -> list.map { it.toDomain() } }

    val allChatPolicies: Flow<List<ChatPolicy>> = policyDao.getAllChatPolicies()
        .map { list -> list.map { it.toDomain() } }

    val allExclusionRules: Flow<List<ExclusionRule>> = exclusionRuleDao.observeAllRules()
        .map { list -> list.map { it.toDomain() } }

    val allGaps: Flow<List<CaptureGap>> = captureGapDao.getAllGaps()
        .map { list -> list.map { it.toDomain() } }

    val gapCount: Flow<Int> = captureGapDao.observeGapCount()

    fun getPagedNotifications(
        query: String = "",
        type: NotificationType? = null,
        packageName: String? = null,
        conversationId: String? = null,
        sender: String? = null,
        minTimestamp: Long? = null,
        maxTimestamp: Long? = null,
        newestFirst: Boolean = true,
        pageSize: Int = 30
    ): Flow<PagingData<NotificationItem>> {
        val cleanQuery = query.trim()
        return Pager(
            config = PagingConfig(
                pageSize = pageSize,
                initialLoadSize = pageSize + 10,
                prefetchDistance = 10,
                enablePlaceholders = false
            ),
            pagingSourceFactory = {
                if (newestFirst) {
                    notificationDao.getPagedNotificationsDesc(
                        query = cleanQuery,
                        type = type?.name,
                        packageName = packageName,
                        conversationId = conversationId,
                        sender = sender,
                        minTimestamp = minTimestamp,
                        maxTimestamp = maxTimestamp
                    )
                } else {
                    notificationDao.getPagedNotificationsAsc(
                        query = cleanQuery,
                        type = type?.name,
                        packageName = packageName,
                        conversationId = conversationId,
                        sender = sender,
                        minTimestamp = minTimestamp,
                        maxTimestamp = maxTimestamp
                    )
                }
            }
        ).flow.map { pagingData -> pagingData.map { it.toDomain() } }
    }

    fun getPagedApps(
        query: String = "",
        onlyFavorites: Boolean = false,
        favoritePackages: Set<String> = emptySet(),
        pageSize: Int = 30
    ): Flow<PagingData<AppGroupSummary>> {
        val cleanQuery = query.trim()
        val safeFavorites = favoritePackages.ifEmpty { setOf("__no_favorite__") }.toList()
        return Pager(
            config = PagingConfig(
                pageSize = pageSize,
                initialLoadSize = pageSize + 10,
                prefetchDistance = 10,
                enablePlaceholders = false
            ),
            pagingSourceFactory = {
                notificationDao.getPagedApps(
                    query = cleanQuery,
                    onlyFavorites = onlyFavorites,
                    favoritePackages = safeFavorites
                )
            }
        ).flow
    }

    fun getPagedConversationsForApp(
        packageName: String,
        query: String = "",
        newestFirst: Boolean = true,
        pageSize: Int = 30
    ): Flow<PagingData<ConversationGroupSummary>> {
        val cleanQuery = query.trim()
        return Pager(
            config = PagingConfig(
                pageSize = pageSize,
                initialLoadSize = pageSize + 10,
                prefetchDistance = 10,
                enablePlaceholders = false
            ),
            pagingSourceFactory = {
                if (newestFirst) {
                    notificationDao.getPagedConversationsForAppDesc(
                        packageName = packageName,
                        query = cleanQuery
                    )
                } else {
                    notificationDao.getPagedConversationsForAppAsc(
                        packageName = packageName,
                        query = cleanQuery
                    )
                }
            }
        ).flow
    }

    suspend fun getFilteredNotificationsOnce(
        query: String = "",
        type: NotificationType? = null,
        packageName: String? = null,
        conversationId: String? = null,
        sender: String? = null,
        minTimestamp: Long? = null,
        maxTimestamp: Long? = null
    ): List<NotificationItem> {
        return notificationDao.getFilteredNotificationsOnce(
            query = query.trim(),
            type = type?.name,
            packageName = packageName,
            conversationId = conversationId,
            sender = sender,
            minTimestamp = minTimestamp,
            maxTimestamp = maxTimestamp
        ).map { it.toDomain() }
    }

    fun searchNotifications(query: String): Flow<List<NotificationItem>> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            return allNotifications
        }
        return notificationDao.searchNotificationsLike(trimmed)
            .map { list -> list.map { it.toDomain() } }
    }

    fun getNotificationsByPackage(packageName: String): Flow<List<NotificationItem>> {
        return notificationDao.getNotificationsByPackage(packageName)
            .map { list -> list.map { it.toDomain() } }
    }

    fun getNotificationsByConversation(packageName: String, conversationId: String): Flow<List<NotificationItem>> {
        return notificationDao.getNotificationsByConversation(packageName, conversationId)
            .map { list -> list.map { it.toDomain() } }
    }

    suspend fun getNotificationCount(): Int {
        return notificationDao.getNotificationCount()
    }

    suspend fun getAllNotificationsOnce(): List<NotificationItem> {
        return notificationDao.getAllNotificationsWithAttachments().first().map { it.toDomain() }
    }

    suspend fun getAllAppPoliciesOnce(): List<AppPolicy> {
        return policyDao.getAllAppPolicies().first().map { it.toDomain() }
    }

    suspend fun getAllChatPoliciesOnce(): List<ChatPolicy> {
        return policyDao.getAllChatPolicies().first().map { it.toDomain() }
    }

    suspend fun getAllExclusionRulesOnce(): List<ExclusionRule> {
        return exclusionRuleDao.getAllRules().map { it.toDomain() }
    }

    suspend fun insertNotification(item: NotificationItem): Long {
        return notificationDao.insertNotification(NotificationEntity.fromDomain(item))
    }

    suspend fun insertNotificationsIfMissing(items: List<NotificationItem>): Int {
        var added = 0
        for (item in items) {
            if (notificationDao.findByFingerprint(item.fingerprint) == null) {
                notificationDao.insertNotification(NotificationEntity.fromDomain(item.copy(id = 0)))
                added++
            }
        }
        return added
    }

    suspend fun deleteById(id: Long): Int {
        return notificationDao.deleteById(id)
    }

    suspend fun deleteByIds(ids: List<Long>): Int {
        return notificationDao.deleteByIds(ids)
    }

    suspend fun deleteByPackage(packageName: String): Int {
        return notificationDao.deleteByPackage(packageName)
    }

    suspend fun deleteByConversation(packageName: String, conversationId: String): Int {
        return notificationDao.deleteByConversation(packageName, conversationId)
    }

    suspend fun deleteAll(): Int {
        return notificationDao.deleteAll()
    }

    suspend fun cleanExpired(): Int {
        return notificationDao.deleteExpired(System.currentTimeMillis())
    }

    suspend fun setAppPolicy(packageName: String, appName: String, policy: RecordingPolicy, retentionHours: Long) {
        policyDao.insertOrUpdateAppPolicy(
            AppPolicyEntity(
                packageName = packageName,
                appName = appName,
                policy = policy.name,
                retentionDurationHours = retentionHours
            )
        )
    }

    suspend fun deleteAppPolicy(packageName: String) {
        policyDao.deleteAppPolicy(packageName)
    }

    suspend fun setChatPolicy(
        packageName: String,
        conversationId: String,
        conversationName: String,
        policy: RecordingPolicy,
        retentionHours: Long
    ) {
        val id = "${packageName}_$conversationId"
        policyDao.insertOrUpdateChatPolicy(
            ChatPolicyEntity(
                id = id,
                packageName = packageName,
                conversationId = conversationId,
                conversationName = conversationName,
                policy = policy.name,
                retentionDurationHours = retentionHours
            )
        )
    }

    suspend fun deleteChatPolicy(id: String) {
        policyDao.deleteChatPolicy(id)
    }

    suspend fun addExclusionRule(
        pattern: String,
        matchType: ExclusionMatchType,
        packageName: String? = null,
        description: String = "",
        isEnabled: Boolean = true
    ): Long {
        return exclusionRuleDao.insertRule(
            ExclusionRuleEntity(
                pattern = pattern.trim(),
                matchType = matchType.name,
                packageName = packageName?.takeIf { it.isNotBlank() },
                description = description.trim(),
                isEnabled = isEnabled
            )
        )
    }

    suspend fun setExclusionRuleEnabled(id: Long, enabled: Boolean) {
        exclusionRuleDao.setRuleEnabled(id, enabled)
    }

    suspend fun deleteExclusionRule(id: Long) {
        exclusionRuleDao.deleteRule(id)
    }

    suspend fun deleteAllExclusionRules() {
        exclusionRuleDao.deleteAllRules()
    }

    suspend fun recordGap(disconnectedAt: Long, reconnectedAt: Long, reason: String = "Service Disconnected") {
        val duration = (reconnectedAt - disconnectedAt).coerceAtLeast(0)
        captureGapDao.insertGap(
            CaptureGapEntity(
                disconnectedAt = disconnectedAt,
                reconnectedAt = reconnectedAt,
                durationMs = duration,
                reason = reason
            )
        )
    }

    suspend fun clearGaps() {
        captureGapDao.clearGaps()
    }

    // Export formats
    fun exportAsText(items: List<NotificationItem>): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val builder = StringBuilder()
        builder.append("=== Notification Recorder Export (${items.size} records) ===\n\n")
        items.forEach { item ->
            val dateStr = dateFormat.format(Date(item.timestamp))
            builder.append("[$dateStr] ${item.appName} (${item.packageName})\n")
            if (!item.conversationName.isNullOrBlank()) {
                builder.append("Conversation: ${item.conversationName}\n")
            }
            if (!item.sender.isNullOrBlank()) {
                builder.append("Sender: ${item.sender}\n")
            }
            builder.append("Title: ${item.title}\n")
            builder.append("Text: ${item.text}\n")
            builder.append("Type: ${item.type.name} | Policy: ${item.retentionType.name}\n")
            builder.append("--------------------------------------------------\n")
        }
        return builder.toString()
    }

    fun exportAsCsv(items: List<NotificationItem>): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val builder = StringBuilder()
        builder.append("ID,Timestamp,Date,App Name,Package,Conversation,Sender,Title,Text,Type,Policy\n")
        items.forEach { item ->
            val dateStr = dateFormat.format(Date(item.timestamp))
            builder.append(item.id).append(",")
            builder.append(item.timestamp).append(",")
            builder.append(escapeCsv(dateStr)).append(",")
            builder.append(escapeCsv(item.appName)).append(",")
            builder.append(escapeCsv(item.packageName)).append(",")
            builder.append(escapeCsv(item.conversationName ?: "")).append(",")
            builder.append(escapeCsv(item.sender ?: "")).append(",")
            builder.append(escapeCsv(item.title)).append(",")
            builder.append(escapeCsv(item.text)).append(",")
            builder.append(escapeCsv(item.type.name)).append(",")
            builder.append(escapeCsv(item.retentionType.name)).append("\n")
        }
        return builder.toString()
    }

    fun exportAsJson(items: List<NotificationItem>): String {
        val jsonArray = JSONArray()
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        items.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("timestamp", item.timestamp)
            obj.put("formattedDate", dateFormat.format(Date(item.timestamp)))
            obj.put("appName", item.appName)
            obj.put("packageName", item.packageName)
            obj.put("title", item.title)
            obj.put("text", item.text)
            obj.put("sender", item.sender ?: JSONObject.NULL)
            obj.put("conversationId", item.conversationId ?: JSONObject.NULL)
            obj.put("conversationName", item.conversationName ?: JSONObject.NULL)
            obj.put("type", item.type.name)
            obj.put("policy", item.retentionType.name)
            obj.put("fingerprint", item.fingerprint)
            jsonArray.put(obj)
        }
        return jsonArray.toString(2)
    }

    private fun escapeCsv(value: String): String {
        val replaced = value.replace("\"", "\"\"")
        return "\"$replaced\""
    }
}
