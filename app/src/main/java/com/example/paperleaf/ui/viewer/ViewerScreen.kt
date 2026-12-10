package com.example.paperleaf.ui.viewer

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfWriteHandle
import com.example.R
import com.example.paperleaf.data.PageColorFilter
import com.example.paperleaf.data.ReadingMode
import com.example.paperleaf.pdf.AnnotationTool
import com.example.paperleaf.pdf.FreeTextStyle
import com.example.paperleaf.pdf.NormRect
import com.example.paperleaf.pdf.NormalizedPoint
import com.example.paperleaf.pdf.PdfBackend
import com.example.paperleaf.pdf.PdfPageSize
import com.example.paperleaf.pdf.ShapeKind
import com.example.paperleaf.pdf.TextMarkupKind
import androidx.compose.foundation.shape.CircleShape
import com.example.paperleaf.ui.components.BentoBadgeTone
import com.example.paperleaf.ui.components.BentoHeaderIconButton
import com.example.paperleaf.ui.components.BentoMotionDefaults
import com.example.paperleaf.ui.components.BentoPillBadge
import com.example.paperleaf.ui.components.BentoPrimaryPillButton
import com.example.paperleaf.ui.components.PaperleafDocumentLoadingView
import com.example.paperleaf.ui.components.bentoPressScale
import com.example.ui.theme.BentoMonoStyle
import com.example.ui.theme.bentoCardColor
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
    onPrefetchAdjacent: (Int, Int) -> Unit = { _, _ -> },
    extractPageText: suspend (Int) -> String = { "" },
    getSecondaryPageSize: suspend (Int) -> PdfPageSize? = { null },
    renderSecondaryPage: suspend (Int, Int) -> Bitmap? = { _, _ -> null },
    onSecondaryPageChanged: (Int) -> Unit = {},
    onReadingModeChange: (ReadingMode) -> Unit = {},
    onPageColorFilterChange: (PageColorFilter) -> Unit = {},
    onReflowFontScaleChange: (Float) -> Unit = {},
    onReflowLineSpacingChange: (Float) -> Unit = {},
    onResetReflowTypography: () -> Unit = {},
    onToggleReadAloud: () -> Unit = {},
    onReadAloudRateChange: (Float) -> Unit = {},
    onSelectReadAloudVoice: (String) -> Unit = {},
    onPreloadTtsVoices: () -> Unit = {},
    onCancelSearch: () -> Unit = {},
    onRefreshAnnotationsAndForms: () -> Unit = {},
    onAddInk: (List<List<NormalizedPoint>>, Triple<Float, Float, Float>, Float, Float, Boolean) -> Unit = { _, _, _, _, _ -> },
    onAddMarkup: (TextMarkupKind, String, Triple<Float, Float, Float>, Float, String?) -> Unit = { _, _, _, _, _ -> },
    onAddMarkupWithQuads: (TextMarkupKind, FloatArray, Triple<Float, Float, Float>, Float, String?) -> Unit = { _, _, _, _, _ -> },
    onAddShape: (ShapeKind, NormalizedPoint, NormalizedPoint, Triple<Float, Float, Float>, Float, Float) -> Unit = { _, _, _, _, _, _ -> },
    onAddFreeText: (NormRect, String, FreeTextStyle) -> Unit = { _, _, _ -> },
    onUpdateFreeText: (String, String, FreeTextStyle) -> Unit = { _, _, _ -> },
    onMoveOrResizeAnnotation: (String, NormRect) -> Unit = { _, _ -> },
    onReplaceTextOnPage: (String, String) -> Unit = { _, _ -> },
    onRequestInsertImage: (NormRect) -> Unit = {},
    onRequestReplaceImage: (String) -> Unit = {},
    onTransformImage: (String, Int, NormRect) -> Unit = { _, _, _ -> },
    onDeleteImage: (String, Int) -> Unit = { _, _ -> },
    onAddStickyNote: (Float, Float, String, Triple<Float, Float, Float>) -> Unit = { _, _, _, _ -> },
    onUpdateInk: (String, Float, Float, Float, Triple<Float, Float, Float>?, Float?, Float?) -> Unit = { _, _, _, _, _, _, _ -> },
    onUpdateMarkupStyle: (String, Triple<Float, Float, Float>?, Float?) -> Unit = { _, _, _ -> },
    onSetNote: (String, String) -> Unit = { _, _ -> },
    onClearNoteOnly: (String) -> Unit = {},
    onDeleteAnnotation: (String) -> Unit = {},
    onSetFormText: (String, String) -> Unit = { _, _ -> },
    onSetFormCheckbox: (String, Boolean) -> Unit = { _, _ -> },
    onSetFormDropdown: (String, String) -> Unit = { _, _ -> },
    onResetFormField: (String) -> Unit = {},
    onResetFormAll: () -> Unit = {},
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
    var showAnnotationsSheet by remember { mutableStateOf(false) }
    var showFormsSheet by remember { mutableStateOf(false) }
    var showLinksSheet by remember { mutableStateOf(false) }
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
            !state.chromeVisible -> onToggleChrome()
            state.isEditMode -> onEditModeChange(false) // Preserves dirty draft cleanly
            state.editHistory.hasUnsavedChanges -> showUnsavedDialog = true
            else -> onBack()
        }
    }

    BackHandler(onBack = handleExitRequest)

    Surface(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    keyEvent.isCtrlPressed && keyEvent.key == Key.F -> {
                        onSearchActiveChange(true)
                        true
                    }
                    keyEvent.key == Key.Escape -> {
                        handleExitRequest()
                        true
                    }
                    keyEvent.key == Key.PageDown && state.currentPageIndex < state.pageCount - 1 -> {
                        targetPageToJump = state.currentPageIndex + 1
                        true
                    }
                    keyEvent.key == Key.PageUp && state.currentPageIndex > 0 -> {
                        targetPageToJump = state.currentPageIndex - 1
                        true
                    }
                    state.searchState.isActive && keyEvent.key == Key.Enter -> {
                        val delta = if (keyEvent.isShiftPressed) -1 else 1
                        onSearchNavigate(delta)?.let { targetPageToJump = it }
                        true
                    }
                    else -> false
                }
            },
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Document Canvas / Load States
        when (val load = state.loadState) {
            ViewerLoadState.Idle, ViewerLoadState.Loading -> {
                PaperleafDocumentLoadingView(
                    message = stringResource(R.string.viewer_loading),
                    subtitle = state.displayName.takeIf { it.isNotBlank() } ?: "Preparing pages offline",
                    modifier = Modifier.testTag("viewer_loading")
                )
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
                if (state.isEditMode) {
                    InteractiveEditPageCanvas(
                        pageIndex = state.currentPageIndex,
                        pageCount = state.pageCount,
                        draftVersion = state.draftVersion,
                        activeTool = state.editHistory.activeTool,
                        pageColorFilter = state.pageColorFilter,
                        pageGeometry = state.pageGeometry,
                        isMutatingDocument = state.isMutatingDocument,
                        formSuggestionsEnabled = state.formSuggestionsEnabled,
                        formSuggestions = state.formSuggestionHistory,
                        getPageSize = getPageSize,
                        renderPage = renderPage,
                        onPageChanged = onPageChanged,
                        onAddInk = onAddInk,
                        onAddMarkupWithQuads = onAddMarkupWithQuads,
                        onAddShape = onAddShape,
                        onAddStickyNote = onAddStickyNote,
                        onAddFreeText = onAddFreeText,
                        onUpdateFreeText = onUpdateFreeText,
                        onMoveOrResizeAnnotation = onMoveOrResizeAnnotation,
                        onUpdateInkStyle = { id, rgb, widthPt, op ->
                            onUpdateInk(id, 0f, 0f, 1f, rgb, widthPt, op)
                        },
                        onUpdateMarkupStyle = { id, rgb, op ->
                            onUpdateMarkupStyle(id, rgb, op)
                        },
                        onSetNote = onSetNote,
                        onDeleteAnnotation = onDeleteAnnotation,
                        onReplaceTextOnPage = onReplaceTextOnPage,
                        onRequestInsertImage = onRequestInsertImage,
                        onRequestReplaceImage = onRequestReplaceImage,
                        onTransformImage = onTransformImage,
                        onDeleteImage = onDeleteImage,
                        onSetFormText = onSetFormText,
                        onSetFormCheckbox = onSetFormCheckbox,
                        onSetFormDropdown = onSetFormDropdown,
                        onResetFormField = onResetFormField,
                        onResetFormAll = onResetFormAll,
                        onShowMessage = onShowMessage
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
                        reflowLineSpacing = state.reflowLineSpacing,
                        draftVersion = state.draftVersion,
                        getPageSize = getPageSize,
                        renderPage = renderPage,
                        extractPageText = extractPageText,
                        onCurrentPageChanged = onPageChanged,
                        onToggleChrome = onToggleChrome,
                        onJumpHandled = { targetPageToJump = null },
                        onPrefetchAdjacent = onPrefetchAdjacent
                    )
                }
            }
        }

        // Top Floating Chrome (with optional Multi-Tab strip)
        AnimatedVisibility(
            visible = state.chromeVisible || state.searchState.isActive || state.isEditMode,
            enter = BentoMotionDefaults.topBarEnter(),
            exit = BentoMotionDefaults.topBarExit(),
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
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .animateContentSize(animationSpec = tween(200)),
                    shape = RoundedCornerShape(18.dp),
                    color = bentoCardColor(),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 0.dp,
                    shadowElevation = 3.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (state.searchState.isActive) {
                            SearchTopBar(
                                query = state.searchState.query,
                                isSearching = state.searchState.isSearching,
                                scannedPages = state.searchState.scannedPages,
                                totalPages = state.searchState.totalPages,
                                wasCancelled = state.searchState.wasCancelled,
                                matchCount = state.searchState.matches.size,
                                activeMatchIndex = state.searchState.activeMatchIndex,
                                onQueryChange = onSearchQueryChange,
                                onCancelSearch = onCancelSearch,
                                onPrev = { onSearchNavigate(-1)?.let { targetPageToJump = it } },
                                onNext = { onSearchNavigate(1)?.let { targetPageToJump = it } },
                                onClose = { onSearchActiveChange(false) }
                            )
                        } else {
                            ViewerNormalTopBar(
                                filename = state.displayName.ifBlank { stringResource(R.string.app_name) },
                                currentPage = state.currentPageIndex,
                                pageCount = state.pageCount,
                                isBookmarked = state.isCurrentPageBookmarked,
                                hasUnsavedChanges = state.editHistory.hasUnsavedChanges,
                                hasFormFields = state.documentPermissions.hasAcroForm || state.formInspection.fields.isNotEmpty(),
                                pageLinkCount = state.currentPageLinks.size,
                                canPrint = state.documentPermissions.canPrint,
                                canExtractText = state.documentPermissions.canExtractContent,
                                overflowExpanded = overflowExpanded,
                                onOverflowExpandedChange = { overflowExpanded = it },
                                onBack = handleExitRequest,
                                onSearchClick = { onSearchActiveChange(true) },
                                onBookmarkClick = onToggleBookmark,
                                onShowDisplaySheet = {
                                    onPreloadTtsVoices()
                                    showDisplaySheet = true
                                },
                                onShowBookmarksSheet = { showBookmarksSheet = true },
                                onShowThumbnailsSheet = { showThumbnailsSheet = true },
                                onShowCopyTextSheet = { showCopyTextSheet = true },
                                onShowAnnotationsSheet = {
                                    onRefreshAnnotationsAndForms()
                                    showAnnotationsSheet = true
                                },
                                onShowFormsSheet = {
                                    onRefreshAnnotationsAndForms()
                                    showFormsSheet = true
                                },
                                onShowLinksSheet = { showLinksSheet = true },
                                onShowDocInfo = { showDocInfoDialog = true },
                                onPrint = onPrintDocument,
                                onOpenNewTab = onOpenNewTab,
                                onSplitCompare = {
                                    if (state.splitCompare.isActive) onCloseSplitCompare()
                                    else onRequestSplitCompare()
                                },
                                onOpenPageOrganizer = onOpenPageOrganizer,
                                onOpenContentEditor = onOpenContentEditor,
                                onSaveCopy = onRequestSaveCopy,
                                onShare = onShareDocument,
                                onOpenTools = onOpenTools,
                                onOpenSettings = onOpenSettings
                            )
                        }

                        if (state.tabs.size > 1 || state.splitCompare.isActive) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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

                        if (state.isEditMode) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BentoPillBadge(
                                    text = if (state.editHistory.hasUnsavedChanges) "Unsaved" else "Direct Edit",
                                    tone = if (state.editHistory.hasUnsavedChanges) BentoBadgeTone.INDIGO else BentoBadgeTone.EMERALD
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        onClick = onUndo,
                                        enabled = state.editHistory.canUndo,
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(38.dp)
                                            .testTag("editor_undo_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_undo),
                                                contentDescription = stringResource(R.string.editor_undo),
                                                tint = if (state.editHistory.canUndo) {
                                                    MaterialTheme.colorScheme.onSurface
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = onRedo,
                                        enabled = state.editHistory.canRedo,
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(38.dp)
                                            .testTag("editor_redo_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_redo),
                                                contentDescription = stringResource(R.string.editor_redo),
                                                tint = if (state.editHistory.canRedo) {
                                                    MaterialTheme.colorScheme.onSurface
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = onRequestSaveCopy,
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("editor_save_copy_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_save),
                                                contentDescription = stringResource(R.string.action_save_copy),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text("Save", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                    Surface(
                                        onClick = { onEditModeChange(false) },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("editor_done_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.editor_done),
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (state.saveState is SaveOperationState.Saving) {
                            LinearProgressIndicator(
                                color = MaterialTheme.colorScheme.secondary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Compact Floating Read Aloud Status Pill when speaking
        AnimatedVisibility(
            visible = state.readAloudState.isSpeaking,
            enter = BentoMotionDefaults.popScaleEnter(),
            exit = BentoMotionDefaults.popScaleExit(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 82.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                shadowElevation = 4.dp,
                modifier = Modifier.testTag("read_aloud_active_bar")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Reading p.${state.readAloudState.currentPageIndex + 1} (${state.readAloudState.speechRate}x)",
                        style = BentoMonoStyle,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Surface(
                        onClick = onToggleReadAloud,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Text(
                            text = "Stop",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Bottom Floating Pill / Direct On-Page Acrobat-Style Edit Tool Dock
        AnimatedVisibility(
            visible = state.loadState is ViewerLoadState.Loaded &&
                (state.chromeVisible || state.isEditMode),
            enter = BentoMotionDefaults.bottomBarEnter(),
            exit = BentoMotionDefaults.bottomBarExit(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            AnimatedContent(
                targetState = state.isEditMode,
                transitionSpec = {
                    (fadeIn(tween(180)) + BentoMotionDefaults.popScaleEnter()) togetherWith
                        (fadeOut(tween(140)))
                },
                label = "viewer_bottom_dock_mode"
            ) { editing ->
                if (editing) {
                    EditingFloatingToolbar(
                        activeTool = state.editHistory.activeTool,
                        onSelectTool = onSelectTool
                    )
                } else {
                    ReadingFloatingPill(
                        currentPage = state.currentPageIndex,
                        pageCount = state.pageCount,
                        canAnnotate = state.canEditAnnotationsForDocument,
                        onJumpClick = { showJumpDialog = true },
                        onThumbnailsClick = { showThumbnailsSheet = true },
                        onDisplayClick = {
                            onPreloadTtsVoices()
                            showDisplaySheet = true
                        },
                        onEditClick = {
                            onEditModeChange(true)
                        }
                    )
                }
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
            reflowLineSpacing = state.reflowLineSpacing,
            readAloudState = state.readAloudState,
            onReadingModeChange = onReadingModeChange,
            onPageColorFilterChange = onPageColorFilterChange,
            onReflowFontScaleChange = onReflowFontScaleChange,
            onReflowLineSpacingChange = onReflowLineSpacingChange,
            onResetReflowTypography = onResetReflowTypography,
            onToggleReadAloud = onToggleReadAloud,
            onReadAloudRateChange = onReadAloudRateChange,
            onSelectReadAloudVoice = onSelectReadAloudVoice,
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

    if (showAnnotationsSheet) {
        AnnotationsStudioSheet(
            pageIndex = state.currentPageIndex,
            annotations = state.currentPageAnnotations,
            canUndo = state.editHistory.canUndo,
            canRedo = state.editHistory.canRedo,
            authorName = state.annotationAuthorName,
            onAddInk = onAddInk,
            onAddMarkup = onAddMarkup,
            onAddStickyNote = onAddStickyNote,
            onUpdateInk = onUpdateInk,
            onUpdateMarkupStyle = onUpdateMarkupStyle,
            onSetNote = onSetNote,
            onClearNoteOnly = onClearNoteOnly,
            onDeleteAnnotation = onDeleteAnnotation,
            onUndo = onUndo,
            onRedo = onRedo,
            onSaveCopy = {
                showAnnotationsSheet = false
                onRequestSaveCopy()
            },
            onCopiedNotice = onShowMessage,
            onDismiss = { showAnnotationsSheet = false }
        )
    }

    if (showFormsSheet) {
        AcroFormFillerSheet(
            inspection = state.formInspection,
            formSuggestionsEnabled = state.formSuggestionsEnabled,
            formSuggestions = state.formSuggestionHistory,
            canUndo = state.editHistory.canUndo,
            canRedo = state.editHistory.canRedo,
            onSetText = onSetFormText,
            onSetCheckbox = onSetFormCheckbox,
            onSetDropdown = onSetFormDropdown,
            onResetField = onResetFormField,
            onResetAll = onResetFormAll,
            onUndo = onUndo,
            onRedo = onRedo,
            onSaveCopy = {
                showFormsSheet = false
                onRequestSaveCopy()
            },
            onDismiss = { showFormsSheet = false }
        )
    }

    if (showLinksSheet) {
        PageLinksSheet(
            pageIndex = state.currentPageIndex,
            links = state.currentPageLinks,
            onNavigateToPage = { page -> targetPageToJump = page },
            onDismiss = { showLinksSheet = false }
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
                onRequestSaveCopy()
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
                        PaperleafDocumentLoadingView(
                            message = "Loading comparison PDF…",
                            subtitle = split.secondaryDisplayName.takeIf { it.isNotBlank() }
                        )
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
                        PaperleafDocumentLoadingView(
                            message = "Loading comparison PDF…",
                            subtitle = split.secondaryDisplayName.takeIf { it.isNotBlank() }
                        )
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
    currentPage: Int,
    pageCount: Int,
    isBookmarked: Boolean,
    hasUnsavedChanges: Boolean,
    hasFormFields: Boolean,
    pageLinkCount: Int,
    canPrint: Boolean,
    canExtractText: Boolean,
    overflowExpanded: Boolean,
    onOverflowExpandedChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onSearchClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onShowDisplaySheet: () -> Unit,
    onShowBookmarksSheet: () -> Unit,
    onShowThumbnailsSheet: () -> Unit,
    onShowCopyTextSheet: () -> Unit,
    onShowAnnotationsSheet: () -> Unit,
    onShowFormsSheet: () -> Unit,
    onShowLinksSheet: () -> Unit,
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
            .padding(horizontal = 6.dp, vertical = 4.dp),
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
                contentDescription = stringResource(R.string.nav_back),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            val truncatedTitle = remember(filename) {
                com.example.paperleaf.util.Formatters.middleTruncateFilename(filename)
            }
            Text(
                text = truncatedTitle,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                if (pageCount > 0) append("Page ${currentPage + 1} / $pageCount")
                if (hasUnsavedChanges) {
                    if (isNotEmpty()) append(" · ")
                    append("Unsaved edits")
                }
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = BentoMonoStyle,
                    color = if (hasUnsavedChanges) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                contentDescription = stringResource(R.string.viewer_search_hint),
                tint = MaterialTheme.colorScheme.onSurface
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
                    MaterialTheme.colorScheme.secondary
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
                    text = { Text("Annotations & Notes Studio") },
                    onClick = { onOverflowExpandedChange(false); onShowAnnotationsSheet() }
                )
                DropdownMenuItem(
                    text = { Text(if (hasFormFields) "Fill Interactive Form Fields" else "Inspect Form Fields") },
                    onClick = { onOverflowExpandedChange(false); onShowFormsSheet() }
                )
                if (pageLinkCount > 0) {
                    DropdownMenuItem(
                        text = { Text("Internal Links on Page ($pageLinkCount)") },
                        onClick = { onOverflowExpandedChange(false); onShowLinksSheet() }
                    )
                }
                HorizontalDivider()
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
                if (canExtractText) {
                    DropdownMenuItem(
                        text = { Text("Select / Copy Page Text") },
                        onClick = { onOverflowExpandedChange(false); onShowCopyTextSheet() }
                    )
                }
                if (canPrint) {
                    DropdownMenuItem(
                        text = { Text("Print PDF") },
                        onClick = { onOverflowExpandedChange(false); onPrint() }
                    )
                }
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
    scannedPages: Int,
    totalPages: Int,
    wasCancelled: Boolean,
    matchCount: Int,
    activeMatchIndex: Int,
    onQueryChange: (String) -> Unit,
    onCancelSearch: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    val resultSummary = when {
        query.isBlank() -> ""
        isSearching && totalPages > 0 -> "$scannedPages/$totalPages"
        isSearching -> "…"
        wasCancelled -> "$matchCount (stopped)"
        matchCount == 0 -> stringResource(R.string.viewer_search_no_matches)
        else -> stringResource(R.string.viewer_search_matches, activeMatchIndex + 1, matchCount)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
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
            if (isSearching) {
                TextButton(
                    onClick = onCancelSearch,
                    modifier = Modifier.testTag("viewer_search_cancel")
                ) {
                    Text("Stop")
                }
            }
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
        if (isSearching) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = bentoCardColor(),
        contentColor = cs.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, cs.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val pageText = if (pageCount > 0) "${currentPage + 1} / $pageCount" else "—"
            Surface(
                onClick = onJumpClick,
                shape = CircleShape,
                color = cs.surfaceContainer,
                contentColor = cs.onSurface,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .semantics {
                        contentDescription = "Page ${currentPage + 1} of $pageCount. Tap to jump to page."
                    }
                    .testTag("viewer_page_indicator")
            ) {
                Text(
                    text = pageText,
                    style = BentoMonoStyle,
                    color = cs.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }

            Surface(
                onClick = onThumbnailsClick,
                shape = CircleShape,
                color = cs.surfaceContainer,
                contentColor = cs.onSurface,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(42.dp)
                    .testTag("viewer_thumbnails_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_grid_view),
                        contentDescription = stringResource(R.string.viewer_thumbnails),
                        tint = cs.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Surface(
                onClick = onDisplayClick,
                shape = CircleShape,
                color = cs.surfaceContainer,
                contentColor = cs.onSurface,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(42.dp)
                    .testTag("viewer_display_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Reading display, modes, and Read Aloud",
                        tint = cs.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (canAnnotate) {
                Surface(
                    onClick = onEditClick,
                    shape = CircleShape,
                    color = cs.primary,
                    contentColor = cs.onPrimary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("viewer_annotate_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = stringResource(R.string.editor_annotate),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Edit",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

private data class DirectEditToolChip(
    val tool: AnnotationTool,
    val label: String,
    val tag: String
)

private val DIRECT_EDIT_TOOLS = listOf(
    DirectEditToolChip(AnnotationTool.SELECT, "Select", "editor_select_button"),
    DirectEditToolChip(AnnotationTool.PEN, "Draw", "editor_pen_button"),
    DirectEditToolChip(AnnotationTool.HIGHLIGHTER, "Highlight", "editor_highlighter_button"),
    DirectEditToolChip(AnnotationTool.UNDERLINE, "Underline", "editor_underline_button"),
    DirectEditToolChip(AnnotationTool.STRIKEOUT, "Strike", "editor_strikeout_button"),
    DirectEditToolChip(AnnotationTool.SHAPE_ARROW, "Arrow", "editor_arrow_button"),
    DirectEditToolChip(AnnotationTool.SHAPE_RECT, "Rect", "editor_rect_button"),
    DirectEditToolChip(AnnotationTool.SHAPE_CIRCLE, "Circle", "editor_circle_button"),
    DirectEditToolChip(AnnotationTool.STICKY_NOTE, "Note", "editor_note_button"),
    DirectEditToolChip(AnnotationTool.FREE_TEXT, "Text Box", "editor_freetext_button"),
    DirectEditToolChip(AnnotationTool.EDIT_TEXT, "Edit Text", "editor_edit_text_button"),
    DirectEditToolChip(AnnotationTool.EDIT_IMAGE, "Images", "editor_edit_image_button"),
    DirectEditToolChip(AnnotationTool.FORMS, "Forms", "editor_forms_button"),
    DirectEditToolChip(AnnotationTool.ERASER, "Eraser", "editor_eraser_button")
)

@Composable
private fun EditingFloatingToolbar(
    activeTool: AnnotationTool,
    onSelectTool: (AnnotationTool) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = bentoCardColor(),
        contentColor = cs.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, cs.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DIRECT_EDIT_TOOLS.forEach { chip ->
                val selected = activeTool == chip.tool
                val interactionSource = remember { MutableInteractionSource() }
                val bg by animateColorAsState(
                    targetValue = if (selected) cs.primary else cs.surfaceContainer,
                    animationSpec = tween(180),
                    label = "edit_chip_bg"
                )
                val fg by animateColorAsState(
                    targetValue = if (selected) cs.onPrimary else cs.onSurface,
                    animationSpec = tween(180),
                    label = "edit_chip_fg"
                )
                Surface(
                    onClick = { onSelectTool(chip.tool) },
                    interactionSource = interactionSource,
                    shape = CircleShape,
                    color = bg,
                    contentColor = fg,
                    modifier = Modifier
                        .bentoPressScale(interactionSource, pressedScale = 0.94f)
                        .minimumInteractiveComponentSize()
                        .testTag(chip.tag)
                ) {
                    Text(
                        text = chip.label,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

