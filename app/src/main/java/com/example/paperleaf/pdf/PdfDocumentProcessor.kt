package com.example.paperleaf.pdf

import android.graphics.Bitmap
import android.net.Uri
import java.io.File

enum class CompressionLevel(
    val label: String,
    val jpegQuality: Float,
    val maxImageDimension: Int
) {
    LIGHT("Light (High Quality)", 0.85f, 2048),
    BALANCED("Balanced (Recommended)", 0.65f, 1400),
    STRONG("Strong (Smallest Size)", 0.45f, 960)
}

enum class ExportImageFormat(val extension: String, val mimeType: String) {
    PNG("png", "image/png"),
    JPEG("jpg", "image/jpeg")
}

data class CompressionSummary(
    val originalBytes: Long,
    val compressedBytes: Long,
    val imagesReencoded: Int
) {
    val savedPercent: Int
        get() = if (originalBytes > 0L) {
            (((originalBytes - compressedBytes).coerceAtLeast(0L) * 100L) / originalBytes).toInt()
        } else 0
}

/**
 * Complete offline Phase-2 structural PDF processor contract.
 * All destructive or transforming operations write exclusively to a user-chosen destination URI
 * via staged validation so the source PDF is never corrupted.
 */
interface PdfDocumentProcessor {
    val isSupported: Boolean

    suspend fun rotatePages(
        source: Uri,
        destination: Uri,
        pageIndices: Set<Int>,
        degrees: Int,
        password: String? = null
    ): Result<Unit>

    suspend fun reorderPages(
        source: Uri,
        destination: Uri,
        newOrder: List<Int>,
        password: String? = null
    ): Result<Unit>

    suspend fun deletePages(
        source: Uri,
        destination: Uri,
        pageIndices: Set<Int>,
        password: String? = null
    ): Result<Unit>

    suspend fun duplicatePages(
        source: Uri,
        destination: Uri,
        pageIndices: Set<Int>,
        password: String? = null
    ): Result<Unit>

    suspend fun insertBlankPage(
        source: Uri,
        destination: Uri,
        afterPageIndex: Int,
        password: String? = null
    ): Result<Unit>

    suspend fun extractPages(
        source: Uri,
        destination: Uri,
        pageIndices: List<Int>,
        password: String? = null
    ): Result<Unit>

    suspend fun cropPages(
        source: Uri,
        destination: Uri,
        pageIndices: Set<Int>,
        marginPoints: Float,
        password: String? = null
    ): Result<Unit>

    suspend fun mergePdfs(
        sources: List<Uri>,
        destination: Uri
    ): Result<Int>

    suspend fun splitPdfRange(
        source: Uri,
        destination: Uri,
        fromPageInclusive: Int,
        toPageInclusive: Int,
        password: String? = null
    ): Result<Int>

    suspend fun compressPdf(
        source: Uri,
        destination: Uri,
        level: CompressionLevel,
        password: String? = null
    ): Result<CompressionSummary>

    suspend fun encryptPdf(
        source: Uri,
        destination: Uri,
        userPassword: String,
        ownerPassword: String,
        allowPrinting: Boolean = true,
        allowCopy: Boolean = true,
        currentPassword: String? = null
    ): Result<Unit>

    suspend fun removePassword(
        source: Uri,
        destination: Uri,
        currentPassword: String
    ): Result<Unit>

    suspend fun imagesToPdf(
        imageUris: List<Uri>,
        destination: Uri
    ): Result<Int>

    suspend fun bitmapsToPdf(
        bitmaps: List<Bitmap>,
        destination: Uri
    ): Result<Int>

    suspend fun exportPagesToImages(
        source: Uri,
        outputDir: File,
        pageIndices: List<Int>,
        format: ExportImageFormat = ExportImageFormat.PNG,
        targetWidthPx: Int = 1400
    ): Result<List<File>>

    suspend fun exportTextDocument(
        source: Uri,
        destination: Uri,
        asHtml: Boolean = false,
        password: String? = null
    ): Result<Int>
}
