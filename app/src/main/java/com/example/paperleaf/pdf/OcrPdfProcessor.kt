package com.example.paperleaf.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.paperleaf.security.TemporaryFileManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.font.encoding.WinAnsiEncoding
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

enum class OcrLanguageOption(
    val displayName: String,
    val scriptLabel: String,
    val isBundledOffline: Boolean,
    val availabilityNote: String
) {
    LATIN_BUNDLED(
        displayName = "Latin Script (Offline Bundled)",
        scriptLabel = "English, Spanish, French, German, Italian, Portuguese, Dutch, Polish",
        isBundledOffline = true,
        availabilityNote = "Bundled offline on-device ML Kit Latin model. Works without internet."
    ),
    CHINESE_UNAVAILABLE(
        displayName = "Chinese (Not Bundled)",
        scriptLabel = "Simplified / Traditional Chinese",
        isBundledOffline = false,
        availabilityNote = "Not bundled in this offline APK. Paperleaf does not download models over the network."
    ),
    DEVANAGARI_UNAVAILABLE(
        displayName = "Devanagari (Not Bundled)",
        scriptLabel = "Hindi, Marathi, Sanskrit",
        isBundledOffline = false,
        availabilityNote = "Not bundled in this offline APK. Paperleaf does not download models over the network."
    ),
    JAPANESE_UNAVAILABLE(
        displayName = "Japanese (Not Bundled)",
        scriptLabel = "Kanji, Hiragana, Katakana",
        isBundledOffline = false,
        availabilityNote = "Not bundled in this offline APK. Paperleaf does not download models over the network."
    ),
    KOREAN_UNAVAILABLE(
        displayName = "Korean (Not Bundled)",
        scriptLabel = "Hangul",
        isBundledOffline = false,
        availabilityNote = "Not bundled in this offline APK. Paperleaf does not download models over the network."
    )
}

data class OcrRecognizedLine(
    val text: String,
    val leftPx: Int,
    val topPx: Int,
    val rightPx: Int,
    val bottomPx: Int
)

data class OcrResultSummary(
    val pagesProcessed: Int,
    val linesRecognized: Int,
    val destinationUri: Uri,
    val languageOption: OcrLanguageOption = OcrLanguageOption.LATIN_BUNDLED,
    val unicodeFontEmbedded: Boolean = false
)

/**
 * 100% offline on-device OCR processor powered by bundled ML Kit Latin Text Recognition +
 * Apache PDFBox-Android.
 *
 * - Separates recognition ([recognizeBitmapLines]) from searchable PDF text-layer writing
 *   ([embedRecognizedLinesOnPage]) so both stages are independently testable (`CAN-OCR-001`).
 * - Exposes explicit offline language availability ([OcrLanguageOption]) without ever silently
 *   downloading models (`CAN-OCR-002`).
 * - Preserves Latin diacritics / Unicode via embedded system TrueType font (`PDType0Font`) with
 *   full `WinAnsiEncoding` fallback (never stripping accented letters to 7-bit ASCII).
 * - Accurately maps recognized bounding boxes onto rotated (`/Rotate` 90/180/270) and cropped
 *   (`/CropBox` offset) PDF pages.
 * - Enforces cooperative coroutine cancellation so cancelling stops work cleanly.
 */
