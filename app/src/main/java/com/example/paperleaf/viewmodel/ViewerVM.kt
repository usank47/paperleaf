package com.example.paperleaf.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.paperleaf.AppContainer
import com.example.paperleaf.data.BookmarksRepository
import com.example.paperleaf.data.PageColorFilter
import com.example.paperleaf.data.PageFitMode
import com.example.paperleaf.data.ReadingMode
import com.example.paperleaf.data.RecentDocumentsRepository
import com.example.paperleaf.data.UserBookmark
import com.example.paperleaf.data.UserPreferences
import com.example.paperleaf.data.UserPreferencesRepository
import com.example.paperleaf.pdf.AnnotationTool
import com.example.paperleaf.pdf.EditHistoryManager
import com.example.paperleaf.pdf.EditHistoryState
import com.example.paperleaf.pdf.PdfBackend
import com.example.paperleaf.pdf.PdfBoxTextExtractor
import com.example.paperleaf.pdf.PdfCapabilities
import com.example.paperleaf.pdf.PdfCapabilityDetector
import com.example.paperleaf.pdf.PdfDocumentInfo
import com.example.paperleaf.pdf.PdfDocumentSession
import com.example.paperleaf.pdf.PdfEngine
import com.example.paperleaf.pdf.PdfErrorKind
import com.example.paperleaf.pdf.PdfLoadException
import com.example.paperleaf.pdf.PdfOutlineEntry
import com.example.paperleaf.pdf.PdfPageSize
import com.example.paperleaf.pdf.PdfRenderCache
import com.example.paperleaf.pdf.PdfSaveManager
import com.example.paperleaf.pdf.PdfSaveResult
import com.example.paperleaf.pdf.PdfSearchMatch
import com.example.paperleaf.pdf.ReadAloudController
import com.example.paperleaf.pdf.ReadAloudState
import com.example.paperleaf.security.UriPermissionGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed class ViewerLoadState {
    data object Idle : ViewerLoadState()
    data object Loading : ViewerLoadState()
    data class PasswordRequired(val wrongAttempt: Boolean = false) : ViewerLoadState()
    data class Loaded(val info: PdfDocumentInfo) : ViewerLoadState()
    data class Error(val kind: PdfErrorKind) : ViewerLoadState()
}

data class SearchUiState(
    val isActive: Boolean = false,
    val query: String = "",
    val isSearching: Boolean = false,
    val matches: List<PdfSearchMatch> = emptyList(),
    val activeMatchIndex: Int = -1
)

sealed class SaveOperationState {
    data object Idle : SaveOperationState()
    data object Saving : SaveOperationState()
    data class Success(val destinationUri: Uri, val bytesWritten: Long) : SaveOperationState()
    data class Failure(val kind: PdfErrorKind) : SaveOperationState()
}

data class ViewerTab(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val displayName: String,
    val lastPageIndex: Int = 0
)

data class SplitCompareState(
    val isActive: Boolean = false,
    val secondaryUriString: String = "",
    val secondaryDisplayName: String = "",
    val secondaryPageCount: Int = 0,
    val secondaryPageIndex: Int = 0,
    val syncScroll: Boolean = true,
    val isLoading: Boolean = false
)

