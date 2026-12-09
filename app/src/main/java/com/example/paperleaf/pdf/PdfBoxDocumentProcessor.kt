package com.example.paperleaf.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.paperleaf.security.TemporaryFileManager
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Genuine 100% offline Apache PDFBox-Android implementation of [PdfDocumentProcessor].
 * Every modifying operation writes through [PdfSaveManager] (staged temp file + PDF header/EOF
 * verification + atomic destination write) so source PDFs are never corrupted.
 */
class PdfBoxDocumentProcessor(
    private val context: Context,
    private val saveManager: PdfSaveManager,
    private val tempFileManager: TemporaryFileManager
) : PdfDocumentProcessor {

    override val isSupported: Boolean = true

    override suspend fun rotatePages(
        source: Uri,
        destination: Uri,
        pageIndices: Set<Int>,
        degrees: Int,
        password: String?
    ): Result<Unit> = runStagedDocumentOp(source, destination, password) { doc ->
        val normalized = ((degrees % 360) + 360) % 360
        for (idx in pageIndices) {
            if (idx in 0 until doc.numberOfPages) {
                val page = doc.getPage(idx)
                page.rotation = (page.rotation + normalized) % 360
            }
        }
    }

    override suspend fun reorderPages(
        source: Uri,
        destination: Uri,
        newOrder: List<Int>,
        password: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            loadDocument(source, password).use { srcDoc ->
                require(newOrder.isNotEmpty()) { "Reordered page list cannot be empty" }
                PDDocument().use { outDoc ->
                    for (idx in newOrder) {
                        if (idx in 0 until srcDoc.numberOfPages) {
                            outDoc.importPage(srcDoc.getPage(idx))
                        }
                    }
                    require(outDoc.numberOfPages > 0) { "No valid pages selected" }
                    saveDocumentStaged(outDoc, destination)
                }
            }
        }
    }

    override suspend fun deletePages(
        source: Uri,
        destination: Uri,
        pageIndices: Set<Int>,
        password: String?
    ): Result<Unit> = runStagedDocumentOp(source, destination, password) { doc ->
        val validRemovals = pageIndices.filter { it in 0 until doc.numberOfPages }.sortedDescending()
        require(validRemovals.size < doc.numberOfPages) { "A PDF must retain at least one page." }
        for (idx in validRemovals) {
            doc.removePage(idx)
        }
    }

    override suspend fun duplicatePages(
        source: Uri,
        destination: Uri,
        pageIndices: Set<Int>,
        password: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            loadDocument(source, password).use { srcDoc ->
                PDDocument().use { outDoc ->
                    for (idx in 0 until srcDoc.numberOfPages) {
                        outDoc.importPage(srcDoc.getPage(idx))
                        if (idx in pageIndices) {
                            outDoc.importPage(srcDoc.getPage(idx))
                        }
                    }
                    saveDocumentStaged(outDoc, destination)
                }
            }
        }
    }

    override suspend fun insertBlankPage(
        source: Uri,
        destination: Uri,
        afterPageIndex: Int,
        password: String?
    ): Result<Unit> = runStagedDocumentOp(source, destination, password) { doc ->
        val refBox = if (afterPageIndex in 0 until doc.numberOfPages) {
            doc.getPage(afterPageIndex).mediaBox
        } else {
            PDRectangle.LETTER
        }
        val blank = PDPage(PDRectangle(refBox.width, refBox.height))
        if (afterPageIndex in 0 until doc.numberOfPages) {
            doc.pages.insertAfter(blank, doc.getPage(afterPageIndex))
        } else {
            doc.addPage(blank)
        }
    }

    override suspend fun extractPages(
        source: Uri,
        destination: Uri,
        pageIndices: List<Int>,
        password: String?
    ): Result<Unit> = reorderPages(source, destination, pageIndices, password)

    override suspend fun cropPages(
        source: Uri,
        destination: Uri,
        pageIndices: Set<Int>,
        marginPoints: Float,
        password: String?
    ): Result<Unit> = runStagedDocumentOp(source, destination, password) { doc ->
        val safeMargin = marginPoints.coerceAtLeast(0f)
        for (idx in pageIndices) {
            if (idx in 0 until doc.numberOfPages) {
                val page = doc.getPage(idx)
                val box = page.cropBox ?: page.mediaBox
                val maxInsetX = (box.width - 72f).coerceAtLeast(0f) / 2f
                val maxInsetY = (box.height - 72f).coerceAtLeast(0f) / 2f
                val dx = min(safeMargin, maxInsetX)
                val dy = min(safeMargin, maxInsetY)
                page.cropBox = PDRectangle(
                    box.lowerLeftX + dx,
                    box.lowerLeftY + dy,
                    (box.width - 2f * dx).coerceAtLeast(72f),
                    (box.height - 2f * dy).coerceAtLeast(72f)
                )
            }
        }
    }

    override suspend fun mergePdfs(
        sources: List<Uri>,
        destination: Uri
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(sources.size >= 2) { "Select at least two PDF files to merge." }
            val tempCopies = mutableListOf<File>()
            try {
                val merger = PDFMergerUtility()
                var totalPages = 0
                for (uri in sources) {
                    coroutineContext.ensureActive()
                    val tempInput = tempFileManager.createTempFile("merge_in_", ".pdf")
                    tempCopies.add(tempInput)
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Cannot read one of the selected PDFs")
                    stream.use { input ->
                        tempInput.outputStream().use { out -> input.copyTo(out) }
                    }
                    PDDocument.load(tempInput).use { inspectDoc ->
                        totalPages += inspectDoc.numberOfPages
                    }
                    merger.addSource(tempInput)
                }

                val result = saveManager.saveWithStagedWriter(destination) { stagingFile ->
                    merger.destinationFileName = stagingFile.absolutePath
                    merger.mergeDocuments(null)
                }
                when (result) {
                    is PdfSaveResult.Success -> totalPages
                    is PdfSaveResult.Failure -> throw IllegalStateException(
                        "Failed to write merged PDF (${result.errorKind})"
                    )
                }
            } finally {
                tempCopies.forEach { tempFileManager.deleteSafely(it) }
            }
        }
    }

    override suspend fun splitPdfRange(
        source: Uri,
        destination: Uri,
        fromPageInclusive: Int,
        toPageInclusive: Int,
        password: String?
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            loadDocument(source, password).use { srcDoc ->
                val start = fromPageInclusive.coerceIn(0, (srcDoc.numberOfPages - 1).coerceAtLeast(0))
                val end = toPageInclusive.coerceIn(start, (srcDoc.numberOfPages - 1).coerceAtLeast(0))
                PDDocument().use { outDoc ->
                    for (idx in start..end) {
                        outDoc.importPage(srcDoc.getPage(idx))
                    }
                    saveDocumentStaged(outDoc, destination)
                    outDoc.numberOfPages
                }
            }
        }
    }

    override suspend fun compressPdf(
        source: Uri,
        destination: Uri,
        level: CompressionLevel,
        password: String?
    ): Result<CompressionSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val originalBytes = measureUriBytes(source)
            var reencodedCount = 0
            var writtenBytes = 0L

            loadDocument(source, password).use { doc ->
                doc.isAllSecurityToBeRemoved = true
                for (pageIndex in 0 until doc.numberOfPages) {
                    coroutineContext.ensureActive()
                    val page = doc.getPage(pageIndex)
                    val resources = page.resources ?: continue
                    val names = resources.xObjectNames?.toList().orEmpty()
                    for (cosName: COSName in names) {
                        val xObj = runCatching { resources.getXObject(cosName) }.getOrNull()
                        if (xObj is PDImageXObject) {
                            val srcBmp = runCatching { xObj.image }.getOrNull() ?: continue
                            val scaled = downscaleBitmapIfNeeded(srcBmp, level.maxImageDimension)
                            val compressedImage = JPEGFactory.createFromImage(doc, scaled, level.jpegQuality)
                            resources.put(cosName, compressedImage)
                            if (scaled !== srcBmp) scaled.recycle()
                            srcBmp.recycle()
                            reencodedCount++
                        }
                    }
                }
                writtenBytes = saveDocumentStagedReturningSize(doc, destination)
            }

            CompressionSummary(
                originalBytes = originalBytes,
                compressedBytes = writtenBytes,
                imagesReencoded = reencodedCount
            )
        }
    }

    override suspend fun encryptPdf(
        source: Uri,
        destination: Uri,
        userPassword: String,
        ownerPassword: String,
        allowPrinting: Boolean,
        allowCopy: Boolean,
        currentPassword: String?
    ): Result<Unit> = runStagedDocumentOp(source, destination, currentPassword) { doc ->
        require(userPassword.isNotBlank() || ownerPassword.isNotBlank()) {
            "Enter a password to protect this PDF."
        }
        val permissions = AccessPermission().apply {
            setCanPrint(allowPrinting)
            setCanExtractContent(allowCopy)
            setCanExtractForAccessibility(true)
        }
        val policy = StandardProtectionPolicy(
            ownerPassword.ifBlank { userPassword },
            userPassword,
            permissions
        ).apply {
            encryptionKeyLength = 128
        }
        doc.protect(policy)
    }

    override suspend fun removePassword(
        source: Uri,
        destination: Uri,
        currentPassword: String
    ): Result<Unit> = runStagedDocumentOp(source, destination, currentPassword) { doc ->
        doc.isAllSecurityToBeRemoved = true
    }

    override suspend fun imagesToPdf(
        imageUris: List<Uri>,
        destination: Uri
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(imageUris.isNotEmpty()) { "Select at least one image." }
            PDDocument().use { doc ->
                for (uri in imageUris) {
                    coroutineContext.ensureActive()
                    val bitmap = decodeDownsampledBitmap(uri, maxDim = 2048)
                        ?: throw IllegalStateException("Could not decode image: $uri")
                    try {
                        appendBitmapPage(doc, bitmap)
                    } finally {
                        bitmap.recycle()
                    }
                }
                saveDocumentStaged(doc, destination)
                doc.numberOfPages
            }
        }
    }

    override suspend fun bitmapsToPdf(
        bitmaps: List<Bitmap>,
        destination: Uri
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(bitmaps.isNotEmpty()) { "Scan or select at least one page." }
            PDDocument().use { doc ->
                for (bmp in bitmaps) {
                    coroutineContext.ensureActive()
                    appendBitmapPage(doc, bmp)
                }
                saveDocumentStaged(doc, destination)
                doc.numberOfPages
            }
        }
    }

    override suspend fun exportPagesToImages(
        source: Uri,
        outputDir: File,
        pageIndices: List<Int>,
        format: ExportImageFormat,
        targetWidthPx: Int
    ): Result<List<File>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!outputDir.exists()) outputDir.mkdirs()
            val tempSpill = tempFileManager.createTempFile("export_img_src_", ".pdf")
            try {
                context.contentResolver.openInputStream(source)?.use { input ->
                    tempSpill.outputStream().use { out -> input.copyTo(out) }
                } ?: throw IllegalStateException("Cannot open source PDF")

                val exported = mutableListOf<File>()
                ParcelFileDescriptor.open(tempSpill, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val pagesToExport = if (pageIndices.isEmpty()) {
                            (0 until renderer.pageCount).toList()
                        } else {
                            pageIndices.filter { it in 0 until renderer.pageCount }
                        }
                        for (idx in pagesToExport) {
                            coroutineContext.ensureActive()
                            renderer.openPage(idx).use { page ->
                                val scale = (targetWidthPx.coerceIn(320, 2048).toFloat() / page.width.coerceAtLeast(1))
                                val w = (page.width * scale).roundToInt().coerceIn(1, 2048)
                                val h = (page.height * scale).roundToInt().coerceIn(1, 2048)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                try {
                                    bmp.eraseColor(Color.WHITE)
                                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    val outFile = File(outputDir, "page_${idx + 1}.${format.extension}")
                                    FileOutputStream(outFile).use { fos ->
                                        val compressFmt = if (format == ExportImageFormat.PNG) {
                                            Bitmap.CompressFormat.PNG
                                        } else {
                                            Bitmap.CompressFormat.JPEG
                                        }
                                        bmp.compress(compressFmt, 90, fos)
                                    }
                                    exported.add(outFile)
                                } finally {
                                    bmp.recycle()
                                }
                            }
                        }
                    }
                }
                exported
            } finally {
                tempFileManager.deleteSafely(tempSpill)
            }
        }
    }

    override suspend fun exportTextDocument(
        source: Uri,
        destination: Uri,
        asHtml: Boolean,
        password: String?
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val extracted = loadDocument(source, password).use { doc ->
                val stripper = PDFTextStripper().apply { sortByPosition = true }
                val sb = StringBuilder()
                if (asHtml) {
                    sb.append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\">")
                    sb.append("<title>Paperleaf Export</title>")
                    sb.append("<style>body{font-family:sans-serif;max-width:740px;margin:24px auto;line-height:1.6;padding:0 16px;}section{margin-bottom:32px;border-bottom:1px solid #ddd;padding-bottom:16px;}</style>")
                    sb.append("</head><body>\n")
                }
                for (i in 0 until doc.numberOfPages) {
                    coroutineContext.ensureActive()
                    stripper.startPage = i + 1
                    stripper.endPage = i + 1
                    val pageText = stripper.getText(doc).trim()
                    if (asHtml) {
                        val escaped = pageText
                            .replace("&", "&amp;")
                            .replace("<", "&lt;")
                            .replace(">", "&gt;")
                            .replace("\n", "<br/>\n")
                        sb.append("<section><h3>Page ${i + 1}</h3><p>$escaped</p></section>\n")
                    } else {
                        sb.append("--- Page ${i + 1} ---\n").append(pageText).append("\n\n")
                    }
                }
                if (asHtml) sb.append("</body></html>")
                sb.toString()
            }

            context.contentResolver.openOutputStream(destination, "wt")?.use { out ->
                out.write(extracted.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: throw IllegalStateException("Unable to write exported document")
            extracted.length
        }
    }

    private suspend fun runStagedDocumentOp(
        source: Uri,
        destination: Uri,
        password: String?,
        mutate: (PDDocument) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            loadDocument(source, password).use { doc ->
                mutate(doc)
                saveDocumentStaged(doc, destination)
            }
        }
    }

    private suspend fun saveDocumentStaged(doc: PDDocument, destination: Uri) {
        saveDocumentStagedReturningSize(doc, destination)
    }

    private suspend fun saveDocumentStagedReturningSize(doc: PDDocument, destination: Uri): Long {
        val result = saveManager.saveWithStagedWriter(destination) { stagingFile ->
            doc.save(stagingFile)
        }
        return when (result) {
            is PdfSaveResult.Success -> result.bytesWritten
            is PdfSaveResult.Failure -> throw IllegalStateException("Save failed: ${result.errorKind}")
        }
    }

    private fun loadDocument(uri: Uri, password: String?): PDDocument {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open PDF source URI")
        return stream.use { input ->
            if (password.isNullOrEmpty()) PDDocument.load(input) else PDDocument.load(input, password)
        }
    }

    private fun appendBitmapPage(doc: PDDocument, bitmap: Bitmap) {
        val isLandscape = bitmap.width > bitmap.height
        val pageRect = if (isLandscape) {
            PDRectangle(PDRectangle.LETTER.height, PDRectangle.LETTER.width)
        } else {
            PDRectangle.LETTER
        }
        val page = PDPage(pageRect)
        doc.addPage(page)

        val pdImage = JPEGFactory.createFromImage(doc, bitmap, 0.85f)
        val margin = 24f
        val availW = pageRect.width - 2f * margin
        val availH = pageRect.height - 2f * margin
        val scale = min(availW / bitmap.width.coerceAtLeast(1), availH / bitmap.height.coerceAtLeast(1))
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val x = (pageRect.width - drawW) / 2f
        val y = (pageRect.height - drawH) / 2f

        PDPageContentStream(doc, page).use { cs ->
            cs.drawImage(pdImage, x, y, drawW, drawH)
        }
    }

    private fun decodeDownsampledBitmap(uri: Uri, maxDim: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        }
        var sample = 1
        while (boundsOpts.outWidth / sample > maxDim || boundsOpts.outHeight / sample > maxDim) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        }
    }

    private fun downscaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val scale = maxDim.toFloat() / maxSide.toFloat()
        val w = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private fun measureUriBytes(uri: Uri): Long {
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
                ?.takeIf { it > 0L }
                ?: context.contentResolver.openInputStream(uri)?.use { input ->
                    var total = 0L
                    val buf = ByteArray(8192)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                    }
                    total
                } ?: 0L
        }.getOrDefault(0L)
    }
}
