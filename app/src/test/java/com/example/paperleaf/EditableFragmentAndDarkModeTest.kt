package com.example.paperleaf

import android.net.Uri
import android.widget.FrameLayout
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.fragment.app.commitNow
import com.example.MainActivity
import com.example.paperleaf.data.PageColorFilter
import com.example.paperleaf.data.ThemeMode
import com.example.paperleaf.pdf.PdfBackend
import com.example.paperleaf.pdf.PdfCapabilities
import com.example.paperleaf.ui.viewer.PaperleafEditablePdfFragment
import com.example.paperleaf.ui.viewer.ViewerScreen
import com.example.paperleaf.viewmodel.ViewerLoadState
import com.example.paperleaf.viewmodel.ViewerUiState
import com.example.ui.theme.PaperleafTheme
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EditableFragmentAndDarkModeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `PaperleafEditablePdfFragment inflates cleanly inside MainActivity Material3 theme and does not crash when editing enabled before document loads`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        val containerId = android.view.View.generateViewId()
        val container = FrameLayout(activity).apply { id = containerId }
        activity.setContentView(container)

        var capturedError: Throwable? = null
        val fragment = PaperleafEditablePdfFragment().apply {
            onDocumentLoadErrorCallback = { capturedError = it }
        }
        activity.supportFragmentManager.commitNow {
            add(containerId, fragment, "editable_pdf_test")
        }

        assertNotNull("Fragment view must inflate cleanly under Theme.Paperleaf", fragment.view)
        // On JVM Robolectric, libink.so isn't present so onViewCreated reports UnsatisfiedLinkError
        // gracefully instead of crashing; crucially, XML inflation must NOT fail with InflateException.
        if (capturedError != null) {
            assertTrue(
                "Only native JNI unavailability is expected on JVM, not theme InflateException: $capturedError",
                capturedError is UnsatisfiedLinkError
            )
        }

        // Calling setEditingEnabled(true) before onLoadDocumentSuccess must defer safely without crashing
        fragment.setEditingEnabled(true)
        fragment.setSearchVisible(true)
        fragment.loadUriIfChanged(Uri.parse("content://com.aistudio.paperleaf.k7m2vx.fileprovider/paperleaf_samples/sample.pdf"))
        assertTrue(fragment.isAdded)

        controller.pause().stop().destroy()
    }

    @Test
    fun `ViewerScreen renders crisp dark mode floating bars and edit pencil button`() {
        composeRule.setContent {
            PaperleafTheme(themeMode = ThemeMode.DARK) {
                ViewerScreen(
                    state = ViewerUiState(
                        uriString = "content://sample/dark.pdf",
                        displayName = "DarkModeGuide.pdf",
                        pageCount = 5,
                        currentPageIndex = 0,
                        pageColorFilter = PageColorFilter.NIGHT_INVERTED,
                        loadState = ViewerLoadState.Loaded(
                            info = com.example.paperleaf.pdf.PdfDocumentInfo(
                                pageCount = 5,
                                backend = PdfBackend.NATIVE_RENDERER
                            )
                        ),
                        capabilities = PdfCapabilities(
                            backend = PdfBackend.NATIVE_RENDERER,
                            sdkInt = 34,
                            sExtensionVersion = 13,
                            canAnnotate = true
                        )
                    ),
                    getPageSize = { null },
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

        composeRule.onNodeWithTag("viewer_back_button").assertIsDisplayed()
        composeRule.onNodeWithTag("viewer_page_indicator").assertIsDisplayed()
        composeRule.onNodeWithTag("viewer_annotate_button").assertIsDisplayed()
    }
}