data class ViewerUiState(
    val uriString: String = "",
    val displayName: String = "",
    val fileSizeBytes: Long? = null,
    val documentKey: String = "",
    val capabilities: PdfCapabilities = PdfCapabilityDetector.detect(),
    val loadState: ViewerLoadState = ViewerLoadState.Idle,
    val currentPageIndex: Int = 0,
    val pageCount: Int = 0,
    val chromeVisible: Boolean = true,
    val pageFitMode: PageFitMode = PageFitMode.FIT_WIDTH,
    val readingMode: ReadingMode = ReadingMode.CONTINUOUS_VERTICAL,
    val pageColorFilter: PageColorFilter = PageColorFilter.ORIGINAL,
    val reflowFontScale: Float = 1.0f,
    val keepScreenAwake: Boolean = false,
    val searchState: SearchUiState = SearchUiState(),
    val bookmarks: List<UserBookmark> = emptyList(),
    val outline: List<PdfOutlineEntry> = emptyList(),
    val isEditMode: Boolean = false,
    val editHistory: EditHistoryState = EditHistoryState(),
    val saveState: SaveOperationState = SaveOperationState.Idle,
    val readAloudState: ReadAloudState = ReadAloudState(),
    val tabs: List<ViewerTab> = emptyList(),
    val activeTabId: String? = null,
    val splitCompare: SplitCompareState = SplitCompareState(),
    val transientBanner: String? = null
) {
    val isCurrentPageBookmarked: Boolean
        get() = bookmarks.any { it.pageIndex == currentPageIndex }
}

