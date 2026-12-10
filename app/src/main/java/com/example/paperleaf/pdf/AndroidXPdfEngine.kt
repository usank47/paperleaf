package com.example.paperleaf.pdf

import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import androidx.pdf.PdfDocument
import com.example.paperleaf.security.SandboxedPdfLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/**
 * Primary PDF engine backed by AndroidX PDF (`androidx.pdf:pdf-document-service`) and
 * [SandboxedPdfLoader] so parsing and rendering run in an isolated sandboxed service process.
 */
class AndroidXPdfEngine(
    private val sandboxedLoader: SandboxedPdfLoader
) : PdfEngine {

    override val backend: PdfBackend = PdfBackend.ANDROIDX

    override suspend fun open(
        uri: Uri,
        password: String?
    ): PdfDocumentSession {
        val document = sandboxedLoader.openDocument(uri = uri, password = password)
        return AndroidXPdfSession(
            sessionId = UUID.randomUUID().toString(),
            document = document,
            isPasswordProtected = !password.isNullOrEmpty()
        )
    }
}

private class AndroidXPdfSession(
    override val sessionId: String,
    private val document: PdfDocument,
    isPasswordProtected: Boolean
) : PdfDocumentSession {

    private val closeMutex = Mutex()
    @Volatile
    private var closed = false
    private val pageSizeCache = ConcurrentHashMap<Int, PdfPageSize>()

    override val pageCount: Int = document.pageCount

    override val info: PdfDocumentInfo = PdfDocumentInfo(
        pageCount = pageCount,
        isPasswordProtected = isPasswordProtected,
        hasForms = document.formType != PdfDocument.PDF_FORM_TYPE_NONE,
        backend = PdfBackend.ANDROIDX
    )

    override suspend fun getPageSize(pageIndex: Int): PdfPageSize {
        check(!closed) { "PDF session is closed" }
        require(pageIndex in 0 until pageCount) { "Invalid page index: $pageIndex" }
        pageSizeCache[pageIndex]?.let { return it }

        return withContext(Dispatchers.IO) {
            coroutineContext.ensureActive()
            check(!closed) { "PDF session is closed" }
            pageSizeCache[pageIndex]?.let { return@withContext it }

            val pageInfo = document.getPageInfo(pageIndex)
            val size = PdfPageSize(
                pageIndex = pageIndex,
                widthPoints = pageInfo.width.coerceAtLeast(1),
                heightPoints = pageInfo.height.coerceAtLeast(1)
            )
            pageSizeCache[pageIndex] = size
            size
        }
    }

    override suspend fun renderPage(
        pageIndex: Int,
        targetWidth: Int
    ): Bitmap = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        check(!closed) { "PDF session is closed" }
        require(pageIndex in 0 until pageCount) { "Invalid page index: $pageIndex" }

        val pageSize = getPageSize(pageIndex)
        val scale = minOf(
            targetWidth.coerceIn(1, MAX_BITMAP_DIMENSION).toFloat() / pageSize.widthPoints,
            MAX_BITMAP_DIMENSION.toFloat() / pageSize.heightPoints
        )
        val width = (pageSize.widthPoints * scale).roundToInt().coerceIn(1, MAX_BITMAP_DIMENSION)
        val height = (pageSize.heightPoints * scale).roundToInt().coerceIn(1, MAX_BITMAP_DIMENSION)

        val source = document.getPageBitmapSource(pageIndex)
        try {
            source.getBitmap(Size(width, height), null)
        } catch (oom: OutOfMemoryError) {
            throw PdfLoadException(
                PdfErrorKind.OUT_OF_MEMORY_PREVENTED,
                "Memory limit reached while rendering page",
                oom
            )
        }
    }

    override fun search(query: String): Flow<List<PdfSearchMatch>> = flow {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || closed || pageCount <= 0) {
            emit(emptyList())
            return@flow
        }

        val accumulated = mutableListOf<PdfSearchMatch>()
        val batchSize = 20
        var startPage = 0
        while (startPage < pageCount && !closed) {
            coroutineContext.ensureActive()
            val endPage = minOf(startPage + batchSize - 1, pageCount - 1)
            val sparseResults = document.searchDocument(trimmed, startPage..endPage)
            for (i in 0 until sparseResults.size()) {
                val pageNum = sparseResults.keyAt(i)
                val matchesOnPage = sparseResults.valueAt(i)
                matchesOnPage.forEachIndexed { idx, _ ->
                    accumulated.add(
                        PdfSearchMatch(
                            pageIndex = pageNum,
                            matchIndexOnPage = idx
                        )
                    )
                }
            }
            emit(accumulated.toList())
            startPage = endPage + 1
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun close() {
        withContext(Dispatchers.IO) {
            closeMutex.withLock {
                if (!closed) {
                    closed = true
                    runCatching { document.close() }
                }
            }
        }
    }

    private companion object {
        const val MAX_BITMAP_DIMENSION = 2048
    }
}
