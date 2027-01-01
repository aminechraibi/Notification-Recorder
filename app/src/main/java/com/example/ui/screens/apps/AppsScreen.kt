package com.example.ui.screens.apps

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tune
import com.example.domain.engine.ExclusionRuleMatcher
import com.example.ui.components.ClickableUrlText
import com.example.ui.components.CompactNotificationBubble
import com.example.ui.components.CompactSearchBar
import com.example.ui.components.DateGroupHeader
import com.example.ui.components.DateGroupedRow
import com.example.ui.components.ExclusionRuleDialog
import com.example.ui.components.MultiSelectActionBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.example.ui.components.NotificationDetailDialog
import com.example.ui.components.copyTextToClipboard
import com.example.ui.components.dateKeyAndLabel
import com.example.ui.components.groupNotificationsByDate
import com.example.ui.components.shareTextContent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppPolicy
import com.example.domain.model.ChatPolicy
import com.example.domain.model.NotificationItem
import com.example.domain.model.RecordingPolicy
import com.example.ui.MainViewModel
import com.example.ui.theme.OnWarningAmberContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AppGroupItem(
    val packageName: String,
    val appName: String,
    val count: Int,
    val chatCount: Int,
    val policy: RecordingPolicy,
    val retentionHours: Long,
    val isFavorite: Boolean = false,
    val latestTimestamp: Long = 0L
)

data class ConversationGroupItem(
    val id: String,
    val packageName: String,
    val appName: String,
    val conversationId: String,
    val conversationName: String,
    val count: Int,
    val latestMessage: String,
    val latestTimestamp: Long,
    val policy: RecordingPolicy,
    val retentionHours: Long
)

