package com.example.paperleaf.security

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

data class DocumentCapabilities(
    val canRename: Boolean = false,
    val canDelete: Boolean = false
)

sealed class LocalFileMutationResult {
    data class Renamed(val newUri: Uri, val newDisplayName: String) : LocalFileMutationResult()
    data object Deleted : LocalFileMutationResult()
    data class Failure(val reason: String) : LocalFileMutationResult()
}

/**
 * Inspects and executes provider-supported local document Rename (`CAN-FILE-007`) and permanent
 * Delete (`CAN-FILE-008`) operations without broad storage permissions.
 * Strictly checks `DocumentsContract` capability flags and validates filenames/collisions.
 */
class LocalFileActions(private val context: Context) {

    fun inspectCapabilities(uri: Uri): DocumentCapabilities {
        if (uri.scheme == "file") {
            val f = uri.path?.let { File(it) } ?: return DocumentCapabilities()
            val writable = f.exists() && (f.parentFile?.canWrite() == true || f.canWrite())
            return DocumentCapabilities(canRename = writable, canDelete = writable)
        }
        if (DocumentsContract.isDocumentUri(context, uri)) {
            return runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(DocumentsContract.Document.COLUMN_FLAGS),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val flags = cursor.getInt(0)
                        DocumentCapabilities(
                            canRename = (flags and DocumentsContract.Document.FLAG_SUPPORTS_RENAME) != 0,
                            canDelete = (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0
                        )
                    } else DocumentCapabilities()
                } ?: DocumentCapabilities()
            }.getOrDefault(DocumentCapabilities())
        }
        return DocumentCapabilities()
    }

    fun renameDocument(uri: Uri, rawNewName: String): LocalFileMutationResult {
        val trimmed = rawNewName.trim()
        if (trimmed.isEmpty()) {
            return LocalFileMutationResult.Failure("Filename cannot be empty.")
        }
        if (trimmed.contains('/') || trimmed.contains('\\') || trimmed.contains('\u0000') || trimmed == "." || trimmed == "..") {
            return LocalFileMutationResult.Failure("Filename contains invalid path characters.")
        }
        val finalName = if (trimmed.endsWith(".pdf", ignoreCase = true)) trimmed else "$trimmed.pdf"

        if (uri.scheme == "file") {
            val oldFile = uri.path?.let { File(it) }
                ?: return LocalFileMutationResult.Failure("Invalid file path.")
            if (!oldFile.exists()) return LocalFileMutationResult.Failure("File no longer exists.")
            val target = File(oldFile.parentFile, finalName)
            if (target.exists() && target.canonicalPath != oldFile.canonicalPath) {
                return LocalFileMutationResult.Failure("A file named \"$finalName\" already exists.")
            }
            return if (oldFile.renameTo(target)) {
                LocalFileMutationResult.Renamed(Uri.fromFile(target), target.name)
            } else {
                LocalFileMutationResult.Failure("Could not rename local file.")
            }
        }

        val caps = inspectCapabilities(uri)
        if (!caps.canRename) {
            return LocalFileMutationResult.Failure("This document provider does not allow renaming this file.")
        }
        return try {
            val renamedUri = DocumentsContract.renameDocument(context.contentResolver, uri, finalName)
            if (renamedUri != null) {
                LocalFileMutationResult.Renamed(renamedUri, finalName)
            } else {
                LocalFileMutationResult.Failure("Provider declined rename request.")
            }
        } catch (e: Exception) {
            LocalFileMutationResult.Failure(e.message ?: "Could not rename document.")
        }
    }

    fun deleteDocument(uri: Uri): LocalFileMutationResult {
        if (uri.scheme == "file") {
            val file = uri.path?.let { File(it) }
                ?: return LocalFileMutationResult.Failure("Invalid file path.")
            if (!file.exists()) return LocalFileMutationResult.Failure("File no longer exists.")
            return if (file.delete()) {
                LocalFileMutationResult.Deleted
            } else {
                LocalFileMutationResult.Failure("Could not delete local file.")
            }
        }

        val caps = inspectCapabilities(uri)
        if (!caps.canDelete) {
            return LocalFileMutationResult.Failure("This document provider does not allow deleting this file.")
        }
        return try {
            val deleted = DocumentsContract.deleteDocument(context.contentResolver, uri)
            if (deleted) LocalFileMutationResult.Deleted
            else LocalFileMutationResult.Failure("Provider declined delete request.")
        } catch (e: Exception) {
            LocalFileMutationResult.Failure(e.message ?: "Could not delete document.")
        }
    }
}
