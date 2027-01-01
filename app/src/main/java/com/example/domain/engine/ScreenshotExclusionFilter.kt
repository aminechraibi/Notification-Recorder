package com.example.domain.engine

import android.service.notification.StatusBarNotification
import java.util.regex.Pattern

/**
 * Excludes screenshot-generated notifications strictly from Android/System UI and OEM screenshot
 * utilities, while preserving genuine media notifications (including screenshots shared by people)
 * from messaging, email, social, or other user applications.
 */
object ScreenshotExclusionFilter {

    private val SYSTEM_SCREENSHOT_PACKAGES = setOf(
        "com.android.systemui",
        "android",
        "com.samsung.android.app.smartcapture",
        "com.sec.android.app.screencapture",
        "com.miui.screenshot",
        "com.coloros.screenshot",
        "com.oplus.screenshot",
        "com.oneplus.screenshot",
        "com.huawei.screenrecorder",
        "com.huawei.screenshot",
        "com.motorola.screenshoteditor",
        "com.google.android.apps.screenshot",
        "com.asus.stitchimage",
        "com.sonyericsson.screenshot",
        "com.vivo.upslide"
    )

    private val SCREENSHOT_PACKAGE_SUFFIX_REGEX = Regex(
        "(^|\\.)((systemui)|(smartcapture)|(screencapture)|(screenshot(editor)?))$",
        RegexOption.IGNORE_CASE
    )

    private val SCREENSHOT_TEXT_PATTERNS = listOf(
        Pattern.compile("\\bscreenshot\\s+(saved|captured|taken|copied|created|deleted)\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\b(saving|taking|capturing)\\s+(a\\s+)?screenshot\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bcaptured\\s+screenshot\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bscrolling\\s+screenshot\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("^screenshot$", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bcapture\\s+d['’]?[ée]cran\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bcaptura\\s+de\\s+pantalla\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bbildschirmfoto\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bschermafbeelding\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bскриншот\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("스크린샷", Pattern.CASE_INSENSITIVE),
        Pattern.compile("スクリーンショット", Pattern.CASE_INSENSITIVE),
        Pattern.compile("屏幕截图|螢幕截圖|已截屏", Pattern.CASE_INSENSITIVE),
        Pattern.compile("لقطة\\s+شاشة", Pattern.CASE_INSENSITIVE)
    )

    private val SCREENSHOT_ID_HINTS = listOf(
        "screenshot",
        "smartcapture",
        "screen_capture",
        "screencapture",
        "scn_capture"
    )

    fun isSystemScreenshotPackage(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return false
        if (pkg in SYSTEM_SCREENSHOT_PACKAGES) return true
        if (SCREENSHOT_PACKAGE_SUFFIX_REGEX.containsMatchIn(pkg)) {
            return true
        }
        return false
    }

    fun isScreenshotNotification(sbn: StatusBarNotification): Boolean {
        val pkg = sbn.packageName.orEmpty()
        val notification = sbn.notification
        val extras = notification?.extras
        val title = extras?.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras?.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras?.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString()
            ?: ""
        val channelId = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            notification?.channelId
        } else {
            null
        }
        return isScreenshotNotification(
            packageName = pkg,
            channelId = channelId,
            tag = sbn.tag,
            title = title,
            text = text
        )
    }

    /**
     * Returns true ONLY for screenshot-generated notifications originating from Android/System UI
     * or dedicated OEM screenshot tools. Genuine notifications from WhatsApp, Telegram, Gmail, etc.
     * always return false even if they contain the word "screenshot" or attach a screenshot image.
     */
    fun isScreenshotNotification(
        packageName: String,
        channelId: String?,
        tag: String?,
        title: String,
        text: String
    ): Boolean {
        if (!isSystemScreenshotPackage(packageName)) {
            return false
        }

        val normalizedChannel = channelId?.trim()?.lowercase().orEmpty()
        val normalizedTag = tag?.trim()?.lowercase().orEmpty()
        if (SCREENSHOT_ID_HINTS.any { normalizedChannel.contains(it) || normalizedTag.contains(it) }) {
            return true
        }

        val cleanTitle = NotificationProcessor.normalizeText(title)
        val cleanText = NotificationProcessor.normalizeText(text)
        if (SCREENSHOT_TEXT_PATTERNS.any {
                it.matcher(cleanTitle).find() || it.matcher(cleanText).find()
            }
        ) {
            return true
        }

        return false
    }
}
