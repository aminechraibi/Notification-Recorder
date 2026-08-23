package com.example.ui.screens.timeline

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.example.ui.components.ClickableUrlText
import com.example.ui.components.NotificationDetailDialog
import com.example.ui.components.UrlActionChips
import com.example.ui.components.extractUrls
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationType
import com.example.domain.model.RecordingPolicy
import com.example.ui.DateFilter
import com.example.ui.MainViewModel
import com.example.ui.theme.AlertRed
import com.example.ui.theme.AlertRedContainer
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueContainer
import com.example.ui.theme.MessagingGreen
import com.example.ui.theme.NeutralBorder
import com.example.ui.theme.NeutralSurfaceVariant
import com.example.ui.theme.NeutralTextPrimary
import com.example.ui.theme.NeutralTextSecondary
import com.example.ui.theme.NeutralTextTertiary
import com.example.ui.theme.OnBrandBlueContainer
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.PurpleAccentContainer
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.SuccessGreenLightContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val timelineState by viewModel.timelineState.collectAsStateWithLifecycle()
    val isConnected by viewModel.isServiceConnected.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("timeline_screen")
    ) {
        // Search & Filter Header Container with Crisp Surface Elevation and Outline
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // Search Field & Actions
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
                                "Search notifications (FTS)...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = NeutralTextTertiary
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = "Search", tint = BrandBlue)
                        },
                        trailingIcon = {
                            if (timelineState.searchQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { viewModel.setSearchQuery("") },
                                    modifier = Modifier.testTag("clear_search_button")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search", tint = NeutralTextTertiary)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            focusedBorderColor = BrandBlue,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    IconButton(
                        onClick = { viewModel.toggleSortOrder() },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .testTag("toggle_sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = "Toggle sort order",
                            tint = if (timelineState.isSortNewestFirst) BrandBlue else NeutralTextSecondary
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = { viewModel.toggleMultiSelectMode() },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (timelineState.isMultiSelectMode) BrandBlueContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .testTag("toggle_multi_select_button")
                    ) {
                        Icon(
                            imageVector = if (timelineState.isMultiSelectMode) Icons.Default.CheckCircle else Icons.Default.SelectAll,
                            contentDescription = "Multi-select",
                            tint = if (timelineState.isMultiSelectMode) BrandBlue else NeutralTextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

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
                                if (isAllSelected) BrandBlue else MaterialTheme.colorScheme.outline
                            ),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandBlueContainer,
                                selectedLabelColor = OnBrandBlueContainer,
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = NeutralTextSecondary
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
                                if (isSelected) BrandBlue else MaterialTheme.colorScheme.outline
                            ),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandBlueContainer,
                                selectedLabelColor = OnBrandBlueContainer,
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = NeutralTextSecondary
                            ),
                            modifier = Modifier.testTag("filter_${type.name.lowercase()}")
                        )
                    }
                }

                // Date Filter Chips & Package Filter Badge
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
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
                                if (isSelected) BrandBlue else MaterialTheme.colorScheme.outline
                            ),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandBlueContainer,
                                selectedLabelColor = OnBrandBlueContainer,
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = NeutralTextSecondary
                            ),
                            modifier = Modifier.testTag("date_filter_${dateFilter.name.lowercase()}")
                        )
                    }

                    if (timelineState.selectedPackage != null) {
                        item {
                            FilterChip(
                                selected = true,
                                onClick = { viewModel.setSelectedPackage(null) },
                                label = { Text("App Filter: ✕", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, BrandBlue),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BrandBlueContainer,
                                    selectedLabelColor = OnBrandBlueContainer
                                ),
                                modifier = Modifier.testTag("clear_app_filter_chip")
                            )
                        }
                    }
                }
            }
        }

        // Multi-Select Action Bar
        AnimatedVisibility(visible = timelineState.isMultiSelectMode) {
            Surface(
                color = BrandBlueContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("multi_select_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${timelineState.selectedIds.size} Selected",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = OnBrandBlueContainer
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                viewModel.selectAll(timelineState.notifications.map { it.id })
                            },
                            modifier = Modifier.testTag("select_all_button")
                        ) {
                            Text("Select All", color = BrandBlue, fontWeight = FontWeight.Bold)
                        }

                        IconButton(
                            onClick = {
                                val selectedItems = timelineState.notifications.filter {
                                    timelineState.selectedIds.contains(it.id)
                                }
                                if (selectedItems.isNotEmpty()) {
                                    val text = viewModel.getExportText(selectedItems)
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Notifications", text))
                                    Toast.makeText(context, "Copied ${selectedItems.size} notifications", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = timelineState.selectedIds.isNotEmpty(),
                            modifier = Modifier.testTag("copy_selected_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Selected", tint = OnBrandBlueContainer)
                        }

                        IconButton(
                            onClick = { viewModel.deleteSelectedNotifications() },
                            enabled = timelineState.selectedIds.isNotEmpty(),
                            modifier = Modifier.testTag("delete_selected_button")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Selected", tint = AlertRed)
                        }

                        IconButton(
                            onClick = { viewModel.clearSelection() },
                            modifier = Modifier.testTag("cancel_selection_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel", tint = OnBrandBlueContainer)
                        }
                    }
                }
            }
        }

        // Section Title & Counter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Recent Activity",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "${timelineState.notifications.size} records",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = NeutralTextTertiary
            )
        }

        // Notification List or Empty State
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
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = NeutralTextTertiary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (timelineState.searchQuery.isNotBlank()) "No notifications match '${timelineState.searchQuery}'" else "No Recorded Notifications",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (timelineState.searchQuery.isNotBlank()) "Try refining your search query or adjusting filter chips." else "Active notifications will be logged and preserved securely here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeutralTextSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("notification_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = timelineState.notifications,
                    key = { it.id }
                ) { item ->
                    NotificationCard(
                        item = item,
                        isSelected = timelineState.selectedIds.contains(item.id),
                        isMultiSelectMode = timelineState.isMultiSelectMode,
                        onToggleSelect = { viewModel.toggleSelection(item.id) },
                        onDelete = { viewModel.deleteNotification(item.id) },
                        onFilterApp = { viewModel.setSelectedPackage(item.packageName) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun NotificationCard(
    item: NotificationItem,
    isSelected: Boolean,
    isMultiSelectMode: Boolean,
    onToggleSelect: () -> Unit,
    onDelete: () -> Unit,
    onFilterApp: () -> Unit
) {
    val context = LocalContext.current
    var isExpanded by remember { mutableStateOf(false) }
    var showDetailDialog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    val dateFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val formattedTime = remember(item.timestamp) { dateFormat.format(Date(item.timestamp)) }
    val isLongMessage = remember(item.text) { item.text.length > 90 || item.text.contains("\n") }

    if (showDetailDialog) {
        NotificationDetailDialog(
            item = item,
            onDismiss = { showDetailDialog = false }
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    if (isMultiSelectMode) {
                        onToggleSelect()
                    } else {
                        isExpanded = !isExpanded
                    }
                },
                onLongClick = {
                    if (!isMultiSelectMode) {
                        showMenu = true
                    } else {
                        onToggleSelect()
                    }
                }
            )
            .testTag("notification_card_${item.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) BrandBlueContainer.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (isSelected) BrandBlue else MaterialTheme.colorScheme.outline
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp, pressedElevation = 3.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp)
        ) {
            // Top Row: App Icon Badge + App / Sender Name + Timestamp + Context Menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isMultiSelectMode) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = "Selected",
                        tint = if (isSelected) BrandBlue else NeutralTextTertiary,
                        modifier = Modifier
                            .size(22.dp)
                            .padding(end = 8.dp)
                    )
                }

                // Themed circular app avatar (Distinct Modern container)
                val (avatarBg, avatarFg, defaultIcon) = when (item.type) {
                    NotificationType.MESSAGING -> Triple(SuccessGreenLightContainer, MessagingGreen, Icons.AutoMirrored.Filled.Chat)
                    NotificationType.PROGRESS -> Triple(PurpleAccentContainer, PurpleAccent, Icons.Default.Download)
                    NotificationType.SYSTEM -> Triple(BrandBlueContainer, BrandBlue, Icons.Default.Notifications)
                    NotificationType.STANDARD -> Triple(NeutralSurfaceVariant, NeutralTextSecondary, Icons.Default.Notifications)
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(avatarBg)
                        .border(1.dp, avatarFg.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = defaultIcon,
                        contentDescription = null,
                        tint = avatarFg,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (!item.sender.isNullOrBlank()) item.sender else item.appName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = NeutralTextTertiary,
                            fontSize = 11.5.sp
                        )
                    }

                    // App identifier / conversation snippet if sender is present
                    if (!item.sender.isNullOrBlank() && item.sender != item.appName) {
                        Text(
                            text = item.appName,
                            style = MaterialTheme.typography.labelSmall,
                            color = NeutralTextTertiary,
                            fontSize = 11.sp
                        )
                    }
                }

                // Context Menu trigger
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("more_menu_button_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Options",
                            tint = NeutralTextTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("View in Full Window (Scrollable)") },
                            leadingIcon = {
                                Icon(Icons.Default.OpenInFull, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                showMenu = false
                                showDetailDialog = true
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Filter: ${item.appName}") },
                            leadingIcon = {
                                Icon(Icons.Default.FilterList, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                showMenu = false
                                onFilterApp()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Copy Text") },
                            leadingIcon = {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                showMenu = false
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val content = if (item.title.isNotBlank()) "${item.title}\n${item.text}" else item.text
                                clipboard.setPrimaryClip(ClipData.newPlainText("Notification", content))
                                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Share") },
                            leadingIcon = {
                                Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            },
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
                            text = { Text("Delete", color = AlertRed) },
                            leadingIcon = {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = AlertRed, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                showMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            // Notification Title (if distinct from sender and appName)
            if (item.title.isNotBlank() && item.title != item.appName && item.title != item.sender) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Notification Content Body Text with Clickable URLs
            if (item.text.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                ClickableUrlText(
                    text = item.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeutralTextSecondary,
                    maxLines = if (isExpanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis
                )

                if (isLongMessage && !isExpanded) {
                    TextButton(
                        onClick = { showDetailDialog = true },
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Text(
                            text = "View full message (scrollable) →",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = BrandBlue
                        )
                    }
                }
            }

            // Meta tags footer: Policy chip, Conversation chip, Status note
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    // Retention Badge
                    RetentionPill(policy = item.retentionType)

                    // Type/Progress notes
                    if (item.type == NotificationType.PROGRESS) {
                        Text(
                            text = "• First event captured",
                            style = MaterialTheme.typography.labelSmall,
                            color = SuccessGreen,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        )
                    } else if (item.type == NotificationType.MESSAGING && !item.conversationName.isNullOrBlank()) {
                        Text(
                            text = "• ${item.conversationName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeutralTextTertiary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Action icons with touch target and clear icon tint
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showDetailDialog = true },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("view_full_dialog_button_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = "View full message",
                            tint = BrandBlue,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val content = if (item.title.isNotBlank()) "${item.title}\n${item.text}" else item.text
                            clipboard.setPrimaryClip(ClipData.newPlainText("Notification", content))
                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("copy_card_button_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy text",
                            tint = NeutralTextTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("delete_card_button_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete record",
                            tint = NeutralTextTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RetentionPill(policy: RecordingPolicy) {
    val (bg, fg, border, label) = when (policy) {
        RecordingPolicy.PERMANENT -> Quadruple(
            BrandBlueContainer,
            OnBrandBlueContainer,
            BrandBlue.copy(alpha = 0.3f),
            "Permanent"
        )
        RecordingPolicy.TEMPORARY -> Quadruple(
            WarningAmberContainer,
            WarningAmber,
            WarningAmber.copy(alpha = 0.3f),
            "Temporary"
        )
        RecordingPolicy.IGNORE -> Quadruple(
            AlertRedContainer,
            AlertRed,
            AlertRed.copy(alpha = 0.3f),
            "Ignore"
        )
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = fg
        )
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
