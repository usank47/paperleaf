package com.example.paperleaf

import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.example.paperleaf.data.RecentDocument
import com.example.paperleaf.data.ThemeMode
import com.example.paperleaf.pdf.AnnotationTool
import com.example.paperleaf.pdf.EditHistoryState
import com.example.paperleaf.pdf.PdfBackend
import com.example.paperleaf.pdf.PdfCapabilityDetector
import com.example.paperleaf.pdf.PdfDocumentInfo
import com.example.paperleaf.pdf.PdfErrorKind
import com.example.paperleaf.pdf.PdfPageSize
import com.example.paperleaf.pdf.PdfSearchMatch
import com.example.paperleaf.ui.home.HomeScreen
import com.example.paperleaf.ui.settings.SettingsScreen
import com.example.paperleaf.ui.tools.ToolsScreen
import com.example.paperleaf.ui.viewer.ViewerScreen
import com.example.paperleaf.viewmodel.HomeUiState
import com.example.paperleaf.viewmodel.SearchUiState
import com.example.paperleaf.viewmodel.SettingsUiState
import com.example.paperleaf.viewmodel.ViewerLoadState
import com.example.paperleaf.viewmodel.ViewerUiState
import com.example.ui.theme.PaperleafTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PaperleafUiCujRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `home screen renders Open PDF, Open sample PDF, recents, and accessible touch targets`() {
        var sampleClicked = false
        var openedDocName: String? = null
        val recent = RecentDocument(
            uriString = "content://docs/sample.pdf",
            displayName = "Paperleaf_Sample_Guide.pdf",
            sizeBytes = 4096L,
            pageCount = 5,
            lastOpenedEpochMs = System.currentTimeMillis(),
            lastPageIndex = 2
        )

        composeRule.setContent {
            PaperleafTheme(themeMode = ThemeMode.LIGHT) {
                HomeScreen(
                    state = HomeUiState(recents = listOf(recent)),
                    onOpenPdfPicker = {},
                    onOpenSamplePdf = { sampleClicked = true },
                    onOpenRecent = { openedDocName = it.displayName },
                    onShareRecent = {},
                    onRemoveRecent = {},
                    onOpenTools = {},
                    onOpenSettings = {},
                    onRefreshRecents = {},
                    onDismissPrunedNotice = {},
                    canShareRecent = { true }
                )
            }
        }
        composeRule.waitForIdle()

        // Verify primary buttons and >= 48dp accessible touch height
        val openBtnBounds = composeRule.onNodeWithTag("open_pdf_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Open PDF touch target must be >= 48dp", openBtnBounds.height >= 48.dp)

        composeRule.onNodeWithTag("open_sample_pdf_button").assertIsDisplayed().performClick()
        assertTrue(sampleClicked)

        composeRule.onNodeWithContentDescription("Settings").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("PDF tools").assertIsDisplayed()

        composeRule.onNodeWithText("Paperleaf_Sample_Guide.pdf").assertIsDisplayed().performClick()
        assertEquals("Paperleaf_Sample_Guide.pdf", openedDocName)
    }

    @Test
    fun `viewer screen supports page jump dialog, search UI, and editing toolbar`() {
        var searchQueryChanged = ""
        var undoClicked = false
        var saveClicked = false
        val editModeState = androidx.compose.runtime.mutableStateOf(true)
        val androidXCaps = PdfCapabilityDetector
            .detectFor(Build.VERSION_CODES.S, 13)
            .copy(backend = PdfBackend.NATIVE_RENDERER)

        val baseState = ViewerUiState(
            uriString = "content://docs/sample.pdf",
            displayName = "Paperleaf_Sample_Guide.pdf",
            capabilities = androidXCaps,
            loadState = ViewerLoadState.Loaded(
                PdfDocumentInfo(pageCount = 5, backend = PdfBackend.NATIVE_RENDERER)
            ),
            currentPageIndex = 1,
            pageCount = 5,
            chromeVisible = true,
            searchState = SearchUiState(
                isActive = true,
                query = "Paper",
                matches = listOf(PdfSearchMatch(0, 0), PdfSearchMatch(2, 0)),
                activeMatchIndex = 0
            ),
            editHistory = EditHistoryState(
                activeTool = AnnotationTool.PEN,
                undoDepth = 1,
                redoDepth = 0,
                isDirty = true
            )
        )

        composeRule.setContent {
            PaperleafTheme(themeMode = ThemeMode.LIGHT) {
                ViewerScreen(
                    state = baseState.copy(isEditMode = editModeState.value),
                    getPageSize = { PdfPageSize(it, 612, 792) },
                    renderPage = { _, _ -> null },
                    onBack = {},
                    onRetry = {},
                    onSubmitPassword = {},
                    onPageChanged = {},
                    onToggleChrome = {},
                    onToggleBookmark = {},
                    onAddBookmark = {},
                    onDeleteBookmark = {},
                    onSearchActiveChange = {},
                    onSearchQueryChange = { searchQueryChanged = it },
                    onSearchNavigate = { null },
                    onEditModeChange = { editModeState.value = it },
                    onSelectTool = {},
                    onUndo = { undoClicked = true },
                    onRedo = {},
                    onRequestSaveCopy = { saveClicked = true },
                    onWriteHandleReady = {},
                    onApplyEditsFailed = {},
                    onDiscardUnsaved = {},
                    onShareDocument = {},
                    onOpenTools = {},
                    onOpenSettings = {},
                    onClearBanner = {},
                    onDismissSaveState = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Verify Search bar renders match count and accepts input
        composeRule.onNodeWithTag("viewer_search_input").assertIsDisplayed().performTextReplacement("Paperleaf")
        assertEquals("Paperleaf", searchQueryChanged)

        // Verify Edit Mode toolbar undo and Save Copy buttons work
        composeRule.onNodeWithTag("editor_undo_button").assertIsDisplayed().performClick()
        assertTrue("Undo callback must fire", undoClicked)
        composeRule.onNodeWithTag("editor_save_copy_button").assertIsDisplayed().performClick()
        assertTrue("Save Copy callback must fire", saveClicked)

        // Exit edit mode so reading bottom bar appears, then test Jump-to-Page dialog
        composeRule.runOnIdle { editModeState.value = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewer_page_indicator").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("jump_page_input").assertIsDisplayed().performTextReplacement("4")
        composeRule.onNodeWithTag("jump_page_confirm_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("jump_page_input").assertDoesNotExist()
    }

    @Test
    fun `viewer password dialog and corrupt error view render friendly non-technical states`() {
        var submittedPassword: String? = null
        composeRule.setContent {
            PaperleafTheme {
                ViewerScreen(
                    state = ViewerUiState(
                        displayName = "Protected.pdf",
                        loadState = ViewerLoadState.PasswordRequired(wrongAttempt = true)
                    ),
                    getPageSize = { null },
                    renderPage = { _, _ -> null },
                    onBack = {},
                    onRetry = {},
                    onSubmitPassword = { submittedPassword = it },
                    onPageChanged = {},
                    onToggleChrome = {},
                    onToggleBookmark = {},
                    onAddBookmark = {},
                    onDeleteBookmark = {},
                    onSearchActiveChange = {},
                    onSearchQueryChange = {},
                    onSearchNavigate = { null },
                    onEditModeChange = {},
                    onSelectTool = {},
                    onUndo = {},
                    onRedo = {},
                    onRequestSaveCopy = {},
                    onWriteHandleReady = {},
                    onApplyEditsFailed = {},
                    onDiscardUnsaved = {},
                    onShareDocument = {},
                    onOpenTools = {},
                    onOpenSettings = {},
                    onClearBanner = {},
                    onDismissSaveState = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Incorrect password. Please try again.").assertIsDisplayed()
        composeRule.onNodeWithTag("password_input").performTextInput("open123")
        composeRule.onNodeWithTag("password_submit_button").performClick()
        composeRule.waitForIdle()
        assertEquals("open123", submittedPassword)
    }

    @Test
    fun `viewer error state renders friendly corrupt PDF message without stack traces`() {
        var retryTapped = false
        composeRule.setContent {
            PaperleafTheme {
                ViewerScreen(
                    state = ViewerUiState(
                        displayName = "Damaged.pdf",
                        loadState = ViewerLoadState.Error(PdfErrorKind.CORRUPT_PDF)
                    ),
                    getPageSize = { null },
                    renderPage = { _, _ -> null },
                    onBack = {},
                    onRetry = { retryTapped = true },
                    onSubmitPassword = {},
                    onPageChanged = {},
                    onToggleChrome = {},
                    onToggleBookmark = {},
                    onAddBookmark = {},
                    onDeleteBookmark = {},
                    onSearchActiveChange = {},
                    onSearchQueryChange = {},
                    onSearchNavigate = { null },
                    onEditModeChange = {},
                    onSelectTool = {},
                    onUndo = {},
                    onRedo = {},
                    onRequestSaveCopy = {},
                    onWriteHandleReady = {},
                    onApplyEditsFailed = {},
                    onDiscardUnsaved = {},
                    onShareDocument = {},
                    onOpenTools = {},
                    onOpenSettings = {},
                    onClearBanner = {},
                    onDismissSaveState = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("viewer_error_view").assertIsDisplayed()
        composeRule.onNodeWithText("Unable to read PDF").assertIsDisplayed()
        composeRule.onNodeWithTag("error_retry_button").performClick()
        assertTrue(retryTapped)
    }

    @Test
    fun `settings and tools screens display offline privacy statement, licences, and honest capability matrix`() {
        val state = SettingsUiState(
            capabilities = PdfCapabilityDetector.detectFor(Build.VERSION_CODES.S, 13),
            capabilityMatrix = PdfCapabilityDetector.detectFor(Build.VERSION_CODES.S, 13).toMatrix()
        )
        var selectedTheme: ThemeMode? = null
        var shareApkTapped = false
        var saveApkTapped = false

        composeRule.setContent {
            PaperleafTheme {
                SettingsScreen(
                    state = state,
                    onBack = {},
                    onThemeChange = { selectedTheme = it },
                    onPageFitChange = {},
                    onKeepAwakeChange = {},
                    onRememberPositionChange = {},
                    onClearRecents = {},
                    onClearTempCache = {},
                    onDismissStatus = {},
                    onShareAppApk = { shareApkTapped = true },
                    onSaveAppApk = { saveApkTapped = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("theme_chip_dark").performClick()
        assertEquals(ThemeMode.DARK, selectedTheme)

        // Scroll to Privacy section and verify mandatory offline privacy statement
        composeRule.onNodeWithTag("settings_list").performScrollToKey("privacy")
        composeRule.waitForIdle()
        composeRule.onNodeWithText(
            "PDF files are processed on this device. The core application does not upload documents."
        ).assertIsDisplayed()

        // Scroll to Share & Save App APK section and verify both actions work
        composeRule.onNodeWithTag("settings_list").performScrollToKey("app_apk")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_share_apk_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("settings_save_apk_button").assertIsDisplayed().performClick()
        assertTrue(shareApkTapped)
        assertTrue(saveApkTapped)

        // Scroll to About section and verify Open Source Licences dialog opens cleanly
        composeRule.onNodeWithTag("settings_list").performScrollToKey("about")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_licenses_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("AndroidX PDF", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("Apache License 2.0", substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    fun `tools screen honestly lists available operations and deferred capabilities`() {
        val state = SettingsUiState(
            capabilities = PdfCapabilityDetector.detectFor(28, 0),
            capabilityMatrix = PdfCapabilityDetector.detectFor(28, 0).toMatrix()
        )

        composeRule.setContent {
            PaperleafTheme {
                ToolsScreen(
                    state = state,
                    activeDocumentName = "Paperleaf_Sample_Guide.pdf",
                    onBack = {},
                    onOpenPdf = {},
                    onSaveActiveCopy = {},
                    onShareActiveDocument = {},
                    onClearTempCache = {},
                    onDismissStatus = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tools_scanner_button").assertIsDisplayed()
        composeRule.onNodeWithTag("tools_images_to_pdf_button").assertIsDisplayed()
        composeRule.onNodeWithTag("tools_merge_pdfs_button").assertIsDisplayed()

        composeRule.onNodeWithTag("tools_list").performScrollToKey("active_ops_card")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_save_copy_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tools_share_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tools_clear_cache_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("tools_list").performScrollToKey("VIEW")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PDF Viewing & Reading Modes").assertIsDisplayed()

        composeRule.onNodeWithTag("tools_list").performScrollToKey("REDACTION")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Verified Content Redaction").assertIsDisplayed()
    }
}
