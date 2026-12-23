package com.example.domain.engine

import com.example.domain.model.NotificationItem
import java.security.MessageDigest
import java.util.Collections
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class DeduplicationEngine(
    private val maxCacheSize: Int = 500,
    private val timeWindowMs: Long = 3000L
) {
    companion object {
        private val INVISIBLE_CHARS_REGEX = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]")
        private val MULTI_WHITESPACE_REGEX = Regex("\\s+")
        private const val MAX_CONVERSATION_LINES = 200
        const val DEFAULT_NEAR_DUPLICATE_WINDOW_MS = 5_000L
        const val DEFAULT_UPDATE_CHURN_WINDOW_MS = 30_000L

        /**
         * Canonical text normalization for deduplication: removes invisible Unicode bidi/zero-width
         * marks, normalizes non-breaking spaces, collapses whitespace, trims, and lowercases.
         */
        fun normalizeForDedup(raw: String?): String {
            if (raw.isNullOrEmpty()) return ""
            return raw
                .replace(INVISIBLE_CHARS_REGEX, "")
                .replace('\u00A0', ' ')
                .replace('\u202F', ' ')
                .replace('\u2007', ' ')
                .replace(MULTI_WHITESPACE_REGEX, " ")
                .trim()
                .lowercase()
        }

        /**
         * Builds a stable content identity key independent of timestamp, bucket, or array index.
         */
        fun contentSignature(
            packageName: String,
            conversationId: String?,
            sender: String?,
            title: String?,
            content: String
        ): String {
            return buildString {
                append(normalizeForDedup(packageName))
                append('|')
                append(normalizeForDedup(conversationId))
                append('|')
                append(normalizeForDedup(sender))
                append('|')
                append(normalizeForDedup(title))
                append('|')
                append(normalizeForDedup(content))
            }
        }

        /**
         * Collapses duplicate records already persisted in the database without hiding genuinely
         * new identical messages sent later (outside [nearWindowMs] / [keyChurnWindowMs]).
         * Preserves the caller's ordering.
         */
        fun deduplicateForDisplay(
            items: List<NotificationItem>,
            nearWindowMs: Long = DEFAULT_NEAR_DUPLICATE_WINDOW_MS,
            keyChurnWindowMs: Long = DEFAULT_UPDATE_CHURN_WINDOW_MS
        ): List<NotificationItem> {
            if (items.size <= 1) return items

            // Evaluate oldest -> newest so the earliest genuine occurrence is kept
            val indexed = items.withIndex().sortedBy { it.value.timestamp }
            val keptOriginalIndices = HashSet<Int>(items.size)
            val seenFingerprints = HashSet<String>(items.size)
            val lastBySignature = HashMap<String, Long>()
            val lastByNotificationKey = HashMap<String, Pair<String, Long>>()

            for ((origIndex, item) in indexed) {
                if (item.fingerprint.isNotBlank() && !seenFingerprints.add(item.fingerprint)) {
                    continue
                }

                val normText = normalizeForDedup(item.text)
                val sig = buildString {
                    append(normalizeForDedup(item.packageName))
                    append('|')
                    append(normalizeForDedup(item.conversationId))
                    append('|')
                    append(normalizeForDedup(item.sender ?: item.title))
                    append('|')
                    append(normText)
                }

                val lastSigTime = lastBySignature[sig]
                if (lastSigTime != null && abs(item.timestamp - lastSigTime) <= nearWindowMs) {
                    continue
                }

                val key = item.notificationKey
                if (key.isNotBlank()) {
                    val prevKey = lastByNotificationKey[key]
                    if (prevKey != null &&
                        prevKey.first == normText &&
                        abs(item.timestamp - prevKey.second) <= keyChurnWindowMs
                    ) {
                        continue
                    }
                    lastByNotificationKey[key] = Pair(normText, item.timestamp)
                }

                lastBySignature[sig] = item.timestamp
                keptOriginalIndices.add(origIndex)
            }

            return items.filterIndexed { index, _ -> index in keptOriginalIndices }
        }
    }

    // In-memory LRU cache of recent fingerprints to prevent re-inserting update churn
    private val recentFingerprints = Collections.synchronizedMap(
        object : LinkedHashMap<String, Long>(maxCacheSize, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean {
                return size > maxCacheSize
            }
        }
    )

    // Sliding-window cache of recent content signatures -> timestamp to catch bucket-boundary
    // splits (e.g., t=2999ms vs t=3001ms) and cross-key reposts (single vs grouped notifications).
    private val recentContentSignatures = Collections.synchronizedMap(
        object : LinkedHashMap<String, Long>(maxCacheSize, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean {
                return size > maxCacheSize
            }
        }
    )

    // Tracks last known (normalized text, timestamp) per active notificationKey
    // so repeated re-posts of unchanged content are suppressed while genuinely new messages pass.
    private val lastByNotificationKey = Collections.synchronizedMap(
        object : LinkedHashMap<String, Pair<String, Long>>(maxCacheSize, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<String, Long>>?): Boolean {
                return size > maxCacheSize
            }
        }
    )

    // Tracks previously seen normalized message lines per package+conversation for cumulative extraction
    private val recentConversationLines = ConcurrentHashMap<String, MutableSet<String>>()

    fun computeFingerprint(
        packageName: String,
        conversationId: String?,
        sender: String?,
        title: String?,
        content: String,
        timestamp: Long,
        messageSequence: Int? = null
    ): String {
        val normalizedPkg = normalizeForDedup(packageName)
        val normalizedConv = normalizeForDedup(conversationId)
        val normalizedSender = normalizeForDedup(sender)
        val normalizedTitle = normalizeForDedup(title)
        val normalizedText = normalizeForDedup(content)

        // Group timestamps within time window if content is identical to catch fast update churn,
        // while preserving genuinely new identical messages sent in a later time bucket.
        val timeBucket = timestamp / timeWindowMs
        val seqPart = messageSequence?.let { "|$it" } ?: ""

        val raw = "$normalizedPkg|$normalizedConv|$normalizedSender|$normalizedTitle|$normalizedText|$timeBucket$seqPart"
        return sha256(raw)
    }

    /**
     * Checks a sliding time window for an identical normalized notification regardless of bucket
     * boundaries or notificationKey changes.
     */
    fun isNearDuplicateInMemory(
        packageName: String,
        conversationId: String?,
        sender: String?,
        title: String?,
        content: String,
        timestamp: Long,
        windowMs: Long = DEFAULT_NEAR_DUPLICATE_WINDOW_MS
    ): Boolean {
        val sig = contentSignature(packageName, conversationId, sender, title, content)
        val lastTimestamp = recentContentSignatures[sig] ?: return false
        return abs(timestamp - lastTimestamp) <= windowMs
    }

    fun recordContentSignature(
        packageName: String,
        conversationId: String?,
        sender: String?,
        title: String?,
        content: String,
        timestamp: Long
    ) {
        val sig = contentSignature(packageName, conversationId, sender, title, content)
        recentContentSignatures[sig] = timestamp
    }

    /**
     * Suppresses notification update churn where the OS/app re-posts the exact same notificationKey
     * and text with a slightly newer timestamp (within [maxUpdateChurnMs]).
     * Returns true if this looks like an update repost of the same unchanged notification.
     */
    fun isNotificationUpdateChurn(
        notificationKey: String,
        content: String,
        timestamp: Long,
        maxUpdateChurnMs: Long = DEFAULT_UPDATE_CHURN_WINDOW_MS
    ): Boolean {
        val normalized = normalizeForDedup(content)
        val previous = lastByNotificationKey[notificationKey] ?: return false
        val sameText = previous.first == normalized
        val elapsed = timestamp - previous.second
        return sameText && elapsed in 0L..maxUpdateChurnMs
    }

    fun recordNotificationKeyState(notificationKey: String, content: String, timestamp: Long) {
        lastByNotificationKey[notificationKey] = Pair(normalizeForDedup(content), timestamp)
    }

    fun isInMemoryDuplicate(fingerprint: String): Boolean {
        return recentFingerprints.containsKey(fingerprint)
    }

    fun registerFingerprint(fingerprint: String, timestamp: Long = System.currentTimeMillis()) {
        recentFingerprints[fingerprint] = timestamp
    }

    /**
     * Extracts novel message lines if a messaging app posts cumulative text.
     * Uses normalized comparison so invisible bidi marks or extra spaces do not cause duplicates.
     */
    fun extractNovelMessages(
        packageName: String,
        conversationId: String?,
        rawText: String
    ): List<String> {
        if (rawText.isBlank()) return emptyList()

        val lines = rawText.split("\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (lines.isEmpty()) return emptyList()

        val key = "${normalizeForDedup(packageName)}:${normalizeForDedup(conversationId).ifEmpty { "default" }}"
        val seen = recentConversationLines.getOrPut(key) {
            Collections.synchronizedSet(
                Collections.newSetFromMap(
                    object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
                        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean {
                            return size > MAX_CONVERSATION_LINES
                        }
                    }
                )
            )
        }

        val novel = mutableListOf<String>()
        lines.forEach { line ->
            val norm = normalizeForDedup(line)
            if (norm.isNotEmpty() && !seen.contains(norm)) {
                novel.add(line)
                seen.add(norm)
            } else if (norm.isNotEmpty()) {
                seen.add(norm)
            }
        }

        return novel
    }

    fun clearCache() {
        recentFingerprints.clear()
        recentContentSignatures.clear()
        lastByNotificationKey.clear()
        recentConversationLines.clear()
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
