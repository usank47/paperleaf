package com.example.paperleaf.ui.viewer

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfWriteHandle
import com.example.R
import com.example.paperleaf.data.PageColorFilter
import com.example.paperleaf.data.ReadingMode
import com.example.paperleaf.pdf.AnnotationTool
import com.example.paperleaf.pdf.PdfBackend
import com.example.paperleaf.pdf.PdfPageSize
import com.example.paperleaf.viewmodel.SaveOperationState
import com.example.paperleaf.viewmodel.ViewerLoadState
import com.example.paperleaf.viewmodel.ViewerUiState

@OptIn(ExperimentalPdfApi::class)
@Composable
fun ViewerScreen(
    state: ViewerUiState,
    getPageSize: suspend (Int) -> PdfPageSize?,
    renderPage: suspend (Int, Int) -> Bitmap?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSubmitPassword: (String) -> Unit,
    onPageChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    onToggleBookmark: () -> Unit,
    onAddBookmark: (String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onSearchActiveChange: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchNavigate: (Int) -> Int?,
    onEditModeChange: (Boolean) -> Unit,
    onSelectTool: (AnnotationTool) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRequestSaveCopy: () -> Unit,
    onWriteHandleReady: (PdfWriteHandle) -> Unit,
    onApplyEditsFailed: (Throwable) -> Unit,
    onDiscardUnsaved: () -> Unit,
    onShareDocument: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearBanner: () -> Unit,
    onDismissSaveState: () -> Unit,
    extractPageText: suspend (Int) -> String = { "" },
    getSecondaryPageSize: suspend (Int) -> PdfPageSize? = { null },
    renderSecondaryPage: suspend (Int, Int) -> Bitmap? = { _, _ -> null },
    onSecondaryPageChanged: (Int) -> Unit = {},
    onReadingModeChange: (ReadingMode) -> Unit = {},
    onPageColorFilterChange: (PageColorFilter) -> Unit = {},
    onReflowFontScaleChange: (Float) -> Unit = {},
    onToggleReadAloud: () -> Unit = {},
    onReadAloudRateChange: (Float) -> Unit = {},
    onPrintDocument: () -> Unit = {},
    onSelectTab: (String) -> Unit = {},
    onCloseTab: (String) -> Unit = {},
    onOpenNewTab: () -> Unit = {},
    onRequestSplitCompare: () -> Unit = {},
    onCloseSplitCompare: () -> Unit = {},
    onToggleSplitSync: () -> Unit = {},
    onOpenPageOrganizer: () -> Unit = {},
    onOpenContentEditor: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showJumpDialog by remember { mutableStateOf(false) }
    var showThumbnailsSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showDisplaySheet by remember { mutableStateOf(false) }
    var showCopyTextSheet by remember { mutableStateOf(false) }
    var showDocInfoDialog by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }
    var targetPageToJump by remember { mutableStateOf<Int?>(null) }
    var pendingApplyEditsToken by remember { mutableIntStateOf(0) }

    DisposableEffect(state.keepScreenAwake) {
        val window = (context as? Activity)?.window
        if (state.keepScreenAwake) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(state.transientBanner) {
        state.transientBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onClearBanner()
        }
    }

    val handleExitRequest = {
        when {
            state.searchState.isActive -> onSearchActiveChange(false)
            state.editHistory.hasUnsavedChanges -> showUnsavedDialog = true
            state.isEditMode -> onEditModeChange(false)
            else -> onBack()
        }
    }

    BackHandler(onBack = handleExitRequest)

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Document Canvas / Load States
        when (val load = state.loadState) {
            ViewerLoadState.Idle, ViewerLoadState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("viewer_loading"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.size(12.dp))
                        Text(
                            text = stringResource(R.string.viewer_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is ViewerLoadState.PasswordRequired -> {
                PasswordPromptDialog(
                    wrongAttempt = load.wrongAttempt,
                    onSubmit = onSubmitPassword,
                    onCancel = onBack
                )
            }

            is ViewerLoadState.Error -> {
                ViewerErrorView(
                    errorKind = load.kind,
                    onRetry = onRetry,
                    onReturnHome = onBack
                )
            }

            is ViewerLoadState.Loaded -> {
                val parsedUri = remember(state.uriString) {
                    runCatching { Uri.parse(state.uriString) }.getOrNull()
                }
                if (state.capabilities.backend == PdfBackend.ANDROIDX &&
                    state.isEditMode &&
                    parsedUri != null
                ) {
                    AndroidXPdfCanvasHost(
                        uri = parsedUri,
                        isSearchActive = state.searchState.isActive,
                        isEditMode = state.isEditMode,
                        pendingApplyEditsToken = pendingApplyEditsToken,
                        onWriteHandleReady = onWriteHandleReady,
                        onApplyEditsFailed = onApplyEditsFailed,
                        onFragmentError = { err ->
                            onEditModeChange(false)
                            onShowMessage(
                                "Ink annotation mode could not open (${err.localizedMessage ?: "unsupported"}). You can still edit text/images in Tools → Edit Content."
                            )
                        }
                    )
                } else if (state.splitCompare.isActive) {
                    SplitDualPaneCanvas(
                        state = state,
                        targetPageToJump = targetPageToJump,
                        getPageSize = getPageSize,
                        renderPage = renderPage,
                        extractPageText = extractPageText,
                        getSecondaryPageSize = getSecondaryPageSize,
                        renderSecondaryPage = renderSecondaryPage,
                        onCurrentPageChanged = onPageChanged,
                        onSecondaryPageChanged = onSecondaryPageChanged,
                        onToggleChrome = onToggleChrome,
                        onJumpHandled = { targetPageToJump = null },
                        onToggleSync = onToggleSplitSync,
                        onCloseSplit = onCloseSplitCompare
                    )
                } else {
                    NativePdfScrollCanvas(
                        pageCount = state.pageCount,
                        currentPageIndex = state.currentPageIndex,
                        targetPageToJump = targetPageToJump,
                        pageFitMode = state.pageFitMode,
                        readingMode = state.readingMode,
                        pageColorFilter = state.pageColorFilter,
                        reflowFontScale = state.reflowFontScale,
                        getPageSize = getPageSize,
                        renderPage = renderPage,
                        extractPageText = extractPageText,
                        onCurrentPageChanged = onPageChanged,
                        onToggleChrome = onToggleChrome,
                        onJumpHandled = { targetPageToJump = null }
                    )
                }
            }
        }

        // Top Floating Chrome (with optional Multi-Tab strip)
        AnimatedVisibility(
            visible = state.chromeVisible || state.searchState.isActive || state.isEditMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 4.dp,
                    shadowElevation = 3.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (state.searchState.isActive) {
                            SearchTopBar(
                                query = state.searchState.query,
                                isSearching = state.searchState.isSearching,
                                matchCount = state.searchState.matches.size,
                                activeMatchIndex = state.searchState.activeMatchIndex,
                                onQueryChange = onSearchQueryChange,
                                onPrev = { onSearchNavigate(-1)?.let { targetPageToJump = it } },
                                onNext = { onSearchNavigate(1)?.let { targetPageToJump = it } },
                                onClose = { onSearchActiveChange(false) }
                            )
                        } else {
                            ViewerNormalTopBar(
                                filename = state.displayName.ifBlank { stringResource(R.string.app_name) },
                                isBookmarked = state.isCurrentPageBookmarked,
                                hasUnsavedChanges = state.editHistory.hasUnsavedChanges,
                                overflowExpanded = overflowExpanded,
                                onOverflowExpandedChange = { overflowExpanded = it },
                                onBack = handleExitRequest,
                                onSearchClick = { onSearchActiveChange(true) },
                                onBookmarkClick = onToggleBookmark,
                                onShowDisplaySheet = { showDisplaySheet = true },
                                onShowBookmarksSheet = { showBookmarksSheet = true },
                                onShowThumbnailsSheet = { showThumbnailsSheet = true },
                                onShowCopyTextSheet = { showCopyTextSheet = true },
                                onShowDocInfo = { showDocInfoDialog = true },
                                onPrint = onPrintDocument,
                                onOpenNewTab = onOpenNewTab,
                                onSplitCompare = {
                                    if (state.splitCompare.isActive) onCloseSplitCompare()
                                    else onRequestSplitCompare()
                                },
                                onOpenPageOrganizer = onOpenPageOrganizer,
                                onOpenContentEditor = onOpenContentEditor,
                                onSaveCopy = {
                                    if (state.isEditMode && state.capabilities.backend == PdfBackend.ANDROIDX) {
                                        pendingApplyEditsToken++
                                    } else {
                                        onRequestSaveCopy()
                                    }
                                },
                                onShare = onShareDocument,
                                onOpenTools = onOpenTools,
                                onOpenSettings = onOpenSettings
                            )
                        }

                        if (state.tabs.size > 1 || state.splitCompare.isActive) {
                            HorizontalDivider()
                            ViewerTabStrip(
                                tabs = state.tabs,
                                activeTabId = state.activeTabId,
                                isSplitActive = state.splitCompare.isActive,
                                onSelectTab = onSelectTab,
                                onCloseTab = onCloseTab,
                                onOpenNewTab = onOpenNewTab,
                                onToggleSplit = {
                                    if (state.splitCompare.isActive) onCloseSplitCompare()
                                    else onRequestSplitCompare()
                                }
                            )
                        }

                        if (state.isEditMode && state.capabilities.backend == PdfBackend.ANDROIDX) {
                            HorizontalDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Ink Annotation Mode",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = { pendingApplyEditsToken++ },
                                        modifier = Modifier.testTag("editor_save_copy_button")
                                    ) {
                                        Text(stringResource(R.string.action_save_copy))
                                    }
                                    TextButton(
                                        onClick = { onEditModeChange(false) },
                                        modifier = Modifier.testTag("editor_done_button")
                                    ) {
                                        Text(stringResource(R.string.editor_done))
                                    }
                                }
                            }
                        }

                        if (state.saveState is SaveOperationState.Saving) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        // Compact Floating Read Aloud Status Pill when speaking
        AnimatedVisibility(
            visible = state.readAloudState.isSpeaking,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 78.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 3.dp,
                modifier = Modifier.testTag("read_aloud_active_bar")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Reading page ${state.readAloudState.currentPageIndex + 1} (${state.readAloudState.speechRate}x)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    TextButton(onClick = onToggleReadAloud) {
                        Text("Stop")
                    }
                }
            }
        }

        // Bottom Floating Pill (hidden when AndroidX EditablePdfViewerFragment shows its own bottom Ink palette)
        val usingNativeAndroidXInkBar = state.isEditMode && state.capabilities.backend == PdfBackend.ANDROIDX
        AnimatedVisibility(
            visible = state.loadState is ViewerLoadState.Loaded &&
                !usingNativeAndroidXInkBar &&
                (state.chromeVisible || state.isEditMode),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (state.isEditMode) {
                EditingFloatingToolbar(
                    activeTool = state.editHistory.activeTool,
                    canUndo = state.editHistory.canUndo,
                    canRedo = state.editHistory.canRedo,
                    onSelectTool = onSelectTool,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onSaveCopy = onRequestSaveCopy,
                    onDone = {
                        if (state.editHistory.hasUnsavedChanges) {
                            showUnsavedDialog = true
                        } else {
                            onEditModeChange(false)
                        }
                    }
                )
            } else {
                ReadingFloatingPill(
                    currentPage = state.currentPageIndex,
                    pageCount = state.pageCount,
                    canAnnotate = state.capabilities.canAnnotate,
                    onJumpClick = { showJumpDialog = true },
                    onThumbnailsClick = { showThumbnailsSheet = true },
                    onDisplayClick = { showDisplaySheet = true },
                    onEditClick = { onEditModeChange(true) }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 76.dp)
        )
    }
    }

    if (showJumpDialog && state.pageCount > 0) {
        JumpToPageDialog(
            currentPage = state.currentPageIndex,
            pageCount = state.pageCount,
            onJump = { page -> targetPageToJump = page },
            onDismiss = { showJumpDialog = false }
        )
    }

    if (showThumbnailsSheet && state.pageCount > 0) {
        ThumbnailsBottomSheet(
            pageCount = state.pageCount,
            currentPageIndex = state.currentPageIndex,
            renderThumbnail = renderPage,
            onSelectPage = { page -> targetPageToJump = page },
            onDismiss = { showThumbnailsSheet = false }
        )
    }

    if (showBookmarksSheet) {
        BookmarksAndOutlineSheet(
            outline = state.outline,
            bookmarks = state.bookmarks,
            currentPageIndex = state.currentPageIndex,
            onAddBookmark = onAddBookmark,
            onDeleteBookmark = onDeleteBookmark,
            onSelectPage = { page -> targetPageToJump = page },
            onDismiss = { showBookmarksSheet = false }
        )
    }

    if (showDisplaySheet) {
        ReadingDisplayBottomSheet(
            readingMode = state.readingMode,
            pageColorFilter = state.pageColorFilter,
            reflowFontScale = state.reflowFontScale,
            readAloudState = state.readAloudState,
            onReadingModeChange = onReadingModeChange,
            onPageColorFilterChange = onPageColorFilterChange,
            onReflowFontScaleChange = onReflowFontScaleChange,
            onToggleReadAloud = onToggleReadAloud,
            onReadAloudRateChange = onReadAloudRateChange,
            onPrintPdf = onPrintDocument,
            onOpenCopyTextSheet = { showCopyTextSheet = true },
            onDismiss = { showDisplaySheet = false }
        )
    }

    if (showCopyTextSheet) {
        PageTextCopySheet(
            pageIndex = state.currentPageIndex,
            extractPageText = extractPageText,
            onCopiedNotice = onShowMessage,
            onDismiss = { showCopyTextSheet = false }
        )
    }

    if (showDocInfoDialog) {
        DocumentInfoDialog(
            state = state,
            onDismiss = { showDocInfoDialog = false }
        )
    }

    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            onSaveCopy = {
                showUnsavedDialog = false
                if (state.isEditMode && state.capabilities.backend == PdfBackend.ANDROIDX) {
                    pendingApplyEditsToken++
                } else {
                    onRequestSaveCopy()
                }
            },
            onDiscard = {
                showUnsavedDialog = false
                onDiscardUnsaved()
                onBack()
            },
            onKeepEditing = { showUnsavedDialog = false }
        )
    }

    if (state.saveState is SaveOperationState.Failure) {
        AlertDialog(
            onDismissRequest = onDismissSaveState,
            title = { Text(stringResource(R.string.error_write_failed_title)) },
            text = { Text(stringResource(R.string.error_write_failed_body)) },
            confirmButton = {
                TextButton(onClick = onDismissSaveState) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}

@Composable
private fun SplitDualPaneCanvas(
    state: ViewerUiState,
    targetPageToJump: Int?,
    getPageSize: suspend (Int) -> PdfPageSize?,
    renderPage: suspend (Int, Int) -> Bitmap?,
    extractPageText: suspend (Int) -> String,
    getSecondaryPageSize: suspend (Int) -> PdfPageSize?,
    renderSecondaryPage: suspend (Int, Int) -> Bitmap?,
    onCurrentPageChanged: (Int) -> Unit,
    onSecondaryPageChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    onJumpHandled: () -> Unit,
    onToggleSync: () -> Unit,
    onCloseSplit: () -> Unit
) {
    val split = state.splitCompare
    val secondaryTarget = if (split.syncScroll) state.currentPageIndex else null

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("split_compare_canvas")
    ) {
        val sideBySide = maxWidth >= 600.dp
        if (sideBySide) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NativePdfScrollCanvas(
                        pageCount = state.pageCount,
                        currentPageIndex = state.currentPageIndex,
                        targetPageToJump = targetPageToJump,
                        pageFitMode = state.pageFitMode,
                        readingMode = state.readingMode,
                        pageColorFilter = state.pageColorFilter,
                        reflowFontScale = state.reflowFontScale,
                        getPageSize = getPageSize,
                        renderPage = renderPage,
                        extractPageText = extractPageText,
                        onCurrentPageChanged = onCurrentPageChanged,
                        onToggleChrome = onToggleChrome,
                        onJumpHandled = onJumpHandled
                    )
                }
                VerticalDivider()
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    SplitCompareHeaderBar(
                        splitState = split,
                        onToggleSync = onToggleSync,
                        onCloseSplit = onCloseSplit
                    )
                    if (split.isLoading) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        NativePdfScrollCanvas(
                            pageCount = split.secondaryPageCount,
                            currentPageIndex = split.secondaryPageIndex,
                            targetPageToJump = secondaryTarget,
                            pageFitMode = state.pageFitMode,
                            readingMode = ReadingMode.CONTINUOUS_VERTICAL,
                            pageColorFilter = state.pageColorFilter,
                            getPageSize = getSecondaryPageSize,
                            renderPage = renderSecondaryPage,
                            onCurrentPageChanged = onSecondaryPageChanged,
                            onToggleChrome = onToggleChrome,
                            onJumpHandled = {}
                        )
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    NativePdfScrollCanvas(
                        pageCount = state.pageCount,
                        currentPageIndex = state.currentPageIndex,
                        targetPageToJump = targetPageToJump,
                        pageFitMode = state.pageFitMode,
                        readingMode = state.readingMode,
                        pageColorFilter = state.pageColorFilter,
                        reflowFontScale = state.reflowFontScale,
                        getPageSize = getPageSize,
                        renderPage = renderPage,
                        extractPageText = extractPageText,
                        onCurrentPageChanged = onCurrentPageChanged,
                        onToggleChrome = onToggleChrome,
                        onJumpHandled = onJumpHandled
                    )
                }
                HorizontalDivider()
                SplitCompareHeaderBar(
                    splitState = split,
                    onToggleSync = onToggleSync,
                    onCloseSplit = onCloseSplit
                )
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (split.isLoading) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        NativePdfScrollCanvas(
                            pageCount = split.secondaryPageCount,
                            currentPageIndex = split.secondaryPageIndex,
                            targetPageToJump = secondaryTarget,
                            pageFitMode = state.pageFitMode,
                            readingMode = ReadingMode.CONTINUOUS_VERTICAL,
                            pageColorFilter = state.pageColorFilter,
                            getPageSize = getSecondaryPageSize,
                            renderPage = renderSecondaryPage,
                            onCurrentPageChanged = onSecondaryPageChanged,
                            onToggleChrome = onToggleChrome,
                            onJumpHandled = {}
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerNormalTopBar(
    filename: String,
    isBookmarked: Boolean,
    hasUnsavedChanges: Boolean,
    overflowExpanded: Boolean,
    onOverflowExpandedChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onSearchClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onShowDisplaySheet: () -> Unit,
    onShowBookmarksSheet: () -> Unit,
    onShowThumbnailsSheet: () -> Unit,
    onShowCopyTextSheet: () -> Unit,
    onShowDocInfo: () -> Unit,
    onPrint: () -> Unit,
    onOpenNewTab: () -> Unit,
    onSplitCompare: () -> Unit,
    onOpenPageOrganizer: () -> Unit,
    onOpenContentEditor: () -> Unit,
    onSaveCopy: () -> Unit,
    onShare: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("viewer_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.nav_back)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            val truncatedTitle = remember(filename) {
                com.example.paperleaf.util.Formatters.middleTruncateFilename(filename)
            }
            Text(
                text = truncatedTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (hasUnsavedChanges) {
                Text(
                    text = "Unsaved edits",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        IconButton(
            onClick = onSearchClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("viewer_search_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = stringResource(R.string.viewer_search_hint)
            )
        }

        IconButton(
            onClick = onBookmarkClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("viewer_bookmark_button")
        ) {
            Icon(
                painter = painterResource(
                    if (isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_border
                ),
                contentDescription = stringResource(
                    if (isBookmarked) R.string.action_bookmark_remove else R.string.action_bookmark_add
                ),
                tint = if (isBookmarked) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }

        Box {
            IconButton(
                onClick = { onOverflowExpandedChange(true) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("viewer_overflow_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.action_more_options)
                )
            }

            DropdownMenu(
                expanded = overflowExpanded,
                onDismissRequest = { onOverflowExpandedChange(false) }
            ) {
                DropdownMenuItem(
                    text = { Text("Display, Modes & Read Aloud") },
                    onClick = { onOverflowExpandedChange(false); onShowDisplaySheet() }
                )
                DropdownMenuItem(
                    text = { Text("Open in New Tab") },
                    onClick = { onOverflowExpandedChange(false); onOpenNewTab() }
                )
                DropdownMenuItem(
                    text = { Text("Split-Screen Compare") },
                    onClick = { onOverflowExpandedChange(false); onSplitCompare() }
                )
                DropdownMenuItem(
                    text = { Text("Select / Copy Page Text") },
                    onClick = { onOverflowExpandedChange(false); onShowCopyTextSheet() }
                )
                DropdownMenuItem(
                    text = { Text("Print PDF") },
                    onClick = { onOverflowExpandedChange(false); onPrint() }
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Organize Pages (Rotate / Reorder / Crop)") },
                    onClick = { onOverflowExpandedChange(false); onOpenPageOrganizer() }
                )
                DropdownMenuItem(
                    text = { Text("Edit PDF Content (Text & Images)") },
                    onClick = { onOverflowExpandedChange(false); onOpenContentEditor() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.viewer_bookmarks_and_outline)) },
                    onClick = { onOverflowExpandedChange(false); onShowBookmarksSheet() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.viewer_thumbnails)) },
                    onClick = { onOverflowExpandedChange(false); onShowThumbnailsSheet() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_save_copy)) },
                    onClick = { onOverflowExpandedChange(false); onSaveCopy() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_share)) },
                    onClick = { onOverflowExpandedChange(false); onShare() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.tools_doc_info_title)) },
                    onClick = { onOverflowExpandedChange(false); onShowDocInfo() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_tools)) },
                    onClick = { onOverflowExpandedChange(false); onOpenTools() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_settings)) },
                    onClick = { onOverflowExpandedChange(false); onOpenSettings() }
                )
            }
        }
    }
}

