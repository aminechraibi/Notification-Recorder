package com.example.domain.engine

import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

class ProgressTracker {

    data class ActiveOperation(
        val firstRecordedTime: Long,
        val originalTitle: String,
        val initialText: String
    )

    // Key: "$packageName|$notificationKey" -> ActiveOperation
    private val activeOperations = ConcurrentHashMap<String, ActiveOperation>()

    /**
     * Checks if this notification represents a progress event and whether it should be recorded.
     * Rule: Store ONLY the very first notification of a progress operation.
     * Ignore all subsequent updates for that operation.
     * Returns a Pair: (isProgress, shouldRecordFirstEvent)
     */
    fun evaluateProgress(
        packageName: String,
        notificationKey: String,
        title: String,
        text: String,
        progress: Int,
        progressMax: Int,
        isIndeterminate: Boolean,
        isOngoing: Boolean
    ): Pair<Boolean, Boolean> {
        val isProgressIndicator = progressMax > 0 || isIndeterminate || (progress in 1..100)
        val hasProgressKeywords = isProgressText(title) || isProgressText(text)
        val isProgressEvent = isProgressIndicator || (isOngoing && hasProgressKeywords)

        if (!isProgressEvent) {
            return Pair(false, true)
        }

        val opKey = "$packageName|$notificationKey"
        val existing = activeOperations[opKey]

        if (existing == null) {
            // First time seeing this progress operation -> record!
            activeOperations[opKey] = ActiveOperation(
                firstRecordedTime = System.currentTimeMillis(),
                originalTitle = title,
                initialText = text
            )
            return Pair(true, true)
        } else {
            // Already recorded the first event for this operation -> ignore updates
            return Pair(true, false)
        }
    }

    fun onNotificationRemoved(packageName: String, notificationKey: String) {
        val opKey = "$packageName|$notificationKey"
        activeOperations.remove(opKey)
    }

    fun isOperationActive(packageName: String, notificationKey: String): Boolean {
        return activeOperations.containsKey("$packageName|$notificationKey")
    }

    fun clearAll() {
        activeOperations.clear()
    }

    private fun isProgressText(content: String): Boolean {
        val lower = content.lowercase()
        return lower.contains("download") ||
                lower.contains("upload") ||
                lower.contains("install") ||
                lower.contains("updating") ||
                lower.contains("backup") ||
                lower.contains("sync") ||
                lower.contains("copying") ||
                lower.contains("transferring") ||
                lower.contains("extracting") ||
                lower.matches(".*\\b\\d{1,3}%\\b.*".toRegex())
    }
}
