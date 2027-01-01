package com.example.domain.model

enum class RecordingPolicy(val title: String) {
    TEMPORARY("Temporary"),
    PERMANENT("Permanent"),
    IGNORE("Ignore");

    companion object {
        fun fromString(value: String?): RecordingPolicy {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: TEMPORARY
        }
    }
}

enum class NotificationType(val label: String) {
    MESSAGING("Messaging"),
    PROGRESS("Progress"),
    SYSTEM("System"),
    STANDARD("Standard");

    companion object {
        fun fromString(value: String?): NotificationType {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: STANDARD
        }
    }
}

enum class RetentionPreset(val hours: Long, val label: String) {
    ONE_HOUR(1, "1 Hour"),
    SIX_HOURS(6, "6 Hours"),
    TWELVE_HOURS(12, "12 Hours"),
    ONE_DAY(24, "1 Day"),
    THREE_DAYS(72, "3 Days"),
    ONE_WEEK(168, "1 Week"),
    TWO_WEEKS(336, "2 Weeks"),
    ONE_MONTH(720, "1 Month"),
    THREE_MONTHS(2160, "3 Months"),
    CUSTOM(-1, "Custom");

    companion object {
        fun fromHours(hours: Long): RetentionPreset {
            return entries.firstOrNull { it.hours == hours } ?: CUSTOM
        }
    }
}

enum class MediaType(val label: String) {
    IMAGE("Image"),
    VIDEO("Video");

    companion object {
        fun fromString(value: String?): MediaType {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: IMAGE
        }
    }
}

data class MediaAttachment(
    val id: Long = 0,
    val notificationId: Long? = null,
    val mediaType: MediaType = MediaType.IMAGE,
    val mimeType: String = "image/jpeg",
    val filePath: String,
    val sha256: String,
    val sizeBytes: Long = 0L,
    val displayName: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Long? = null,
    val sourceExtra: String = "UNKNOWN",
    val capturedAt: Long = System.currentTimeMillis()
)

data class NotificationItem(
    val id: Long = 0,
    val packageName: String,
    val appName: String,
    val notificationKey: String,
    val timestamp: Long,
    val title: String,
    val text: String,
    val sender: String? = null,
    val conversationId: String? = null,
    val conversationName: String? = null,
    val type: NotificationType = NotificationType.STANDARD,
    val fingerprint: String,
    val retentionType: RecordingPolicy = RecordingPolicy.TEMPORARY,
    val expiresAt: Long? = null,
    val isOngoing: Boolean = false,
    val attachments: List<MediaAttachment> = emptyList()
)

data class AppPolicy(
    val packageName: String,
    val appName: String,
    val policy: RecordingPolicy = RecordingPolicy.TEMPORARY,
    val retentionDurationHours: Long = 168 // default 1 week
)

data class ChatPolicy(
    val id: String, // packageName_conversationId
    val packageName: String,
    val conversationId: String,
    val conversationName: String,
    val policy: RecordingPolicy = RecordingPolicy.TEMPORARY,
    val retentionDurationHours: Long = 168
)

data class CaptureGap(
    val id: Long = 0,
    val disconnectedAt: Long,
    val reconnectedAt: Long,
    val durationMs: Long,
    val reason: String = "Service Disconnected"
)

data class RecorderHealth(
    val isConnected: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val isBatteryOptimizationExempt: Boolean = false,
    val lastNotificationTime: Long? = null,
    val possibleGapsCount: Int = 0,
    val recentGaps: List<CaptureGap> = emptyList(),
    val isReady: Boolean = false
)

enum class ExclusionMatchType(val label: String) {
    KEYWORD("Keyword"),
    EXACT("Exact Match"),
    REGEX("Regex");

    companion object {
        fun fromString(value: String?): ExclusionMatchType {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: KEYWORD
        }
    }
}

data class ExclusionRule(
    val id: Long = 0,
    val pattern: String,
    val matchType: ExclusionMatchType = ExclusionMatchType.KEYWORD,
    val packageName: String? = null,
    val description: String = "",
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

