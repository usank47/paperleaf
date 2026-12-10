package com.example.paperleaf.pdf

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSFloat
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.pdmodel.PDAppearanceContentStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLine
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationMarkup
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationSquareCircle
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class PdfAnnotationKind {
    INK,
    LINE,
    ARROW,
    SQUARE,
    CIRCLE,
    HIGHLIGHT,
    UNDERLINE,
    STRIKEOUT,
    STICKY_NOTE,
    FREE_TEXT,
    OTHER
}

enum class TextMarkupKind {
    HIGHLIGHT,
    UNDERLINE,
    STRIKEOUT
}

data class NormalizedPoint(
    val x: Float, // 0..1 left to right
    val y: Float  // 0..1 top to bottom
)

data class PdfAnnotationItem(
    val id: String,
    val pageIndex: Int,
    val kind: PdfAnnotationKind,
    val rectLeft: Float,
    val rectBottom: Float,
    val rectRight: Float,
    val rectTop: Float,
    val colorRgb: Triple<Float, Float, Float>,
    val opacity: Float,
    val strokeWidthPt: Float,
    val author: String?,
    val contents: String?,
    val inkStrokeCount: Int = 0
)

/**
 * Real Apache PDFBox annotation author & inspector writing standard ISO 32000-1 PDF annotations
 * (`/Subtype /Ink`, `/Highlight`, `/Underline`, `/StrikeOut`, `/Text`, `/Line`, `/Square`, `/Circle`)
 * with genuine Flate-compressed `/AP /N` appearance streams and `/CA` opacity so independent PDF
 * readers render exact geometry, color, opacity, and notes.
 */
object PdfBoxAnnotationWriter {

    fun inspectAnnotations(
        sourceFile: File,
        pageIndex: Int,
        password: String? = null
    ): List<PdfAnnotationItem> {
        loadDoc(sourceFile, password).use { doc ->
            if (pageIndex !in 0 until doc.numberOfPages) return emptyList()
            val page = doc.getPage(pageIndex)
            return page.annotations.mapIndexedNotNull { idx, annot ->
                val subtype = annot.subtype ?: return@mapIndexedNotNull null
                if (subtype == "Link" || subtype == "Widget" || subtype == "Popup") {
                    return@mapIndexedNotNull null
                }
                val kind = when (subtype) {
                    "Ink" -> PdfAnnotationKind.INK
                    "Line" -> {
                        val le = annot.cosObject.getDictionaryObject(COSName.LE) as? COSArray
                        val hasArrow = le != null && (0 until le.size()).any { i ->
                            (le.getObject(i) as? COSName)?.name?.contains("Arrow", ignoreCase = true) == true
                        }
                        if (hasArrow) PdfAnnotationKind.ARROW else PdfAnnotationKind.LINE
                    }
                    "Square" -> PdfAnnotationKind.SQUARE
                    "Circle" -> PdfAnnotationKind.CIRCLE
                    "Highlight" -> PdfAnnotationKind.HIGHLIGHT
                    "Underline" -> PdfAnnotationKind.UNDERLINE
                    "StrikeOut" -> PdfAnnotationKind.STRIKEOUT
                    "Text" -> PdfAnnotationKind.STICKY_NOTE
                    "FreeText" -> PdfAnnotationKind.FREE_TEXT
                    else -> PdfAnnotationKind.OTHER
                }
                val rect = annot.rectangle ?: PDRectangle(0f, 0f, 0f, 0f)
                val id = annot.annotationName?.takeIf { it.isNotBlank() } ?: "idx_${pageIndex}_$idx"
                val color = extractRgb(annot.color)
                val opacity = extractOpacity(annot)
                val width = extractStrokeWidth(annot)
                val author = annot.cosObject.getString(COSName.T)
                val contents = annot.contents
                val strokes = (annot.cosObject.getDictionaryObject(COSName.INKLIST) as? COSArray)?.size() ?: 0
                PdfAnnotationItem(
                    id = id,
                    pageIndex = pageIndex,
                    kind = kind,
                    rectLeft = rect.lowerLeftX,
                    rectBottom = rect.lowerLeftY,
                    rectRight = rect.upperRightX,
                    rectTop = rect.upperRightY,
                    colorRgb = color,
                    opacity = opacity,
                    strokeWidthPt = width,
                    author = author,
                    contents = contents,
                    inkStrokeCount = strokes
                )
            }
        }
    }

