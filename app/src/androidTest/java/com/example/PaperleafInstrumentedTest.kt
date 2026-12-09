package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumentation UI & accessibility tests for Paperleaf.
 * Run locally in Android Studio on an emulator or physical Android device via:
 * `./gradlew connectedDebugAndroidTest`
 */
@RunWith(AndroidJUnit4::class)
class PaperleafInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeScreenOpensSamplePdfAndNavigatesToToolsAndSettings() {
        composeRule.onNodeWithTag("open_pdf_button").assertIsDisplayed()
        composeRule.onNodeWithTag("open_sample_pdf_button").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Settings").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("PDF tools").assertIsDisplayed()

        // Open built-in sample PDF and return home
        composeRule.onNodeWithTag("open_sample_pdf_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewer_back_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Navigate to Tools screen and verify back navigation
        composeRule.onNodeWithTag("home_tools_button").performClick()
        composeRule.onNodeWithTag("tools_open_pdf_button").assertIsDisplayed()
        composeRule.onNodeWithTag("tools_back_button").performClick()

        // Navigate to Settings screen and verify offline privacy statement & theme controls
        composeRule.onNodeWithTag("home_settings_button").performClick()
        composeRule.onNodeWithTag("theme_chip_dark").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_licenses_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_back_button").performClick()

        composeRule.onNodeWithTag("open_pdf_button").assertIsDisplayed()
    }
}
