package com.example.paperleaf.pdf

import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

data class PdfPageSize(
    val pageIndex: Int,
    val widthPoints: Int,
    val heightPoints: Int
)

data class PdfOutlineEntry(
    val title: String,
    val pageIndex: Int,
    val level: Int = 0
)

data class PdfSearchMatch(
    val pageIndex: Int,
    val matchIndexOnPage: Int,
    val snippet: String = ""
)

data class PdfDocumentInfo(
    val pageCount: Int,
    val isPasswordProtected: Boolean = false,
    val hasForms: Boolean = false,
    val backend: PdfBackend
)

enum class PdfErrorKind {
    UNSUPPORTED_PDF,
    CORRUPT_PDF,
    WRONG_PASSWORD,
    PASSWORD_REQUIRED,
    PERMISSION_LOST,
    FILE_NOT_FOUND,
    CANNOT_WRITE_DESTINATION,
    OUT_OF_MEMORY_PREVENTED,
    EDITING_UNSUPPORTED
}

class PdfLoadException(
    val kind: PdfErrorKind,
    override val message: String,
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * Engine-agnostic PDF abstraction preventing UI and ViewModels from depending directly
 * on AndroidX PDF or Android platform PdfRenderer.
 */
interface PdfEngine {
    val backend: PdfBackend

    suspend fun open(
        uri: Uri,
        password: String? = null
    ): PdfDocumentSession
}

interface PdfDocumentSession {
    val sessionId: String
    val pageCount: Int
    val info: PdfDocumentInfo

    suspend fun getPageSize(pageIndex: Int): PdfPageSize

    suspend fun renderPage(
        pageIndex: Int,
        targetWidth: Int
    ): Bitmap

    fun search(query: String): Flow<List<PdfSearchMatch>> = emptyFlow()

    suspend fun getOutline(): List<PdfOutlineEntry> = emptyList()

    suspend fun close()
}
