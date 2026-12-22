package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.engine.ExclusionRuleMatcher
import com.example.domain.model.ExclusionMatchType

/**
 * Reusable dialog for creating a custom exclusion rule (keyword, exact match, or regex).
 * Also used for "Exclude similar notifications" directly from a notification menu.
 */
@Composable
fun ExclusionRuleDialog(
    initialPattern: String = "",
    initialPackageName: String? = null,
    initialAppName: String? = null,
    initialDescription: String = "",
    onDismiss: () -> Unit,
    onSave: (pattern: String, matchType: ExclusionMatchType, packageName: String?, description: String) -> Unit
) {
    var pattern by remember { mutableStateOf(initialPattern) }
    var matchType by remember { mutableStateOf(ExclusionMatchType.KEYWORD) }
    var scopeToApp by remember { mutableStateOf(!initialPackageName.isNullOrBlank()) }
    var description by remember { mutableStateOf(initialDescription) }
    var validationError by remember { mutableStateOf<String?>(null) }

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
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                            },
                            label = { Text(type.label, maxLines = 1) },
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
                    },
                    label = {
                        Text(
                            when (matchType) {
                                ExclusionMatchType.KEYWORD -> "Keyword (e.g. battery, downloading)"
                                ExclusionMatchType.EXACT -> "Exact text match"
                                ExclusionMatchType.REGEX -> "Regex pattern (e.g. ^\\d+%\\s+complete)"
                            }
                        )
                    },
                    isError = validationError != null,
                    supportingText = validationError?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_pattern_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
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
