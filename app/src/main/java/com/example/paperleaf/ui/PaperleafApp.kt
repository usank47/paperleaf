package com.example.paperleaf.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfWriteHandle
import com.example.paperleaf.AppContainer
import com.example.paperleaf.data.SamplePdfProvider
import com.example.paperleaf.data.ThemeMode
import com.example.paperleaf.pdf.PdfPrintHelper
import com.example.paperleaf.ui.home.HomeScreen
import com.example.paperleaf.ui.settings.SettingsScreen
import com.example.paperleaf.ui.tools.ContentEditorScreen
import com.example.paperleaf.ui.tools.DocumentScannerScreen
import com.example.paperleaf.ui.tools.PageOrganizerScreen
import com.example.paperleaf.ui.tools.ToolsScreen
import com.example.paperleaf.ui.viewer.PaperleafEditablePdfFragment
import com.example.paperleaf.ui.viewer.ViewerScreen
import com.example.paperleaf.util.AppApkExporter
import com.example.paperleaf.util.Formatters
import com.example.paperleaf.viewmodel.HomeVM
import com.example.paperleaf.viewmodel.SettingsVM
import com.example.paperleaf.viewmodel.ToolsVM
import com.example.paperleaf.viewmodel.ViewerVM
import com.example.ui.theme.PaperleafTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data object HomeRoute

@Serializable
data class ViewerRoute(val uriString: String)

@Serializable
data object ToolsRoute

@Serializable
data object SettingsRoute

@Serializable
data object PageOrganizerRoute

@Serializable
data object ContentEditorRoute

@Serializable
data object DocumentScannerRoute

