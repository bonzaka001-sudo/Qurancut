package com.example.rendu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import kotlin.math.roundToInt

/**
 * Fournisseur unifié d'images et de trames vidéo pour l'aperçu et l'export.
 * Utilise un cache LRU pour éviter les rechargements coûteux pendant la lecture.
 */
class MediaFrameProvider(private val context: Context) {

    private val imageCache = object : LruCache<String, Bitmap>(24) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    private val frameCache = object : LruCache<String, Bitmap>(40) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    private val retrievers = mutableMapOf<String, MediaMetadataRetriever>()

    fun getImageBitmap(uriString: String, targetWidth: Int, targetHeight: Int): Bitmap? {
        val key = "$uriString:${targetWidth}x$targetHeight"
        imageCache.get(key)?.let { if (!it.isRecycled) return it }

        return try {
            val uri = Uri.parse(uriString)
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }

            val sampleSize = calculateInSampleSize(
                boundsOpts.outWidth,
                boundsOpts.outHeight,
                targetWidth.coerceAtLeast(360),
                targetHeight.coerceAtLeast(360)
            )
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bmp = openStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            if (bmp != null) {
                imageCache.put(key, bmp)
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    fun getVideoFrame(
        uriString: String,
        sourceTimeSec: Double,
        targetWidth: Int,
        targetHeight: Int,
        exactFrame: Boolean
    ): Bitmap? {
        // Quantification à 33 ms (~30 fps) pour réutiliser le cache lors des pauses/retours
        val bucketMs = (sourceTimeSec.coerceAtLeast(0.0) * 30.0).roundToInt() * 33L
        val cacheKey = "$uriString:$bucketMs:${targetWidth}x$targetHeight"
        frameCache.get(cacheKey)?.let { if (!it.isRecycled) return it }

        return try {
            val retriever = synchronized(retrievers) {
                retrievers.getOrPut(uriString) {
                    MediaMetadataRetriever().apply {
                        setDataSource(context, Uri.parse(uriString))
                    }
                }
            }
            val timeUs = (sourceTimeSec.coerceAtLeast(0.0) * 1_000_000.0).toLong()
            val option = if (exactFrame) {
                MediaMetadataRetriever.OPTION_CLOSEST
            } else {
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            }

            val bmp = synchronized(retriever) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        option,
                        targetWidth.coerceAtLeast(180),
                        targetHeight.coerceAtLeast(180)
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, option)
                }
            }
            if (bmp != null) {
                frameCache.put(cacheKey, bmp)
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    suspend fun extractMediaDurationSec(uriString: String, isImage: Boolean): Double =
        withContext(Dispatchers.IO) {
            if (isImage) return@withContext 5.0
            try {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, Uri.parse(uriString))
                val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                retriever.release()
                val ms = durStr?.toLongOrNull() ?: 5000L
                (ms / 1000.0).coerceAtLeast(0.5)
            } catch (_: Exception) {
                5.0
            }
        }

    private fun openStream(uri: Uri): InputStream? {
        return context.contentResolver.openInputStream(uri)
    }

    private fun calculateInSampleSize(rawW: Int, rawH: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (rawH > reqH || rawW > reqW) {
            val halfH = rawH / 2
            val halfW = rawW / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    fun release() {
        synchronized(retrievers) {
            retrievers.values.forEach { runCatching { it.release() } }
            retrievers.clear()
        }
        imageCache.evictAll()
        frameCache.evictAll()
    }
}
