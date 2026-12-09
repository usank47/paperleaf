package com.example.paperleaf.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PdfTextRunItem(
    val index: Int,
    val pageIndex: Int,
    val operatorName: String,
    val text: String
)

data class PdfEmbeddedImageItem(
    val resourceName: String,
    val pageIndex: Int,
    val width: Int,
    val height: Int
)

data class ContentEditResult(
    val replacementsMade: Int,
    val destinationUri: Uri
)

/**
 * Genuine Phase-3 PDF content-stream & embedded-resource editor powered by Apache PDFBox-Android.
 *
 * Unlike opaque-box workarounds, [replaceTextInContentStream] parses actual PDF `Tj` / `TJ`
 * content-stream operators and rewrites the underlying string operands via [ContentStreamWriter],
 * and [replaceEmbeddedImage] swaps the actual [PDImageXObject] entry in the page's resource
 * dictionary while preserving the page's transformation matrix and layout.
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
                val runs = mutableListOf<PdfTextRunItem>()
                var runIdx = 0

                for (i in tokens.indices) {
                    val token = tokens[i]
                    if (token is Operator && i > 0) {
                        when (token.name) {
                            "Tj" -> {
                                val prev = tokens[i - 1]
                                if (prev is COSString) {
                                    val text = prev.string
                                    if (text.isNotBlank()) {
                                        runs.add(PdfTextRunItem(runIdx++, pageIndex, "Tj", text))
                                    }
                                }
                            }
                            "TJ" -> {
                                val prev = tokens[i - 1]
                                if (prev is COSArray) {
                                    val joined = buildString {
                                        for (j in 0 until prev.size()) {
                                            val item = prev.getObject(j)
                                            if (item is COSString) append(item.string)
                                        }
                                    }
                                    if (joined.isNotBlank()) {
                                        runs.add(PdfTextRunItem(runIdx++, pageIndex, "TJ", joined))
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
     * Rewrites matching text inside actual PDF `Tj` / `TJ` content-stream operators on [pageIndex]
     * and writes the resulting PDF safely via [PdfSaveManager].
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
            val safeReplacement = sanitizeWinAnsi(replaceText)
            var replacements = 0

            loadDocument(source, password).use { doc ->
                require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
                val page = doc.getPage(pageIndex)
                val parser = PDFStreamParser(page)
                parser.parse()
                val tokens = parser.tokens.toMutableList()

                for (i in tokens.indices) {
                    val token = tokens[i]
                    if (token is Operator && i > 0) {
                        when (token.name) {
                            "Tj" -> {
                                val prev = tokens[i - 1]
                                if (prev is COSString && prev.string.contains(findText)) {
                                    val updated = prev.string.replace(findText, safeReplacement)
                                    tokens[i - 1] = COSString(updated)
                                    replacements++
                                }
                            }
                            "TJ" -> {
                                val prev = tokens[i - 1]
                                if (prev is COSArray) {
                                    val joined = buildString {
                                        for (j in 0 until prev.size()) {
                                            val elem = prev.getObject(j)
                                            if (elem is COSString) append(elem.string)
                                        }
                                    }
                                    if (joined.contains(findText)) {
                                        val updated = joined.replace(findText, safeReplacement)
                                        val newArray = COSArray()
                                        newArray.add(COSString(updated))
                                        tokens[i - 1] = newArray
                                        replacements++
                                    }
                                }
                            }
                        }
                    }
                }

                require(replacements > 0) {
                    "No directly editable content-stream text matched \"$findText\". " +
                        "Subsetted CID fonts or scanned pages may require OCR or adding a new text run."
                }

                val updatedStream = PDStream(doc)
                updatedStream.createOutputStream(COSName.FLATE_DECODE).use { out ->
                    ContentStreamWriter(out).writeTokens(tokens)
                }
                page.setContents(updatedStream)

                when (val saveRes = saveManager.saveWithStagedWriter(destination) { doc.save(it) }) {
                    is PdfSaveResult.Success -> ContentEditResult(replacements, saveRes.destinationUri)
                    is PdfSaveResult.Failure -> throw IllegalStateException("Save failed: ${saveRes.errorKind}")
                }
            }
        }
    }

    /**
     * Appends a genuine native PDF text run (`BT ... Tf ... Td (...) Tj ET`) into [pageIndex].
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
            val cleanText = sanitizeWinAnsi(text.trim())
            require(cleanText.isNotEmpty()) { "Enter text to insert into the PDF." }
            loadDocument(source, password).use { doc ->
                require(pageIndex in 0 until doc.numberOfPages) { "Page out of range" }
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
                    is PdfSaveResult.Failure -> throw IllegalStateException("Save failed: ${saveRes.errorKind}")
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
                val resources = doc.getPage(pageIndex).resources
                    ?: throw IllegalStateException("Page has no image resources")
                val targetCosName = resources.xObjectNames
                    ?.firstOrNull { it.name == imageResourceName }
                    ?: throw IllegalStateException("Embedded image \"$imageResourceName\" not found")

                val replacementXObj = JPEGFactory.createFromImage(doc, replacementBitmap, 0.88f)
                resources.put(targetCosName, replacementXObj)

                when (val saveRes = saveManager.saveWithStagedWriter(destination) { doc.save(it) }) {
                    is PdfSaveResult.Success -> saveRes.destinationUri
                    is PdfSaveResult.Failure -> throw IllegalStateException("Save failed: ${saveRes.errorKind}")
                }
            }
        }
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

    private fun sanitizeWinAnsi(raw: String): String =
        raw.map { ch -> if (ch.code in 32..126 || ch == '\n') ch else ' ' }.joinToString("")
}
