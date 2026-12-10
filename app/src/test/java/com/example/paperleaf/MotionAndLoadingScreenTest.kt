package com.example.paperleaf

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.paperleaf.data.ThemeMode
import com.example.paperleaf.ui.components.BentoPageShimmerPlaceholder
import com.example.paperleaf.ui.components.PaperleafDocumentLoadingView
import com.example.paperleaf.ui.components.PaperleafInlineLoadingCard
import com.example.paperleaf.ui.components.PaperleafSplashLoadingOverlay
import com.example.paperleaf.ui.viewer.ViewerScreen
import com.example.paperleaf.viewmodel.ViewerLoadState
import com.example.paperleaf.viewmodel.ViewerUiState
import com.example.ui.theme.PaperleafTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class MotionAndLoadingScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `PaperleafSplashLoadingOverlay renders page-to-leaf emblem, editorial typography, privacy footer, and dismisses on tap`() {
        var activeTheme by mutableStateOf(ThemeMode.LIGHT)
        var visible by mutableStateOf(true)
        var finishedCount = 0

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            PaperleafTheme(themeMode = activeTheme) {
                PaperleafSplashLoadingOverlay(
                    visible = visible,
                    onFinished = {
                        finishedCount += 1
                        visible = false
                    },
                    autoDismissMillis = null
                )
            }
        }

        // Advance through Leaf -> Page morph cycle in Light Mode
        composeRule.mainClock.advanceTimeBy(1_500L)
        composeRule.onNodeWithTag("paperleaf_splash_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("paperleaf_splash_emblem", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("paperleaf_splash_title", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Paperleaf", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("A little space to read.", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Opening Paperleaf...", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("PRIVATE BY DESIGN", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("paperleaf_splash_progress", useUnmergedTree = true).assertIsDisplayed()

        // Switch to Dark Mode mid-morph and verify full visibility
        activeTheme = ThemeMode.DARK
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.onNodeWithTag("paperleaf_splash_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("paperleaf_splash_emblem", useUnmergedTree = true).assertIsDisplayed()

        // Tap dismisses immediately
        composeRule.onNodeWithTag("paperleaf_splash_loading").performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        assertTrue("Splash overlay must invoke onFinished on tap", finishedCount >= 1)
    }

    @Test
    fun `PaperleafSplashLoadingOverlay transitions immediately when loading completes and respects reduced motion`() {
        var visible by mutableStateOf(true)

        // Default autoAdvance = true also proves reduced-motion mode registers zero infinite animations.
        composeRule.setContent {
            PaperleafTheme(themeMode = ThemeMode.LIGHT) {
                PaperleafSplashLoadingOverlay(
                    visible = visible,
                    onFinished = { visible = false },
                    autoDismissMillis = null,
                    reducedMotionOverride = true
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("paperleaf_splash_loading").assertIsDisplayed()
        composeRule.onNodeWithText("A little space to read.", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("PRIVATE BY DESIGN", useUnmergedTree = true).assertIsDisplayed()

        // Simulate app readiness completing immediately -> overlay exits immediately under reduced motion
        composeRule.runOnIdle { visible = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("paperleaf_splash_loading").assertDoesNotExist()
    }

    @Test
    fun `PaperleafSplashLoadingOverlay auto-dismisses cleanly when optional timeout is configured`() {
        var visible by mutableStateOf(true)
        var finishedCount = 0

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            PaperleafTheme(themeMode = ThemeMode.DARK) {
                PaperleafSplashLoadingOverlay(
                    visible = visible,
                    onFinished = {
                        finishedCount += 1
                        visible = false
                    },
                    autoDismissMillis = 520L
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.onNodeWithTag("paperleaf_splash_loading").assertIsDisplayed()

        composeRule.mainClock.advanceTimeBy(650L)
        composeRule.waitForIdle()
        assertTrue("Splash overlay must auto-dismiss after timeout", finishedCount == 1)
        assertTrue("Visible flag must become false", !visible)
        composeRule.onNodeWithTag("paperleaf_splash_loading").assertDoesNotExist()
    }

    @Test
    fun `PaperleafDocumentLoadingView and ViewerScreen loading state render cleanly in Light and Dark modes`() {
        var activeTheme by mutableStateOf(ThemeMode.LIGHT)

        composeRule.setContent {
            PaperleafTheme(themeMode = activeTheme) {
                ViewerScreen(
                    state = ViewerUiState(
                        uriString = "content://sample/loading.pdf",
                        displayName = "Contract_Draft.pdf",
                        loadState = ViewerLoadState.Loading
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

        listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { mode ->
            composeRule.runOnIdle { activeTheme = mode }
            composeRule.mainClock.advanceTimeBy(300L)
            composeRule.onNodeWithTag("viewer_loading").assertIsDisplayed()
            composeRule.onAllNodesWithText("Contract_Draft.pdf").assertCountEquals(2)
        }
    }

    @Test
    fun `PaperleafDocumentLoadingView, BentoPageShimmerPlaceholder, and PaperleafInlineLoadingCard render cleanly`() {
        var mode by mutableStateOf(0)

        composeRule.setContent {
            PaperleafTheme(themeMode = if (mode == 2) ThemeMode.DARK else ThemeMode.LIGHT) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (mode) {
                        0 -> PaperleafDocumentLoadingView(message = "Opening PDF…", subtitle = "Local storage")
                        1 -> BentoPageShimmerPlaceholder(pageNumber = 3, isDarkPaper = false, isSepiaPaper = true)
                        else -> PaperleafInlineLoadingCard(message = "Merging 4 PDFs offline…")
                    }
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.onNodeWithText("Opening PDF…").assertIsDisplayed()

        composeRule.runOnIdle { mode = 1 }
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.onNodeWithText("Rendering page 3…").assertIsDisplayed()

        composeRule.runOnIdle { mode = 2 }
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.onNodeWithTag("inline_loading_card").assertIsDisplayed()
        composeRule.onNodeWithText("Merging 4 PDFs offline…").assertIsDisplayed()
    }
}