class OcrPdfProcessor(
    private val context: Context,
    private val saveManager: PdfSaveManager,
    private val tempFileManager: TemporaryFileManager,
    private val lineRecognizer: (suspend (Bitmap, OcrLanguageOption) -> List<OcrRecognizedLine>)? = null
) {

    fun availableLanguages(): List<OcrLanguageOption> = OcrLanguageOption.entries

    suspend fun recognizeBitmapLines(
        bitmap: Bitmap,
        languageOption: OcrLanguageOption = OcrLanguageOption.LATIN_BUNDLED
    ): List<OcrRecognizedLine> = withContext(Dispatchers.IO) {
        require(languageOption.isBundledOffline) {
            "${languageOption.displayName} is not available offline: ${languageOption.availabilityNote}"
        }
        coroutineContext.ensureActive()
        lineRecognizer?.let { return@withContext it(bitmap, languageOption) }

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val recognized = recognizeWithMlKit(recognizer, bitmap)
            coroutineContext.ensureActive()
            recognized.textBlocks.flatMap { block ->
                block.lines.mapNotNull { line ->
                    val rect: Rect = line.boundingBox ?: return@mapNotNull null
                    val text = line.text.trim()
                    if (text.isEmpty()) null
                    else OcrRecognizedLine(
                        text = text,
                        leftPx = rect.left,
                        topPx = rect.top,
                        rightPx = rect.right,
                        bottomPx = rect.bottom
                    )
                }
            }
        } finally {
            runCatching { recognizer.close() }
        }
    }

    suspend fun makeSearchablePdf(
        source: Uri,
        destination: Uri,
        password: String? = null,
        languageOption: OcrLanguageOption = OcrLanguageOption.LATIN_BUNDLED,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<OcrResultSummary> = withContext(Dispatchers.IO) {
        runCatching {
            require(languageOption.isBundledOffline) {
                "${languageOption.displayName} is not available offline: ${languageOption.availabilityNote}"
            }

            val spill = tempFileManager.createTempFile("ocr_src_", ".pdf")
            var totalLines = 0

            try {
                coroutineContext.ensureActive()
                context.contentResolver.openInputStream(source)?.use { input ->
                    spill.outputStream().use { out -> input.copyTo(out) }
                } ?: throw IllegalStateException("Cannot read source PDF for OCR")

                val doc = if (password.isNullOrEmpty()) {
                    PDDocument.load(spill)
                } else {
                    PDDocument.load(spill, password)
                }

                doc.use { pdDoc ->
                    val unicodeFont = loadOfflineUnicodeFont(pdDoc)
                    val font: PDFont = unicodeFont ?: PDType1Font.HELVETICA
                    val isType0 = unicodeFont != null
                    val totalPages = pdDoc.numberOfPages

                    ParcelFileDescriptor.open(spill, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            val count = minOf(totalPages, renderer.pageCount)
                            for (pageIdx in 0 until count) {
                                coroutineContext.ensureActive()
                                onProgress(pageIdx, count)

                                val page = pdDoc.getPage(pageIdx)
                                val bitmap = renderPageForOcr(renderer, pageIdx)
                                val bmpW = bitmap.width.coerceAtLeast(1)
                                val bmpH = bitmap.height.coerceAtLeast(1)
                                val lines = try {
                                    recognizeBitmapLines(bitmap, languageOption)
                                } finally {
                                    bitmap.recycle()
                                }

                                coroutineContext.ensureActive()
                                if (lines.isNotEmpty()) {
                                    totalLines += embedRecognizedLinesOnPage(
                                        pdDoc = pdDoc,
                                        page = page,
                                        bitmapWidth = bmpW,
                                        bitmapHeight = bmpH,
                                        lines = lines,
                                        font = font,
                                        isUnicodeType0 = isType0
                                    )
                                }
                                onProgress(pageIdx + 1, count)
                            }
                        }
                    }

                    coroutineContext.ensureActive()
                    when (val saveRes = saveManager.saveWithStagedWriter(destination) { pdDoc.save(it) }) {
                        is PdfSaveResult.Success -> OcrResultSummary(
                            pagesProcessed = totalPages,
                            linesRecognized = totalLines,
                            destinationUri = saveRes.destinationUri,
                            languageOption = languageOption,
                            unicodeFontEmbedded = isType0
                        )
                        is PdfSaveResult.Failure -> throw IllegalStateException(
                            "Failed saving searchable PDF (${saveRes.message})"
                        )
                    }
                }
            } finally {
                tempFileManager.deleteSafely(spill)
            }
        }
    }

    /**
     * Embeds invisible searchable text (`RenderingMode.NEITHER`) onto [page], accurately
     * transforming rendered bitmap pixel coordinates back through `/CropBox` offsets and
     * `/Rotate` (0°, 90°, 180°, 270°) into the page's unrotated PDF user space.
     */
    fun embedRecognizedLinesOnPage(
        pdDoc: PDDocument,
        page: PDPage,
        bitmapWidth: Int,
        bitmapHeight: Int,
        lines: List<OcrRecognizedLine>,
        font: PDFont? = null,
        isUnicodeType0: Boolean = false
    ): Int {
        if (lines.isEmpty()) return 0
        val resolvedUnicodeFont = if (font == null) loadOfflineUnicodeFont(pdDoc) else null
        val activeFont: PDFont = font ?: resolvedUnicodeFont ?: PDType1Font.HELVETICA
        val useUnicode = if (font != null) isUnicodeType0 else (resolvedUnicodeFont != null)

        val cropBox = page.cropBox ?: page.mediaBox
        val rotation = ((page.rotation % 360) + 360) % 360
        val visualWidthPt = if (rotation == 90 || rotation == 270) cropBox.height else cropBox.width
        val visualHeightPt = if (rotation == 90 || rotation == 270) cropBox.width else cropBox.height
        val scaleX = visualWidthPt / bitmapWidth.coerceAtLeast(1).toFloat()
        val scaleY = visualHeightPt / bitmapHeight.coerceAtLeast(1).toFloat()

        var written = 0
        PDPageContentStream(
            pdDoc,
            page,
            PDPageContentStream.AppendMode.APPEND,
            true,
            true
        ).use { cs ->
            cs.setRenderingMode(RenderingMode.NEITHER)
            for (line in lines) {
                val safeText = prepareOcrTextForFont(line.text, activeFont, useUnicode)
                if (safeText.isBlank()) continue

                val vx = line.leftPx * scaleX
                val vyBottom = visualHeightPt - (line.bottomPx * scaleY)
                val lineHeightPt = ((line.bottomPx - line.topPx).coerceAtLeast(4) * scaleY).coerceIn(6f, 48f)

                val textMatrix = mapVisualPointToPdfMatrix(
                    cropBoxLeft = cropBox.lowerLeftX,
                    cropBoxBottom = cropBox.lowerLeftY,
                    cropBoxWidth = cropBox.width,
                    cropBoxHeight = cropBox.height,
                    rotationDegrees = rotation,
                    visualX = vx,
                    visualY = vyBottom
                )

                cs.beginText()
                cs.setFont(activeFont, lineHeightPt)
                cs.setTextMatrix(textMatrix)
                cs.showText(safeText)
                cs.endText()
                written++
            }
        }
        return written
    }

    internal fun mapVisualPointToPdfMatrix(
        cropBoxLeft: Float,
        cropBoxBottom: Float,
        cropBoxWidth: Float,
        cropBoxHeight: Float,
        rotationDegrees: Int,
        visualX: Float,
        visualY: Float
    ): Matrix {
        val rot = ((rotationDegrees % 360) + 360) % 360
        return when (rot) {
            90 -> {
                // Visual (vx, vy) maps to unrotated PDF space rotated +90° CCW
                val pdfX = cropBoxLeft + visualY
                val pdfY = cropBoxBottom + cropBoxHeight - visualX
                Matrix(0f, -1f, 1f, 0f, pdfX, pdfY)
            }
            180 -> {
                val pdfX = cropBoxLeft + cropBoxWidth - visualX
                val pdfY = cropBoxBottom + cropBoxHeight - visualY
                Matrix(-1f, 0f, 0f, -1f, pdfX, pdfY)
            }
            270 -> {
                val pdfX = cropBoxLeft + cropBoxWidth - visualY
                val pdfY = cropBoxBottom + visualX
                Matrix(0f, 1f, -1f, 0f, pdfX, pdfY)
            }
            else -> {
                Matrix.getTranslateInstance(cropBoxLeft + visualX, cropBoxBottom + visualY)
            }
        }
    }

    private fun loadOfflineUnicodeFont(pdDoc: PDDocument): PDType0Font? {
        val candidates = listOf(
            "/system/fonts/Roboto-Regular.ttf",
            "/system/fonts/NotoSans-Regular.ttf",
            "/system/fonts/DroidSans.ttf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
        )
        for (path in candidates) {
            val file = File(path)
            if (file.exists() && file.canRead() && file.length() > 0L) {
                val loaded = runCatching { PDType0Font.load(pdDoc, file) }.getOrNull()
                if (loaded != null) return loaded
            }
        }
        return null
    }

    private fun prepareOcrTextForFont(raw: String, font: PDFont, isUnicodeType0: Boolean): String {
        val collapsed = raw.replace('\r', ' ').replace('\n', ' ').trim()
        if (collapsed.isEmpty()) return ""
        if (isUnicodeType0) {
            val sb = StringBuilder(collapsed.length)
            for (ch in collapsed) {
                if (ch.code >= 32) {
                    val ok = runCatching { font.encode(ch.toString()) }.isSuccess
                    sb.append(if (ok) ch else ' ')
                }
            }
            return sb.toString().trim()
        }
        // Full WinAnsi encoding (preserves Latin-1 accents é, ñ, ü, ç, ö, ß, etc.)
        val sb = StringBuilder(collapsed.length)
        for (ch in collapsed) {
            when {
                WinAnsiEncoding.INSTANCE.contains(ch.code) -> sb.append(ch)
                ch.code in 32..126 -> sb.append(ch)
                else -> sb.append(' ')
            }
        }
        return sb.toString().trim()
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

    private suspend fun recognizeWithMlKit(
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
}
