package com.example.paperleaf.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfWriteHandle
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
import com.example.paperleaf.pdf.DocumentPermissionInfo
import com.example.paperleaf.pdf.DraftSessionManager
import com.example.paperleaf.pdf.EditHistoryManager
import com.example.paperleaf.pdf.EditHistoryState
import com.example.paperleaf.pdf.FreeTextStyle
import com.example.paperleaf.pdf.NormRect
import com.example.paperleaf.pdf.NormalizedPoint
import com.example.paperleaf.pdf.PageInteractiveGeometry
import com.example.paperleaf.pdf.PdfAnnotationItem
import com.example.paperleaf.pdf.PdfBoxAnnotationWriter
import com.example.paperleaf.pdf.PdfBoxDirectObjectWriter
import com.example.paperleaf.pdf.PdfBoxFormEngine
import com.example.paperleaf.pdf.PdfBoxPageGeometry
import com.example.paperleaf.pdf.PdfBoxTextExtractor
import com.example.paperleaf.pdf.PdfCapabilities
import com.example.paperleaf.pdf.PdfCapabilityDetector
import com.example.paperleaf.pdf.PdfContentEditor
import com.example.paperleaf.pdf.PdfDocumentInfo
import com.example.paperleaf.pdf.PdfDocumentSession
import com.example.paperleaf.pdf.PdfEngine
import com.example.paperleaf.pdf.PdfErrorKind
import com.example.paperleaf.pdf.PdfFormInspection
import com.example.paperleaf.pdf.PdfInternalLink
import com.example.paperleaf.pdf.PdfLoadException
import com.example.paperleaf.pdf.PdfOutlineEntry
import com.example.paperleaf.pdf.PdfPageSize
import com.example.paperleaf.pdf.PdfRenderCache
import com.example.paperleaf.pdf.PdfSaveManager
import com.example.paperleaf.pdf.PdfSaveResult
import com.example.paperleaf.pdf.PdfSearchMatch
import com.example.paperleaf.pdf.ReadAloudController
import com.example.paperleaf.pdf.ReadAloudState
import com.example.paperleaf.pdf.ReadOnlyFormFieldException
import com.example.paperleaf.pdf.ShapeKind
import com.example.paperleaf.pdf.TextMarkupKind
import com.example.paperleaf.security.UriPermissionGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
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
    val scannedPages: Int = 0,
    val totalPages: Int = 0,
    val wasCancelled: Boolean = false,
    val matches: List<PdfSearchMatch> = emptyList(),
    val activeMatchIndex: Int = -1
)

sealed class SaveOperationState {
    data object Idle : SaveOperationState()
    data object Saving : SaveOperationState()
    data class Success(
        val destinationUri: Uri,
        val bytesWritten: Long,
        val readbackVerified: Boolean = true
    ) : SaveOperationState()
    data class Failure(val kind: PdfErrorKind, val detail: String = "") : SaveOperationState()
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
    val activeRenderUriString: String = "",
    val lastSavedDestinationUri: String? = null,
    val displayName: String = "",
    val fileSizeBytes: Long? = null,
    val documentKey: String = "",
    val capabilities: PdfCapabilities = PdfCapabilityDetector.detect(),
    val documentPermissions: DocumentPermissionInfo = DocumentPermissionInfo(),
    val loadState: ViewerLoadState = ViewerLoadState.Idle,
    val currentPageIndex: Int = 0,
    val pageCount: Int = 0,
    val chromeVisible: Boolean = true,
    val pageFitMode: PageFitMode = PageFitMode.FIT_WIDTH,
    val readingMode: ReadingMode = ReadingMode.CONTINUOUS_VERTICAL,
    val pageColorFilter: PageColorFilter = PageColorFilter.ORIGINAL,
    val reflowFontScale: Float = 1.0f,
    val reflowLineSpacing: Float = 1.55f,
    val keepScreenAwake: Boolean = false,
    val annotationAuthorName: String = "",
    val formSuggestionsEnabled: Boolean = false,
    val formSuggestionHistory: List<String> = emptyList(),
    val searchState: SearchUiState = SearchUiState(),
    val bookmarks: List<UserBookmark> = emptyList(),
    val outline: List<PdfOutlineEntry> = emptyList(),
    val currentPageLinks: List<PdfInternalLink> = emptyList(),
    val currentPageAnnotations: List<PdfAnnotationItem> = emptyList(),
    val pageGeometry: PageInteractiveGeometry = PageInteractiveGeometry(0),
    val formInspection: PdfFormInspection = PdfFormInspection(),
    val isMutatingDocument: Boolean = false,
    val draftVersion: Int = 0,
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

    val canEditAnnotationsForDocument: Boolean
        get() = capabilities.canAnnotate && documentPermissions.canModifyAnnotations

    val canFillFormsForDocument: Boolean
        get() = capabilities.canFillForms && documentPermissions.canFillForm && !documentPermissions.hasXfa
}

