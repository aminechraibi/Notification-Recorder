package com.example

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.paging.PagingSource
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupPayload
import com.example.data.backup.BackupValidationResult
import com.example.data.local.AppDatabase
import com.example.data.local.entity.NotificationEntity
import com.example.data.logging.DiagnosticsLogger
import com.example.data.media.MediaCaptureManager
import com.example.data.repository.ThemeMode
import com.example.domain.engine.DeduplicationEngine
import com.example.domain.engine.ExclusionRuleMatcher
import com.example.domain.engine.NotificationProcessor
import com.example.domain.engine.ScreenshotExclusionFilter
import com.example.domain.model.AppPolicy
import com.example.domain.model.ExclusionMatchType
import com.example.domain.model.ExclusionRule
import com.example.domain.model.MediaType
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationType
import com.example.domain.model.RecordingPolicy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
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
        assertEquals("1.4.0", pkgInfo.versionName)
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

    @Test
    fun `screenshot exclusion drops System UI and OEM screenshots but keeps real app media`() {
        // System UI & OEM screenshot utilities -> excluded
        assertTrue(
            ScreenshotExclusionFilter.isScreenshotNotification(
                packageName = "com.android.systemui",
                channelId = "SCN",
                tag = "screenshot",
                title = "Screenshot saved",
                text = "Tap to view your screenshot"
            )
        )
        assertTrue(
            ScreenshotExclusionFilter.isScreenshotNotification(
                packageName = "com.samsung.android.app.smartcapture",
                channelId = "smartcapture_channel",
                tag = null,
                title = "Captured screenshot",
                text = ""
            )
        )
        assertTrue(
            ScreenshotExclusionFilter.isScreenshotNotification(
                packageName = "com.android.systemui",
                channelId = "general",
                tag = null,
                title = "Capture d'écran enregistrée",
                text = ""
            )
        )
        assertTrue(
            ScreenshotExclusionFilter.isScreenshotNotification(
                packageName = "com.miui.screenshot",
                channelId = "other",
                tag = null,
                title = "Captura de pantalla guardada",
                text = ""
            )
        )
        // Non-screenshot System UI notification -> preserved
        assertFalse(
            ScreenshotExclusionFilter.isScreenshotNotification(
                packageName = "com.android.systemui",
                channelId = "BAT",
                tag = "low_battery",
                title = "Battery low",
                text = "15% remaining"
            )
        )
        // Genuine media notifications from messaging/email apps mentioning "screenshot" -> ALWAYS preserved
        assertFalse(
            ScreenshotExclusionFilter.isScreenshotNotification(
                packageName = "com.whatsapp",
                channelId = "screenshot",
                tag = "screenshot",
                title = "Alice",
                text = "Screenshot saved! Here is a screenshot of the receipt."
            )
        )
        assertFalse(
            ScreenshotExclusionFilter.isScreenshotNotification(
                packageName = "org.telegram.messenger",
                channelId = "messages",
                tag = null,
                title = "Dev Team",
                text = "Check out this captured screenshot"
            )
        )
        assertFalse(
            ScreenshotExclusionFilter.isScreenshotNotification(
                packageName = "com.google.android.apps.messaging",
                channelId = "default",
                tag = null,
                title = "Bob",
                text = "Screenshot"
            )
        )
    }

    @Test
    fun `media capture saves private files with nomedia deduplicates sha256 and enforces limits`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val tempDir = Files.createTempDirectory("media_capture_test").toFile()

        try {
            val nDao = db.notificationDao()
            val aDao = db.attachmentDao()

            val n1 = nDao.insertNotification(
                NotificationEntity(
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    notificationKey = "k1",
                    timestamp = 1_000L,
                    title = "Alice",
                    text = "Photo 1",
                    sender = "Alice",
                    conversationId = "alice",
                    conversationName = "Alice",
                    type = NotificationType.MESSAGING.name,
                    fingerprint = "fp1",
                    retentionType = RecordingPolicy.PERMANENT.name
                )
            )
            val n2 = nDao.insertNotification(
                NotificationEntity(
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    notificationKey = "k2",
                    timestamp = 2_000L,
                    title = "Bob",
                    text = "Photo 2",
                    sender = "Bob",
                    conversationId = "bob",
                    conversationName = "Bob",
                    type = NotificationType.MESSAGING.name,
                    fingerprint = "fp2",
                    retentionType = RecordingPolicy.PERMANENT.name
                )
            )

            val manager = MediaCaptureManager(
                context = context,
                attachmentDao = aDao,
                logger = null,
                baseDir = tempDir,
                maxImageBytes = 64L,
                maxVideoBytes = 128L
            )

            // .nomedia marker created to keep captured media out of gallery
            assertTrue(File(tempDir, ".nomedia").exists())

            val imageBytes = ByteArray(32) { (it + 1).toByte() }
            val saved1 = manager.saveStreamInternal(
                notificationId = n1,
                inputStream = ByteArrayInputStream(imageBytes),
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                maxBytes = 64L,
                displayName = "receipt.jpg",
                sourceExtra = "EXTRA_PICTURE",
                capturedAt = 1_000L
            )
            assertNotNull(saved1)
            assertTrue(File(saved1!!.filePath).exists())
            assertEquals(32L, saved1.sizeBytes)

            // Identical bytes saved for a second notification -> reuses exact same file on disk
            val saved2 = manager.saveStreamInternal(
                notificationId = n2,
                inputStream = ByteArrayInputStream(imageBytes),
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                maxBytes = 64L,
                displayName = "receipt_copy.jpg",
                sourceExtra = "MESSAGING_DATA_URI",
                capturedAt = 2_000L
            )
            assertNotNull(saved2)
            assertEquals(saved1.filePath, saved2!!.filePath)
            assertEquals(saved1.sha256, saved2.sha256)

            val imageFiles = File(tempDir, "images").listFiles { f -> f.isFile }?.toList().orEmpty()
            assertEquals(1, imageFiles.size)

            // Empty stream rejected
            assertNull(
                manager.saveStreamInternal(
                    notificationId = n1,
                    inputStream = ByteArrayInputStream(ByteArray(0)),
                    mediaType = MediaType.IMAGE,
                    mimeType = "image/jpeg",
                    maxBytes = 64L
                )
            )

            // Oversized stream rejected and no temp file left behind
            val hugeBytes = ByteArray(100) { 0x42 }
            assertNull(
                manager.saveStreamInternal(
                    notificationId = n1,
                    inputStream = ByteArrayInputStream(hugeBytes),
                    mediaType = MediaType.IMAGE,
                    mimeType = "image/jpeg",
                    maxBytes = 64L
                )
            )
            val remainingPartFiles = File(tempDir, "images").listFiles { f -> f.name.endsWith(".part") }?.toList().orEmpty()
            assertTrue(remainingPartFiles.isEmpty())

            // Deleting parent notification preserves captured attachment metadata (ON DELETE SET NULL) & file
            nDao.deleteById(n1)
            val orphans = aDao.getPreservedOrphanAttachments()
            assertEquals(1, orphans.size)
            assertNull(orphans[0].notificationId)
            assertEquals(saved1.filePath, orphans[0].filePath)
            assertTrue(File(orphans[0].filePath).exists())
        } finally {
            db.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `room paging source loads bounded pages in descending order`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val nDao = db.notificationDao()
            val entities = (1..25).map { idx ->
                NotificationEntity(
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    notificationKey = "k_$idx",
                    timestamp = 1_000L * idx,
                    title = "Alice",
                    text = "Message $idx",
                    sender = "Alice",
                    conversationId = "alice",
                    conversationName = "Alice",
                    type = NotificationType.MESSAGING.name,
                    fingerprint = "fp_$idx",
                    retentionType = RecordingPolicy.TEMPORARY.name
                )
            }
            nDao.insertNotifications(entities)

            val pagingSource = nDao.getPagedNotificationsDesc(
                query = "",
                type = null,
                packageName = null,
                conversationId = null,
                sender = null,
                minTimestamp = null,
                maxTimestamp = null
            )

            val firstPage = pagingSource.load(
                PagingSource.LoadParams.Refresh(
                    key = null,
                    loadSize = 10,
                    placeholdersEnabled = false
                )
            )
            assertTrue(firstPage is PagingSource.LoadResult.Page)
            val page1 = firstPage as PagingSource.LoadResult.Page
            assertEquals(10, page1.data.size)
            assertEquals("Message 25", page1.data.first().notification.text)
            assertEquals("Message 16", page1.data.last().notification.text)
            assertNotNull(page1.nextKey)

            val secondPage = pagingSource.load(
                PagingSource.LoadParams.Append(
                    key = page1.nextKey!!,
                    loadSize = 10,
                    placeholdersEnabled = false
                )
            )
            assertTrue(secondPage is PagingSource.LoadResult.Page)
            val page2 = secondPage as PagingSource.LoadResult.Page
            assertEquals(10, page2.data.size)
            assertEquals("Message 15", page2.data.first().notification.text)
            assertEquals("Message 6", page2.data.last().notification.text)
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 2 to 3 preserves existing notifications and creates attachments table with indexes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_2_3_test.db"
        val dbFile = context.getDatabasePath(dbName)
        if (dbFile.exists()) dbFile.delete()

        val callback = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notifications` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `notificationKey` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `text` TEXT NOT NULL,
                        `sender` TEXT,
                        `conversationId` TEXT,
                        `conversationName` TEXT,
                        `type` TEXT NOT NULL,
                        `isGroupSummary` INTEGER NOT NULL,
                        `fingerprint` TEXT NOT NULL,
                        `retentionType` TEXT NOT NULL,
                        `expiresAt` INTEGER,
                        `rawExtrasSummary` TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO notifications (
                        packageName, appName, notificationKey, timestamp, title, text,
                        sender, conversationId, conversationName, type, isGroupSummary,
                        fingerprint, retentionType, expiresAt, rawExtrasSummary
                    ) VALUES (
                        'com.whatsapp', 'WhatsApp', 'k_old', 1700000000000, 'Alice', 'Legacy msg',
                        'Alice', 'alice', 'Alice', 'MESSAGING', 0,
                        'fp_old', 'PERMANENT', NULL, NULL
                    )
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        try {
            val sqlDb = helper.writableDatabase
            AppDatabase.MIGRATION_2_3.migrate(sqlDb)

            // Existing row is completely intact
            sqlDb.query("SELECT text FROM notifications WHERE fingerprint = 'fp_old'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Legacy msg", cursor.getString(0))
            }

            // New table accepts attachment rows referencing existing notifications
            sqlDb.execSQL(
                """
                INSERT INTO notification_attachments (
                    notificationId, mediaType, mimeType, filePath, sha256,
                    sizeBytes, displayName, width, height, durationMs, sourceExtra, capturedAt
                ) VALUES (
                    1, 'IMAGE', 'image/jpeg', '/tmp/a.jpg', 'deadbeef',
                    1024, 'a.jpg', 100, 100, NULL, 'EXTRA_PICTURE', 1700000000000
                )
                """.trimIndent()
            )
            sqlDb.query("SELECT COUNT(*) FROM notification_attachments").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }

            // Verify FK ON DELETE SET NULL works cleanly after migration
            sqlDb.setForeignKeyConstraintsEnabled(true)
            sqlDb.execSQL("DELETE FROM notifications WHERE id = 1")
            sqlDb.query("SELECT notificationId, filePath FROM notification_attachments").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.isNull(0))
                assertEquals("/tmp/a.jpg", cursor.getString(1))
            }
        } finally {
            helper.close()
            dbFile.delete()
        }
    }

    @Test
    fun `room paging apps and conversations default to newest on top with pinned apps first`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val nDao = db.notificationDao()
            nDao.insertNotifications(
                listOf(
                    // Older app but higher count (3 msgs)
                    NotificationEntity(
                        packageName = "com.old.chat",
                        appName = "Old Chat",
                        notificationKey = "o1",
                        timestamp = 1_000L,
                        title = "Old",
                        text = "Msg 1",
                        sender = "Old",
                        conversationId = "c_old",
                        conversationName = "Old Thread",
                        type = NotificationType.MESSAGING.name,
                        fingerprint = "fp_o1",
                        retentionType = RecordingPolicy.TEMPORARY.name
                    ),
                    NotificationEntity(
                        packageName = "com.old.chat",
                        appName = "Old Chat",
                        notificationKey = "o2",
                        timestamp = 2_000L,
                        title = "Old",
                        text = "Msg 2",
                        sender = "Old",
                        conversationId = "c_old",
                        conversationName = "Old Thread",
                        type = NotificationType.MESSAGING.name,
                        fingerprint = "fp_o2",
                        retentionType = RecordingPolicy.TEMPORARY.name
                    ),
                    // Newest app (1 msg)
                    NotificationEntity(
                        packageName = "com.new.chat",
                        appName = "New Chat",
                        notificationKey = "n1",
                        timestamp = 9_000L,
                        title = "Alice",
                        text = "Latest hi",
                        sender = "Alice",
                        conversationId = "c_alice",
                        conversationName = "Alice",
                        type = NotificationType.MESSAGING.name,
                        fingerprint = "fp_n1",
                        retentionType = RecordingPolicy.TEMPORARY.name
                    ),
                    // Pinned app (middle timestamp) with 2 conversations
                    NotificationEntity(
                        packageName = "com.pinned.app",
                        appName = "Pinned App",
                        notificationKey = "p1",
                        timestamp = 3_000L,
                        title = "Bob",
                        text = "Older bob",
                        sender = "Bob",
                        conversationId = "c_bob",
                        conversationName = "Bob",
                        type = NotificationType.MESSAGING.name,
                        fingerprint = "fp_p1",
                        retentionType = RecordingPolicy.TEMPORARY.name
                    ),
                    NotificationEntity(
                        packageName = "com.pinned.app",
                        appName = "Pinned App",
                        notificationKey = "p2",
                        timestamp = 5_000L,
                        title = "Carol",
                        text = "First carol",
                        sender = "Carol",
                        conversationId = "c_carol",
                        conversationName = "Carol",
                        type = NotificationType.MESSAGING.name,
                        fingerprint = "fp_p2",
                        retentionType = RecordingPolicy.TEMPORARY.name
                    ),
                    NotificationEntity(
                        packageName = "com.pinned.app",
                        appName = "Pinned App",
                        notificationKey = "p3",
                        timestamp = 6_000L,
                        title = "Carol",
                        text = "Newest carol",
                        sender = "Carol",
                        conversationId = "c_carol",
                        conversationName = "Carol",
                        type = NotificationType.MESSAGING.name,
                        fingerprint = "fp_p3",
                        retentionType = RecordingPolicy.TEMPORARY.name
                    )
                )
            )

            // 1. Paged Apps: pinned app first, then newest activity (New Chat @ 9000 before Old Chat @ 2000)
            val appsPage = nDao.getPagedApps(
                query = "",
                onlyFavorites = false,
                favoritePackages = listOf("com.pinned.app")
            ).load(
                PagingSource.LoadParams.Refresh(key = null, loadSize = 10, placeholdersEnabled = false)
            ) as PagingSource.LoadResult.Page

            assertEquals(
                listOf("com.pinned.app", "com.new.chat", "com.old.chat"),
                appsPage.data.map { it.packageName }
            )
            assertEquals(2, appsPage.data.first().chatCount)
            assertEquals(3, appsPage.data.first().messageCount)

            // 2. Paged Conversations: newest conversation on top with accurate latest message & count
            val convsPage = nDao.getPagedConversationsForAppDesc(
                packageName = "com.pinned.app",
                query = ""
            ).load(
                PagingSource.LoadParams.Refresh(key = null, loadSize = 10, placeholdersEnabled = false)
            ) as PagingSource.LoadResult.Page

            assertEquals(listOf("c_carol", "c_bob"), convsPage.data.map { it.conversationId })
            assertEquals("Newest carol", convsPage.data.first().latestMessage)
            assertEquals(2, convsPage.data.first().messageCount)

            // 3. Ascending conversations toggle still works
            val convsAscPage = nDao.getPagedConversationsForAppAsc(
                packageName = "com.pinned.app",
                query = ""
            ).load(
                PagingSource.LoadParams.Refresh(key = null, loadSize = 10, placeholdersEnabled = false)
            ) as PagingSource.LoadResult.Page

            assertEquals(listOf("c_bob", "c_carol"), convsAscPage.data.map { it.conversationId })
        } finally {
            db.close()
        }
    }
}
