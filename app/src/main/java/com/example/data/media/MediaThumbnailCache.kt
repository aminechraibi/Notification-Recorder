package com.example.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.domain.model.MediaAttachment
import com.example.domain.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Memory-bounded LRU cache for downsampled image and video thumbnails.
 * All decoding executes strictly off the main thread on [Dispatchers.IO].
 */
object MediaThumbnailCache {

    private val maxCacheBytes: Int = (Runtime.getRuntime().maxMemory() / 12L)
        .coerceIn(4L * 1024L * 1024L, 16L * 1024L * 1024L)
        .toInt()

    private val cache = object : LruCache<String, Bitmap>(maxCacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.allocationByteCount.coerceAtLeast(1)
        }
    }

    suspend fun loadThumbnail(
        attachment: MediaAttachment,
        maxDimensionPx: Int = 512
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = "${attachment.sha256}_$maxDimensionPx"
        cache.get(key)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached.asImageBitmap()
        }

        val file = File(attachment.filePath)
        if (!file.exists() || !file.canRead()) return@withContext null

        val decoded = try {
            when (attachment.mediaType) {
                MediaType.IMAGE -> decodeSampledImage(file.absolutePath, maxDimensionPx)
                MediaType.VIDEO -> decodeVideoFrame(file.absolutePath, maxDimensionPx)
            }
        } catch (_: OutOfMemoryError) {
            cache.evictAll()
            null
        } catch (_: Exception) {
            null
        }

        if (decoded != null && !decoded.isRecycled) {
            cache.put(key, decoded)
            decoded.asImageBitmap()
        } else {
            null
        }
    }

    private fun decodeSampledImage(path: String, reqSize: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var inSampleSize = 1
        while ((bounds.outHeight / inSampleSize) > reqSize * 2 || (bounds.outWidth / inSampleSize) > reqSize * 2) {
            inSampleSize *= 2
        }

        val opts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            this.inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    private fun decodeVideoFrame(path: String, reqSize: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            val raw = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return null
            val maxSide = maxOf(raw.width, raw.height)
            if (maxSide <= reqSize) {
                raw
            } else {
                val scale = reqSize.toFloat() / maxSide
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== raw) raw.recycle()
                scaled
            }
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun clear() {
        cache.evictAll()
    }
}
