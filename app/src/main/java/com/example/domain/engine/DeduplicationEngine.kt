package com.example.domain.engine

import java.security.MessageDigest
import java.util.Collections
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.concurrent.ConcurrentHashMap

class DeduplicationEngine(
    private val maxCacheSize: Int = 500,
    private val timeWindowMs: Long = 3000L
) {
    // In-memory LRU cache of recent fingerprints to prevent re-inserting update churn
    private val recentFingerprints = Collections.synchronizedMap(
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

    // Tracks previously seen message lines per package+conversation for cumulative messaging style extraction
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
        val normalizedPkg = packageName.trim().lowercase()
        val normalizedConv = conversationId?.trim()?.lowercase() ?: ""
        val normalizedSender = sender?.trim()?.lowercase() ?: ""
        val normalizedTitle = title?.trim()?.lowercase() ?: ""
        val normalizedText = content.trim().lowercase()

        // Group timestamps within time window if content is identical to catch fast update churn,
        // while preserving genuinely new identical messages sent in a later time bucket.
        val timeBucket = timestamp / timeWindowMs
        val seqPart = messageSequence?.let { "|$it" } ?: ""

        val raw = "$normalizedPkg|$normalizedConv|$normalizedSender|$normalizedTitle|$normalizedText|$timeBucket$seqPart"
        return sha256(raw)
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
        maxUpdateChurnMs: Long = 30_000L
    ): Boolean {
        val normalized = content.trim().lowercase()
        val previous = lastByNotificationKey[notificationKey] ?: return false
        val sameText = previous.first == normalized
        val elapsed = timestamp - previous.second
        return sameText && elapsed in 0L..maxUpdateChurnMs
    }

    fun recordNotificationKeyState(notificationKey: String, content: String, timestamp: Long) {
        lastByNotificationKey[notificationKey] = Pair(content.trim().lowercase(), timestamp)
    }

    fun isInMemoryDuplicate(fingerprint: String): Boolean {
        return recentFingerprints.containsKey(fingerprint)
    }

    fun registerFingerprint(fingerprint: String, timestamp: Long = System.currentTimeMillis()) {
        recentFingerprints[fingerprint] = timestamp
    }

    /**
     * Extracts novel message lines if a messaging app posts cumulative text
     * Example:
     * Call 1: "Hello" -> returns ["Hello"]
     * Call 2: "Hello\nHow are you?" -> returns ["How are you?"]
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

        val key = "$packageName:${conversationId ?: "default"}"
        val seen = recentConversationLines.getOrPut(key) { Collections.synchronizedSet(LinkedHashSet()) }

        val novel = lines.filter { line -> !seen.contains(line) }
        lines.forEach { seen.add(it) }

        return if (novel.isNotEmpty()) novel else emptyList()
    }

    fun clearCache() {
        recentFingerprints.clear()
        lastByNotificationKey.clear()
        recentConversationLines.clear()
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
