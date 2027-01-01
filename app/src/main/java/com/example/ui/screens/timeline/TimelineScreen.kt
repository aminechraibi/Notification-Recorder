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
import androidx.compose.material3.CircularProgressIndicator
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.example.ui.components.ExclusionRuleDialog
import com.example.ui.components.MultiSelectActionBar
import com.example.ui.components.copyTextToClipboard
import com.example.ui.components.dateKeyAndLabel
import com.example.ui.components.groupNotificationsByDate
import com.example.ui.components.shareTextContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val timelineState by viewModel.timelineState.collectAsStateWithLifecycle()
    val pagedItems = viewModel.pagedTimeline.collectAsLazyPagingItems()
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

        // Multi-Select Bar (Copy, Share, Delete, All/None, Close)
        AnimatedVisibility(visible = timelineState.isMultiSelectMode) {
            val loadedItems = pagedItems.itemSnapshotList.items
            MultiSelectActionBar(
                selectedCount = timelineState.selectedIds.size,
                totalCount = loadedItems.size,
                onToggleSelectAll = {
                    if (timelineState.selectedIds.size == loadedItems.size && loadedItems.isNotEmpty()) {
                        viewModel.clearSelection()
                        viewModel.toggleMultiSelectMode()
                    } else {
                        viewModel.selectAll(loadedItems.map { it.id })
                    }
                },
                onCopy = {
                    val selectedItems = loadedItems.filter {
                        timelineState.selectedIds.contains(it.id)
                    }
                    if (selectedItems.isNotEmpty()) {
                        copyTextToClipboard(
                            context = context,
                            label = "Notifications",
                            text = viewModel.getExportText(selectedItems),
                            toastMessage = "Copied ${selectedItems.size} records"
                        )
                    }
                },
                onShare = {
                    val selectedItems = loadedItems.filter {
                        timelineState.selectedIds.contains(it.id)
                    }
                    if (selectedItems.isNotEmpty()) {
                        shareTextContent(
                            context = context,
                            title = "${selectedItems.size} Notifications",
                            text = viewModel.getExportText(selectedItems)
                        )
                    }
                },
                onDelete = { viewModel.deleteSelectedNotifications() },
                onClose = { viewModel.clearSelection() },
                testTagPrefix = "timeline_select"
            )
        }

        // Minimalist Date-Grouped Paged Bubble List or Empty State
        val isRefreshing = pagedItems.loadState.refresh is LoadState.Loading
        if (pagedItems.itemCount == 0 && !isRefreshing) {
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
        } else if (pagedItems.itemCount == 0 && isRefreshing) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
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
                    count = pagedItems.itemCount,
                    key = pagedItems.itemKey { "msg_${it.id}" }
                ) { index ->
                    val item = pagedItems[index] ?: return@items
                    val (dateKey, dateLabel) = dateKeyAndLabel(item.timestamp)
                    val prevDateKey = if (index > 0) {
                        pagedItems.peek(index - 1)?.let { dateKeyAndLabel(it.timestamp).first }
                    } else null

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (dateKey != prevDateKey) {
                            DateGroupHeader(dateLabel)
                        }
                        NotificationBubble(
                            item = item,
                            isSelected = timelineState.selectedIds.contains(item.id),
                            isMultiSelectMode = timelineState.isMultiSelectMode,
                            onToggleSelect = { viewModel.toggleSelection(item.id) },
                            onDelete = { viewModel.deleteNotification(item.id) },
                            onFilterApp = { viewModel.setSelectedPackage(item.packageName) },
                            onFilterSender = { item.sender?.let(viewModel::setSelectedSender) },
                            onExcludeSimilar = { excludeDialogTarget = item },
                            onDisableApp = {
                                viewModel.disableRecordingForApp(item.packageName, item.appName)
                                Toast.makeText(
                                    context,
                                    "Disabled recording for ${item.appName}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                }

                when (pagedItems.loadState.append) {
                    is LoadState.Loading -> {
                        item(key = "paging_loading_footer") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                    }
                    is LoadState.Error -> {
                        item(key = "paging_error_footer") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                TextButton(onClick = { pagedItems.retry() }) {
                                    Text("Could not load more • Retry")
                                }
                            }
                        }
                    }
                    else -> Unit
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
