package com.example.paperleaf.pdf

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Offline Apache PDFBox text extractor powering:
 * - Full-document text search & text copy on Android 9–12 fallback devices (where PdfRenderer lacks a text layer)
 * - Reflow / Reader mode (Liquid-style clean paragraph view) across all Android versions
 * - Built-in Read Aloud (TextToSpeech) page narration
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

    fun searchDocument(
        uri: Uri,
        query: String,
        password: String? = null
    ): Flow<List<PdfSearchMatch>> = flow {
        val needle = query.trim()
        if (needle.isEmpty()) {
            emit(emptyList())
            return@flow
        }
        val matches = mutableListOf<PdfSearchMatch>()
        loadDocument(uri, password).use { doc ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            for (pageIdx in 0 until doc.numberOfPages) {
                coroutineContext.ensureActive()
                stripper.startPage = pageIdx + 1
                stripper.endPage = pageIdx + 1
                val text = stripper.getText(doc)
                var searchFrom = 0
                var matchOnPage = 0
                while (searchFrom < text.length) {
                    val found = text.indexOf(needle, startIndex = searchFrom, ignoreCase = true)
                    if (found < 0) break
                    matches.add(PdfSearchMatch(pageIndex = pageIdx, matchIndexOnPage = matchOnPage))
                    matchOnPage++
                    searchFrom = found + needle.length
                }
                if (pageIdx % 4 == 3 || pageIdx == doc.numberOfPages - 1) {
                    emit(matches.toList())
                }
            }
        }
    }.flowOn(Dispatchers.IO)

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
