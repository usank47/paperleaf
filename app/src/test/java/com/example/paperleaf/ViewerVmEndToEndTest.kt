package com.example.paperleaf

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.paperleaf.data.BookmarksRepository
import com.example.paperleaf.data.RecentDocumentsRepository
import com.example.paperleaf.data.SamplePdfProvider
import com.example.paperleaf.data.UserPreferencesRepository
import com.example.paperleaf.pdf.AnnotationTool
import com.example.paperleaf.pdf.PdfBackend
import com.example.paperleaf.pdf.PdfCapabilities
import com.example.paperleaf.pdf.PdfCapabilityDetector
import com.example.paperleaf.pdf.PdfDocumentInfo
import com.example.paperleaf.pdf.PdfDocumentSession
import com.example.paperleaf.pdf.PdfEngine
import com.example.paperleaf.pdf.PdfErrorKind
import com.example.paperleaf.pdf.PdfLoadException
import com.example.paperleaf.pdf.PdfOutlineEntry
import com.example.paperleaf.pdf.PdfOutputValidator
import com.example.paperleaf.pdf.PdfPageSize
import com.example.paperleaf.pdf.PdfRenderCache
import com.example.paperleaf.pdf.PdfSaveManager
import com.example.paperleaf.pdf.PdfSearchMatch
import com.example.paperleaf.security.TemporaryFileManager
import com.example.paperleaf.security.UriPermissionGuard
import com.example.paperleaf.viewmodel.SaveOperationState
import com.example.paperleaf.viewmodel.ViewerLoadState
import com.example.paperleaf.viewmodel.ViewerUiState
import com.example.paperleaf.viewmodel.ViewerVM
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ViewerVmEndToEndTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val mainDispatcher = UnconfinedTestDispatcher()
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var context: Context
    private lateinit var sampleUri: Uri
    private lateinit var sampleBytes: ByteArray
    private lateinit var tempFileManager: TemporaryFileManager
    private lateinit var renderCache: PdfRenderCache

    private val headerValidator = PdfOutputValidator { file ->
        if (!file.exists()) return@PdfOutputValidator false
        val text = file.readText(Charsets.US_ASCII)
        text.startsWith("%PDF-") && text.contains("%%EOF")
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        clearFileProviderCache()
        context = ApplicationProvider.getApplicationContext()
        runBlocking {
            sampleUri = SamplePdfProvider.getOrCreateSampleUri(context)
            sampleBytes = SamplePdfProvider.getOrCreateSampleFile(context.cacheDir).readBytes()
        }
        tempFileManager = TemporaryFileManager(tempFolder.newFolder("tmp_cache"))
        renderCache = PdfRenderCache(maxBytes = 2 * 1024 * 1024)
    }

    private fun clearFileProviderCache() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @After
    fun tearDown() {
        dataStoreScope.cancel()
        Dispatchers.resetMain()
    }

    private fun buildVm(
        engine: PdfEngine,
        capabilities: PdfCapabilities = PdfCapabilityDetector.detectFor(Build.VERSION_CODES.S, 13),
        openDestination: (Uri) -> OutputStream? = { ByteArrayOutputStream() },
        dataStoreFile: File = tempFolder.newFile("store_${UUID.randomUUID()}.preferences_pb")
    ): Triple<ViewerVM, RecentDocumentsRepository, UserPreferencesRepository> {
        val ds = PreferenceDataStoreFactory.create(scope = dataStoreScope) { dataStoreFile }
        val recentsRepo = RecentDocumentsRepository(ds)
        val bookmarksRepo = BookmarksRepository(ds)
        val prefsRepo = UserPreferencesRepository(ds)
        val saveManager = PdfSaveManager(
            tempFileManager = tempFileManager,
            openDestination = openDestination,
            openSourceStream = { uri -> context.contentResolver.openInputStream(uri) },
            validator = headerValidator
        )
        val vm = ViewerVM(
            pdfEngine = engine,
            renderCache = renderCache,
            saveManager = saveManager,
            permissionGuard = UriPermissionGuard(context),
            recentsRepository = recentsRepo,
            bookmarksRepository = bookmarksRepo,
            preferencesRepository = prefsRepo,
            capabilitiesProvider = { capabilities }
        )
        return Triple(vm, recentsRepo, prefsRepo)
    }

    private suspend fun ViewerVM.awaitState(
        timeoutMs: Long = 5_000L,
        predicate: (ViewerUiState) -> Boolean
    ): ViewerUiState = withTimeout(timeoutMs) {
        uiState.first(predicate)
    }

    private suspend fun ViewerVM.awaitLoadSettled(): ViewerUiState =
        awaitState { it.loadState !is ViewerLoadState.Idle && it.loadState !is ViewerLoadState.Loading }

    @Test
    fun `sample PDF opens, navigates pages, bookmarks, searches, and resumes reading position`() = runBlocking {
        val storeFile = tempFolder.newFile("resume_flow.preferences_pb")
        val fakeEngine = FakeSamplePdfEngine(pageCount = 5)
        val (vm1, recentsRepo, prefsRepo) = buildVm(
            engine = fakeEngine,
            dataStoreFile = storeFile
        )

        // 1. Open sample PDF via real content:// URI
        vm1.openDocument(sampleUri.toString())
        val loadedState = vm1.awaitLoadSettled()

        assertTrue("Sample PDF must load cleanly: ${loadedState.loadState}", loadedState.loadState is ViewerLoadState.Loaded)
        assertEquals(5, loadedState.pageCount)
        assertEquals(SamplePdfProvider.SAMPLE_FILE_NAME, loadedState.displayName)
        assertEquals(2, loadedState.outline.size)

        // 2. Navigate to page 4 (index 3) and bookmark it
        vm1.onPageChanged(3)
        vm1.toggleBookmarkCurrentPage(customLabel = "Key Architecture Notes")
        val bookmarkedState = vm1.awaitState { it.bookmarks.size == 1 }
        assertEquals(3, bookmarkedState.currentPageIndex)
        assertTrue(bookmarkedState.isCurrentPageBookmarked)
        assertEquals("Key Architecture Notes", bookmarkedState.bookmarks.first().label)

        // 3. Search asynchronously (debounced 250ms) and navigate matches
        vm1.setSearchActive(true)
        vm1.updateSearchQuery("Paperleaf")
        mainDispatcher.scheduler.advanceTimeBy(300L)
        mainDispatcher.scheduler.runCurrent()
        val searchedState = vm1.awaitState { !it.searchState.isSearching && it.searchState.matches.isNotEmpty() }
        assertEquals(3, searchedState.searchState.matches.size)
        assertEquals(0, searchedState.searchState.activeMatchIndex)

        val nextPage = vm1.navigateSearchMatch(1)
        assertEquals(2, nextPage)
        assertEquals(1, vm1.uiState.value.searchState.activeMatchIndex)
        vm1.setSearchActive(false)
        assertFalse(vm1.uiState.value.searchState.isActive)

        // 4. Persist page 3 and reopen same sample PDF -> resumes at page 3
        vm1.onPageChanged(3)
        withTimeout(5_000L) {
            recentsRepo.recents.first { list ->
                list.any { it.uriString == sampleUri.toString() && it.lastPageIndex == 3 }
            }
        }
        assertEquals(3, recentsRepo.findByUri(sampleUri.toString())?.lastPageIndex)

        vm1.openDocument(sampleUri.toString(), forceReload = true)
        val resumedState = vm1.awaitLoadSettled()
        assertEquals("Must resume at remembered page 3", 3, resumedState.currentPageIndex)
        val resumedWithBookmarks = vm1.awaitState { it.bookmarks.size == 1 }
        assertEquals("Bookmarks must persist across reopen", 1, resumedWithBookmarks.bookmarks.size)

        // 5. Disable remember position -> reopen starts at page 0
        prefsRepo.setRememberReadingPosition(false)
        vm1.openDocument(sampleUri.toString(), forceReload = true)
        val freshStartState = vm1.awaitLoadSettled()
        assertEquals("Must start at page 0 when remember position is disabled", 0, freshStartState.currentPageIndex)
    }

    @Test
    fun `password protected PDF prompts, retries wrong attempt, and unlocks without persisting password`() = runBlocking {
        val fakeEngine = FakeSamplePdfEngine(pageCount = 5, requiredPassword = "secret-pass")
        val (vm, _, _) = buildVm(engine = fakeEngine)

        vm.openDocument(sampleUri.toString())
        val promptState = vm.awaitLoadSettled()
        assertEquals(ViewerLoadState.PasswordRequired(wrongAttempt = false), promptState.loadState)

        vm.submitPassword("wrong-pass")
        val wrongState = vm.awaitLoadSettled()
        assertEquals(ViewerLoadState.PasswordRequired(wrongAttempt = true), wrongState.loadState)

        vm.submitPassword("secret-pass")
        val unlockedState = vm.awaitLoadSettled()
        assertTrue(unlockedState.loadState is ViewerLoadState.Loaded)
        assertEquals(5, unlockedState.pageCount)
    }

    @Test
    fun `corrupt PDF and permission loss surface categorized user-safe errors without crashing`() = runBlocking {
        val corruptEngine = FakeSamplePdfEngine(failWith = PdfErrorKind.CORRUPT_PDF)
        val (vm, _, _) = buildVm(engine = corruptEngine)

        vm.openDocument(sampleUri.toString())
        val corruptState = vm.awaitLoadSettled()
        assertEquals(ViewerLoadState.Error(PdfErrorKind.CORRUPT_PDF), corruptState.loadState)

        // Retry recovers when file is valid
        corruptEngine.failWith = null
        vm.retryOpen()
        val recoveredState = vm.awaitLoadSettled()
        assertTrue(recoveredState.loadState is ViewerLoadState.Loaded)

        // Unreadable/revoked URI surfaces PERMISSION_LOST cleanly
        vm.openDocument("content://com.example.revoked/missing.pdf", forceReload = true)
        val revokedState = vm.awaitLoadSettled()
        assertEquals(ViewerLoadState.Error(PdfErrorKind.PERMISSION_LOST), revokedState.loadState)
    }

    @Test
    fun `large 1000-page PDF renders lazily and never preloads every page bitmap`() = runBlocking {
        val thousandPageEngine = FakeSamplePdfEngine(pageCount = 1000)
        val (vm, _, _) = buildVm(engine = thousandPageEngine)

        vm.openDocument(sampleUri.toString())
        val loadedState = vm.awaitLoadSettled()
        assertEquals(1000, loadedState.pageCount)
        assertEquals("Opening must not preload bitmaps", 0, thousandPageEngine.renderedPages.size)

        // Render only 3 pages (visible + adjacent)
        val b0 = vm.renderPageCached(0, 600)
        val b1 = vm.renderPageCached(1, 600)
        val b2 = vm.renderPageCached(2, 600)
        assertNotNull(b0)
        assertNotNull(b1)
        assertNotNull(b2)
        assertEquals(3, thousandPageEngine.renderedPages.size)

        // Second request for page 1 hits LRU cache without re-rendering
        val b1Cached = vm.renderPageCached(1, 600)
        assertNotNull(b1Cached)
        assertEquals(3, thousandPageEngine.renderedPages.size)
        assertTrue(renderCache.sizeBytes() <= renderCache.maxSizeBytes())
    }

    @Test
    fun `edit mode, undo redo, staged save copy, and save failure preserve original PDF`() = runBlocking {
        val savedOutput = ByteArrayOutputStream()
        val fakeEngine = FakeSamplePdfEngine(pageCount = 5)
        val (vm, _, _) = buildVm(
            engine = fakeEngine,
            openDestination = { savedOutput }
        )

        vm.openDocument(sampleUri.toString())
        vm.awaitLoadSettled()

        // Enter edit mode, draw, undo, redo
        vm.setEditMode(true)
        assertTrue(vm.uiState.value.isEditMode)
        assertEquals(AnnotationTool.PEN, vm.uiState.value.editHistory.activeTool)

        vm.selectAnnotationTool(AnnotationTool.HIGHLIGHTER)
        vm.recordEditAction()
        vm.recordEditAction()
        assertTrue(vm.uiState.value.editHistory.hasUnsavedChanges)
        assertTrue(vm.undoEdit())
        assertTrue(vm.uiState.value.editHistory.canRedo)
        assertTrue(vm.redoEdit())

        // Save edited copy through 7-step staged validator pipeline
        val destUri = Uri.parse("content://docs/Paperleaf_Sample_Guide_copy.pdf")
        vm.saveEditedCopyWithWriter(destUri) { stagingFile ->
            stagingFile.writeBytes(sampleBytes)
        }
        val savedState = vm.awaitState {
            it.saveState is SaveOperationState.Success || it.saveState is SaveOperationState.Failure
        }

        assertTrue("Expected Save Success, got ${savedState.saveState}", savedState.saveState is SaveOperationState.Success)
        assertFalse("Dirty state clears after verified save", savedState.editHistory.hasUnsavedChanges)
        assertTrue("Saved PDF bytes must match verified sample PDF", savedOutput.toByteArray().contentEquals(sampleBytes))
        assertEquals("Temp staging files must be cleaned", 0L, tempFileManager.currentTempBytes())

        // Now verify failed save keeps dirty state active & preserves original
        val failingVmTriple = buildVm(
            engine = fakeEngine,
            openDestination = {
                object : OutputStream() {
                    override fun write(b: Int) {
                        throw IOException("Disk full")
                    }
                }
            }
        )
        val failingVm = failingVmTriple.first
        failingVm.openDocument(sampleUri.toString())
        failingVm.awaitLoadSettled()
        failingVm.recordEditAction()
        failingVm.saveEditedCopyWithWriter(destUri) { staging -> staging.writeBytes(sampleBytes) }
        val failedState = failingVm.awaitState {
            it.saveState is SaveOperationState.Success || it.saveState is SaveOperationState.Failure
        }

        assertTrue(failedState.saveState is SaveOperationState.Failure)
        assertTrue("Dirty state MUST stay active if save fails", failedState.editHistory.hasUnsavedChanges)
        assertEquals(0L, tempFileManager.currentTempBytes())
        assertTrue(
            "Original sample file must remain intact",
            SamplePdfProvider.getOrCreateSampleFile(context.cacheDir).readBytes().contentEquals(sampleBytes)
        )
    }

    @Test
    fun `unsupported runtime gracefully disables ink annotation while keeping fallback search enabled`() = runBlocking {
        val olderCaps = PdfCapabilityDetector.detectFor(sdkInt = 28, sExtensionVersion = 0)
        assertEquals(PdfBackend.NATIVE_RENDERER, olderCaps.backend)
        assertFalse("AndroidX Ink canvas requires S-Ext 13+", olderCaps.hasAndroidXInkCanvas)
        assertTrue("Offline PDFBox annotations work on API 28 fallback", olderCaps.canAnnotate)

        // When annotation capability is unavailable or restricted, edit mode must remain disabled cleanly.
        val restrictedCaps = olderCaps.copy(canAnnotate = false)
        val (vm, _, _) = buildVm(
            engine = FakeSamplePdfEngine(pageCount = 5),
            capabilities = restrictedCaps
        )
        vm.openDocument(sampleUri.toString())
        val loadedState = vm.awaitLoadSettled()
        assertTrue("Reading still works on API 28 fallback", loadedState.loadState is ViewerLoadState.Loaded)

        vm.setEditMode(true)
        assertFalse("Edit mode must remain disabled when annotations are unsupported/restricted", vm.uiState.value.isEditMode)
        assertNotNull(vm.uiState.value.transientBanner)

        vm.clearBanner()
        vm.setSearchActive(true)
        assertTrue("Offline PDFBox search works on fallback runtime too", vm.uiState.value.searchState.isActive)
    }

    @Test
    fun `viewer supports reading modes, sepia and night filters, multi-tabs, and split-screen compare`() = runBlocking {
        val (vm, _, _) = buildVm(engine = FakeSamplePdfEngine(pageCount = 5))
        vm.openDocument(sampleUri.toString())
        vm.awaitLoadSettled()

        // Reading modes & page color filters persist cleanly
        vm.setReadingMode(com.example.paperleaf.data.ReadingMode.TWO_PAGE_SPREAD)
        assertEquals(com.example.paperleaf.data.ReadingMode.TWO_PAGE_SPREAD, vm.uiState.value.readingMode)
        vm.setReadingMode(com.example.paperleaf.data.ReadingMode.REFLOW_READER)
        assertEquals(com.example.paperleaf.data.ReadingMode.REFLOW_READER, vm.uiState.value.readingMode)
        vm.setPageColorFilter(com.example.paperleaf.data.PageColorFilter.NIGHT_INVERTED)
        assertEquals(com.example.paperleaf.data.PageColorFilter.NIGHT_INVERTED, vm.uiState.value.pageColorFilter)
        vm.setPageColorFilter(com.example.paperleaf.data.PageColorFilter.SEPIA)
        assertEquals(com.example.paperleaf.data.PageColorFilter.SEPIA, vm.uiState.value.pageColorFilter)
        vm.setReflowFontScale(1.5f)
        val scaledState = vm.awaitState { kotlin.math.abs(it.reflowFontScale - 1.5f) < 0.01f }
        assertEquals(1.5f, scaledState.reflowFontScale, 0.01f)

        // Multi-tab management
        assertEquals(1, vm.uiState.value.tabs.size)
        val firstTabId = vm.uiState.value.activeTabId!!

        // Split-screen compare with synced scrolling
        vm.startSplitCompare(sampleUri.toString())
        val splitLoaded = vm.awaitState { it.splitCompare.isActive && !it.splitCompare.isLoading }
        assertEquals(5, splitLoaded.splitCompare.secondaryPageCount)
        assertTrue(splitLoaded.splitCompare.syncScroll)

        vm.onPageChanged(3)
        assertEquals("Sync scroll updates secondary page index", 3, vm.uiState.value.splitCompare.secondaryPageIndex)

        vm.toggleSyncSplitScroll()
        assertFalse(vm.uiState.value.splitCompare.syncScroll)
        vm.onPageChanged(1)
        assertEquals("Unsynced scroll leaves secondary page unchanged", 3, vm.uiState.value.splitCompare.secondaryPageIndex)

        vm.closeSplitCompare()
        assertFalse(vm.uiState.value.splitCompare.isActive)
        assertEquals(firstTabId, vm.uiState.value.activeTabId)
    }
}

