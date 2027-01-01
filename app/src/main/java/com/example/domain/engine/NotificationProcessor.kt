package com.example.domain.engine

import android.app.Notification
import android.app.Person
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import com.example.data.local.dao.AttachmentDao
import com.example.data.local.dao.ExclusionRuleDao
import com.example.data.local.dao.NotificationDao
import com.example.data.local.dao.PolicyDao
import com.example.data.local.entity.NotificationEntity
import com.example.data.media.MediaCandidate
import com.example.data.media.MediaCaptureManager
import com.example.data.repository.PreferencesRepository
import com.example.domain.model.ExclusionRule
import com.example.domain.model.MediaAttachment
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationType
import com.example.domain.model.RecordingPolicy
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

class NotificationProcessor(
    private val context: Context,
    private val notificationDao: NotificationDao,
    private val policyDao: PolicyDao,
    private val exclusionRuleDao: ExclusionRuleDao,
    private val preferencesRepository: PreferencesRepository,
    val deduplicationEngine: DeduplicationEngine = DeduplicationEngine(),
    val progressTracker: ProgressTracker = ProgressTracker(),
    private val attachmentDao: AttachmentDao? = null,
    private val mediaCaptureManager: MediaCaptureManager? = null
) {

    data class ExtractedMessage(
        val text: String,
        val sender: String? = null,
        val timestamp: Long? = null
    )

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
        val isGroupSummary: Boolean = false,
        val progress: Int = 0,
        val progressMax: Int = 0,
        val isIndeterminate: Boolean = false,
        val rawMessages: List<String> = emptyList(),
        val structuredMessages: List<ExtractedMessage> = emptyList(),
        val channelId: String? = null,
        val tag: String? = null,
        val mediaCandidates: List<MediaCandidate> = emptyList()
    )

    companion object {
        private val INVISIBLE_CHARS_REGEX = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]")
        private val NBSP_REGEX = Regex("[\\u00A0\\u202F\\u2007]")

        fun normalizeText(raw: String): String {
            return raw
                .replace(INVISIBLE_CHARS_REGEX, "")
                .replace(NBSP_REGEX, " ")
                .trim()
        }

        // Common group summary / placeholder patterns emitted by WhatsApp, Telegram, Gmail, etc.
        private val SUMMARY_PATTERNS = listOf(
            Pattern.compile("^\\d+\\s+new\\s+messages?\\b.*", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^\\d+\\s+messages?\\s+(from|in|across)\\s+\\d+\\s+(chats?|conversations?|groups?|senders?|people|contacts?).*", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^\\d+\\s+messages?\\s+from\\s+.+", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^\\d+\\s+messages?$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^\\d+\\s+unread\\s+messages?\\b.*", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^\\d+\\s+nouveaux?\\s+messages?\\b.*", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^\\d+\\s+messages?\\s+(de|dans)\\s+\\d+\\s+(discussions?|conversations?|groupes?).*", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^checking\\s+for\\s+(new\\s+)?messages?\\.{0,3}$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^syncing\\s+messages?\\.{0,3}$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^waiting\\s+for\\s+this\\s+message.*", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^\\d+\\s+notifications?$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^you\\s+have\\s+\\d+\\s+new\\s+messages?\\.?$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^running\\s+in\\s+the\\s+background\\.?$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^.+\\s+is\\s+running\\.?$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^tap\\s+for\\s+more\\s+info\\.?$", Pattern.CASE_INSENSITIVE)
        )

        fun isSummaryText(text: String, title: String, appName: String): Boolean {
            val trimmedText = normalizeText(text)
            val trimmedTitle = normalizeText(title)
            val cleanApp = normalizeText(appName)
            if (trimmedText.isEmpty()) return false
            if (SUMMARY_PATTERNS.any { it.matcher(trimmedText).matches() }) {
                return true
            }
            // Redundant app-name-only summary like title="WhatsApp", text="3 messages from 3 chats"
            if (trimmedTitle.equals(cleanApp, ignoreCase = true) &&
                trimmedText.matches(Regex("^\\d+\\s+(new\\s+)?messages?\\b.*", RegexOption.IGNORE_CASE))
            ) {
                return true
            }
            return false
        }

        /**
         * Returns true for redundant summary notifications (e.g. "3 messages from 3 chats")
         * and empty app-name-only notifications (e.g. title="WhatsApp", text="").
         */
        fun isRedundantSummaryOrEmpty(item: NotificationItem): Boolean {
            val cleanTitle = normalizeText(item.title)
            val cleanText = normalizeText(item.text)
            val cleanApp = normalizeText(item.appName)
            if (isSummaryText(cleanText, cleanTitle, cleanApp)) {
                return true
            }
            if (cleanText.isEmpty() && (cleanTitle.isEmpty() || cleanTitle.equals(cleanApp, ignoreCase = true))) {
                return true
            }
            return false
        }

        /**
         * Strips redundant leading app-name prefixes (e.g. "WhatsApp: Alice" -> "Alice")
         * and avoids repeating the app name as sender when a real sender exists.
         */
        fun cleanSenderOrTitle(raw: String?, appName: String): String? {
            if (raw.isNullOrBlank()) return null
            var cleaned = normalizeText(raw)
            val prefixColon = "$appName:"
            val prefixDash = "$appName -"
            if (cleaned.startsWith(prefixColon, ignoreCase = true)) {
                cleaned = cleaned.substring(prefixColon.length).trim()
            } else if (cleaned.startsWith(prefixDash, ignoreCase = true)) {
                cleaned = cleaned.substring(prefixDash.length).trim()
            }
            if (cleaned.equals(appName, ignoreCase = true)) {
                return null
            }
            return cleaned.takeIf { it.isNotBlank() }
        }
    }

    /**
     * Parse a live StatusBarNotification into clean structured fields,
     * preferring MessagingStyle extras for accurate sender, conversation, and per-message timestamps.
     */
    @Suppress("DEPRECATION")
    fun parseStatusBarNotification(sbn: StatusBarNotification): ParsedNotification {
        val packageName = sbn.packageName ?: "unknown"
        val notification = sbn.notification
        val extras = notification?.extras ?: Bundle()

        val appName = getAppName(packageName)
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()
            ?: ""

        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
            ?: ""

        val isGroupSummary = (notification?.flags ?: 0) and Notification.FLAG_GROUP_SUMMARY != 0
        val isOngoing = (notification?.flags ?: 0) and Notification.FLAG_ONGOING_EVENT != 0

        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?.takeIf { it.isNotBlank() }

        val messagingPerson = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            (extras.getParcelable(Notification.EXTRA_MESSAGING_PERSON) as? Person)?.name?.toString()
                ?: extras.getCharSequence(Notification.EXTRA_MESSAGING_PERSON)?.toString()
        } else {
            extras.getCharSequence(Notification.EXTRA_MESSAGING_PERSON)?.toString()
        }

        // Extract structured messages from MessagingStyle EXTRA_MESSAGES
        val structuredMessages = mutableListOf<ExtractedMessage>()
        val rawMessages = mutableListOf<String>()
        val messagesBundleArray = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (messagesBundleArray != null) {
            for (item in messagesBundleArray) {
                if (item is Bundle) {
                    val msgText = item.getCharSequence("text")?.toString()?.trim()
                    if (!msgText.isNullOrBlank()) {
                        val msgSender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            (item.getParcelable("sender_person") as? Person)?.name?.toString()
                                ?: item.getCharSequence("sender")?.toString()
                        } else {
                            item.getCharSequence("sender")?.toString()
                        }?.let { cleanSenderOrTitle(it, appName) }
                        val msgTime = item.getLong("time", 0L).takeIf { it > 0L }
                        structuredMessages.add(ExtractedMessage(msgText, msgSender, msgTime))
                        rawMessages.add(msgText)
                    }
                }
            }
        }

        val cleanedTitle = cleanSenderOrTitle(rawTitle, appName)
        val senderFromMessage = structuredMessages.lastOrNull()?.sender
        val resolvedSender = cleanSenderOrTitle(senderFromMessage, appName)
            ?: cleanSenderOrTitle(messagingPerson, appName)
            ?: cleanedTitle

        val conversationName = cleanSenderOrTitle(conversationTitle, appName)
            ?: resolvedSender

        val shortcutId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && notification != null) {
            notification.shortcutId?.takeIf { it.isNotBlank() }
        } else {
            null
        }

        val conversationId = shortcutId
            ?: conversationTitle
            ?: if (structuredMessages.isNotEmpty() || messagingPerson != null) conversationName else null

        val displayTitle = conversationName
            ?: cleanedTitle
            ?: resolvedSender
            ?: rawTitle.ifBlank { appName }

        val progress = extras.getInt(Notification.EXTRA_PROGRESS, 0)
        val progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val isIndeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)

        val timestamp = if (notification?.`when` != null && notification.`when` > 0) {
            notification.`when`
        } else {
            sbn.postTime
        }

        val channelId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notification?.channelId
        } else {
            null
        }
        val mediaCandidates = MediaCaptureManager.extractCandidates(notification)

        return ParsedNotification(
            packageName = packageName,
            appName = appName,
            notificationKey = sbn.key ?: "${packageName}_${sbn.id}",
            timestamp = timestamp,
            title = displayTitle,
            text = text,
            sender = resolvedSender,
            conversationId = conversationId,
            conversationName = conversationName,
            isOngoing = isOngoing,
            isGroupSummary = isGroupSummary,
            progress = progress,
            progressMax = progressMax,
            isIndeterminate = isIndeterminate,
            rawMessages = rawMessages,
            structuredMessages = structuredMessages,
            channelId = channelId,
            tag = sbn.tag,
            mediaCandidates = mediaCandidates
        )
    }

    /**
     * Process parsed notification through smart summary filtering, custom exclusion rules,
     * progress deduplication, policy resolution, update-churn deduplication, and Room storage.
     */
    suspend fun processNotification(parsed: ParsedNotification): List<NotificationItem> {
        // -1. Completely ignore screenshot-generated notifications from Android/System UI
        if (ScreenshotExclusionFilter.isScreenshotNotification(
                packageName = parsed.packageName,
                channelId = parsed.channelId,
                tag = parsed.tag,
                title = parsed.title,
                text = parsed.text
            )
        ) {
            return emptyList()
        }

        // 0. Smart filtering: drop group summary placeholders & "3 messages from 2 chats" noise
        val hasStructured = parsed.structuredMessages.isNotEmpty() || parsed.rawMessages.isNotEmpty()
        val hasMedia = parsed.mediaCandidates.isNotEmpty()
        if (parsed.isGroupSummary && (!hasStructured || isSummaryText(parsed.text, parsed.title, parsed.appName))) {
            return emptyList()
        }
        if (!hasStructured && !hasMedia && isSummaryText(parsed.text, parsed.title, parsed.appName)) {
            return emptyList()
        }
        if (!hasStructured && !hasMedia && normalizeText(parsed.text).isEmpty() &&
            (normalizeText(parsed.title).isEmpty() || normalizeText(parsed.title).equals(normalizeText(parsed.appName), ignoreCase = true))
        ) {
            return emptyList()
        }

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
            return emptyList()
        }

        // 2. Classify Type
        val pkgLower = parsed.packageName.lowercase()
        val type = when {
            isProgress -> NotificationType.PROGRESS
            parsed.conversationId != null || hasStructured ||
                pkgLower.contains("message") || pkgLower.contains("whatsapp") ||
                pkgLower.contains("telegram") || pkgLower.contains("signal") ||
                pkgLower.contains("viber") || pkgLower.contains("discord") ||
                pkgLower.contains("slack") || pkgLower.contains("messenger") -> NotificationType.MESSAGING
            pkgLower == "android" || pkgLower.startsWith("com.android") ||
                pkgLower.startsWith("com.google.android.gms") -> NotificationType.SYSTEM
            else -> NotificationType.STANDARD
        }

        // 3. Resolve Recording Policy (Chat override -> App policy -> Default policy)
        val (policy, retentionHours) = resolvePolicy(parsed.packageName, parsed.conversationId)
        if (policy == RecordingPolicy.IGNORE) {
            return emptyList()
        }

        // 4. Load enabled custom exclusion rules once per notification
        val enabledRules: List<ExclusionRule> = exclusionRuleDao.getEnabledRules().map { it.toDomain() }

        val expiresAt = if (policy == RecordingPolicy.TEMPORARY) {
            parsed.timestamp + (retentionHours * 3600 * 1000L)
        } else {
            null
        }

        // 5. Extract logical messages preserving per-message sender & timestamp when available
        val candidates: List<ExtractedMessage> = when {
            parsed.structuredMessages.isNotEmpty() -> parsed.structuredMessages
            parsed.rawMessages.isNotEmpty() -> parsed.rawMessages.map {
                ExtractedMessage(text = it, sender = parsed.sender, timestamp = parsed.timestamp)
            }
            type == NotificationType.MESSAGING && parsed.text.contains("\n") -> {
                val novel = deduplicationEngine.extractNovelMessages(
                    parsed.packageName,
                    parsed.conversationId,
                    parsed.text
                )
                novel.map { ExtractedMessage(text = it, sender = parsed.sender, timestamp = parsed.timestamp) }
            }
            else -> listOf(ExtractedMessage(text = parsed.text, sender = parsed.sender, timestamp = parsed.timestamp))
        }

        val insertedItems = mutableListOf<NotificationItem>()
        val batchOccurrenceCounts = HashMap<String, Int>()
        val normalizedCandidateTextCache = HashMap<String, List<com.example.data.local.entity.NotificationEntity>>()

        candidates.forEach { candidate ->
            val msgTimestamp = candidate.timestamp ?: parsed.timestamp
            val msgSender = cleanSenderOrTitle(candidate.sender, parsed.appName) ?: parsed.sender
            val finalTitle = cleanSenderOrTitle(parsed.title, parsed.appName)
                ?: msgSender
                ?: parsed.conversationName
                ?: parsed.title

            val finalText = when {
                type == NotificationType.PROGRESS && candidate.text.isBlank() -> {
                    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msgTimestamp))
                    "Operation started at $timeStr"
                }
                candidate.text.isBlank() && hasMedia -> "📎 Media attachment"
                else -> candidate.text
            }

            if (finalTitle.isBlank() && finalText.isBlank()) {
                return@forEach
            }

            // Skip individual summary lines inside multi-line notifications
            if (isSummaryText(finalText, finalTitle, parsed.appName)) {
                return@forEach
            }

            // Check custom exclusion rules (keyword, exact match, regex)
            if (ExclusionRuleMatcher.matchesAny(enabledRules, parsed.packageName, finalTitle, finalText, msgSender) != null) {
                return@forEach
            }

            // Suppress update repost churn for single-body notifications on the exact same key
            if (candidates.size == 1 && !hasStructured &&
                deduplicationEngine.isNotificationUpdateChurn(parsed.notificationKey, finalText, msgTimestamp)
            ) {
                return@forEach
            }

            // Stable occurrence index only when the exact same message appears multiple times
            // in the SAME notification batch (prevents EXTRA_MESSAGES shift from duplicating old rows).
            val batchSig = "${DeduplicationEngine.contentSignature(parsed.packageName, parsed.conversationId, msgSender, finalTitle, finalText)}|${msgTimestamp / 3000L}"
            val occurrenceIndex = batchOccurrenceCounts.getOrDefault(batchSig, 0)
            batchOccurrenceCounts[batchSig] = occurrenceIndex + 1
            val stableSeq = if (occurrenceIndex > 0) occurrenceIndex else null

            // Fast sliding-window near-duplicate check in memory (single-message reposts / boundary splits)
            if (stableSeq == null &&
                deduplicationEngine.isNearDuplicateInMemory(
                    packageName = parsed.packageName,
                    conversationId = parsed.conversationId,
                    sender = msgSender,
                    title = finalTitle,
                    content = finalText,
                    timestamp = msgTimestamp
                )
            ) {
                return@forEach
            }

            val fingerprint = deduplicationEngine.computeFingerprint(
                packageName = parsed.packageName,
                conversationId = parsed.conversationId,
                sender = msgSender,
                title = finalTitle,
                content = finalText,
                timestamp = msgTimestamp,
                messageSequence = stableSeq
            )

            if (deduplicationEngine.isInMemoryDuplicate(fingerprint)) {
                return@forEach
            }

            val existing = notificationDao.findByFingerprint(fingerprint)
            if (existing != null) {
                deduplicationEngine.registerFingerprint(fingerprint, msgTimestamp)
                deduplicationEngine.recordContentSignature(parsed.packageName, parsed.conversationId, msgSender, finalTitle, finalText, msgTimestamp)
                // If an updated notification carries newly accessible media, capture & attach it without duplicating the notification row
                if (hasMedia && mediaCaptureManager != null) {
                    mediaCaptureManager.captureAndSaveAttachments(existing.id, parsed.mediaCandidates, msgTimestamp)
                }
                return@forEach
            }

            // DB-backed sliding-window check (handles restarts, bucket boundaries, and MessagingStyle reposts)
            if (stableSeq == null) {
                val windowKey = "${parsed.packageName}|${msgTimestamp / 5000L}"
                val recentInDb = normalizedCandidateTextCache.getOrPut(windowKey) {
                    notificationDao.getRecentByPackageInWindow(
                        packageName = parsed.packageName,
                        minTimestamp = msgTimestamp - DeduplicationEngine.DEFAULT_NEAR_DUPLICATE_WINDOW_MS,
                        maxTimestamp = msgTimestamp + DeduplicationEngine.DEFAULT_NEAR_DUPLICATE_WINDOW_MS
                    )
                }
                val normText = DeduplicationEngine.normalizeForDedup(finalText)
                val normSenderOrTitle = DeduplicationEngine.normalizeForDedup(msgSender ?: finalTitle)
                val dbNearMatch = recentInDb.firstOrNull { row ->
                    DeduplicationEngine.normalizeForDedup(row.text) == normText &&
                        DeduplicationEngine.normalizeForDedup(row.sender ?: row.title) == normSenderOrTitle &&
                        kotlin.math.abs(row.timestamp - msgTimestamp) <= DeduplicationEngine.DEFAULT_NEAR_DUPLICATE_WINDOW_MS
                }
                if (dbNearMatch != null) {
                    deduplicationEngine.registerFingerprint(fingerprint, msgTimestamp)
                    deduplicationEngine.recordContentSignature(parsed.packageName, parsed.conversationId, msgSender, finalTitle, finalText, msgTimestamp)
                    if (hasMedia && mediaCaptureManager != null) {
                        mediaCaptureManager.captureAndSaveAttachments(dbNearMatch.id, parsed.mediaCandidates, msgTimestamp)
                    }
                    return@forEach
                }
            }

            val item = NotificationItem(
                packageName = parsed.packageName,
                appName = parsed.appName,
                notificationKey = parsed.notificationKey,
                timestamp = msgTimestamp,
                title = finalTitle,
                text = finalText,
                sender = msgSender,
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

            // Immediately extract and save attached image/video files into app-private storage
            val capturedAttachments: List<MediaAttachment> = if (hasMedia && mediaCaptureManager != null) {
                mediaCaptureManager.captureAndSaveAttachments(newId, parsed.mediaCandidates, msgTimestamp)
            } else {
                emptyList()
            }

            val insertedItem = item.copy(id = newId, attachments = capturedAttachments)

            deduplicationEngine.registerFingerprint(fingerprint, msgTimestamp)
            deduplicationEngine.recordContentSignature(parsed.packageName, parsed.conversationId, msgSender, finalTitle, finalText, msgTimestamp)
            if (candidates.size == 1 && !hasStructured) {
                deduplicationEngine.recordNotificationKeyState(parsed.notificationKey, finalText, msgTimestamp)
            }
            preferencesRepository.setLastNotificationTimestamp(msgTimestamp)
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
        if (!conversationId.isNullOrBlank()) {
            val chatPolicy = policyDao.getChatPolicy(packageName, conversationId)
            if (chatPolicy != null) {
                return Pair(RecordingPolicy.fromString(chatPolicy.policy), chatPolicy.retentionDurationHours)
            }
        }

        val appPolicy = policyDao.getAppPolicy(packageName)
        if (appPolicy != null) {
            return Pair(RecordingPolicy.fromString(appPolicy.policy), appPolicy.retentionDurationHours)
        }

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
