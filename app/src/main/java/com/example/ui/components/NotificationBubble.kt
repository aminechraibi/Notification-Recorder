package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.MediaAttachment
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

sealed class DateGroupedRow {
    data class DateHeader(val label: String, val key: String) : DateGroupedRow()
    data class MessageRow(val item: NotificationItem) : DateGroupedRow()
}

/**
 * Groups an already-sorted list of notifications by calendar day with concise headers
 * ("Today", "Yesterday", "Dec 21", or "Dec 21, 2025" for prior years).
 */
fun groupNotificationsByDate(items: List<NotificationItem>): List<DateGroupedRow> {
    if (items.isEmpty()) return emptyList()
    val sameYearFmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
    val otherYearFmt = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    val nowCal = Calendar.getInstance()
    val currentYear = nowCal.get(Calendar.YEAR)
    val todayKey = keyFmt.format(nowCal.time)
    val yestCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val yesterdayKey = keyFmt.format(yestCal.time)
    val itemCal = Calendar.getInstance()

    val rows = mutableListOf<DateGroupedRow>()
    var lastDateKey: String? = null
    for (item in items) {
        val date = Date(item.timestamp)
        val dateKey = keyFmt.format(date)
        if (dateKey != lastDateKey) {
            itemCal.time = date
            val label = when (dateKey) {
                todayKey -> "Today"
                yesterdayKey -> "Yesterday"
                else -> if (itemCal.get(Calendar.YEAR) == currentYear) {
                    sameYearFmt.format(date)
                } else {
                    otherYearFmt.format(date)
                }
            }
            rows.add(DateGroupedRow.DateHeader(label, "header_$dateKey"))
            lastDateKey = dateKey
        }
        rows.add(DateGroupedRow.MessageRow(item))
    }
    return rows
}

/**
 * Returns a stable yyyy-MM-dd key and display label ("Today", "Yesterday", "EEE, MMM d", or "MMM d, yyyy")
 * for lazily rendering date separators in paginated [LazyColumn] feeds without materializing the full list.
 */
fun dateKeyAndLabel(timestamp: Long): Pair<String, String> {
    val date = Date(timestamp)
    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val dateKey = keyFmt.format(date)

    val nowCal = Calendar.getInstance()
    val currentYear = nowCal.get(Calendar.YEAR)
    val todayKey = keyFmt.format(nowCal.time)
    val yestCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val yesterdayKey = keyFmt.format(yestCal.time)

    val itemCal = Calendar.getInstance().apply { time = date }
    val label = when (dateKey) {
        todayKey -> "Today"
        yesterdayKey -> "Yesterday"
        else -> if (itemCal.get(Calendar.YEAR) == currentYear) {
            SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(date)
        } else {
            SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(date)
        }
    }
    return dateKey to label
}

@Composable
fun DateGroupHeader(label: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
            )
        }
    }
}

private object AppIconCache {
    private val cache = LruCache<String, ImageBitmap>(64)
    private val missing = mutableSetOf<String>()

