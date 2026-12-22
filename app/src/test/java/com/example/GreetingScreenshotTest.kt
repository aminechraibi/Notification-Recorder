package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationType
import com.example.domain.model.RecordingPolicy
import com.example.ui.screens.timeline.NotificationBubble
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class GreetingScreenshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun notification_card_screenshot() {
        val sampleItem = NotificationItem(
            id = 1L,
            packageName = "com.whatsapp",
            appName = "WhatsApp",
            notificationKey = "wa_key_1",
            timestamp = 1718000000000L,
            title = "Family Group",
            text = "Dinner is ready! See everyone soon 🍽️",
            sender = "Mom",
            conversationId = "family_group",
            conversationName = "Family Group",
            type = NotificationType.MESSAGING,
            fingerprint = "mock_fingerprint",
            retentionType = RecordingPolicy.PERMANENT
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        NotificationBubble(
                            item = sampleItem,
                            isSelected = false,
                            isMultiSelectMode = false,
                            onToggleSelect = {},
                            onDelete = {},
                            onFilterApp = {},
                            onFilterSender = {},
                            onExcludeSimilar = {},
                            onDisableApp = {}
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/greeting.png")
    }
}