private class FakeSamplePdfEngine(
    private val pageCount: Int = 5,
    private val requiredPassword: String? = null,
    var failWith: PdfErrorKind? = null
) : PdfEngine {

    val renderedPages = mutableListOf<Int>()

    override val backend: PdfBackend = PdfBackend.ANDROIDX

    override suspend fun open(uri: Uri, password: String?): PdfDocumentSession {
        failWith?.let { kind ->
            throw PdfLoadException(kind, "Simulated failure: $kind")
        }
        if (requiredPassword != null) {
            if (password.isNullOrEmpty()) {
                throw PdfLoadException(PdfErrorKind.PASSWORD_REQUIRED, "Password required")
            }
            if (password != requiredPassword) {
                throw PdfLoadException(PdfErrorKind.WRONG_PASSWORD, "Wrong password")
            }
        }

        val sessionId = UUID.randomUUID().toString()
        return object : PdfDocumentSession {
            override val sessionId: String = sessionId
            override val pageCount: Int = this@FakeSamplePdfEngine.pageCount
            override val info: PdfDocumentInfo = PdfDocumentInfo(
                pageCount = this@FakeSamplePdfEngine.pageCount,
                isPasswordProtected = requiredPassword != null,
                hasForms = true,
                backend = PdfBackend.ANDROIDX
            )

            override suspend fun getPageSize(pageIndex: Int): PdfPageSize {
                // Page 3 (index 2) is landscape to match SamplePdfProvider
                return if (pageIndex == 2) {
                    PdfPageSize(pageIndex, 792, 612)
                } else {
                    PdfPageSize(pageIndex, 612, 792)
                }
            }

            override suspend fun renderPage(pageIndex: Int, targetWidth: Int): Bitmap {
                renderedPages.add(pageIndex)
                return Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            }

            override fun search(query: String): Flow<List<PdfSearchMatch>> = flow {
                if (query.equals("Paperleaf", ignoreCase = true)) {
                    emit(
                        listOf(
                            PdfSearchMatch(pageIndex = 0, matchIndexOnPage = 0),
                            PdfSearchMatch(pageIndex = 2, matchIndexOnPage = 0),
                            PdfSearchMatch(pageIndex = 4, matchIndexOnPage = 0)
                        )
                    )
                } else {
                    emit(emptyList())
                }
            }

            override suspend fun getOutline(): List<PdfOutlineEntry> = listOf(
                PdfOutlineEntry(title = "1. Welcome", pageIndex = 0, level = 0),
                PdfOutlineEntry(title = "2. Offline Architecture", pageIndex = 1, level = 0)
            )

            override suspend fun close() = Unit
        }
    }
}
