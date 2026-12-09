package com.example.paperleaf.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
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
    val keepScreenAwake: Boolean = false,
    val rememberReadingPosition: Boolean = true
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
                keepScreenAwake = prefs[KEY_KEEP_AWAKE] ?: false,
                rememberReadingPosition = prefs[KEY_REMEMBER_POSITION] ?: true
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

    suspend fun setKeepScreenAwake(enabled: Boolean) {
        dataStore.edit { it[KEY_KEEP_AWAKE] = enabled }
    }

    suspend fun setRememberReadingPosition(enabled: Boolean) {
        dataStore.edit { it[KEY_REMEMBER_POSITION] = enabled }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_PAGE_FIT = stringPreferencesKey("default_page_fit")
        val KEY_READING_MODE = stringPreferencesKey("reading_mode")
        val KEY_PAGE_COLOR_FILTER = stringPreferencesKey("page_color_filter")
        val KEY_REFLOW_FONT_SCALE = floatPreferencesKey("reflow_font_scale")
        val KEY_KEEP_AWAKE = booleanPreferencesKey("keep_screen_awake")
        val KEY_REMEMBER_POSITION = booleanPreferencesKey("remember_reading_position")
    }
}
