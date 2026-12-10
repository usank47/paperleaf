package com.example.paperleaf.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDSimpleFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.font.encoding.MacRomanEncoding
import com.tom_roush.pdfbox.pdmodel.font.encoding.StandardEncoding
import com.tom_roush.pdfbox.pdmodel.font.encoding.WinAnsiEncoding
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PdfTextRunItem(
    val index: Int,
    val pageIndex: Int,
    val operatorName: String,
    val text: String,
    val fontName: String = "Unknown",
    val isEditable: Boolean = true,
    val ineligibleReason: String? = null
)

data class PdfEmbeddedImageItem(
    val resourceName: String,
    val pageIndex: Int,
    val width: Int,
    val height: Int
)

data class ContentEditResult(
    val replacementsMade: Int,
    val destinationUri: Uri,
    val skippedUnsupportedRuns: Int = 0
)

/**
 * Honest, font-aware PDF content-stream & embedded-resource editor powered by Apache PDFBox-Android.
 *
 * - Inspects the active font (`Tf`) for every `Tj` / `TJ` run before allowing direct string edits:
 *   Type0/CID fonts, Identity-H encodings, and custom-encoded subset fonts are explicitly flagged as
 *   ineligible rather than silently producing garbled glyphs (`CAN-EDIT-001`).
 * - Preserves `TJ` numeric kerning arrays wherever replacement occurs within a single string segment.
 * - Supports full WinAnsi Latin-1 characters (including accents) instead of stripping to 7-bit ASCII.
 * - Clones shared page resource dictionaries before swapping an embedded image (`CAN-EDIT-002`) so
 *   unrelated pages sharing the same resource dictionary are never modified.
 */
