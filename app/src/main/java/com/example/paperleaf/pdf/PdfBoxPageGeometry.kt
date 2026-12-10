package com.example.paperleaf.pdf

import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDSimpleFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.encoding.MacRomanEncoding
import com.tom_roush.pdfbox.pdmodel.font.encoding.StandardEncoding
import com.tom_roush.pdfbox.pdmodel.font.encoding.WinAnsiEncoding
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Normalized (0f..1f top-left origin) on-page rectangle matching Compose's rendered PDF page box.
 */
data class NormRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun contains(x: Float, y: Float, pad: Float = 0f): Boolean =
        x in (left - pad)..(right + pad) && y in (top - pad)..(bottom + pad)
}

data class PageWordBox(
    val index: Int,
    val text: String,
    val rect: NormRect,
    val quadPointsPdf: FloatArray // 8 floats: x1,y1, x2,y2, x3,y3, x4,y4 in PDF space
)

data class PageTextBlock(
    val id: String,
    val text: String,
    val rect: NormRect,
    val fontName: String,
    val fontSizePt: Float,
    val isEditable: Boolean,
    val ineligibleReason: String? = null
)

data class PageImageBox(
    val resourceName: String,
    val occurrenceIndex: Int,
    val rect: NormRect,
    val pixelWidth: Int,
    val pixelHeight: Int
)

data class PageFormWidgetBox(
    val field: PdfFormFieldItem,
    val rect: NormRect
)

data class PageAnnotationBox(
    val item: PdfAnnotationItem,
    val rect: NormRect
)

data class PageInteractiveGeometry(
    val pageIndex: Int,
    val pageWidthPt: Float = 612f,
    val pageHeightPt: Float = 792f,
    val words: List<PageWordBox> = emptyList(),
    val textBlocks: List<PageTextBlock> = emptyList(),
    val images: List<PageImageBox> = emptyList(),
    val formWidgets: List<PageFormWidgetBox> = emptyList(),
    val annotations: List<PageAnnotationBox> = emptyList()
)

data class WordSelectionResult(
    val selectedText: String,
    val selectedWords: List<PageWordBox>,
    val quadPointsPdf: FloatArray,
    val boundingRect: NormRect
)

/**
 * Extracts exact normalized on-page bounding boxes for words, text blocks, embedded images,
 * AcroForm widgets, and annotations in a single offline Apache PDFBox pass so Paperleaf can
 * render Acrobat-style direct-on-page interactive editing overlays pixel-aligned to the page.
 */
object PdfBoxPageGeometry {

    private val SUBSET_FONT_REGEX = Regex("^[A-Z]{6}\\+")

    fun inspectPage(
        sourceFile: File,
        pageIndex: Int,
        password: String? = null
    ): PageInteractiveGeometry {
        val doc = if (password.isNullOrEmpty()) PDDocument.load(sourceFile) else PDDocument.load(sourceFile, password)
        return doc.use { pdDoc ->
            if (pageIndex !in 0 until pdDoc.numberOfPages) {
                return PageInteractiveGeometry(pageIndex = pageIndex)
            }
            val page = pdDoc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val widthPt = box.width.coerceAtLeast(1f)
            val heightPt = box.height.coerceAtLeast(1f)

            val (words, blocks) = extractWordsAndBlocks(pdDoc, page, pageIndex, box)
            val images = extractImageBoxes(page, box)
            val widgets = extractFormWidgetBoxes(pdDoc, page, pageIndex, box)
            val rawAnnots = PdfBoxAnnotationWriter.inspectAnnotations(sourceFile, pageIndex, password)
            val annotBoxes = rawAnnots.map { item ->
                val norm = pdfRectToNorm(
                    PDRectangle(
                        item.rectLeft,
                        item.rectBottom,
                        (item.rectRight - item.rectLeft).coerceAtLeast(12f),
                        (item.rectTop - item.rectBottom).coerceAtLeast(12f)
                    ),
                    box
                )
                PageAnnotationBox(item = item, rect = norm)
            }

            PageInteractiveGeometry(
                pageIndex = pageIndex,
                pageWidthPt = widthPt,
                pageHeightPt = heightPt,
                words = words,
                textBlocks = blocks,
                images = images,
                formWidgets = widgets,
                annotations = annotBoxes
            )
        }
    }

