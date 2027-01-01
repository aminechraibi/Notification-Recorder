package com.example.data.media

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.example.data.local.dao.AttachmentDao
import com.example.data.local.entity.NotificationAttachmentEntity
import com.example.data.logging.DiagnosticsLogger
import com.example.domain.model.MediaAttachment
import com.example.domain.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Candidate media reference extracted synchronously while the StatusBarNotification is still live.
 * Actual file copying runs asynchronously on [Dispatchers.IO].
 */
sealed class MediaCandidate {
    abstract val sourceExtra: String
    abstract val preferredMimeType: String?
    abstract val displayName: String?

    data class UriSource(
        val uri: Uri,
        override val preferredMimeType: String? = null,
        override val displayName: String? = null,
        override val sourceExtra: String
    ) : MediaCandidate()

    data class BitmapSource(
        val bitmap: Bitmap,
        override val preferredMimeType: String = "image/jpeg",
        override val displayName: String? = null,
        override val sourceExtra: String
    ) : MediaCandidate()

    data class IconSource(
        val icon: Icon,
        override val preferredMimeType: String = "image/png",
        override val displayName: String? = null,
        override val sourceExtra: String
    ) : MediaCandidate()
}

/**
 * Extracts and stores notification image/video attachments in app-private storage
 * (`filesDir/captured_media/`) with SHA-256 deduplication, size caps, and safe error handling.
 */
