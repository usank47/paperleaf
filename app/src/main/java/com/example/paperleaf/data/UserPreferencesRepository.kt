package com.example.paperleaf.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.example.paperleaf.pdf.OcrLanguageOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class PageFitMode {
    FIT_WIDTH,
    FIT_PAGE
}

enum class ReadingMode {
    CONTINUOUS_VERTICAL,
    SINGLE_PAGE_HORIZONTAL,
    TWO_PAGE_SPREAD,
    REFLOW_READER
}

enum class PageColorFilter {
    ORIGINAL,
    SEPIA,
    NIGHT_INVERTED
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultPageFit: PageFitMode = PageFitMode.FIT_WIDTH,
    val readingMode: ReadingMode = ReadingMode.CONTINUOUS_VERTICAL,
    val pageColorFilter: PageColorFilter = PageColorFilter.ORIGINAL,
    val reflowFontScale: Float = 1.0f,
    val reflowLineSpacing: Float = 1.55f,
    val keepScreenAwake: Boolean = false,
    val rememberReadingPosition: Boolean = true,
    val annotationAuthorName: String = "",
    val formSuggestionsEnabled: Boolean = false,
    val formSuggestionHistory: List<String> = emptyList(),
    val relatedFileSuggestionsEnabled: Boolean = false,
    val preferredTtsVoiceName: String = "",
    val preferredOcrLanguage: OcrLanguageOption = OcrLanguageOption.LATIN_BUNDLED
)