    fun getOrLoad(context: Context, packageName: String): ImageBitmap? {
        cache.get(packageName)?.let { return it }
        if (packageName in missing) return null
        return try {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            val bitmap = drawableToBitmap(drawable, 96)
            val imageBitmap = bitmap.asImageBitmap()
            cache.put(packageName, imageBitmap)
            imageBitmap
        } catch (_: Exception) {
            missing.add(packageName)
            null
        }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth.coerceAtMost(sizePx) else sizePx
        val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight.coerceAtMost(sizePx) else sizePx
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}

@Composable
fun AppIconAvatar(
    packageName: String,
    appName: String,
    type: NotificationType,
    isSelected: Boolean = false,
    isMultiSelectMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appIcon = remember(packageName) { AppIconCache.getOrLoad(context, packageName) }

    val (avatarBg, avatarFg, defaultIcon) = when (type) {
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

    Box(
        modifier = modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(if (isMultiSelectMode && isSelected) MaterialTheme.colorScheme.primaryContainer else avatarBg)
            .border(
                width = if (isMultiSelectMode && isSelected) 1.5.dp else 0.5.dp,
                color = if (isMultiSelectMode && isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            isMultiSelectMode && isSelected -> Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            appIcon != null -> Image(
                bitmap = appIcon,
                contentDescription = appName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
            else -> Icon(
                imageVector = defaultIcon,
                contentDescription = appName,
                tint = avatarFg,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Shared minimalist compact message bubble used across Timeline (Home), App Detail, and Chat Threads.
 * Displays real app icon, sender, short timestamp (HH:mm), content with clickable URLs,
 * and a 48.dp touch-target three-dot / long-press action menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompactNotificationBubble(
    item: NotificationItem,
    isSelected: Boolean,
    isMultiSelectMode: Boolean,
    onToggleSelect: () -> Unit,
    onDelete: () -> Unit,
    showAppName: Boolean = true,
    showAppIcon: Boolean = true,
    testTagPrefix: String = "notification_card",
    onFilterApp: (() -> Unit)? = null,
    onFilterSender: (() -> Unit)? = null,
    onExcludeSimilar: (() -> Unit)? = null,
    onDisableApp: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var showDetailDialog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var previewAttachment by remember { mutableStateOf<MediaAttachment?>(null) }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val formattedTime = remember(item.timestamp) { timeFormat.format(Date(item.timestamp)) }
    val displaySender = remember(item.sender, item.title, item.appName) {
        item.sender?.takeIf { it.isNotBlank() && !it.equals(item.appName, ignoreCase = true) }
            ?: item.title.takeIf { it.isNotBlank() && !it.equals(item.appName, ignoreCase = true) }
            ?: item.appName
    }
    val isLongMessage = remember(item.text) { item.text.length > 140 || item.text.count { it == '\n' } >= 3 }

    if (showDetailDialog) {
        NotificationDetailDialog(
            item = item,
            onDismiss = { showDetailDialog = false }
        )
    }

    previewAttachment?.let { attachment ->
        MediaViewerDialog(
            attachment = attachment,
            context = context,
            onDismiss = { previewAttachment = null }
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        if (showAppIcon) {
            AppIconAvatar(
                packageName = item.packageName,
                appName = item.appName,
                type = item.type,
                isSelected = isSelected,
                isMultiSelectMode = isMultiSelectMode,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }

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
                .testTag("${testTagPrefix}_${item.id}"),
            color = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp),
            border = BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 2.dp)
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
                            if (isMultiSelectMode && !showAppIcon) {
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
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (showAppName && !displaySender.equals(item.appName, ignoreCase = true)) {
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
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    if (showAppName &&
                        !item.conversationName.isNullOrBlank() &&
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
                        Spacer(modifier = Modifier.height(2.dp))
                        ClickableUrlText(
                            text = item.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            linkColor = MaterialTheme.colorScheme.primary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (item.attachments.isNotEmpty()) {
                        MediaAttachmentStrip(
                            attachments = item.attachments,
                            onAttachmentClick = { previewAttachment = it }
                        )
                    }

                    if (isLongMessage) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Tap for full message",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Full 48.dp touch-target context menu cleanly aligned with the bubble body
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
                                copyBubbleText(context, "Notification", content)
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
                        onFilterApp?.let { filterApp ->
                            DropdownMenuItem(
                                text = { Text("Filter by ${item.appName}") },
                                leadingIcon = { Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    filterApp()
                                }
                            )
                        }
                        if (onFilterSender != null && !item.sender.isNullOrBlank()) {
                            DropdownMenuItem(
                                text = { Text("Filter by ${item.sender}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    onFilterSender()
                                }
                            )
                        }
                        onExcludeSimilar?.let { exclude ->
                            DropdownMenuItem(
                                text = { Text("Exclude Similar") },
                                leadingIcon = { Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    exclude()
                                }
                            )
                        }
                        onDisableApp?.let { disable ->
                            DropdownMenuItem(
                                text = { Text("Disable ${item.appName}") },
                                leadingIcon = { Icon(Icons.Default.NotificationsOff, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    disable()
                                }
                            )
                        }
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

private fun copyBubbleText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