    /**
     * Given a drag from [start] to [end] in normalized page coordinates, selects all words whose
     * reading order falls between the nearest start and end words (or intersects the drag rectangle),
     * returning exact merged text and PDF `QuadPoints` grouped cleanly per line.
     */
    fun resolveWordSelection(
        words: List<PageWordBox>,
        start: NormalizedPoint,
        end: NormalizedPoint
    ): WordSelectionResult? {
        if (words.isEmpty()) return null
        val startIdx = findClosestWordIndex(words, start.x, start.y, maxDist = 0.08f)
        val endIdx = findClosestWordIndex(words, end.x, end.y, maxDist = 0.08f)

        val chosen = if (startIdx != null && endIdx != null) {
            val lo = min(startIdx, endIdx)
            val hi = max(startIdx, endIdx)
            words.subList(lo, hi + 1)
        } else {
            val minX = min(start.x, end.x)
            val maxX = max(start.x, end.x)
            val minY = min(start.y, end.y)
            val maxY = max(start.y, end.y)
            words.filter { w ->
                w.rect.right >= minX && w.rect.left <= maxX &&
                    w.rect.bottom >= minY && w.rect.top <= maxY
            }
        }
        if (chosen.isEmpty()) return null

        // Group chosen words into visual lines so each line yields one clean QuadPoint rectangle
        val lines = mutableListOf<MutableList<PageWordBox>>()
        for (w in chosen) {
            val existingLine = lines.firstOrNull { line ->
                val ref = line.first().rect
                abs(w.rect.centerY - ref.centerY) <= max(ref.height, w.rect.height) * 0.75f
            }
            if (existingLine != null) existingLine.add(w) else lines.add(mutableListOf(w))
        }

        val quads = FloatArray(lines.size * 8)
        lines.forEachIndexed { idx, lineWords ->
            var minPdfX = Float.MAX_VALUE
            var maxPdfX = -Float.MAX_VALUE
            var minPdfY = Float.MAX_VALUE
            var maxPdfY = -Float.MAX_VALUE
            for (lw in lineWords) {
                val q = lw.quadPointsPdf
                for (i in 0 until 8 step 2) {
                    minPdfX = min(minPdfX, q[i])
                    maxPdfX = max(maxPdfX, q[i])
                    minPdfY = min(minPdfY, q[i + 1])
                    maxPdfY = max(maxPdfY, q[i + 1])
                }
            }
            val off = idx * 8
            quads[off] = minPdfX; quads[off + 1] = maxPdfY
            quads[off + 2] = maxPdfX; quads[off + 3] = maxPdfY
            quads[off + 4] = minPdfX; quads[off + 5] = minPdfY
            quads[off + 6] = maxPdfX; quads[off + 7] = minPdfY
        }

        val normBound = NormRect(
            left = chosen.minOf { it.rect.left },
            top = chosen.minOf { it.rect.top },
            right = chosen.maxOf { it.rect.right },
            bottom = chosen.maxOf { it.rect.bottom }
        )
        val joined = lines.joinToString("\n") { line -> line.joinToString(" ") { it.text } }
        return WordSelectionResult(
            selectedText = joined,
            selectedWords = chosen,
            quadPointsPdf = quads,
            boundingRect = normBound
        )
    }

    private fun findClosestWordIndex(words: List<PageWordBox>, x: Float, y: Float, maxDist: Float): Int? {
        words.indexOfFirst { it.rect.contains(x, y, pad = 0.008f) }.takeIf { it >= 0 }?.let { return it }
        var bestIdx = -1
        var bestDist = maxDist
        words.forEachIndexed { idx, w ->
            val dx = when {
                x < w.rect.left -> w.rect.left - x
                x > w.rect.right -> x - w.rect.right
                else -> 0f
            }
            val dy = when {
                y < w.rect.top -> w.rect.top - y
                y > w.rect.bottom -> y - w.rect.bottom
                else -> 0f
            }
            val d = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
            if (d < bestDist) {
                bestDist = d
                bestIdx = idx
            }
        }
        return if (bestIdx >= 0) bestIdx else null
    }

