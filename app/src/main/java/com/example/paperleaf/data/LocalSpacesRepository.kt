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
import java.util.UUID

@Serializable
data class SpaceMember(
    val uriString: String,
    val displayName: String
)

@Serializable
data class LocalSpace(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val notes: String = "",
    val members: List<SpaceMember> = emptyList(),
    val createdEpochMs: Long = System.currentTimeMillis()
)

/**
 * Local offline document collections ("Spaces") storing user-selected URI references, ordering,
 * and user-authored notes in DataStore (`CAN-SPACES-001`, `CAN-SPACES-002`, `CAN-STUDY-001`).
 * Never requires accounts, never uploads content, and never deletes source PDFs.
 */
class LocalSpacesRepository(
    private val dataStore: DataStore<Preferences>,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    val spaces: Flow<List<LocalSpace>> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs ->
            decodeList(prefs[KEY_SPACES_JSON]).sortedByDescending { it.createdEpochMs }
        }

    suspend fun createSpace(title: String, notes: String = ""): LocalSpace {
        val cleanTitle = title.trim().ifEmpty { "Untitled Collection" }.take(80)
        val created = LocalSpace(title = cleanTitle, notes = notes.trim().take(500))
        dataStore.edit { prefs ->
            val list = decodeList(prefs[KEY_SPACES_JSON]).toMutableList()
            list.add(0, created)
            prefs[KEY_SPACES_JSON] = json.encodeToString(list)
        }
        return created
    }

    suspend fun updateSpace(spaceId: String, title: String, notes: String) {
        val cleanTitle = title.trim().ifEmpty { "Untitled Collection" }.take(80)
        val cleanNotes = notes.trim().take(500)
        dataStore.edit { prefs ->
            val updated = decodeList(prefs[KEY_SPACES_JSON]).map { space ->
                if (space.id == spaceId) space.copy(title = cleanTitle, notes = cleanNotes) else space
            }
            prefs[KEY_SPACES_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun addMember(spaceId: String, uriString: String, displayName: String) {
        dataStore.edit { prefs ->
            val updated = decodeList(prefs[KEY_SPACES_JSON]).map { space ->
                if (space.id == spaceId) {
                    if (space.members.any { it.uriString == uriString }) space
                    else space.copy(members = space.members + SpaceMember(uriString, displayName))
                } else {
                    space
                }
            }
            prefs[KEY_SPACES_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun removeMember(spaceId: String, uriString: String) {
        dataStore.edit { prefs ->
            val updated = decodeList(prefs[KEY_SPACES_JSON]).map { space ->
                if (space.id == spaceId) {
                    space.copy(members = space.members.filterNot { it.uriString == uriString })
                } else {
                    space
                }
            }
            prefs[KEY_SPACES_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun moveMember(spaceId: String, fromIndex: Int, toIndex: Int) {
        dataStore.edit { prefs ->
            val updated = decodeList(prefs[KEY_SPACES_JSON]).map { space ->
                if (space.id == spaceId && fromIndex in space.members.indices && toIndex in space.members.indices) {
                    val mutable = space.members.toMutableList()
                    val item = mutable.removeAt(fromIndex)
                    mutable.add(toIndex, item)
                    space.copy(members = mutable)
                } else {
                    space
                }
            }
            prefs[KEY_SPACES_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun deleteSpace(spaceId: String) {
        dataStore.edit { prefs ->
            val updated = decodeList(prefs[KEY_SPACES_JSON]).filterNot { it.id == spaceId }
            prefs[KEY_SPACES_JSON] = json.encodeToString(updated)
        }
    }

    private fun decodeList(raw: String?): List<LocalSpace> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<LocalSpace>>(raw) }.getOrDefault(emptyList())
    }

    private companion object {
        val KEY_SPACES_JSON = stringPreferencesKey("local_spaces_v1")
    }
}