class MediaCaptureManager(
    private val context: Context,
    private val attachmentDao: AttachmentDao,
    private val logger: DiagnosticsLogger? = DiagnosticsLogger.getInstance(context),
    private val baseDir: File = File(context.filesDir, MEDIA_DIR_NAME),
    private val maxImageBytes: Long = DEFAULT_MAX_IMAGE_BYTES,
    private val maxVideoBytes: Long = DEFAULT_MAX_VIDEO_BYTES
) {
    companion object {
        private const val TAG = "MediaCaptureManager"
        const val MEDIA_DIR_NAME = "captured_media"
        const val DEFAULT_MAX_IMAGE_BYTES = 25L * 1024L * 1024L // 25 MB
        const val DEFAULT_MAX_VIDEO_BYTES = 100L * 1024L * 1024L // 100 MB
        private const val COPY_BUFFER_SIZE = 16 * 1024
        private const val MAX_BITMAP_DIMENSION = 2048

        private val KNOWN_URI_EXTRA_KEYS = listOf(
            "android.backgroundImageUri",
            "android.mediaUri",
            "image_uri",
            "picture_uri",
            "video_uri",
            "media_uri",
            "attachment_uri"
        )

        /**
         * Extracts all accessible image/video candidates from a notification's extras Bundle,
         * covering EXTRA_PICTURE, EXTRA_PICTURE_ICON, MessagingStyle EXTRA_MESSAGES &
         * EXTRA_HISTORIC_MESSAGES data URIs, EXTRA_BACKGROUND_IMAGE_URI, and known URI extras.
         */
        @Suppress("DEPRECATION")
        fun extractCandidates(notification: Notification?): List<MediaCandidate> {
            val extras = notification?.extras ?: return emptyList()
            val results = mutableListOf<MediaCandidate>()
            val seenUris = mutableSetOf<String>()

            fun addUri(uri: Uri?, mime: String?, sourceExtra: String, displayName: String? = null) {
                if (uri == null) return
                val raw = uri.toString()
                if (raw.isBlank() || !seenUris.add(raw)) return
                val scheme = uri.scheme?.lowercase()
                if (scheme != "content" && scheme != "file" && scheme != "android.resource") return
                // Filter out explicitly non-image/non-video MIME types (e.g. audio)
                if (!mime.isNullOrBlank()) {
                    val m = mime.lowercase()
                    if (!m.startsWith("image/") && !m.startsWith("video/")) return
                }
                results.add(
                    MediaCandidate.UriSource(
                        uri = uri,
                        preferredMimeType = mime?.takeIf { it.isNotBlank() },
                        displayName = displayName?.takeIf { it.isNotBlank() },
                        sourceExtra = sourceExtra
                    )
                )
            }

            // 1. BigPictureStyle EXTRA_PICTURE Bitmap
            val pictureBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getParcelable(Notification.EXTRA_PICTURE, Bitmap::class.java)
            } else {
                extras.getParcelable(Notification.EXTRA_PICTURE) as? Bitmap
            }
            if (pictureBitmap != null && !pictureBitmap.isRecycled && pictureBitmap.width > 0 && pictureBitmap.height > 0) {
                results.add(
                    MediaCandidate.BitmapSource(
                        bitmap = pictureBitmap,
                        sourceExtra = "EXTRA_PICTURE"
                    )
                )
            }

            // 2. API 31+ BigPictureStyle EXTRA_PICTURE_ICON
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val pictureIcon = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    extras.getParcelable(Notification.EXTRA_PICTURE_ICON, Icon::class.java)
                } else {
                    extras.getParcelable(Notification.EXTRA_PICTURE_ICON) as? Icon
                }
                if (pictureIcon != null && pictureBitmap == null) {
                    results.add(
                        MediaCandidate.IconSource(
                            icon = pictureIcon,
                            sourceExtra = "EXTRA_PICTURE_ICON"
                        )
                    )
                }
            }

            // 3. MessagingStyle EXTRA_MESSAGES & EXTRA_HISTORIC_MESSAGES dataUri/dataMimeType
            val messageArrayKeys = mutableListOf(Notification.EXTRA_MESSAGES to "MESSAGING_DATA_URI")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                messageArrayKeys.add(Notification.EXTRA_HISTORIC_MESSAGES to "HISTORIC_MESSAGING_DATA_URI")
            }
            for ((arrayKey, sourceLabel) in messageArrayKeys) {
                val msgBundles = extras.getParcelableArray(arrayKey) ?: continue
                for (item in msgBundles) {
                    if (item is Bundle) {
                        val msgUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            item.getParcelable("uri", Uri::class.java)
                        } else {
                            item.getParcelable("uri") as? Uri
                        } ?: item.getString("uri")?.let { runCatching { Uri.parse(it) }.getOrNull() }
                        val mimeType = item.getString("type")
                        addUri(msgUri, mimeType, sourceLabel)
                    }
                }
            }

            // 4. Known notification background/media URI extras
            for (key in KNOWN_URI_EXTRA_KEYS) {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    extras.getParcelable(key, Uri::class.java)
                } else {
                    extras.getParcelable(key) as? Uri
                } ?: extras.getString(key)?.let { runCatching { Uri.parse(it) }.getOrNull() }
                if (uri != null) {
                    addUri(uri, null, key)
                }
            }

            // 5. Defensive scan for any remaining Uri extras explicitly hinting image/video
            for (key in extras.keySet()) {
                if (key in KNOWN_URI_EXTRA_KEYS) continue
                val keyLower = key.lowercase()
                if (!keyLower.contains("image") && !keyLower.contains("video") && !keyLower.contains("picture") && !keyLower.contains("media")) {
                    continue
                }
                if (keyLower.contains("session") || keyLower.contains("icon") || keyLower.contains("avatar")) {
                    continue
                }
                val rawObj = runCatching { extras.get(key) }.getOrNull() ?: continue
                val uri = when (rawObj) {
                    is Uri -> rawObj
                    is String -> if (rawObj.startsWith("content://") || rawObj.startsWith("file://")) {
                        runCatching { Uri.parse(rawObj) }.getOrNull()
                    } else null
                    else -> null
                }
                addUri(uri, null, "EXTRA_$key")
            }

            return results
        }
    }

    init {
        ensureStorageDirectories()
    }

    private fun ensureStorageDirectories(): Boolean {
        return try {
            if (!baseDir.exists()) baseDir.mkdirs()
            val imagesDir = File(baseDir, "images")
            val videosDir = File(baseDir, "videos")
            if (!imagesDir.exists()) imagesDir.mkdirs()
            if (!videosDir.exists()) videosDir.mkdirs()
            val nomedia = File(baseDir, ".nomedia")
            if (!nomedia.exists()) nomedia.createNewFile()
            true
        } catch (e: IOException) {
            logger?.logError(TAG, "Failed to initialize media storage directories", e)
            false
        }
    }

    /**
     * Captures all candidate attachments for [notificationId] on [Dispatchers.IO].
     * Deduplicates by SHA-256 so identical files are never stored twice on disk.
     */
    suspend fun captureAndSaveAttachments(
        notificationId: Long,
        candidates: List<MediaCandidate>,
        timestamp: Long = System.currentTimeMillis()
    ): List<MediaAttachment> = withContext(Dispatchers.IO) {
        if (candidates.isEmpty()) return@withContext emptyList()
        if (!ensureStorageDirectories()) return@withContext emptyList()

        val saved = mutableListOf<MediaAttachment>()
        for (candidate in candidates) {
            val result = try {
                when (candidate) {
                    is MediaCandidate.UriSource -> saveUriCandidate(notificationId, candidate, timestamp)
                    is MediaCandidate.BitmapSource -> saveBitmapCandidate(notificationId, candidate, timestamp)
                    is MediaCandidate.IconSource -> saveIconCandidate(notificationId, candidate, timestamp)
                }
            } catch (e: SecurityException) {
                logger?.logWarn(TAG, "Permission denied reading attachment (${candidate.sourceExtra}): ${e.message}")
                null
            } catch (e: OutOfMemoryError) {
                logger?.logWarn(TAG, "Out of memory decoding attachment (${candidate.sourceExtra})")
                null
            } catch (e: Exception) {
                logger?.logError(TAG, "Failed saving attachment (${candidate.sourceExtra})", e)
                null
            }
            if (result != null) {
                saved.add(result)
            }
        }
        saved
    }

    private suspend fun saveUriCandidate(
        notificationId: Long,
        candidate: MediaCandidate.UriSource,
        timestamp: Long
    ): MediaAttachment? {
        val resolver = context.contentResolver
        val resolvedMime = (candidate.preferredMimeType
            ?: runCatching { resolver.getType(candidate.uri) }.getOrNull()
            ?: inferMimeFromUri(candidate.uri))
            ?.lowercase()
            ?: return null

        val mediaType = when {
            resolvedMime.startsWith("image/") -> MediaType.IMAGE
            resolvedMime.startsWith("video/") -> MediaType.VIDEO
            else -> return null
        }

        val maxBytes = if (mediaType == MediaType.VIDEO) maxVideoBytes else maxImageBytes
        val displayName = candidate.displayName ?: queryDisplayName(candidate.uri)
        val inputStream = resolver.openInputStream(candidate.uri) ?: return null

        return inputStream.use { stream ->
            saveStreamInternal(
                notificationId = notificationId,
                inputStream = stream,
                mediaType = mediaType,
                mimeType = resolvedMime,
                maxBytes = maxBytes,
                displayName = displayName,
                sourceExtra = candidate.sourceExtra,
                capturedAt = timestamp
            )
        }
    }

    private suspend fun saveBitmapCandidate(
        notificationId: Long,
        candidate: MediaCandidate.BitmapSource,
        timestamp: Long
    ): MediaAttachment? {
        val bitmap = candidate.bitmap
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null

        val scaled = scaleBitmapIfNeeded(bitmap, MAX_BITMAP_DIMENSION)
        val out = ByteArrayOutputStream()
        val compressed = scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
        if (scaled !== bitmap) scaled.recycle()
        if (!compressed) return null

        val bytes = out.toByteArray()
        return bytes.inputStream().use { stream ->
            saveStreamInternal(
                notificationId = notificationId,
                inputStream = stream,
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                maxBytes = maxImageBytes,
                displayName = candidate.displayName,
                sourceExtra = candidate.sourceExtra,
                capturedAt = timestamp
            )
        }
    }

    private suspend fun saveIconCandidate(
        notificationId: Long,
        candidate: MediaCandidate.IconSource,
        timestamp: Long
    ): MediaAttachment? {
        val drawable = runCatching { candidate.icon.loadDrawable(context) }.getOrNull() ?: return null
        val bitmap = drawableToBitmap(drawable, MAX_BITMAP_DIMENSION) ?: return null
        return try {
            saveBitmapCandidate(
                notificationId = notificationId,
                candidate = MediaCandidate.BitmapSource(
                    bitmap = bitmap,
                    sourceExtra = candidate.sourceExtra,
                    displayName = candidate.displayName
                ),
                timestamp = timestamp
            )
        } finally {
            if (!(drawable is BitmapDrawable && drawable.bitmap === bitmap)) {
                bitmap.recycle()
            }
        }
    }

    /**
     * Streams content into a temporary file while computing SHA-256 and enforcing [maxBytes].
     * Reuses an existing file on disk when an identical hash has already been saved.
     */
    suspend fun saveStreamInternal(
        notificationId: Long,
        inputStream: InputStream,
        mediaType: MediaType,
        mimeType: String,
        maxBytes: Long,
        displayName: String? = null,
        sourceExtra: String = "STREAM",
        capturedAt: Long = System.currentTimeMillis()
    ): MediaAttachment? = withContext(Dispatchers.IO) {
        if (!ensureStorageDirectories()) return@withContext null

        val subDir = File(baseDir, if (mediaType == MediaType.VIDEO) "videos" else "images")
        val tempFile = File(subDir, "tmp_${UUID.randomUUID()}.part")
        val digest = MessageDigest.getInstance("SHA-256")
        var totalBytes = 0L

        try {
            FileOutputStream(tempFile).use { output ->
                val buffer = ByteArray(COPY_BUFFER_SIZE)
                while (true) {
                    val read = inputStream.read(buffer)
                    if (read == -1) break
                    totalBytes += read
                    if (totalBytes > maxBytes) {
                        tempFile.delete()
                        logger?.logWarn(TAG, "Skipped oversized $mediaType attachment (>$maxBytes bytes)")
                        return@withContext null
                    }
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                }
                output.flush()
            }

            if (totalBytes == 0L) {
                tempFile.delete()
                return@withContext null
            }

            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }

            // Check if this exact attachment is already linked to this notification
            val sameNotifExisting = attachmentDao.findForNotificationBySha256(notificationId, sha256)
            if (sameNotifExisting != null && File(sameNotifExisting.filePath).exists()) {
                tempFile.delete()
                return@withContext sameNotifExisting.toDomain()
            }

            // Deduplicate identical file bytes across notifications
            val existingGlobal = attachmentDao.findBySha256(sha256)
            val finalFile: File
            val width: Int?
            val height: Int?
            val durationMs: Long?

            if (existingGlobal != null && File(existingGlobal.filePath).exists()) {
                tempFile.delete()
                finalFile = File(existingGlobal.filePath)
                width = existingGlobal.width
                height = existingGlobal.height
                durationMs = existingGlobal.durationMs
            } else {
                val extension = extensionForMime(mimeType, mediaType)
                finalFile = File(subDir, "${sha256.take(24)}.$extension")
                if (!finalFile.exists()) {
                    if (!tempFile.renameTo(finalFile)) {
                        tempFile.copyTo(finalFile, overwrite = true)
                        tempFile.delete()
                    }
                } else {
                    tempFile.delete()
                }
                val meta = extractMetadata(finalFile, mediaType)
                width = meta.width
                height = meta.height
                durationMs = meta.durationMs
            }

            val entity = NotificationAttachmentEntity(
                notificationId = notificationId,
                mediaType = mediaType.name,
                mimeType = mimeType,
                filePath = finalFile.absolutePath,
                sha256 = sha256,
                sizeBytes = totalBytes,
                displayName = displayName?.take(120),
                width = width,
                height = height,
                durationMs = durationMs,
                sourceExtra = sourceExtra,
                capturedAt = capturedAt
            )
            val newId = attachmentDao.insertAttachment(entity)
            entity.copy(id = newId).toDomain()
        } catch (e: IOException) {
            tempFile.delete()
            logger?.logError(TAG, "Storage error while saving media attachment", e)
            null
        }
    }

    private data class MediaMeta(
        val width: Int? = null,
        val height: Int? = null,
        val durationMs: Long? = null
    )

    private fun extractMetadata(file: File, mediaType: MediaType): MediaMeta {
        return try {
            when (mediaType) {
                MediaType.IMAGE -> {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    MediaMeta(
                        width = opts.outWidth.takeIf { it > 0 },
                        height = opts.outHeight.takeIf { it > 0 }
                    )
                }
                MediaType.VIDEO -> {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(file.absolutePath)
                        val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                        val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                        val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                        MediaMeta(width = w, height = h, durationMs = dur)
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            }
        } catch (_: Exception) {
            MediaMeta()
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            null
        }
    }

    private fun inferMimeFromUri(uri: Uri): String? {
        val ext = MimeTypeMap.getFileExtensionFromUrl(uri.toString())?.lowercase() ?: return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }

    private fun extensionForMime(mimeType: String, mediaType: MediaType): String {
        val mapped = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType.lowercase())
        if (!mapped.isNullOrBlank()) return mapped
        return when {
            mimeType.contains("png") -> "png"
            mimeType.contains("webp") -> "webp"
            mimeType.contains("gif") -> "gif"
            mediaType == MediaType.VIDEO -> "mp4"
            else -> "jpg"
        }
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun drawableToBitmap(drawable: Drawable, maxDim: Int): Bitmap? {
        if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            return drawable.bitmap
        }
        val rawW = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 512
        val rawH = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 512
        val ratio = minOf(1f, maxDim.toFloat() / maxOf(rawW, rawH))
        val w = (rawW * ratio).toInt().coerceAtLeast(1)
        val h = (rawH * ratio).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}