    private fun extractWordsAndBlocks(
        pdDoc: PDDocument,
        page: PDPage,
        pageIndex: Int,
        box: PDRectangle
    ): Pair<List<PageWordBox>, List<PageTextBlock>> {
        val words = mutableListOf<PageWordBox>()
        val blocks = mutableListOf<PageTextBlock>()

        val stripper = object : PDFTextStripper() {
            override fun writeString(text: String, textPositions: List<TextPosition>) {
                if (textPositions.isEmpty()) return
                val trimmedLine = text.trim()
                if (trimmedLine.isEmpty()) return

                // 1. Emit line-level PageTextBlock with font editability check
                val lineBox = positionsToPdfBounds(textPositions, box)
                val firstFont = textPositions.firstNotNullOfOrNull { it.font }
                val fontSize = textPositions.firstOrNull()?.fontSizeInPt?.takeIf { it > 0f } ?: 12f
                val (editable, reason) = checkFontEditable(firstFont)
                blocks.add(
                    PageTextBlock(
                        id = "blk_${pageIndex}_${blocks.size}",
                        text = trimmedLine,
                        rect = pdfRectToNorm(lineBox, box),
                        fontName = firstFont?.name ?: "Unknown",
                        fontSizePt = fontSize,
                        isEditable = editable,
                        ineligibleReason = reason
                    )
                )

                // 2. Split into word-level PageWordBox items
                var wordStart = -1
                fun flushWord(endExclusive: Int) {
                    if (wordStart < 0 || endExclusive <= wordStart) return
                    val slice = textPositions.subList(wordStart, endExclusive)
                    val wordText = slice.joinToString("") { it.unicode.orEmpty() }.trim()
                    if (wordText.isNotEmpty()) {
                        val wPdf = positionsToPdfBounds(slice, box)
                        val quad = floatArrayOf(
                            wPdf.lowerLeftX, wPdf.upperRightY,
                            wPdf.upperRightX, wPdf.upperRightY,
                            wPdf.lowerLeftX, wPdf.lowerLeftY,
                            wPdf.upperRightX, wPdf.lowerLeftY
                        )
                        words.add(
                            PageWordBox(
                                index = words.size,
                                text = wordText,
                                rect = pdfRectToNorm(wPdf, box),
                                quadPointsPdf = quad
                            )
                        )
                    }
                    wordStart = -1
                }

                for (i in textPositions.indices) {
                    val u = textPositions[i].unicode
                    val isSpace = u.isNullOrBlank()
                    if (isSpace) {
                        flushWord(i)
                    } else if (wordStart < 0) {
                        wordStart = i
                    }
                }
                flushWord(textPositions.size)
            }
        }
        stripper.startPage = pageIndex + 1
        stripper.endPage = pageIndex + 1
        stripper.sortByPosition = true
        runCatching { stripper.getText(pdDoc) }

        return words to blocks
    }

    private fun positionsToPdfBounds(positions: List<TextPosition>, box: PDRectangle): PDRectangle {
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (tp in positions) {
            val x1 = box.lowerLeftX + tp.xDirAdj
            val x2 = x1 + tp.widthDirAdj.coerceAtLeast(2f)
            val glyphH = tp.heightDir.coerceAtLeast(tp.fontSizeInPt * 0.72f).coerceAtLeast(7f)
            // PDFTextStripper yDirAdj is distance down from top of page
            val baselineY = box.upperRightY - tp.yDirAdj
            val y1 = baselineY - glyphH * 0.22f
            val y2 = baselineY + glyphH * 0.98f
            minX = min(minX, x1)
            maxX = max(maxX, x2)
            minY = min(minY, y1)
            maxY = max(maxY, y2)
        }
        return PDRectangle(minX, minY, (maxX - minX).coerceAtLeast(4f), (maxY - minY).coerceAtLeast(8f))
    }

