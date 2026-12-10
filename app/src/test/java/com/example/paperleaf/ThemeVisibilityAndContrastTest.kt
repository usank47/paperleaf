package com.example.paperleaf

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.paperleaf.data.PageColorFilter
import com.example.paperleaf.data.RecentDocument
import com.example.paperleaf.data.ThemeMode
import com.example.paperleaf.data.UserPreferences
import com.example.paperleaf.pdf.AnnotationTool
import com.example.paperleaf.pdf.EditHistoryState
import com.example.paperleaf.pdf.PdfBackend
import com.example.paperleaf.pdf.PdfCapabilities
import com.example.paperleaf.pdf.PdfDocumentInfo
import com.example.paperleaf.ui.home.HomeScreen
import com.example.paperleaf.ui.settings.SettingsScreen
import com.example.paperleaf.ui.tools.ContentEditorScreen
import com.example.paperleaf.ui.tools.PageOrganizerScreen
import com.example.paperleaf.ui.tools.ToolsScreen
import com.example.paperleaf.ui.viewer.ViewerScreen
import com.example.paperleaf.viewmodel.HomeUiState
import com.example.paperleaf.viewmodel.SettingsUiState
import com.example.paperleaf.viewmodel.ToolsOperationState
import com.example.paperleaf.viewmodel.ViewerLoadState
import com.example.paperleaf.viewmodel.ViewerUiState
import com.example.ui.theme.BentoCoral
import com.example.ui.theme.BentoDarkError
import com.example.ui.theme.BentoDarkSecondary
import com.example.ui.theme.BentoHeroWashEndDark
import com.example.ui.theme.BentoHeroWashEndLight
import com.example.ui.theme.BentoHeroWashStartDark
import com.example.ui.theme.BentoHeroWashStartLight
import com.example.ui.theme.BentoIndigo
import com.example.ui.theme.DarkBentoInkColorScheme
import com.example.ui.theme.LightBentoInkColorScheme
import com.example.ui.theme.PaperleafTheme
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Exhaustive Light & Dark Mode visibility and WCAG 2.1 contrast verification suite.
 * Verifies every ColorScheme pair, hero gradient wash, paper-overlay accent pair,
 * and renders all core screens across both ThemeMode.LIGHT and ThemeMode.DARK.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ThemeVisibilityAndContrastTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `Light Bento Ink palette passes WCAG AA contrast across all text, badges, accents, and hero washes`() {
        assertSchemeContrast("Light", LightBentoInkColorScheme, cardSurface = LightBentoInkColorScheme.surfaceContainerLowest)

        // Hero card gradient washes against primary & secondary text
        assertContrast("Light hero start text", LightBentoInkColorScheme.onSurface, BentoHeroWashStartLight, 7.0)
        assertContrast("Light hero end text", LightBentoInkColorScheme.onSurface, BentoHeroWashEndLight, 7.0)
        assertContrast("Light hero start muted", LightBentoInkColorScheme.onSurfaceVariant, BentoHeroWashStartLight, 4.5)
        assertContrast("Light hero end muted", LightBentoInkColorScheme.onSurfaceVariant, BentoHeroWashEndLight, 4.5)
    }

    @Test
    fun `Dark Bento Ink palette passes WCAG AA contrast across all text, badges, accents, and hero washes`() {
        assertSchemeContrast("Dark", DarkBentoInkColorScheme, cardSurface = DarkBentoInkColorScheme.surfaceContainerLow)

        // Hero card gradient washes against primary & secondary text
        assertContrast("Dark hero start text", DarkBentoInkColorScheme.onSurface, BentoHeroWashStartDark, 7.0)
        assertContrast("Dark hero end text", DarkBentoInkColorScheme.onSurface, BentoHeroWashEndDark, 7.0)
        assertContrast("Dark hero start muted", DarkBentoInkColorScheme.onSurfaceVariant, BentoHeroWashStartDark, 4.5)
        assertContrast("Dark hero end muted", DarkBentoInkColorScheme.onSurfaceVariant, BentoHeroWashEndDark, 4.5)
    }

    @Test
    fun `PDF page overlays, spinners, and handles maintain high contrast on white, sepia, and dark-inverted pages`() {
        val whitePaper = Color.White
        val sepiaPaper = Color(0xFFF6EFE2)
        val nightPaper = Color(0xFF181818)

        // Light paper (ORIGINAL & SEPIA) uses BentoIndigo / BentoCoral (never Dark Mode's white primary!)
        assertContrast("Indigo accent on white paper", BentoIndigo, whitePaper, 4.5)
        assertContrast("Indigo accent on sepia paper", BentoIndigo, sepiaPaper, 4.5)
        assertContrast("Coral eraser on white paper", BentoCoral, whitePaper, 4.5)
        assertContrast("Coral eraser on sepia paper", BentoCoral, sepiaPaper, 4.5)

        // Dark inverted paper uses luminous BentoDarkSecondary / BentoDarkError
        assertContrast("Dark indigo accent on night paper", BentoDarkSecondary, nightPaper, 7.0)
        assertContrast("Dark coral eraser on night paper", BentoDarkError, nightPaper, 7.0)
    }

    @Test
    fun `HomeScreen renders all primary sections cleanly in Light and Dark modes`() {
        val sampleState = HomeUiState(
            recents = listOf(
                RecentDocument(
                    uriString = "content://sample/a.pdf",
                    displayName = "Architecture_Notes.pdf",
                    lastOpenedEpochMs = System.currentTimeMillis(),
                    lastPageIndex = 2,
                    pageCount = 12,
                    sizeBytes = 240_000L
                ),
                RecentDocument(
                    uriString = "content://sample/b.pdf",
                    displayName = "Quarterly_Report.pdf",
                    lastOpenedEpochMs = System.currentTimeMillis() - 60_000L,
                    lastPageIndex = 0,
                    pageCount = 4,
                    sizeBytes = 90_000L
                )
            )
        )

        var activeTheme by mutableStateOf(ThemeMode.LIGHT)
        composeRule.setContent {
            PaperleafTheme(themeMode = activeTheme) {
                HomeScreen(
                    state = sampleState,
                    onOpenPdfPicker = {},
                    onOpenSamplePdf = {},
                    onOpenRecent = {},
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

        listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { mode ->
            composeRule.runOnIdle { activeTheme = mode }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("open_pdf_button").assertIsDisplayed()
            composeRule.onNodeWithTag("continue_reading_card").assertIsDisplayed()
            composeRule.onNodeWithTag("home_tab_recents").assertIsDisplayed()
            composeRule.onNodeWithTag("bento_nav_library").assertIsDisplayed()
        }
    }

    @Test
    fun `ViewerScreen Read Mode and Direct On-Page Edit Mode render cleanly in Light and Dark modes`() {
        val baseState = ViewerUiState(
            uriString = "content://sample/doc.pdf",
            displayName = "DesignSpec.pdf",
            pageCount = 6,
            currentPageIndex = 1,
            loadState = ViewerLoadState.Loaded(
                info = PdfDocumentInfo(pageCount = 6, backend = PdfBackend.NATIVE_RENDERER)
            ),
            capabilities = PdfCapabilities(
                backend = PdfBackend.NATIVE_RENDERER,
                sdkInt = 35,
                sExtensionVersion = 13,
                canAnnotate = true
            )
        )

        var activeTheme by mutableStateOf(ThemeMode.LIGHT)
        var editMode by mutableStateOf(false)

        composeRule.setContent {
            PaperleafTheme(themeMode = activeTheme) {
                ViewerScreen(
                    state = if (editMode) {
                        baseState.copy(
                            isEditMode = true,
                            pageColorFilter = PageColorFilter.ORIGINAL,
                            editHistory = EditHistoryState(activeTool = AnnotationTool.EDIT_TEXT)
                        )
                    } else {
                        baseState.copy(isEditMode = false)
                    },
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
            // Read mode
            composeRule.runOnIdle {
                activeTheme = mode
                editMode = false
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("viewer_back_button").assertIsDisplayed()
            composeRule.onNodeWithTag("viewer_page_indicator").assertIsDisplayed()
            composeRule.onNodeWithTag("viewer_annotate_button").assertIsDisplayed()

            // Direct on-page edit mode on ORIGINAL (white) PDF page in both Light & Dark theme!
            composeRule.runOnIdle {
                activeTheme = mode
                editMode = true
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("interactive_edit_page_canvas").assertIsDisplayed()
            composeRule.onNodeWithTag("onpage_edit_page_zoom_pill").assertIsDisplayed()
            composeRule.onNodeWithTag("editor_save_copy_button").assertIsDisplayed()
            composeRule.onNodeWithTag("editor_done_button").assertIsDisplayed()
        }
    }

    @Test
    fun `ToolsScreen renders cleanly in Light and Dark modes`() {
        val settingsState = SettingsUiState(preferences = UserPreferences(themeMode = ThemeMode.DARK))
        var activeTheme by mutableStateOf(ThemeMode.LIGHT)

        composeRule.setContent {
            PaperleafTheme(themeMode = activeTheme) {
                ToolsScreen(
                    state = settingsState,
                    activeDocumentName = "Manual.pdf",
                    activePageCount = 8,
                    toolsState = ToolsOperationState(),
                    onBack = {},
                    onOpenPdf = {},
                    onSaveActiveCopy = {},
                    onShareActiveDocument = {},
                    onClearTempCache = {},
                    onDismissStatus = {}
                )
            }
        }

        listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { mode ->
            composeRule.runOnIdle { activeTheme = mode }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tools_back_button").assertIsDisplayed()
            composeRule.onNodeWithTag("tools_scanner_button").assertIsDisplayed()
        }
    }

    @Test
    fun `PageOrganizerScreen renders cleanly in Light and Dark modes`() {
        var activeTheme by mutableStateOf(ThemeMode.LIGHT)

        composeRule.setContent {
            PaperleafTheme(themeMode = activeTheme) {
                PageOrganizerScreen(
                    documentName = "Manual.pdf",
                    pageCount = 4,
                    toolsState = ToolsOperationState(),
                    renderThumbnail = { _, _ -> null },
                    onBack = {},
                    onRotateSelected = {},
                    onSaveReordered = {},
                    onDeleteSelected = {},
                    onDuplicateSelected = {},
                    onInsertBlankAfter = {},
                    onCropSelected = {},
                    onExtractSelected = {},
                    onOpenResultPdf = {},
                    onDismissStatus = {}
                )
            }
        }

        listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { mode ->
            composeRule.runOnIdle { activeTheme = mode }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("organizer_back_button").assertIsDisplayed()
            composeRule.onNodeWithTag("organizer_tile_0").assertIsDisplayed()
        }
    }

    @Test
    fun `ContentEditorScreen renders cleanly in Light and Dark modes`() {
        var activeTheme by mutableStateOf(ThemeMode.LIGHT)

        composeRule.setContent {
            PaperleafTheme(themeMode = activeTheme) {
                ContentEditorScreen(
                    documentName = "Manual.pdf",
                    pageCount = 4,
                    initialPageIndex = 0,
                    toolsState = ToolsOperationState(),
                    onBack = {},
                    onInspectPage = {},
                    onReplaceStreamText = { _, _, _ -> },
                    onAddNativeText = { _, _, _, _ -> },
                    onReplaceEmbeddedImage = { _, _ -> },
                    onOpenResultPdf = {},
                    onDismissStatus = {}
                )
            }
        }

        listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { mode ->
            composeRule.runOnIdle { activeTheme = mode }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("content_editor_back_button").assertIsDisplayed()
            composeRule.onNodeWithTag("content_find_input").assertIsDisplayed()
        }
    }

    @Test
    fun `SettingsScreen renders cleanly in Light and Dark modes`() {
        val settingsState = SettingsUiState(preferences = UserPreferences(themeMode = ThemeMode.DARK))
        var activeTheme by mutableStateOf(ThemeMode.LIGHT)

        composeRule.setContent {
            PaperleafTheme(themeMode = activeTheme) {
                SettingsScreen(
                    state = settingsState,
                    onBack = {},
                    onThemeChange = {},
                    onPageFitChange = {},
                    onKeepAwakeChange = {},
                    onRememberPositionChange = {},
                    onClearRecents = {},
                    onClearTempCache = {},
                    onDismissStatus = {}
                )
            }
        }

        listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { mode ->
            composeRule.runOnIdle { activeTheme = mode }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("settings_back_button").assertIsDisplayed()
            composeRule.onNodeWithTag("theme_chip_light").assertIsDisplayed()
            composeRule.onNodeWithTag("theme_chip_dark").assertIsDisplayed()
            composeRule.onNodeWithTag("theme_chip_system").assertIsDisplayed()
            composeRule.onNodeWithText("Appearance, reading & local privacy").assertIsDisplayed()
        }
    }

    private fun assertSchemeContrast(modeName: String, cs: ColorScheme, cardSurface: Color) {
        // Primary, Secondary, Tertiary, Error buttons & containers (WCAG AA >= 4.5:1)
        assertContrast("$modeName onPrimary / primary", cs.onPrimary, cs.primary, 4.5)
        assertContrast("$modeName onPrimaryContainer / primaryContainer", cs.onPrimaryContainer, cs.primaryContainer, 4.5)
        assertContrast("$modeName onSecondary / secondary", cs.onSecondary, cs.secondary, 4.5)
        assertContrast("$modeName onSecondaryContainer / secondaryContainer", cs.onSecondaryContainer, cs.secondaryContainer, 4.5)
        assertContrast("$modeName onTertiary / tertiary", cs.onTertiary, cs.tertiary, 4.5)
        assertContrast("$modeName onTertiaryContainer / tertiaryContainer", cs.onTertiaryContainer, cs.tertiaryContainer, 4.5)
        assertContrast("$modeName onError / error", cs.onError, cs.error, 4.5)
        assertContrast("$modeName onErrorContainer / errorContainer", cs.onErrorContainer, cs.errorContainer, 4.5)

        // Primary & secondary text over canvas, Bento cards, and container surfaces
        assertContrast("$modeName onBackground / background", cs.onBackground, cs.background, 7.0)
        assertContrast("$modeName onSurface / surface", cs.onSurface, cs.surface, 7.0)
        assertContrast("$modeName onSurface / card", cs.onSurface, cardSurface, 7.0)
        assertContrast("$modeName onSurface / surfaceContainer", cs.onSurface, cs.surfaceContainer, 7.0)
        assertContrast("$modeName onSurface / surfaceContainerHigh", cs.onSurface, cs.surfaceContainerHigh, 7.0)

        assertContrast("$modeName onSurfaceVariant / background", cs.onSurfaceVariant, cs.background, 4.5)
        assertContrast("$modeName onSurfaceVariant / card", cs.onSurfaceVariant, cardSurface, 4.5)
        assertContrast("$modeName onSurfaceVariant / surfaceContainer", cs.onSurfaceVariant, cs.surfaceContainer, 4.5)

        // Semantic text accents (Indigo, Emerald, Coral) over canvas & Bento cards
        assertContrast("$modeName secondary text / background", cs.secondary, cs.background, 4.5)
        assertContrast("$modeName secondary text / card", cs.secondary, cardSurface, 4.5)
        assertContrast("$modeName tertiary text / background", cs.tertiary, cs.background, 4.5)
        assertContrast("$modeName tertiary text / card", cs.tertiary, cardSurface, 4.5)
        assertContrast("$modeName error text / background", cs.error, cs.background, 4.5)
        assertContrast("$modeName error text / card", cs.error, cardSurface, 4.5)

        // Inverse surface (Snackbar) & interactive outlines (WCAG 3.0:1 UI components)
        assertContrast("$modeName inverseOnSurface / inverseSurface", cs.inverseOnSurface, cs.inverseSurface, 7.0)
        assertContrast("$modeName outline / card", cs.outline, cardSurface, 3.5)
    }

    private fun assertContrast(label: String, fg: Color, bg: Color, minRatio: Double) {
        val ratio = contrastRatio(fg, bg)
        assertTrue(
            "$label contrast ratio ${"%.2f".format(ratio)}:1 is below required ${"%.1f".format(minRatio)}:1",
            ratio >= minRatio
        )
    }

    private fun contrastRatio(c1: Color, c2: Color): Double {
        val l1 = relativeLuminance(c1)
        val l2 = relativeLuminance(c2)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(c: Color): Double {
        fun channel(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }
}