@Composable
private fun SearchTopBar(
    query: String,
    isSearching: Boolean,
    matchCount: Int,
    activeMatchIndex: Int,
    onQueryChange: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    val resultSummary = when {
        query.isBlank() -> ""
        isSearching -> "…"
        matchCount == 0 -> stringResource(R.string.viewer_search_no_matches)
        else -> stringResource(R.string.viewer_search_matches, activeMatchIndex + 1, matchCount)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.viewer_search_hint)) },
            singleLine = true,
            modifier = Modifier
                .weight(1f)
                .testTag("viewer_search_input")
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = resultSummary,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        IconButton(
            onClick = onPrev,
            enabled = matchCount > 0,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("viewer_search_prev")
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowUp,
                contentDescription = stringResource(R.string.viewer_search_prev)
            )
        }
        IconButton(
            onClick = onNext,
            enabled = matchCount > 0,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("viewer_search_next")
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.viewer_search_next)
            )
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("viewer_search_close")
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.action_close)
            )
        }
    }
}

@Composable
private fun ReadingFloatingPill(
    currentPage: Int,
    pageCount: Int,
    canAnnotate: Boolean,
    onJumpClick: () -> Unit,
    onThumbnailsClick: () -> Unit,
    onDisplayClick: () -> Unit,
    onEditClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val pageText = if (pageCount > 0) "${currentPage + 1} / $pageCount" else "—"
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(role = Role.Button, onClick = onJumpClick)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .semantics {
                        contentDescription = "Page ${currentPage + 1} of $pageCount. Tap to jump to page."
                    }
                    .testTag("viewer_page_indicator"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = pageText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            IconButton(
                onClick = onThumbnailsClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("viewer_thumbnails_button")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_grid_view),
                    contentDescription = stringResource(R.string.viewer_thumbnails),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            IconButton(
                onClick = onDisplayClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("viewer_display_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Reading display, modes, and Read Aloud",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            if (canAnnotate) {
                FilledTonalIconButton(
                    onClick = onEditClick,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("viewer_annotate_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.editor_annotate)
                    )
                }
            }
        }
    }
}

@Composable
private fun EditingFloatingToolbar(
    activeTool: AnnotationTool,
    canUndo: Boolean,
    canRedo: Boolean,
    onSelectTool: (AnnotationTool) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSaveCopy: () -> Unit,
    onDone: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = { onSelectTool(AnnotationTool.PEN) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("editor_pen_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.editor_pen),
                    tint = if (activeTool == AnnotationTool.PEN) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = { onSelectTool(AnnotationTool.HIGHLIGHTER) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("editor_highlighter_button")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_highlighter),
                    contentDescription = stringResource(R.string.editor_highlighter),
                    tint = if (activeTool == AnnotationTool.HIGHLIGHTER) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = { onSelectTool(AnnotationTool.ERASER) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("editor_eraser_button")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_eraser),
                    contentDescription = stringResource(R.string.editor_eraser),
                    tint = if (activeTool == AnnotationTool.ERASER) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = onUndo,
                enabled = canUndo,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("editor_undo_button")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_undo),
                    contentDescription = stringResource(R.string.editor_undo)
                )
            }
            IconButton(
                onClick = onRedo,
                enabled = canRedo,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("editor_redo_button")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_redo),
                    contentDescription = stringResource(R.string.editor_redo)
                )
            }
            IconButton(
                onClick = onSaveCopy,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("editor_save_copy_button")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_save),
                    contentDescription = stringResource(R.string.action_save_copy)
                )
            }
            TextButton(
                onClick = onDone,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("editor_done_button")
            ) {
                Text(stringResource(R.string.editor_done))
            }
        }
    }
}