    /**
     * Adds a freehand Ink annotation (or snaps clean straight lines/closed boxes to `/Line` or `/Square`
     * when [snapToShape] is enabled), returning the assigned stable annotation `/NM` ID.
     */
    fun addInkAnnotation(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        strokesNormalized: List<List<NormalizedPoint>>,
        colorRgb: Triple<Float, Float, Float>,
        strokeWidthPt: Float = 2.5f,
        opacity: Float = 1.0f,
        author: String? = null,
        snapToShape: Boolean = false,
        password: String? = null
    ): String {
        val validStrokes = strokesNormalized.filter { it.size >= 2 }
        require(validStrokes.isNotEmpty()) { "At least one stroke with 2+ points is required." }
        val clampedOpacity = opacity.coerceIn(0.1f, 1.0f)
        val clampedWidth = strokeWidthPt.coerceIn(0.5f, 24f)
        val annotId = "paperleaf_ink_${UUID.randomUUID()}"

        loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val pdfStrokes = validStrokes.map { stroke ->
                stroke.map { pt ->
                    val px = box.lowerLeftX + pt.x.coerceIn(0f, 1f) * box.width
                    val py = box.upperRightY - pt.y.coerceIn(0f, 1f) * box.height
                    px to py
                }
            }

            val pdColor = PDColor(
                floatArrayOf(
                    colorRgb.first.coerceIn(0f, 1f),
                    colorRgb.second.coerceIn(0f, 1f),
                    colorRgb.third.coerceIn(0f, 1f)
                ),
                PDDeviceRGB.INSTANCE
            )

            val annotation: PDAnnotation = if (snapToShape && pdfStrokes.size == 1 && isStraightLineGesture(pdfStrokes.first())) {
                buildSnappedLineAnnotation(doc, pdfStrokes.first(), pdColor, clampedWidth, clampedOpacity, annotId, author)
            } else if (snapToShape && pdfStrokes.size == 1 && isClosedBoxGesture(pdfStrokes.first())) {
                buildSnappedRectAnnotation(doc, pdfStrokes.first(), pdColor, clampedWidth, clampedOpacity, annotId, author)
            } else {
                buildInkAnnotation(doc, pdfStrokes, pdColor, clampedWidth, clampedOpacity, annotId, author)
            }

            page.annotations.add(annotation)
            doc.save(outputFile)
        }
        return annotId
    }

    /**
     * Moves, scales, and/or restyles an existing Ink annotation without mutating any other object.
     */
    fun updateInkAnnotation(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        annotationId: String,
        deltaXPt: Float = 0f,
        deltaYPt: Float = 0f,
        scaleFactor: Float = 1.0f,
        newColorRgb: Triple<Float, Float, Float>? = null,
        newStrokeWidthPt: Float? = null,
        newOpacity: Float? = null,
        password: String? = null
    ) {
        loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val target = findAnnotationById(page, pageIndex, annotationId)
                ?: throw IllegalArgumentException("Annotation $annotationId not found on page ${pageIndex + 1}")
            require(target.subtype == "Ink") { "Target annotation is not an Ink drawing." }

            val inkList = target.cosObject.getDictionaryObject(COSName.INKLIST) as? COSArray
                ?: throw IllegalStateException("Ink annotation has no InkList geometry.")

            val origRect = target.rectangle ?: PDRectangle(0f, 0f, 10f, 10f)
            val centerX = (origRect.lowerLeftX + origRect.upperRightX) / 2f
            val centerY = (origRect.lowerLeftY + origRect.upperRightY) / 2f
            val safeScale = scaleFactor.coerceIn(0.25f, 4.0f)

            val updatedStrokes = mutableListOf<List<Pair<Float, Float>>>()
            for (i in 0 until inkList.size()) {
                val arr = inkList.getObject(i) as? COSArray ?: continue
                val pts = mutableListOf<Pair<Float, Float>>()
                var j = 0
                while (j + 1 < arr.size()) {
                    val xNum = arr.getObject(j) as? COSNumber
                    val yNum = arr.getObject(j + 1) as? COSNumber
                    if (xNum != null && yNum != null) {
                        val nx = centerX + (xNum.floatValue() - centerX) * safeScale + deltaXPt
                        val ny = centerY + (yNum.floatValue() - centerY) * safeScale + deltaYPt
                        pts.add(nx to ny)
                    }
                    j += 2
                }
                if (pts.size >= 2) updatedStrokes.add(pts)
            }
            require(updatedStrokes.isNotEmpty()) { "No valid stroke coordinates to update." }

            val color = newColorRgb?.let {
                PDColor(floatArrayOf(it.first.coerceIn(0f, 1f), it.second.coerceIn(0f, 1f), it.third.coerceIn(0f, 1f)), PDDeviceRGB.INSTANCE)
            } ?: target.color ?: PDColor(floatArrayOf(0.18f, 0.42f, 0.31f), PDDeviceRGB.INSTANCE)
            val width = (newStrokeWidthPt ?: extractStrokeWidth(target)).coerceIn(0.5f, 24f)
            val opacity = (newOpacity ?: extractOpacity(target)).coerceIn(0.1f, 1.0f)

            applyInkGeometryAndAppearance(doc, target, updatedStrokes, color, width, opacity)
            doc.save(outputFile)
        }
    }

    /**
     * Adds a persistent Highlight, Underline, or StrikeOut annotation with ordered PDF `QuadPoints`
     * and a genuine `/AP /N` appearance stream with `/CA` opacity.
     */
    fun addTextMarkupAnnotation(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        kind: TextMarkupKind,
        quadPointsPdf: FloatArray,
        colorRgb: Triple<Float, Float, Float>,
        opacity: Float = if (kind == TextMarkupKind.HIGHLIGHT) 0.45f else 1.0f,
        author: String? = null,
        contents: String? = null,
        password: String? = null
    ): String {
        require(quadPointsPdf.size >= 8 && quadPointsPdf.size % 8 == 0) {
            "QuadPoints must be a non-empty multiple of 8 floats."
        }
        val clampedOpacity = opacity.coerceIn(0.1f, 1.0f)
        val annotId = "paperleaf_markup_${UUID.randomUUID()}"

        loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val subType = when (kind) {
                TextMarkupKind.HIGHLIGHT -> PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT
                TextMarkupKind.UNDERLINE -> PDAnnotationTextMarkup.SUB_TYPE_UNDERLINE
                TextMarkupKind.STRIKEOUT -> PDAnnotationTextMarkup.SUB_TYPE_STRIKEOUT
            }

            val markup = PDAnnotationTextMarkup(subType)
            val pdColor = PDColor(
                floatArrayOf(
                    colorRgb.first.coerceIn(0f, 1f),
                    colorRgb.second.coerceIn(0f, 1f),
                    colorRgb.third.coerceIn(0f, 1f)
                ),
                PDDeviceRGB.INSTANCE
            )
            markup.annotationName = annotId
            markup.quadPoints = quadPointsPdf
            markup.rectangle = computeBoundingRectFromQuads(quadPointsPdf)
            markup.color = pdColor
            markup.constantOpacity = clampedOpacity
            markup.isPrinted = true
            if (!author.isNullOrBlank()) {
                markup.titlePopup = author.trim()
            }
            if (!contents.isNullOrBlank()) {
                markup.contents = contents
            }
            markup.appearance = buildTextMarkupAppearance(doc, kind, markup.rectangle, quadPointsPdf, pdColor, clampedOpacity)

            page.annotations.add(markup)
            doc.save(outputFile)
        }
        return annotId
    }

    /**
     * Updates color and/or opacity of an existing Highlight, Underline, or StrikeOut annotation
     * and regenerates its `/AP /N` stream cleanly.
     */
    fun updateTextMarkupStyle(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        annotationId: String,
        newColorRgb: Triple<Float, Float, Float>? = null,
        newOpacity: Float? = null,
        password: String? = null
    ) {
        loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val target = findAnnotationById(page, pageIndex, annotationId) as? PDAnnotationTextMarkup
                ?: throw IllegalArgumentException("Text markup annotation $annotationId not found")

            val kind = when (target.subtype) {
                "Highlight" -> TextMarkupKind.HIGHLIGHT
                "Underline" -> TextMarkupKind.UNDERLINE
                "StrikeOut" -> TextMarkupKind.STRIKEOUT
                else -> throw IllegalArgumentException("Unsupported markup subtype ${target.subtype}")
            }

            val color = newColorRgb?.let {
                PDColor(floatArrayOf(it.first.coerceIn(0f, 1f), it.second.coerceIn(0f, 1f), it.third.coerceIn(0f, 1f)), PDDeviceRGB.INSTANCE)
            } ?: target.color ?: PDColor(floatArrayOf(1f, 0.92f, 0.23f), PDDeviceRGB.INSTANCE)
            val opacity = (newOpacity ?: extractOpacity(target)).coerceIn(0.1f, 1.0f)

            target.color = color
            target.constantOpacity = opacity
            val quads = target.quadPoints ?: rectToQuads(target.rectangle)
            target.appearance = buildTextMarkupAppearance(doc, kind, target.rectangle, quads, color, opacity)
            doc.save(outputFile)
        }
    }

    /**
     * Adds a standalone PDF Sticky-Note (`/Subtype /Text`) annotation at normalized page position.
     */
    fun addStickyNote(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        xFraction: Float,
        yFractionFromTop: Float,
        contents: String,
        author: String? = null,
        colorRgb: Triple<Float, Float, Float> = Triple(1.0f, 0.85f, 0.2f),
        password: String? = null
    ): String {
        val trimmed = contents.trim()
        require(trimmed.isNotEmpty()) { "Note text cannot be empty." }
        val annotId = "paperleaf_note_${UUID.randomUUID()}"

        loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val iconSize = 22f
            val x = (box.lowerLeftX + xFraction.coerceIn(0.03f, 0.92f) * box.width)
                .coerceIn(box.lowerLeftX + 4f, (box.upperRightX - iconSize - 4f).coerceAtLeast(box.lowerLeftX + 4f))
            val y = (box.upperRightY - yFractionFromTop.coerceIn(0.05f, 0.92f) * box.height - iconSize)
                .coerceIn(box.lowerLeftY + 4f, (box.upperRightY - iconSize - 4f).coerceAtLeast(box.lowerLeftY + 4f))

            val pdColor = PDColor(
                floatArrayOf(colorRgb.first.coerceIn(0f, 1f), colorRgb.second.coerceIn(0f, 1f), colorRgb.third.coerceIn(0f, 1f)),
                PDDeviceRGB.INSTANCE
            )
            val rect = PDRectangle(x, y, iconSize, iconSize)
            val note = PDAnnotationText().apply {
                annotationName = annotId
                name = PDAnnotationText.NAME_COMMENT
                rectangle = rect
                color = pdColor
                this.contents = trimmed
                isPrinted = true
                if (!author.isNullOrBlank()) {
                    titlePopup = author.trim()
                }
                appearance = buildStickyNoteAppearance(doc, rect, pdColor)
            }
            page.annotations.add(note)
            doc.save(outputFile)
        }
        return annotId
    }

    /**
     * Attaches or edits a local note (`/Contents`) on an existing annotation (such as a Highlight
     * or Sticky Note) without altering its subtype, geometry, or unrelated annotations.
     */
    fun setAnnotationNoteContents(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        annotationId: String,
        newContents: String,
        author: String? = null,
        password: String? = null
    ) {
        loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val target = findAnnotationById(page, pageIndex, annotationId)
                ?: throw IllegalArgumentException("Annotation $annotationId not found")
            target.contents = newContents
            if (!author.isNullOrBlank()) {
                target.cosObject.setString(COSName.T, author.trim())
            }
            doc.save(outputFile)
        }
    }

    /**
     * Clears ONLY the attached note text (`/Contents`) on an existing annotation (e.g., Highlight)
     * while strictly preserving the parent annotation itself (`CAN-ANNOT-009`, `CAN-COMMENT-007`).
     */
    fun clearAttachedNoteOnly(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        annotationId: String,
        password: String? = null
    ) {
        loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val target = findAnnotationById(page, pageIndex, annotationId)
                ?: throw IllegalArgumentException("Annotation $annotationId not found")
            target.cosObject.removeItem(COSName.CONTENTS)
            doc.save(outputFile)
        }
    }

    /**
     * Deletes ONLY the explicitly chosen annotation (and any linked Popup) on [pageIndex],
     * leaving all other annotations, forms, and page text intact.
     */
    fun deleteAnnotation(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        annotationId: String,
        password: String? = null
    ) {
        loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val target = findAnnotationById(page, pageIndex, annotationId)
                ?: throw IllegalArgumentException("Annotation $annotationId not found")
            val popup = target.cosObject.getDictionaryObject(COSName.getPDFName("Popup"))
            val list = page.annotations.toMutableList()
            list.remove(target)
            if (popup != null) {
                list.removeAll { it.cosObject == popup }
            }
            page.annotations = list
            doc.save(outputFile)
        }
    }

    /**
     * Locates exact PDF page-space `QuadPoints` for the first (or [occurrenceIndex]-th) occurrence
     * of [queryText] on [pageIndex] using PDFBox [PDFTextStripper] glyph geometry.
     */
    fun findTextQuadPoints(
        sourceFile: File,
        pageIndex: Int,
        queryText: String,
        occurrenceIndex: Int = 0,
        password: String? = null
    ): FloatArray? {
        val needle = queryText.trim()
        if (needle.isEmpty()) return null
        loadDoc(sourceFile, password).use { doc ->
            if (pageIndex !in 0 until doc.numberOfPages) return null
            val page = doc.getPage(pageIndex)
            val mediaHeight = (page.cropBox ?: page.mediaBox).upperRightY

            val allPositions = mutableListOf<TextPosition>()
            val builder = StringBuilder()
            val stripper = object : PDFTextStripper() {
                override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
                    for (tp in textPositions) {
                        val u = tp.unicode ?: ""
                        for (ch in u) {
                            builder.append(ch)
                            allPositions.add(tp)
                        }
                    }
                    super.writeString(text, textPositions)
                }
            }.apply {
                startPage = pageIndex + 1
                endPage = pageIndex + 1
                sortByPosition = true
            }
            stripper.getText(doc)

            val fullText = builder.toString()
            var searchFrom = 0
            var foundIdx = -1
            var currentOcc = 0
            while (searchFrom < fullText.length) {
                val idx = fullText.indexOf(needle, startIndex = searchFrom, ignoreCase = true)
                if (idx < 0) break
                if (currentOcc == occurrenceIndex) {
                    foundIdx = idx
                    break
                }
                currentOcc++
                searchFrom = idx + needle.length
            }
            if (foundIdx < 0) return null

            val slice = allPositions.subList(foundIdx, (foundIdx + needle.length).coerceAtMost(allPositions.size))
            if (slice.isEmpty()) return null

            // Group glyphs by line (similar Y baseline) so multi-line highlights emit clean quads
            val lineGroups = mutableListOf<MutableList<TextPosition>>()
            for (tp in slice) {
                val lastGroup = lineGroups.lastOrNull()
                if (lastGroup != null && abs(lastGroup.last().yDirAdj - tp.yDirAdj) < max(tp.heightDir, 6f)) {
                    lastGroup.add(tp)
                } else {
                    lineGroups.add(mutableListOf(tp))
                }
            }

            val quads = mutableListOf<Float>()
            for (group in lineGroups) {
                val x1 = group.minOf { it.xDirAdj }
                val x2 = group.maxOf { it.xDirAdj + it.widthDirAdj }
                val topDir = group.minOf { it.yDirAdj - it.heightDir }
                val bottomDir = group.maxOf { it.yDirAdj }
                // Convert PDFBox top-down DirAdj coordinates back to standard PDF bottom-up coordinates
                val y2 = (mediaHeight - topDir + 2f).coerceAtLeast(0f)
                val y1 = (mediaHeight - bottomDir - 2f).coerceAtLeast(0f)
                // PDF spec QuadPoints order: UL, UR, LL, LR
                quads.addAll(listOf(x1, y2, x2, y2, x1, y1, x2, y1))
            }
            return quads.toFloatArray()
        }
    }

    private fun buildInkAnnotation(
        doc: PDDocument,
        pdfStrokes: List<List<Pair<Float, Float>>>,
        color: PDColor,
        strokeWidthPt: Float,
        opacity: Float,
        annotId: String,
        author: String?
    ): PDAnnotationMarkup {
        val annot = PDAnnotationMarkup()
        annot.cosObject.setName(COSName.SUBTYPE, "Ink")
        annot.annotationName = annotId
        annot.isPrinted = true
        if (!author.isNullOrBlank()) {
            annot.titlePopup = author.trim()
        }
        applyInkGeometryAndAppearance(doc, annot, pdfStrokes, color, strokeWidthPt, opacity)
        return annot
    }

    private fun applyInkGeometryAndAppearance(
        doc: PDDocument,
        annot: PDAnnotation,
        pdfStrokes: List<List<Pair<Float, Float>>>,
        color: PDColor,
        strokeWidthPt: Float,
        opacity: Float
    ) {
        val inkList = COSArray()
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE

        for (stroke in pdfStrokes) {
            val arr = COSArray()
            for ((x, y) in stroke) {
                arr.add(COSFloat(x))
                arr.add(COSFloat(y))
                minX = min(minX, x)
                minY = min(minY, y)
                maxX = max(maxX, x)
                maxY = max(maxY, y)
            }
            inkList.add(arr)
        }

        val pad = strokeWidthPt + 2f
        val rect = PDRectangle(minX - pad, minY - pad, (maxX - minX) + pad * 2f, (maxY - minY) + pad * 2f)
        annot.rectangle = rect
        annot.color = color
        annot.cosObject.setItem(COSName.INKLIST, inkList)
        annot.cosObject.setFloat(COSName.CA, opacity)
        val bs = PDBorderStyleDictionary().apply {
            width = strokeWidthPt
            style = PDBorderStyleDictionary.STYLE_SOLID
        }
        annot.cosObject.setItem(COSName.BS, bs.cosObject)

        val appearanceStream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, rect.width.coerceAtLeast(1f), rect.height.coerceAtLeast(1f))
            resources = PDResources()
        }
        val gs = PDExtendedGraphicsState().apply {
            strokingAlphaConstant = opacity
            nonStrokingAlphaConstant = opacity
        }
        PDAppearanceContentStream(appearanceStream).use { cs ->
            cs.setGraphicsStateParameters(gs)
            cs.setStrokingColor(color)
            cs.setLineWidth(strokeWidthPt)
            cs.setLineCapStyle(1) // round cap
            cs.setLineJoinStyle(1) // round join
            for (stroke in pdfStrokes) {
                val first = stroke.first()
                cs.moveTo(first.first - rect.lowerLeftX, first.second - rect.lowerLeftY)
                for (k in 1 until stroke.size) {
                    val pt = stroke[k]
                    cs.lineTo(pt.first - rect.lowerLeftX, pt.second - rect.lowerLeftY)
                }
                cs.stroke()
            }
        }
        val ap = PDAppearanceDictionary()
        ap.setNormalAppearance(appearanceStream)
        annot.appearance = ap
    }

    private fun buildSnappedLineAnnotation(
        doc: PDDocument,
        stroke: List<Pair<Float, Float>>,
        color: PDColor,
        strokeWidthPt: Float,
        opacity: Float,
        annotId: String,
        author: String?
    ): PDAnnotationLine {
        val start = stroke.first()
        val end = stroke.last()
        val pad = strokeWidthPt + 3f
        val minX = min(start.first, end.first) - pad
        val minY = min(start.second, end.second) - pad
        val maxX = max(start.first, end.first) + pad
        val maxY = max(start.second, end.second) + pad
        val rect = PDRectangle(minX, minY, (maxX - minX).coerceAtLeast(4f), (maxY - minY).coerceAtLeast(4f))

        val line = PDAnnotationLine().apply {
            annotationName = annotId
            rectangle = rect
            setLine(floatArrayOf(start.first, start.second, end.first, end.second))
            this.color = color
            constantOpacity = opacity
            borderStyle = PDBorderStyleDictionary().apply { width = strokeWidthPt }
            isPrinted = true
            if (!author.isNullOrBlank()) titlePopup = author.trim()
        }

        val stream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, rect.width, rect.height)
            resources = PDResources()
        }
        val gs = PDExtendedGraphicsState().apply { strokingAlphaConstant = opacity }
        PDAppearanceContentStream(stream).use { cs ->
            cs.setGraphicsStateParameters(gs)
            cs.setStrokingColor(color)
            cs.setLineWidth(strokeWidthPt)
            cs.moveTo(start.first - rect.lowerLeftX, start.second - rect.lowerLeftY)
            cs.lineTo(end.first - rect.lowerLeftX, end.second - rect.lowerLeftY)
            cs.stroke()
        }
        line.appearance = PDAppearanceDictionary().apply { setNormalAppearance(stream) }
        return line
    }

    private fun buildSnappedRectAnnotation(
        doc: PDDocument,
        stroke: List<Pair<Float, Float>>,
        color: PDColor,
        strokeWidthPt: Float,
        opacity: Float,
        annotId: String,
        author: String?
    ): PDAnnotationSquareCircle {
        val minX = stroke.minOf { it.first }
        val minY = stroke.minOf { it.second }
        val maxX = stroke.maxOf { it.first }
        val maxY = stroke.maxOf { it.second }
        val rect = PDRectangle(minX, minY, (maxX - minX).coerceAtLeast(8f), (maxY - minY).coerceAtLeast(8f))

        val sq = PDAnnotationSquareCircle(PDAnnotationSquareCircle.SUB_TYPE_SQUARE).apply {
            annotationName = annotId
            rectangle = rect
            this.color = color
            constantOpacity = opacity
            borderStyle = PDBorderStyleDictionary().apply { width = strokeWidthPt }
            isPrinted = true
            if (!author.isNullOrBlank()) titlePopup = author.trim()
        }

        val stream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, rect.width, rect.height)
            resources = PDResources()
        }
        val gs = PDExtendedGraphicsState().apply { strokingAlphaConstant = opacity }
        val inset = strokeWidthPt / 2f
        PDAppearanceContentStream(stream).use { cs ->
            cs.setGraphicsStateParameters(gs)
            cs.setStrokingColor(color)
            cs.setLineWidth(strokeWidthPt)
            cs.addRect(inset, inset, (rect.width - strokeWidthPt).coerceAtLeast(1f), (rect.height - strokeWidthPt).coerceAtLeast(1f))
            cs.stroke()
        }
        sq.appearance = PDAppearanceDictionary().apply { setNormalAppearance(stream) }
        return sq
    }

    private fun buildTextMarkupAppearance(
        doc: PDDocument,
        kind: TextMarkupKind,
        rect: PDRectangle,
        quads: FloatArray,
        color: PDColor,
        opacity: Float
    ): PDAppearanceDictionary {
        val stream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, rect.width.coerceAtLeast(1f), rect.height.coerceAtLeast(1f))
            resources = PDResources()
        }
        val gs = PDExtendedGraphicsState().apply {
            strokingAlphaConstant = opacity
            nonStrokingAlphaConstant = opacity
        }
        PDAppearanceContentStream(stream).use { cs ->
            cs.setGraphicsStateParameters(gs)
            var idx = 0
            while (idx + 7 < quads.size) {
                val x1 = minOf(quads[idx], quads[idx + 2], quads[idx + 4], quads[idx + 6]) - rect.lowerLeftX
                val x2 = maxOf(quads[idx], quads[idx + 2], quads[idx + 4], quads[idx + 6]) - rect.lowerLeftX
                val y1 = minOf(quads[idx + 1], quads[idx + 3], quads[idx + 5], quads[idx + 7]) - rect.lowerLeftY
                val y2 = maxOf(quads[idx + 1], quads[idx + 3], quads[idx + 5], quads[idx + 7]) - rect.lowerLeftY
                val w = (x2 - x1).coerceAtLeast(1f)
                val h = (y2 - y1).coerceAtLeast(1f)

                when (kind) {
                    TextMarkupKind.HIGHLIGHT -> {
                        cs.setNonStrokingColor(color)
                        cs.addRect(x1, y1, w, h)
                        cs.fill()
                    }
                    TextMarkupKind.UNDERLINE -> {
                        cs.setStrokingColor(color)
                        cs.setLineWidth((h * 0.11f).coerceIn(1f, 2.5f))
                        cs.moveTo(x1, y1 + 1f)
                        cs.lineTo(x2, y1 + 1f)
                        cs.stroke()
                    }
                    TextMarkupKind.STRIKEOUT -> {
                        cs.setStrokingColor(color)
                        cs.setLineWidth((h * 0.11f).coerceIn(1f, 2.5f))
                        val midY = (y1 + y2) / 2f
                        cs.moveTo(x1, midY)
                        cs.lineTo(x2, midY)
                        cs.stroke()
                    }
                }
                idx += 8
            }
        }
        return PDAppearanceDictionary().apply { setNormalAppearance(stream) }
    }

    private fun buildStickyNoteAppearance(
        doc: PDDocument,
        rect: PDRectangle,
        color: PDColor
    ): PDAppearanceDictionary {
        val w = rect.width.coerceAtLeast(12f)
        val h = rect.height.coerceAtLeast(12f)
        val stream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, w, h)
            resources = PDResources()
        }
        PDAppearanceContentStream(stream).use { cs ->
            cs.setNonStrokingColor(color)
            cs.setStrokingColor(0.25f, 0.25f, 0.25f)
            cs.setLineWidth(1f)
            cs.addRect(1f, 1f, w - 2f, h - 2f)
            cs.fillAndStroke()
            // Simple horizontal note lines inside icon
            cs.moveTo(w * 0.22f, h * 0.65f)
            cs.lineTo(w * 0.78f, h * 0.65f)
            cs.moveTo(w * 0.22f, h * 0.45f)
            cs.lineTo(w * 0.78f, h * 0.45f)
            cs.moveTo(w * 0.22f, h * 0.25f)
            cs.lineTo(w * 0.58f, h * 0.25f)
            cs.stroke()
        }
        return PDAppearanceDictionary().apply { setNormalAppearance(stream) }
    }

    private fun isStraightLineGesture(stroke: List<Pair<Float, Float>>): Boolean {
        if (stroke.size < 2) return false
        val start = stroke.first()
        val end = stroke.last()
        val len = hypot((end.first - start.first).toDouble(), (end.second - start.second).toDouble())
        if (len < 16.0) return false
        val maxDeviation = stroke.maxOf { pt ->
            val num = abs((end.second - start.second) * pt.first - (end.first - start.first) * pt.second + end.first * start.second - end.second * start.first)
            num / len
        }
        return maxDeviation <= len * 0.08
    }

    private fun isClosedBoxGesture(stroke: List<Pair<Float, Float>>): Boolean {
        if (stroke.size < 4) return false
        val start = stroke.first()
        val end = stroke.last()
        val closeDist = hypot((end.first - start.first).toDouble(), (end.second - start.second).toDouble())
        val width = stroke.maxOf { it.first } - stroke.minOf { it.first }
        val height = stroke.maxOf { it.second } - stroke.minOf { it.second }
        val diag = hypot(width.toDouble(), height.toDouble())
        return width >= 18f && height >= 18f && closeDist <= diag * 0.22
    }

    private fun computeBoundingRectFromQuads(quads: FloatArray): PDRectangle {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var i = 0
        while (i + 1 < quads.size) {
            minX = min(minX, quads[i])
            maxX = max(maxX, quads[i])
            minY = min(minY, quads[i + 1])
            maxY = max(maxY, quads[i + 1])
            i += 2
        }
        return PDRectangle(minX, minY, (maxX - minX).coerceAtLeast(1f), (maxY - minY).coerceAtLeast(1f))
    }

    private fun rectToQuads(rect: PDRectangle): FloatArray = floatArrayOf(
        rect.lowerLeftX, rect.upperRightY,
        rect.upperRightX, rect.upperRightY,
        rect.lowerLeftX, rect.lowerLeftY,
        rect.upperRightX, rect.lowerLeftY
    )

    internal fun findAnnotationById(page: PDPage, pageIndex: Int, id: String): PDAnnotation? {
        val annots = page.annotations
        annots.firstOrNull { it.annotationName == id }?.let { return it }
        val prefix = "idx_${pageIndex}_"
        if (id.startsWith(prefix)) {
            val idx = id.removePrefix(prefix).toIntOrNull()
            if (idx != null && idx in annots.indices) return annots[idx]
        }
        return null
    }

    internal fun extractRgb(color: PDColor?): Triple<Float, Float, Float> {
        val comps = color?.components ?: return Triple(0.18f, 0.42f, 0.31f)
        return when (comps.size) {
            1 -> Triple(comps[0], comps[0], comps[0])
            3 -> Triple(comps[0], comps[1], comps[2])
            4 -> {
                val c = comps[0]; val m = comps[1]; val y = comps[2]; val k = comps[3]
                Triple((1f - c) * (1f - k), (1f - m) * (1f - k), (1f - y) * (1f - k))
            }
            else -> Triple(0.18f, 0.42f, 0.31f)
        }
    }

    internal fun extractOpacity(annot: PDAnnotation): Float {
        val ca = annot.cosObject.getDictionaryObject(COSName.CA)
        return (ca as? COSNumber)?.floatValue()?.coerceIn(0f, 1f) ?: 1.0f
    }

    internal fun extractStrokeWidth(annot: PDAnnotation): Float {
        val bs = annot.cosObject.getCOSDictionary(COSName.BS)
        val w = bs?.getDictionaryObject(COSName.W) as? COSNumber
        return w?.floatValue()?.coerceIn(0.5f, 24f) ?: 2f
    }

    internal fun loadDoc(file: File, password: String?): PDDocument {
        return if (password.isNullOrEmpty()) PDDocument.load(file) else PDDocument.load(file, password)
    }
}
