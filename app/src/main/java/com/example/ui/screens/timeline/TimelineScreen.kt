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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.ui.components.ClickableUrlText
import com.example.ui.components.ExclusionRuleDialog
import com.example.ui.components.NotificationDetailDialog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private sealed class TimelineRow {
    data class DateHeader(val label: String, val key: String) : TimelineRow()
    data class MessageRow(val item: NotificationItem) : TimelineRow()
}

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

    // Group notifications into minimalist date sections
    val groupedRows = remember(timelineState.notifications) {
        val headerFmt = SimpleDateFormat("EEEE, MMM d, yyyy", Locale.getDefault())
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val nowCal = Calendar.getInstance()
        val todayKey = keyFmt.format(nowCal.time)
        val yestCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterdayKey = keyFmt.format(yestCal.time)

        val rows = mutableListOf<TimelineRow>()
        var lastDateKey: String? = null
        timelineState.notifications.forEach { item ->
            val date = Date(item.timestamp)
            val dateKey = keyFmt.format(date)
            if (dateKey != lastDateKey) {
                val label = when (dateKey) {
                    todayKey -> "Today"
                    yesterdayKey -> "Yesterday"
                    else -> headerFmt.format(date)
                }
                rows.add(TimelineRow.DateHeader(label, "header_$dateKey"))
                lastDateKey = dateKey
            }
            rows.add(TimelineRow.MessageRow(item))
        }
        rows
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
        // Search & Filter Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = timelineState.searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("search_text_field"),
                        placeholder = {
                            Text(
                                "Search messages, senders, apps...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = "Search",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingIcon = {
                            if (timelineState.searchQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { viewModel.setSearchQuery("") },
                                    modifier = Modifier.testTag("clear_search_button")
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Clear search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = { viewModel.toggleSortOrder() },
                        modifier = Modifier.testTag("toggle_sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = "Toggle sort order",
                            tint = if (timelineState.isSortNewestFirst) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = { viewModel.toggleMultiSelectMode() },
                        modifier = Modifier.testTag("toggle_multi_select_button")
                    ) {
                        Icon(
                            imageVector = if (timelineState.isMultiSelectMode) Icons.Default.CheckCircle else Icons.Default.SelectAll,
                            contentDescription = "Multi-select",
                            tint = if (timelineState.isMultiSelectMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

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
                            label = {
                                Text(
                                    "All (${timelineState.totalCount})",
                                    fontWeight = if (isAllSelected) FontWeight.Bold else FontWeight.Medium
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
                            label = {
                                Text(
                                    type.label,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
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

                // Date, Sender & Active App Filter Chips
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    items(DateFilter.entries) { dateFilter ->
                        val isSelected = timelineState.selectedDateFilter == dateFilter
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.setSelectedDateFilter(dateFilter) },
                            label = {
                                Text(
                                    dateFilter.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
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
                                            maxLines = 1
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

                    if (timelineState.selectedPackage != null) {
                        item {
                            FilterChip(
                                selected = true,
                                onClick = { viewModel.setSelectedPackage(null) },
                                label = { Text("App Filter ✕", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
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
                            is TimelineRow.DateHeader -> row.key
                            is TimelineRow.MessageRow -> "msg_${row.item.id}"
                        }
                    }
                ) { row ->
                    when (row) {
                        is TimelineRow.DateHeader -> DateGroupHeader(row.label)
                        is TimelineRow.MessageRow -> NotificationBubble(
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
private fun DateGroupHeader(label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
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
    val context = LocalContext.current
    var showDetailDialog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val formattedTime = remember(item.timestamp) { timeFormat.format(Date(item.timestamp)) }
    val displaySender = remember(item.sender, item.title, item.appName) {
        item.sender?.takeIf { it.isNotBlank() && !it.equals(item.appName, ignoreCase = true) }
            ?: item.title.takeIf { it.isNotBlank() && !it.equals(item.appName, ignoreCase = true) }
            ?: item.appName
    }

    if (showDetailDialog) {
        NotificationDetailDialog(
            item = item,
            onDismiss = { showDetailDialog = false }
        )
    }

    val (avatarBg, avatarFg, defaultIcon) = when (item.type) {
        NotificationType.MESSAGING -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.tertiary,
            Icons.AutoMirrored.Filled.Chat
        )
        NotificationType.PROGRESS -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.secondary,
            Icons.Default.Download
        )
        NotificationType.SYSTEM -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary,
            Icons.Default.Notifications
        )
        NotificationType.STANDARD -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.Notifications
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        // Compact App/Category Avatar beside the bubble
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(34.dp)
                .clip(CircleShape)
                .background(avatarBg)
                .border(1.dp, avatarFg.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isMultiSelectMode && isSelected) Icons.Default.CheckCircle else defaultIcon,
                contentDescription = item.appName,
                tint = if (isMultiSelectMode && isSelected) MaterialTheme.colorScheme.primary else avatarFg,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Compact Minimalist Message Bubble
        Surface(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp))
                .combinedClickable(
                    onClick = {
                        if (isMultiSelectMode) onToggleSelect() else showDetailDialog = true
                    },
                    onLongClick = {
                        if (isMultiSelectMode) onToggleSelect() else showMenu = true
                    }
                )
                .testTag("notification_card_${item.id}"),
            color = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp),
            border = BorderStroke(
                1.dp,
                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            )
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 2.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isMultiSelectMode) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = if (isSelected) "Selected" else "Not selected",
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = displaySender,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (!displaySender.equals(item.appName, ignoreCase = true)) {
                                Text(
                                    text = " • ${item.appName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }

                    if (!item.conversationName.isNullOrBlank() &&
                        !item.conversationName.equals(displaySender, ignoreCase = true) &&
                        !item.conversationName.equals(item.appName, ignoreCase = true)
                    ) {
                        Text(
                            text = item.conversationName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (item.text.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        ClickableUrlText(
                            text = item.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            linkColor = MaterialTheme.colorScheme.primary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Full 48.dp touch target three-dot context menu
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.testTag("more_menu_button_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Notification actions",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("View Full Details") },
                            leadingIcon = { Icon(Icons.Default.OpenInFull, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                showDetailDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Copy") },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                val content = if (item.title.isNotBlank()) "${item.title}\n${item.text}" else item.text
                                copyToClipboard(context, "Notification", content)
                                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Share") },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                val fullContent = if (item.title.isNotBlank()) "${item.title}\n${item.text}" else item.text
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "[${item.appName}] $fullContent")
                                }
                                val shareIntent = Intent.createChooser(sendIntent, "Share Notification")
                                shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(shareIntent)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Filter by ${item.appName}") },
                            leadingIcon = { Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                onFilterApp()
                            }
                        )
                        if (!item.sender.isNullOrBlank()) {
                            DropdownMenuItem(
                                text = { Text("Filter by ${item.sender}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    onFilterSender()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Exclude Similar") },
                            leadingIcon = { Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                onExcludeSimilar()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Disable ${item.appName}") },
                            leadingIcon = { Icon(Icons.Default.NotificationsOff, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                onDisableApp()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
