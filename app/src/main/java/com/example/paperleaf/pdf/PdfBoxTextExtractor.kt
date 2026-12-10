package com.example.paperleaf.pdf

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

data class PdfInternalLink(
    val sourcePageIndex: Int,
    val destinationPageIndex: Int,
    val label: String,
    val normalizedLeft: Float,
    val normalizedTop: Float,
    val normalizedRight: Float,
    val normalizedBottom: Float
)

data class PdfSearchProgress(
    val matches: List<PdfSearchMatch>,
    val scannedPages: Int,
    val totalPages: Int
)

/**
 * Offline Apache PDFBox text, outline, and internal-link extractor powering:
 * - Full-document cancellable text search across all Android API levels (`CAN-SEARCH-001`, `CAN-SEARCH-002`)
 * - Reflow / Reader mode across all Android versions (`CAN-REFLOW-001`, `CAN-REFLOW-002`)
 * - Built-in offline Read Aloud (TextToSpeech) narration (`CAN-AUDIO-001`)
 * - Nested Document Outline / TOC extraction on ALL APIs (`CAN-NAV-005`, `CAN-NAV-006`)
 * - Internal PDF GoTo Link extraction for clickable & accessible jump navigation (`CAN-NAV-001`)
 */
class PdfBoxTextExtractor(
    private val context: Context
) {
    suspend fun extractPageText(
        uri: Uri,
        pageIndex: Int,
        password: String? = null
    ): String = withContext(Dispatchers.IO) {
        loadDocument(uri, password).use { doc ->
            if (pageIndex !in 0 until doc.numberOfPages) return@withContext ""
            val stripper = PDFTextStripper().apply {
                startPage = pageIndex + 1
                endPage = pageIndex + 1
                sortByPosition = true
            }
            stripper.getText(doc).trim()
        }
    }

    suspend fun extractAllPagesText(
        uri: Uri,
        password: String? = null
    ): List<String> = withContext(Dispatchers.IO) {
        loadDocument(uri, password).use { doc ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            List(doc.numberOfPages) { idx ->
                coroutineContext.ensureActive()
                stripper.startPage = idx + 1
                stripper.endPage = idx + 1
                stripper.getText(doc).trim()
            }
        }
    }

    /**
     * Extracts nested Document Outline / Table of Contents entries across all Android versions
     * (`CAN-NAV-005`, `CAN-NAV-006`).
     */
    suspend fun extractOutline(
        uri: Uri,
        password: String? = null
    ): List<PdfOutlineEntry> = withContext(Dispatchers.IO) {
        runCatching {
            loadDocument(uri, password).use { doc ->
                val root = doc.documentCatalog.documentOutline ?: return@use emptyList()
                val result = mutableListOf<PdfOutlineEntry>()
                fun walk(item: PDOutlineItem?, depth: Int) {
                    var current = item
                    while (current != null) {
                        val destPage = resolveOutlineItemPage(doc, current)
                        val title = current.title?.trim().orEmpty()
                        if (title.isNotEmpty() && destPage != null && destPage in 0 until doc.numberOfPages) {
                            result.add(PdfOutlineEntry(title = title, pageIndex = destPage, level = depth))
                        }
                        if (depth < 5) {
                            walk(current.firstChild, depth + 1)
                        }
                        current = current.nextSibling
                    }
                }
                walk(root.firstChild, 0)
                result
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Extracts internal GoTo PDF links (`PDAnnotationLink`) on [pageIndex] (`CAN-NAV-001`).
     */
    suspend fun extractPageInternalLinks(
        uri: Uri,
        pageIndex: Int,
        password: String? = null
    ): List<PdfInternalLink> = withContext(Dispatchers.IO) {
        runCatching {
            loadDocument(uri, password).use { doc ->
                if (pageIndex !in 0 until doc.numberOfPages) return@use emptyList()
                val page = doc.getPage(pageIndex)
                val box = page.cropBox ?: page.mediaBox
                val pageW = box.width.coerceAtLeast(1f)
                val pageH = box.height.coerceAtLeast(1f)

                page.annotations.mapIndexedNotNull { idx, annot ->
                    if (annot !is PDAnnotationLink) return@mapIndexedNotNull null
                    val destPage = resolveDestinationPage(doc, annot.destination)
                        ?: (annot.action as? PDActionGoTo)?.let { resolveDestinationPage(doc, it.destination) }
                        ?: return@mapIndexedNotNull null
                    if (destPage !in 0 until doc.numberOfPages) return@mapIndexedNotNull null

                    val rect = annot.rectangle ?: return@mapIndexedNotNull null
                    val left = ((rect.lowerLeftX - box.lowerLeftX) / pageW).coerceIn(0f, 1f)
                    val right = ((rect.upperRightX - box.lowerLeftX) / pageW).coerceIn(0f, 1f)
                    val top = ((box.upperRightY - rect.upperRightY) / pageH).coerceIn(0f, 1f)
                    val bottom = ((box.upperRightY - rect.lowerLeftY) / pageH).coerceIn(0f, 1f)
                    val label = annot.contents?.takeIf { it.isNotBlank() }
                        ?: "Link ${idx + 1} → Page ${destPage + 1}"

                    PdfInternalLink(
                        sourcePageIndex = pageIndex,
                        destinationPageIndex = destPage,
                        label = label,
                        normalizedLeft = left,
                        normalizedTop = top,
                        normalizedRight = right,
                        normalizedBottom = bottom
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun searchDocument(
        uri: Uri,
        query: String,
        password: String? = null
    ): Flow<List<PdfSearchMatch>> = flow {
        searchDocumentWithProgress(uri, query, password).collect { progress ->
            emit(progress.matches)
        }
    }

    fun searchDocumentWithProgress(
        uri: Uri,
        query: String,
        password: String? = null
    ): Flow<PdfSearchProgress> = flow {
        val needle = query.trim()
        if (needle.isEmpty()) {
            emit(PdfSearchProgress(emptyList(), 0, 0))
            return@flow
        }
        val matches = mutableListOf<PdfSearchMatch>()
        loadDocument(uri, password).use { doc ->
            val total = doc.numberOfPages
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            for (pageIdx in 0 until total) {
                coroutineContext.ensureActive()
                stripper.startPage = pageIdx + 1
                stripper.endPage = pageIdx + 1
                val text = stripper.getText(doc)
                var searchFrom = 0
                var matchOnPage = 0
                while (searchFrom < text.length) {
                    coroutineContext.ensureActive()
                    val found = text.indexOf(needle, startIndex = searchFrom, ignoreCase = true)
                    if (found < 0) break
                    matches.add(PdfSearchMatch(pageIndex = pageIdx, matchIndexOnPage = matchOnPage))
                    matchOnPage++
                    searchFrom = found + needle.length
                }
                if (pageIdx % 2 == 1 || pageIdx == total - 1) {
                    emit(PdfSearchProgress(matches.toList(), pageIdx + 1, total))
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun resolveOutlineItemPage(doc: PDDocument, item: PDOutlineItem): Int? {
        runCatching { item.findDestinationPage(doc) }.getOrNull()?.let { page ->
            val idx = doc.pages.indexOf(page)
            if (idx >= 0) return idx
        }
        val dest = runCatching { item.destination }.getOrNull()
        resolveDestinationPage(doc, dest)?.let { return it }
        val goTo = runCatching { item.action as? PDActionGoTo }.getOrNull()
        return goTo?.let { resolveDestinationPage(doc, it.destination) }
    }

    private fun resolveDestinationPage(doc: PDDocument, dest: PDDestination?): Int? {
        if (dest == null) return null
        val resolved: PDDestination = if (dest is PDNamedDestination) {
            runCatching { doc.documentCatalog.findNamedDestinationPage(dest) }.getOrNull() ?: return null
        } else {
            dest
        }
        if (resolved is PDPageDestination) {
            resolved.page?.let { p ->
                val idx = doc.pages.indexOf(p)
                if (idx >= 0) return idx
            }
            val num = resolved.retrievePageNumber()
            if (num >= 0) return num
            if (resolved.pageNumber >= 0) return resolved.pageNumber
        }
        return null
    }

    private fun loadDocument(uri: Uri, password: String?): PDDocument {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open PDF stream for text extraction")
        return stream.use { input ->
            if (password.isNullOrEmpty()) {
                PDDocument.load(input)
            } else {
                PDDocument.load(input, password)
            }
        }
    }
}
