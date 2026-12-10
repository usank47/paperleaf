package com.example.paperleaf.pdf

import android.graphics.Bitmap
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSFloat
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.PDAppearanceContentStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.font.encoding.WinAnsiEncoding
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLine
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationMarkup
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationSquareCircle
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary
import java.io.File
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class ShapeKind {
    LINE,
    ARROW,
    RECTANGLE,
    CIRCLE
}

enum class FreeTextFontFamily(val label: String) {
    SANS("Sans"),
    SERIF("Serif"),
    MONO("Mono")
}

enum class FreeTextAlign(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

data class FreeTextStyle(
    val fontFamily: FreeTextFontFamily = FreeTextFontFamily.SANS,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val fontSizePt: Float = 14f,
    val textColorRgb: Triple<Float, Float, Float> = Triple(0.10f, 0.12f, 0.14f),
    val align: FreeTextAlign = FreeTextAlign.LEFT,
    val fillBackground: Boolean = false,
    val backgroundColorRgb: Triple<Float, Float, Float> = Triple(1.0f, 0.99f, 0.92f)
)

/**
 * Direct on-page Acrobat-style PDF object writer operating strictly on local draft files:
 * - Vector Shapes (`/Subtype /Line` + Arrowhead `/LE [/None /ClosedArrow]`, `/Square`, `/Circle`)
 * - Styled FreeText Callout Boxes (`/Subtype /FreeText` with font/bold/italic/size/color/align)
 * - Generic on-page Move & Resize (`moveOrResizeAnnotation`) across Ink, Shapes, Notes, FreeText
 * - Direct on-page Image Insert, Move/Resize (`cm`), Replace, and Delete with shared `/Resources` isolation
 */
object PdfBoxDirectObjectWriter {

    fun addShapeAnnotation(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        shapeKind: ShapeKind,
        startNorm: NormalizedPoint,
        endNorm: NormalizedPoint,
        colorRgb: Triple<Float, Float, Float>,
        strokeWidthPt: Float = 2.5f,
        opacity: Float = 1.0f,
        author: String? = null,
        password: String? = null
    ): String {
        val annotId = "paperleaf_shape_${UUID.randomUUID()}"
        val clampedWidth = strokeWidthPt.coerceIn(0.75f, 18f)
        val clampedOpacity = opacity.coerceIn(0.15f, 1.0f)

        PdfBoxAnnotationWriter.loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val x1 = box.lowerLeftX + startNorm.x.coerceIn(0f, 1f) * box.width
            val y1 = box.upperRightY - startNorm.y.coerceIn(0f, 1f) * box.height
            val x2 = box.lowerLeftX + endNorm.x.coerceIn(0f, 1f) * box.width
            val y2 = box.upperRightY - endNorm.y.coerceIn(0f, 1f) * box.height

            val pdColor = PDColor(
                floatArrayOf(
                    colorRgb.first.coerceIn(0f, 1f),
                    colorRgb.second.coerceIn(0f, 1f),
                    colorRgb.third.coerceIn(0f, 1f)
                ),
                PDDeviceRGB.INSTANCE
            )

            val annotation: PDAnnotation = when (shapeKind) {
                ShapeKind.LINE, ShapeKind.ARROW -> {
                    val pad = max(clampedWidth * 3f, 12f)
                    val rect = PDRectangle(
                        min(x1, x2) - pad,
                        min(y1, y2) - pad,
                        (max(x1, x2) - min(x1, x2) + pad * 2f).coerceAtLeast(16f),
                        (max(y1, y2) - min(y1, y2) + pad * 2f).coerceAtLeast(16f)
                    )
                    PDAnnotationLine().apply {
                        annotationName = annotId
                        rectangle = rect
                        line = floatArrayOf(x1, y1, x2, y2)
                        color = pdColor
                        constantOpacity = clampedOpacity
                        isPrinted = true
                        borderStyle = PDBorderStyleDictionary().apply { width = clampedWidth }
                        if (shapeKind == ShapeKind.ARROW) {
                            startPointEndingStyle = PDAnnotationLine.LE_NONE
                            endPointEndingStyle = PDAnnotationLine.LE_CLOSED_ARROW
                        }
                        if (!author.isNullOrBlank()) titlePopup = author.trim()
                        appearance = buildLineOrArrowAppearance(
                            doc, rect, x1, y1, x2, y2, pdColor, clampedWidth, clampedOpacity,
                            drawArrowHead = shapeKind == ShapeKind.ARROW
                        )
                    }
                }
                ShapeKind.RECTANGLE, ShapeKind.CIRCLE -> {
                    val left = min(x1, x2)
                    val bottom = min(y1, y2)
                    val w = (max(x1, x2) - left).coerceAtLeast(18f)
                    val h = (max(y1, y2) - bottom).coerceAtLeast(18f)
                    val rect = PDRectangle(left, bottom, w, h)
                    val subtype = if (shapeKind == ShapeKind.RECTANGLE) {
                        PDAnnotationSquareCircle.SUB_TYPE_SQUARE
                    } else {
                        PDAnnotationSquareCircle.SUB_TYPE_CIRCLE
                    }
                    PDAnnotationSquareCircle(subtype).apply {
                        annotationName = annotId
                        rectangle = rect
                        color = pdColor
                        constantOpacity = clampedOpacity
                        isPrinted = true
                        borderStyle = PDBorderStyleDictionary().apply { width = clampedWidth }
                        if (!author.isNullOrBlank()) titlePopup = author.trim()
                        appearance = if (shapeKind == ShapeKind.RECTANGLE) {
                            buildRectAppearance(doc, rect, pdColor, clampedWidth, clampedOpacity)
                        } else {
                            buildCircleAppearance(doc, rect, pdColor, clampedWidth, clampedOpacity)
                        }
                    }
                }
            }
            page.annotations.add(annotation)
            doc.save(outputFile)
        }
        return annotId
    }

    fun addFreeTextAnnotation(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        normRect: NormRect,
        text: String,
        style: FreeTextStyle = FreeTextStyle(),
        author: String? = null,
        password: String? = null
    ): String {
        val cleanText = sanitizeWinAnsi(text.trim())
        require(cleanText.isNotEmpty()) { "Text box cannot be empty." }
        val annotId = "paperleaf_freetext_${UUID.randomUUID()}"

        PdfBoxAnnotationWriter.loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val pdfRect = normToPdfRect(normRect, box, minWidthPt = 72f, minHeightPt = 28f)

            val freeText = PDAnnotationMarkup()
            freeText.cosObject.setName(COSName.SUBTYPE, "FreeText")
            freeText.annotationName = annotId
            freeText.rectangle = pdfRect
            freeText.contents = cleanText
            freeText.isPrinted = true
            val pdColor = PDColor(
                floatArrayOf(style.textColorRgb.first, style.textColorRgb.second, style.textColorRgb.third),
                PDDeviceRGB.INSTANCE
            )
            freeText.color = pdColor
            freeText.cosObject.setString(
                COSName.DA,
                "/Helv ${"%.1f".format(style.fontSizePt)} Tf ${"%.2f".format(style.textColorRgb.first)} ${"%.2f".format(style.textColorRgb.second)} ${"%.2f".format(style.textColorRgb.third)} rg"
            )
            freeText.cosObject.setInt(
                COSName.Q,
                when (style.align) {
                    FreeTextAlign.LEFT -> 0
                    FreeTextAlign.CENTER -> 1
                    FreeTextAlign.RIGHT -> 2
                }
            )
            if (!author.isNullOrBlank()) {
                freeText.titlePopup = author.trim()
            }
            freeText.appearance = buildFreeTextAppearance(doc, pdfRect, cleanText, style)
            page.annotations.add(freeText)
            doc.save(outputFile)
        }
        return annotId
    }

    fun updateFreeTextAnnotation(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        annotationId: String,
        newText: String,
        style: FreeTextStyle,
        password: String? = null
    ) {
        val cleanText = sanitizeWinAnsi(newText.trim())
        require(cleanText.isNotEmpty()) { "Text box cannot be empty." }

        PdfBoxAnnotationWriter.loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val target = PdfBoxAnnotationWriter.findAnnotationById(page, pageIndex, annotationId)
                ?: throw IllegalArgumentException("Text box $annotationId not found")
            val rect = target.rectangle ?: PDRectangle(50f, 500f, 180f, 44f)
            target.contents = cleanText
            target.color = PDColor(
                floatArrayOf(style.textColorRgb.first, style.textColorRgb.second, style.textColorRgb.third),
                PDDeviceRGB.INSTANCE
            )
            target.appearance = buildFreeTextAppearance(doc, rect, cleanText, style)
            doc.save(outputFile)
        }
    }

    /**
     * Moves and/or resizes ANY draggable annotation (Ink, Line, Arrow, Square, Circle, Sticky Note,
     * FreeText) to [newNormRect] in normalized page space and rebuilds its ISO `/AP /N` stream.
     */
    fun moveOrResizeAnnotation(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        annotationId: String,
        newNormRect: NormRect,
        password: String? = null
    ) {
        PdfBoxAnnotationWriter.loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val target = PdfBoxAnnotationWriter.findAnnotationById(page, pageIndex, annotationId)
                ?: throw IllegalArgumentException("Annotation $annotationId not found")

            val oldRect = target.rectangle ?: PDRectangle(50f, 500f, 60f, 60f)
            val newRect = normToPdfRect(newNormRect, box, minWidthPt = 16f, minHeightPt = 16f)
            val rgb = PdfBoxAnnotationWriter.extractRgb(target.color)
            val pdColor = PDColor(floatArrayOf(rgb.first, rgb.second, rgb.third), PDDeviceRGB.INSTANCE)
            val opacity = PdfBoxAnnotationWriter.extractOpacity(target)
            val strokeWidth = PdfBoxAnnotationWriter.extractStrokeWidth(target)

            when (target.subtype) {
                "Ink" -> {
                    val inkList = target.cosObject.getDictionaryObject(COSName.INKLIST) as? COSArray
                    if (inkList != null && oldRect.width > 0.5f && oldRect.height > 0.5f) {
                        val sx = newRect.width / oldRect.width
                        val sy = newRect.height / oldRect.height
                        val remapped = mutableListOf<List<Pair<Float, Float>>>()
                        val newCosInk = COSArray()
                        for (i in 0 until inkList.size()) {
                            val arr = inkList.getObject(i) as? COSArray ?: continue
                            val pts = mutableListOf<Pair<Float, Float>>()
                            val newStroke = COSArray()
                            var j = 0
                            while (j + 1 < arr.size()) {
                                val ox = (arr.getObject(j) as? COSNumber)?.floatValue()
                                val oy = (arr.getObject(j + 1) as? COSNumber)?.floatValue()
                                if (ox != null && oy != null) {
                                    val nx = newRect.lowerLeftX + (ox - oldRect.lowerLeftX) * sx
                                    val ny = newRect.lowerLeftY + (oy - oldRect.lowerLeftY) * sy
                                    pts.add(nx to ny)
                                    newStroke.add(COSFloat(nx))
                                    newStroke.add(COSFloat(ny))
                                }
                                j += 2
                            }
                            if (pts.size >= 2) {
                                remapped.add(pts)
                                newCosInk.add(newStroke)
                            }
                        }
                        target.cosObject.setItem(COSName.INKLIST, newCosInk)
                        target.rectangle = newRect
                        target.appearance = buildInkAppearanceSimple(doc, newRect, remapped, pdColor, strokeWidth, opacity)
                    } else {
                        target.rectangle = newRect
                    }
                }
                "Line" -> {
                    val lineAnnot = target as? PDAnnotationLine
                    val oldLine = lineAnnot?.line
                    val sx = if (oldRect.width > 0.5f) newRect.width / oldRect.width else 1f
                    val sy = if (oldRect.height > 0.5f) newRect.height / oldRect.height else 1f
                    val (x1, y1, x2, y2) = if (oldLine != null && oldLine.size == 4) {
                        listOf(
                            newRect.lowerLeftX + (oldLine[0] - oldRect.lowerLeftX) * sx,
                            newRect.lowerLeftY + (oldLine[1] - oldRect.lowerLeftY) * sy,
                            newRect.lowerLeftX + (oldLine[2] - oldRect.lowerLeftX) * sx,
                            newRect.lowerLeftY + (oldLine[3] - oldRect.lowerLeftY) * sy
                        )
                    } else {
                        listOf(newRect.lowerLeftX, newRect.lowerLeftY, newRect.upperRightX, newRect.upperRightY)
                    }
                    lineAnnot?.line = floatArrayOf(x1, y1, x2, y2)
                    target.rectangle = newRect
                    val le = target.cosObject.getDictionaryObject(COSName.LE) as? COSArray
                    val hasArrow = le != null && (0 until le.size()).any { i ->
                        (le.getObject(i) as? COSName)?.name?.contains("Arrow", ignoreCase = true) == true
                    }
                    target.appearance = buildLineOrArrowAppearance(doc, newRect, x1, y1, x2, y2, pdColor, strokeWidth, opacity, hasArrow)
                }
                "Square" -> {
                    target.rectangle = newRect
                    target.appearance = buildRectAppearance(doc, newRect, pdColor, strokeWidth, opacity)
                }
                "Circle" -> {
                    target.rectangle = newRect
                    target.appearance = buildCircleAppearance(doc, newRect, pdColor, strokeWidth, opacity)
                }
                "FreeText" -> {
                    target.rectangle = newRect
                    val alignInt = target.cosObject.getInt(COSName.Q, 0)
                    val align = when (alignInt) {
                        1 -> FreeTextAlign.CENTER
                        2 -> FreeTextAlign.RIGHT
                        else -> FreeTextAlign.LEFT
                    }
                    target.appearance = buildFreeTextAppearance(
                        doc,
                        newRect,
                        sanitizeWinAnsi(target.contents.orEmpty().ifBlank { "Text" }),
                        FreeTextStyle(textColorRgb = rgb, align = align)
                    )
                }
                "Text" -> {
                    val iconSize = 22f
                    val fixedRect = PDRectangle(newRect.lowerLeftX, newRect.lowerLeftY, iconSize, iconSize)
                    target.rectangle = fixedRect
                    if (target is PDAnnotationText) {
                        target.appearance = buildStickyNoteIconAppearance(doc, fixedRect, pdColor)
                    }
                }
                else -> {
                    target.rectangle = newRect
                }
            }
            doc.save(outputFile)
        }
    }

    // ---- Direct On-Page Image Insert / Move / Resize / Delete (File -> File for DraftSessionManager) ----

    fun addImageToPageFile(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        bitmap: Bitmap,
        targetNormRect: NormRect,
        password: String? = null
    ) {
        PdfBoxAnnotationWriter.loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            isolatePageResources(page)
            val box = page.cropBox ?: page.mediaBox
            val pdfRect = normToPdfRect(targetNormRect, box, minWidthPt = 24f, minHeightPt = 24f)
            val imgXObj = JPEGFactory.createFromImage(doc, bitmap, 0.90f)

            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                cs.drawImage(imgXObj, pdfRect.lowerLeftX, pdfRect.lowerLeftY, pdfRect.width, pdfRect.height)
            }
            doc.save(outputFile)
        }
    }

    fun replaceEmbeddedImageInFile(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        imageResourceName: String,
        replacementBitmap: Bitmap,
        password: String? = null
    ) {
        PdfBoxAnnotationWriter.loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val isolated = isolatePageResources(page)
            val targetName = COSName.getPDFName(imageResourceName)
            val replacement = JPEGFactory.createFromImage(doc, replacementBitmap, 0.90f)
            isolated.put(targetName, replacement)
            doc.save(outputFile)
        }
    }

    /**
     * Moves & resizes an existing embedded image invocation (`cm` + `/ImX Do`) cleanly on [pageIndex].
     */
    fun transformEmbeddedImageInFile(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        imageResourceName: String,
        occurrenceIndex: Int,
        targetNormRect: NormRect,
        password: String? = null
    ) {
        PdfBoxAnnotationWriter.loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val pdfRect = normToPdfRect(targetNormRect, box, minWidthPt = 20f, minHeightPt = 20f)

            val parser = PDFStreamParser(page)
            parser.parse()
            val tokens = parser.tokens.toMutableList()
            val targetCos = COSName.getPDFName(imageResourceName)

            var occ = 0
            var replaced = false
            var i = 0
            while (i < tokens.size) {
                val tok = tokens[i]
                if (tok is Operator && tok.name == "Do" && i >= 1 && tokens[i - 1] == targetCos) {
                    if (occ == occurrenceIndex) {
                        // Look back within 12 tokens for the preceding `cm` operator inside the same q..Q block
                        var cmIdx = -1
                        for (k in (i - 2) downTo max(0, i - 12)) {
                            val prev = tokens[k]
                            if (prev is Operator && prev.name == "cm" && k >= 6) {
                                cmIdx = k
                                break
                            }
                            if (prev is Operator && (prev.name == "Q" || prev.name == "Do")) break
                        }
                        if (cmIdx >= 6) {
                            tokens[cmIdx - 6] = COSFloat(pdfRect.width)
                            tokens[cmIdx - 5] = COSFloat(0f)
                            tokens[cmIdx - 4] = COSFloat(0f)
                            tokens[cmIdx - 3] = COSFloat(pdfRect.height)
                            tokens[cmIdx - 2] = COSFloat(pdfRect.lowerLeftX)
                            tokens[cmIdx - 1] = COSFloat(pdfRect.lowerLeftY)
                            replaced = true
                            break
                        } else {
                            // No immediate cm found: wrap the Do token in q <matrix> cm /Im Do Q
                            val prefix = listOf<Any>(
                                Operator.getOperator("q"),
                                COSFloat(pdfRect.width), COSFloat(0f),
                                COSFloat(0f), COSFloat(pdfRect.height),
                                COSFloat(pdfRect.lowerLeftX), COSFloat(pdfRect.lowerLeftY),
                                Operator.getOperator("cm")
                            )
                            tokens.addAll(i - 1, prefix)
                            tokens.add(i + prefix.size + 1, Operator.getOperator("Q"))
                            replaced = true
                            break
                        }
                    }
                    occ++
                }
                i++
            }
            if (!replaced) {
                throw IllegalArgumentException("Embedded image /$imageResourceName (#$occurrenceIndex) not found on page.")
            }

            val updated = PDStream(doc)
            updated.createOutputStream(COSName.FLATE_DECODE).use { out ->
                ContentStreamWriter(out).writeTokens(tokens)
            }
            page.setContents(updated)
            doc.save(outputFile)
        }
    }

    /**
     * Deletes a specific embedded image invocation (`/ImX Do`) cleanly from [pageIndex].
     */
    fun deleteEmbeddedImageInFile(
        sourceFile: File,
        outputFile: File,
        pageIndex: Int,
        imageResourceName: String,
        occurrenceIndex: Int,
        password: String? = null
    ) {
        PdfBoxAnnotationWriter.loadDoc(sourceFile, password).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
            val page = doc.getPage(pageIndex)
            val parser = PDFStreamParser(page)
            parser.parse()
            val tokens = parser.tokens.toMutableList()
            val targetCos = COSName.getPDFName(imageResourceName)

            var occ = 0
            var removed = false
            var i = 0
            while (i < tokens.size) {
                val tok = tokens[i]
                if (tok is Operator && tok.name == "Do" && i >= 1 && tokens[i - 1] == targetCos) {
                    if (occ == occurrenceIndex) {
                        tokens.removeAt(i)
                        tokens.removeAt(i - 1)
                        removed = true
                        break
                    }
                    occ++
                }
                i++
            }
            if (!removed) {
                throw IllegalArgumentException("Embedded image /$imageResourceName not found.")
            }

            val updated = PDStream(doc)
            updated.createOutputStream(COSName.FLATE_DECODE).use { out ->
                ContentStreamWriter(out).writeTokens(tokens)
            }
            page.setContents(updated)
            doc.save(outputFile)
        }
    }

    // ---- Helpers ----

    private fun isolatePageResources(page: PDPage): PDResources {
        val clonedResDict = COSDictionary()
        val origResDict = page.resources?.cosObject
        if (origResDict != null) {
            for (key in origResDict.keySet()) {
                val value = origResDict.getDictionaryObject(key)
                if (key == COSName.XOBJECT && value is COSDictionary) {
                    val xObjCopy = COSDictionary()
                    for (xKey in value.keySet()) {
                        xObjCopy.setItem(xKey, value.getItem(xKey))
                    }
                    clonedResDict.setItem(COSName.XOBJECT, xObjCopy)
                } else {
                    clonedResDict.setItem(key, origResDict.getItem(key))
                }
            }
        }
        val isolated = PDResources(clonedResDict)
        page.resources = isolated
        return isolated
    }

    private fun normToPdfRect(
        norm: NormRect,
        pageBox: PDRectangle,
        minWidthPt: Float,
        minHeightPt: Float
    ): PDRectangle {
        val left = pageBox.lowerLeftX + norm.left.coerceIn(0f, 0.96f) * pageBox.width
        val right = pageBox.lowerLeftX + norm.right.coerceIn(0.02f, 1f) * pageBox.width
        val top = pageBox.upperRightY - norm.top.coerceIn(0f, 0.96f) * pageBox.height
        val bottom = pageBox.upperRightY - norm.bottom.coerceIn(0.02f, 1f) * pageBox.height
        val w = (right - left).coerceAtLeast(minWidthPt)
        val h = (top - bottom).coerceAtLeast(minHeightPt)
        val clampedLeft = left.coerceIn(pageBox.lowerLeftX, (pageBox.upperRightX - w).coerceAtLeast(pageBox.lowerLeftX))
        val clampedBottom = bottom.coerceIn(pageBox.lowerLeftY, (pageBox.upperRightY - h).coerceAtLeast(pageBox.lowerLeftY))
        return PDRectangle(clampedLeft, clampedBottom, w, h)
    }

    private fun resolveFont(style: FreeTextStyle): PDFont = when (style.fontFamily) {
        FreeTextFontFamily.SANS -> when {
            style.bold && style.italic -> PDType1Font.HELVETICA_BOLD_OBLIQUE
            style.bold -> PDType1Font.HELVETICA_BOLD
            style.italic -> PDType1Font.HELVETICA_OBLIQUE
            else -> PDType1Font.HELVETICA
        }
        FreeTextFontFamily.SERIF -> when {
            style.bold && style.italic -> PDType1Font.TIMES_BOLD_ITALIC
            style.bold -> PDType1Font.TIMES_BOLD
            style.italic -> PDType1Font.TIMES_ITALIC
            else -> PDType1Font.TIMES_ROMAN
        }
        FreeTextFontFamily.MONO -> when {
            style.bold && style.italic -> PDType1Font.COURIER_BOLD_OBLIQUE
            style.bold -> PDType1Font.COURIER_BOLD
            style.italic -> PDType1Font.COURIER_OBLIQUE
            else -> PDType1Font.COURIER
        }
    }

    private fun buildFreeTextAppearance(
        doc: PDDocument,
        rect: PDRectangle,
        text: String,
        style: FreeTextStyle
    ): PDAppearanceDictionary {
        val apStream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, rect.width, rect.height)
            resources = PDResources()
        }
        val font = resolveFont(style)
        val fontSize = style.fontSizePt.coerceIn(8f, 48f)
        val pad = 6f
        val maxTextW = (rect.width - pad * 2f).coerceAtLeast(24f)
        val wrappedLines = wrapLines(text, font, fontSize, maxTextW)
        val lineStep = fontSize * 1.25f

        PDAppearanceContentStream(apStream).use { cs ->
            if (style.fillBackground) {
                cs.setNonStrokingColor(style.backgroundColorRgb.first, style.backgroundColorRgb.second, style.backgroundColorRgb.third)
                cs.addRect(0f, 0f, rect.width, rect.height)
                cs.fill()
                cs.setStrokingColor(style.textColorRgb.first, style.textColorRgb.second, style.textColorRgb.third)
                cs.setLineWidth(0.8f)
                cs.addRect(0.5f, 0.5f, rect.width - 1f, rect.height - 1f)
                cs.stroke()
            }
            cs.setNonStrokingColor(style.textColorRgb.first, style.textColorRgb.second, style.textColorRgb.third)
            var y = rect.height - pad - fontSize
            for (line in wrappedLines) {
                if (y < pad * 0.4f) break
                val lineW = runCatching { font.getStringWidth(line) / 1000f * fontSize }.getOrDefault(0f)
                val x = when (style.align) {
                    FreeTextAlign.LEFT -> pad
                    FreeTextAlign.CENTER -> ((rect.width - lineW) * 0.5f).coerceAtLeast(pad)
                    FreeTextAlign.RIGHT -> (rect.width - pad - lineW).coerceAtLeast(pad)
                }
                cs.beginText()
                cs.setFont(font, fontSize)
                cs.newLineAtOffset(x, y)
                cs.showText(line)
                cs.endText()
                y -= lineStep
            }
        }
        return PDAppearanceDictionary().apply { setNormalAppearance(apStream) }
    }

    private fun wrapLines(text: String, font: PDFont, fontSize: Float, maxWidth: Float): List<String> {
        val out = mutableListOf<String>()
        for (para in text.split('\n')) {
            val words = para.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) {
                out.add("")
                continue
            }
            var current = words.first()
            for (w in words.drop(1)) {
                val candidate = "$current $w"
                val candW = runCatching { font.getStringWidth(candidate) / 1000f * fontSize }.getOrDefault(0f)
                if (candW <= maxWidth) {
                    current = candidate
                } else {
                    out.add(current)
                    current = w
                }
            }
            out.add(current)
        }
        return out
    }

    private fun buildLineOrArrowAppearance(
        doc: PDDocument,
        rect: PDRectangle,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: PDColor,
        strokeWidth: Float,
        opacity: Float,
        drawArrowHead: Boolean
    ): PDAppearanceDictionary {
        val apStream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, rect.width, rect.height)
            resources = PDResources()
        }
        val gs = PDExtendedGraphicsState().apply {
            strokingAlphaConstant = opacity
            nonStrokingAlphaConstant = opacity
        }
        PDAppearanceContentStream(apStream).use { cs ->
            cs.setGraphicsStateParameters(gs)
            cs.setStrokingColor(color)
            cs.setNonStrokingColor(color)
            cs.setLineWidth(strokeWidth)
            cs.setLineCapStyle(1)
            val lx1 = x1 - rect.lowerLeftX
            val ly1 = y1 - rect.lowerLeftY
            val lx2 = x2 - rect.lowerLeftX
            val ly2 = y2 - rect.lowerLeftY
            cs.moveTo(lx1, ly1)
            cs.lineTo(lx2, ly2)
            cs.stroke()

            if (drawArrowHead) {
                val angle = atan2((ly2 - ly1).toDouble(), (lx2 - lx1).toDouble())
                val headLen = max(strokeWidth * 4.2f, 10f).toDouble()
                val spread = Math.toRadians(26.0)
                val ax1 = (lx2 - headLen * cos(angle - spread)).toFloat()
                val ay1 = (ly2 - headLen * sin(angle - spread)).toFloat()
                val ax2 = (lx2 - headLen * cos(angle + spread)).toFloat()
                val ay2 = (ly2 - headLen * sin(angle + spread)).toFloat()
                cs.moveTo(lx2, ly2)
                cs.lineTo(ax1, ay1)
                cs.lineTo(ax2, ay2)
                cs.closePath()
                cs.fill()
            }
        }
        return PDAppearanceDictionary().apply { setNormalAppearance(apStream) }
    }

    private fun buildRectAppearance(
        doc: PDDocument,
        rect: PDRectangle,
        color: PDColor,
        strokeWidth: Float,
        opacity: Float
    ): PDAppearanceDictionary {
        val apStream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, rect.width, rect.height)
            resources = PDResources()
        }
        val gs = PDExtendedGraphicsState().apply { strokingAlphaConstant = opacity }
        val inset = strokeWidth * 0.5f + 1f
        PDAppearanceContentStream(apStream).use { cs ->
            cs.setGraphicsStateParameters(gs)
            cs.setStrokingColor(color)
            cs.setLineWidth(strokeWidth)
            cs.addRect(inset, inset, (rect.width - inset * 2f).coerceAtLeast(2f), (rect.height - inset * 2f).coerceAtLeast(2f))
            cs.stroke()
        }
        return PDAppearanceDictionary().apply { setNormalAppearance(apStream) }
    }

    private fun buildCircleAppearance(
        doc: PDDocument,
        rect: PDRectangle,
        color: PDColor,
        strokeWidth: Float,
        opacity: Float
    ): PDAppearanceDictionary {
        val apStream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, rect.width, rect.height)
            resources = PDResources()
        }
        val gs = PDExtendedGraphicsState().apply { strokingAlphaConstant = opacity }
        val inset = strokeWidth * 0.5f + 1f
        val cx = rect.width * 0.5f
        val cy = rect.height * 0.5f
        val rx = (rect.width * 0.5f - inset).coerceAtLeast(2f)
        val ry = (rect.height * 0.5f - inset).coerceAtLeast(2f)
        val k = 0.5522847f // Standard cubic Bezier approximation of an ellipse

        PDAppearanceContentStream(apStream).use { cs ->
            cs.setGraphicsStateParameters(gs)
            cs.setStrokingColor(color)
            cs.setLineWidth(strokeWidth)
            cs.moveTo(cx + rx, cy)
            cs.curveTo(cx + rx, cy + ry * k, cx + rx * k, cy + ry, cx, cy + ry)
            cs.curveTo(cx - rx * k, cy + ry, cx - rx, cy + ry * k, cx - rx, cy)
            cs.curveTo(cx - rx, cy - ry * k, cx - rx * k, cy - ry, cx, cy - ry)
            cs.curveTo(cx + rx * k, cy - ry, cx + rx, cy - ry * k, cx + rx, cy)
            cs.closePath()
            cs.stroke()
        }
        return PDAppearanceDictionary().apply { setNormalAppearance(apStream) }
    }

    private fun buildInkAppearanceSimple(
        doc: PDDocument,
        rect: PDRectangle,
        strokes: List<List<Pair<Float, Float>>>,
        color: PDColor,
        strokeWidth: Float,
        opacity: Float
    ): PDAppearanceDictionary {
        val apStream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, rect.width, rect.height)
            resources = PDResources()
        }
        val gs = PDExtendedGraphicsState().apply { strokingAlphaConstant = opacity }
        PDAppearanceContentStream(apStream).use { cs ->
            cs.setGraphicsStateParameters(gs)
            cs.setStrokingColor(color)
            cs.setLineWidth(strokeWidth)
            cs.setLineCapStyle(1)
            cs.setLineJoinStyle(1)
            for (s in strokes) {
                if (s.size < 2) continue
                cs.moveTo(s[0].first - rect.lowerLeftX, s[0].second - rect.lowerLeftY)
                for (k in 1 until s.size) {
                    cs.lineTo(s[k].first - rect.lowerLeftX, s[k].second - rect.lowerLeftY)
                }
                cs.stroke()
            }
        }
        return PDAppearanceDictionary().apply { setNormalAppearance(apStream) }
    }

    private fun buildStickyNoteIconAppearance(
        doc: PDDocument,
        rect: PDRectangle,
        color: PDColor
    ): PDAppearanceDictionary {
        val apStream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, rect.width, rect.height)
            resources = PDResources()
        }
        PDAppearanceContentStream(apStream).use { cs ->
            cs.setNonStrokingColor(color)
            cs.addRect(1f, 1f, rect.width - 2f, rect.height - 2f)
            cs.fill()
            cs.setStrokingColor(0.25f, 0.25f, 0.25f)
            cs.setLineWidth(1f)
            cs.addRect(1f, 1f, rect.width - 2f, rect.height - 2f)
            cs.stroke()
        }
        return PDAppearanceDictionary().apply { setNormalAppearance(apStream) }
    }

    private fun sanitizeWinAnsi(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch == '\n' -> sb.append('\n')
                WinAnsiEncoding.INSTANCE.contains(ch.code) || ch.code in 32..126 -> sb.append(ch)
                else -> sb.append(' ')
            }
        }
        return sb.toString()
    }
}
