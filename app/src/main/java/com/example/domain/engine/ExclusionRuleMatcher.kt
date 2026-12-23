package com.example.domain.engine

import com.example.domain.model.ExclusionMatchType
import com.example.domain.model.ExclusionRule
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

/**
 * Evaluates custom exclusion rules (keyword, exact match, regex) against incoming notifications
 * and validates user-supplied regex patterns safely.
 */
object ExclusionRuleMatcher {

    private const val MAX_REGEX_LENGTH = 200
    private const val MAX_INPUT_LENGTH = 2000

    fun isValidRule(pattern: String, matchType: ExclusionMatchType): Pair<Boolean, String?> {
        val trimmed = pattern.trim()
        if (trimmed.isEmpty()) {
            return Pair(false, "Pattern cannot be empty")
        }
        if (trimmed.length > MAX_REGEX_LENGTH) {
            return Pair(false, "Pattern is too long (max $MAX_REGEX_LENGTH characters)")
        }
        if (matchType == ExclusionMatchType.REGEX) {
            return try {
                Pattern.compile(trimmed, Pattern.CASE_INSENSITIVE)
                Pair(true, null)
            } catch (e: PatternSyntaxException) {
                Pair(false, "Invalid regex: ${e.description}")
            }
        }
        return Pair(true, null)
    }

    fun matchesAny(
        rules: List<ExclusionRule>,
        packageName: String,
        title: String,
        text: String,
        sender: String?
    ): ExclusionRule? {
        for (rule in rules) {
            if (!rule.isEnabled) continue
            if (matches(rule, packageName, title, text, sender)) {
                return rule
            }
        }
        return null
    }

    fun matches(
        rule: ExclusionRule,
        packageName: String,
        title: String,
        text: String,
        sender: String?
    ): Boolean {
        if (!rule.isEnabled) return false
        val scopedPkg = rule.packageName?.trim()
        if (!scopedPkg.isNullOrEmpty() && !scopedPkg.equals(packageName, ignoreCase = true)) {
            return false
        }

        val pattern = rule.pattern.trim()
        if (pattern.isEmpty()) return false

        val safeTitle = title.take(MAX_INPUT_LENGTH)
        val safeText = text.take(MAX_INPUT_LENGTH)
        val safeSender = sender?.take(MAX_INPUT_LENGTH).orEmpty()
        val combined = "$safeTitle\n$safeText\n$safeSender"

        return when (rule.matchType) {
            ExclusionMatchType.KEYWORD -> {
                safeTitle.contains(pattern, ignoreCase = true) ||
                    safeText.contains(pattern, ignoreCase = true) ||
                    safeSender.contains(pattern, ignoreCase = true)
            }
            ExclusionMatchType.EXACT -> {
                safeTitle.trim().equals(pattern, ignoreCase = true) ||
                    safeText.trim().equals(pattern, ignoreCase = true) ||
                    safeSender.trim().equals(pattern, ignoreCase = true)
            }
            ExclusionMatchType.REGEX -> {
                if (pattern.length > MAX_REGEX_LENGTH) return false
                try {
                    val compiled = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE)
                    compiled.matcher(safeTitle).find() ||
                        compiled.matcher(safeText).find() ||
                        compiled.matcher(safeSender).find() ||
                        compiled.matcher(combined).find()
                } catch (_: Exception) {
                    false
                }
            }
        }
    }

    /**
     * Suggests a clean default exclusion keyword from an unwanted notification.
     */
    fun suggestPattern(title: String, text: String, appName: String): String {
        val cleanTitle = title.trim()
        if (cleanTitle.isNotEmpty() && !cleanTitle.equals(appName.trim(), ignoreCase = true) && cleanTitle.length <= 60) {
            return cleanTitle
        }
        val cleanText = text.trim()
        if (cleanText.isNotEmpty()) {
            return cleanText.lineSequence().first().take(60).trim()
        }
        return cleanTitle.take(60)
    }

    data class TestExample(val label: String, val sampleText: String)

    data class RegexTestResult(
        val isValid: Boolean,
        val errorMessage: String? = null,
        val isMatch: Boolean = false,
        val matchedValue: String? = null,
        val matchStart: Int = -1,
        val matchEnd: Int = -1
    )

    val DEFAULT_TEST_EXAMPLES = listOf(
        TestExample("3 msgs", "3 messages from 3 chats"),
        TestExample("Battery", "Battery low: 15% remaining"),
        TestExample("Download", "Downloading update (45%)"),
        TestExample("USB debug", "USB debugging connected"),
        TestExample("Chat", "Sarah: Hey, are you free tonight?")
    )

    /**
     * Validates a rule pattern and tests it against a single sample notification text,
     * returning the match span so the UI can highlight what matched.
     */
    fun testPattern(
        pattern: String,
        matchType: ExclusionMatchType,
        sampleText: String
    ): RegexTestResult {
        val (valid, error) = isValidRule(pattern, matchType)
        if (!valid) {
            return RegexTestResult(isValid = false, errorMessage = error)
        }
        val trimmedPattern = pattern.trim()
        val safeSample = sampleText.take(MAX_INPUT_LENGTH)
        return when (matchType) {
            ExclusionMatchType.KEYWORD -> {
                val idx = safeSample.indexOf(trimmedPattern, ignoreCase = true)
                if (idx >= 0) {
                    RegexTestResult(
                        isValid = true,
                        isMatch = true,
                        matchedValue = safeSample.substring(idx, idx + trimmedPattern.length),
                        matchStart = idx,
                        matchEnd = idx + trimmedPattern.length
                    )
                } else {
                    RegexTestResult(isValid = true, isMatch = false)
                }
            }
            ExclusionMatchType.EXACT -> {
                val trimmedSample = safeSample.trim()
                val matches = trimmedSample.equals(trimmedPattern, ignoreCase = true)
                if (matches) {
                    val idx = safeSample.indexOf(trimmedSample)
                    RegexTestResult(
                        isValid = true,
                        isMatch = true,
                        matchedValue = trimmedSample,
                        matchStart = idx.coerceAtLeast(0),
                        matchEnd = idx.coerceAtLeast(0) + trimmedSample.length
                    )
                } else {
                    RegexTestResult(isValid = true, isMatch = false)
                }
            }
            ExclusionMatchType.REGEX -> {
                try {
                    val matcher = Pattern.compile(trimmedPattern, Pattern.CASE_INSENSITIVE)
                        .matcher(safeSample)
                    if (matcher.find()) {
                        RegexTestResult(
                            isValid = true,
                            isMatch = true,
                            matchedValue = matcher.group(),
                            matchStart = matcher.start(),
                            matchEnd = matcher.end()
                        )
                    } else {
                        RegexTestResult(isValid = true, isMatch = false)
                    }
                } catch (e: PatternSyntaxException) {
                    RegexTestResult(isValid = false, errorMessage = "Invalid regex: ${e.description}")
                }
            }
        }
    }
}