class UserPreferencesRepository(
    private val dataStore: DataStore<Preferences>
) {
    val preferences: Flow<UserPreferences> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs ->
            UserPreferences(
                themeMode = prefs[KEY_THEME_MODE]
                    ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.SYSTEM,
                defaultPageFit = prefs[KEY_PAGE_FIT]
                    ?.let { runCatching { PageFitMode.valueOf(it) }.getOrNull() }
                    ?: PageFitMode.FIT_WIDTH,
                readingMode = prefs[KEY_READING_MODE]
                    ?.let { runCatching { ReadingMode.valueOf(it) }.getOrNull() }
                    ?: ReadingMode.CONTINUOUS_VERTICAL,
                pageColorFilter = prefs[KEY_PAGE_COLOR_FILTER]
                    ?.let { runCatching { PageColorFilter.valueOf(it) }.getOrNull() }
                    ?: PageColorFilter.ORIGINAL,
                reflowFontScale = (prefs[KEY_REFLOW_FONT_SCALE] ?: 1.0f).coerceIn(0.8f, 2.2f),
                reflowLineSpacing = (prefs[KEY_REFLOW_LINE_SPACING] ?: 1.55f).coerceIn(1.15f, 2.2f),
                keepScreenAwake = prefs[KEY_KEEP_AWAKE] ?: false,
                rememberReadingPosition = prefs[KEY_REMEMBER_POSITION] ?: true,
                annotationAuthorName = prefs[KEY_AUTHOR_NAME].orEmpty(),
                formSuggestionsEnabled = prefs[KEY_FORM_SUGGESTIONS_ENABLED] ?: false,
                formSuggestionHistory = prefs[KEY_FORM_SUGGESTIONS_SET]
                    ?.toList()
                    ?.sorted()
                    ?: emptyList(),
                relatedFileSuggestionsEnabled = prefs[KEY_RELATED_SUGGESTIONS_ENABLED] ?: false,
                preferredTtsVoiceName = prefs[KEY_PREFERRED_TTS_VOICE].orEmpty(),
                preferredOcrLanguage = prefs[KEY_PREFERRED_OCR_LANG]
                    ?.let { runCatching { OcrLanguageOption.valueOf(it) }.getOrNull() }
                    ?.takeIf { it.isBundledOffline }
                    ?: OcrLanguageOption.LATIN_BUNDLED
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setDefaultPageFit(fit: PageFitMode) {
        dataStore.edit { it[KEY_PAGE_FIT] = fit.name }
    }

    suspend fun setReadingMode(mode: ReadingMode) {
        dataStore.edit { it[KEY_READING_MODE] = mode.name }
    }

    suspend fun setPageColorFilter(filter: PageColorFilter) {
        dataStore.edit { it[KEY_PAGE_COLOR_FILTER] = filter.name }
    }

    suspend fun setReflowFontScale(scale: Float) {
        dataStore.edit { it[KEY_REFLOW_FONT_SCALE] = scale.coerceIn(0.8f, 2.2f) }
    }

    suspend fun setReflowLineSpacing(multiplier: Float) {
        dataStore.edit { it[KEY_REFLOW_LINE_SPACING] = multiplier.coerceIn(1.15f, 2.2f) }
    }

    suspend fun resetReflowTypography() {
        dataStore.edit {
            it[KEY_REFLOW_FONT_SCALE] = 1.0f
            it[KEY_REFLOW_LINE_SPACING] = 1.55f
        }
    }

    suspend fun setKeepScreenAwake(enabled: Boolean) {
        dataStore.edit { it[KEY_KEEP_AWAKE] = enabled }
    }

    suspend fun setRememberReadingPosition(enabled: Boolean) {
        dataStore.edit { it[KEY_REMEMBER_POSITION] = enabled }
    }

    suspend fun setAnnotationAuthorName(name: String) {
        dataStore.edit { it[KEY_AUTHOR_NAME] = name.trim().take(64) }
    }

    suspend fun setFormSuggestionsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_FORM_SUGGESTIONS_ENABLED] = enabled }
    }

    /**
     * Records a non-sensitive form word suggestion locally when opt-in is enabled (`CAN-PREF-006`).
     * Never stores passwords, PINs, or credit-card-like digit sequences.
     */
    suspend fun recordFormSuggestionIfAllowed(fieldName: String, value: String) {
        val clean = value.trim()
        if (clean.length !in 2..64) return
        val lowerField = fieldName.lowercase()
        if (SENSITIVE_FIELD_KEYWORDS.any { lowerField.contains(it) }) return
        if (CARD_OR_SSN_REGEX.containsMatchIn(clean)) return

        dataStore.edit { prefs ->
            if (prefs[KEY_FORM_SUGGESTIONS_ENABLED] != true) return@edit
            val current = prefs[KEY_FORM_SUGGESTIONS_SET]?.toMutableSet() ?: mutableSetOf()
            current.add(clean)
            prefs[KEY_FORM_SUGGESTIONS_SET] = current.take(40).toSet()
        }
    }

    suspend fun clearFormSuggestions() {
        dataStore.edit { it.remove(KEY_FORM_SUGGESTIONS_SET) }
    }

    suspend fun setRelatedFileSuggestionsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_RELATED_SUGGESTIONS_ENABLED] = enabled }
    }

    suspend fun setPreferredTtsVoiceName(voiceName: String) {
        dataStore.edit { it[KEY_PREFERRED_TTS_VOICE] = voiceName.trim() }
    }

    suspend fun setPreferredOcrLanguage(option: OcrLanguageOption) {
        if (option.isBundledOffline) {
            dataStore.edit { it[KEY_PREFERRED_OCR_LANG] = option.name }
        }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_PAGE_FIT = stringPreferencesKey("default_page_fit")
        val KEY_READING_MODE = stringPreferencesKey("reading_mode")
        val KEY_PAGE_COLOR_FILTER = stringPreferencesKey("page_color_filter")
        val KEY_REFLOW_FONT_SCALE = floatPreferencesKey("reflow_font_scale")
        val KEY_REFLOW_LINE_SPACING = floatPreferencesKey("reflow_line_spacing")
        val KEY_KEEP_AWAKE = booleanPreferencesKey("keep_screen_awake")
        val KEY_REMEMBER_POSITION = booleanPreferencesKey("remember_reading_position")
        val KEY_AUTHOR_NAME = stringPreferencesKey("annotation_author_name")
        val KEY_FORM_SUGGESTIONS_ENABLED = booleanPreferencesKey("form_suggestions_enabled")
        val KEY_FORM_SUGGESTIONS_SET = stringSetPreferencesKey("form_suggestions_history")
        val KEY_RELATED_SUGGESTIONS_ENABLED = booleanPreferencesKey("related_file_suggestions_enabled")
        val KEY_PREFERRED_TTS_VOICE = stringPreferencesKey("preferred_tts_voice")
        val KEY_PREFERRED_OCR_LANG = stringPreferencesKey("preferred_ocr_language")

        val SENSITIVE_FIELD_KEYWORDS = listOf("password", "passcode", "pin", "ssn", "social", "card", "cvv", "secret", "token")
        val CARD_OR_SSN_REGEX = Regex("\\d{3}-\\d{2}-\\d{4}|\\b\\d{13,19}\\b")
    }
}
