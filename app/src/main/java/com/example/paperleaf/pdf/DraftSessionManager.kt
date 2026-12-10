package com.example.paperleaf.pdf

import android.content.Context
import android.net.Uri
import com.example.paperleaf.security.TemporaryFileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class DraftStateSnapshot(
    val sourceUriString: String = "",
    val activeDraftFile: File? = null,
    val undoDepth: Int = 0,
    val redoDepth: Int = 0,
    val isDirty: Boolean = false,
    val isWorkingCopyFromReadOnly: Boolean = false,
    val lastActionLabel: String? = null
)

private data class DraftHistoryEntry(
    val file: File,
    val label: String
)

/**
 * Durable ViewModel-scoped draft session manager that separates:
 * 1. The immutable original source URI (never silently overwritten or truncated)
 * 2. An isolated private working PDF file in [TemporaryFileManager]
 * 3. A real file-backed undo/redo snapshot stack (up to [MAX_HISTORY_DEPTH] revisions)
 *
 * Because snapshots live in [TemporaryFileManager] and state lives in [ViewerVM], edits survive
 * Read/Edit mode toggles, screen rotation, SAF picker cancellations, and failed save attempts
 * without losing user work or mutating the source PDF.
 */
class DraftSessionManager(
    private val context: Context,
    private val tempFileManager: TemporaryFileManager,
    private val validator: PdfOutputValidator = DefaultPdfOutputValidator
) {
    private val mutex = Mutex()

    private var sourceUriString: String = ""
    private var baseFile: File? = null
    private var currentFile: File? = null
    private var lastSavedFileHash: String? = null
    private var isWorkingCopyFromReadOnly: Boolean = false
    private val undoStack = ArrayDeque<DraftHistoryEntry>()
    private val redoStack = ArrayDeque<DraftHistoryEntry>()

    suspend fun currentDraftFile(): File? = mutex.withLock { currentFile }

    suspend fun snapshotState(): DraftStateSnapshot = mutex.withLock { buildSnapshotLocked(null) }

    /**
     * Initializes a fresh editable working copy from [sourceUri] if not already prepared for this
     * document. Leaves [sourceUri] untouched on disk.
     */
    suspend fun ensureWorkingCopy(
        sourceUri: Uri,
        sourceIsReadOnly: Boolean = true
    ): Result<File> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val uriStr = sourceUri.toString()
            val existing = currentFile
            if (sourceUriString == uriStr && existing != null && existing.exists() && existing.length() > 0L) {
                return@withLock Result.success(existing)
            }

            clearLocked()
            val copied = tempFileManager.createTempFile("draft_base_", ".pdf")
            try {
                val input = context.contentResolver.openInputStream(sourceUri)
                    ?: throw IllegalStateException("Unable to read source PDF for working copy")
                input.use { src ->
                    copied.outputStream().use { dst ->
                        src.copyTo(dst, bufferSize = 32 * 1024)
                        dst.flush()
                    }
                }
                if (copied.length() == 0L) {
                    throw IllegalStateException("Source PDF stream was empty")
                }
                sourceUriString = uriStr
                baseFile = copied
                currentFile = copied
                lastSavedFileHash = PdfSaveManager.computeSha256(copied)
                isWorkingCopyFromReadOnly = sourceIsReadOnly
                Result.success(copied)
            } catch (t: Throwable) {
                tempFileManager.deleteSafely(copied)
                Result.failure(t)
            }
        }
    }

    /**
     * Executes a PDF mutation against the current working copy into a new staging file, validates
     * it strictly via [validator], and promotes it onto the undo history stack.
     * On failure, the current working copy and prior undo/redo stacks remain completely intact.
     */
    suspend fun applyMutation(
        sourceUri: Uri,
        actionLabel: String,
        sourceIsReadOnly: Boolean = true,
        mutate: suspend (inputFile: File, outputFile: File) -> Unit
    ): Result<DraftStateSnapshot> = withContext(Dispatchers.IO) {
        val baseResult = ensureWorkingCopy(sourceUri, sourceIsReadOnly)
        if (baseResult.isFailure) {
            return@withContext Result.failure(baseResult.exceptionOrNull() ?: IllegalStateException("No working copy"))
        }

        mutex.withLock {
            val active = currentFile
                ?: return@withLock Result.failure(IllegalStateException("Active draft missing"))
            val nextFile = tempFileManager.createTempFile("draft_rev_", ".pdf")
            try {
                mutate(active, nextFile)
                if (!validator.validate(nextFile)) {
                    tempFileManager.deleteSafely(nextFile)
                    return@withLock Result.failure(
                        IllegalStateException("Edited PDF failed structural validation; prior draft preserved.")
                    )
                }

                // Clear redo snapshots since we branched history
                while (redoStack.isNotEmpty()) {
                    val popped = redoStack.removeLast()
                    deleteIfNotBaseLocked(popped.file)
                }

                // Push current file onto undo stack
                undoStack.addLast(DraftHistoryEntry(file = active, label = actionLabel))
                while (undoStack.size > MAX_HISTORY_DEPTH) {
                    val oldest = undoStack.removeFirst()
                    deleteIfNotBaseLocked(oldest.file)
                }

                currentFile = nextFile
                Result.success(buildSnapshotLocked(actionLabel))
            } catch (t: Throwable) {
                tempFileManager.deleteSafely(nextFile)
                Result.failure(t)
            }
        }
    }

    suspend fun undo(): DraftStateSnapshot? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val prev = undoStack.removeLastOrNull() ?: return@withLock null
            val active = currentFile
            if (active != null) {
                redoStack.addLast(DraftHistoryEntry(file = active, label = prev.label))
            }
            currentFile = prev.file
            buildSnapshotLocked("Undid ${prev.label}")
        }
    }

    suspend fun redo(): DraftStateSnapshot? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = redoStack.removeLastOrNull() ?: return@withLock null
            val active = currentFile
            if (active != null) {
                undoStack.addLast(DraftHistoryEntry(file = active, label = next.label))
            }
            currentFile = next.file
            buildSnapshotLocked("Redid ${next.label}")
        }
    }

    /**
     * Marks the current draft bytes as saved & verified on disk (clearing `isDirty` while keeping
     * undo/redo snapshots available so the user can still undo if desired, which will re-dirty).
     */
    suspend fun markCurrentDraftSavedVerified(newSourceUriString: String? = null): DraftStateSnapshot =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                currentFile?.let { file ->
                    if (file.exists()) {
                        lastSavedFileHash = PdfSaveManager.computeSha256(file)
                    }
                }
                if (!newSourceUriString.isNullOrBlank()) {
                    sourceUriString = newSourceUriString
                }
                buildSnapshotLocked("Saved verified copy")
            }
        }

    suspend fun discardAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            clearLocked()
        }
    }

    private fun buildSnapshotLocked(label: String?): DraftStateSnapshot {
        val active = currentFile
        val currentHash = active?.takeIf { it.exists() }?.let { runCatching { PdfSaveManager.computeSha256(it) }.getOrNull() }
        val dirty = currentHash != null && lastSavedFileHash != null && currentHash != lastSavedFileHash
        return DraftStateSnapshot(
            sourceUriString = sourceUriString,
            activeDraftFile = active,
            undoDepth = undoStack.size,
            redoDepth = redoStack.size,
            isDirty = dirty,
            isWorkingCopyFromReadOnly = isWorkingCopyFromReadOnly,
            lastActionLabel = label
        )
    }

    private fun deleteIfNotBaseLocked(file: File) {
        if (file != baseFile && file != currentFile) {
            tempFileManager.deleteSafely(file)
        }
    }

    private fun clearLocked() {
        val toDelete = mutableSetOf<File>()
        baseFile?.let { toDelete.add(it) }
        currentFile?.let { toDelete.add(it) }
        undoStack.forEach { toDelete.add(it.file) }
        redoStack.forEach { toDelete.add(it.file) }
        undoStack.clear()
        redoStack.clear()
        baseFile = null
        currentFile = null
        lastSavedFileHash = null
        sourceUriString = ""
        isWorkingCopyFromReadOnly = false
        toDelete.forEach { tempFileManager.deleteSafely(it) }
    }

    private companion object {
        const val MAX_HISTORY_DEPTH = 15
    }
}