    private fun checkFontEditable(font: com.tom_roush.pdfbox.pdmodel.font.PDFont?): Pair<Boolean, String?> {
        if (font == null) return false to "Font reference missing"
        val baseName = font.name ?: "Unknown"
        if (font is PDType0Font) {
            return false to "CID/Type0 font ($baseName) cannot be stream-rewritten safely; add a FreeText box instead."
        }
        if (font is PDSimpleFont) {
            val isSubset = SUBSET_FONT_REGEX.containsMatchIn(baseName)
            if (isSubset) {
                return false to "Embedded subset font ($baseName) may lack replacement glyphs."
            }
            val enc = font.encoding
            val isStd14 = font.isStandard14 &&
                !baseName.equals("Symbol", ignoreCase = true) &&
                !baseName.equals("ZapfDingbats", ignoreCase = true)
            val standard = enc is WinAnsiEncoding || enc is StandardEncoding || enc is MacRomanEncoding || isStd14
            return if (standard) true to null else false to "Custom font encoding ($baseName) is not directly stream-editable."
        }
        return false to "Unsupported font type for direct rewrite."
    }

    /**
     * Tracks the PDF graphics state matrix stack (`q`, `Q`, `cm`, `Do`) to find the real on-page
     * bounding box of every embedded `PDImageXObject`.
     */
    private fun extractImageBoxes(page: PDPage, box: PDRectangle): List<PageImageBox> {
        val resources = page.resources ?: return emptyList()
        val results = mutableListOf<PageImageBox>()
        val occurrences = mutableMapOf<String, Int>()

        runCatching {
            val parser = PDFStreamParser(page)
            parser.parse()
            val tokens = parser.tokens
            val ctmStack = ArrayDeque<Matrix>()
            var ctm = Matrix()

            for (i in tokens.indices) {
                val tok = tokens[i]
                if (tok !is Operator) continue
                when (tok.name) {
                    "q" -> ctmStack.addLast(ctm.clone())
                    "Q" -> if (ctmStack.isNotEmpty()) ctm = ctmStack.removeLast()
                    "cm" -> {
                        if (i >= 6) {
                            val a = (tokens[i - 6] as? COSNumber)?.floatValue()
                            val b = (tokens[i - 5] as? COSNumber)?.floatValue()
                            val c = (tokens[i - 4] as? COSNumber)?.floatValue()
                            val d = (tokens[i - 3] as? COSNumber)?.floatValue()
                            val e = (tokens[i - 2] as? COSNumber)?.floatValue()
                            val f = (tokens[i - 1] as? COSNumber)?.floatValue()
                            if (a != null && b != null && c != null && d != null && e != null && f != null) {
                                val m = Matrix(a, b, c, d, e, f)
                                ctm = m.multiply(ctm)
                            }
                        }
                    }
                    "Do" -> {
                        if (i >= 1 && tokens[i - 1] is COSName) {
                            val xObjName = tokens[i - 1] as COSName
                            val xObj = runCatching { resources.getXObject(xObjName) }.getOrNull()
                            if (xObj is PDImageXObject) {
                                // Unit square [0,0]..[1,1] transformed by current CTM gives image corners
                                val corners = listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f).map { (ux, uy) ->
                                    val px = ctm.scaleX * ux + ctm.shearX * uy + ctm.translateX
                                    val py = ctm.shearY * ux + ctm.scaleY * uy + ctm.translateY
                                    px to py
                                }
                                val minX = corners.minOf { it.first }
                                val maxX = corners.maxOf { it.first }
                                val minY = corners.minOf { it.second }
                                val maxY = corners.maxOf { it.second }
                                val pdfRect = PDRectangle(minX, minY, (maxX - minX).coerceAtLeast(8f), (maxY - minY).coerceAtLeast(8f))
                                val occ = occurrences.getOrDefault(xObjName.name, 0)
                                occurrences[xObjName.name] = occ + 1
                                results.add(
                                    PageImageBox(
                                        resourceName = xObjName.name,
                                        occurrenceIndex = occ,
                                        rect = pdfRectToNorm(pdfRect, box),
                                        pixelWidth = xObj.width,
                                        pixelHeight = xObj.height
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        return results
    }

    private fun extractFormWidgetBoxes(
        pdDoc: PDDocument,
        page: PDPage,
        pageIndex: Int,
        box: PDRectangle
    ): List<PageFormWidgetBox> {
        val acroForm = pdDoc.documentCatalog.acroForm ?: return emptyList()
        val pageCos = page.cosObject
        val out = mutableListOf<PageFormWidgetBox>()

        for (field in acroForm.fieldTree) {
            val readOnly = field.isReadOnly
            val label = field.alternateFieldName?.takeIf { it.isNotBlank() }
                ?: field.partialName?.takeIf { it.isNotBlank() }
                ?: field.fullyQualifiedName
            for (widget in field.widgets) {
                val wPage = widget.page
                val matchesPage = (wPage != null && wPage.cosObject == pageCos) ||
                    (wPage == null && pageIndex == 0 && page.annotations.any { it.cosObject == widget.cosObject })
                if (!matchesPage) continue
                val rect = widget.rectangle ?: continue
                val item = when (field) {
                    is PDTextField -> PdfFormFieldItem(
                        fullyQualifiedName = field.fullyQualifiedName,
                        label = label,
                        kind = PdfFormFieldKind.TEXT,
                        currentValue = field.value.orEmpty(),
                        isReadOnly = readOnly,
                        pageIndex = pageIndex
                    )
                    is PDCheckBox -> PdfFormFieldItem(
                        fullyQualifiedName = field.fullyQualifiedName,
                        label = label,
                        kind = PdfFormFieldKind.CHECKBOX,
                        currentValue = field.value.orEmpty(),
                        isChecked = field.isChecked,
                        isReadOnly = readOnly,
                        pageIndex = pageIndex
                    )
                    is PDComboBox -> PdfFormFieldItem(
                        fullyQualifiedName = field.fullyQualifiedName,
                        label = label,
                        kind = PdfFormFieldKind.DROPDOWN,
                        currentValue = field.value.firstOrNull().orEmpty(),
                        options = field.optionsDisplayValues?.takeIf { it.isNotEmpty() } ?: field.options ?: emptyList(),
                        isReadOnly = readOnly,
                        pageIndex = pageIndex
                    )
                    is PDRadioButton -> PdfFormFieldItem(
                        fullyQualifiedName = field.fullyQualifiedName,
                        label = label,
                        kind = PdfFormFieldKind.RADIO,
                        currentValue = field.value.orEmpty(),
                        options = field.onValues?.toList() ?: emptyList(),
                        isReadOnly = readOnly,
                        pageIndex = pageIndex
                    )
                    else -> null
                } ?: continue
                out.add(PageFormWidgetBox(field = item, rect = pdfRectToNorm(rect, box)))
            }
        }
        return out
    }

    fun pdfRectToNorm(rect: PDRectangle, pageBox: PDRectangle): NormRect {
        val w = pageBox.width.coerceAtLeast(1f)
        val h = pageBox.height.coerceAtLeast(1f)
        val left = ((rect.lowerLeftX - pageBox.lowerLeftX) / w).coerceIn(0f, 1f)
        val right = ((rect.upperRightX - pageBox.lowerLeftX) / w).coerceIn(0f, 1f)
        val top = ((pageBox.upperRightY - rect.upperRightY) / h).coerceIn(0f, 1f)
        val bottom = ((pageBox.upperRightY - rect.lowerLeftY) / h).coerceIn(0f, 1f)
        return NormRect(
            left = min(left, right),
            top = min(top, bottom),
            right = max(left, right),
            bottom = max(top, bottom)
        )
    }
}
