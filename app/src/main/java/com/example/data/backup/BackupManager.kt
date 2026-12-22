package com.example.data.backup

import com.example.data.repository.ThemeMode
import com.example.domain.model.AppPolicy
import com.example.domain.model.ChatPolicy
import com.example.domain.model.ExclusionMatchType
import com.example.domain.model.ExclusionRule
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationType
import com.example.domain.model.RecordingPolicy
import org.json.JSONArray
import org.json.JSONObject

data class BackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val defaultPolicy: RecordingPolicy = RecordingPolicy.TEMPORARY,
    val defaultRetentionHours: Long = 168L,
    val favoriteApps: Set<String> = emptySet(),
    val notifications: List<NotificationItem> = emptyList(),
    val appPolicies: List<AppPolicy> = emptyList(),
    val chatPolicies: List<ChatPolicy> = emptyList(),
    val exclusionRules: List<ExclusionRule> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

sealed class BackupValidationResult {
    data class Valid(val payload: BackupPayload) : BackupValidationResult()
    data class Invalid(val reason: String) : BackupValidationResult()
}

/**
 * Pure org.json backup serializer and strict validator for Storage Access Framework export/restore.
 * Deliberately excludes any credentials, tokens, or internal diagnostic state.
 */
object BackupManager {

    private const val MAX_BACKUP_BYTES = 25 * 1024 * 1024 // 25 MB safety limit
    private const val MAX_NOTIFICATIONS = 50_000
    private const val MAX_RULES = 1_000

