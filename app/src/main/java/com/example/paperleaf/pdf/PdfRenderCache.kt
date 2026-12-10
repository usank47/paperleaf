package com.example.paperleaf.pdf

import android.graphics.Bitmap
import android.util.LruCache

/**
 * Bounded LRU bitmap cache for rendered PDF pages and lazy thumbnails.
 *
 * Initial budget defaults to 24 MB. Evicted bitmaps are intentionally NOT forcibly recycled
 * because Jetpack Compose draw passes may still hold a transient reference to an evicted frame.
 */
class PdfRenderCache(
    maxBytes: Int = DEFAULT_MAX_BYTES
) {
    data class CacheKey(
        val sessionId: String,
        val pageIndex: Int,
        val width: Int
    )

    private val cache = object : LruCache<CacheKey, Bitmap>(maxBytes.coerceAtLeast(1024)) {
        override fun sizeOf(key: CacheKey, value: Bitmap): Int {
            return value.allocationByteCount.coerceAtLeast(1)
        }
    }

    fun get(key: CacheKey): Bitmap? = cache.get(key)

    fun contains(key: CacheKey): Boolean {
        val bmp = cache.get(key)
        return bmp != null && !bmp.isRecycled
    }

    fun put(key: CacheKey, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            cache.put(key, bitmap)
        }
    }

    fun evictSession(sessionId: String) {
        val snapshot = cache.snapshot()
        for (key in snapshot.keys) {
            if (key.sessionId == sessionId) {
                cache.remove(key)
            }
        }
    }

    fun sizeBytes(): Int = cache.size()

    fun maxSizeBytes(): Int = cache.maxSize()

    fun trimMemory() {
        cache.trimToSize(cache.maxSize() / 2)
    }

    fun clear() {
        cache.evictAll()
    }

    companion object {
        const val DEFAULT_MAX_BYTES = 24 * 1024 * 1024
        private const val MAX_DYNAMIC_BYTES = 48 * 1024 * 1024

        /**
         * Scales the page bitmap LRU cache up to 48 MB on devices with ample heap so back-and-forth
         * scrolling and adjacent page prefetching stay warm without OOM risk.
         */
        fun recommendedMaxBytes(): Int {
            val heapFraction = (Runtime.getRuntime().maxMemory() / 6L)
                .coerceIn(DEFAULT_MAX_BYTES.toLong(), MAX_DYNAMIC_BYTES.toLong())
            return heapFraction.toInt()
        }
    }
}