@OptIn(ExperimentalPdfApi::class)
@Composable
fun PaperleafApp(
    container: AppContainer,
    incomingUri: Uri?,
    onIncomingUriConsumed: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val coroutineScope = rememberCoroutineScope()

    val homeVm: HomeVM = viewModel(factory = HomeVM.Factory(container))
    val viewerVm: ViewerVM = viewModel(factory = ViewerVM.Factory(container))
    val settingsVm: SettingsVM = viewModel(factory = SettingsVM.Factory(container))
    val toolsVm: ToolsVM = viewModel(factory = ToolsVM.Factory(container))

    val homeState by homeVm.uiState.collectAsStateWithLifecycle()
    val viewerState by viewerVm.uiState.collectAsStateWithLifecycle()
    val settingsState by settingsVm.uiState.collectAsStateWithLifecycle()
    val toolsState by toolsVm.state.collectAsStateWithLifecycle()

    var pendingWriteHandle by remember { mutableStateOf<PdfWriteHandle?>(null) }
    var pendingPdfCreateAction by remember { mutableStateOf<((Uri) -> Unit)?>(null) }
    var pendingTextExportAction by remember { mutableStateOf<((Uri) -> Unit)?>(null) }
    var pendingHtmlExportAction by remember { mutableStateOf<((Uri) -> Unit)?>(null) }
    var pendingSingleImageTarget by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var pendingOpenMode by remember { mutableStateOf("VIEW") } // VIEW, NEW_TAB, SPLIT

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            when (pendingOpenMode) {
                "NEW_TAB" -> viewerVm.openDocument(uri.toString(), forceReload = true, openAsNewTab = true)
                "SPLIT" -> viewerVm.startSplitCompare(uri.toString())
                else -> navController.navigate(ViewerRoute(uri.toString())) { launchSingleTop = true }
            }
        }
        pendingOpenMode = "VIEW"
    }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destinationUri: Uri? ->
        val customAction = pendingPdfCreateAction
        pendingPdfCreateAction = null
        val handle = pendingWriteHandle
        pendingWriteHandle = null
        if (destinationUri != null) {
            when {
                customAction != null -> customAction(destinationUri)
                handle != null -> viewerVm.saveEditedCopyWithWriter(destinationUri) { stagingFile ->
                    PaperleafEditablePdfFragment.writeHandleToStagingFile(handle, stagingFile)
                }
                else -> viewerVm.saveCopyToDestination(destinationUri)
            }
        }
    }

    val createTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { dest ->
        val act = pendingTextExportAction
        pendingTextExportAction = null
        if (dest != null && act != null) act(dest)
    }

    val createHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { dest ->
        val act = pendingHtmlExportAction
        pendingHtmlExportAction = null
        if (dest != null && act != null) act(dest)
    }

    val createApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(AppApkExporter.MIME_TYPE_APK)
    ) { destinationUri: Uri? ->
        if (destinationUri != null) {
            settingsVm.saveApkToDevice(destinationUri)
        }
    }

    val mergePdfsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.size >= 2) {
            pendingPdfCreateAction = { dest -> toolsVm.runMergePdfs(uris, dest) }
            createPdfLauncher.launch("Paperleaf_Merged.pdf")
        } else if (uris.isNotEmpty()) {
            viewerVm.showBanner("Select at least 2 PDF files to merge.")
        }
    }

    // Zero-permission Android Photo Picker for Images -> PDF
    val multiImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            pendingPdfCreateAction = { dest -> toolsVm.runImagesToPdf(uris, dest) }
            createPdfLauncher.launch("Paperleaf_Images.pdf")
        }
    }

    // Zero-permission Android Photo Picker for in-place Embedded Image Replacement
    val singleImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { replacementUri: Uri? ->
        val target = pendingSingleImageTarget
        pendingSingleImageTarget = null
        val srcUri = runCatching { Uri.parse(viewerState.uriString) }.getOrNull()
        if (replacementUri != null && target != null && srcUri != null) {
            pendingPdfCreateAction = { dest ->
                toolsVm.runReplaceEmbeddedImage(
                    source = srcUri,
                    destination = dest,
                    pageIndex = target.first,
                    imageResourceName = target.second,
                    replacementImageUri = replacementUri,
                    password = viewerVm.currentPasswordForTools()
                )
            }
            createPdfLauncher.launch(Formatters.suggestCopyFilename(viewerState.displayName))
        }
    }

    fun launchSavePdf(suggestedName: String, action: (Uri) -> Unit) {
        pendingPdfCreateAction = action
        createPdfLauncher.launch(suggestedName)
    }

    LaunchedEffect(incomingUri) {
        if (incomingUri != null) {
            navController.navigate(ViewerRoute(incomingUri.toString())) { launchSingleTop = true }
            onIncomingUriConsumed()
        }
    }

    LaunchedEffect(settingsState.preferences.themeMode) {
        val targetNightMode = when (settingsState.preferences.themeMode) {
            ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        }
        if (AppCompatDelegate.getDefaultNightMode() != targetNightMode) {
            AppCompatDelegate.setDefaultNightMode(targetNightMode)
        }
    }

    PaperleafTheme(themeMode = settingsState.preferences.themeMode) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            NavHost(
                navController = navController,
                startDestination = HomeRoute
            ) {
            composable<HomeRoute> {
                HomeScreen(
                    state = homeState,
                    onOpenPdfPicker = {
                        pendingOpenMode = "VIEW"
                        openPdfLauncher.launch(arrayOf("application/pdf"))
                    },
                    onOpenSamplePdf = {
                        coroutineScope.launch {
                            val sampleUri = SamplePdfProvider.getOrCreateSampleUri(context)
                            navController.navigate(ViewerRoute(sampleUri.toString())) { launchSingleTop = true }
                        }
                    },
                    onOpenRecent = { doc ->
                        navController.navigate(ViewerRoute(doc.uriString)) { launchSingleTop = true }
                    },
                    onShareRecent = { doc ->
                        runCatching { Uri.parse(doc.uriString) }.getOrNull()?.let { uri ->
                            sharePdfUri(context, uri, doc.displayName)
                        }
                    },
                    onRemoveRecent = homeVm::removeRecent,
                    onOpenTools = { navController.navigate(ToolsRoute) },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onRefreshRecents = homeVm::refreshAndPruneRecents,
                    onDismissPrunedNotice = homeVm::dismissPrunedNotice,
                    canShareRecent = homeVm::canShare
                )
            }

            composable<ViewerRoute> { backStackEntry ->
                val uriArg = backStackEntry.arguments?.getString("uriString").orEmpty()
                LaunchedEffect(uriArg) {
                    if (uriArg.isNotBlank()) {
                        viewerVm.openDocument(uriArg)
                    }
                }

                ViewerScreen(
                    state = viewerState,
                    getPageSize = viewerVm::getPageSize,
                    renderPage = viewerVm::renderPageCached,
                    extractPageText = viewerVm::extractPageText,
                    getSecondaryPageSize = viewerVm::getSecondaryPageSize,
                    renderSecondaryPage = viewerVm::renderSecondaryPageCached,
                    onSecondaryPageChanged = viewerVm::onSecondaryPageChanged,
                    onBack = { navController.popBackStack() },
                    onRetry = viewerVm::retryOpen,
                    onSubmitPassword = viewerVm::submitPassword,
                    onPageChanged = { page -> viewerVm.onPageChanged(page) },
                    onToggleChrome = viewerVm::toggleChrome,
                    onToggleBookmark = { viewerVm.toggleBookmarkCurrentPage() },
                    onAddBookmark = { label -> viewerVm.toggleBookmarkCurrentPage(customLabel = label) },
                    onDeleteBookmark = viewerVm::deleteBookmark,
                    onSearchActiveChange = viewerVm::setSearchActive,
                    onSearchQueryChange = viewerVm::updateSearchQuery,
                    onSearchNavigate = viewerVm::navigateSearchMatch,
                    onEditModeChange = viewerVm::setEditMode,
                    onSelectTool = viewerVm::selectAnnotationTool,
                    onUndo = { viewerVm.undoEdit() },
                    onRedo = { viewerVm.redoEdit() },
                    onReadingModeChange = viewerVm::setReadingMode,
                    onPageColorFilterChange = viewerVm::setPageColorFilter,
                    onReflowFontScaleChange = viewerVm::setReflowFontScale,
                    onToggleReadAloud = viewerVm::toggleReadAloudCurrentPage,
                    onReadAloudRateChange = viewerVm::setReadAloudRate,
                    onPrintDocument = {
                        runCatching { Uri.parse(viewerState.uriString) }.getOrNull()?.let { uri ->
                            if (!PdfPrintHelper.printPdf(context, uri, viewerState.displayName)) {
                                viewerVm.showBanner("Android Print Service is unavailable on this device.")
                            }
                        }
                    },
                    onSelectTab = viewerVm::switchTab,
                    onCloseTab = viewerVm::closeTab,
                    onOpenNewTab = {
                        pendingOpenMode = "NEW_TAB"
                        openPdfLauncher.launch(arrayOf("application/pdf"))
                    },
                    onRequestSplitCompare = {
                        pendingOpenMode = "SPLIT"
                        openPdfLauncher.launch(arrayOf("application/pdf"))
                    },
                    onCloseSplitCompare = viewerVm::closeSplitCompare,
                    onToggleSplitSync = viewerVm::toggleSyncSplitScroll,
                    onOpenPageOrganizer = {
                        toolsVm.clearLastCreated()
                        navController.navigate(PageOrganizerRoute)
                    },
                    onOpenContentEditor = {
                        toolsVm.clearLastCreated()
                        navController.navigate(ContentEditorRoute)
                    },
                    onRequestSaveCopy = {
                        pendingPdfCreateAction = null
                        pendingWriteHandle = null
                        createPdfLauncher.launch(Formatters.suggestCopyFilename(viewerState.displayName))
                    },
                    onWriteHandleReady = { handle ->
                        pendingPdfCreateAction = null
                        pendingWriteHandle = handle
                        createPdfLauncher.launch(Formatters.suggestCopyFilename(viewerState.displayName))
                    },
                    onApplyEditsFailed = {
                        viewerVm.showBanner("Could not prepare edits for saving. Original PDF is untouched.")
                    },
                    onDiscardUnsaved = viewerVm::discardUnsavedEdits,
                    onShareDocument = {
                        runCatching { Uri.parse(viewerState.uriString) }.getOrNull()?.let { uri ->
                            sharePdfUri(context, uri, viewerState.displayName)
                        }
                    },
                    onOpenTools = { navController.navigate(ToolsRoute) },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onClearBanner = viewerVm::clearBanner,
                    onDismissSaveState = viewerVm::dismissSaveState,
                    onShowMessage = viewerVm::showBanner
                )
            }

            composable<ToolsRoute> {
                val activeUri = runCatching { Uri.parse(viewerState.uriString) }.getOrNull()
                    ?.takeIf { viewerState.uriString.isNotBlank() }
                val hasActiveDoc = activeUri != null
                val docPass = viewerVm.currentPasswordForTools()

                ToolsScreen(
                    state = settingsState,
                    activeDocumentName = viewerState.displayName.takeIf { hasActiveDoc && it.isNotBlank() },
                    activePageCount = viewerState.pageCount,
                    toolsState = toolsState,
                    onBack = { navController.popBackStack() },
                    onOpenPdf = {
                        pendingOpenMode = "VIEW"
                        openPdfLauncher.launch(arrayOf("application/pdf"))
                    },
                    onSaveActiveCopy = if (hasActiveDoc) {
                        {
                            pendingPdfCreateAction = null
                            pendingWriteHandle = null
                            createPdfLauncher.launch(Formatters.suggestCopyFilename(viewerState.displayName))
                        }
                    } else null,
                    onShareActiveDocument = if (activeUri != null) {
                        { sharePdfUri(context, activeUri, viewerState.displayName) }
                    } else null,
                    onClearTempCache = settingsVm::clearTemporaryCache,
                    onDismissStatus = settingsVm::dismissStatusMessage,
                    onOpenPageOrganizer = if (hasActiveDoc) {
                        {
                            toolsVm.clearLastCreated()
                            navController.navigate(PageOrganizerRoute)
                        }
                    } else null,
                    onOpenContentEditor = if (hasActiveDoc) {
                        {
                            toolsVm.clearLastCreated()
                            navController.navigate(ContentEditorRoute)
                        }
                    } else null,
                    onOpenDocumentScanner = {
                        toolsVm.clearLastCreated()
                        navController.navigate(DocumentScannerRoute)
                    },
                    onPickImagesToPdf = {
                        multiImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onMergePdfsClick = { mergePdfsPicker.launch(arrayOf("application/pdf")) },
                    onSplitRangeSubmit = if (activeUri != null) {
                        { fromIdx, toIdx ->
                            launchSavePdf("Split_${viewerState.displayName.ifBlank { "document.pdf" }}") { dest ->
                                toolsVm.runSplitPdfRange(activeUri, dest, fromIdx, toIdx, docPass)
                            }
                        }
                    } else null,
                    onCompressSubmit = if (activeUri != null) {
                        { level ->
                            launchSavePdf("Compressed_${viewerState.displayName.ifBlank { "document.pdf" }}") { dest ->
                                toolsVm.runCompressPdf(activeUri, dest, level, docPass)
                            }
                        }
                    } else null,
                    onEncryptSubmit = if (activeUri != null) {
                        { userPass, ownerPass, allowPrint, allowCopy ->
                            launchSavePdf("Protected_${viewerState.displayName.ifBlank { "document.pdf" }}") { dest ->
                                toolsVm.runEncryptPdf(activeUri, dest, userPass, ownerPass, allowPrint, allowCopy, docPass)
                            }
                        }
                    } else null,
                    onUnlockSubmit = if (activeUri != null) {
                        { currentPass ->
                            launchSavePdf("Unlocked_${viewerState.displayName.ifBlank { "document.pdf" }}") { dest ->
                                toolsVm.runRemovePassword(activeUri, dest, currentPass)
                            }
                        }
                    } else null,
                    onExportImagesSubmit = if (activeUri != null) {
                        { fmt -> toolsVm.runExportPagesToImages(activeUri, emptyList(), fmt) }
                    } else null,
                    onExportTextSubmit = if (activeUri != null) {
                        { asHtml ->
                            val base = viewerState.displayName.removeSuffix(".pdf").ifBlank { "document" }
                            if (asHtml) {
                                pendingHtmlExportAction = { dest ->
                                    toolsVm.runExportTextDocument(activeUri, dest, asHtml = true, password = docPass)
                                }
                                createHtmlLauncher.launch("$base.html")
                            } else {
                                pendingTextExportAction = { dest ->
                                    toolsVm.runExportTextDocument(activeUri, dest, asHtml = false, password = docPass)
                                }
                                createTxtLauncher.launch("$base.txt")
                            }
                        }
                    } else null,
                    onRunOfflineOcr = if (activeUri != null) {
                        {
                            launchSavePdf("Searchable_${viewerState.displayName.ifBlank { "document.pdf" }}") { dest ->
                                toolsVm.runOfflineOcr(activeUri, dest, docPass)
                            }
                        }
                    } else null,
                    onPrintActive = if (activeUri != null) {
                        { PdfPrintHelper.printPdf(context, activeUri, viewerState.displayName) }
                    } else null,
                    onOpenLastCreatedPdf = {
                        toolsState.lastCreatedPdfUri?.let { uri ->
                            navController.navigate(ViewerRoute(uri.toString())) { launchSingleTop = true }
                        }
                    },
                    onShareExportedImages = {
                        shareImageFiles(context, toolsState.lastExportedImages)
                    },
                    onDismissToolsStatus = toolsVm::dismissStatus
                )
            }

            composable<PageOrganizerRoute> {
                val srcUri = runCatching { Uri.parse(viewerState.uriString) }.getOrNull()
                val docPass = viewerVm.currentPasswordForTools()
                PageOrganizerScreen(
                    documentName = viewerState.displayName,
                    pageCount = viewerState.pageCount,
                    toolsState = toolsState,
                    renderThumbnail = viewerVm::renderPageCached,
                    onBack = { navController.popBackStack() },
                    onRotateSelected = { pages ->
                        if (srcUri != null) {
                            launchSavePdf("Rotated_${viewerState.displayName}") { dest ->
                                toolsVm.runRotatePages(srcUri, dest, pages, 90, docPass)
                            }
                        }
                    },
                    onSaveReordered = { order ->
                        if (srcUri != null) {
                            launchSavePdf("Reordered_${viewerState.displayName}") { dest ->
                                toolsVm.runReorderPages(srcUri, dest, order, docPass)
                            }
                        }
                    },
                    onDeleteSelected = { pages ->
                        if (srcUri != null) {
                            launchSavePdf("Trimmed_${viewerState.displayName}") { dest ->
                                toolsVm.runDeletePages(srcUri, dest, pages, docPass)
                            }
                        }
                    },
                    onDuplicateSelected = { pages ->
                        if (srcUri != null) {
                            launchSavePdf("Duplicated_${viewerState.displayName}") { dest ->
                                toolsVm.runDuplicatePages(srcUri, dest, pages, docPass)
                            }
                        }
                    },
                    onInsertBlankAfter = { afterIdx ->
                        if (srcUri != null) {
                            launchSavePdf("Updated_${viewerState.displayName}") { dest ->
                                toolsVm.runInsertBlankPage(srcUri, dest, afterIdx, docPass)
                            }
                        }
                    },
                    onCropSelected = { pages ->
                        if (srcUri != null) {
                            launchSavePdf("Cropped_${viewerState.displayName}") { dest ->
                                toolsVm.runCropPages(srcUri, dest, pages, 24f, docPass)
                            }
                        }
                    },
                    onExtractSelected = { pages ->
                        if (srcUri != null) {
                            launchSavePdf("Extracted_${viewerState.displayName}") { dest ->
                                toolsVm.runExtractPages(srcUri, dest, pages, docPass)
                            }
                        }
                    },
                    onOpenResultPdf = {
                        toolsState.lastCreatedPdfUri?.let { uri ->
                            navController.navigate(ViewerRoute(uri.toString())) { launchSingleTop = true }
                        }
                    },
                    onDismissStatus = toolsVm::dismissStatus
                )
            }

            composable<ContentEditorRoute> {
                val srcUri = runCatching { Uri.parse(viewerState.uriString) }.getOrNull()
                val docPass = viewerVm.currentPasswordForTools()
                ContentEditorScreen(
                    documentName = viewerState.displayName,
                    pageCount = viewerState.pageCount.coerceAtLeast(1),
                    initialPageIndex = viewerState.currentPageIndex,
                    toolsState = toolsState,
                    onBack = { navController.popBackStack() },
                    onInspectPage = { pageIdx ->
                        if (srcUri != null) {
                            toolsVm.inspectPageContent(srcUri, pageIdx, docPass)
                        }
                    },
                    onReplaceStreamText = { pageIdx, find, replace ->
                        if (srcUri != null) {
                            launchSavePdf("Edited_${viewerState.displayName}") { dest ->
                                toolsVm.runReplaceTextInStream(srcUri, dest, pageIdx, find, replace, docPass)
                            }
                        }
                    },
                    onAddNativeText = { pageIdx, text, fontSize, yFrac ->
                        if (srcUri != null) {
                            launchSavePdf("Edited_${viewerState.displayName}") { dest ->
                                toolsVm.runAddNativeText(srcUri, dest, pageIdx, text, 0.1f, yFrac, fontSize, docPass)
                            }
                        }
                    },
                    onReplaceEmbeddedImage = { pageIdx, resName ->
                        pendingSingleImageTarget = pageIdx to resName
                        singleImagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onOpenResultPdf = {
                        toolsState.lastCreatedPdfUri?.let { uri ->
                            navController.navigate(ViewerRoute(uri.toString())) { launchSingleTop = true }
                        }
                    },
                    onDismissStatus = toolsVm::dismissStatus
                )
            }

            composable<DocumentScannerRoute> {
                DocumentScannerScreen(
                    toolsState = toolsState,
                    onBack = { navController.popBackStack() },
                    onSaveScannedPages = { bitmaps: List<Bitmap> ->
                        // Copy bitmaps defensively so they survive the SAF destination picker
                        val copies = bitmaps.map { it.copy(Bitmap.Config.ARGB_8888, false) }
                        launchSavePdf("Paperleaf_Scan.pdf") { dest ->
                            toolsVm.runBitmapsToPdf(copies, dest) { createdUri ->
                                copies.forEach { if (!it.isRecycled) it.recycle() }
                                navController.navigate(ViewerRoute(createdUri.toString())) { launchSingleTop = true }
                            }
                        }
                    }
                )
            }

            composable<SettingsRoute> {
                SettingsScreen(
                    state = settingsState,
                    onBack = { navController.popBackStack() },
                    onThemeChange = settingsVm::setThemeMode,
                    onPageFitChange = settingsVm::setDefaultPageFit,
                    onKeepAwakeChange = settingsVm::setKeepScreenAwake,
                    onRememberPositionChange = settingsVm::setRememberReadingPosition,
                    onClearRecents = settingsVm::clearRecents,
                    onClearTempCache = settingsVm::clearTemporaryCache,
                    onDismissStatus = settingsVm::dismissStatusMessage,
                    onShareAppApk = {
                        settingsVm.prepareApkForSharing { apkUri, fileName ->
                            shareApkUri(context, apkUri, fileName)
                        }
                    },
                    onSaveAppApk = {
                        createApkLauncher.launch(AppApkExporter.suggestedApkFileName())
                    }
                )
            }
        }
        }
    }
}

private fun sharePdfUri(context: Context, uri: Uri, title: String) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(shareIntent, title))
    }
}

private fun shareImageFiles(context: Context, files: List<File>) {
    if (files.isEmpty()) return
    val authority = "${context.packageName}.fileprovider"
    val uris = ArrayList<Uri>(
        files.mapNotNull { file ->
            runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrNull()
        }
    )
    if (uris.isEmpty()) return
    val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "image/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share Exported PDF Pages"))
    }
}

private fun shareApkUri(context: Context, apkUri: Uri, fileName: String) {
    runCatching {
        context.startActivity(AppApkExporter.buildShareApkIntent(apkUri, fileName))
    }
}