    fun exportToJson(payload: BackupPayload): String {
        val root = JSONObject().apply {
            put("schemaVersion", BackupPayload.CURRENT_SCHEMA_VERSION)
            put("exportedAt", payload.exportedAt)
            put("preferences", JSONObject().apply {
                put("themeMode", payload.themeMode.name)
                put("defaultPolicy", payload.defaultPolicy.name)
                put("defaultRetentionHours", payload.defaultRetentionHours)
                put("favoriteApps", JSONArray(payload.favoriteApps.sorted()))
            })
            put("appPolicies", JSONArray().apply {
                payload.appPolicies.forEach { policy ->
                    put(JSONObject().apply {
                        put("packageName", policy.packageName)
                        put("appName", policy.appName)
                        put("policy", policy.policy.name)
                        put("retentionDurationHours", policy.retentionDurationHours)
                    })
                }
            })
            put("chatPolicies", JSONArray().apply {
                payload.chatPolicies.forEach { policy ->
                    put(JSONObject().apply {
                        put("id", policy.id)
                        put("packageName", policy.packageName)
                        put("conversationId", policy.conversationId)
                        put("conversationName", policy.conversationName)
                        put("policy", policy.policy.name)
                        put("retentionDurationHours", policy.retentionDurationHours)
                    })
                }
            })
            put("exclusionRules", JSONArray().apply {
                payload.exclusionRules.forEach { rule ->
                    put(JSONObject().apply {
                        put("pattern", rule.pattern)
                        put("matchType", rule.matchType.name)
                        put("packageName", rule.packageName ?: JSONObject.NULL)
                        put("description", rule.description)
                        put("isEnabled", rule.isEnabled)
                        put("createdAt", rule.createdAt)
                    })
                }
            })
            put("notifications", JSONArray().apply {
                payload.notifications.forEach { item ->
                    put(JSONObject().apply {
                        put("packageName", item.packageName)
                        put("appName", item.appName)
                        put("notificationKey", item.notificationKey)
                        put("timestamp", item.timestamp)
                        put("title", item.title)
                        put("text", item.text)
                        put("sender", item.sender ?: JSONObject.NULL)
                        put("conversationId", item.conversationId ?: JSONObject.NULL)
                        put("conversationName", item.conversationName ?: JSONObject.NULL)
                        put("type", item.type.name)
                        put("fingerprint", item.fingerprint)
                        put("retentionType", item.retentionType.name)
                        put("expiresAt", item.expiresAt ?: JSONObject.NULL)
                        put("isOngoing", item.isOngoing)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun parseAndValidate(rawJson: String): BackupValidationResult {
        if (rawJson.isBlank()) {
            return BackupValidationResult.Invalid("Backup file is empty.")
        }
        if (rawJson.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
            return BackupValidationResult.Invalid("Backup file exceeds the 25 MB safety limit.")
        }
        return try {
            val root = JSONObject(rawJson)
            val version = root.optInt("schemaVersion", -1)
            if (version < 1 || version > BackupPayload.CURRENT_SCHEMA_VERSION) {
                return BackupValidationResult.Invalid("Unsupported backup schema version: $version.")
            }

            val prefsObj = root.optJSONObject("preferences")
            val themeMode = ThemeMode.fromString(prefsObj?.optString("themeMode"))
            val defaultPolicy = RecordingPolicy.fromString(prefsObj?.optString("defaultPolicy"))
            val defaultRetentionHours = (prefsObj?.optLong("defaultRetentionHours", 168L) ?: 168L)
                .coerceIn(1L, 8760L)
            val favoriteApps = buildSet {
                val favArr = prefsObj?.optJSONArray("favoriteApps")
                if (favArr != null) {
                    for (i in 0 until favArr.length()) {
                        favArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }

            val appPolicies = parseArray(root.optJSONArray("appPolicies"), MAX_RULES) { obj ->
                val pkg = obj.optString("packageName").trim()
                if (pkg.isEmpty()) return@parseArray null
                AppPolicy(
                    packageName = pkg,
                    appName = obj.optString("appName").ifBlank { pkg },
                    policy = RecordingPolicy.fromString(obj.optString("policy")),
                    retentionDurationHours = obj.optLong("retentionDurationHours", 168L).coerceIn(1L, 8760L)
                )
            }

            val chatPolicies = parseArray(root.optJSONArray("chatPolicies"), MAX_RULES) { obj ->
                val pkg = obj.optString("packageName").trim()
                val convId = obj.optString("conversationId").trim()
                if (pkg.isEmpty() || convId.isEmpty()) return@parseArray null
                ChatPolicy(
                    id = obj.optString("id").ifBlank { "${pkg}_$convId" },
                    packageName = pkg,
                    conversationId = convId,
                    conversationName = obj.optString("conversationName").ifBlank { convId },
                    policy = RecordingPolicy.fromString(obj.optString("policy")),
                    retentionDurationHours = obj.optLong("retentionDurationHours", 168L).coerceIn(1L, 8760L)
                )
            }

            val exclusionRules = parseArray(root.optJSONArray("exclusionRules"), MAX_RULES) { obj ->
                val pattern = obj.optString("pattern").trim()
                if (pattern.isEmpty()) return@parseArray null
                ExclusionRule(
                    pattern = pattern,
                    matchType = ExclusionMatchType.fromString(obj.optString("matchType")),
                    packageName = if (obj.isNull("packageName")) null else obj.optString("packageName").takeIf { it.isNotBlank() },
                    description = obj.optString("description"),
                    isEnabled = obj.optBoolean("isEnabled", true),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                )
            }

            val notifications = parseArray(root.optJSONArray("notifications"), MAX_NOTIFICATIONS) { obj ->
                val pkg = obj.optString("packageName").trim()
                val fp = obj.optString("fingerprint").trim()
                if (pkg.isEmpty() || fp.isEmpty()) return@parseArray null
                NotificationItem(
                    packageName = pkg,
                    appName = obj.optString("appName").ifBlank { pkg },
                    notificationKey = obj.optString("notificationKey").ifBlank { "${pkg}_$fp" },
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                    title = obj.optString("title"),
                    text = obj.optString("text"),
                    sender = if (obj.isNull("sender")) null else obj.optString("sender").takeIf { it.isNotBlank() },
                    conversationId = if (obj.isNull("conversationId")) null else obj.optString("conversationId").takeIf { it.isNotBlank() },
                    conversationName = if (obj.isNull("conversationName")) null else obj.optString("conversationName").takeIf { it.isNotBlank() },
                    type = NotificationType.fromString(obj.optString("type")),
                    fingerprint = fp,
                    retentionType = RecordingPolicy.fromString(obj.optString("retentionType")),
                    expiresAt = if (obj.isNull("expiresAt")) null else obj.optLong("expiresAt").takeIf { it > 0L },
                    isOngoing = obj.optBoolean("isOngoing", false)
                )
            }

            BackupValidationResult.Valid(
                BackupPayload(
                    schemaVersion = version,
                    exportedAt = root.optLong("exportedAt", System.currentTimeMillis()),
                    themeMode = themeMode,
                    defaultPolicy = defaultPolicy,
                    defaultRetentionHours = defaultRetentionHours,
                    favoriteApps = favoriteApps,
                    notifications = notifications,
                    appPolicies = appPolicies,
                    chatPolicies = chatPolicies,
                    exclusionRules = exclusionRules
                )
            )
        } catch (e: Exception) {
            BackupValidationResult.Invalid("Invalid JSON backup format: ${e.message ?: "parse error"}")
        }
    }

    private fun <T> parseArray(
        array: JSONArray?,
        limit: Int,
        mapper: (JSONObject) -> T?
    ): List<T> {
        if (array == null) return emptyList()
        val count = array.length().coerceAtMost(limit)
        return buildList(count) {
            for (i in 0 until count) {
                val obj = array.optJSONObject(i) ?: continue
                mapper(obj)?.let(::add)
            }
        }
    }
}
