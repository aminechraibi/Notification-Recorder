package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.engine.ExclusionRuleMatcher
import com.example.domain.model.ExclusionMatchType

/**
 * Reusable dialog for creating a custom exclusion rule (keyword, exact match, or regex)
 * with built-in live regex validation, interactive Test button, and sample notification examples.
 */
@Composable
fun ExclusionRuleDialog(
    initialPattern: String = "",
    initialMatchType: ExclusionMatchType = ExclusionMatchType.KEYWORD,
    initialPackageName: String? = null,
    initialAppName: String? = null,
    initialDescription: String = "",
    onDismiss: () -> Unit,
    onSave: (pattern: String, matchType: ExclusionMatchType, packageName: String?, description: String) -> Unit
) {
    var pattern by remember { mutableStateOf(initialPattern) }
    var matchType by remember { mutableStateOf(initialMatchType) }
    var scopeToApp by remember { mutableStateOf(!initialPackageName.isNullOrBlank()) }
    var description by remember { mutableStateOf(initialDescription) }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Interactive regex/rule tester state
    var showTester by remember { mutableStateOf(initialMatchType == ExclusionMatchType.REGEX) }
    var sampleText by remember { mutableStateOf(ExclusionRuleMatcher.DEFAULT_TEST_EXAMPLES.first().sampleText) }
    var testResult by remember { mutableStateOf<ExclusionRuleMatcher.RegexTestResult?>(null) }

    val liveValidation = remember(pattern, matchType) {
        if (pattern.isBlank()) null
        else ExclusionRuleMatcher.isValidRule(pattern, matchType)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (!initialAppName.isNullOrBlank()) "Exclude Similar Notifications" else "Add Exclusion Rule",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Notifications matching this rule will be ignored automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExclusionMatchType.entries.forEach { type ->
                        val selected = matchType == type
                        FilterChip(
                            selected = selected,
                            onClick = {
                                matchType = type
                                validationError = null
                                testResult = null
                                if (type == ExclusionMatchType.REGEX) {
                                    showTester = true
                                }
                            },
                            label = { Text(type.label, maxLines = 1, softWrap = false) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("rule_type_${type.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = pattern,
                    onValueChange = {
                        pattern = it
                        validationError = null
                        testResult = null
                    },
                    label = {
                        Text(
                            when (matchType) {
                                ExclusionMatchType.KEYWORD -> "Keyword (e.g. battery, downloading)"
                                ExclusionMatchType.EXACT -> "Exact text match"
                                ExclusionMatchType.REGEX -> "Regex (e.g. ^\\d+\\s+messages?\\s+from)"
                            },
                            maxLines = 1
                        )
                    },
                    textStyle = if (matchType == ExclusionMatchType.REGEX) {
                        MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    isError = validationError != null || liveValidation?.first == false,
                    supportingText = {
                        val errorText = validationError ?: liveValidation?.takeIf { !it.first }?.second
                        when {
                            errorText != null -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(errorText, color = MaterialTheme.colorScheme.error)
                                }
                            }
                            matchType == ExclusionMatchType.REGEX && liveValidation?.first == true -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "Valid regex syntax",
                                        color = MaterialTheme.colorScheme.tertiary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_pattern_input")
                )

                // Collapsible Regex / Pattern Tester
                OutlinedButton(
                    onClick = { showTester = !showTester },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("toggle_regex_tester_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (showTester) "Hide Pattern Tester" else "Test with Examples",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                AnimatedVisibility(visible = showTester) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Try sample notification text:",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(ExclusionRuleMatcher.DEFAULT_TEST_EXAMPLES) { example ->
                                    SuggestionChip(
                                        onClick = {
                                            sampleText = example.sampleText
                                            testResult = ExclusionRuleMatcher.testPattern(pattern, matchType, example.sampleText)
                                        },
                                        label = {
                                            Text(
                                                example.label,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.testTag("regex_example_${example.label.lowercase().replace(" ", "_")}")
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = sampleText,
                                onValueChange = {
                                    sampleText = it
                                    testResult = null
                                },
                                label = { Text("Sample text", maxLines = 1) },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("regex_sample_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        testResult = ExclusionRuleMatcher.testPattern(pattern, matchType, sampleText)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("test_regex_button")
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Test", maxLines = 1)
                                }

                                if (matchType == ExclusionMatchType.REGEX && pattern.isBlank()) {
                                    TextButton(
                                        onClick = {
                                            pattern = "^\\d+\\s+messages?\\s+from\\s+\\d+\\s+chats?"
                                            sampleText = "3 messages from 3 chats"
                                            testResult = ExclusionRuleMatcher.testPattern(pattern, matchType, sampleText)
                                        },
                                        modifier = Modifier.testTag("insert_sample_regex_button")
                                    ) {
                                        Text("Use example", fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }

                            testResult?.let { result ->
                                val (bg, fg, headline) = when {
                                    !result.isValid -> Triple(
                                        MaterialTheme.colorScheme.errorContainer,
                                        MaterialTheme.colorScheme.onErrorContainer,
                                        result.errorMessage ?: "Invalid pattern"
                                    )
                                    result.isMatch -> Triple(
                                        MaterialTheme.colorScheme.tertiaryContainer,
                                        MaterialTheme.colorScheme.onTertiaryContainer,
                                        "Matched — will be excluded"
                                    )
                                    else -> Triple(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                        "No match — will be kept"
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = bg,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("regex_test_result")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = if (result.isValid && result.isMatch) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                                contentDescription = null,
                                                tint = fg,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = headline,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = fg
                                            )
                                        }
                                        if (result.isValid && result.isMatch && result.matchStart >= 0 && result.matchEnd <= sampleText.length) {
                                            val highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                            val highlighted = remember(sampleText, result.matchStart, result.matchEnd, highlightBg) {
                                                buildAnnotatedString {
                                                    append(sampleText.substring(0, result.matchStart))
                                                    withStyle(SpanStyle(background = highlightBg, fontWeight = FontWeight.Bold)) {
                                                        append(sampleText.substring(result.matchStart, result.matchEnd))
                                                    }
                                                    append(sampleText.substring(result.matchEnd))
                                                }
                                            }
                                            Text(
                                                text = highlighted,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = fg
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Note (optional)", maxLines = 1) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_description_input")
                )

                if (!initialPackageName.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Only for ${initialAppName ?: initialPackageName}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Leave off to apply to all apps",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = scopeToApp,
                            onCheckedChange = { scopeToApp = it },
                            modifier = Modifier.testTag("rule_scope_app_switch")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val (valid, error) = ExclusionRuleMatcher.isValidRule(pattern, matchType)
                    if (!valid) {
                        validationError = error
                    } else {
                        onSave(
                            pattern.trim(),
                            matchType,
                            if (scopeToApp) initialPackageName else null,
                            description.trim()
                        )
                    }
                },
                modifier = Modifier.testTag("save_exclusion_rule_button")
            ) {
                Text("Save Rule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
