package com.example.paperleaf.security

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ResolvedUriMetadata(
    val displayName: String,
    val sizeBytes: Long?,
    val isReadable: Boolean
)

/**
 * Manages Android Storage Access Framework (SAF) persistable URI grants without requesting broad
 * storage permissions or relying on filesystem paths.
 */
class UriPermissionGuard(
    private val context: Context
) {
    fun persistReadAccess(uri: Uri): Boolean {
        return try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            true
        } catch (_: SecurityException) {
            false
        } catch (_: UnsupportedOperationException) {
            false
        }
    }

    fun hasPersistedAccess(uri: Uri): Boolean {
        return try {
            context.contentResolver.persistedUriPermissions.any {
                it.uri == uri && it.isReadPermission
            }
        } catch (_: SecurityException) {
            false
        }
    }

    fun releaseAccess(uri: Uri) {
        try {
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Permission may already have been revoked by the system or provider.
        } catch (_: IllegalArgumentException) {
            // URI was never persisted.
        }
    }

    /**
     * Performs a lightweight read check and metadata lookup without reading document contents.
     */
    suspend fun inspectMetadata(uri: Uri): ResolvedUriMetadata = withContext(Dispatchers.IO) {
        var displayName: String? = null
        var sizeBytes: Long? = null
        var readable = false

        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx).takeIf { it >= 0L }
                    }
                }
            }

            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use {
                readable = true
            }
        } catch (_: SecurityException) {
            readable = false
        } catch (_: Exception) {
            readable = false
        }

        val fallbackName = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?.takeIf { it.isNotBlank() }
            ?: "Document.pdf"

        ResolvedUriMetadata(
            displayName = displayName?.takeIf { it.isNotBlank() } ?: fallbackName,
            sizeBytes = sizeBytes,
            isReadable = readable
        )
    }

    fun isAccessibleNow(uri: Uri): Boolean {
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (_: Exception) {
            false
        }
    }
}
