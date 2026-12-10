package com.example.paperleaf.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.paperleaf.security.TemporaryFileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/**
 * Native Android [PdfRenderer] fallback engine for compatible basic viewing operations
 * when AndroidX PDF / SDK extension 13+ is unavailable, enhanced with offline Apache PDFBox
 * text search so Android 9–12 devices also support search and text copy.
 */
class NativePdfEngine(
    private val context: Context,
    private val tempFileManager: TemporaryFileManager,
    private val textExtractor: PdfBoxTextExtractor? = null
) : PdfEngine {

    override val backend: PdfBackend = PdfBackend.NATIVE_RENDERER

    override suspend fun open(
        uri: Uri,
        password: String?
    ): PdfDocumentSession = withContext(Dispatchers.IO) {
        var descriptor: ParcelFileDescriptor? = null
        var spillFile: File? = null

        try {
            descriptor = try {
                context.contentResolver.openFileDescriptor(uri, "r")
            } catch (e: SecurityException) {
                throw PdfLoadException(PdfErrorKind.PERMISSION_LOST, "Read permission lost", e)
            } catch (e: FileNotFoundException) {
                throw PdfLoadException(PdfErrorKind.FILE_NOT_FOUND, "File not found", e)
            }

            if (descriptor == null) {
                throw PdfLoadException(PdfErrorKind.FILE_NOT_FOUND, "Unable to open document")
            }

            val renderer = try {
                PdfRenderer(descriptor)
            } catch (e: IOException) {
                // Some document providers return a non-seekable pipe; spill safely to private cache.
                descriptor.close()
                descriptor = null
                val temp = spillToTempFile(uri)
                spillFile = temp
                descriptor = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
                PdfRenderer(descriptor)
            }

            NativePdfSession(
                sessionId = UUID.randomUUID().toString(),
                sourceUri = uri,
                password = password,
                renderer = renderer,
                descriptor = descriptor,
                spillFile = spillFile,
                tempFileManager = tempFileManager,
                textExtractor = textExtractor
            )
        } catch (e: PdfLoadException) {
            runCatching { descriptor?.close() }
            tempFileManager.deleteSafely(spillFile)
            throw e
        } catch (e: SecurityException) {
            runCatching { descriptor?.close() }
            tempFileManager.deleteSafely(spillFile)
            val msg = e.message.orEmpty().lowercase()
            if (msg.contains("password")) {
                val kind = if (password.isNullOrEmpty()) {
                    PdfErrorKind.PASSWORD_REQUIRED
                } else {
                    PdfErrorKind.WRONG_PASSWORD
                }
                throw PdfLoadException(kind, "Password required or unsupported on fallback renderer", e)
            }
            throw PdfLoadException(PdfErrorKind.PERMISSION_LOST, "Permission denied", e)
        } catch (e: OutOfMemoryError) {
            runCatching { descriptor?.close() }
            tempFileManager.deleteSafely(spillFile)
            throw PdfLoadException(PdfErrorKind.OUT_OF_MEMORY_PREVENTED, "Memory limit reached", e)
        } catch (e: IOException) {
            runCatching { descriptor?.close() }
            tempFileManager.deleteSafely(spillFile)
            throw PdfLoadException(PdfErrorKind.CORRUPT_PDF, "Corrupted or invalid PDF file", e)
        } catch (e: Throwable) {
            runCatching { descriptor?.close() }
            tempFileManager.deleteSafely(spillFile)
            throw PdfLoadException(PdfErrorKind.UNSUPPORTED_PDF, "Unsupported PDF document", e)
        }
    }

    private fun spillToTempFile(uri: Uri): File {
        val tempFile = tempFileManager.createTempFile(prefix = "view_", suffix = ".pdf")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw PdfLoadException(PdfErrorKind.FILE_NOT_FOUND, "Unable to open input stream")
            input.use { stream ->
                tempFile.outputStream().use { out ->
                    stream.copyTo(out, bufferSize = 32 * 1024)
                    out.flush()
                }
            }
            return tempFile
        } catch (e: Throwable) {
            tempFileManager.deleteSafely(tempFile)
            throw e
        }
    }
}

