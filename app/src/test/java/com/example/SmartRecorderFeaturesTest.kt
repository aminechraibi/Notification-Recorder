package com.example

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupPayload
import com.example.data.backup.BackupValidationResult
import com.example.data.logging.DiagnosticsLogger
import com.example.data.repository.ThemeMode
import com.example.domain.engine.DeduplicationEngine
import com.example.domain.engine.ExclusionRuleMatcher
import com.example.domain.engine.NotificationProcessor
import com.example.domain.model.AppPolicy
import com.example.domain.model.ExclusionMatchType
import com.example.domain.model.ExclusionRule
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationType
import com.example.domain.model.RecordingPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartRecorderFeaturesTest {

    @Test
    fun `smart summary filter ignores group summary noise and preserves real messages`() {
        assertTrue(NotificationProcessor.isSummaryText("3 messages from 2 chats", "WhatsApp", "WhatsApp"))
        assertTrue(NotificationProcessor.isSummaryText("5 new messages", "Telegram", "Telegram"))
        assertTrue(NotificationProcessor.isSummaryText("Checking for new messages...", "WhatsApp", "WhatsApp"))
        assertTrue(NotificationProcessor.isSummaryText("Running in the background", "Sync", "Sync"))
        assertTrue(NotificationProcessor.isSummaryText("2 unread messages", "Messages", "Messages"))

        assertFalse(NotificationProcessor.isSummaryText("Hey, are you free at 5pm?", "Alice", "WhatsApp"))
        assertFalse(NotificationProcessor.isSummaryText("I sent 3 messages earlier", "Alice", "WhatsApp"))
    }

    @Test
    fun `cleanSenderOrTitle strips redundant app name prefixes`() {
        assertEquals("Alice", NotificationProcessor.cleanSenderOrTitle("WhatsApp: Alice", "WhatsApp"))
        assertEquals("Dev Team", NotificationProcessor.cleanSenderOrTitle("Telegram - Dev Team", "Telegram"))
        assertNull(NotificationProcessor.cleanSenderOrTitle("WhatsApp", "WhatsApp"))
        assertEquals("Sarah Connor", NotificationProcessor.cleanSenderOrTitle("Sarah Connor", "WhatsApp"))
    }

    @Test
    fun `deduplication suppresses update churn but preserves genuinely new identical messages`() {
        val engine = DeduplicationEngine(timeWindowMs = 3000L)
        val key = "0|com.whatsapp|1|null|1000"

        // First post at t=100_000
        engine.recordNotificationKeyState(key, "ok", 100_000L)

        // OS reposts exact same notification 5 seconds later -> update churn suppressed
        assertTrue(engine.isNotificationUpdateChurn(key, "ok", 105_000L))

        // New identical message 45 seconds later on same key -> preserved
        assertFalse(engine.isNotificationUpdateChurn(key, "ok", 145_000L))

        // Different timestamps in different buckets generate distinct fingerprints
        val fp1 = engine.computeFingerprint("com.whatsapp", "c1", "Alice", "Alice", "ok", 100_000L)
        val fp2 = engine.computeFingerprint("com.whatsapp", "c1", "Alice", "Alice", "ok", 145_000L)
        assertTrue(fp1 != fp2)
    }

    @Test
    fun `exclusion rule matcher supports keyword exact regex and validation`() {
        val keywordRule = ExclusionRule(id = 1, pattern = "battery", matchType = ExclusionMatchType.KEYWORD)
        assertTrue(ExclusionRuleMatcher.matches(keywordRule, "android", "Low Battery", "15% left", null))
        assertFalse(ExclusionRuleMatcher.matches(keywordRule, "com.whatsapp", "Alice", "Hello!", "Alice"))

        val exactRule = ExclusionRule(
            id = 2,
            pattern = "Sync complete",
            matchType = ExclusionMatchType.EXACT,
            packageName = "com.example.sync"
        )
        assertTrue(ExclusionRuleMatcher.matches(exactRule, "com.example.sync", "Sync", "sync complete", null))
        assertFalse(ExclusionRuleMatcher.matches(exactRule, "com.other.app", "Sync", "sync complete", null))
        assertFalse(ExclusionRuleMatcher.matches(exactRule, "com.example.sync", "Sync", "Sync complete today", null))

        val regexRule = ExclusionRule(id = 3, pattern = "^\\d+%\\s+downloaded", matchType = ExclusionMatchType.REGEX)
        assertTrue(ExclusionRuleMatcher.matches(regexRule, "com.android.chrome", "File.zip", "42% downloaded", null))
        assertFalse(ExclusionRuleMatcher.matches(regexRule, "com.android.chrome", "File.zip", "Download finished", null))

        assertTrue(ExclusionRuleMatcher.isValidRule("battery", ExclusionMatchType.KEYWORD).first)
        assertFalse(ExclusionRuleMatcher.isValidRule("   ", ExclusionMatchType.KEYWORD).first)
        assertFalse(ExclusionRuleMatcher.isValidRule("[unclosed(", ExclusionMatchType.REGEX).first)
        assertTrue(ExclusionRuleMatcher.isValidRule("^\\d+%", ExclusionMatchType.REGEX).first)
    }

    @Test
    fun `diagnostics logger deduplicates redacts secrets and enforces byte cap`() {
        val tempDir = Files.createTempDirectory("diag_test").toFile()
        val logFile = File(tempDir, "diagnostics_log.json")
        val logger = DiagnosticsLogger.createForTest(logFile, appVersion = "1.1.0", maxBytes = 1500)

        try {
            // Same error twice -> single deduplicated entry with count=2
            logger.recordSync("ERROR", "TestTag", "Token: supersecret123 for alice@example.com", timestamp = 1000L)
            logger.recordSync("ERROR", "TestTag", "Token: supersecret123 for alice@example.com", timestamp = 2000L)

            val entries = logger.getEntries()
            assertEquals(1, entries.size)
            assertEquals(2, entries[0].count)
            assertEquals(1000L, entries[0].firstTimestamp)
            assertEquals(2000L, entries[0].lastTimestamp)
            assertFalse(entries[0].message.contains("supersecret123"))
            assertFalse(entries[0].message.contains("alice@example.com"))
            assertTrue(entries[0].message.contains("[REDACTED]"))

            // Write many distinct entries to force eviction under maxBytes cap
            for (i in 0 until 30) {
                logger.recordSync("WARN", "SpamTag", "Warning entry number $i with extra details padding text", timestamp = 3000L + i)
            }
            assertTrue(logger.getLogSizeBytes() <= 1500L)
            assertTrue(logger.getEntries().isNotEmpty())

            val report = logger.buildFormattedReport("Notification Recorder")
            assertTrue(report.contains("Notification Recorder Diagnostics Report"))
            assertTrue(report.contains("1.1.0"))

            logger.clearLogs()
            assertEquals(0, logger.getEntries().size)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `backup manager roundtrips valid json and rejects malformed payloads`() {
        val payload = BackupPayload(
            themeMode = ThemeMode.DARK,
            defaultPolicy = RecordingPolicy.TEMPORARY,
            defaultRetentionHours = 72L,
            favoriteApps = setOf("com.whatsapp"),
            appPolicies = listOf(AppPolicy("com.whatsapp", "WhatsApp", RecordingPolicy.PERMANENT, 168L)),
            exclusionRules = listOf(ExclusionRule(pattern = "battery", matchType = ExclusionMatchType.KEYWORD)),
            notifications = listOf(
                NotificationItem(
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    notificationKey = "k1",
                    timestamp = 1700000000000L,
                    title = "Alice",
                    text = "Hello world",
                    sender = "Alice",
                    conversationId = "c1",
                    conversationName = "Alice",
                    type = NotificationType.MESSAGING,
                    fingerprint = "abc123",
                    retentionType = RecordingPolicy.PERMANENT
                )
            )
        )

        val json = BackupManager.exportToJson(payload)
        val parsed = BackupManager.parseAndValidate(json)
        assertTrue(parsed is BackupValidationResult.Valid)
        val restored = (parsed as BackupValidationResult.Valid).payload
        assertEquals(ThemeMode.DARK, restored.themeMode)
        assertEquals(72L, restored.defaultRetentionHours)
        assertEquals(setOf("com.whatsapp"), restored.favoriteApps)
        assertEquals(1, restored.appPolicies.size)
        assertEquals(1, restored.exclusionRules.size)
        assertEquals(1, restored.notifications.size)
        assertEquals("Hello world", restored.notifications[0].text)

        assertTrue(BackupManager.parseAndValidate("") is BackupValidationResult.Invalid)
        assertTrue(BackupManager.parseAndValidate("{not json") is BackupValidationResult.Invalid)
        assertTrue(BackupManager.parseAndValidate("{\"schemaVersion\": 99}") is BackupValidationResult.Invalid)
    }

    @Test
    fun `package manager reports actual versionName and app label`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        assertNotNull(pkgInfo.versionName)
        assertEquals("1.2.0", pkgInfo.versionName)
    }

    @Test
    fun `smart summary filter normalizes invisible bidi chars and catches localized and empty rows`() {
        // Bidi left-to-right mark + non-breaking space from WhatsApp
        assertTrue(NotificationProcessor.isSummaryText("\u200E3\u00A0messages from 3 chats", "WhatsApp", "WhatsApp"))
        assertTrue(NotificationProcessor.isSummaryText("2 nouveaux messages", "WhatsApp", "WhatsApp"))
        assertTrue(NotificationProcessor.isSummaryText("3 messages de 2 discussions", "WhatsApp", "WhatsApp"))
        assertTrue(NotificationProcessor.isSummaryText("4 messages", "WhatsApp", "WhatsApp"))
        assertTrue(NotificationProcessor.isSummaryText("Tap for more info", "Android System", "Android System"))

        val summaryItem = NotificationItem(
            packageName = "com.whatsapp",
            appName = "WhatsApp",
            notificationKey = "k_sum",
            timestamp = 1700000000000L,
            title = "WhatsApp",
            text = "\u200E3 messages from 3 chats",
            sender = "WhatsApp",
            type = NotificationType.MESSAGING,
            fingerprint = "fp_sum",
            retentionType = RecordingPolicy.TEMPORARY
        )
        assertTrue(NotificationProcessor.isRedundantSummaryOrEmpty(summaryItem))

        val emptyAppOnlyItem = summaryItem.copy(
            notificationKey = "k_empty",
            title = "WhatsApp",
            text = "  \u200B  ",
            fingerprint = "fp_empty"
        )
        assertTrue(NotificationProcessor.isRedundantSummaryOrEmpty(emptyAppOnlyItem))

        val realMessageItem = summaryItem.copy(
            notificationKey = "k_real",
            title = "Ahmed",
            text = "Salam",
            sender = "Ahmed",
            fingerprint = "fp_real"
        )
        assertFalse(NotificationProcessor.isRedundantSummaryOrEmpty(realMessageItem))
    }

    @Test
    fun `exclusion rule testPattern reports valid match spans non matches and syntax errors`() {
        val regexMatch = ExclusionRuleMatcher.testPattern(
            pattern = "^\\d+\\s+messages?\\s+from",
            matchType = ExclusionMatchType.REGEX,
            sampleText = "3 messages from 3 chats"
        )
        assertTrue(regexMatch.isValid)
        assertTrue(regexMatch.isMatch)
        assertEquals("3 messages from", regexMatch.matchedValue)
        assertEquals(0, regexMatch.matchStart)
        assertEquals(15, regexMatch.matchEnd)

        val regexMiss = ExclusionRuleMatcher.testPattern(
            pattern = "^\\d+%\\s+remaining",
            matchType = ExclusionMatchType.REGEX,
            sampleText = "Sarah: Hey, are you free tonight?"
        )
        assertTrue(regexMiss.isValid)
        assertFalse(regexMiss.isMatch)
        assertNull(regexMiss.matchedValue)

        val invalidRegex = ExclusionRuleMatcher.testPattern(
            pattern = "[unclosed(",
            matchType = ExclusionMatchType.REGEX,
            sampleText = "Battery low: 15% remaining"
        )
        assertFalse(invalidRegex.isValid)
        assertNotNull(invalidRegex.errorMessage)

        val keywordMatch = ExclusionRuleMatcher.testPattern(
            pattern = "usb debug",
            matchType = ExclusionMatchType.KEYWORD,
            sampleText = "USB debugging connected"
        )
        assertTrue(keywordMatch.isValid)
        assertTrue(keywordMatch.isMatch)
        assertEquals("USB debug", keywordMatch.matchedValue)

        val exactMiss = ExclusionRuleMatcher.testPattern(
            pattern = "USB debug",
            matchType = ExclusionMatchType.EXACT,
            sampleText = "USB debugging connected"
        )
        assertTrue(exactMiss.isValid)
        assertFalse(exactMiss.isMatch)

        val exactMatch = ExclusionRuleMatcher.testPattern(
            pattern = "usb debugging connected",
            matchType = ExclusionMatchType.EXACT,
            sampleText = "  USB debugging connected  "
        )
        assertTrue(exactMatch.isValid)
        assertTrue(exactMatch.isMatch)
        assertEquals("USB debugging connected", exactMatch.matchedValue)
    }

    @Test
    fun `deduplication normalizes unicode bidi marks whitespace and catches bucket boundary splits`() {
        assertEquals(
            "hey there",
            DeduplicationEngine.normalizeForDedup("\u200EHey\u00A0\u00A0there\u200B ")
        )

        val engine = DeduplicationEngine(timeWindowMs = 3000L)
        // Same message posted at t=2990ms and t=3100ms crosses a 3000ms bucket boundary
        engine.recordContentSignature("com.whatsapp", "c1", "Alice", "Alice", "Salam", 2_990L)
        assertTrue(
            engine.isNearDuplicateInMemory(
                packageName = "com.whatsapp",
                conversationId = "c1",
                sender = "Alice",
                title = "Alice",
                content = "\u200Esalam  ",
                timestamp = 3_100L
            )
        )
        // Identical message sent 30s later is preserved as genuinely new
        assertFalse(
            engine.isNearDuplicateInMemory(
                packageName = "com.whatsapp",
                conversationId = "c1",
                sender = "Alice",
                title = "Alice",
                content = "Salam",
                timestamp = 33_000L
            )
        )

        // Cumulative line extraction ignores bidi/space variations
        assertEquals(listOf("First"), engine.extractNovelMessages("com.whatsapp", "c1", "First"))
        assertEquals(
            listOf("Second"),
            engine.extractNovelMessages("com.whatsapp", "c1", "first\u200E \nSecond")
        )
    }

    @Test
    fun `deduplicateForDisplay collapses duplicates while keeping genuinely new identical messages`() {
        val base = NotificationItem(
            id = 1L,
            packageName = "com.whatsapp",
            appName = "WhatsApp",
            notificationKey = "k1",
            timestamp = 100_000L,
            title = "Ahmed",
            text = "Salam",
            sender = "Ahmed",
            conversationId = "ahmed",
            conversationName = "Ahmed",
            type = NotificationType.MESSAGING,
            fingerprint = "fp1",
            retentionType = RecordingPolicy.TEMPORARY
        )
        // Duplicate 2 seconds later on a different key/fingerprint with invisible char
        val dupNear = base.copy(
            id = 2L,
            notificationKey = "k2",
            timestamp = 102_000L,
            text = "Salam\u200E",
            fingerprint = "fp2"
        )
        // Duplicate 15 seconds later on same notificationKey (OS repost churn)
        val dupChurn = base.copy(
            id = 3L,
            notificationKey = "k1",
            timestamp = 115_000L,
            fingerprint = "fp3"
        )
        // Genuinely new identical message 60 seconds later
        val newLater = base.copy(
            id = 4L,
            notificationKey = "k1",
            timestamp = 160_000L,
            fingerprint = "fp4"
        )

        val deduped = DeduplicationEngine.deduplicateForDisplay(
            listOf(newLater, dupChurn, dupNear, base)
        )
        assertEquals(listOf(4L, 1L), deduped.map { it.id })
    }
}
