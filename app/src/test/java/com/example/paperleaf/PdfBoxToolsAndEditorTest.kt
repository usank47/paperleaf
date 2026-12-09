package com.example.paperleaf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.paperleaf.data.SamplePdfProvider
import com.example.paperleaf.pdf.CompressionLevel
import com.example.paperleaf.pdf.DocumentScanProcessor
import com.example.paperleaf.pdf.PdfBoxDocumentProcessor
import com.example.paperleaf.pdf.PdfBoxTextExtractor
import com.example.paperleaf.pdf.PdfContentEditor
import com.example.paperleaf.pdf.PdfOutputValidator
import com.example.paperleaf.pdf.PdfSaveManager
import com.example.paperleaf.pdf.PerspectiveQuad
import com.example.paperleaf.pdf.ScanFilterMode
import com.example.paperleaf.security.TemporaryFileManager
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

/**
 * End-to-end offline tests verifying genuine Apache PDFBox-Android document operations:
 * - Page organizer (rotate, reorder, delete, duplicate, insert blank, crop, extract)
 * - Merge, Split, Compression, AES-128 Password Encrypt & Unlock
 * - Bitmaps -> PDF, Plain Text & HTML Export
 * - Android 9–12 Fallback Search & Text Extraction
 * - True Phase-3 Content-Stream Text Editing & In-Place Embedded Image Replacement
 * - Perspective Warp & Document Scan Filters
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfBoxToolsAndEditorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var sampleUri: Uri
    private lateinit var tempFileManager: TemporaryFileManager
    private lateinit var saveManager: PdfSaveManager
    private lateinit var processor: PdfBoxDocumentProcessor
    private lateinit var contentEditor: PdfContentEditor
    private lateinit var textExtractor: PdfBoxTextExtractor

    private val outputFiles = mutableMapOf<Uri, File>()

    private val headerValidator = PdfOutputValidator { file ->
        file.exists() && file.length() > 32 &&
            file.readText(Charsets.US_ASCII).let { it.startsWith("%PDF-") && it.contains("%%EOF") }
    }

    @Before
    fun setUp() {
        runCatching {
            val field = FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
        sampleUri = runBlocking { SamplePdfProvider.getOrCreateSampleUri(context) }
        tempFileManager = TemporaryFileManager(tempFolder.newFolder("pdfbox_tmp"))
        saveManager = PdfSaveManager(
            tempFileManager = tempFileManager,
            openDestination = { uri ->
                val outFile = outputFiles.getOrPut(uri) { tempFolder.newFile("out_${outputFiles.size}.pdf") }
                FileOutputStream(outFile)
            },
            openSourceStream = { uri -> context.contentResolver.openInputStream(uri) },
            validator = headerValidator
        )
        processor = PdfBoxDocumentProcessor(context, saveManager, tempFileManager)
        contentEditor = PdfContentEditor(context, saveManager)
        textExtractor = PdfBoxTextExtractor(context)
    }

    private fun newDest(name: String): Pair<Uri, File> {
        val file = tempFolder.newFile(name)
        val uri = Uri.parse("content://paperleaf.test/$name")
        outputFiles[uri] = file
        return uri to file
    }

    @Test
    fun `page organizer rotate, reorder, delete, duplicate, insert blank, crop, and extract work on real PDF`() = runBlocking {
        // 1. Rotate page 0 by 90 degrees
        val (rotUri, rotFile) = newDest("rotated.pdf")
        assertTrue(processor.rotatePages(sampleUri, rotUri, setOf(0), 90).isSuccess)
        PDDocument.load(rotFile).use { doc ->
            assertEquals(5, doc.numberOfPages)
            assertEquals(90, doc.getPage(0).rotation)
            assertEquals(0, doc.getPage(1).rotation)
        }

        // 2. Reorder pages [4, 0, 2]
        val (reordUri, reordFile) = newDest("reordered.pdf")
        assertTrue(processor.reorderPages(sampleUri, reordUri, listOf(4, 0, 2)).isSuccess)
        PDDocument.load(reordFile).use { doc ->
            assertEquals(3, doc.numberOfPages)
        }

        // 3. Delete page 1 and 3 -> 3 pages remain
        val (delUri, delFile) = newDest("deleted.pdf")
        assertTrue(processor.deletePages(sampleUri, delUri, setOf(1, 3)).isSuccess)
        PDDocument.load(delFile).use { doc -> assertEquals(3, doc.numberOfPages) }

        // 4. Duplicate page 0 -> 6 pages
        val (dupUri, dupFile) = newDest("duplicated.pdf")
        assertTrue(processor.duplicatePages(sampleUri, dupUri, setOf(0)).isSuccess)
        PDDocument.load(dupFile).use { doc -> assertEquals(6, doc.numberOfPages) }

        // 5. Insert blank page after page 0 -> 6 pages
        val (blankUri, blankFile) = newDest("blank_added.pdf")
        assertTrue(processor.insertBlankPage(sampleUri, blankUri, 0).isSuccess)
        PDDocument.load(blankFile).use { doc -> assertEquals(6, doc.numberOfPages) }

        // 6. Crop page 0 by 30pt -> smaller CropBox
        val (cropUri, cropFile) = newDest("cropped.pdf")
        assertTrue(processor.cropPages(sampleUri, cropUri, setOf(0), 30f).isSuccess)
        PDDocument.load(cropFile).use { doc ->
            val p0 = doc.getPage(0)
            assertTrue("CropBox width must shrink by 60pt", p0.cropBox.width < p0.mediaBox.width - 50f)
        }

        // 7. Extract pages [0, 4] -> 2 pages
        val (extUri, extFile) = newDest("extracted.pdf")
        assertTrue(processor.extractPages(sampleUri, extUri, listOf(0, 4)).isSuccess)
        PDDocument.load(extFile).use { doc -> assertEquals(2, doc.numberOfPages) }
    }

    @Test
    fun `merge, split, bitmaps to PDF, compression, and AES password encrypt and unlock work offline`() = runBlocking {
        // 1. Merge 2 copies of the 5-page sample PDF -> 10 pages
        val (mergeUri, mergeFile) = newDest("merged.pdf")
        val mergeCount = processor.mergePdfs(listOf(sampleUri, sampleUri), mergeUri).getOrThrow()
        assertEquals(10, mergeCount)
        PDDocument.load(mergeFile).use { doc -> assertEquals(10, doc.numberOfPages) }

        // 2. Split pages 2..4 (indices 1..3) -> 3 pages
        val (splitUri, splitFile) = newDest("split.pdf")
        val splitCount = processor.splitPdfRange(sampleUri, splitUri, 1, 3).getOrThrow()
        assertEquals(3, splitCount)
        PDDocument.load(splitFile).use { doc -> assertEquals(3, doc.numberOfPages) }

        // 3. Create PDF from 2 bitmaps & then compress embedded images
        val bmp1 = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
        val bmp2 = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.LTGRAY) }
        val (imgPdfUri, imgPdfFile) = newDest("from_bitmaps.pdf")
        val createdPages = processor.bitmapsToPdf(listOf(bmp1, bmp2), imgPdfUri).getOrThrow()
        assertEquals(2, createdPages)

        val imgPdfFileProviderUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            File(context.cacheDir, "paperleaf_samples/from_bitmaps_in.pdf").apply {
                parentFile?.mkdirs()
                imgPdfFile.copyTo(this, overwrite = true)
            }
        )
        val (compUri, _) = newDest("compressed.pdf")
        val summary = processor.compressPdf(imgPdfFileProviderUri, compUri, CompressionLevel.STRONG).getOrThrow()
        assertEquals(2, summary.imagesReencoded)
        assertTrue(summary.compressedBytes > 0L)

        // 4. Encrypt with password, confirm load requires password, then unlock cleanly
        val (encUri, encFile) = newDest("encrypted.pdf")
        assertTrue(
            processor.encryptPdf(
                source = sampleUri,
                destination = encUri,
                userPassword = "leaf-secret",
                ownerPassword = "owner-secret",
                allowPrinting = true,
                allowCopy = false
            ).isSuccess
        )
        PDDocument.load(encFile, "leaf-secret").use { doc ->
            assertTrue(doc.isEncrypted)
            assertEquals(5, doc.numberOfPages)
        }

        val encProviderUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            File(context.cacheDir, "paperleaf_samples/enc_in.pdf").apply {
                parentFile?.mkdirs()
                encFile.copyTo(this, overwrite = true)
            }
        )
        val (unlockUri, unlockFile) = newDest("unlocked.pdf")
        assertTrue(processor.removePassword(encProviderUri, unlockUri, "leaf-secret").isSuccess)
        PDDocument.load(unlockFile).use { doc ->
            assertFalse("Unlocked PDF must no longer be encrypted", doc.isEncrypted)
            assertEquals(5, doc.numberOfPages)
        }
    }

    @Test
    fun `fallback text extractor searches and extracts text across all pages`() = runBlocking {
        val page0Text = textExtractor.extractPageText(sampleUri, 0)
        assertTrue("Page 1 must mention Paperleaf", page0Text.contains("Paperleaf", ignoreCase = true))

        val matches = textExtractor.searchDocument(sampleUri, "Paperleaf").last()
        assertTrue("Full-document fallback search must find matches across pages", matches.isNotEmpty())
    }

    @Test
    fun `content editor rewrites actual PDF text stream and replaces embedded images in-place`() = runBlocking {
        // 1. Inspect real Tj/TJ text runs on page 0 of Paperleaf_Sample_Guide.pdf
        val runs = contentEditor.inspectPageTextRuns(sampleUri, 0).getOrThrow()
        assertTrue("Sample PDF page 1 must expose editable Tj text runs", runs.isNotEmpty())

        // 2. Rewrite "Paperleaf" -> "LeafReader" inside actual PDF content stream (no white boxes!)
        val (editedUri, editedFile) = newDest("stream_edited.pdf")
        val editRes = contentEditor.replaceTextInContentStream(
            source = sampleUri,
            destination = editedUri,
            pageIndex = 0,
            findText = "Paperleaf",
            replaceText = "LeafReader"
        ).getOrThrow()
        assertTrue(editRes.replacementsMade >= 1)

        PDDocument.load(editedFile).use { doc ->
            val extracted = PDFTextStripper().apply { startPage = 1; endPage = 1 }.getText(doc)
            assertTrue("Rewritten PDF content stream must contain new text", extracted.contains("LeafReader"))
        }

        // 3. Insert native PDF text run
        val (addedUri, addedFile) = newDest("native_text_added.pdf")
        assertTrue(
            contentEditor.addNativeTextToPage(
                source = sampleUri,
                destination = addedUri,
                pageIndex = 0,
                text = "Verified Native Stream Note",
                yFractionFromTop = 0.70f,
                fontSizePt = 14f
            ).isSuccess
        )
        PDDocument.load(addedFile).use { doc ->
            val extracted = PDFTextStripper().apply { startPage = 1; endPage = 1 }.getText(doc)
            assertTrue(extracted.contains("Verified Native Stream Note"))
        }

        // 4. Inspect & replace an embedded PDImageXObject in-place
        val srcBmp = Bitmap.createBitmap(200, 150, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val (imgDocUri, imgDocFile) = newDest("img_doc.pdf")
        processor.bitmapsToPdf(listOf(srcBmp), imgDocUri).getOrThrow()

        val imgDocProviderUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            File(context.cacheDir, "paperleaf_samples/img_doc_in.pdf").apply {
                parentFile?.mkdirs()
                imgDocFile.copyTo(this, overwrite = true)
            }
        )
        val embeddedImages = contentEditor.inspectPageImages(imgDocProviderUri, 0).getOrThrow()
        assertEquals(1, embeddedImages.size)

        val replacementBmp = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val (replacedUri, replacedFile) = newDest("img_replaced.pdf")
        assertTrue(
            contentEditor.replaceEmbeddedImageBitmap(
                source = imgDocProviderUri,
                destination = replacedUri,
                pageIndex = 0,
                imageResourceName = embeddedImages.first().resourceName,
                replacementBitmap = replacementBmp
            ).isSuccess
        )
        val replacedProviderUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            File(context.cacheDir, "paperleaf_samples/img_replaced_check.pdf").apply {
                parentFile?.mkdirs()
                replacedFile.copyTo(this, overwrite = true)
            }
        )
        val inspectedAfter = contentEditor.inspectPageImages(replacedProviderUri, 0).getOrThrow()
        assertEquals(1, inspectedAfter.size)
        assertEquals(320, inspectedAfter.first().width)
        assertEquals(240, inspectedAfter.first().height)
    }

    @Test
    fun `document scan processor applies perspective warp and B&W document filter cleanly`() {
        val raw = Bitmap.createBitmap(800, 1000, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val warped = DocumentScanProcessor.warpAndFilter(
            source = raw,
            quad = PerspectiveQuad(tlX = 0.1f, tlY = 0.1f, trX = 0.9f, trY = 0.12f, brX = 0.88f, brY = 0.9f, blX = 0.12f, blY = 0.88f),
            filterMode = ScanFilterMode.BLACK_AND_WHITE
        )
        assertTrue(warped.width >= 320)
        assertTrue(warped.height >= 320)
        raw.recycle()
        warped.recycle()
    }
}
