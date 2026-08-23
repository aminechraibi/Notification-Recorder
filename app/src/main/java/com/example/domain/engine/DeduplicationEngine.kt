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
    // In-memory LRU cache of recent fingerprints to prevent re-inserting repeats
    private val recentFingerprints = Collections.synchronizedMap(
        object : LinkedHashMap<String, Long>(maxCacheSize, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean {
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
        timestamp: Long
    ): String {
        val normalizedPkg = packageName.trim().lowercase()
        val normalizedConv = conversationId?.trim()?.lowercase() ?: ""
        val normalizedSender = sender?.trim()?.lowercase() ?: ""
        val normalizedTitle = title?.trim()?.lowercase() ?: ""
        val normalizedText = content.trim().lowercase()

        // Group timestamps within time window if content is identical to catch fast duplicates
        val timeBucket = timestamp / timeWindowMs

        val raw = "$normalizedPkg|$normalizedConv|$normalizedSender|$normalizedTitle|$normalizedText|$timeBucket"
        return sha256(raw)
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

        // If all lines were already seen, return emptyList or fallback to last line only if seen was empty
        return if (novel.isNotEmpty()) {
            novel
        } else {
            emptyList()
        }
    }

    fun clearCache() {
        recentFingerprints.clear()
        recentConversationLines.clear()
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
