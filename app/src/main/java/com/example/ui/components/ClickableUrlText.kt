package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BrandBlue
import java.util.regex.Pattern

private val URL_REGEX: Pattern = Pattern.compile(
    "((https?|ftp)://|(www\\.))([\\w_-]+(?:(?:\\.[\\w_-]+)+))([\\w.,@?^=%&:/~+#-]*[\\w@?^=%&/~+#-])?",
    Pattern.CASE_INSENSITIVE
)

/**
 * Extracts all URLs found in the provided string.
 */
fun extractUrls(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    val matcher = URL_REGEX.matcher(text)
    val urls = mutableListOf<String>()
    while (matcher.find()) {
        var url = matcher.group()
        if (url.startsWith("www.", ignoreCase = true)) {
            url = "https://$url"
        }
        if (!urls.contains(url)) {
            urls.add(url)
        }
    }
    return urls
}

/**
 * Safely opens a URL in an external browser.
 */
fun openUrl(context: Context, url: String) {
    try {
        val targetUrl = if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            "https://$url"
        } else {
            url
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Cannot open link: ${e.localizedMessage ?: "No web browser found"}", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Builds an AnnotatedString that highlights URLs with BrandBlue and underline.
 */
fun buildUrlAnnotatedString(
    text: String,
    textColor: Color,
    linkColor: Color = BrandBlue
): AnnotatedString {
    val matcher = URL_REGEX.matcher(text)
    return buildAnnotatedString {
        var lastIndex = 0
        while (matcher.find()) {
            val start = matcher.start()
            val end = matcher.end()

            // Append text before URL
            if (start > lastIndex) {
                append(text.substring(lastIndex, start))
            }

            var url = matcher.group()
            val targetUrl = if (url.startsWith("www.", ignoreCase = true)) "https://$url" else url

            // Append annotated URL
            pushStringAnnotation(tag = "URL", annotation = targetUrl)
            val spanStyle = SpanStyle(
                color = linkColor,
                textDecoration = TextDecoration.Underline,
                fontWeight = FontWeight.SemiBold
            )
            val startIndex = length
            append(url)
            addStyle(spanStyle, startIndex, length)
            pop()

            lastIndex = end
        }

        // Append remaining text
        if (lastIndex < text.length) {
            append(text.substring(lastIndex))
        }
    }
}

/**
 * Composable that displays text with interactive, clickable URLs.
 */
@Composable
fun ClickableUrlText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    linkColor: Color = BrandBlue,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    onUrlClick: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val annotatedString = remember(text, color, linkColor) {
        buildUrlAnnotatedString(text, color, linkColor)
    }

    val urls = remember(text) { extractUrls(text) }

    if (urls.isEmpty()) {
        // Simple fast path if no URLs exist
        Text(
            text = text,
            modifier = modifier,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow
        )
    } else {
        ClickableText(
            text = annotatedString,
            modifier = modifier,
            style = style.copy(color = color),
            maxLines = maxLines,
            overflow = overflow,
            onClick = { offset ->
                annotatedString.getStringAnnotations(tag = "URL", start = offset, end = offset)
                    .firstOrNull()?.let { annotation ->
                        if (onUrlClick != null) {
                            onUrlClick(annotation.item)
                        } else {
                            openUrl(context, annotation.item)
                        }
                    }
            }
        )
    }
}

/**
 * Interactive list of chips for quick action on detected links.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UrlActionChips(
    urls: List<String>,
    onCopyUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (urls.isEmpty()) return
    val context = LocalContext.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = if (urls.size == 1) "Detected Link:" else "Detected Links (${urls.size}):",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            urls.forEach { url ->
                val displayUrl = if (url.length > 36) url.take(33) + "..." else url

                AssistChip(
                    onClick = { openUrl(context, url) },
                    label = {
                        Text(
                            text = displayUrl,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open Link",
                            tint = BrandBlue,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy Link",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = BrandBlue.copy(alpha = 0.08f),
                        labelColor = BrandBlue
                    )
                )
            }
        }
    }
}
