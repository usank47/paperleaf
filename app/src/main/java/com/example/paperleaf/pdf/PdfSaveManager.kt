package com.example.paperleaf.pdf

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.paperleaf.security.TemporaryFileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlin.coroutines.coroutineContext

sealed class PdfSaveResult {
    data class Success(val destinationUri: Uri, val bytesWritten: Long) : PdfSaveResult()
    data class Failure(val errorKind: PdfErrorKind, val message: String) : PdfSaveResult()
}

/**
 * Validates that a staged PDF file is non-empty, starts with the `%PDF-` magic header,
 * and can be reopened structurally before Paperleaf declares a save successful.
 */
fun interface PdfOutputValidator {
    fun validate(file: File): Boolean
}

object DefaultPdfOutputValidator : PdfOutputValidator {
    private val PDF_MAGIC = "%PDF-".toByteArray(Charsets.US_ASCII)

    override fun validate(file: File): Boolean {
        if (!file.exists() || file.length() < PDF_MAGIC.size) return false
        val header = ByteArray(PDF_MAGIC.size)
        val read = file.inputStream().use { it.read(header) }
        if (read < PDF_MAGIC.size || !header.contentEquals(PDF_MAGIC)) return false

        // Confirm structural reopenability when platform PdfRenderer is available.
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount > 0
                }
            }
        } catch (_: LinkageError) {
            // Pure JVM unit test without Android PdfRenderer runtime: header + EOF check.
            hasPdfEofMarker(file)
        } catch (_: UnsupportedOperationException) {
            hasPdfEofMarker(file)
        } catch (_: Exception) {
            false
        }
    }

    private fun hasPdfEofMarker(file: File): Boolean {
        return try {
            val tailSize = minOf(file.length(), 1024L).toInt()
            val tail = ByteArray(tailSize)
            file.inputStream().use { input ->
                val skipBytes = (file.length() - tailSize).coerceAtLeast(0L)
                if (skipBytes > 0) input.skip(skipBytes)
                input.read(tail)
            }
            String(tail, Charsets.US_ASCII).contains("%%EOF")
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * Enforces Paperleaf's original-preservation save pipeline:
 * 1. Write complete output to a private staging file via [TemporaryFileManager].
 * 2. Flush and close staging file streams.
 * 3. Validate generated PDF integrity and reopenability.
 * 4. Stream verified bytes to the SAF destination URI (Save As Copy).
 * 5. Always delete temporary staging files on completion or error.
 *
 * A failed save never modifies, truncates, or corrupts the user's original source PDF.
 */
class PdfSaveManager(
    private val tempFileManager: TemporaryFileManager,
    private val openDestination: (Uri) -> OutputStream?,
    private val openSourceStream: (Uri) -> java.io.InputStream?,
    private val validator: PdfOutputValidator = DefaultPdfOutputValidator
) {
    constructor(
        context: Context,
        tempFileManager: TemporaryFileManager,
        validator: PdfOutputValidator = DefaultPdfOutputValidator
    ) : this(
        tempFileManager = tempFileManager,
        openDestination = { uri -> context.contentResolver.openOutputStream(uri, "wt") },
        openSourceStream = { uri -> context.contentResolver.openInputStream(uri) },
        validator = validator
    )

    suspend fun saveCopyFromUri(
        sourceUri: Uri,
        destinationUri: Uri
    ): PdfSaveResult = saveWithStagedWriter(destinationUri) { stagingFile ->
        val input = openSourceStream(sourceUri)
            ?: throw PdfLoadException(PdfErrorKind.PERMISSION_LOST, "Source URI cannot be read")
        input.use { src ->
            FileOutputStream(stagingFile).use { dst ->
                src.copyTo(dst, bufferSize = 32 * 1024)
                dst.flush()
                runCatching { dst.fd.sync() }
            }
        }
    }

    /**
     * Executes staged write -> flush/close -> validate -> copy to SAF destination -> cleanup.
     * Can be invoked with AndroidX `PdfWriteHandle.writeTo(pfd)` or any stream writer.
     */
    suspend fun saveWithStagedWriter(
        destinationUri: Uri,
        writeToStaging: suspend (File) -> Unit
    ): PdfSaveResult = withContext(Dispatchers.IO) {
        val stagingFile = tempFileManager.createTempFile(prefix = "save_stage_", suffix = ".pdf")
        try {
            coroutineContext.ensureActive()
            writeToStaging(stagingFile)

            coroutineContext.ensureActive()
            if (!validator.validate(stagingFile)) {
                return@withContext PdfSaveResult.Failure(
                    PdfErrorKind.CANNOT_WRITE_DESTINATION,
                    "Generated PDF failed integrity validation"
                )
            }

            val bytesToCopy = stagingFile.length()
            val destStream = try {
                openDestination(destinationUri)
            } catch (e: SecurityException) {
                return@withContext PdfSaveResult.Failure(
                    PdfErrorKind.PERMISSION_LOST,
                    "Destination permission revoked"
                )
            } catch (e: IOException) {
                return@withContext PdfSaveResult.Failure(
                    PdfErrorKind.CANNOT_WRITE_DESTINATION,
                    "Unable to open destination for writing"
                )
            }

            if (destStream == null) {
                return@withContext PdfSaveResult.Failure(
                    PdfErrorKind.CANNOT_WRITE_DESTINATION,
                    "Destination provider returned null output stream"
                )
            }

            destStream.use { out ->
                stagingFile.inputStream().use { stagedIn ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = stagedIn.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }

            PdfSaveResult.Success(destinationUri = destinationUri, bytesWritten = bytesToCopy)
        } catch (e: PdfLoadException) {
            PdfSaveResult.Failure(e.kind, e.message)
        } catch (e: SecurityException) {
            PdfSaveResult.Failure(PdfErrorKind.PERMISSION_LOST, "Access permission lost during save")
        } catch (e: IOException) {
            PdfSaveResult.Failure(PdfErrorKind.CANNOT_WRITE_DESTINATION, "I/O error while saving PDF")
        } catch (e: OutOfMemoryError) {
            PdfSaveResult.Failure(PdfErrorKind.OUT_OF_MEMORY_PREVENTED, "Out of memory during save")
        } finally {
            tempFileManager.deleteSafely(stagingFile)
        }
    }
}
