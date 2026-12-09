package com.example.paperleaf.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

@Serializable
data class UserBookmark(
    val id: String,
    val documentKey: String,
    val pageIndex: Int,
    val label: String,
    val createdAtEpochMs: Long
)

/**
 * Persists app-created user bookmarks keyed by a stable metadata-derived document key
 * (without copying PDF bytes or exposing raw URI query strings).
 *
 * Kept strictly separate from PDF-embedded document outlines.
 */
class BookmarksRepository(
    private val dataStore: DataStore<Preferences>,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    fun bookmarksForDocument(documentKey: String): Flow<List<UserBookmark>> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs ->
            decodeAll(prefs[KEY_BOOKMARKS_JSON])
                .filter { it.documentKey == documentKey }
                .sortedBy { it.pageIndex }
        }

    suspend fun addOrUpdateBookmark(
        documentKey: String,
        pageIndex: Int,
        label: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        dataStore.edit { prefs ->
            val current = decodeAll(prefs[KEY_BOOKMARKS_JSON]).toMutableList()
            val normalizedLabel = label.trim().ifEmpty { "Page ${pageIndex + 1}" }
            val existingIndex = current.indexOfFirst {
                it.documentKey == documentKey && it.pageIndex == pageIndex
            }
            if (existingIndex >= 0) {
                current[existingIndex] = current[existingIndex].copy(label = normalizedLabel)
            } else {
                current.add(
                    UserBookmark(
                        id = UUID.randomUUID().toString(),
                        documentKey = documentKey,
                        pageIndex = pageIndex.coerceAtLeast(0),
                        label = normalizedLabel,
                        createdAtEpochMs = nowEpochMs
                    )
                )
            }
            prefs[KEY_BOOKMARKS_JSON] = json.encodeToString(current)
        }
    }

    suspend fun removeBookmark(bookmarkId: String) {
        dataStore.edit { prefs ->
            val updated = decodeAll(prefs[KEY_BOOKMARKS_JSON])
                .filterNot { it.id == bookmarkId }
            prefs[KEY_BOOKMARKS_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun removeBookmarkAtPage(documentKey: String, pageIndex: Int) {
        dataStore.edit { prefs ->
            val updated = decodeAll(prefs[KEY_BOOKMARKS_JSON])
                .filterNot { it.documentKey == documentKey && it.pageIndex == pageIndex }
            prefs[KEY_BOOKMARKS_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun clearAll() {
        dataStore.edit { prefs -> prefs.remove(KEY_BOOKMARKS_JSON) }
    }

    private fun decodeAll(raw: String?): List<UserBookmark> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<UserBookmark>>(raw) }
            .getOrDefault(emptyList())
    }

    companion object {
        private val KEY_BOOKMARKS_JSON = stringPreferencesKey("user_bookmarks_v1")

        /**
         * Derives a stable, privacy-preserving local identity from URI authority/path + metadata.
         * Strips URI query parameters so sensitive tokens are never persisted.
         */
        fun computeDocumentKey(
            uriString: String,
            displayName: String,
            sizeBytes: Long?
        ): String {
            val sanitizedUri = uriString.substringBefore('?').substringBefore('#')
            val seed = "$sanitizedUri|$displayName|${sizeBytes ?: -1L}"
            val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }.take(32)
        }
    }
}
