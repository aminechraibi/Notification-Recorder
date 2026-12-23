package com.example.ui.screens.timeline

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.engine.ExclusionRuleMatcher
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationType
import com.example.ui.DateFilter
import com.example.ui.MainViewModel
import com.example.ui.components.CompactNotificationBubble
import com.example.ui.components.CompactSearchBar
import com.example.ui.components.DateGroupHeader
import com.example.ui.components.DateGroupedRow
import com.example.ui.components.ExclusionRuleDialog
import com.example.ui.components.groupNotificationsByDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val timelineState by viewModel.timelineState.collectAsStateWithLifecycle()
    var excludeDialogTarget by remember { mutableStateOf<NotificationItem?>(null) }
    var showSenderMenu by remember { mutableStateOf(false) }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }

    val activeFilterCount = remember(
        timelineState.selectedType,
        timelineState.selectedDateFilter,
        timelineState.selectedPackage,
        timelineState.selectedSender
    ) {
        listOf(
            timelineState.selectedType != null,
            timelineState.selectedDateFilter != DateFilter.ALL,
            timelineState.selectedPackage != null,
            timelineState.selectedSender != null
        ).count { it }
    }

    // Group notifications into minimalist date sections
    val groupedRows = remember(timelineState.notifications) {
        groupNotificationsByDate(timelineState.notifications)
    }

    excludeDialogTarget?.let { target ->
        ExclusionRuleDialog(
            initialPattern = ExclusionRuleMatcher.suggestPattern(target.title, target.text, target.appName),
            initialPackageName = target.packageName,
            initialAppName = target.appName,
            initialDescription = "From ${target.appName}",
            onDismiss = { excludeDialogTarget = null },
            onSave = { pattern, matchType, pkg, desc ->
                viewModel.addExclusionRule(pattern, matchType, pkg, desc)
                excludeDialogTarget = null
                Toast.makeText(context, "Exclusion rule created", Toast.LENGTH_SHORT).show()
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("timeline_screen")
    ) {
        // Compact Search & Collapsible Filter Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                CompactSearchBar(
                    query = timelineState.searchQuery,
                    onQueryChange = { viewModel.setSearchQuery(it) },
                    placeholder = "Search messages, senders, apps...",
                    searchTestTag = "search_text_field",
                    clearButtonTestTag = "clear_search_button",
                    showFilterToggle = true,
                    filtersExpanded = filtersExpanded,
                    activeFilterCount = activeFilterCount,
                    onToggleFilters = { filtersExpanded = !filtersExpanded },
                    filterButtonTestTag = "toggle_filters_button"
                )

                // Collapsible Filters & Quick Tools Panel (hidden by default for maximum space)
                AnimatedVisibility(visible = filtersExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Type Filter Chips
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                val isAllSelected = timelineState.selectedType == null
                                FilterChip(
                                    selected = isAllSelected,
                                    onClick = { viewModel.setSelectedType(null) },
                                    leadingIcon = if (isAllSelected) {
                                        { Icon(Icons.Default.Done, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    label = {
                                        Text(
                                            "All (${timelineState.totalCount})",
                                            fontWeight = if (isAllSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isAllSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    ),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.testTag("filter_all")
                                )
                            }
                            items(NotificationType.entries) { type ->
                                val isSelected = timelineState.selectedType == type
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.setSelectedType(if (isSelected) null else type) },
                                    leadingIcon = if (isSelected) {
                                        { Icon(Icons.Default.Done, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    label = {
                                        Text(
                                            type.label,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    ),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.testTag("filter_${type.name.lowercase()}")
                                )
                            }
                        }

                        // Date, Sender, Sort & Select Chips
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(DateFilter.entries) { dateFilter ->
                                val isSelected = timelineState.selectedDateFilter == dateFilter
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.setSelectedDateFilter(dateFilter) },
                                    leadingIcon = if (isSelected) {
                                        { Icon(Icons.Default.Done, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    label = {
                                        Text(
                                            dateFilter.label,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    ),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.testTag("date_filter_${dateFilter.name.lowercase()}")
                                )
                            }

                            if (timelineState.availableSenders.isNotEmpty()) {
                                item {
                                    Box {
                                        FilterChip(
                                            selected = timelineState.selectedSender != null,
                                            onClick = {
                                                if (timelineState.selectedSender != null) {
                                                    viewModel.setSelectedSender(null)
                                                } else {
                                                    showSenderMenu = true
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Default.Person,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    timelineState.selectedSender?.let { "$it ✕" } ?: "Sender",
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(
                                                1.dp,
                                                if (timelineState.selectedSender != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                            ),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                            ),
                                            modifier = Modifier.testTag("sender_filter_chip")
                                        )

                                        DropdownMenu(
                                            expanded = showSenderMenu,
                                            onDismissRequest = { showSenderMenu = false }
                                        ) {
                                            timelineState.availableSenders.take(20).forEach { sender ->
                                                DropdownMenuItem(
                                                    text = { Text(sender, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                    onClick = {
                                                        showSenderMenu = false
                                                        viewModel.setSelectedSender(sender)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.toggleSortOrder() },
                                    leadingIcon = {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Sort,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            if (timelineState.isSortNewestFirst) "Newest" else "Oldest",
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.testTag("toggle_sort_button")
                                )
                            }

                            item {
                                FilterChip(
                                    selected = timelineState.isMultiSelectMode,
                                    onClick = { viewModel.toggleMultiSelectMode() },
                                    leadingIcon = {
                                        Icon(
                                            if (timelineState.isMultiSelectMode) Icons.Default.CheckCircle else Icons.Default.SelectAll,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            if (timelineState.isMultiSelectMode) "Done" else "Select",
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (timelineState.isMultiSelectMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    ),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.testTag("toggle_multi_select_button")
                                )
                            }

                            if (timelineState.selectedPackage != null) {
                                item {
                                    FilterChip(
                                        selected = true,
                                        onClick = { viewModel.setSelectedPackage(null) },
                                        label = { Text("App Filter ✕", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.testTag("clear_app_filter_chip")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), thickness = 1.dp)

        // Multi-Select Bar
        AnimatedVisibility(visible = timelineState.isMultiSelectMode) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("multi_select_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${timelineState.selectedIds.size} Selected",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { viewModel.selectAll(timelineState.notifications.map { it.id }) },
                            modifier = Modifier.testTag("select_all_button")
                        ) {
                            Text("All", fontWeight = FontWeight.Bold)
                        }

                        IconButton(
                            onClick = {
                                val selectedItems = timelineState.notifications.filter {
                                    timelineState.selectedIds.contains(it.id)
                                }
                                if (selectedItems.isNotEmpty()) {
                                    copyToClipboard(context, "Notifications", viewModel.getExportText(selectedItems))
                                    Toast.makeText(context, "Copied ${selectedItems.size} records", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = timelineState.selectedIds.isNotEmpty(),
                            modifier = Modifier.testTag("copy_selected_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Selected")
                        }

                        IconButton(
                            onClick = { viewModel.deleteSelectedNotifications() },
                            enabled = timelineState.selectedIds.isNotEmpty(),
                            modifier = Modifier.testTag("delete_selected_button")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Selected", tint = MaterialTheme.colorScheme.error)
                        }

                        IconButton(
                            onClick = { viewModel.clearSelection() },
                            modifier = Modifier.testTag("cancel_selection_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel")
                        }
                    }
                }
            }
        }

        // Minimalist Date-Grouped Bubble List or Empty State
        if (timelineState.notifications.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("empty_timeline_view"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (timelineState.searchQuery.isNotBlank()) "No matches for '${timelineState.searchQuery}'" else "No Recorded Notifications",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (timelineState.searchQuery.isNotBlank()) "Try adjusting your search or filter chips." else "Incoming notifications and messages will appear here grouped by date.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("notification_list"),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = groupedRows,
                    key = { row ->
                        when (row) {
                            is DateGroupedRow.DateHeader -> row.key
                            is DateGroupedRow.MessageRow -> "msg_${row.item.id}"
                        }
                    }
                ) { row ->
                    when (row) {
                        is DateGroupedRow.DateHeader -> DateGroupHeader(row.label)
                        is DateGroupedRow.MessageRow -> NotificationBubble(
                            item = row.item,
                            isSelected = timelineState.selectedIds.contains(row.item.id),
                            isMultiSelectMode = timelineState.isMultiSelectMode,
                            onToggleSelect = { viewModel.toggleSelection(row.item.id) },
                            onDelete = { viewModel.deleteNotification(row.item.id) },
                            onFilterApp = { viewModel.setSelectedPackage(row.item.packageName) },
                            onFilterSender = { row.item.sender?.let(viewModel::setSelectedSender) },
                            onExcludeSimilar = { excludeDialogTarget = row.item },
                            onDisableApp = {
                                viewModel.disableRecordingForApp(row.item.packageName, row.item.appName)
                                Toast.makeText(
                                    context,
                                    "Disabled recording for ${row.item.appName}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationBubble(
    item: NotificationItem,
    isSelected: Boolean,
    isMultiSelectMode: Boolean,
    onToggleSelect: () -> Unit,
    onDelete: () -> Unit,
    onFilterApp: () -> Unit,
    onFilterSender: () -> Unit,
    onExcludeSimilar: () -> Unit,
    onDisableApp: () -> Unit
) {
    CompactNotificationBubble(
        item = item,
        isSelected = isSelected,
        isMultiSelectMode = isMultiSelectMode,
        onToggleSelect = onToggleSelect,
        onDelete = onDelete,
        showAppName = true,
        showAppIcon = true,
        testTagPrefix = "notification_card",
        onFilterApp = onFilterApp,
        onFilterSender = onFilterSender,
        onExcludeSimilar = onExcludeSimilar,
        onDisableApp = onDisableApp
    )
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
