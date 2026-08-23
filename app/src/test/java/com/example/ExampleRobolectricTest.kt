package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.engine.DeduplicationEngine
import com.example.domain.engine.ProgressTracker
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationType
import com.example.domain.model.RecordingPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Notification Recorder", appName)
    }

    @Test
    fun `deduplication engine handles cumulative WhatsApp style messaging`() {
        val engine = DeduplicationEngine()
        val pkg = "com.whatsapp"
        val conv = "group_123"

        // Update 1: A
        val msg1 = engine.extractNovelMessages(pkg, conv, "Hello Alice")
        assertEquals(listOf("Hello Alice"), msg1)

        // Update 2: A + B
        val msg2 = engine.extractNovelMessages(pkg, conv, "Hello Alice\nHow are you?")
        assertEquals(listOf("How are you?"), msg2)

        // Update 3: A + B + C
        val msg3 = engine.extractNovelMessages(pkg, conv, "Hello Alice\nHow are you?\nSee you at 5pm!")
        assertEquals(listOf("See you at 5pm!"), msg3)
    }

    @Test
    fun `deduplication engine detects identical repeats`() {
        val engine = DeduplicationEngine()
        val fp1 = engine.computeFingerprint(
            packageName = "com.example.chat",
            conversationId = "chat1",
            sender = "Bob",
            title = "Bob",
            content = "Hey there",
            timestamp = 1000000L
        )

        assertFalse(engine.isInMemoryDuplicate(fp1))
        engine.registerFingerprint(fp1, 1000000L)
        assertTrue(engine.isInMemoryDuplicate(fp1))
    }

    @Test
    fun `progress tracker records only the first event and ignores 0 to 100 percent updates`() {
        val tracker = ProgressTracker()
        val pkg = "com.android.chrome"
        val key = "chrome_download_1"

        // 0%
        val (isProgress0, shouldRecord0) = tracker.evaluateProgress(
            packageName = pkg,
            notificationKey = key,
            title = "Downloading file.zip",
            text = "0% completed",
            progress = 0,
            progressMax = 100,
            isIndeterminate = false,
            isOngoing = true
        )
        assertTrue(isProgress0)
        assertTrue(shouldRecord0) // First event recorded!

        // 1%, 5%, 50%, 99%, 100% updates
        val percentages = listOf(1, 5, 25, 50, 75, 99, 100)
        for (p in percentages) {
            val (isProg, shouldRec) = tracker.evaluateProgress(
                packageName = pkg,
                notificationKey = key,
                title = "Downloading file.zip",
                text = "$p% completed",
                progress = p,
                progressMax = 100,
                isIndeterminate = false,
                isOngoing = true
            )
            assertTrue(isProg)
            assertFalse(shouldRec) // Must NOT record duplicate progress updates!
        }

        // Notification is removed (download completed/closed)
        tracker.onNotificationRemoved(pkg, key)
        assertFalse(tracker.isOperationActive(pkg, key))

        // A new download starts with the same app -> new first event!
        val (isProgressNew, shouldRecordNew) = tracker.evaluateProgress(
            packageName = pkg,
            notificationKey = key,
            title = "Downloading next_file.pdf",
            text = "0% completed",
            progress = 0,
            progressMax = 100,
            isIndeterminate = false,
            isOngoing = true
        )
        assertTrue(isProgressNew)
        assertTrue(shouldRecordNew)
    }

    @Test
    fun `unicode and RTL emoji message fingerprinting`() {
        val engine = DeduplicationEngine()
        val fpArabic = engine.computeFingerprint(
            packageName = "com.telegram.messenger",
            conversationId = "arabic_chat",
            sender = "أحمد",
            title = "مرحبا بك",
            content = "السلام عليكم ورحمة الله وبركاته 🌸🚀",
            timestamp = 2000000L
        )
        assertTrue(fpArabic.isNotBlank())
        assertEquals(64, fpArabic.length) // 256-bit hex hash
    }

    @Test
    fun `default recording policy is temporary`() {
        assertEquals(RecordingPolicy.TEMPORARY, RecordingPolicy.fromString(null))
        assertEquals(RecordingPolicy.TEMPORARY, RecordingPolicy.fromString("invalid_value"))
        val notif = NotificationItem(
            packageName = "com.test",
            appName = "Test App",
            notificationKey = "key1",
            timestamp = 100L,
            title = "Title",
            text = "Text",
            fingerprint = "fp"
        )
        assertEquals(RecordingPolicy.TEMPORARY, notif.retentionType)
    }
}
