package com.example.paperleaf.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

@Serializable
data class RecentDocument(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long? = null,
    val pageCount: Int? = null,
    val lastOpenedEpochMs: Long,
    val lastPageIndex: Int = 0,
    val scrollOffsetFraction: Float = 0f,
    val hasPersistedGrant: Boolean = false,
    val isStarred: Boolean = false
)

/**
 * Stores lightweight recent-document & local star metadata and persistable SAF URIs locally in
 * DataStore (`CAN-LIB-001`, `CAN-LIB-003`, `CAN-LIB-004`, `CAN-PREF-005`).
 * Never copies or moves PDF files when starring or removing from recents.
 */
class RecentDocumentsRepository(
    private val dataStore: DataStore<Preferences>,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    val recents: Flow<List<RecentDocument>> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs ->
            decodeList(prefs[KEY_RECENTS_JSON])
                .sortedByDescending { it.lastOpenedEpochMs }
        }

    val starred: Flow<List<RecentDocument>> = recents.map { list ->
        list.filter { it.isStarred }
    }

    suspend fun recordOpen(
        uriString: String,
        displayName: String,
        sizeBytes: Long?,
        pageCount: Int?,
        hasPersistedGrant: Boolean,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        dataStore.edit { prefs ->
            val current = decodeList(prefs[KEY_RECENTS_JSON]).toMutableList()
            val existing = current.firstOrNull { it.uriString == uriString }
            current.removeAll { it.uriString == uriString }
            val updated = RecentDocument(
                uriString = uriString,
                displayName = displayName,
                sizeBytes = sizeBytes ?: existing?.sizeBytes,
                pageCount = pageCount ?: existing?.pageCount,
                lastOpenedEpochMs = nowEpochMs,
                lastPageIndex = existing?.lastPageIndex ?: 0,
                scrollOffsetFraction = existing?.scrollOffsetFraction ?: 0f,
                hasPersistedGrant = hasPersistedGrant,
                isStarred = existing?.isStarred ?: false
            )
            current.add(0, updated)
            val trimmed = current
                .sortedByDescending { it.lastOpenedEpochMs }
                .take(MAX_RECENT_ITEMS)
            prefs[KEY_RECENTS_JSON] = json.encodeToString(trimmed)
        }
    }

    suspend fun updateReadingPosition(
        uriString: String,
        pageIndex: Int,
        pageCount: Int?,
        scrollOffsetFraction: Float = 0f
    ) {
        dataStore.edit { prefs ->
            val current = decodeList(prefs[KEY_RECENTS_JSON])
            val updated = current.map { doc ->
                if (doc.uriString == uriString) {
                    doc.copy(
                        lastPageIndex = pageIndex.coerceAtLeast(0),
                        pageCount = pageCount ?: doc.pageCount,
                        scrollOffsetFraction = scrollOffsetFraction.coerceIn(0f, 1f)
                    )
                } else {
                    doc
                }
            }
            prefs[KEY_RECENTS_JSON] = json.encodeToString(updated)
        }
    }

    /**
     * Toggles the local star metadata flag without touching or moving the underlying PDF bytes
     * (`CAN-LIB-003`, `CAN-PREF-005`).
     */
    suspend fun toggleStar(uriString: String): Boolean {
        var newStarred = false
        dataStore.edit { prefs ->
            val current = decodeList(prefs[KEY_RECENTS_JSON])
            val updated = current.map { doc ->
                if (doc.uriString == uriString) {
                    newStarred = !doc.isStarred
                    doc.copy(isStarred = newStarred)
                } else {
                    doc
                }
            }
            prefs[KEY_RECENTS_JSON] = json.encodeToString(updated)
        }
        return newStarred
    }

    suspend fun updateRenamedEntry(
        oldUriString: String,
        newUriString: String,
        newDisplayName: String
    ) {
        dataStore.edit { prefs ->
            val current = decodeList(prefs[KEY_RECENTS_JSON])
            val updated = current.map { doc ->
                if (doc.uriString == oldUriString) {
                    doc.copy(uriString = newUriString, displayName = newDisplayName)
                } else {
                    doc
                }
            }
            prefs[KEY_RECENTS_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun findByUri(uriString: String): RecentDocument? {
        return recents.first().firstOrNull { it.uriString == uriString }
    }

    suspend fun remove(uriString: String) {
        dataStore.edit { prefs ->
            val updated = decodeList(prefs[KEY_RECENTS_JSON])
                .filterNot { it.uriString == uriString }
            prefs[KEY_RECENTS_JSON] = json.encodeToString(updated)
        }
    }

    /**
     * Removes any recent items for which [isAccessible] returns false and returns the number pruned.
     */
    suspend fun pruneInaccessible(isAccessible: suspend (RecentDocument) -> Boolean): Int {
        val current = recents.first()
        if (current.isEmpty()) return 0

        val accessible = mutableListOf<RecentDocument>()
        var removedCount = 0
        for (item in current) {
            if (isAccessible(item)) {
                accessible.add(item)
            } else {
                removedCount++
            }
        }
        if (removedCount > 0) {
            dataStore.edit { prefs ->
                prefs[KEY_RECENTS_JSON] = json.encodeToString(accessible)
            }
        }
        return removedCount
    }

    suspend fun clearAll() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_RECENTS_JSON)
        }
    }

    private fun decodeList(raw: String?): List<RecentDocument> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<RecentDocument>>(raw) }
            .getOrDefault(emptyList())
    }

    private companion object {
        val KEY_RECENTS_JSON = stringPreferencesKey("recent_documents_v1")
        const val MAX_RECENT_ITEMS = 30
    }
}
