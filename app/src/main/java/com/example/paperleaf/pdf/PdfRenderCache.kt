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

    fun put(key: CacheKey, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            cache.put(key, bitmap)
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
    }
}