class PdfContentEditor(
    private val context: Context,
    private val saveManager: PdfSaveManager
) {

    suspend fun inspectPageTextRuns(
        uri: Uri,
        pageIndex: Int,
        password: String? = null
    ): Result<List<PdfTextRunItem>> = withContext(Dispatchers.IO) {
        runCatching {
            loadDocument(uri, password).use { doc ->
                require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
                val page = doc.getPage(pageIndex)
                val parser = PDFStreamParser(page)
                parser.parse()
                val tokens = parser.tokens
                val resources = page.resources
                val runs = mutableListOf<PdfTextRunItem>()
                var runIdx = 0
                var activeFontCosName: COSName? = null

                for (i in tokens.indices) {
                    val token = tokens[i]
                    if (token is Operator) {
                        if (token.name == "Tf" && i >= 2) {
                            val maybeName = tokens[i - 2]
                            if (maybeName is COSName) {
                                activeFontCosName = maybeName
                            }
                            continue
                        }
                        if (i == 0) continue

                        val fontInfo = evaluateFontEditability(resources, activeFontCosName)
                        when (token.name) {
                            "Tj" -> {
                                val prev = tokens[i - 1]
                                if (prev is COSString) {
                                    val text = decodeStringForDisplay(prev, fontInfo.font)
                                    if (text.isNotBlank()) {
                                        runs.add(
                                            PdfTextRunItem(
                                                index = runIdx++,
                                                pageIndex = pageIndex,
                                                operatorName = "Tj",
                                                text = text,
                                                fontName = fontInfo.displayName,
                                                isEditable = fontInfo.isDirectlyEditable,
                                                ineligibleReason = fontInfo.reason
                                            )
                                        )
                                    }
                                }
                            }
                            "TJ" -> {
                                val prev = tokens[i - 1]
                                if (prev is COSArray) {
                                    val joined = buildString {
                                        for (j in 0 until prev.size()) {
                                            val item = prev.getObject(j)
                                            if (item is COSString) append(decodeStringForDisplay(item, fontInfo.font))
                                        }
                                    }
                                    if (joined.isNotBlank()) {
                                        runs.add(
                                            PdfTextRunItem(
                                                index = runIdx++,
                                                pageIndex = pageIndex,
                                                operatorName = "TJ",
                                                text = joined,
                                                fontName = fontInfo.displayName,
                                                isEditable = fontInfo.isDirectlyEditable,
                                                ineligibleReason = fontInfo.reason
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                runs
            }
        }
    }

    /**
     * Rewrites matching text directly from [sourceFile] to [outputFile] for live draft editing
     * with full Undo/Redo support.
     */
    fun replaceTextInFile(
        sourceFile: java.io.File,
        outputFile: java.io.File,
        pageIndex: Int,
        findText: String,
        replaceText: String,
        password: String? = null
    ): Int {
        require(findText.isNotEmpty()) { "Search text to replace cannot be empty." }
        val doc = if (password.isNullOrEmpty()) PDDocument.load(sourceFile) else PDDocument.load(sourceFile, password)
        return doc.use { pdDoc ->
            val (replacements, _) = replaceTextInLoadedDocument(pdDoc, pageIndex, findText, replaceText)
            pdDoc.save(outputFile)
            replacements
        }
    }

    /**
     * Rewrites matching text inside eligible PDF `Tj` / `TJ` content-stream operators on [pageIndex],
     * preserving `TJ` kerning spacing arrays and refusing to corrupt Type0/CID or unencodable fonts.
     */
    suspend fun replaceTextInContentStream(
        source: Uri,
        destination: Uri,
        pageIndex: Int,
        findText: String,
        replaceText: String,
        password: String? = null
    ): Result<ContentEditResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(findText.isNotEmpty()) { "Search text to replace cannot be empty." }
            loadDocument(source, password).use { doc ->
                val (replacements, skippedUnsupported) = replaceTextInLoadedDocument(doc, pageIndex, findText, replaceText)
                when (val saveRes = saveManager.saveWithStagedWriter(destination) { doc.save(it) }) {
                    is PdfSaveResult.Success -> ContentEditResult(
                        replacementsMade = replacements,
                        destinationUri = saveRes.destinationUri,
                        skippedUnsupportedRuns = skippedUnsupported
                    )
                    is PdfSaveResult.Failure -> throw IllegalStateException("Save failed: ${saveRes.message}")
                }
            }
        }
    }

    private fun replaceTextInLoadedDocument(
        doc: PDDocument,
        pageIndex: Int,
        findText: String,
        replaceText: String
    ): Pair<Int, Int> {
        require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
        if (doc.isEncrypted && !doc.currentAccessPermission.canModify()) {
            throw IllegalStateException("This PDF restricts content modification.")
        }
        var replacements = 0
        var skippedUnsupported = 0
        val skippedReasons = LinkedHashSet<String>()

        val page = doc.getPage(pageIndex)
        val resources = page.resources
        val parser = PDFStreamParser(page)
        parser.parse()
        val tokens = parser.tokens.toMutableList()
        var activeFontCosName: COSName? = null

        for (i in tokens.indices) {
            val token = tokens[i]
            if (token is Operator) {
                if (token.name == "Tf" && i >= 2) {
                    val maybeName = tokens[i - 2]
                    if (maybeName is COSName) activeFontCosName = maybeName
                    continue
                }
                if (i == 0) continue

                val fontInfo = evaluateFontEditability(resources, activeFontCosName)
                when (token.name) {
                    "Tj" -> {
                        val prev = tokens[i - 1]
                        if (prev is COSString) {
                            val decoded = decodeStringForDisplay(prev, fontInfo.font)
                            if (decoded.contains(findText)) {
                                if (!fontInfo.isDirectlyEditable) {
                                    skippedUnsupported++
                                    fontInfo.reason?.let { skippedReasons.add(it) }
                                } else {
                                    val updated = decoded.replace(findText, replaceText)
                                    val encoded = encodeForSimpleFont(updated, fontInfo.font)
                                    tokens[i - 1] = COSString(encoded)
                                    replacements++
                                }
                            }
                        }
                    }
                    "TJ" -> {
                        val prev = tokens[i - 1]
                        if (prev is COSArray) {
                            val joined = buildString {
                                for (j in 0 until prev.size()) {
                                    val elem = prev.getObject(j)
                                    if (elem is COSString) append(decodeStringForDisplay(elem, fontInfo.font))
                                }
                            }
                            if (joined.contains(findText)) {
                                if (!fontInfo.isDirectlyEditable) {
                                    skippedUnsupported++
                                    fontInfo.reason?.let { skippedReasons.add(it) }
                                } else {
                                    val replacedArray = replaceInsideTjArrayPreservingKerning(
                                        original = prev,
                                        findText = findText,
                                        replaceText = replaceText,
                                        font = fontInfo.font
                                    )
                                    tokens[i - 1] = replacedArray
                                    replacements++
                                }
                            }
                        }
                    }
                }
            }
        }

        if (replacements == 0) {
            if (skippedUnsupported > 0) {
                throw IllegalStateException(
                    "Matched \"$findText\" in $skippedUnsupported text run(s) using unsupported font encoding: " +
                        "${skippedReasons.joinToString("; ")}. Direct rewrite was refused to prevent corrupt glyphs."
                )
            }
            throw IllegalArgumentException(
                "No directly editable content-stream text matched \"$findText\". " +
                    "Scanned pages or complex fonts require OCR or adding a new text run."
            )
        }

        val updatedStream = PDStream(doc)
        updatedStream.createOutputStream(COSName.FLATE_DECODE).use { out ->
            ContentStreamWriter(out).writeTokens(tokens)
        }
        page.setContents(updatedStream)
        return replacements to skippedUnsupported
    }

    /**
     * Appends a genuine native PDF text run (`BT ... Tf ... Td (...) Tj ET`) into [pageIndex],
     * preserving Latin-1/WinAnsi accents cleanly rather than stripping to 7-bit ASCII.
     */
    suspend fun addNativeTextToPage(
        source: Uri,
        destination: Uri,
        pageIndex: Int,
        text: String,
        xFraction: Float = 0.1f,
        yFractionFromTop: Float = 0.15f,
        fontSizePt: Float = 14f,
        password: String? = null
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = text.trim()
            require(trimmed.isNotEmpty()) { "Enter text to insert into the PDF." }
            val cleanText = sanitizeWinAnsiPreservingAccents(trimmed)
            require(cleanText.isNotEmpty()) { "Text contains no WinAnsi-encodable characters." }

            loadDocument(source, password).use { doc ->
                require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
                if (doc.isEncrypted && !doc.currentAccessPermission.canModify()) {
                    throw IllegalStateException("This PDF restricts content modification.")
                }
                val page = doc.getPage(pageIndex)
                val box = page.cropBox ?: page.mediaBox
                val x = box.lowerLeftX + box.width * xFraction.coerceIn(0.04f, 0.85f)
                val y = box.upperRightY - box.height * yFractionFromTop.coerceIn(0.06f, 0.94f)
                val clampedSize = fontSizePt.coerceIn(8f, 48f)

                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, clampedSize)
                    cs.newLineAtOffset(x, y)
                    for ((lineIdx, line) in cleanText.lines().withIndex()) {
                        if (lineIdx > 0) cs.newLineAtOffset(0f, -(clampedSize * 1.35f))
                        cs.showText(line)
                    }
                    cs.endText()
                }

                when (val saveRes = saveManager.saveWithStagedWriter(destination) { doc.save(it) }) {
                    is PdfSaveResult.Success -> saveRes.destinationUri
                    is PdfSaveResult.Failure -> throw IllegalStateException("Save failed: ${saveRes.message}")
                }
            }
        }
    }

    suspend fun inspectPageImages(
        uri: Uri,
        pageIndex: Int,
        password: String? = null
    ): Result<List<PdfEmbeddedImageItem>> = withContext(Dispatchers.IO) {
        runCatching {
            loadDocument(uri, password).use { doc ->
                require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
                val resources = doc.getPage(pageIndex).resources ?: return@use emptyList()
                val images = mutableListOf<PdfEmbeddedImageItem>()
                for (name in resources.xObjectNames ?: emptyList()) {
                    val xObj = runCatching { resources.getXObject(name) }.getOrNull()
                    if (xObj is PDImageXObject) {
                        images.add(
                            PdfEmbeddedImageItem(
                                resourceName = name.name,
                                pageIndex = pageIndex,
                                width = xObj.width,
                                height = xObj.height
                            )
                        )
                    }
                }
                images
            }
        }
    }

    suspend fun replaceEmbeddedImage(
        source: Uri,
        destination: Uri,
        pageIndex: Int,
        imageResourceName: String,
        replacementImageUri: Uri,
        password: String? = null
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodeImage(replacementImageUri)
                ?: throw IllegalStateException("Unable to decode replacement image")
            try {
                replaceEmbeddedImageBitmap(
                    source = source,
                    destination = destination,
                    pageIndex = pageIndex,
                    imageResourceName = imageResourceName,
                    replacementBitmap = bitmap,
                    password = password
                ).getOrThrow()
            } finally {
                bitmap.recycle()
            }
        }
    }

    suspend fun replaceEmbeddedImageBitmap(
        source: Uri,
        destination: Uri,
        pageIndex: Int,
        imageResourceName: String,
        replacementBitmap: Bitmap,
        password: String? = null
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            loadDocument(source, password).use { doc ->
                require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
                if (doc.isEncrypted && !doc.currentAccessPermission.canModify()) {
                    throw IllegalStateException("This PDF restricts content modification.")
                }
                val page = doc.getPage(pageIndex)
                val resources = isolateResourcesIfShared(doc, page)
                    ?: throw IllegalStateException("Page has no image resources")
                val targetCosName = resources.xObjectNames
                    ?.firstOrNull { it.name == imageResourceName }
                    ?: throw IllegalStateException("Embedded image \"$imageResourceName\" not found")

                val replacementXObj = JPEGFactory.createFromImage(doc, replacementBitmap, 0.88f)
                resources.put(targetCosName, replacementXObj)

                when (val saveRes = saveManager.saveWithStagedWriter(destination) { doc.save(it) }) {
                    is PdfSaveResult.Success -> saveRes.destinationUri
                    is PdfSaveResult.Failure -> throw IllegalStateException("Save failed: ${saveRes.message}")
                }
            }
        }
    }

    /**
     * Prevents mutating a shared `/Resources` or `/XObject` dictionary referenced by other pages.
     */
    private fun isolateResourcesIfShared(doc: PDDocument, targetPage: PDPage): PDResources? {
        val currentRes = targetPage.resources ?: return null
        val resDict = currentRes.cosObject
        val xObjDict = resDict.getCOSDictionary(COSName.XOBJECT)

        var shared = false
        for (i in 0 until doc.numberOfPages) {
            val other = doc.getPage(i)
            if (other.cosObject === targetPage.cosObject) continue
            val otherRes = other.resources?.cosObject ?: continue
            if (otherRes === resDict || (xObjDict != null && otherRes.getCOSDictionary(COSName.XOBJECT) === xObjDict)) {
                shared = true
                break
            }
        }
        if (!shared) return currentRes

        val clonedResDict = COSDictionary(resDict)
        if (xObjDict != null) {
            clonedResDict.setItem(COSName.XOBJECT, COSDictionary(xObjDict))
        }
        val cloned = PDResources(clonedResDict)
        targetPage.resources = cloned
        return cloned
    }

    private data class FontEditability(
        val font: PDFont?,
        val displayName: String,
        val isDirectlyEditable: Boolean,
        val reason: String? = null
    )

    private fun evaluateFontEditability(
        resources: PDResources?,
        fontCosName: COSName?
    ): FontEditability {
        if (resources == null || fontCosName == null) {
            return FontEditability(
                font = null,
                displayName = "Unknown",
                isDirectlyEditable = false,
                reason = "No active font resource found for this text run."
            )
        }
        val font = runCatching { resources.getFont(fontCosName) }.getOrNull()
            ?: return FontEditability(
                font = null,
                displayName = fontCosName.name,
                isDirectlyEditable = false,
                reason = "Font resource ${fontCosName.name} could not be resolved."
            )

        val baseName = font.name ?: fontCosName.name
        if (font is PDType0Font) {
            return FontEditability(
                font = font,
                displayName = baseName,
                isDirectlyEditable = false,
                reason = "CID/Type0 font ($baseName) uses glyph-ID mapping; direct stream rewrite is disabled to avoid corruption."
            )
        }
        if (font is PDSimpleFont) {
            val isSubset = SUBSET_FONT_REGEX.containsMatchIn(baseName)
            val enc = font.encoding
            val isStandard14TextFont = font.isStandard14 &&
                !baseName.equals("Symbol", ignoreCase = true) &&
                !baseName.equals("ZapfDingbats", ignoreCase = true)
            val standardSingleByte = enc is WinAnsiEncoding ||
                enc is StandardEncoding ||
                enc is MacRomanEncoding ||
                isStandard14TextFont
            if (isSubset && !standardSingleByte) {
                return FontEditability(
                    font = font,
                    displayName = baseName,
                    isDirectlyEditable = false,
                    reason = "Subset font ($baseName) uses a custom encoding; missing glyphs could corrupt output."
                )
            }
            if (isSubset) {
                return FontEditability(
                    font = font,
                    displayName = baseName,
                    isDirectlyEditable = false,
                    reason = "Embedded subset font ($baseName) may omit replacement glyphs."
                )
            }
            if (!standardSingleByte) {
                return FontEditability(
                    font = font,
                    displayName = baseName,
                    isDirectlyEditable = false,
                    reason = "Font ($baseName) uses a non-standard custom encoding."
                )
            }
            return FontEditability(
                font = font,
                displayName = baseName,
                isDirectlyEditable = true
            )
        }

        return FontEditability(
            font = font,
            displayName = baseName,
            isDirectlyEditable = false,
            reason = "Unsupported font type (${font.javaClass.simpleName}) for in-place content-stream editing."
        )
    }

    private fun decodeStringForDisplay(cosString: COSString, font: PDFont?): String {
        val rawBytes = cosString.bytes
        if (font is PDSimpleFont) {
            val sb = StringBuilder(rawBytes.size)
            for (b in rawBytes) {
                val code = b.toInt() and 0xFF
                val unicode = runCatching { font.toUnicode(code) }.getOrNull()
                if (!unicode.isNullOrEmpty()) {
                    sb.append(unicode)
                } else if (code in 32..255) {
                    sb.append(code.toChar())
                }
            }
            return sb.toString()
        }
        return cosString.string
    }

    private fun encodeForSimpleFont(text: String, font: PDFont?): ByteArray {
        if (font != null) {
            return try {
                font.encode(text)
            } catch (e: Exception) {
                throw IllegalArgumentException(
                    "Replacement text contains characters unsupported by font ${font.name}: ${e.message}"
                )
            }
        }
        return text.toByteArray(Charsets.ISO_8859_1)
    }

    /**
     * Replaces [findText] with [replaceText] inside a `TJ` array while preserving numeric kerning
     * entries whenever the match lies within individual `COSString` segments. If a match spans
     * across kerning-split strings, only the spanning segments are merged while surrounding kerning
     * numbers remain intact.
     */
    private fun replaceInsideTjArrayPreservingKerning(
        original: COSArray,
        findText: String,
        replaceText: String,
        font: PDFont?
    ): COSArray {
        // First pass: check if every match lies within individual COSString segments (preserves 100% of kerning)
        var replacedInPlace = false
        val inPlaceResult = COSArray()
        for (j in 0 until original.size()) {
            val elem = original.getObject(j)
            if (elem is COSString) {
                val seg = decodeStringForDisplay(elem, font)
                if (seg.contains(findText)) {
                    val updated = seg.replace(findText, replaceText)
                    inPlaceResult.add(COSString(encodeForSimpleFont(updated, font)))
                    replacedInPlace = true
                } else {
                    inPlaceResult.add(elem)
                }
            } else {
                inPlaceResult.add(elem)
            }
        }
        if (replacedInPlace) {
            return inPlaceResult
        }

        // Second pass: match spans across kerning splits — coalesce only the spanning range
        val segmentTexts = mutableListOf<Triple<Int, Int, String>>() // (arrayIndex, charStart, decoded)
        val full = StringBuilder()
        for (j in 0 until original.size()) {
            val elem = original.getObject(j)
            if (elem is COSString) {
                val seg = decodeStringForDisplay(elem, font)
                segmentTexts.add(Triple(j, full.length, seg))
                full.append(seg)
            }
        }
        val fullStr = full.toString()
        val matchStart = fullStr.indexOf(findText)
        if (matchStart < 0) return original
        val matchEnd = matchStart + findText.length

        val firstSeg = segmentTexts.firstOrNull { (_, start, seg) -> start + seg.length > matchStart } ?: return original
        val lastSeg = segmentTexts.lastOrNull { (_, start, _) -> start < matchEnd } ?: return original

        val spanStartIdx = firstSeg.first
        val spanEndIdx = lastSeg.first
        val spanJoined = buildString {
            for (j in spanStartIdx..spanEndIdx) {
                val elem = original.getObject(j)
                if (elem is COSString) append(decodeStringForDisplay(elem, font))
            }
        }
        val updatedSpan = spanJoined.replace(findText, replaceText)

        val merged = COSArray()
        for (j in 0 until spanStartIdx) merged.add(original.getObject(j))
        merged.add(COSString(encodeForSimpleFont(updatedSpan, font)))
        for (j in (spanEndIdx + 1) until original.size()) merged.add(original.getObject(j))
        return merged
    }

    private fun loadDocument(uri: Uri, password: String?): PDDocument {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to read source PDF")
        return stream.use { input ->
            if (password.isNullOrEmpty()) PDDocument.load(input) else PDDocument.load(input, password)
        }
    }

    private fun decodeImage(uri: Uri): Bitmap? {
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }

    private fun sanitizeWinAnsiPreservingAccents(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch == '\n' -> sb.append('\n')
                WinAnsiEncoding.INSTANCE.contains(ch.code) -> sb.append(ch)
                ch.code in 32..126 -> sb.append(ch)
                else -> sb.append(' ')
            }
        }
        return sb.toString()
    }

    private companion object {
        val SUBSET_FONT_REGEX = Regex("^[A-Z]{6}\\+")
    }
}
