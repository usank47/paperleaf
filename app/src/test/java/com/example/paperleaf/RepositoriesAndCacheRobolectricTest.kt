package com.example.paperleaf

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.paperleaf.data.BookmarksRepository
import com.example.paperleaf.data.RecentDocumentsRepository
import com.example.paperleaf.pdf.PdfRenderCache
import com.example.paperleaf.security.UriPermissionGuard
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RepositoriesAndCacheRobolectricTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `recent documents repository records, updates position, and prunes revoked entries`() = runTest {
        val storeFile = tempFolder.newFile("recents_test.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) { storeFile }
        val repo = RecentDocumentsRepository(dataStore)

        repo.recordOpen(
            uriString = "content://docs/a.pdf",
            displayName = "Report A.pdf",
            sizeBytes = 1024L,
            pageCount = 12,
            hasPersistedGrant = true,
            nowEpochMs = 1000L
        )
        repo.recordOpen(
            uriString = "content://docs/b.pdf",
            displayName = "Report B.pdf",
            sizeBytes = 2048L,
            pageCount = 50,
            hasPersistedGrant = true,
            nowEpochMs = 2000L
        )
        repo.updateReadingPosition("content://docs/a.pdf", pageIndex = 7, pageCount = 12)

        val initial = repo.recents.first()
        assertEquals(2, initial.size)
        assertEquals("Report B.pdf", initial[0].displayName)
        assertEquals(7, initial[1].lastPageIndex)

        val pruned = repo.pruneInaccessible { it.uriString != "content://docs/b.pdf" }
        assertEquals(1, pruned)

        val remaining = repo.recents.first()
        assertEquals(1, remaining.size)
        assertEquals("Report A.pdf", remaining[0].displayName)
    }

    @Test
    fun `bookmarks repository derives privacy-safe document key and isolates per document`() = runTest {
        val keyWithQuery = BookmarksRepository.computeDocumentKey(
            uriString = "content://provider/doc/42?token=secret_query_param",
            displayName = "Contract.pdf",
            sizeBytes = 50_000L
        )
        val keyWithoutQuery = BookmarksRepository.computeDocumentKey(
            uriString = "content://provider/doc/42",
            displayName = "Contract.pdf",
            sizeBytes = 50_000L
        )
        assertEquals("Query parameters must be stripped from document key", keyWithoutQuery, keyWithQuery)

        val storeFile = tempFolder.newFile("bookmarks_test.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) { storeFile }
        val repo = BookmarksRepository(dataStore)

        repo.addOrUpdateBookmark(keyWithoutQuery, pageIndex = 4, label = "Key clause")
        repo.addOrUpdateBookmark(keyWithoutQuery, pageIndex = 1, label = "Intro")
        repo.addOrUpdateBookmark("other_doc_key", pageIndex = 0, label = "Other")

        val docBookmarks = repo.bookmarksForDocument(keyWithoutQuery).first()
        assertEquals(2, docBookmarks.size)
        assertEquals(1, docBookmarks[0].pageIndex)
        assertEquals(4, docBookmarks[1].pageIndex)

        repo.removeBookmarkAtPage(keyWithoutQuery, 4)
        assertEquals(1, repo.bookmarksForDocument(keyWithoutQuery).first().size)
    }

    @Test
    fun `render cache enforces bounded byte limit and trims without recycling bitmaps`() {
        val bmp1 = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888) // ~40,000 bytes
        val bmp2 = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val bmp3 = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)

        val budget = bmp1.allocationByteCount * 2 + 1024
        val cache = PdfRenderCache(maxBytes = budget)

        val k1 = PdfRenderCache.CacheKey("s1", 0, 400)
        val k2 = PdfRenderCache.CacheKey("s1", 1, 400)
        val k3 = PdfRenderCache.CacheKey("s1", 2, 400)

        cache.put(k1, bmp1)
        cache.put(k2, bmp2)
        assertNotNull(cache.get(k1))

        // Inserting k3 evicts LRU entry (k2) while keeping bitmap unrecycled for safe UI draws.
        cache.put(k3, bmp3)
        assertNull(cache.get(k2))
        assertFalse("Evicted bitmap must NOT be forcibly recycled", bmp2.isRecycled)

        cache.trimMemory()
        assertTrue(cache.sizeBytes() <= cache.maxSizeBytes() / 2)
    }

    @Test
    fun `uri permission guard handles non-persisted URIs cleanly without crashing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val guard = UriPermissionGuard(context)
        val fakeUri = Uri.parse("content://com.example.nonexistent/test.pdf")

        assertFalse(guard.hasPersistedAccess(fakeUri))
        assertFalse(guard.isAccessibleNow(fakeUri))
        guard.releaseAccess(fakeUri) // Must not throw
    }
}
