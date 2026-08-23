package com.example.domain.engine

import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import com.example.data.local.dao.NotificationDao
import com.example.data.local.dao.PolicyDao
import com.example.data.local.entity.NotificationEntity
import com.example.data.repository.PreferencesRepository
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationType
import com.example.domain.model.RecordingPolicy
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NotificationProcessor(
    private val context: Context,
    private val notificationDao: NotificationDao,
    private val policyDao: PolicyDao,
    private val preferencesRepository: PreferencesRepository,
    val deduplicationEngine: DeduplicationEngine = DeduplicationEngine(),
    val progressTracker: ProgressTracker = ProgressTracker()
) {

    data class ParsedNotification(
        val packageName: String,
        val appName: String,
        val notificationKey: String,
        val timestamp: Long,
        val title: String,
        val text: String,
        val sender: String? = null,
        val conversationId: String? = null,
        val conversationName: String? = null,
        val isOngoing: Boolean = false,
        val progress: Int = 0,
        val progressMax: Int = 0,
        val isIndeterminate: Boolean = false,
        val rawMessages: List<String> = emptyList()
    )

    /**
     * Parse a live StatusBarNotification into standard fields
     */
    fun parseStatusBarNotification(sbn: StatusBarNotification): ParsedNotification {
        val packageName = sbn.packageName ?: "unknown"
        val notification = sbn.notification
        val extras = notification?.extras ?: Bundle()

        val appName = getAppName(packageName)
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()
            ?: appName

        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
            ?: ""

        val sender = extras.getCharSequence(Notification.EXTRA_MESSAGING_PERSON)?.toString()
            ?: extras.getString(Notification.EXTRA_TITLE)

        val conversationId = extras.getString(Notification.EXTRA_CONVERSATION_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && notification != null) notification.shortcutId else null

        val conversationName = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?: sender

        val progress = extras.getInt(Notification.EXTRA_PROGRESS, 0)
        val progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val isIndeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val isOngoing = (notification?.flags ?: 0) and Notification.FLAG_ONGOING_EVENT != 0

        // Check if there are individual messages in extras
        val rawMessages = mutableListOf<String>()
        val messagesBundleArray = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (messagesBundleArray != null) {
            for (item in messagesBundleArray) {
                if (item is Bundle) {
                    val msgText = item.getCharSequence("text")?.toString()
                    if (!msgText.isNullOrBlank()) {
                        rawMessages.add(msgText)
                    }
                }
            }
        }

        val timestamp = if (notification?.`when` != null && notification.`when` > 0) {
            notification.`when`
        } else {
            sbn.postTime
        }

        return ParsedNotification(
            packageName = packageName,
            appName = appName,
            notificationKey = sbn.key ?: "${packageName}_${sbn.id}",
            timestamp = timestamp,
            title = title,
            text = text,
            sender = sender,
            conversationId = conversationId,
            conversationName = conversationName,
            isOngoing = isOngoing,
            progress = progress,
            progressMax = progressMax,
            isIndeterminate = isIndeterminate,
            rawMessages = rawMessages
        )
    }

    /**
     * Process parsed notification through classification, progress filter, deduplication, policy resolution, and storage.
     * Returns the list of successfully inserted items (empty if ignored or duplicate).
     */
    suspend fun processNotification(parsed: ParsedNotification): List<NotificationItem> {
        // 1. Evaluate Progress / Download filtering
        val (isProgress, shouldRecordProgress) = progressTracker.evaluateProgress(
            packageName = parsed.packageName,
            notificationKey = parsed.notificationKey,
            title = parsed.title,
            text = parsed.text,
            progress = parsed.progress,
            progressMax = parsed.progressMax,
            isIndeterminate = parsed.isIndeterminate,
            isOngoing = parsed.isOngoing
        )

        if (isProgress && !shouldRecordProgress) {
            // Drop subsequent updates for this active progress operation
            return emptyList()
        }

        // 2. Classify Type
        val type = when {
            isProgress -> NotificationType.PROGRESS
            parsed.conversationId != null || parsed.rawMessages.isNotEmpty() || parsed.packageName.contains("message") || parsed.packageName.contains("whatsapp") || parsed.packageName.contains("telegram") || parsed.packageName.contains("signal") -> NotificationType.MESSAGING
            parsed.packageName.startsWith("android") || parsed.packageName.startsWith("com.android") || parsed.packageName.startsWith("com.google.android.gms") -> NotificationType.SYSTEM
            else -> NotificationType.STANDARD
        }

        // 3. Resolve Recording Policy (Chat override -> App policy -> Default policy)
        val policyInfo = resolvePolicy(parsed.packageName, parsed.conversationId)
        if (policyInfo.first == RecordingPolicy.IGNORE) {
            return emptyList()
        }

        val policy = policyInfo.first
        val retentionHours = policyInfo.second
        val expiresAt = if (policy == RecordingPolicy.TEMPORARY) {
            parsed.timestamp + (retentionHours * 3600 * 1000L)
        } else {
            null
        }

        // 4. Extract logical messages (e.g., A -> A+B -> A+B+C deduplication)
        val candidateTexts: List<String> = if (parsed.rawMessages.isNotEmpty()) {
            parsed.rawMessages
        } else if (type == NotificationType.MESSAGING && parsed.text.contains("\n")) {
            deduplicationEngine.extractNovelMessages(parsed.packageName, parsed.conversationId, parsed.text)
        } else {
            listOf(parsed.text)
        }

        val insertedItems = mutableListOf<NotificationItem>()

        for (candidateText in candidateTexts) {
            // For progress operations, annotate the initial text with start time if clean
            val finalText = if (type == NotificationType.PROGRESS && candidateText.isBlank()) {
                val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(parsed.timestamp))
                "Operation started at $timeStr"
            } else {
                candidateText
            }

            if (parsed.title.isBlank() && finalText.isBlank()) {
                continue
            }

            val fingerprint = deduplicationEngine.computeFingerprint(
                packageName = parsed.packageName,
                conversationId = parsed.conversationId,
                sender = parsed.sender,
                title = parsed.title,
                content = finalText,
                timestamp = parsed.timestamp
            )

            // In-memory duplicate check
            if (deduplicationEngine.isInMemoryDuplicate(fingerprint)) {
                continue
            }

            // Database duplicate check
            val existing = notificationDao.findByFingerprint(fingerprint)
            if (existing != null) {
                deduplicationEngine.registerFingerprint(fingerprint, parsed.timestamp)
                continue
            }

            val item = NotificationItem(
                packageName = parsed.packageName,
                appName = parsed.appName,
                notificationKey = parsed.notificationKey,
                timestamp = parsed.timestamp,
                title = parsed.title,
                text = finalText,
                sender = parsed.sender,
                conversationId = parsed.conversationId,
                conversationName = parsed.conversationName,
                type = type,
                fingerprint = fingerprint,
                retentionType = policy,
                expiresAt = expiresAt,
                isOngoing = parsed.isOngoing
            )

            val entity = NotificationEntity.fromDomain(item)
            val newId = notificationDao.insertNotification(entity)
            val insertedItem = item.copy(id = newId)

            deduplicationEngine.registerFingerprint(fingerprint, parsed.timestamp)
            preferencesRepository.setLastNotificationTimestamp(parsed.timestamp)
            insertedItems.add(insertedItem)
        }

        return insertedItems
    }

    fun onNotificationRemoved(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        val key = sbn.key ?: return
        progressTracker.onNotificationRemoved(pkg, key)
    }

    private suspend fun resolvePolicy(
        packageName: String,
        conversationId: String?
    ): Pair<RecordingPolicy, Long> {
        // 1. Chat override
        if (!conversationId.isNullOrBlank()) {
            val chatPolicy = policyDao.getChatPolicy(packageName, conversationId)
            if (chatPolicy != null) {
                return Pair(RecordingPolicy.fromString(chatPolicy.policy), chatPolicy.retentionDurationHours)
            }
        }

        // 2. App policy
        val appPolicy = policyDao.getAppPolicy(packageName)
        if (appPolicy != null) {
            return Pair(RecordingPolicy.fromString(appPolicy.policy), appPolicy.retentionDurationHours)
        }

        // 3. Global default policy
        val defaultPolicy = preferencesRepository.defaultPolicyFlow.first()
        val defaultHours = preferencesRepository.defaultRetentionHoursFlow.first()
        return Pair(defaultPolicy, defaultHours)
    }

    private fun getAppName(packageName: String): String {
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }
}
