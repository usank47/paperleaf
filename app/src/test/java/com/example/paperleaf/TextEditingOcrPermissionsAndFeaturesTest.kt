package com.example.paperleaf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.paperleaf.data.LocalSpacesRepository
import com.example.paperleaf.data.RecentDocumentsRepository
import com.example.paperleaf.data.SamplePdfProvider
import com.example.paperleaf.data.UserPreferencesRepository
import com.example.paperleaf.pdf.DefaultPdfOutputValidator
import com.example.paperleaf.pdf.OcrLanguageOption
import com.example.paperleaf.pdf.OcrPdfProcessor
import com.example.paperleaf.pdf.OcrRecognizedLine
import com.example.paperleaf.pdf.PdfBoxTextExtractor
import com.example.paperleaf.pdf.PdfCapabilityDetector
import com.example.paperleaf.pdf.PdfContentEditor
import com.example.paperleaf.pdf.PdfSaveManager
import com.example.paperleaf.security.LocalFileActions
import com.example.paperleaf.security.LocalFileMutationResult
import com.example.paperleaf.security.TemporaryFileManager
import com.example.paperleaf.ui.tools.decodeBoundedImage
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSInteger
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

/**
 * Verification suite for Repair Priorities 3, 4 & 5 plus remaining offline canonical features:
 * - Font-aware text editing (subset/custom rejection, TJ kerning preservation, WinAnsi accents, shared resource isolation)
 * - Offline OCR (language availability, rotated & cropped coordinate mapping, accented text layer)
 * - Per-document permission inspection (`AccessPermission`)
 * - Nested outlines, internal GoTo links, cancellable progress search, 1001-page PDF sanity
 * - Starred metadata preservation, Local Spaces CRUD & reordering, LocalFileActions rename/delete,
 *   opt-in form suggestion privacy filters, and bounded standalone Image Viewer decoding.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TextEditingOcrPermissionsAndFeaturesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var tempFileManager: TemporaryFileManager
    private val outputMap = mutableMapOf<Uri, File>()
    private lateinit var saveManager: PdfSaveManager
    private lateinit var contentEditor: PdfContentEditor
    private lateinit var textExtractor: PdfBoxTextExtractor

    @Before
    fun setUp() {
        runCatching {
            val field = FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        tempFileManager = TemporaryFileManager(tempFolder.newFolder("features_tmp"))
        saveManager = PdfSaveManager(
            tempFileManager = tempFileManager,
            openDestination = { uri ->
                val f = outputMap.getOrPut(uri) { tempFolder.newFile("out_${outputMap.size}.pdf") }
                FileOutputStream(f)
            },
            openSourceStream = { uri ->
                outputMap[uri]?.let { FileInputStream(it) } ?: context.contentResolver.openInputStream(uri)
            },
            validator = DefaultPdfOutputValidator
        )
        contentEditor = PdfContentEditor(context, saveManager)
        textExtractor = PdfBoxTextExtractor(context)
    }

    @After
    fun tearDown() {
        dataStoreScope.cancel()
    }

    private fun exposeAsProviderUri(file: File, name: String): Uri {
        val target = File(context.cacheDir, "paperleaf_samples/$name").apply {
            parentFile?.mkdirs()
            file.copyTo(this, overwrite = true)
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
    }

    @Test
    fun `repair 3 content editor rejects subset fonts, preserves TJ kerning and WinAnsi accents, and isolates shared resources`() = runBlocking {
        // 1. Build a PDF with:
        //    - Page 1: kerning-split TJ array using WinAnsi Helvetica + a subset font run ("ABCDEF+Custom")
        val pdfFile = tempFolder.newFile("font_awareness.pdf")
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.LETTER)
            doc.addPage(page)

            val resources = PDResources()
            resources.put(COSName.getPDFName("F1"), PDType1Font.HELVETICA)
            // Synthetic subset Type1 font dictionary (ABCDEF+CustomSans)
            val subsetFontDict = COSDictionary().apply {
                setName(COSName.TYPE, "Font")
                setName(COSName.SUBTYPE, "Type1")
                setName(COSName.BASE_FONT, "ABCDEF+CustomSans")
            }
            val fontsDict = resources.cosObject.getDictionaryObject(COSName.FONT) as COSDictionary
            fontsDict.setItem(COSName.getPDFName("F2"), subsetFontDict)
            page.resources = resources

            val contentBytes = """
                BT
                /F1 14 Tf
                50 700 Td
                [(Hello) -35 ( World) -20 ( Cafe)] TJ
                0 -30 Td
                /F2 12 Tf
                (SubsetOnlyText) Tj
                ET
            """.trimIndent().toByteArray(Charsets.ISO_8859_1)

            val stream = com.tom_roush.pdfbox.pdmodel.common.PDStream(doc)
            stream.createOutputStream(COSName.FLATE_DECODE).use { it.write(contentBytes) }
            page.setContents(stream)
            doc.save(pdfFile)
        }

        val uri = exposeAsProviderUri(pdfFile, "font_awareness.pdf")
        val inspected = contentEditor.inspectPageTextRuns(uri, 0).getOrThrow()
        val editableRun = inspected.first { it.text.contains("Hello") }
        val subsetRun = inspected.first { it.text.contains("SubsetOnlyText") }
        assertTrue("Standard Helvetica run must be editable", editableRun.isEditable)
        assertFalse("Subset font run must be flagged non-editable", subsetRun.isEditable)
        assertNotNull("Non-editable run must explain why", subsetRun.ineligibleReason)

        // Attempting to rewrite subset-font run MUST fail honestly instead of corrupting glyphs
        val subsetDestUri = Uri.parse("content://paperleaf.test/subset_fail.pdf")
        outputMap[subsetDestUri] = tempFolder.newFile("subset_fail.pdf")
        val subsetRes = contentEditor.replaceTextInContentStream(uri, subsetDestUri, 0, "SubsetOnlyText", "Corrupted")
        assertTrue("Rewriting subset font must be refused", subsetRes.isFailure)

        // Replacing "Cafe" with accented WinAnsi "Café" preserves numeric kerning in TJ array!
        val accentDestFile = tempFolder.newFile("accent_kerning.pdf")
        val accentDestUri = Uri.parse("content://paperleaf.test/accent_kerning.pdf")
        outputMap[accentDestUri] = accentDestFile
        val accentRes = contentEditor.replaceTextInContentStream(uri, accentDestUri, 0, "Cafe", "Café").getOrThrow()
        assertEquals(1, accentRes.replacementsMade)

        PDDocument.load(accentDestFile).use { doc ->
            val extracted = PDFTextStripper().apply { startPage = 1; endPage = 1 }.getText(doc)
            assertTrue("Accented WinAnsi text 'Café' must be preserved: $extracted", extracted.contains("Café"))

            // Confirm numeric kerning (-35, -20) remained intact inside TJ array!
            val parser = PDFStreamParser(doc.getPage(0))
            parser.parse()
            val tjArrays = parser.tokens.filterIsInstance<COSArray>()
            val hasKerningNumbers = tjArrays.any { arr ->
                (0 until arr.size()).any { idx ->
                    val obj = arr.getObject(idx)
                    obj is COSInteger && obj.intValue() == -35
                }
            }
            assertTrue("TJ numeric kerning (-35) must remain intact after text replacement", hasKerningNumbers)
        }

        // 2. Shared /Resources isolation test for in-place image replacement
        val sharedImgFile = tempFolder.newFile("shared_resources.pdf")
        PDDocument().use { doc ->
            val page1 = PDPage(PDRectangle.LETTER)
            val page2 = PDPage(PDRectangle.LETTER)
            doc.addPage(page1)
            doc.addPage(page2)

            val origBmp = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
            val imgXObj = JPEGFactory.createFromImage(doc, origBmp, 0.85f)
            origBmp.recycle()

            val sharedRes = PDResources()
            sharedRes.put(COSName.getPDFName("Im0"), imgXObj)
            // Deliberately point BOTH pages to the exact same COSDictionary for /Resources
            page1.cosObject.setItem(COSName.RESOURCES, sharedRes.cosObject)
            page2.cosObject.setItem(COSName.RESOURCES, sharedRes.cosObject)

            listOf(page1, page2).forEach { p ->
                val raw = "q 100 0 0 80 50 500 cm /Im0 Do Q".toByteArray(Charsets.US_ASCII)
                val s = com.tom_roush.pdfbox.pdmodel.common.PDStream(doc)
                s.createOutputStream(COSName.FLATE_DECODE).use { it.write(raw) }
                p.setContents(s)
            }
            doc.save(sharedImgFile)
        }

        val sharedUri = exposeAsProviderUri(sharedImgFile, "shared_resources.pdf")
        val replacedFile = tempFolder.newFile("shared_isolated_out.pdf")
        val replacedUri = Uri.parse("content://paperleaf.test/shared_isolated_out.pdf")
        outputMap[replacedUri] = replacedFile
        val newBmp = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val replaceImgResult = contentEditor.replaceEmbeddedImageBitmap(
            source = sharedUri,
            destination = replacedUri,
            pageIndex = 0,
            imageResourceName = "Im0",
            replacementBitmap = newBmp
        )
        newBmp.recycle()
        assertTrue("Shared resource image replacement must succeed: $replaceImgResult", replaceImgResult.isSuccess)

        val replacedCheckUri = exposeAsProviderUri(replacedFile, "shared_isolated_check.pdf")
        val page0Imgs = contentEditor.inspectPageImages(replacedCheckUri, 0).getOrThrow()
        val page1Imgs = contentEditor.inspectPageImages(replacedCheckUri, 1).getOrThrow()
        assertEquals("Page 1 must receive new 320px image", 320, page0Imgs.single().width)
        assertEquals("Page 2 must retain untouched original 100px image", 100, page1Imgs.single().width)
    }

    @Test
    fun `repair 4 OCR processor exposes honest offline languages and embeds accented text on rotated and cropped pages`() {
        val processor = OcrPdfProcessor(context, saveManager, tempFileManager)
        val langs = processor.availableLanguages()
        assertTrue("Latin must be marked bundled offline", langs.first { it == OcrLanguageOption.LATIN_BUNDLED }.isBundledOffline)
        assertFalse("Chinese must be honestly marked unavailable offline", langs.first { it == OcrLanguageOption.CHINESE_UNAVAILABLE }.isBundledOffline)

        // Embed accented OCR text onto 5 pages: rotations 0, 90, 180, 270, and offset CropBox
        val outFile = tempFolder.newFile("ocr_rotated_cropped.pdf")
        PDDocument().use { doc ->
            val configs = listOf(
                Triple(0, PDRectangle(0f, 0f, 612f, 792f), "Café Rot0"),
                Triple(90, PDRectangle(0f, 0f, 612f, 792f), "España Rot90"),
                Triple(180, PDRectangle(0f, 0f, 612f, 792f), "Naïve Rot180"),
                Triple(270, PDRectangle(0f, 0f, 612f, 792f), "Résumé Rot270"),
                Triple(0, PDRectangle(60f, 80f, 480f, 620f), "Cropped Über")
            )
            for ((rotation, cropBox, sampleLine) in configs) {
                val page = PDPage(PDRectangle.LETTER)
                page.rotation = rotation
                page.cropBox = cropBox
                doc.addPage(page)

                val written = processor.embedRecognizedLinesOnPage(
                    pdDoc = doc,
                    page = page,
                    bitmapWidth = 1000,
                    bitmapHeight = 1400,
                    lines = listOf(
                        OcrRecognizedLine(text = sampleLine, leftPx = 120, topPx = 200, rightPx = 620, bottomPx = 260)
                    ),
                    font = PDType1Font.HELVETICA,
                    isUnicodeType0 = false
                )
                assertEquals(1, written)
            }
            doc.save(outFile)
        }

        val validation = DefaultPdfOutputValidator.validateDetailed(outFile)
        assertTrue("OCR output PDF must pass strict Flate validation: ${validation.failureReason}", validation.isValid)
        PDDocument.load(outFile).use { doc ->
            val stripper = PDFTextStripper()
            listOf("Café Rot0", "España Rot90", "Naïve Rot180", "Résumé Rot270", "Cropped Über").forEachIndexed { idx, expected ->
                stripper.startPage = idx + 1
                stripper.endPage = idx + 1
                val extracted = stripper.getText(doc)
                assertTrue("Page ${idx + 1} must extract accented OCR text '$expected', got: $extracted", extracted.contains(expected))
            }
        }
    }

    @Test
    fun `repair 5 per-document permission inspection accurately detects encrypted restrictions`() {
        val restrictedFile = tempFolder.newFile("restricted_perms.pdf")
        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle.LETTER))
            val perms = AccessPermission().apply {
                setCanPrint(false)
                setCanExtractContent(false)
                setCanModify(false)
                setCanModifyAnnotations(false)
                setCanFillInForm(false)
                setCanAssembleDocument(false)
            }
            val policy = StandardProtectionPolicy("owner123", "user123", perms).apply {
                encryptionKeyLength = 128
            }
            doc.protect(policy)
            doc.save(restrictedFile)
        }

        val restrictedUri = exposeAsProviderUri(restrictedFile, "restricted_perms.pdf")
        val info = PdfCapabilityDetector.inspectDocumentPermissions(
            context = context,
            uri = restrictedUri,
            password = "user123"
        )
        assertTrue(info.isEncrypted)
        assertFalse(info.canPrint)
        assertFalse(info.canExtractContent)
        assertFalse(info.canModify)
        assertFalse(info.canModifyAnnotations)
        assertFalse(info.canFillForm)
        assertTrue("Summary must describe restrictions", info.restrictionSummary().orEmpty().contains("Printing"))
    }

    @Test
    fun `outlines, internal links, progress search, 1001-page PDF, spaces, file actions, suggestions, and image viewer work offline`() = runBlocking {
        // 1. Nested Outline & Internal GoTo Link PDF
        val navPdf = tempFolder.newFile("nav_links_outline.pdf")
        PDDocument().use { doc ->
            val p1 = PDPage(PDRectangle.LETTER)
            val p2 = PDPage(PDRectangle.LETTER)
            val p3 = PDPage(PDRectangle.LETTER)
            doc.addPage(p1); doc.addPage(p2); doc.addPage(p3)

            listOf(p1 to "Page One Intro", p2 to "Page Two Target", p3 to "Page Three Appendix").forEach { (p, txt) ->
                PDPageContentStream(doc, p).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 12f)
                    cs.newLineAtOffset(50f, 700f)
                    cs.showText(txt)
                    cs.endText()
                }
            }

            // Internal GoTo Link on Page 1 -> Page 3 (index 2)
            val link = PDAnnotationLink().apply {
                rectangle = PDRectangle(50f, 650f, 180f, 24f)
                contents = "Jump to Appendix"
                action = PDActionGoTo().apply {
                    destination = PDPageFitDestination().apply { page = p3 }
                }
            }
            p1.annotations.add(link)

            // Nested Outline
            val outline = PDDocumentOutline()
            doc.documentCatalog.documentOutline = outline
            val ch1 = PDOutlineItem().apply {
                title = "Chapter 1"
                destination = PDPageFitDestination().apply { page = p1 }
            }
            val sec11 = PDOutlineItem().apply {
                title = "Section 1.1"
                destination = PDPageFitDestination().apply { page = p2 }
            }
            ch1.addLast(sec11)
            outline.addLast(ch1)
            doc.save(navPdf)
        }
        val navUri = exposeAsProviderUri(navPdf, "nav_links_outline.pdf")

        val extractedOutline = textExtractor.extractOutline(navUri)
        assertEquals(2, extractedOutline.size)
        assertEquals("Chapter 1", extractedOutline[0].title)
        assertEquals(0, extractedOutline[0].level)
        assertEquals("Section 1.1", extractedOutline[1].title)
        assertEquals(1, extractedOutline[1].level)
        assertEquals(1, extractedOutline[1].pageIndex)

        val page0Links = textExtractor.extractPageInternalLinks(navUri, 0)
        assertEquals(1, page0Links.size)
        assertEquals(2, page0Links.first().destinationPageIndex)

        val progressFinal = textExtractor.searchDocumentWithProgress(navUri, "Target").last()
        assertEquals(3, progressFinal.totalPages)
        assertEquals(1, progressFinal.matches.size)
        assertEquals(1, progressFinal.matches.first().pageIndex)

        // 2. 1001-page PDF structural sanity
        val largePdf = tempFolder.newFile("large_1001_pages.pdf")
        PDDocument().use { doc ->
            repeat(1001) { doc.addPage(PDPage(PDRectangle.LETTER)) }
            doc.save(largePdf)
        }
        PDDocument.load(largePdf).use { doc ->
            assertEquals(1001, doc.numberOfPages)
        }

        // 3. Star/Unstar preserves original PDF SHA-256 hash; LocalSpaces CRUD & reordering; opt-in suggestions filter
        val ds = PreferenceDataStoreFactory.create(scope = dataStoreScope) {
            tempFolder.newFile("repos_${UUID.randomUUID()}.preferences_pb")
        }
        val recentsRepo = RecentDocumentsRepository(ds)
        val spacesRepo = LocalSpacesRepository(ds)
        val prefsRepo = UserPreferencesRepository(ds)

        val sampleFile = SamplePdfProvider.getOrCreateSampleFile(context.cacheDir)
        val sampleUri = SamplePdfProvider.getOrCreateSampleUri(context)
        val hashBeforeStar = PdfSaveManager.computeSha256(sampleFile)
        recentsRepo.recordOpen(
            uriString = sampleUri.toString(),
            displayName = "Paperleaf_Sample_Guide.pdf",
            sizeBytes = sampleFile.length(),
            pageCount = 5,
            hasPersistedGrant = true
        )
        recentsRepo.toggleStar(sampleUri.toString())
        assertTrue(recentsRepo.starred.first().any { it.uriString == sampleUri.toString() && it.isStarred })
        assertEquals(hashBeforeStar, PdfSaveManager.computeSha256(sampleFile))

        val space = spacesRepo.createSpace("Research Papers", "Offline reading list")
        spacesRepo.addMember(space.id, "content://doc/a.pdf", "Alpha.pdf")
        spacesRepo.addMember(space.id, "content://doc/b.pdf", "Beta.pdf")
        spacesRepo.moveMember(space.id, 1, 0)
        val loadedSpace = spacesRepo.spaces.first().single { it.id == space.id }
        assertEquals(listOf("Beta.pdf", "Alpha.pdf"), loadedSpace.members.map { it.displayName })
        spacesRepo.deleteSpace(space.id)
        assertTrue(spacesRepo.spaces.first().isEmpty())

        // Opt-in form suggestions block secrets/cards/SSNs & allow clearing
        prefsRepo.setFormSuggestionsEnabled(true)
        prefsRepo.recordFormSuggestionIfAllowed("full_name", "Elena Vance")
        prefsRepo.recordFormSuggestionIfAllowed("password", "MySecretPass123")
        prefsRepo.recordFormSuggestionIfAllowed("card_field", "4111-2222-3333-4444")
        prefsRepo.recordFormSuggestionIfAllowed("ssn", "123-45-6789")
        val suggestions = prefsRepo.preferences.first().formSuggestionHistory
        assertTrue(suggestions.contains("Elena Vance"))
        assertFalse(suggestions.any { it.contains("Secret") || it.contains("4111") || it.contains("123-45") })
        prefsRepo.clearFormSuggestions()
        assertTrue(prefsRepo.preferences.first().formSuggestionHistory.isEmpty())

        // 4. LocalFileActions rename validation, collision guard, and permanent delete
        val fileActions = LocalFileActions(context)
        val localDir = tempFolder.newFolder("local_docs")
        val docA = File(localDir, "Alpha.pdf").apply { writeBytes(sampleFile.readBytes()) }
        val docB = File(localDir, "Beta.pdf").apply { writeBytes(sampleFile.readBytes()) }

        assertTrue(fileActions.renameDocument(Uri.fromFile(docA), "../escape.pdf") is LocalFileMutationResult.Failure)
        assertTrue(fileActions.renameDocument(Uri.fromFile(docA), "Beta.pdf") is LocalFileMutationResult.Failure)
        val renamed = fileActions.renameDocument(Uri.fromFile(docA), "Gamma")
        assertTrue(renamed is LocalFileMutationResult.Renamed)
        val gammaFile = File(localDir, "Gamma.pdf")
        assertTrue(gammaFile.exists())
        assertTrue(fileActions.deleteDocument(Uri.fromFile(gammaFile)) is LocalFileMutationResult.Deleted)
        assertFalse(gammaFile.exists())
        assertTrue(docB.exists())

        // 5. Standalone Image Viewer bounded decoding + corrupt image recovery
        val validPng = tempFolder.newFile("valid.png")
        val srcImg = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.CYAN) }
        FileOutputStream(validPng).use { srcImg.compress(Bitmap.CompressFormat.PNG, 100, it) }
        srcImg.recycle()
        val decodedOk = decodeBoundedImage(context, Uri.fromFile(validPng), maxDimPx = 512)
        assertNotNull("Valid PNG must decode cleanly", decodedOk)
        assertEquals(64, decodedOk!!.width)

        val corruptPng = tempFolder.newFile("corrupt.png").apply { writeText("not-an-image") }
        val decodedBad = decodeBoundedImage(context, Uri.fromFile(corruptPng), maxDimPx = 512)
        assertTrue("Corrupt image must return null safely without crashing", decodedBad == null)
    }
}
