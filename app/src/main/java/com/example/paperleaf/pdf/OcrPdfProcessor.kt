package com.example.paperleaf.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.paperleaf.security.TemporaryFileManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

data class OcrResultSummary(
    val pagesProcessed: Int,
    val linesRecognized: Int,
    val destinationUri: Uri
)

/**
 * 100% offline on-device OCR processor powered by bundled ML Kit Latin Text Recognition +
 * Apache PDFBox-Android. Renders each page locally, recognizes text lines with bounding boxes,
 * and embeds an invisible searchable text layer (`RenderingMode.NEITHER`) into a new PDF copy.
 */
class OcrPdfProcessor(
    private val context: Context,
    private val saveManager: PdfSaveManager,
    private val tempFileManager: TemporaryFileManager
) {
    suspend fun makeSearchablePdf(
        source: Uri,
        destination: Uri,
        password: String? = null,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<OcrResultSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val spill = tempFileManager.createTempFile("ocr_src_", ".pdf")
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            var totalLines = 0

            try {
                context.contentResolver.openInputStream(source)?.use { input ->
                    spill.outputStream().use { out -> input.copyTo(out) }
                } ?: throw IllegalStateException("Cannot read source PDF for OCR")

                val doc = if (password.isNullOrEmpty()) {
                    PDDocument.load(spill)
                } else {
                    PDDocument.load(spill, password)
                }

                doc.use { pdDoc ->
                    val totalPages = pdDoc.numberOfPages
                    ParcelFileDescriptor.open(spill, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            val count = minOf(totalPages, renderer.pageCount)
                            for (pageIdx in 0 until count) {
                                coroutineContext.ensureActive()
                                onProgress(pageIdx, count)

                                val page = pdDoc.getPage(pageIdx)
                                val mediaBox = page.cropBox ?: page.mediaBox
                                val bitmap = renderPageForOcr(renderer, pageIdx)
                                val recognized: Text = try {
                                    recognizeBitmap(recognizer, bitmap)
                                } finally {
                                    bitmap.recycle()
                                }

                                val scaleX = mediaBox.width / bitmap.width.coerceAtLeast(1).toFloat()
                                val scaleY = mediaBox.height / bitmap.height.coerceAtLeast(1).toFloat()

                                val lines = recognized.textBlocks.flatMap { it.lines }
                                if (lines.isNotEmpty()) {
                                    PDPageContentStream(
                                        pdDoc,
                                        page,
                                        PDPageContentStream.AppendMode.APPEND,
                                        true,
                                        true
                                    ).use { cs ->
                                        cs.setRenderingMode(RenderingMode.NEITHER)
                                        for (line in lines) {
                                            val box = line.boundingBox ?: continue
                                            val clean = sanitizeWinAnsi(line.text)
                                            if (clean.isBlank()) continue
                                            val pdfX = mediaBox.lowerLeftX + box.left * scaleX
                                            val pdfY = mediaBox.upperRightY - box.bottom * scaleY
                                            val fontSize = (box.height() * scaleY).coerceIn(6f, 42f)

                                            cs.beginText()
                                            cs.setFont(PDType1Font.HELVETICA, fontSize)
                                            cs.newLineAtOffset(pdfX, pdfY)
                                            cs.showText(clean)
                                            cs.endText()
                                            totalLines++
                                        }
                                    }
                                }
                                onProgress(pageIdx + 1, count)
                            }
                        }
                    }

                    when (val saveRes = saveManager.saveWithStagedWriter(destination) { pdDoc.save(it) }) {
                        is PdfSaveResult.Success -> OcrResultSummary(
                            pagesProcessed = totalPages,
                            linesRecognized = totalLines,
                            destinationUri = saveRes.destinationUri
                        )
                        is PdfSaveResult.Failure -> throw IllegalStateException(
                            "Failed saving searchable PDF (${saveRes.errorKind})"
                        )
                    }
                }
            } finally {
                runCatching { recognizer.close() }
                tempFileManager.deleteSafely(spill)
            }
        }
    }

    private fun renderPageForOcr(renderer: PdfRenderer, pageIndex: Int): Bitmap {
        return renderer.openPage(pageIndex).use { page ->
            val targetW = 1400
            val scale = targetW.toFloat() / page.width.coerceAtLeast(1)
            val w = (page.width * scale).roundToInt().coerceIn(320, 1800)
            val h = (page.height * scale).roundToInt().coerceIn(320, 2400)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        }
    }

    private suspend fun recognizeBitmap(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        bitmap: Bitmap
    ): Text = suspendCancellableCoroutine { cont ->
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(inputImage)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            .addOnFailureListener { error ->
                if (cont.isActive) cont.resumeWithException(error)
            }
    }

    private fun sanitizeWinAnsi(raw: String): String =
        raw.map { ch -> if (ch.code in 32..126) ch else ' ' }.joinToString("").trim()
}
