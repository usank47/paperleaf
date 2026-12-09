package com.example.paperleaf.security

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Manages private temporary working files under app cache exclusively when required for
 * non-seekable PDF providers or staged save-as-copy validation.
 *
 * All files are isolated under [TEMP_DIR_NAME] and cleaned on completion, cancellation, and
 * startup crash recovery.
 */
class TemporaryFileManager(
    private val cacheRoot: File
) {
    constructor(context: Context) : this(context.cacheDir)

    private val tempDir: File
        get() = File(cacheRoot, TEMP_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun createTempFile(prefix: String = "paperleaf_", suffix: String = ".pdf"): File {
        val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val fileName = "${safePrefix}${UUID.randomUUID()}$suffix"
        return File(tempDir, fileName)
    }

    fun createExportDir(prefix: String = "export_"): File {
        val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val exportsRoot = File(cacheRoot, EXPORTS_DIR_NAME).apply { if (!exists()) mkdirs() }
        return File(exportsRoot, "${safePrefix}${UUID.randomUUID()}").apply { mkdirs() }
    }

    fun deleteSafely(file: File?): Boolean {
        if (file == null) return false
        return try {
            if (!file.exists()) true
            else if (file.isDirectory) file.deleteRecursively()
            else file.delete()
        } catch (_: SecurityException) {
            false
        }
    }

    suspend fun cleanupAll(): Int = withContext(Dispatchers.IO) {
        var deletedCount = 0
        listOf(File(cacheRoot, TEMP_DIR_NAME), File(cacheRoot, EXPORTS_DIR_NAME)).forEach { dir ->
            if (dir.exists()) {
                dir.listFiles()?.forEach { child ->
                    if (deleteSafely(child)) {
                        deletedCount++
                    }
                }
            }
        }
        deletedCount
    }

    suspend fun currentTempBytes(): Long = withContext(Dispatchers.IO) {
        fun File.recursiveLength(): Long =
            if (isDirectory) listFiles()?.sumOf { it.recursiveLength() } ?: 0L else length()
        listOf(File(cacheRoot, TEMP_DIR_NAME), File(cacheRoot, EXPORTS_DIR_NAME))
            .filter { it.exists() }
            .sumOf { it.recursiveLength() }
    }

    companion object {
        const val TEMP_DIR_NAME = "paperleaf_tmp"
        const val EXPORTS_DIR_NAME = "paperleaf_exports"
    }
}