private class NativePdfSession(
    override val sessionId: String,
    private val sourceUri: Uri,
    private val password: String?,
    private val renderer: PdfRenderer,
    private val descriptor: ParcelFileDescriptor,
    private val spillFile: File?,
    private val tempFileManager: TemporaryFileManager,
    private val textExtractor: PdfBoxTextExtractor?
) : PdfDocumentSession {

    private val mutex = Mutex()
    @Volatile
    private var closed = false
    private val sizeCache = ConcurrentHashMap<Int, PdfPageSize>()

    override val pageCount: Int = renderer.pageCount

    override val info: PdfDocumentInfo = PdfDocumentInfo(
        pageCount = pageCount,
        isPasswordProtected = !password.isNullOrEmpty(),
        hasForms = false,
        backend = PdfBackend.NATIVE_RENDERER
    )

    override fun search(query: String): Flow<List<PdfSearchMatch>> {
        return textExtractor?.searchDocument(sourceUri, query, password) ?: flowOf(emptyList())
    }

    override suspend fun getOutline(): List<PdfOutlineEntry> {
        return textExtractor?.extractOutline(sourceUri, password) ?: emptyList()
    }

    override suspend fun getPageSize(pageIndex: Int): PdfPageSize {
        require(pageIndex in 0 until pageCount) { "Invalid page index: $pageIndex" }
        sizeCache[pageIndex]?.let { cached ->
            if (!closed) return cached
        }
        return withContext(Dispatchers.IO) {
            coroutineContext.ensureActive()
            mutex.withLock {
                coroutineContext.ensureActive()
                check(!closed) { "PDF session is closed" }
                sizeCache[pageIndex]?.let { return@withLock it }
                renderer.openPage(pageIndex).use { page ->
                    val measured = PdfPageSize(
                        pageIndex = pageIndex,
                        widthPoints = page.width.coerceAtLeast(1),
                        heightPoints = page.height.coerceAtLeast(1)
                    )
                    sizeCache[pageIndex] = measured
                    measured
                }
            }
        }
    }

    override suspend fun renderPage(
        pageIndex: Int,
        targetWidth: Int
    ): Bitmap = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        mutex.withLock {
            coroutineContext.ensureActive()
            check(!closed) { "PDF session is closed" }
            require(pageIndex in 0 until pageCount) { "Invalid page index: $pageIndex" }

            renderer.openPage(pageIndex).use { page ->
                val safeWidth = page.width.coerceAtLeast(1)
                val safeHeight = page.height.coerceAtLeast(1)
                sizeCache.putIfAbsent(
                    pageIndex,
                    PdfPageSize(
                        pageIndex = pageIndex,
                        widthPoints = safeWidth,
                        heightPoints = safeHeight
                    )
                )
                val scale = minOf(
                    targetWidth.coerceIn(1, MAX_BITMAP_DIMENSION).toFloat() / safeWidth,
                    MAX_BITMAP_DIMENSION.toFloat() / safeHeight
                )

                val width = (safeWidth * scale).roundToInt().coerceIn(1, MAX_BITMAP_DIMENSION)
                val height = (safeHeight * scale).roundToInt().coerceIn(1, MAX_BITMAP_DIMENSION)

                val bitmap = try {
                    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                } catch (oom: OutOfMemoryError) {
                    throw PdfLoadException(
                        PdfErrorKind.OUT_OF_MEMORY_PREVENTED,
                        "Bitmap allocation exceeded safe memory limit",
                        oom
                    )
                }

                bitmap.eraseColor(Color.WHITE)
                try {
                    page.render(
                        bitmap,
                        null,
                        null,
                        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                    )
                    bitmap
                } catch (error: Throwable) {
                    bitmap.recycle()
                    throw error
                }
            }
        }
    }

    override suspend fun close() {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (!closed) {
                    closed = true
                    runCatching { renderer.close() }
                    runCatching { descriptor.close() }
                    tempFileManager.deleteSafely(spillFile)
                }
            }
        }
    }

    private companion object {
        const val MAX_BITMAP_DIMENSION = 2048
    }
}
