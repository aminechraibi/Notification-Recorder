package com.example.data.logging

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

data class DiagnosticLogEntry(
    val signature: String,
    val level: String,
    val tag: String,
    val message: String,
    val stackTrace: String,
    val count: Int,
    val firstTimestamp: Long,
    val lastTimestamp: Long
)

/**
 * Lightweight, privacy-safe, persistent local async diagnostics logger.
 * - Strict 500 KB maximum file cap (oldest entries evicted automatically).
 * - Deduplicates recurring errors with occurrence counts and first/last timestamps.
 * - Never records credentials, tokens, or raw notification content.
 */
class DiagnosticsLogger private constructor(
    private val logFile: File,
    private val appVersion: String,
    private val maxBytes: Int = MAX_LOG_SIZE_BYTES
) {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "diagnostics-logger").apply { isDaemon = true }
    }
    private val lock = Any()

    companion object {
        const val MAX_LOG_SIZE_BYTES = 500 * 1024 // 500 KB hard limit
        private const val DIR_NAME = "diagnostics"
        private const val FILE_NAME = "diagnostics_log.json"
        private const val MAX_STACK_LENGTH = 2000

        private val SECRET_PATTERNS = listOf(
            Regex("(?i)(password|passwd|secret|token|api[_-]?key|authorization)\\s*[:=]\\s*\\S+"),
            Regex("(?i)bearer\\s+[a-z0-9._-]+"),
            Regex("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b")
        )

        @Volatile
        private var INSTANCE: DiagnosticsLogger? = null

        @Volatile
        private var crashHandlerInstalled = false

        fun getInstance(context: Context): DiagnosticsLogger {
            return INSTANCE ?: synchronized(this) {
                val appCtx = context.applicationContext
                val dir = File(appCtx.filesDir, DIR_NAME).apply { mkdirs() }
                val file = File(dir, FILE_NAME)
                val version = readVersionName(appCtx)
                val instance = DiagnosticsLogger(file, version)
                INSTANCE = instance
                instance
            }
        }

        /** Visible for unit tests with custom directory and size cap. */
        fun createForTest(logFile: File, appVersion: String = "test", maxBytes: Int = MAX_LOG_SIZE_BYTES): DiagnosticsLogger {
            logFile.parentFile?.mkdirs()
            return DiagnosticsLogger(logFile, appVersion, maxBytes)
        }

        private fun readVersionName(context: Context): String {
            return try {
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        context.packageName,
                        PackageManager.PackageInfoFlags.of(0)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(context.packageName, 0)
                }
                info.versionName ?: "unknown"
            } catch (_: Exception) {
                "unknown"
            }
        }

        fun sanitize(input: String): String {
            var out = input
            for (regex in SECRET_PATTERNS) {
                out = out.replace(regex, "[REDACTED]")
            }
            return out
        }
    }

    fun installUncaughtExceptionHandler() {
        if (crashHandlerInstalled) return
        synchronized(this) {
            if (crashHandlerInstalled) return
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try {
                    recordSync(
                        level = "CRASH",
                        tag = "Uncaught:${thread.name}",
                        message = throwable.message ?: throwable.javaClass.simpleName,
                        throwable = throwable
                    )
                } catch (_: Exception) {
                    // Never block process termination on logger failure
                }
                previous?.uncaughtException(thread, throwable)
            }
            crashHandlerInstalled = true
        }
    }

    fun logWarn(tag: String, message: String, throwable: Throwable? = null) {
        enqueue("WARN", tag, message, throwable)
    }

    fun logError(tag: String, message: String, throwable: Throwable? = null) {
        enqueue("ERROR", tag, message, throwable)
    }

    private fun enqueue(level: String, tag: String, message: String, throwable: Throwable?) {
        executor.execute {
            try {
                recordSync(level, tag, message, throwable)
            } catch (_: Exception) {
                // Swallow I/O issues to keep app resilient
            }
        }
    }

    fun recordSync(
        level: String,
        tag: String,
        message: String,
        throwable: Throwable? = null,
        timestamp: Long = System.currentTimeMillis()
    ) {
        synchronized(lock) {
            val safeMessage = sanitize(message).take(500)
            val safeStack = throwable?.let { sanitize(it.stackTraceToString()).take(MAX_STACK_LENGTH) }.orEmpty()
            val firstFrame = safeStack.lineSequence().drop(1).firstOrNull()?.trim().orEmpty()
            val signature = "$level|$tag|$safeMessage|$firstFrame"

            val entries = loadEntriesInternal().toMutableList()
            val existingIdx = entries.indexOfFirst { it.signature == signature }
            if (existingIdx >= 0) {
                val old = entries[existingIdx]
                entries[existingIdx] = old.copy(
                    count = old.count + 1,
                    lastTimestamp = timestamp,
                    stackTrace = safeStack.ifEmpty { old.stackTrace }
                )
            } else {
                entries.add(
                    DiagnosticLogEntry(
                        signature = signature,
                        level = level,
                        tag = tag,
                        message = safeMessage,
                        stackTrace = safeStack,
                        count = 1,
                        firstTimestamp = timestamp,
                        lastTimestamp = timestamp
                    )
                )
            }

            // Sort newest last so eviction drops oldest first
            entries.sortBy { it.lastTimestamp }
            persistWithCapInternal(entries)
        }
    }

    fun getEntries(): List<DiagnosticLogEntry> {
        synchronized(lock) {
            return loadEntriesInternal().sortedByDescending { it.lastTimestamp }
        }
    }

    fun getLogSizeBytes(): Long {
        synchronized(lock) {
            return if (logFile.exists()) logFile.length() else 0L
        }
    }

    fun clearLogs() {
        synchronized(lock) {
            if (logFile.exists()) {
                logFile.delete()
            }
        }
    }

    /**
     * Generates a structured, AI-debuggable diagnostic report containing device info,
     * app version, deduplicated errors, occurrence counts, timestamps, and stack traces.
     */
    fun buildFormattedReport(appName: String): String {
        val entries = getEntries()
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US)
        val sizeKb = getLogSizeBytes() / 1024.0
        val sb = StringBuilder()
        sb.appendLine("=== $appName Diagnostics Report ===")
        sb.appendLine("App Version : $appVersion")
        sb.appendLine("Android SDK : ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE ?: "unknown"})")
        sb.appendLine("Device      : ${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim())
        sb.appendLine("Generated   : ${sdf.format(Date())}")
        sb.appendLine("Log Storage : ${"%.1f".format(Locale.US, sizeKb)} KB / ${maxBytes / 1024} KB (${entries.size} unique entries)")
        sb.appendLine()
        if (entries.isEmpty()) {
            sb.appendLine("No warnings, errors, or crashes recorded.")
        } else {
            entries.forEachIndexed { idx, entry ->
                sb.appendLine("[$idx] ${entry.level} | ${entry.tag} (count=${entry.count})")
                sb.appendLine("    First: ${sdf.format(Date(entry.firstTimestamp))}")
                sb.appendLine("    Last : ${sdf.format(Date(entry.lastTimestamp))}")
                sb.appendLine("    Msg  : ${entry.message}")
                if (entry.stackTrace.isNotBlank()) {
                    sb.appendLine("    Stack:")
                    entry.stackTrace.lineSequence().forEach { line ->
                        sb.appendLine("      $line")
                    }
                }
                sb.appendLine()
            }
        }
        return sb.toString()
    }

    private fun loadEntriesInternal(): List<DiagnosticLogEntry> {
        if (!logFile.exists()) return emptyList()
        return try {
            val raw = logFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        DiagnosticLogEntry(
                            signature = obj.optString("signature"),
                            level = obj.optString("level", "ERROR"),
                            tag = obj.optString("tag", "App"),
                            message = obj.optString("message"),
                            stackTrace = obj.optString("stackTrace"),
                            count = obj.optInt("count", 1).coerceAtLeast(1),
                            firstTimestamp = obj.optLong("firstTimestamp"),
                            lastTimestamp = obj.optLong("lastTimestamp")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistWithCapInternal(entries: MutableList<DiagnosticLogEntry>) {
        var json = serializeEntries(entries)
        // Evict oldest entries strictly until serialized UTF-8 byte size <= maxBytes
        while (json.toByteArray(Charsets.UTF_8).size > maxBytes && entries.isNotEmpty()) {
            entries.removeAt(0)
            json = serializeEntries(entries)
        }
        logFile.parentFile?.mkdirs()
        logFile.writeText(json, Charsets.UTF_8)
    }

    private fun serializeEntries(entries: List<DiagnosticLogEntry>): String {
        val arr = JSONArray()
        for (entry in entries) {
            arr.put(
                JSONObject().apply {
                    put("signature", entry.signature)
                    put("level", entry.level)
                    put("tag", entry.tag)
                    put("message", entry.message)
                    put("stackTrace", entry.stackTrace)
                    put("count", entry.count)
                    put("firstTimestamp", entry.firstTimestamp)
                    put("lastTimestamp", entry.lastTimestamp)
                }
            )
        }
        return arr.toString()
    }
}