class ViewerVM(
    private val pdfEngine: PdfEngine,
    private val renderCache: PdfRenderCache,
    private val saveManager: PdfSaveManager,
    private val permissionGuard: UriPermissionGuard,
    private val recentsRepository: RecentDocumentsRepository,
    private val bookmarksRepository: BookmarksRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val editHistoryManager: EditHistoryManager = EditHistoryManager(),
    private val capabilitiesProvider: () -> PdfCapabilities = { PdfCapabilityDetector.detect() },
    private val textExtractor: PdfBoxTextExtractor? = null,
    private val readAloudController: ReadAloudController? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ViewerUiState(capabilities = capabilitiesProvider()))
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    @Volatile
    private var activeSession: PdfDocumentSession? = null
    @Volatile
    private var secondarySession: PdfDocumentSession? = null
    @Volatile
    private var activePassword: String? = null

    private var openJob: Job? = null
    private var secondaryOpenJob: Job? = null
    private var searchJob: Job? = null
    private var bookmarksJob: Job? = null
    private var lastPersistedPage = -1

    private val extractedPageTextCache = mutableMapOf<Pair<String, Int>, String>()

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collectLatest { prefs: UserPreferences ->
                _uiState.update {
                    it.copy(
                        pageFitMode = prefs.defaultPageFit,
                        readingMode = prefs.readingMode,
                        pageColorFilter = prefs.pageColorFilter,
                        reflowFontScale = prefs.reflowFontScale,
                        keepScreenAwake = prefs.keepScreenAwake
                    )
                }
            }
        }
        viewModelScope.launch {
            editHistoryManager.state.collectLatest { editState ->
                _uiState.update { it.copy(editHistory = editState) }
            }
        }
        readAloudController?.let { tts ->
            viewModelScope.launch {
                tts.state.collectLatest { ttsState ->
                    _uiState.update { it.copy(readAloudState = ttsState) }
                }
            }
        }
    }

    fun openDocument(
        uriString: String,
        password: String? = null,
        forceReload: Boolean = false,
        openAsNewTab: Boolean = false
    ) {
        if (!forceReload && uriString == _uiState.value.uriString && activeSession != null) {
            return
        }

        readAloudController?.stop()
        openJob?.cancel()
        searchJob?.cancel()
        openJob = viewModelScope.launch {
            closeSessionInternal()
            editHistoryManager.reset()
            activePassword = password

            val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            if (uri == null) {
                _uiState.update {
                    it.copy(
                        uriString = uriString,
                        loadState = ViewerLoadState.Error(PdfErrorKind.FILE_NOT_FOUND)
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    uriString = uriString,
                    loadState = ViewerLoadState.Loading,
                    isEditMode = false,
                    searchState = SearchUiState(),
                    saveState = SaveOperationState.Idle
                )
            }

            val persistedGrant = withContext(Dispatchers.IO) {
                permissionGuard.persistReadAccess(uri) || permissionGuard.hasPersistedAccess(uri)
            }
            val metadata = permissionGuard.inspectMetadata(uri)
            if (!metadata.isReadable) {
                _uiState.update {
                    it.copy(
                        displayName = metadata.displayName,
                        fileSizeBytes = metadata.sizeBytes,
                        loadState = ViewerLoadState.Error(PdfErrorKind.PERMISSION_LOST)
                    )
                }
                return@launch
            }

            val docKey = BookmarksRepository.computeDocumentKey(
                uriString = uriString,
                displayName = metadata.displayName,
                sizeBytes = metadata.sizeBytes
            )
            observeBookmarks(docKey)

            try {
                val session = pdfEngine.open(uri = uri, password = password)
                activeSession = session

                val prefs = preferencesRepository.preferences.first()
                val previousRecent = recentsRepository.findByUri(uriString)
                val resumePage = if (prefs.rememberReadingPosition && previousRecent != null) {
                    previousRecent.lastPageIndex.coerceIn(0, (session.pageCount - 1).coerceAtLeast(0))
                } else {
                    0
                }
                lastPersistedPage = resumePage

                val outline = runCatching { session.getOutline() }.getOrDefault(emptyList())

                recentsRepository.recordOpen(
                    uriString = uriString,
                    displayName = metadata.displayName,
                    sizeBytes = metadata.sizeBytes,
                    pageCount = session.pageCount,
                    hasPersistedGrant = persistedGrant
                )

                _uiState.update { current ->
                    val existingTab = current.tabs.firstOrNull { it.uriString == uriString }
                    val updatedTabs: List<ViewerTab>
                    val nextActiveTabId: String
                    if (existingTab != null && !openAsNewTab) {
                        updatedTabs = current.tabs.map { tab ->
                            if (tab.id == existingTab.id) {
                                tab.copy(displayName = metadata.displayName, lastPageIndex = resumePage)
                            } else tab
                        }
                        nextActiveTabId = existingTab.id
                    } else if (existingTab != null) {
                        updatedTabs = current.tabs
                        nextActiveTabId = existingTab.id
                    } else {
                        val created = ViewerTab(
                            uriString = uriString,
                            displayName = metadata.displayName,
                            lastPageIndex = resumePage
                        )
                        updatedTabs = (current.tabs + created).takeLast(MAX_TABS)
                        nextActiveTabId = created.id
                    }

                    current.copy(
                        uriString = uriString,
                        displayName = metadata.displayName,
                        fileSizeBytes = metadata.sizeBytes,
                        documentKey = docKey,
                        pageCount = session.pageCount,
                        currentPageIndex = resumePage,
                        outline = outline,
                        tabs = updatedTabs,
                        activeTabId = nextActiveTabId,
                        loadState = ViewerLoadState.Loaded(session.info)
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: PdfLoadException) {
                val nextState = when (e.kind) {
                    PdfErrorKind.PASSWORD_REQUIRED -> ViewerLoadState.PasswordRequired(wrongAttempt = false)
                    PdfErrorKind.WRONG_PASSWORD -> ViewerLoadState.PasswordRequired(wrongAttempt = true)
                    else -> ViewerLoadState.Error(e.kind)
                }
                _uiState.update {
                    it.copy(
                        displayName = metadata.displayName,
                        fileSizeBytes = metadata.sizeBytes,
                        documentKey = docKey,
                        loadState = nextState
                    )
                }
            } catch (_: Throwable) {
                _uiState.update {
                    it.copy(
                        displayName = metadata.displayName,
                        fileSizeBytes = metadata.sizeBytes,
                        documentKey = docKey,
                        loadState = ViewerLoadState.Error(PdfErrorKind.CORRUPT_PDF)
                    )
                }
            }
        }
    }

    fun switchTab(tabId: String) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        if (tab.id == _uiState.value.activeTabId && tab.uriString == _uiState.value.uriString) return
        openDocument(uriString = tab.uriString, forceReload = true)
    }

    fun closeTab(tabId: String) {
        val current = _uiState.value
        val remaining = current.tabs.filterNot { it.id == tabId }
        if (remaining.isEmpty()) {
            _uiState.update { it.copy(tabs = emptyList(), activeTabId = null) }
            return
        }
        val wasActive = current.activeTabId == tabId
        _uiState.update { it.copy(tabs = remaining) }
        if (wasActive) {
            val next = remaining.last()
            openDocument(uriString = next.uriString, forceReload = true)
        }
    }

    fun startSplitCompare(secondaryUriString: String) {
        secondaryOpenJob?.cancel()
        secondaryOpenJob = viewModelScope.launch {
            closeSecondarySessionInternal()
            val uri = runCatching { Uri.parse(secondaryUriString) }.getOrNull() ?: return@launch
            _uiState.update {
                it.copy(
                    splitCompare = it.splitCompare.copy(
                        isActive = true,
                        secondaryUriString = secondaryUriString,
                        isLoading = true
                    )
                )
            }
            val meta = permissionGuard.inspectMetadata(uri)
            try {
                val session = pdfEngine.open(uri = uri, password = null)
                secondarySession = session
                _uiState.update {
                    it.copy(
                        splitCompare = it.splitCompare.copy(
                            isActive = true,
                            secondaryUriString = secondaryUriString,
                            secondaryDisplayName = meta.displayName,
                            secondaryPageCount = session.pageCount,
                            secondaryPageIndex = 0,
                            isLoading = false
                        )
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Throwable) {
                _uiState.update {
                    it.copy(
                        splitCompare = SplitCompareState(),
                        transientBanner = "Unable to open second PDF for split comparison."
                    )
                }
            }
        }
    }

    fun closeSplitCompare() {
        secondaryOpenJob?.cancel()
        viewModelScope.launch { closeSecondarySessionInternal() }
        _uiState.update { it.copy(splitCompare = SplitCompareState()) }
    }

    fun toggleSyncSplitScroll() {
        _uiState.update {
            it.copy(splitCompare = it.splitCompare.copy(syncScroll = !it.splitCompare.syncScroll))
        }
    }

    fun onSecondaryPageChanged(pageIndex: Int) {
        val maxPage = (_uiState.value.splitCompare.secondaryPageCount - 1).coerceAtLeast(0)
        _uiState.update {
            it.copy(splitCompare = it.splitCompare.copy(secondaryPageIndex = pageIndex.coerceIn(0, maxPage)))
        }
    }

    suspend fun getSecondaryPageSize(pageIndex: Int): PdfPageSize? {
        val session = secondarySession ?: return null
        if (pageIndex !in 0 until session.pageCount) return null
        return runCatching { session.getPageSize(pageIndex) }.getOrNull()
    }

    suspend fun renderSecondaryPageCached(pageIndex: Int, targetWidthPx: Int): Bitmap? {
        val session = secondarySession ?: return null
        if (pageIndex !in 0 until session.pageCount) return null
        val quantizedWidth = ((targetWidthPx.coerceIn(96, 1600) + 31) / 32) * 32
        val key = PdfRenderCache.CacheKey(session.sessionId, pageIndex, quantizedWidth)
        renderCache.get(key)?.let { if (!it.isRecycled) return it }
        return runCatching {
            val bmp = session.renderPage(pageIndex, quantizedWidth)
            renderCache.put(key, bmp)
            bmp
        }.getOrNull()
    }

    fun setReadingMode(mode: ReadingMode) {
        _uiState.update { it.copy(readingMode = mode) }
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setReadingMode(mode)
        }
    }

    fun setPageColorFilter(filter: PageColorFilter) {
        _uiState.update { it.copy(pageColorFilter = filter) }
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setPageColorFilter(filter)
        }
    }

    fun setReflowFontScale(scale: Float) {
        val clamped = scale.coerceIn(0.8f, 2.2f)
        _uiState.update { it.copy(reflowFontScale = clamped) }
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setReflowFontScale(clamped)
        }
    }

    suspend fun extractPageText(pageIndex: Int): String {
        val uriStr = _uiState.value.uriString
        if (uriStr.isBlank()) return ""
        val cacheKey = uriStr to pageIndex
        extractedPageTextCache[cacheKey]?.let { return it }
        val extractor = textExtractor ?: return ""
        val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return ""
        val extracted = runCatching {
            extractor.extractPageText(uri, pageIndex, activePassword)
        }.getOrDefault("")
        extractedPageTextCache[cacheKey] = extracted
        return extracted
    }

    fun toggleReadAloudCurrentPage() {
        val controller = readAloudController ?: run {
            showBanner("Text-to-Speech is unavailable in this environment.")
            return
        }
        if (controller.state.value.isSpeaking) {
            controller.stop()
            return
        }
        speakPageIndex(_uiState.value.currentPageIndex)
    }

    private fun speakPageIndex(pageIndex: Int) {
        val controller = readAloudController ?: return
        viewModelScope.launch {
            val text = extractPageText(pageIndex)
            controller.speakPage(pageIndex, text) {
                val next = pageIndex + 1
                if (next < _uiState.value.pageCount) {
                    onPageChanged(next)
                    speakPageIndex(next)
                }
            }
        }
    }

    fun stopReadAloud() {
        readAloudController?.stop()
    }

    fun setReadAloudRate(rate: Float) {
        readAloudController?.setSpeechRate(rate)
    }

    private fun observeBookmarks(documentKey: String) {
        bookmarksJob?.cancel()
        bookmarksJob = viewModelScope.launch {
            bookmarksRepository.bookmarksForDocument(documentKey).collectLatest { list ->
                _uiState.update { it.copy(bookmarks = list) }
            }
        }
    }

    fun submitPassword(password: String) {
        val currentUri = _uiState.value.uriString
        if (currentUri.isNotBlank()) {
            openDocument(uriString = currentUri, password = password, forceReload = true)
        }
    }

    fun retryOpen() {
        val currentUri = _uiState.value.uriString
        if (currentUri.isNotBlank()) {
            openDocument(uriString = currentUri, forceReload = true)
        }
    }

    suspend fun getPageSize(pageIndex: Int): PdfPageSize? {
        val session = activeSession ?: return null
        if (pageIndex !in 0 until session.pageCount) return null
        return runCatching { session.getPageSize(pageIndex) }.getOrNull()
    }

    suspend fun renderPageCached(pageIndex: Int, targetWidthPx: Int): Bitmap? {
        val session = activeSession ?: return null
        if (pageIndex !in 0 until session.pageCount) return null

        val quantizedWidth = ((targetWidthPx.coerceIn(96, 2048) + 31) / 32) * 32
        val key = PdfRenderCache.CacheKey(
            sessionId = session.sessionId,
            pageIndex = pageIndex,
            width = quantizedWidth
        )
        renderCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        return try {
            val rendered = session.renderPage(pageIndex, quantizedWidth)
            renderCache.put(key, rendered)
            rendered
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: PdfLoadException) {
            if (e.kind == PdfErrorKind.OUT_OF_MEMORY_PREVENTED) {
                renderCache.clear()
                _uiState.update { it.copy(loadState = ViewerLoadState.Error(PdfErrorKind.OUT_OF_MEMORY_PREVENTED)) }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    fun onPageChanged(pageIndex: Int, scrollOffsetFraction: Float = 0f) {
        val total = _uiState.value.pageCount
        if (total <= 0) return
        val clamped = pageIndex.coerceIn(0, total - 1)
        _uiState.update { state ->
            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == state.activeTabId) tab.copy(lastPageIndex = clamped) else tab
            }
            val updatedSplit = if (state.splitCompare.isActive && state.splitCompare.syncScroll) {
                val maxSec = (state.splitCompare.secondaryPageCount - 1).coerceAtLeast(0)
                state.splitCompare.copy(secondaryPageIndex = clamped.coerceIn(0, maxSec))
            } else {
                state.splitCompare
            }
            state.copy(
                currentPageIndex = clamped,
                tabs = updatedTabs,
                splitCompare = updatedSplit
            )
        }

        if (clamped != lastPersistedPage) {
            lastPersistedPage = clamped
            val uri = _uiState.value.uriString
            viewModelScope.launch(Dispatchers.IO) {
                val remember = preferencesRepository.preferences.first().rememberReadingPosition
                if (remember && uri.isNotBlank()) {
                    recentsRepository.updateReadingPosition(
                        uriString = uri,
                        pageIndex = clamped,
                        pageCount = total,
                        scrollOffsetFraction = scrollOffsetFraction
                    )
                }
            }
        }
    }

    fun toggleChrome() {
        _uiState.update { it.copy(chromeVisible = !it.chromeVisible) }
    }

    fun showChrome() {
        _uiState.update { it.copy(chromeVisible = true) }
    }

    fun toggleBookmarkCurrentPage(customLabel: String? = null) {
        val state = _uiState.value
        if (state.documentKey.isBlank() || state.pageCount <= 0) return
        val page = state.currentPageIndex
        viewModelScope.launch(Dispatchers.IO) {
            if (state.isCurrentPageBookmarked && customLabel == null) {
                bookmarksRepository.removeBookmarkAtPage(state.documentKey, page)
            } else {
                bookmarksRepository.addOrUpdateBookmark(
                    documentKey = state.documentKey,
                    pageIndex = page,
                    label = customLabel ?: "Page ${page + 1}"
                )
            }
        }
    }

    fun deleteBookmark(bookmarkId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            bookmarksRepository.removeBookmark(bookmarkId)
        }
    }

    fun setSearchActive(active: Boolean) {
        if (!active) {
            searchJob?.cancel()
            _uiState.update { it.copy(searchState = SearchUiState(isActive = false)) }
        } else {
            if (!_uiState.value.capabilities.canSearch) {
                showBanner("Text search is unavailable for this document.")
                return
            }
            _uiState.update {
                it.copy(
                    chromeVisible = true,
                    searchState = it.searchState.copy(isActive = true)
                )
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update {
            it.copy(searchState = it.searchState.copy(query = query, isSearching = query.isNotBlank()))
        }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update {
                it.copy(searchState = it.searchState.copy(isSearching = false, matches = emptyList(), activeMatchIndex = -1))
            }
            return
        }

        val session = activeSession ?: return
        searchJob = viewModelScope.launch {
            delay(250L)
            try {
                session.search(query).collect { matches ->
                    _uiState.update { state ->
                        val nextIdx = when {
                            matches.isEmpty() -> -1
                            state.searchState.activeMatchIndex in matches.indices -> state.searchState.activeMatchIndex
                            else -> 0
                        }
                        state.copy(
                            searchState = state.searchState.copy(
                                matches = matches,
                                activeMatchIndex = nextIdx
                            )
                        )
                    }
                }
            } finally {
                _uiState.update {
                    it.copy(searchState = it.searchState.copy(isSearching = false))
                }
            }
        }
    }

    fun navigateSearchMatch(delta: Int): Int? {
        val matches = _uiState.value.searchState.matches
        if (matches.isEmpty()) return null
        val current = _uiState.value.searchState.activeMatchIndex.coerceAtLeast(0)
        val next = (current + delta).mod(matches.size)
        val pageIndex = matches[next].pageIndex
        _uiState.update {
            it.copy(
                currentPageIndex = pageIndex,
                searchState = it.searchState.copy(activeMatchIndex = next)
            )
        }
        return pageIndex
    }

    fun setEditMode(enabled: Boolean) {
        if (enabled && !_uiState.value.capabilities.canAnnotate) {
            showBanner("Ink annotation editing requires Android 12+ (SDK Extension 13+). Use Tools -> Edit PDF Content for offline text/image editing.")
            return
        }
        _uiState.update { it.copy(isEditMode = enabled, chromeVisible = true) }
        if (!enabled) {
            editHistoryManager.selectTool(AnnotationTool.NONE)
        } else {
            editHistoryManager.selectTool(AnnotationTool.PEN)
        }
    }

    fun selectAnnotationTool(tool: AnnotationTool) {
        editHistoryManager.selectTool(tool)
    }

    fun notifyEngineEditState(canUndo: Boolean, canRedo: Boolean, hasUnsavedChanges: Boolean) {
        editHistoryManager.syncFromEngine(canUndo, canRedo, hasUnsavedChanges)
    }

    fun recordEditAction() {
        editHistoryManager.recordEdit()
    }

    fun undoEdit(): Boolean = editHistoryManager.undo()

    fun redoEdit(): Boolean = editHistoryManager.redo()

    fun discardUnsavedEdits() {
        editHistoryManager.reset()
        _uiState.update { it.copy(isEditMode = false) }
    }

    fun saveCopyToDestination(destinationUri: Uri) {
        val sourceUri = runCatching { Uri.parse(_uiState.value.uriString) }.getOrNull() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(saveState = SaveOperationState.Saving) }
            when (val result = saveManager.saveCopyFromUri(sourceUri, destinationUri)) {
                is PdfSaveResult.Success -> {
                    editHistoryManager.markFileSaveVerified()
                    _uiState.update {
                        it.copy(
                            editHistory = editHistoryManager.state.value,
                            saveState = SaveOperationState.Success(result.destinationUri, result.bytesWritten),
                            transientBanner = "Saved copy verified and written successfully."
                        )
                    }
                }
                is PdfSaveResult.Failure -> {
                    _uiState.update {
                        it.copy(saveState = SaveOperationState.Failure(result.errorKind))
                    }
                }
            }
        }
    }

    fun saveEditedCopyWithWriter(
        destinationUri: Uri,
        writeToStaging: suspend (File) -> Unit
    ) {
        editHistoryManager.markDraftAppliedPendingSave()
        viewModelScope.launch {
            _uiState.update { it.copy(saveState = SaveOperationState.Saving) }
            when (val result = saveManager.saveWithStagedWriter(destinationUri, writeToStaging)) {
                is PdfSaveResult.Success -> {
                    editHistoryManager.markFileSaveVerified()
                    _uiState.update {
                        it.copy(
                            editHistory = editHistoryManager.state.value,
                            saveState = SaveOperationState.Success(result.destinationUri, result.bytesWritten),
                            transientBanner = "Saved annotated copy verified successfully."
                        )
                    }
                }
                is PdfSaveResult.Failure -> {
                    _uiState.update {
                        it.copy(saveState = SaveOperationState.Failure(result.errorKind))
                    }
                }
            }
        }
    }

    fun dismissSaveState() {
        _uiState.update { it.copy(saveState = SaveOperationState.Idle) }
    }

    fun showBanner(message: String) {
        _uiState.update { it.copy(transientBanner = message) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(transientBanner = null) }
    }

    fun currentPasswordForTools(): String? = activePassword

    private suspend fun closeSessionInternal() {
        val current = activeSession
        activeSession = null
        current?.close()
    }

    private suspend fun closeSecondarySessionInternal() {
        val current = secondarySession
        secondarySession = null
        current?.close()
    }

    override fun onCleared() {
        super.onCleared()
        readAloudController?.stop()
        openJob?.cancel()
        secondaryOpenJob?.cancel()
        searchJob?.cancel()
        bookmarksJob?.cancel()
        val s1 = activeSession
        val s2 = secondarySession
        activeSession = null
        secondarySession = null
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            s1?.close()
            s2?.close()
        }
    }

    private companion object {
        const val MAX_TABS = 8
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ViewerVM(
                pdfEngine = container.pdfEngine,
                renderCache = container.pdfRenderCache,
                saveManager = container.pdfSaveManager,
                permissionGuard = container.uriPermissionGuard,
                recentsRepository = container.recentDocumentsRepository,
                bookmarksRepository = container.bookmarksRepository,
                preferencesRepository = container.userPreferencesRepository,
                textExtractor = container.pdfBoxTextExtractor,
                readAloudController = container.readAloudController
            ) as T
        }
    }
}