@Composable
fun AppsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    onDetailScreenChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val timelineState by viewModel.timelineState.collectAsStateWithLifecycle()
    val allAppPolicies by viewModel.allAppPolicies.collectAsStateWithLifecycle()
    val allChatPolicies by viewModel.allChatPolicies.collectAsStateWithLifecycle()
    val defaultPolicy by viewModel.defaultPolicy.collectAsStateWithLifecycle()
    val defaultRetentionHours by viewModel.defaultRetentionHours.collectAsStateWithLifecycle()
    val favoriteApps by viewModel.favoriteApps.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var filterOnlyFavorites by remember { mutableStateOf(false) }
    var showAppsFilters by rememberSaveable { mutableStateOf(false) }
    var isAppsMultiSelect by remember { mutableStateOf(false) }
    val selectedAppPackages = remember { mutableStateListOf<String>() }
    var showDeleteSelectedAppsDialog by remember { mutableStateOf(false) }
    var selectedAppPackage by remember { mutableStateOf<String?>(null) }
    var selectedConversationKey by remember { mutableStateOf<String?>(null) }

    val isInDetailScreen = selectedConversationKey != null || selectedAppPackage != null
    LaunchedEffect(isInDetailScreen) {
        onDetailScreenChanged(isInDetailScreen)
    }
    DisposableEffect(Unit) {
        onDispose { onDetailScreenChanged(false) }
    }

    var appPolicyDialogTarget by remember { mutableStateOf<AppGroupItem?>(null) }
    var chatPolicyDialogTarget by remember { mutableStateOf<ConversationGroupItem?>(null) }

    // Group notifications by App (Favorites pinned at top, then newest activity first)
    val appGroups = remember(timelineState.notifications, allAppPolicies, defaultPolicy, defaultRetentionHours, favoriteApps) {
        data class AppAcc(var appName: String, var count: Int, val chats: MutableSet<String>, var latestTs: Long)
        val appMap = mutableMapOf<String, AppAcc>()
        timelineState.notifications.forEach { item ->
            val cur = appMap[item.packageName]
            if (cur == null) {
                val chats = mutableSetOf<String>()
                if (!item.conversationId.isNullOrBlank()) chats.add(item.conversationId)
                appMap[item.packageName] = AppAcc(item.appName, 1, chats, item.timestamp)
            } else {
                cur.count += 1
                if (!item.conversationId.isNullOrBlank()) cur.chats.add(item.conversationId)
                if (item.timestamp > cur.latestTs) cur.latestTs = item.timestamp
            }
        }
        appMap.map { (pkg, acc) ->
            val policyEntity = allAppPolicies.firstOrNull { it.packageName == pkg }
            AppGroupItem(
                packageName = pkg,
                appName = acc.appName,
                count = acc.count,
                chatCount = acc.chats.size,
                policy = policyEntity?.policy ?: defaultPolicy,
                retentionHours = policyEntity?.retentionDurationHours ?: defaultRetentionHours,
                isFavorite = favoriteApps.contains(pkg),
                latestTimestamp = acc.latestTs
            )
        }.sortedWith(
            compareByDescending<AppGroupItem> { it.isFavorite }
                .thenByDescending { it.latestTimestamp }
                .thenBy { it.appName.lowercase() }
        )
    }

    // Group notifications by Conversation for deep links
    val conversationGroups = remember(timelineState.notifications, allChatPolicies, defaultPolicy, defaultRetentionHours) {
        val convMap = mutableMapOf<String, Triple<NotificationItem, Int, String>>()
        timelineState.notifications.filter { !it.conversationId.isNullOrBlank() }.forEach { item ->
            val key = "${item.packageName}_${item.conversationId}"
            val cur = convMap[key]
            val count = (cur?.second ?: 0) + 1
            val bestItem = if (cur == null || item.timestamp > cur.first.timestamp) item else cur.first
            convMap[key] = Triple(bestItem, count, bestItem.conversationName ?: bestItem.title)
        }
        convMap.map { (key, triple) ->
            val (item, count, name) = triple
            val chatPolicy = allChatPolicies.firstOrNull { it.id == key }
            ConversationGroupItem(
                id = key,
                packageName = item.packageName,
                appName = item.appName,
                conversationId = item.conversationId!!,
                conversationName = name,
                count = count,
                latestMessage = item.text,
                latestTimestamp = item.timestamp,
                policy = chatPolicy?.policy ?: defaultPolicy,
                retentionHours = chatPolicy?.retentionDurationHours ?: defaultRetentionHours
            )
        }.sortedByDescending { it.latestTimestamp }
    }

    val filteredAppGroups = remember(appGroups, searchQuery, filterOnlyFavorites) {
        var list = appGroups
        if (filterOnlyFavorites) {
            list = list.filter { it.isFavorite }
        }
        if (searchQuery.isNotBlank()) {
            list = list.filter {
                it.appName.contains(searchQuery, ignoreCase = true) ||
                it.packageName.contains(searchQuery, ignoreCase = true)
            }
        }
        list
    }

    val totalFavorites = remember(appGroups) { appGroups.count { it.isFavorite } }
    val totalChats = remember(appGroups) { appGroups.sumOf { it.chatCount } }

    // Navigation Router
    if (selectedConversationKey != null) {
        val targetConv = conversationGroups.firstOrNull { it.id == selectedConversationKey }
        val threadNotifications = timelineState.notifications.filter {
            "${it.packageName}_${it.conversationId}" == selectedConversationKey
        }

        ChatThreadDetailView(
            conversation = targetConv,
            notifications = threadNotifications,
            viewModel = viewModel,
            onBack = { selectedConversationKey = null },
            onEditPolicy = {
                targetConv?.let { chatPolicyDialogTarget = it }
            }
        )
    } else if (selectedAppPackage != null) {
        val targetApp = appGroups.firstOrNull { it.packageName == selectedAppPackage }
        val appNotifications = timelineState.notifications.filter { it.packageName == selectedAppPackage }
        val appConversations = conversationGroups.filter { it.packageName == selectedAppPackage }

        AppDetailView(
            app = targetApp,
            packageName = selectedAppPackage!!,
            notifications = appNotifications,
            conversations = appConversations,
            viewModel = viewModel,
            onBack = { selectedAppPackage = null },
            onOpenConversation = { convKey -> selectedConversationKey = convKey },
            onEditPolicy = {
                targetApp?.let { appPolicyDialogTarget = it }
            }
        )
    } else {
        // Main Apps Screen
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .testTag("apps_screen")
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
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "Search recorded apps...",
                        searchTestTag = "apps_search_input",
                        showFilterToggle = true,
                        filtersExpanded = showAppsFilters,
                        activeFilterCount = (if (filterOnlyFavorites) 1 else 0) + (if (isAppsMultiSelect) 1 else 0),
                        onToggleFilters = { showAppsFilters = !showAppsFilters },
                        filterButtonTestTag = "apps_toggle_filters_button"
                    )

                    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                    val pinnedSelectedBg = if (isDarkTheme) Color(0xFF451A03) else WarningAmberContainer
                    val pinnedSelectedFg = if (isDarkTheme) Color(0xFFFDE68A) else OnWarningAmberContainer
                    val pinnedBorder = if (isDarkTheme) Color(0xFFD97706) else WarningAmber

                    AnimatedVisibility(visible = showAppsFilters) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = !filterOnlyFavorites,
                                onClick = { filterOnlyFavorites = false },
                                label = {
                                    Text(
                                        text = "All (${appGroups.size})",
                                        maxLines = 1,
                                        softWrap = false,
                                        fontWeight = if (!filterOnlyFavorites) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = !filterOnlyFavorites,
                                    borderColor = MaterialTheme.colorScheme.outline,
                                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                )
                            )

                            FilterChip(
                                selected = filterOnlyFavorites,
                                onClick = { filterOnlyFavorites = !filterOnlyFavorites },
                                label = {
                                    Text(
                                        text = if (totalFavorites > 0) "Pinned ($totalFavorites)" else "Pinned",
                                        maxLines = 1,
                                        softWrap = false,
                                        fontWeight = if (filterOnlyFavorites) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (filterOnlyFavorites) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = null,
                                        tint = if (filterOnlyFavorites) pinnedBorder else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = pinnedSelectedBg,
                                    selectedLabelColor = pinnedSelectedFg,
                                    selectedLeadingIconColor = pinnedBorder
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = filterOnlyFavorites,
                                    borderColor = MaterialTheme.colorScheme.outline,
                                    selectedBorderColor = pinnedBorder
                                ),
                                modifier = Modifier.testTag("filter_favorites_chip")
                            )

                            FilterChip(
                                selected = isAppsMultiSelect,
                                onClick = {
                                    isAppsMultiSelect = !isAppsMultiSelect
                                    if (!isAppsMultiSelect) selectedAppPackages.clear()
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isAppsMultiSelect) Icons.Default.CheckCircle else Icons.Default.SelectAll,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (isAppsMultiSelect) "Done" else "Select",
                                        maxLines = 1,
                                        softWrap = false,
                                        fontWeight = if (isAppsMultiSelect) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isAppsMultiSelect,
                                    borderColor = MaterialTheme.colorScheme.outline,
                                    selectedBorderColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("apps_multiselect_toggle")
                            )

                            Spacer(modifier = Modifier.weight(1f))

                            TextButton(
                                onClick = {
                                    viewModel.loadDemoData()
                                    Toast.makeText(context, "Loaded sample WhatsApp & social chats", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("apps_header_demo_button")
                            ) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Demo",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), thickness = 1.dp)

            AnimatedVisibility(visible = isAppsMultiSelect) {
                MultiSelectActionBar(
                    selectedCount = selectedAppPackages.size,
                    totalCount = filteredAppGroups.size,
                    onToggleSelectAll = {
                        if (selectedAppPackages.size == filteredAppGroups.size && filteredAppGroups.isNotEmpty()) {
                            selectedAppPackages.clear()
                        } else {
                            selectedAppPackages.clear()
                            selectedAppPackages.addAll(filteredAppGroups.map { it.packageName })
                        }
                    },
                    onCopy = {
                        val selectedItems = timelineState.notifications.filter {
                            selectedAppPackages.contains(it.packageName)
                        }
                        if (selectedItems.isNotEmpty()) {
                            copyTextToClipboard(
                                context = context,
                                label = "Selected Apps Notifications",
                                text = viewModel.getExportText(selectedItems),
                                toastMessage = "Copied ${selectedItems.size} records from ${selectedAppPackages.size} apps"
                            )
                        }
                    },
                    onShare = {
                        val selectedItems = timelineState.notifications.filter {
                            selectedAppPackages.contains(it.packageName)
                        }
                        if (selectedItems.isNotEmpty()) {
                            shareTextContent(
                                context = context,
                                title = "${selectedAppPackages.size} Apps (${selectedItems.size} records)",
                                text = viewModel.getExportText(selectedItems)
                            )
                        }
                    },
                    onDelete = {
                        if (selectedAppPackages.isNotEmpty()) {
                            showDeleteSelectedAppsDialog = true
                        }
                    },
                    onClose = {
                        selectedAppPackages.clear()
                        isAppsMultiSelect = false
                    },
                    testTagPrefix = "apps_select"
                )
            }

            // Apps List (infinite Room Paging 3: pinned first, then newest activity on top)
            val pagedAppsFlow = remember(searchQuery, filterOnlyFavorites, favoriteApps) {
                viewModel.pagedApps(searchQuery, filterOnlyFavorites, favoriteApps)
            }
            val pagedAppsItems = pagedAppsFlow.collectAsLazyPagingItems()
            val isAppsRefreshing = pagedAppsItems.loadState.refresh is LoadState.Loading

            if (pagedAppsItems.itemCount == 0 && !isAppsRefreshing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Apps,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }

                            Text(
                                text = if (searchQuery.isNotBlank()) "No matching apps found"
                                else if (filterOnlyFavorites) "No pinned apps yet"
                                else "No Apps Recorded Yet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )

                            Text(
                                text = if (searchQuery.isNotBlank()) "Try searching for a different app name or clear the search query."
                                else if (filterOnlyFavorites) "Star any app to pin it to the top of your list for quick access."
                                else "Incoming notifications will automatically appear here grouped by app. Tap each app to view full notification history and active chat conversations.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )

                            Button(
                                onClick = {
                                    viewModel.loadDemoData()
                                    Toast.makeText(context, "Loaded sample WhatsApp & social chats", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.testTag("empty_load_demo_button")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Load Sample Chats", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            } else if (pagedAppsItems.itemCount == 0 && isAppsRefreshing) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("apps_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        count = pagedAppsItems.itemCount,
                        key = pagedAppsItems.itemKey { it.packageName }
                    ) { index ->
                        val summary = pagedAppsItems[index] ?: return@items
                        val policyEntity = allAppPolicies.firstOrNull { it.packageName == summary.packageName }
                        val app = AppGroupItem(
                            packageName = summary.packageName,
                            appName = summary.appName,
                            count = summary.messageCount,
                            chatCount = summary.chatCount,
                            policy = policyEntity?.policy ?: defaultPolicy,
                            retentionHours = policyEntity?.retentionDurationHours ?: defaultRetentionHours,
                            isFavorite = favoriteApps.contains(summary.packageName),
                            latestTimestamp = summary.latestTimestamp
                        )
                        val isSelected = selectedAppPackages.contains(app.packageName)
                        AppGroupCard(
                            app = app,
                            isMultiSelectMode = isAppsMultiSelect,
                            isSelected = isSelected,
                            onClick = {
                                if (isAppsMultiSelect) {
                                    if (isSelected) selectedAppPackages.remove(app.packageName)
                                    else selectedAppPackages.add(app.packageName)
                                } else {
                                    selectedAppPackage = app.packageName
                                }
                            },
                            onToggleFavorite = {
                                viewModel.toggleFavoriteApp(app.packageName)
                                val isNowFav = !app.isFavorite
                                Toast.makeText(context, if (isNowFav) "Pinned ${app.appName} to top" else "Unpinned ${app.appName}", Toast.LENGTH_SHORT).show()
                            },
                            onEditPolicy = { appPolicyDialogTarget = app },
                            onClearHistory = {
                                viewModel.deleteByPackage(app.packageName)
                                Toast.makeText(context, "Cleared history for ${app.appName}", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }

                    when (pagedAppsItems.loadState.append) {
                        is LoadState.Loading -> {
                            item(key = "apps_paging_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                        }
                        is LoadState.Error -> {
                            item(key = "apps_paging_error") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    TextButton(onClick = { pagedAppsItems.retry() }) {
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

    // App Policy Dialog
    appPolicyDialogTarget?.let { app ->
        AppPolicyEditDialog(
            app = app,
            onDismiss = { appPolicyDialogTarget = null },
            onSave = { policy, hours ->
                viewModel.setAppPolicy(app.packageName, app.appName, policy, hours)
                appPolicyDialogTarget = null
                Toast.makeText(context, "Updated policy for ${app.appName}", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Delete Selected Apps Confirmation Dialog
    if (showDeleteSelectedAppsDialog) {
        val count = selectedAppPackages.size
        AlertDialog(
            onDismissRequest = { showDeleteSelectedAppsDialog = false },
            title = { Text("Delete $count Selected App${if (count == 1) "" else "s"}?") },
            text = { Text("All recorded notifications and chats for the selected apps will be permanently deleted.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteByPackages(selectedAppPackages.toList())
                        selectedAppPackages.clear()
                        isAppsMultiSelect = false
                        showDeleteSelectedAppsDialog = false
                        Toast.makeText(context, "Deleted records for $count app${if (count == 1) "" else "s"}", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedAppsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Chat Policy Dialog
    chatPolicyDialogTarget?.let { conv ->
        ChatPolicyEditDialog(
            conv = conv,
            onDismiss = { chatPolicyDialogTarget = null },
            onSave = { policy, hours ->
                viewModel.setChatPolicy(conv.packageName, conv.conversationId, conv.conversationName, policy, hours)
                chatPolicyDialogTarget = null
                Toast.makeText(context, "Updated override for ${conv.conversationName}", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun AppGroupCard(
    app: AppGroupItem,
    isMultiSelectMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEditPolicy: () -> Unit,
    onClearHistory: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val amberAccent = if (isDarkTheme) Color(0xFFFBBF24) else WarningAmber
    val amberContainer = if (isDarkTheme) Color(0xFF451A03) else WarningAmberContainer
    val amberOnContainer = if (isDarkTheme) Color(0xFFFDE68A) else OnWarningAmberContainer
    val summaryText = buildString {
        append(if (app.count == 1) "1 notification" else "${app.count} notifications")
        if (app.chatCount > 0) {
            append(if (app.chatCount == 1) " • 1 chat" else " • ${app.chatCount} chats")
        }
    }

    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("app_item_${app.packageName}"),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isSelected || app.isFavorite) 1.5.dp else 1.dp,
            color = when {
                isSelected -> MaterialTheme.colorScheme.primary
                app.isFavorite -> amberAccent.copy(alpha = 0.7f)
                else -> MaterialTheme.colorScheme.outline
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isMultiSelectMode) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (isSelected) "Selected" else "Not selected",
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(22.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = if (app.isFavorite) amberContainer else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = app.appName.take(1).uppercase(),
                            fontWeight = FontWeight.Bold,
                            color = if (app.isFavorite) amberOnContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 18.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (app.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = if (app.isFavorite) "Unpin from Top" else "Pin to Top",
                        tint = if (app.isFavorite) amberAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (app.isFavorite) "Unpin from Top" else "Pin to Top (Favorite)") },
                            onClick = {
                                showMenu = false
                                onToggleFavorite()
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (app.isFavorite) Icons.Default.StarBorder else Icons.Default.Star,
                                    contentDescription = null,
                                    tint = amberAccent
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit App Policy") },
                            onClick = {
                                showMenu = false
                                onEditPolicy()
                            },
                            leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear App History", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showMenu = false
                                onClearHistory()
                            },
                            leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(end = 12.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                thickness = 1.dp
            )

            // Footer Metadata Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (app.isFavorite) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = amberContainer,
                            border = BorderStroke(1.dp, amberAccent.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = null,
                                    tint = amberOnContainer,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Pinned",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = amberOnContainer,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    PolicyChip(policy = app.policy, hours = app.retentionHours)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "View App",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ConversationCard(
    item: ConversationGroupItem,
    isMultiSelectMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onEditPolicy: () -> Unit,
    onClearHistory: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val timeFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    val timeStr = timeFormat.format(Date(item.latestTimestamp))

    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_item_${item.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isMultiSelectMode) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (isSelected) "Selected" else "Not selected",
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(22.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = item.conversationName.take(1).uppercase(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 17.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = item.conversationName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${if (item.count == 1) "1 message" else "${item.count} messages"} • $timeStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Open Full Chat") },
                            onClick = {
                                showMenu = false
                                onClick()
                            },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit Retention Override") },
                            onClick = {
                                showMenu = false
                                onEditPolicy()
                            },
                            leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear Chat Messages", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showMenu = false
                                onClearHistory()
                            },
                            leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                        )
                    }
                }
            }

            // Latest Message Snippet
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = item.latestMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PolicyChip(policy = item.policy, hours = item.retentionHours)

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Open chat",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

// App Detail Screen (Shows all notifications and conversations for this specific App)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppDetailView(
    app: AppGroupItem?,
    packageName: String,
    notifications: List<NotificationItem>,
    conversations: List<ConversationGroupItem>,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onEditPolicy: () -> Unit
) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)

    val allChatPolicies by viewModel.allChatPolicies.collectAsStateWithLifecycle()
    val defaultPolicy by viewModel.defaultPolicy.collectAsStateWithLifecycle()
    val defaultRetentionHours by viewModel.defaultRetentionHours.collectAsStateWithLifecycle()

    var detailTab by remember { mutableIntStateOf(if (conversations.isNotEmpty()) 1 else 0) } // 0: Notifications, 1: Chats
    var appSearchQuery by remember { mutableStateOf("") }
    var showAppTools by rememberSaveable { mutableStateOf(false) }
    var excludeDialogTarget by remember { mutableStateOf<NotificationItem?>(null) }
    var isSortNewestFirst by remember { mutableStateOf(true) }
    var isMultiSelectMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<Long>() }
    var isChatMultiSelectMode by remember { mutableStateOf(false) }
    val selectedConversationIds = remember { mutableStateListOf<String>() }
    var showDeleteSelectedChatsDialog by remember { mutableStateOf(false) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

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

    val isFav = app?.isFavorite == true
    val appName = app?.appName ?: notifications.firstOrNull()?.appName ?: packageName
    val policy = app?.policy ?: RecordingPolicy.PERMANENT
    val retentionHours = app?.retentionHours ?: 168L

    val filteredNotifications = remember(notifications, appSearchQuery, isSortNewestFirst) {
        val list = if (appSearchQuery.isBlank()) notifications
        else notifications.filter {
            it.title.contains(appSearchQuery, ignoreCase = true) ||
            it.text.contains(appSearchQuery, ignoreCase = true) ||
            (it.sender?.contains(appSearchQuery, ignoreCase = true) == true)
        }
        if (isSortNewestFirst) list.sortedByDescending { it.timestamp }
        else list.sortedBy { it.timestamp }
    }

    val filteredConversations = remember(conversations, appSearchQuery) {
        if (appSearchQuery.isBlank()) conversations
        else conversations.filter {
            it.conversationName.contains(appSearchQuery, ignoreCase = true) ||
            it.latestMessage.contains(appSearchQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("app_detail_view")
    ) {
        // Top App Bar (zero insets since outer Scaffold already pads status bar)
        val policyShortLabel = when (policy) {
            RecordingPolicy.PERMANENT -> "Permanent"
            RecordingPolicy.TEMPORARY -> "Temp (${formatHours(retentionHours)})"
            RecordingPolicy.IGNORE -> "Ignored"
        }
        TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = appName.take(1).uppercase(),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontSize = 16.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onEditPolicy() }
                    ) {
                        Text(
                            text = appName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${notifications.size} alerts • ${conversations.size} chats • $policyShortLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("app_detail_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
            },
            actions = {
                val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                val amberAccent = if (isDarkTheme) Color(0xFFFBBF24) else WarningAmber
                IconButton(
                    onClick = {
                        viewModel.toggleFavoriteApp(packageName)
                        val isNowFav = !isFav
                        Toast.makeText(context, if (isNowFav) "Pinned $appName to top" else "Unpinned $appName", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("app_detail_favorite_button")
                ) {
                    Icon(
                        imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = if (isFav) "Unpin from Top" else "Pin to Top",
                        tint = if (isFav) amberAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (isFav) "Unpin from Top" else "Pin to Top (Favorite)") },
                            onClick = {
                                showMenu = false
                                viewModel.toggleFavoriteApp(packageName)
                                val isNowFav = !isFav
                                Toast.makeText(context, if (isNowFav) "Pinned $appName to top" else "Unpinned $appName", Toast.LENGTH_SHORT).show()
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isFav) Icons.Default.StarBorder else Icons.Default.Star,
                                    contentDescription = null,
                                    tint = amberAccent
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit Recording Policy") },
                            onClick = {
                                showMenu = false
                                onEditPolicy()
                            },
                            leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        )
                        DropdownMenuItem(
                            text = { Text("Export Notifications (TXT)") },
                            onClick = {
                                showMenu = false
                                val text = viewModel.getExportText(notifications)
                                shareExport(context, text, "text/plain", "${appName}_notifications.txt")
                            },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        )
                        DropdownMenuItem(
                            text = { Text("Export Notifications (CSV)") },
                            onClick = {
                                showMenu = false
                                val csv = viewModel.getExportCsv(notifications)
                                shareExport(context, csv, "text/csv", "${appName}_notifications.csv")
                            },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        )
                        DropdownMenuItem(
                            text = { Text("Copy All Records Text") },
                            onClick = {
                                showMenu = false
                                val text = viewModel.getExportText(notifications)
                                copyToClipboard(context, "$appName Notifications", text)
                            },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear All Records for App", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showMenu = false
                                showDeleteAllDialog = true
                            },
                            leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface
            )
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), thickness = 1.dp)

        // Compact single-line Tabs: Notifications & Chats
        TabRow(
            selectedTabIndex = detailTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[detailTab]),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        ) {
            Tab(
                selected = detailTab == 0,
                onClick = { detailTab = 0 },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("tab_app_notifications")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.Notifications,
                        contentDescription = null,
                        tint = if (detailTab == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Notifications (${filteredNotifications.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (detailTab == 0) FontWeight.Bold else FontWeight.Medium,
                        color = if (detailTab == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Tab(
                selected = detailTab == 1,
                onClick = { detailTab = 1 },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("tab_app_chats")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        tint = if (detailTab == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Chats (${filteredConversations.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (detailTab == 1) FontWeight.Bold else FontWeight.Medium,
                        color = if (detailTab == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Compact Search & Collapsible Tools Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                CompactSearchBar(
                    query = appSearchQuery,
                    onQueryChange = { appSearchQuery = it },
                    placeholder = "Search in $appName...",
                    searchTestTag = "app_detail_search_input",
                    showFilterToggle = true,
                    filtersExpanded = showAppTools,
                    activeFilterCount = if ((detailTab == 0 && isMultiSelectMode) || (detailTab == 1 && isChatMultiSelectMode)) 1 else 0,
                    onToggleFilters = { showAppTools = !showAppTools },
                    filterButtonTestTag = "app_detail_tools_toggle"
                )

                AnimatedVisibility(visible = showAppTools) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = { isSortNewestFirst = !isSortNewestFirst },
                            leadingIcon = {
                                Icon(
                                    Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    if (isSortNewestFirst) "Newest" else "Oldest",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.testTag("app_detail_sort_button")
                        )

                        val activeSelect = if (detailTab == 0) isMultiSelectMode else isChatMultiSelectMode
                        FilterChip(
                            selected = activeSelect,
                            onClick = {
                                if (detailTab == 0) {
                                    isMultiSelectMode = !isMultiSelectMode
                                    if (!isMultiSelectMode) selectedIds.clear()
                                } else {
                                    isChatMultiSelectMode = !isChatMultiSelectMode
                                    if (!isChatMultiSelectMode) selectedConversationIds.clear()
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    if (activeSelect) Icons.Default.CheckCircle else Icons.Default.SelectAll,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    if (activeSelect) "Done" else "Select",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (activeSelect) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("app_detail_multiselect_toggle")
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), thickness = 1.dp)

        AnimatedVisibility(visible = isMultiSelectMode && detailTab == 0) {
            MultiSelectActionBar(
                selectedCount = selectedIds.size,
                totalCount = filteredNotifications.size,
                onToggleSelectAll = {
                    if (selectedIds.size == filteredNotifications.size && filteredNotifications.isNotEmpty()) {
                        selectedIds.clear()
                    } else {
                        selectedIds.clear()
                        selectedIds.addAll(filteredNotifications.map { it.id })
                    }
                },
                onCopy = {
                    val selectedItems = filteredNotifications.filter { selectedIds.contains(it.id) }
                    if (selectedItems.isNotEmpty()) {
                        copyTextToClipboard(
                            context = context,
                            label = "Selected Notifications",
                            text = viewModel.getExportText(selectedItems),
                            toastMessage = "Copied ${selectedItems.size} records"
                        )
                    }
                },
                onShare = {
                    val selectedItems = filteredNotifications.filter { selectedIds.contains(it.id) }
                    if (selectedItems.isNotEmpty()) {
                        shareTextContent(
                            context = context,
                            title = "$appName (${selectedItems.size} records)",
                            text = viewModel.getExportText(selectedItems)
                        )
                    }
                },
                onDelete = {
                    viewModel.deleteNotifications(selectedIds.toList())
                    selectedIds.clear()
                    isMultiSelectMode = false
                    Toast.makeText(context, "Deleted selected notifications", Toast.LENGTH_SHORT).show()
                },
                onClose = {
                    selectedIds.clear()
                    isMultiSelectMode = false
                },
                testTagPrefix = "app_notif_select"
            )
        }

        AnimatedVisibility(visible = isChatMultiSelectMode && detailTab == 1) {
            MultiSelectActionBar(
                selectedCount = selectedConversationIds.size,
                totalCount = filteredConversations.size,
                onToggleSelectAll = {
                    if (selectedConversationIds.size == filteredConversations.size && filteredConversations.isNotEmpty()) {
                        selectedConversationIds.clear()
                    } else {
                        selectedConversationIds.clear()
                        selectedConversationIds.addAll(filteredConversations.map { it.id })
                    }
                },
                onCopy = {
                    val selectedItems = notifications.filter {
                        selectedConversationIds.contains("${it.packageName}_${it.conversationId}")
                    }.sortedBy { it.timestamp }
                    if (selectedItems.isNotEmpty()) {
                        copyTextToClipboard(
                            context = context,
                            label = "Selected Chats",
                            text = viewModel.getExportText(selectedItems),
                            toastMessage = "Copied ${selectedItems.size} messages from ${selectedConversationIds.size} chats"
                        )
                    }
                },
                onShare = {
                    val selectedItems = notifications.filter {
                        selectedConversationIds.contains("${it.packageName}_${it.conversationId}")
                    }.sortedBy { it.timestamp }
                    if (selectedItems.isNotEmpty()) {
                        shareTextContent(
                            context = context,
                            title = "$appName Chats (${selectedConversationIds.size} threads)",
                            text = viewModel.getExportText(selectedItems)
                        )
                    }
                },
                onDelete = {
                    if (selectedConversationIds.isNotEmpty()) {
                        showDeleteSelectedChatsDialog = true
                    }
                },
                onClose = {
                    selectedConversationIds.clear()
                    isChatMultiSelectMode = false
                },
                testTagPrefix = "app_chats_select"
            )
        }

        // Body Content
        if (detailTab == 0) {
            val pagedAppFlow = remember(packageName, appSearchQuery, isSortNewestFirst) {
                viewModel.pagedAppNotifications(packageName, appSearchQuery, isSortNewestFirst)
            }
            val pagedAppItems = pagedAppFlow.collectAsLazyPagingItems()
            val isAppRefreshing = pagedAppItems.loadState.refresh is LoadState.Loading
            // Notifications List (infinite Room Paging 3 with date-grouped minimalist bubbles)
            if (pagedAppItems.itemCount == 0 && !isAppRefreshing) {
                EmptyStateView(message = "No notifications found in $appName.")
            } else if (pagedAppItems.itemCount == 0 && isAppRefreshing) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        count = pagedAppItems.itemCount,
                        key = pagedAppItems.itemKey { "app_msg_${it.id}" }
                    ) { index ->
                        val item = pagedAppItems[index] ?: return@items
                        val (dateKey, dateLabel) = dateKeyAndLabel(item.timestamp)
                        val prevDateKey = if (index > 0) {
                            pagedAppItems.peek(index - 1)?.let { dateKeyAndLabel(it.timestamp).first }
                        } else null
                        val isSelected = selectedIds.contains(item.id)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (dateKey != prevDateKey) {
                                DateGroupHeader(dateLabel)
                            }
                            CompactNotificationBubble(
                                item = item,
                                isSelected = isSelected,
                                isMultiSelectMode = isMultiSelectMode,
                                onToggleSelect = {
                                    if (isSelected) selectedIds.remove(item.id)
                                    else selectedIds.add(item.id)
                                },
                                onDelete = {
                                    viewModel.deleteNotification(item.id)
                                    Toast.makeText(context, "Notification deleted", Toast.LENGTH_SHORT).show()
                                },
                                showAppName = false,
                                showAppIcon = true,
                                testTagPrefix = "app_notification_card",
                                onExcludeSimilar = { excludeDialogTarget = item },
                                onDisableApp = {
                                    viewModel.disableRecordingForApp(item.packageName, item.appName)
                                    Toast.makeText(context, "Disabled recording for ${item.appName}", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }

                    when (pagedAppItems.loadState.append) {
                        is LoadState.Loading -> {
                            item(key = "app_paging_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                        }
                        is LoadState.Error -> {
                            item(key = "app_paging_error") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    TextButton(onClick = { pagedAppItems.retry() }) {
                                        Text("Could not load more • Retry")
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
        } else {
            // Chats List inside App (infinite Room Paging 3, newest conversation on top by default)
            val pagedChatsFlow = remember(packageName, appSearchQuery, isSortNewestFirst) {
                viewModel.pagedAppConversations(packageName, appSearchQuery, isSortNewestFirst)
            }
            val pagedChatSummaries = pagedChatsFlow.collectAsLazyPagingItems()
            val isChatsRefreshing = pagedChatSummaries.loadState.refresh is LoadState.Loading

            if (pagedChatSummaries.itemCount == 0 && !isChatsRefreshing) {
                EmptyStateView(message = "No chat threads recorded for $appName yet.")
            } else if (pagedChatSummaries.itemCount == 0 && isChatsRefreshing) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("app_chats_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        count = pagedChatSummaries.itemCount,
                        key = pagedChatSummaries.itemKey { "${it.packageName}_${it.conversationId}" }
                    ) { index ->
                        val summary = pagedChatSummaries[index] ?: return@items
                        val convKey = "${summary.packageName}_${summary.conversationId}"
                        val chatPolicy = allChatPolicies.firstOrNull { it.id == convKey }
                        val conv = ConversationGroupItem(
                            id = convKey,
                            packageName = summary.packageName,
                            appName = summary.appName,
                            conversationId = summary.conversationId,
                            conversationName = summary.conversationName,
                            count = summary.messageCount,
                            latestMessage = summary.latestMessage,
                            latestTimestamp = summary.latestTimestamp,
                            policy = chatPolicy?.policy ?: defaultPolicy,
                            retentionHours = chatPolicy?.retentionDurationHours ?: defaultRetentionHours
                        )
                        val isConvSelected = selectedConversationIds.contains(conv.id)
                        ConversationCard(
                            item = conv,
                            isMultiSelectMode = isChatMultiSelectMode,
                            isSelected = isConvSelected,
                            onClick = {
                                if (isChatMultiSelectMode) {
                                    if (isConvSelected) selectedConversationIds.remove(conv.id)
                                    else selectedConversationIds.add(conv.id)
                                } else {
                                    onOpenConversation(conv.id)
                                }
                            },
                            onEditPolicy = onEditPolicy,
                            onClearHistory = {
                                viewModel.deleteByConversation(conv.packageName, conv.conversationId)
                                Toast.makeText(context, "Cleared history for ${conv.conversationName}", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }

                    when (pagedChatSummaries.loadState.append) {
                        is LoadState.Loading -> {
                            item(key = "app_chats_paging_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                        }
                        is LoadState.Error -> {
                            item(key = "app_chats_paging_error") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    TextButton(onClick = { pagedChatSummaries.retry() }) {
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

    if (showDeleteSelectedChatsDialog) {
        val count = selectedConversationIds.size
        AlertDialog(
            onDismissRequest = { showDeleteSelectedChatsDialog = false },
            title = { Text("Delete $count Selected Chat${if (count == 1) "" else "s"}?") },
            text = { Text("All recorded messages in the selected chat threads will be permanently deleted.") },
            confirmButton = {
                Button(
                    onClick = {
                        val targets = filteredConversations
                            .filter { selectedConversationIds.contains(it.id) }
                            .map { it.packageName to it.conversationId }
                        viewModel.deleteByConversations(targets)
                        selectedConversationIds.clear()
                        isChatMultiSelectMode = false
                        showDeleteSelectedChatsDialog = false
                        Toast.makeText(context, "Deleted $count chat thread${if (count == 1) "" else "s"}", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedChatsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text("Clear All Records for $appName?", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = { Text("This will permanently delete all recorded notifications and chats for $appName. This action cannot be undone.", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteByPackage(packageName)
                        showDeleteAllDialog = false
                        Toast.makeText(context, "Cleared records for $appName", Toast.LENGTH_SHORT).show()
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete Everything", color = MaterialTheme.colorScheme.onError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

// Full Chat Thread Screen (Allows viewing entire conversation messages chronologically)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatThreadDetailView(
    conversation: ConversationGroupItem?,
    notifications: List<NotificationItem>,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onEditPolicy: () -> Unit
) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)

    var chatSearchQuery by remember { mutableStateOf("") }
    var showChatTools by rememberSaveable { mutableStateOf(false) }
    var excludeDialogTarget by remember { mutableStateOf<NotificationItem?>(null) }
    var isSortNewestFirst by remember { mutableStateOf(true) } // Default true -> newest on top everywhere
    var isMultiSelectMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<Long>() }
    var showDeleteChatDialog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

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

    val convName = conversation?.conversationName ?: notifications.firstOrNull()?.conversationName ?: "Chat Thread"
    val appName = conversation?.appName ?: notifications.firstOrNull()?.appName ?: "App"
    val policy = conversation?.policy ?: RecordingPolicy.PERMANENT
    val retentionHours = conversation?.retentionHours ?: 168L

    val filteredMessages = remember(notifications, chatSearchQuery, isSortNewestFirst) {
        val list = if (chatSearchQuery.isBlank()) notifications
        else notifications.filter {
            it.text.contains(chatSearchQuery, ignoreCase = true) ||
            (it.sender?.contains(chatSearchQuery, ignoreCase = true) == true) ||
            it.title.contains(chatSearchQuery, ignoreCase = true)
        }
        if (isSortNewestFirst) list.sortedByDescending { it.timestamp }
        else list.sortedBy { it.timestamp }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("chat_thread_detail_view")
    ) {
        // Top App Bar (zero insets since outer Scaffold already pads status bar)
        val chatPolicyShort = when (policy) {
            RecordingPolicy.PERMANENT -> "Permanent"
            RecordingPolicy.TEMPORARY -> "Temp (${formatHours(retentionHours)})"
            RecordingPolicy.IGNORE -> "Ignored"
        }
        TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = convName.take(1).uppercase(),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontSize = 15.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onEditPolicy() }
                    ) {
                        Text(
                            text = convName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$appName • ${notifications.size} msgs • $chatPolicyShort",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("chat_thread_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
            },
            actions = {
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit Chat Retention Override") },
                            onClick = {
                                showMenu = false
                                onEditPolicy()
                            },
                            leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        )
                        DropdownMenuItem(
                            text = { Text("Export Chat (TXT)") },
                            onClick = {
                                showMenu = false
                                val text = viewModel.getExportText(notifications)
                                shareExport(context, text, "text/plain", "${convName}_chat.txt")
                            },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        )
                        DropdownMenuItem(
                            text = { Text("Export Chat (CSV)") },
                            onClick = {
                                showMenu = false
                                val csv = viewModel.getExportCsv(notifications)
                                shareExport(context, csv, "text/csv", "${convName}_chat.csv")
                            },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        )
                        DropdownMenuItem(
                            text = { Text("Export Chat (JSON)") },
                            onClick = {
                                showMenu = false
                                val json = viewModel.getExportJson(notifications)
                                shareExport(context, json, "application/json", "${convName}_chat.json")
                            },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        )
                        DropdownMenuItem(
                            text = { Text("Copy Entire Conversation") },
                            onClick = {
                                showMenu = false
                                val text = viewModel.getExportText(notifications)
                                copyToClipboard(context, "$convName Chat", text)
                            },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear All Messages in Chat", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showMenu = false
                                showDeleteChatDialog = true
                            },
                            leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface
            )
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), thickness = 1.dp)

        // Compact In-chat Search & Collapsible Tools Toolbar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                CompactSearchBar(
                    query = chatSearchQuery,
                    onQueryChange = { chatSearchQuery = it },
                    placeholder = "Search messages...",
                    searchTestTag = "chat_search_input",
                    showFilterToggle = true,
                    filtersExpanded = showChatTools,
                    activeFilterCount = if (isMultiSelectMode) 1 else 0,
                    onToggleFilters = { showChatTools = !showChatTools },
                    filterButtonTestTag = "chat_tools_toggle"
                )

                AnimatedVisibility(visible = showChatTools) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = { isSortNewestFirst = !isSortNewestFirst },
                            leadingIcon = {
                                Icon(
                                    Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    if (isSortNewestFirst) "Newest" else "Oldest",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.testTag("chat_sort_button")
                        )

                        FilterChip(
                            selected = isMultiSelectMode,
                            onClick = {
                                isMultiSelectMode = !isMultiSelectMode
                                if (!isMultiSelectMode) selectedIds.clear()
                            },
                            leadingIcon = {
                                Icon(
                                    if (isMultiSelectMode) Icons.Default.CheckCircle else Icons.Default.SelectAll,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    if (isMultiSelectMode) "Done" else "Select",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isMultiSelectMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("chat_multiselect_toggle")
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), thickness = 1.dp)

        AnimatedVisibility(visible = isMultiSelectMode) {
            MultiSelectActionBar(
                selectedCount = selectedIds.size,
                totalCount = filteredMessages.size,
                onToggleSelectAll = {
                    if (selectedIds.size == filteredMessages.size && filteredMessages.isNotEmpty()) {
                        selectedIds.clear()
                    } else {
                        selectedIds.clear()
                        selectedIds.addAll(filteredMessages.map { it.id })
                    }
                },
                onCopy = {
                    val selectedItems = filteredMessages.filter { selectedIds.contains(it.id) }
                    if (selectedItems.isNotEmpty()) {
                        copyTextToClipboard(
                            context = context,
                            label = "Selected Chat Messages",
                            text = viewModel.getExportText(selectedItems),
                            toastMessage = "Copied ${selectedItems.size} messages"
                        )
                    }
                },
                onShare = {
                    val selectedItems = filteredMessages.filter { selectedIds.contains(it.id) }
                    if (selectedItems.isNotEmpty()) {
                        shareTextContent(
                            context = context,
                            title = "$convName (${selectedItems.size} messages)",
                            text = viewModel.getExportText(selectedItems)
                        )
                    }
                },
                onDelete = {
                    viewModel.deleteNotifications(selectedIds.toList())
                    selectedIds.clear()
                    isMultiSelectMode = false
                    Toast.makeText(context, "Deleted selected messages", Toast.LENGTH_SHORT).show()
                },
                onClose = {
                    selectedIds.clear()
                    isMultiSelectMode = false
                },
                testTagPrefix = "chat_select"
            )
        }

        // Message Thread Stream (infinite Room Paging 3 with date-grouped minimalist bubbles)
        val chatPkg = conversation?.packageName ?: notifications.firstOrNull()?.packageName
        val chatConvId = conversation?.conversationId ?: notifications.firstOrNull()?.conversationId
        if (chatPkg != null && chatConvId != null) {
            val pagedChatFlow = remember(chatPkg, chatConvId, chatSearchQuery, isSortNewestFirst) {
                viewModel.pagedChatMessages(chatPkg, chatConvId, chatSearchQuery, isSortNewestFirst)
            }
            val pagedChatItems = pagedChatFlow.collectAsLazyPagingItems()
            val isChatRefreshing = pagedChatItems.loadState.refresh is LoadState.Loading
            if (pagedChatItems.itemCount == 0 && !isChatRefreshing) {
                EmptyStateView(message = "No messages found in this chat thread.")
            } else if (pagedChatItems.itemCount == 0 && isChatRefreshing) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("chat_messages_list"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        count = pagedChatItems.itemCount,
                        key = pagedChatItems.itemKey { "chat_msg_${it.id}" }
                    ) { index ->
                        val item = pagedChatItems[index] ?: return@items
                        val (dateKey, dateLabel) = dateKeyAndLabel(item.timestamp)
                        val prevDateKey = if (index > 0) {
                            pagedChatItems.peek(index - 1)?.let { dateKeyAndLabel(it.timestamp).first }
                        } else null
                        val isSelected = selectedIds.contains(item.id)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (dateKey != prevDateKey) {
                                DateGroupHeader(dateLabel)
                            }
                            CompactNotificationBubble(
                                item = item,
                                isSelected = isSelected,
                                isMultiSelectMode = isMultiSelectMode,
                                onToggleSelect = {
                                    if (isSelected) selectedIds.remove(item.id)
                                    else selectedIds.add(item.id)
                                },
                                onDelete = {
                                    viewModel.deleteNotification(item.id)
                                    Toast.makeText(context, "Message deleted", Toast.LENGTH_SHORT).show()
                                },
                                showAppName = false,
                                showAppIcon = true,
                                testTagPrefix = "message_bubble",
                                onExcludeSimilar = { excludeDialogTarget = item },
                                onDisableApp = {
                                    viewModel.disableRecordingForApp(item.packageName, item.appName)
                                    Toast.makeText(context, "Disabled recording for ${item.appName}", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }

                    when (pagedChatItems.loadState.append) {
                        is LoadState.Loading -> {
                            item(key = "chat_paging_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                        }
                        is LoadState.Error -> {
                            item(key = "chat_paging_error") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    TextButton(onClick = { pagedChatItems.retry() }) {
                                        Text("Could not load more • Retry")
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
        } else {
            EmptyStateView(message = "No messages found in this chat thread.")
        }
    }

    if (showDeleteChatDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteChatDialog = false },
            title = { Text("Clear Chat Messages?", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = { Text("This will permanently delete all recorded messages in the '$convName' conversation.", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                Button(
                    onClick = {
                        conversation?.let {
                            viewModel.deleteByConversation(it.packageName, it.conversationId)
                        }
                        showDeleteChatDialog = false
                        Toast.makeText(context, "Cleared chat messages", Toast.LENGTH_SHORT).show()
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete Chat", color = MaterialTheme.colorScheme.onError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteChatDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

@Composable
private fun ChatMessageBubble(
    item: NotificationItem,
    isMultiSelectMode: Boolean,
    isSelected: Boolean,
    onToggleSelection: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var showDetailDialog by remember { mutableStateOf(false) }
    var showBubbleMenu by remember { mutableStateOf(false) }

    val timeFormat = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())
    val timeStr = timeFormat.format(Date(item.timestamp))
    val senderName = item.sender ?: item.title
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
            .clickable(
                onClick = {
                    if (isMultiSelectMode) onToggleSelection()
                    else showDetailDialog = true
                }
            )
            .testTag("message_bubble_${item.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 12.dp)
        ) {
            // Header Row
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
                            imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    Text(
                        text = senderName,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = timeStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Box {
                    IconButton(onClick = { showBubbleMenu = true }) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "More options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showBubbleMenu,
                        onDismissRequest = { showBubbleMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("View Full Message") },
                            leadingIcon = {
                                Icon(Icons.Default.OpenInFull, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                showBubbleMenu = false
                                showDetailDialog = true
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Copy Text") },
                            leadingIcon = {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                showBubbleMenu = false
                                onCopy()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Share") },
                            leadingIcon = {
                                Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                showBubbleMenu = false
                                onShare()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Delete Message", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                showBubbleMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            // Message Body with Clickable URLs
            ClickableUrlText(
                text = item.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 10.dp)
            )

            if (isLongMessage) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Tap to view full message",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun AppNotificationDetailCard(
    item: NotificationItem,
    isMultiSelectMode: Boolean,
    isSelected: Boolean,
    onToggleSelection: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var showDetailDialog by remember { mutableStateOf(false) }
    var showCardMenu by remember { mutableStateOf(false) }

    val timeFormat = remember { SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()) }
    val timeStr = timeFormat.format(Date(item.timestamp))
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
            .clickable(
                onClick = {
                    if (isMultiSelectMode) onToggleSelection()
                    else showDetailDialog = true
                }
            )
            .testTag("app_notification_card_${item.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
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
                            imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = timeStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Box {
                    IconButton(onClick = { showCardMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }

                    DropdownMenu(
                        expanded = showCardMenu,
                        onDismissRequest = { showCardMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("View Full Message") },
                            leadingIcon = {
                                Icon(Icons.Default.OpenInFull, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                showCardMenu = false
                                showDetailDialog = true
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Copy Notification") },
                            leadingIcon = {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                showCardMenu = false
                                onCopy()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Share") },
                            leadingIcon = {
                                Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                showCardMenu = false
                                onShare()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                showCardMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            if (item.text.isNotBlank()) {
                ClickableUrlText(
                    text = item.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 10.dp)
                )

                if (isLongMessage) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Tap to view full message",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun PolicyChip(policy: RecordingPolicy, hours: Long) {
    val (bg, fg, border, text) = when (policy) {
        RecordingPolicy.PERMANENT -> Quadruple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
            "Permanent"
        )
        RecordingPolicy.TEMPORARY -> Quadruple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f),
            "Temp (${formatHours(hours)})"
        )
        RecordingPolicy.IGNORE -> Quadruple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            MaterialTheme.colorScheme.error.copy(alpha = 0.25f),
            "Ignore"
        )
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun AppPolicyEditDialog(
    app: AppGroupItem,
    onDismiss: () -> Unit,
    onSave: (RecordingPolicy, Long) -> Unit
) {
    var selectedPolicy by remember { mutableStateOf(app.policy) }
    var selectedHours by remember { mutableLongStateOf(app.retentionHours) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Policy: ${app.appName}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Configure how notifications from this app are recorded and retained:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                RecordingPolicy.entries.forEach { policy ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedPolicy = policy }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedPolicy == policy,
                            onClick = { selectedPolicy = policy },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MaterialTheme.colorScheme.primary,
                                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(policy.title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                text = when (policy) {
                                    RecordingPolicy.PERMANENT -> "Keep indefinitely in Room database"
                                    RecordingPolicy.TEMPORARY -> "Automatically clean up after set retention"
                                    RecordingPolicy.IGNORE -> "Do not record notifications from this app"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (selectedPolicy == RecordingPolicy.TEMPORARY) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Temporary Retention Duration:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            24L to "1 Day",
                            72L to "3 Days",
                            168L to "1 Week",
                            720L to "1 Month"
                        ).forEach { (h, label) ->
                            val isSelected = selectedHours == h
                            OutlinedButton(
                                onClick = { selectedHours = h },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedPolicy, selectedHours) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Save Policy", color = MaterialTheme.colorScheme.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun ChatPolicyEditDialog(
    conv: ConversationGroupItem,
    onDismiss: () -> Unit,
    onSave: (RecordingPolicy, Long) -> Unit
) {
    var selectedPolicy by remember { mutableStateOf(conv.policy) }
    var selectedHours by remember { mutableLongStateOf(conv.retentionHours) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Chat Override: ${conv.conversationName}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Override parent app (${conv.appName}) policy for this specific chat thread:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                RecordingPolicy.entries.forEach { policy ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedPolicy = policy }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedPolicy == policy,
                            onClick = { selectedPolicy = policy },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MaterialTheme.colorScheme.primary,
                                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(policy.title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    }
                }

                if (selectedPolicy == RecordingPolicy.TEMPORARY) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Retention Duration:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            24L to "1 Day",
                            72L to "3 Days",
                            168L to "1 Week",
                            720L to "1 Month"
                        ).forEach { (h, label) ->
                            val isSelected = selectedHours == h
                            OutlinedButton(
                                onClick = { selectedHours = h },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedPolicy, selectedHours) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Save Override", color = MaterialTheme.colorScheme.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun EmptyStateView(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, text)
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
}

private fun shareExport(context: Context, content: String, mimeType: String, filename: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_TEXT, content)
        putExtra(Intent.EXTRA_TITLE, filename)
    }
    val shareIntent = Intent.createChooser(sendIntent, "Export Notifications")
    shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(shareIntent)
}

private fun formatHours(hours: Long): String {
    return when {
        hours < 24 -> "${hours}h"
        hours % 168L == 0L -> "${hours / 168}w"
        hours % 24L == 0L -> "${hours / 24}d"
        else -> "${hours}h"
    }
}