@OptIn(ExperimentalPdfApi::class)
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
    private val readAloudController: ReadAloudController? = null,
    private val draftSessionManager: DraftSessionManager? = null,
    private val appContext: Context? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ViewerUiState(capabilities = capabilitiesProvider()))
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    @Volatile
    private var activeSession: PdfDocumentSession? = null
    @Volatile
    private var secondarySession: PdfDocumentSession? = null
    @Volatile
    private var activePassword: String? = null
    @Volatile
    private var pendingAndroidXWriteHandle: PdfWriteHandle? = null

    private var openJob: Job? = null
    private var secondaryOpenJob: Job? = null
    private var searchJob: Job? = null
    private var bookmarksJob: Job? = null
    private var pageInspectJob: Job? = null
    private var persistPageJob: Job? = null
    private var prefetchJob: Job? = null
    private var lastPersistedPage = -1

    @Volatile
    private var rememberReadingPositionPref: Boolean = true

    private val extractedPageTextCache = ConcurrentHashMap<Pair<String, Int>, String>()
    private val inFlightRenders = ConcurrentHashMap<PdfRenderCache.CacheKey, Deferred<Bitmap?>>()

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collectLatest { prefs: UserPreferences ->
                rememberReadingPositionPref = prefs.rememberReadingPosition
                _uiState.update {
                    it.copy(
                        pageFitMode = prefs.defaultPageFit,
                        readingMode = prefs.readingMode,
                        pageColorFilter = prefs.pageColorFilter,
                        reflowFontScale = prefs.reflowFontScale,
                        reflowLineSpacing = prefs.reflowLineSpacing,
                        keepScreenAwake = prefs.keepScreenAwake,
                        annotationAuthorName = prefs.annotationAuthorName,
                        formSuggestionsEnabled = prefs.formSuggestionsEnabled,
                        formSuggestionHistory = prefs.formSuggestionHistory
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

    /**
     * Stores an AndroidX [PdfWriteHandle] safely inside the ViewModel so configuration changes
     * or SAF picker lifecycles do not drop pending edits (`CAN-SAVE-001`).
     */
    fun stagePendingWriteHandle(handle: PdfWriteHandle) {
        pendingAndroidXWriteHandle = handle
        editHistoryManager.markDraftAppliedPendingSave()
    }

    fun hasPendingWriteHandle(): Boolean = pendingAndroidXWriteHandle != null

    fun consumePendingWriteHandle(): PdfWriteHandle? {
        val h = pendingAndroidXWriteHandle
        pendingAndroidXWriteHandle = null
        return h
    }

    fun onSavePickerCancelled() {
        // Explicitly preserve dirty state and active working draft on cancel (`CAN-SAVE-001`, `CAN-FILE-005`)
        _uiState.update {
            it.copy(
                saveState = SaveOperationState.Idle,
                transientBanner = if (it.editHistory.hasUnsavedChanges) {
                    "Save cancelled. Your edits are still preserved in the active draft."
                } else null
            )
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
        pageInspectJob?.cancel()
        pendingAndroidXWriteHandle = null
        openJob = viewModelScope.launch {
            closeSessionInternal()
            draftSessionManager?.discardAll()
            editHistoryManager.reset()
            extractedPageTextCache.clear()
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
                    activeRenderUriString = uriString,
                    loadState = ViewerLoadState.Loading,
                    isEditMode = false,
                    searchState = SearchUiState(),
                    saveState = SaveOperationState.Idle,
                    currentPageAnnotations = emptyList(),
                    currentPageLinks = emptyList(),
                    pageGeometry = PageInteractiveGeometry(0),
                    formInspection = PdfFormInspection()
                )
            }

            prefetchJob?.cancel()
            persistPageJob?.cancel()
            inFlightRenders.clear()

            val (persistedGrant, metadata) = withContext(Dispatchers.IO) {
                val grant = permissionGuard.persistReadAccess(uri) || permissionGuard.hasPersistedAccess(uri)
                val meta = permissionGuard.inspectMetadata(uri)
                grant to meta
            }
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
                rememberReadingPositionPref = prefs.rememberReadingPosition
                val previousRecent = recentsRepository.findByUri(uriString)
                val resumePage = if (prefs.rememberReadingPosition && previousRecent != null) {
                    previousRecent.lastPageIndex.coerceIn(0, (session.pageCount - 1).coerceAtLeast(0))
                } else {
                    0
                }
                lastPersistedPage = resumePage

                // Run outline extraction, permission inspection, and recents persistence in parallel
                // on Dispatchers.IO instead of blocking sequentially before emitting Loaded.
                val (outline, docPermissions) = coroutineScope {
                    val outlineDeferred = async(Dispatchers.IO) {
                        runCatching {
                            session.getOutline().ifEmpty {
                                textExtractor?.extractOutline(uri, password).orEmpty()
                            }
                        }.getOrDefault(emptyList())
                    }
                    val permsDeferred = async(Dispatchers.IO) {
                        appContext?.let {
                            PdfCapabilityDetector.inspectDocumentPermissions(it, uri, password)
                        } ?: DocumentPermissionInfo()
                    }
                    val recordDeferred = async(Dispatchers.IO) {
                        recentsRepository.recordOpen(
                            uriString = uriString,
                            displayName = metadata.displayName,
                            sizeBytes = metadata.sizeBytes,
                            pageCount = session.pageCount,
                            hasPersistedGrant = persistedGrant
                        )
                    }
                    val resolvedOutline = outlineDeferred.await()
                    val resolvedPerms = permsDeferred.await()
                    recordDeferred.await()
                    resolvedOutline to resolvedPerms
                }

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
                        activeRenderUriString = uriString,
                        displayName = metadata.displayName,
                        fileSizeBytes = metadata.sizeBytes,
                        documentKey = docKey,
                        documentPermissions = docPermissions,
                        pageCount = session.pageCount,
                        currentPageIndex = resumePage,
                        outline = outline,
                        tabs = updatedTabs,
                        activeTabId = nextActiveTabId,
                        loadState = ViewerLoadState.Loaded(session.info),
                        transientBanner = docPermissions.restrictionSummary()
                    )
                }

                refreshPageMetadataAsync(resumePage, debounceMs = 0L)
                refreshFormInspectionAsync()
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

    private fun refreshPageMetadataAsync(pageIndex: Int, debounceMs: Long = 0L) {
        pageInspectJob?.cancel()
        pageInspectJob = viewModelScope.launch(Dispatchers.IO) {
            if (debounceMs > 0L) delay(debounceMs)
            val activeUri = activeWorkingOrSourceUri() ?: return@launch
            val links = textExtractor?.extractPageInternalLinks(activeUri, pageIndex, activePassword).orEmpty()
            val inspectFile: File? = draftSessionManager?.currentDraftFile()?.takeIf { it.exists() }
                ?: if (_uiState.value.isEditMode) {
                    val srcUri = runCatching { Uri.parse(_uiState.value.uriString) }.getOrNull()
                    srcUri?.let {
                        draftSessionManager?.ensureWorkingCopy(it, _uiState.value.documentPermissions.isSourceReadOnly)?.getOrNull()
                    }
                } else if (activeUri.scheme == "file") {
                    activeUri.path?.let { File(it) }?.takeIf { it.exists() }
                } else {
                    null
                }
            val geometry = inspectFile?.let { f ->
                runCatching { PdfBoxPageGeometry.inspectPage(f, pageIndex, activePassword) }
                    .getOrNull()
            }
            val annotations = geometry?.annotations?.map { it.item }
                ?: inspectFile?.let { f ->
                    runCatching { PdfBoxAnnotationWriter.inspectAnnotations(f, pageIndex, activePassword) }
                        .getOrDefault(emptyList())
                }.orEmpty()
            _uiState.update {
                it.copy(
                    currentPageLinks = links,
                    currentPageAnnotations = annotations,
                    pageGeometry = geometry ?: PageInteractiveGeometry(pageIndex = pageIndex)
                )
            }
        }
    }

    fun refreshAnnotationsAndFormsNow() {
        viewModelScope.launch(Dispatchers.IO) {
            val srcUri = runCatching { Uri.parse(_uiState.value.uriString) }.getOrNull() ?: return@launch
            val mgr = draftSessionManager ?: return@launch
            val file = mgr.ensureWorkingCopy(srcUri, _uiState.value.documentPermissions.isSourceReadOnly).getOrNull()
                ?: return@launch
            val page = _uiState.value.currentPageIndex
            val geometry = runCatching { PdfBoxPageGeometry.inspectPage(file, page, activePassword) }
                .getOrDefault(PageInteractiveGeometry(pageIndex = page))
            val annots = geometry.annotations.map { it.item }.ifEmpty {
                runCatching { PdfBoxAnnotationWriter.inspectAnnotations(file, page, activePassword) }
                    .getOrDefault(emptyList())
            }
            val forms = runCatching { PdfBoxFormEngine.inspectForm(file, activePassword) }
                .getOrDefault(PdfFormInspection())
            _uiState.update {
                it.copy(
                    currentPageAnnotations = annots,
                    pageGeometry = geometry,
                    formInspection = forms
                )
            }
        }
    }

    private fun refreshFormInspectionAsync() {
        viewModelScope.launch(Dispatchers.IO) {
            if (!_uiState.value.documentPermissions.hasAcroForm) return@launch
            val srcUri = runCatching { Uri.parse(_uiState.value.uriString) }.getOrNull() ?: return@launch
            val mgr = draftSessionManager ?: return@launch
            val file = mgr.ensureWorkingCopy(srcUri, _uiState.value.documentPermissions.isSourceReadOnly).getOrNull()
                ?: return@launch
            val forms = runCatching { PdfBoxFormEngine.inspectForm(file, activePassword) }
                .getOrDefault(PdfFormInspection())
            _uiState.update { it.copy(formInspection = forms) }
        }
    }

    private fun resolveRenderUriForDraft(draftFile: File): Uri {
        val ctx = appContext
        if (ctx != null) {
            val providerUri = runCatching {
                FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", draftFile)
            }.getOrNull()
            if (providerUri != null) return providerUri
        }
        return Uri.fromFile(draftFile)
    }

    private suspend fun activeWorkingOrSourceUri(): Uri? {
        val draftFile = draftSessionManager?.currentDraftFile()
        if (draftFile != null && draftFile.exists()) {
            return resolveRenderUriForDraft(draftFile)
        }
        return runCatching { Uri.parse(_uiState.value.uriString) }.getOrNull()
    }

    private suspend fun reloadViewerFromDraft(draftFile: File, actionBanner: String? = null) {
        val draftUri = resolveRenderUriForDraft(draftFile)
        val preservedPage = _uiState.value.currentPageIndex
        try {
            prefetchJob?.cancel()
            inFlightRenders.clear()
            val newSession = try {
                pdfEngine.open(uri = draftUri, password = activePassword)
            } catch (_: Throwable) {
                pdfEngine.open(uri = Uri.fromFile(draftFile), password = activePassword)
            }
            val old = activeSession
            activeSession = newSession
            old?.close()
            if (old != null) {
                renderCache.evictSession(old.sessionId)
            } else {
                renderCache.clear()
            }
            extractedPageTextCache.clear()

            val page = preservedPage.coerceIn(0, (newSession.pageCount - 1).coerceAtLeast(0))
            val shouldInspectForms = _uiState.value.documentPermissions.hasAcroForm ||
                _uiState.value.formInspection.fields.isNotEmpty()
            val (geometry, annots, forms, links) = coroutineScope {
                val geoDeferred = async(Dispatchers.IO) {
                    runCatching { PdfBoxPageGeometry.inspectPage(draftFile, page, activePassword) }
                        .getOrDefault(PageInteractiveGeometry(pageIndex = page))
                }
                val formsDeferred = async(Dispatchers.IO) {
                    if (shouldInspectForms) {
                        runCatching { PdfBoxFormEngine.inspectForm(draftFile, activePassword) }
                            .getOrDefault(PdfFormInspection())
                    } else {
                        _uiState.value.formInspection
                    }
                }
                val linksDeferred = async(Dispatchers.IO) {
                    textExtractor?.extractPageInternalLinks(Uri.fromFile(draftFile), page, activePassword).orEmpty()
                }
                val geo = geoDeferred.await()
                val resolvedAnnots = geo.annotations.map { it.item }.ifEmpty {
                    withContext(Dispatchers.IO) {
                        runCatching { PdfBoxAnnotationWriter.inspectAnnotations(draftFile, page, activePassword) }
                            .getOrDefault(emptyList())
                    }
                }
                Quadruple(geo, resolvedAnnots, formsDeferred.await(), linksDeferred.await())
            }

            _uiState.update {
                it.copy(
                    activeRenderUriString = draftUri.toString(),
                    currentPageIndex = page,
                    pageCount = newSession.pageCount,
                    currentPageAnnotations = annots,
                    pageGeometry = geometry,
                    currentPageLinks = links,
                    formInspection = forms,
                    draftVersion = it.draftVersion + 1,
                    isMutatingDocument = false,
                    transientBanner = actionBanner ?: it.transientBanner
                )
            }
        } catch (t: Throwable) {
            _uiState.update {
                it.copy(
                    isMutatingDocument = false,
                    transientBanner = "Updated draft could not be previewed: ${t.message}"
                )
            }
        }
    }

    private fun runDraftMutation(
        actionLabel: String,
        requiresAnnotationPermission: Boolean = false,
        requiresFormPermission: Boolean = false,
        mutate: suspend (inputFile: File, outputFile: File) -> Unit
    ) {
        val state = _uiState.value
        if (requiresAnnotationPermission && !state.canEditAnnotationsForDocument) {
            showBanner("This PDF restricts annotations.")
            return
        }
        if (requiresFormPermission && !state.canFillFormsForDocument) {
            showBanner(
                if (state.documentPermissions.hasXfa) {
                    "Dynamic XFA forms are not supported for editing; original PDF preserved."
                } else {
                    "This PDF restricts form filling."
                }
            )
            return
        }
        val mgr = draftSessionManager ?: run {
            showBanner("Draft authoring manager is unavailable.")
            return
        }
        val sourceUri = runCatching { Uri.parse(state.uriString) }.getOrNull() ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isMutatingDocument = true) }
            val result = mgr.applyMutation(
                sourceUri = sourceUri,
                actionLabel = actionLabel,
                sourceIsReadOnly = state.documentPermissions.isSourceReadOnly,
                mutate = mutate
            )
            result.fold(
                onSuccess = { snapshot ->
                    editHistoryManager.syncFromDraft(snapshot)
                    val file = snapshot.activeDraftFile
                    if (file != null) {
                        reloadViewerFromDraft(file, actionBanner = "$actionLabel (draft saved in memory — Save Copy to persist)")
                    } else {
                        _uiState.update { it.copy(isMutatingDocument = false) }
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isMutatingDocument = false,
                            transientBanner = err.message ?: "Could not apply $actionLabel."
                        )
                    }
                }
            )
        }
    }

    // ---- Real PDFBox Annotation Authoring Actions ----

    fun addInkStroke(
        strokes: List<List<NormalizedPoint>>,
        colorRgb: Triple<Float, Float, Float>,
        strokeWidthPt: Float,
        opacity: Float,
        snapToShape: Boolean
    ) {
        val page = _uiState.value.currentPageIndex
        val author = _uiState.value.annotationAuthorName.takeIf { it.isNotBlank() }
        runDraftMutation("Added ${if (snapToShape) "shape/ink" else "ink"} annotation", requiresAnnotationPermission = true) { input, output ->
            PdfBoxAnnotationWriter.addInkAnnotation(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                strokesNormalized = strokes,
                colorRgb = colorRgb,
                strokeWidthPt = strokeWidthPt,
                opacity = opacity,
                author = author,
                snapToShape = snapToShape,
                password = activePassword
            )
        }
    }

    fun updateInkAnnotation(
        annotationId: String,
        deltaXPt: Float = 0f,
        deltaYPt: Float = 0f,
        scaleFactor: Float = 1.0f,
        newColorRgb: Triple<Float, Float, Float>? = null,
        newStrokeWidthPt: Float? = null,
        newOpacity: Float? = null
    ) {
        val page = _uiState.value.currentPageIndex
        runDraftMutation("Updated ink drawing", requiresAnnotationPermission = true) { input, output ->
            PdfBoxAnnotationWriter.updateInkAnnotation(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                annotationId = annotationId,
                deltaXPt = deltaXPt,
                deltaYPt = deltaYPt,
                scaleFactor = scaleFactor,
                newColorRgb = newColorRgb,
                newStrokeWidthPt = newStrokeWidthPt,
                newOpacity = newOpacity,
                password = activePassword
            )
        }
    }

    fun addTextMarkupByQuery(
        kind: TextMarkupKind,
        queryText: String,
        colorRgb: Triple<Float, Float, Float>,
        opacity: Float,
        noteContents: String? = null
    ) {
        val page = _uiState.value.currentPageIndex
        val author = _uiState.value.annotationAuthorName.takeIf { it.isNotBlank() }
        val label = when (kind) {
            TextMarkupKind.HIGHLIGHT -> "Added highlight"
            TextMarkupKind.UNDERLINE -> "Added underline"
            TextMarkupKind.STRIKEOUT -> "Added strikeout"
        }
        runDraftMutation(label, requiresAnnotationPermission = true) { input, output ->
            val quads = PdfBoxAnnotationWriter.findTextQuadPoints(
                sourceFile = input,
                pageIndex = page,
                queryText = queryText,
                password = activePassword
            ) ?: throw IllegalArgumentException(
                "Text \"$queryText\" was not found on page ${page + 1}. For scanned PDFs, run Offline OCR first."
            )
            PdfBoxAnnotationWriter.addTextMarkupAnnotation(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                kind = kind,
                quadPointsPdf = quads,
                colorRgb = colorRgb,
                opacity = opacity,
                author = author,
                contents = noteContents,
                password = activePassword
            )
        }
    }

    fun updateTextMarkupStyle(
        annotationId: String,
        newColorRgb: Triple<Float, Float, Float>? = null,
        newOpacity: Float? = null
    ) {
        val page = _uiState.value.currentPageIndex
        runDraftMutation("Updated markup style", requiresAnnotationPermission = true) { input, output ->
            PdfBoxAnnotationWriter.updateTextMarkupStyle(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                annotationId = annotationId,
                newColorRgb = newColorRgb,
                newOpacity = newOpacity,
                password = activePassword
            )
        }
    }

    fun addStickyNote(
        xFraction: Float,
        yFractionFromTop: Float,
        contents: String,
        colorRgb: Triple<Float, Float, Float> = Triple(1.0f, 0.85f, 0.2f)
    ) {
        val page = _uiState.value.currentPageIndex
        val author = _uiState.value.annotationAuthorName.takeIf { it.isNotBlank() }
        runDraftMutation("Added sticky note", requiresAnnotationPermission = true) { input, output ->
            PdfBoxAnnotationWriter.addStickyNote(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                xFraction = xFraction,
                yFractionFromTop = yFractionFromTop,
                contents = contents,
                author = author,
                colorRgb = colorRgb,
                password = activePassword
            )
        }
    }

    fun setAnnotationNote(annotationId: String, newContents: String) {
        val page = _uiState.value.currentPageIndex
        val author = _uiState.value.annotationAuthorName.takeIf { it.isNotBlank() }
        runDraftMutation("Updated annotation note", requiresAnnotationPermission = true) { input, output ->
            PdfBoxAnnotationWriter.setAnnotationNoteContents(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                annotationId = annotationId,
                newContents = newContents,
                author = author,
                password = activePassword
            )
        }
    }

    fun clearAttachedNoteOnly(annotationId: String) {
        val page = _uiState.value.currentPageIndex
        runDraftMutation("Cleared note text (kept annotation)", requiresAnnotationPermission = true) { input, output ->
            PdfBoxAnnotationWriter.clearAttachedNoteOnly(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                annotationId = annotationId,
                password = activePassword
            )
        }
    }

    fun deleteAnnotation(annotationId: String) {
        val page = _uiState.value.currentPageIndex
        runDraftMutation("Deleted annotation", requiresAnnotationPermission = true) { input, output ->
            PdfBoxAnnotationWriter.deleteAnnotation(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                annotationId = annotationId,
                password = activePassword
            )
        }
    }

    // ---- Direct On-Page Acrobat-Style Authoring Actions ----

    fun addTextMarkupWithQuads(
        kind: TextMarkupKind,
        quadPointsPdf: FloatArray,
        colorRgb: Triple<Float, Float, Float>,
        opacity: Float,
        noteContents: String? = null
    ) {
        if (quadPointsPdf.size < 8) return
        val page = _uiState.value.currentPageIndex
        val author = _uiState.value.annotationAuthorName.takeIf { it.isNotBlank() }
        val label = when (kind) {
            TextMarkupKind.HIGHLIGHT -> "Highlighted text"
            TextMarkupKind.UNDERLINE -> "Underlined text"
            TextMarkupKind.STRIKEOUT -> "Struck out text"
        }
        runDraftMutation(label, requiresAnnotationPermission = true) { input, output ->
            PdfBoxAnnotationWriter.addTextMarkupAnnotation(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                kind = kind,
                quadPointsPdf = quadPointsPdf,
                colorRgb = colorRgb,
                opacity = opacity,
                author = author,
                contents = noteContents,
                password = activePassword
            )
        }
    }

    fun addShapeAnnotation(
        shapeKind: ShapeKind,
        start: NormalizedPoint,
        end: NormalizedPoint,
        colorRgb: Triple<Float, Float, Float>,
        strokeWidthPt: Float = 2.5f,
        opacity: Float = 1.0f
    ) {
        val page = _uiState.value.currentPageIndex
        val author = _uiState.value.annotationAuthorName.takeIf { it.isNotBlank() }
        val label = when (shapeKind) {
            ShapeKind.LINE -> "Added line"
            ShapeKind.ARROW -> "Added arrow"
            ShapeKind.RECTANGLE -> "Added rectangle"
            ShapeKind.CIRCLE -> "Added ellipse"
        }
        runDraftMutation(label, requiresAnnotationPermission = true) { input, output ->
            PdfBoxDirectObjectWriter.addShapeAnnotation(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                shapeKind = shapeKind,
                startNorm = start,
                endNorm = end,
                colorRgb = colorRgb,
                strokeWidthPt = strokeWidthPt,
                opacity = opacity,
                author = author,
                password = activePassword
            )
        }
    }

    fun addFreeTextAnnotation(
        normRect: NormRect,
        text: String,
        style: FreeTextStyle = FreeTextStyle()
    ) {
        val page = _uiState.value.currentPageIndex
        val author = _uiState.value.annotationAuthorName.takeIf { it.isNotBlank() }
        runDraftMutation("Added text box", requiresAnnotationPermission = true) { input, output ->
            PdfBoxDirectObjectWriter.addFreeTextAnnotation(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                normRect = normRect,
                text = text,
                style = style,
                author = author,
                password = activePassword
            )
        }
    }

    fun updateFreeTextAnnotation(
        annotationId: String,
        newText: String,
        style: FreeTextStyle
    ) {
        val page = _uiState.value.currentPageIndex
        runDraftMutation("Updated text box", requiresAnnotationPermission = true) { input, output ->
            PdfBoxDirectObjectWriter.updateFreeTextAnnotation(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                annotationId = annotationId,
                newText = newText,
                style = style,
                password = activePassword
            )
        }
    }

    fun moveOrResizeAnnotation(
        annotationId: String,
        newNormRect: NormRect
    ) {
        val page = _uiState.value.currentPageIndex
        runDraftMutation("Moved/resized annotation", requiresAnnotationPermission = true) { input, output ->
            PdfBoxDirectObjectWriter.moveOrResizeAnnotation(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                annotationId = annotationId,
                newNormRect = newNormRect,
                password = activePassword
            )
        }
    }

    fun replaceTextOnPage(findText: String, replaceText: String) {
        val ctx = appContext ?: run {
            showBanner("Content editor context is unavailable.")
            return
        }
        val page = _uiState.value.currentPageIndex
        runDraftMutation("Edited page text", requiresAnnotationPermission = true) { input, output ->
            PdfContentEditor(ctx, saveManager).replaceTextInFile(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                findText = findText,
                replaceText = replaceText,
                password = activePassword
            )
        }
    }

    fun addImageOnPage(imageUri: Uri, targetNormRect: NormRect) {
        val ctx = appContext ?: run {
            showBanner("Unable to access image picker context.")
            return
        }
        val page = _uiState.value.currentPageIndex
        runDraftMutation("Inserted image", requiresAnnotationPermission = true) { input, output ->
            val bmp = decodeBoundedBitmap(ctx, imageUri)
                ?: throw IllegalArgumentException("Could not decode the selected image.")
            try {
                PdfBoxDirectObjectWriter.addImageToPageFile(
                    sourceFile = input,
                    outputFile = output,
                    pageIndex = page,
                    bitmap = bmp,
                    targetNormRect = targetNormRect,
                    password = activePassword
                )
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    fun addImageBitmapOnPage(bitmap: Bitmap, targetNormRect: NormRect) {
        val page = _uiState.value.currentPageIndex
        runDraftMutation("Inserted image", requiresAnnotationPermission = true) { input, output ->
            PdfBoxDirectObjectWriter.addImageToPageFile(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                bitmap = bitmap,
                targetNormRect = targetNormRect,
                password = activePassword
            )
        }
    }

    fun replaceImageOnPage(resourceName: String, imageUri: Uri) {
        val ctx = appContext ?: run {
            showBanner("Unable to access image picker context.")
            return
        }
        val page = _uiState.value.currentPageIndex
        runDraftMutation("Replaced image", requiresAnnotationPermission = true) { input, output ->
            val bmp = decodeBoundedBitmap(ctx, imageUri)
                ?: throw IllegalArgumentException("Could not decode the replacement image.")
            try {
                PdfBoxDirectObjectWriter.replaceEmbeddedImageInFile(
                    sourceFile = input,
                    outputFile = output,
                    pageIndex = page,
                    imageResourceName = resourceName,
                    replacementBitmap = bmp,
                    password = activePassword
                )
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    fun replaceImageBitmapOnPage(resourceName: String, replacementBitmap: Bitmap) {
        val page = _uiState.value.currentPageIndex
        runDraftMutation("Replaced image", requiresAnnotationPermission = true) { input, output ->
            PdfBoxDirectObjectWriter.replaceEmbeddedImageInFile(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                imageResourceName = resourceName,
                replacementBitmap = replacementBitmap,
                password = activePassword
            )
        }
    }

    fun transformImageOnPage(resourceName: String, occurrenceIndex: Int, targetNormRect: NormRect) {
        val page = _uiState.value.currentPageIndex
        runDraftMutation("Moved/resized image", requiresAnnotationPermission = true) { input, output ->
            PdfBoxDirectObjectWriter.transformEmbeddedImageInFile(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                imageResourceName = resourceName,
                occurrenceIndex = occurrenceIndex,
                targetNormRect = targetNormRect,
                password = activePassword
            )
        }
    }

    fun deleteImageOnPage(resourceName: String, occurrenceIndex: Int) {
        val page = _uiState.value.currentPageIndex
        runDraftMutation("Deleted image", requiresAnnotationPermission = true) { input, output ->
            PdfBoxDirectObjectWriter.deleteEmbeddedImageInFile(
                sourceFile = input,
                outputFile = output,
                pageIndex = page,
                imageResourceName = resourceName,
                occurrenceIndex = occurrenceIndex,
                password = activePassword
            )
        }
    }

    private fun decodeBoundedBitmap(context: Context, uri: Uri, maxDimPx: Int = 1600): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) return null
        var sample = 1
        while ((origW / sample) > maxDimPx || (origH / sample) > maxDimPx) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }

    // ---- Real PDFBox AcroForm Authoring Actions ----

    fun setFormTextValue(fieldName: String, value: String) {
        runDraftMutation("Updated text field", requiresFormPermission = true) { input, output ->
            try {
                PdfBoxFormEngine.setTextFieldValue(input, output, fieldName, value, activePassword)
                preferencesRepository.recordFormSuggestionIfAllowed(fieldName, value)
            } catch (ro: ReadOnlyFormFieldException) {
                throw ro
            }
        }
    }

    fun setFormCheckboxValue(fieldName: String, checked: Boolean) {
        runDraftMutation("Updated checkbox", requiresFormPermission = true) { input, output ->
            PdfBoxFormEngine.setCheckboxValue(input, output, fieldName, checked, activePassword)
        }
    }

    fun setFormDropdownValue(fieldName: String, selectedOption: String) {
        runDraftMutation("Updated dropdown", requiresFormPermission = true) { input, output ->
            PdfBoxFormEngine.setDropdownValue(input, output, fieldName, selectedOption, activePassword)
        }
    }

    fun resetFormFields(fieldName: String? = null) {
        val label = if (fieldName != null) "Reset field \"$fieldName\"" else "Reset editable form fields"
        runDraftMutation(label, requiresFormPermission = true) { input, output ->
            PdfBoxFormEngine.resetFields(input, output, fieldName, activePassword)
        }
    }

    // ---- Tabs & Split Compare ----

    fun switchTab(tabId: String) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        if (tab.id == _uiState.value.activeTabId && tab.uriString == _uiState.value.uriString) return
        if (_uiState.value.editHistory.hasUnsavedChanges) {
            showBanner("Save or discard your draft edits before switching tabs.")
            return
        }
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

    // ---- Reading Display, Reflow & Offline Read Aloud ----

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

    fun setReflowLineSpacing(multiplier: Float) {
        val clamped = multiplier.coerceIn(1.15f, 2.2f)
        _uiState.update { it.copy(reflowLineSpacing = clamped) }
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setReflowLineSpacing(clamped)
        }
    }

    fun resetReflowTypography() {
        _uiState.update { it.copy(reflowFontScale = 1.0f, reflowLineSpacing = 1.55f) }
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.resetReflowTypography()
        }
    }

    suspend fun extractPageText(pageIndex: Int): String {
        val activeUri = activeWorkingOrSourceUri() ?: return ""
        val uriStr = activeUri.toString()
        val cacheKey = uriStr to pageIndex
        extractedPageTextCache[cacheKey]?.let { return it }
        val extractor = textExtractor ?: return ""
        val extracted = runCatching {
            extractor.extractPageText(activeUri, pageIndex, activePassword)
        }.getOrDefault("")
        extractedPageTextCache[cacheKey] = extracted
        return extracted
    }

    fun preloadOfflineTtsVoices() {
        viewModelScope.launch {
            val preferred = preferencesRepository.preferences.first().preferredTtsVoiceName
            readAloudController?.preloadOfflineVoices(preferred.takeIf { it.isNotBlank() })
        }
    }

    fun selectReadAloudVoice(voiceName: String) {
        val ok = readAloudController?.selectVoice(voiceName) ?: false
        if (ok) {
            viewModelScope.launch(Dispatchers.IO) {
                preferencesRepository.setPreferredTtsVoiceName(voiceName)
            }
        }
    }

    fun toggleReadAloudCurrentPage() {
        val controller = readAloudController ?: run {
            showBanner("Offline Text-to-Speech is unavailable in this environment.")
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
            val preferred = preferencesRepository.preferences.first().preferredTtsVoiceName
            val text = extractPageText(pageIndex)
            controller.speakPage(
                pageIndex = pageIndex,
                text = text,
                preferredVoiceName = preferred.takeIf { it.isNotBlank() }
            ) {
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

        // Deduplicate concurrent UI + prefetcher render requests for the same page & width.
        inFlightRenders[key]?.let { existing ->
            if (existing.isActive) {
                return runCatching { existing.await() }.getOrNull()
            }
        }

        val deferred = viewModelScope.async(Dispatchers.IO) {
            try {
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
            } finally {
                inFlightRenders.remove(key)
            }
        }
        inFlightRenders[key] = deferred
        return try {
            deferred.await()
        } catch (cancel: CancellationException) {
            throw cancel
        }
    }

    /**
     * Quietly warms adjacent pages (next, previous, next+1) in [PdfRenderCache] after a brief
     * yield so the currently visible page always renders first without contention.
     */
    fun prefetchAdjacentPages(centerPageIndex: Int, targetWidthPx: Int) {
        val session = activeSession ?: return
        val total = session.pageCount
        if (total <= 1 || targetWidthPx < 96) return

        val quantizedWidth = ((targetWidthPx.coerceIn(96, 2048) + 31) / 32) * 32
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch(Dispatchers.IO) {
            delay(80L)
            val candidates = listOf(centerPageIndex + 1, centerPageIndex - 1, centerPageIndex + 2)
                .filter { it in 0 until total }
            for (pageIdx in candidates) {
                if (activeSession?.sessionId != session.sessionId) break
                val key = PdfRenderCache.CacheKey(
                    sessionId = session.sessionId,
                    pageIndex = pageIdx,
                    width = quantizedWidth
                )
                if (renderCache.contains(key) || inFlightRenders.containsKey(key)) continue
                renderPageCached(pageIdx, quantizedWidth)
            }
        }
    }

    fun onPageChanged(pageIndex: Int, scrollOffsetFraction: Float = 0f) {
        val total = _uiState.value.pageCount
        if (total <= 0) return
        val clamped = pageIndex.coerceIn(0, total - 1)
        val changed = clamped != _uiState.value.currentPageIndex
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

        if (changed) {
            refreshPageMetadataAsync(clamped, debounceMs = 160L)
        }

        if (clamped != lastPersistedPage) {
            lastPersistedPage = clamped
            val uri = _uiState.value.uriString
            persistPageJob?.cancel()
            persistPageJob = viewModelScope.launch(Dispatchers.IO) {
                delay(140L)
                if (rememberReadingPositionPref && uri.isNotBlank()) {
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

    // ---- Search with Real Progress & Cancellation (`CAN-SEARCH-001`, `CAN-SEARCH-002`) ----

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

    fun cancelActiveSearch() {
        val wasRunning = searchJob?.isActive == true
        searchJob?.cancel()
        searchJob = null
        _uiState.update { state ->
            state.copy(
                searchState = state.searchState.copy(
                    isSearching = false,
                    wasCancelled = wasRunning
                )
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update {
            it.copy(
                searchState = it.searchState.copy(
                    query = query,
                    isSearching = query.isNotBlank(),
                    wasCancelled = false,
                    scannedPages = 0
                )
            )
        }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update {
                it.copy(
                    searchState = it.searchState.copy(
                        isSearching = false,
                        matches = emptyList(),
                        activeMatchIndex = -1,
                        scannedPages = 0,
                        wasCancelled = false
                    )
                )
            }
            return
        }

        val session = activeSession ?: return
        val extractor = textExtractor
        searchJob = viewModelScope.launch {
            delay(200L)
            try {
                val activeUri = activeWorkingOrSourceUri()
                if (extractor != null && activeUri != null) {
                    extractor.searchDocumentWithProgress(activeUri, query, activePassword).collect { progress ->
                        _uiState.update { state ->
                            val nextIdx = when {
                                progress.matches.isEmpty() -> -1
                                state.searchState.activeMatchIndex in progress.matches.indices -> state.searchState.activeMatchIndex
                                else -> 0
                            }
                            state.copy(
                                searchState = state.searchState.copy(
                                    matches = progress.matches,
                                    activeMatchIndex = nextIdx,
                                    scannedPages = progress.scannedPages,
                                    totalPages = progress.totalPages
                                )
                            )
                        }
                    }
                } else {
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
                }
            } catch (cancel: CancellationException) {
                throw cancel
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

    // ---- Edit Mode, Undo/Redo & Save Integrity ----

    fun setEditMode(enabled: Boolean) {
        if (enabled && !_uiState.value.canEditAnnotationsForDocument) {
            showBanner("This document restricts annotation editing.")
            return
        }
        // Toggling between Edit and Read preserves the working draft cleanly without discarding edits!
        _uiState.update { it.copy(isEditMode = enabled, chromeVisible = true) }
        if (!enabled) {
            editHistoryManager.selectTool(AnnotationTool.NONE)
        } else {
            editHistoryManager.selectTool(AnnotationTool.PEN)
            refreshAnnotationsAndFormsNow()
        }
    }

    fun selectAnnotationTool(tool: AnnotationTool) {
        editHistoryManager.selectTool(tool)
    }

    fun notifyEngineEditState(canUndo: Boolean, canRedo: Boolean, hasUnsavedChanges: Boolean) {
        editHistoryManager.syncFromEngine(canUndo, canRedo, hasUnsavedChanges)
    }

    fun recordEditAction(label: String? = null) {
        editHistoryManager.recordEdit(label)
    }

    fun undoEdit(): Boolean {
        val mgr = draftSessionManager
        if (mgr != null && _uiState.value.editHistory.canUndo) {
            viewModelScope.launch {
                val restored = mgr.undo()
                if (restored != null) {
                    editHistoryManager.syncFromDraft(restored)
                    restored.activeDraftFile?.let { file ->
                        reloadViewerFromDraft(file, actionBanner = restored.lastActionLabel)
                    }
                } else {
                    editHistoryManager.undo()
                }
            }
            return true
        }
        return editHistoryManager.undo()
    }

    fun redoEdit(): Boolean {
        val mgr = draftSessionManager
        if (mgr != null && _uiState.value.editHistory.canRedo) {
            viewModelScope.launch {
                val restored = mgr.redo()
                if (restored != null) {
                    editHistoryManager.syncFromDraft(restored)
                    restored.activeDraftFile?.let { file ->
                        reloadViewerFromDraft(file, actionBanner = restored.lastActionLabel)
                    }
                } else {
                    editHistoryManager.redo()
                }
            }
            return true
        }
        return editHistoryManager.redo()
    }

    fun discardUnsavedEdits() {
        pendingAndroidXWriteHandle = null
        val origUriStr = _uiState.value.uriString
        viewModelScope.launch {
            draftSessionManager?.discardAll()
            editHistoryManager.reset()
            _uiState.update { it.copy(isEditMode = false, activeRenderUriString = origUriStr) }
            if (origUriStr.isNotBlank()) {
                val uri = runCatching { Uri.parse(origUriStr) }.getOrNull()
                if (uri != null) {
                    runCatching {
                        val reloaded = pdfEngine.open(uri, activePassword)
                        val old = activeSession
                        activeSession = reloaded
                        old?.close()
                        renderCache.clear()
                        _uiState.update { it.copy(draftVersion = it.draftVersion + 1) }
                    }
                }
            }
        }
    }

    fun saveCopyToDestination(destinationUri: Uri) {
        val sourceUri = runCatching { Uri.parse(_uiState.value.uriString) }.getOrNull() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(saveState = SaveOperationState.Saving) }
            val draftFile = draftSessionManager?.currentDraftFile()
            val result = if (draftFile != null && draftFile.exists()) {
                saveManager.saveCopyFromFile(draftFile, destinationUri)
            } else {
                saveManager.saveCopyFromUri(sourceUri, destinationUri)
            }
            handleSaveResult(result)
        }
    }

    fun saveEditedCopyWithWriter(
        destinationUri: Uri,
        writeToStaging: suspend (File) -> Unit
    ) {
        editHistoryManager.markDraftAppliedPendingSave()
        viewModelScope.launch {
            _uiState.update { it.copy(saveState = SaveOperationState.Saving) }
            val result = saveManager.saveWithStagedWriter(destinationUri, writeToStaging)
            handleSaveResult(result)
        }
    }

    private suspend fun handleSaveResult(result: PdfSaveResult) {
        when (result) {
            is PdfSaveResult.Success -> {
                val snapshot = draftSessionManager?.markCurrentDraftSavedVerified(result.destinationUri.toString())
                if (snapshot != null) {
                    editHistoryManager.syncFromDraft(snapshot)
                }
                editHistoryManager.markFileSaveVerified()
                val verifiedNote = if (result.destinationReadbackVerified) {
                    "Saved copy verified (readback & strict PDF check passed)."
                } else {
                    "Saved copy verified (staged PDF check passed)."
                }
                _uiState.update {
                    it.copy(
                        lastSavedDestinationUri = result.destinationUri.toString(),
                        editHistory = editHistoryManager.state.value,
                        saveState = SaveOperationState.Success(
                            destinationUri = result.destinationUri,
                            bytesWritten = result.bytesWritten,
                            readbackVerified = result.destinationReadbackVerified
                        ),
                        transientBanner = verifiedNote
                    )
                }
            }
            is PdfSaveResult.Failure -> {
                // Dirty state is intentionally preserved so user edits are never lost on failed save!
                _uiState.update {
                    it.copy(saveState = SaveOperationState.Failure(result.errorKind, result.message))
                }
            }
        }
    }

    /**
     * Returns the best shareable URI (preferring the last verified saved destination when edits
     * were saved so Share/Send-a-copy sends the saved document rather than a stale handle).
     */
    fun shareableUriString(): String {
        val state = _uiState.value
        return state.lastSavedDestinationUri?.takeIf { !state.editHistory.hasUnsavedChanges }
            ?: state.uriString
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
        pageInspectJob?.cancel()
        persistPageJob?.cancel()
        prefetchJob?.cancel()
        inFlightRenders.clear()
        pendingAndroidXWriteHandle = null
        val s1 = activeSession
        val s2 = secondarySession
        val draftMgr = draftSessionManager
        activeSession = null
        secondarySession = null
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            s1?.close()
            s2?.close()
            draftMgr?.discardAll()
        }
    }

    private data class Quadruple<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )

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
                readAloudController = container.readAloudController,
                draftSessionManager = container.draftSessionManager,
                appContext = container.applicationContext
            ) as T
        }
    }
}
