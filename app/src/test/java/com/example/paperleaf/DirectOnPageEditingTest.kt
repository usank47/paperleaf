package com.example.paperleaf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.paperleaf.data.BookmarksRepository
import com.example.paperleaf.data.RecentDocumentsRepository
import com.example.paperleaf.data.UserPreferencesRepository
import com.example.paperleaf.pdf.AnnotationTool
import com.example.paperleaf.pdf.DefaultPdfOutputValidator
import com.example.paperleaf.pdf.DraftSessionManager
import com.example.paperleaf.pdf.FreeTextAlign
import com.example.paperleaf.pdf.FreeTextFontFamily
import com.example.paperleaf.pdf.FreeTextStyle
import com.example.paperleaf.pdf.NormRect
import com.example.paperleaf.pdf.NormalizedPoint
import com.example.paperleaf.pdf.PdfAnnotationKind
import com.example.paperleaf.pdf.PdfBackend
import com.example.paperleaf.pdf.PdfBoxDirectObjectWriter
import com.example.paperleaf.pdf.PdfBoxPageGeometry
import com.example.paperleaf.pdf.PdfCapabilityDetector
import com.example.paperleaf.pdf.PdfDocumentInfo
import com.example.paperleaf.pdf.PdfDocumentSession
import com.example.paperleaf.pdf.PdfEngine
import com.example.paperleaf.pdf.PdfPageSize
import com.example.paperleaf.pdf.PdfRenderCache
import com.example.paperleaf.pdf.PdfSaveManager
import com.example.paperleaf.pdf.PdfSearchMatch
import com.example.paperleaf.pdf.ShapeKind
import com.example.paperleaf.pdf.TextMarkupKind
import com.example.paperleaf.security.TemporaryFileManager
import com.example.paperleaf.security.UriPermissionGuard
import com.example.paperleaf.viewmodel.SaveOperationState
import com.example.paperleaf.viewmodel.ViewerLoadState
import com.example.paperleaf.viewmodel.ViewerUiState
import com.example.paperleaf.viewmodel.ViewerVM
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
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
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DirectOnPageEditingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val mainDispatcher = UnconfinedTestDispatcher()
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var context: Context

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
    }

    @After
    fun tearDown() {
        dataStoreScope.cancel()
        Dispatchers.resetMain()
    }

    private fun createRichInteractivePdf(file: File) {
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.LETTER)
            doc.addPage(page)

            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 14f)
                cs.newLineAtOffset(72f, 700f)
                cs.showText("Paperleaf Acrobat Direct Editing Test")
                cs.endText()

                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 12f)
                cs.newLineAtOffset(72f, 660f)
                cs.showText("Editable target paragraph line")
                cs.endText()
            }

            val acroForm = PDAcroForm(doc)
            doc.documentCatalog.acroForm = acroForm

            val textField = PDTextField(acroForm).apply {
                partialName = "ApplicantName"
                defaultAppearance = "/Helv 12 Tf 0 g"
            }
            val textWidget = textField.widgets.firstOrNull() ?: PDAnnotationWidget().also { textField.widgets = listOf(it) }
            textWidget.rectangle = PDRectangle(72f, 520f, 220f, 28f)
            textWidget.page = page
            page.annotations.add(textWidget)
            acroForm.fields.add(textField)

            val checkBox = PDCheckBox(acroForm).apply {
                partialName = "AgreeTerms"
            }
            val checkWidget = checkBox.widgets.firstOrNull() ?: PDAnnotationWidget().also { checkBox.widgets = listOf(it) }
            checkWidget.rectangle = PDRectangle(72f, 470f, 22f, 22f)
            checkWidget.page = page
            page.annotations.add(checkWidget)
            acroForm.fields.add(checkBox)

            doc.save(file)
        }
    }

    private fun createSolidBitmap(color: Int, w: Int = 80, h: Int = 60): Bitmap {
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private suspend fun ViewerVM.awaitState(
        timeoutMs: Long = 10_000L,
        predicate: (ViewerUiState) -> Boolean
    ): ViewerUiState = withTimeout(timeoutMs) {
        uiState.first(predicate)
    }

    @Test
    fun `PdfBoxPageGeometry extracts words, editable text blocks, form widget rects, and resolves word-drag QuadPoints`() {
        val pdf = tempFolder.newFile("geometry_source.pdf")
        createRichInteractivePdf(pdf)

        val geo = PdfBoxPageGeometry.inspectPage(pdf, pageIndex = 0)
        assertTrue("Expected extracted words", geo.words.size >= 8)
        assertTrue("Expected extracted text blocks", geo.textBlocks.size >= 2)
        assertTrue("Standard14 Helvetica blocks must be marked directly editable", geo.textBlocks.any { it.isEditable })
        assertEquals("Expected 2 AcroForm widget rects on page 0", 2, geo.formWidgets.size)

        val firstWord = geo.words.first { it.text.contains("Paperleaf") }
        val thirdWord = geo.words.first { it.text.contains("Direct") }
        val selection = PdfBoxPageGeometry.resolveWordSelection(
            words = geo.words,
            start = NormalizedPoint(firstWord.rect.centerX, firstWord.rect.centerY),
            end = NormalizedPoint(thirdWord.rect.centerX, thirdWord.rect.centerY)
        )
        assertNotNull("Word selection must resolve across dragged words", selection)
        assertTrue("Selected text should span from Paperleaf to Direct", selection!!.selectedText.contains("Paperleaf"))
        assertTrue("Selected text should include Direct", selection.selectedText.contains("Direct"))
        assertEquals("Same-line words merge into 1 seamless 8-float quad", 8, selection.quadPointsPdf.size)

        // Multi-line selection across line 1 -> line 2 must yield 2 merged line quads (16 floats)
        val lineTwoWord = geo.words.first { it.text.contains("paragraph") }
        val multiLineSelection = PdfBoxPageGeometry.resolveWordSelection(
            words = geo.words,
            start = NormalizedPoint(firstWord.rect.centerX, firstWord.rect.centerY),
            end = NormalizedPoint(lineTwoWord.rect.centerX, lineTwoWord.rect.centerY)
        )
        assertNotNull("Multi-line selection must resolve", multiLineSelection)
        assertEquals("Two lines must produce 2 quads (16 floats)", 16, multiLineSelection!!.quadPointsPdf.size)
    }

    @Test
    fun `PdfBoxDirectObjectWriter creates Arrow, Rect, Circle, Styled FreeText, and moves or resizes all with valid AP streams`() {
        val src = tempFolder.newFile("shapes_src.pdf")
        createRichInteractivePdf(src)

        val f1 = tempFolder.newFile("step1_arrow.pdf")
        val arrowId = PdfBoxDirectObjectWriter.addShapeAnnotation(
            sourceFile = src,
            outputFile = f1,
            pageIndex = 0,
            shapeKind = ShapeKind.ARROW,
            startNorm = NormalizedPoint(0.15f, 0.30f),
            endNorm = NormalizedPoint(0.55f, 0.35f),
            colorRgb = Triple(0.8f, 0.1f, 0.1f),
            strokeWidthPt = 3f,
            opacity = 0.95f,
            author = "Alex"
        )

        val f2 = tempFolder.newFile("step2_rect.pdf")
        val rectId = PdfBoxDirectObjectWriter.addShapeAnnotation(
            sourceFile = f1,
            outputFile = f2,
            pageIndex = 0,
            shapeKind = ShapeKind.RECTANGLE,
            startNorm = NormalizedPoint(0.20f, 0.45f),
            endNorm = NormalizedPoint(0.50f, 0.58f),
            colorRgb = Triple(0.1f, 0.4f, 0.7f),
            strokeWidthPt = 2.5f
        )

        val f3 = tempFolder.newFile("step3_circle.pdf")
        val circleId = PdfBoxDirectObjectWriter.addShapeAnnotation(
            sourceFile = f2,
            outputFile = f3,
            pageIndex = 0,
            shapeKind = ShapeKind.CIRCLE,
            startNorm = NormalizedPoint(0.55f, 0.45f),
            endNorm = NormalizedPoint(0.80f, 0.60f),
            colorRgb = Triple(0.1f, 0.5f, 0.25f),
            strokeWidthPt = 2.5f
        )

        val f4 = tempFolder.newFile("step4_freetext.pdf")
        val ftId = PdfBoxDirectObjectWriter.addFreeTextAnnotation(
            sourceFile = f3,
            outputFile = f4,
            pageIndex = 0,
            normRect = NormRect(0.15f, 0.65f, 0.65f, 0.78f),
            text = "Approved for Offline Distribution",
            style = FreeTextStyle(
                fontFamily = FreeTextFontFamily.SERIF,
                bold = true,
                italic = true,
                fontSizePt = 16f,
                textColorRgb = Triple(0.11f, 0.36f, 0.25f),
                align = FreeTextAlign.CENTER,
                fillBackground = true
            ),
            author = "Alex"
        )

        val f5 = tempFolder.newFile("step5_moved.pdf")
        val targetRect = NormRect(0.30f, 0.72f, 0.85f, 0.88f)
        PdfBoxDirectObjectWriter.moveOrResizeAnnotation(
            sourceFile = f4,
            outputFile = f5,
            pageIndex = 0,
            annotationId = ftId,
            newNormRect = targetRect
        )

        val validation = DefaultPdfOutputValidator.validateDetailed(f5)
        assertTrue("Final PDF must pass strict Flate & structural validation: ${validation.failureReason}", validation.isValid)

        val inspected = PdfBoxPageGeometry.inspectPage(f5, 0)
        val kinds = inspected.annotations.map { it.item.kind }.toSet()
        assertTrue("Arrow must be inspected as ARROW", PdfAnnotationKind.ARROW in kinds)
        assertTrue("Rectangle must be inspected as SQUARE", PdfAnnotationKind.SQUARE in kinds)
        assertTrue("Circle must be inspected as CIRCLE", PdfAnnotationKind.CIRCLE in kinds)
        assertTrue("FreeText must be inspected as FREE_TEXT", PdfAnnotationKind.FREE_TEXT in kinds)

        val movedFt = inspected.annotations.first { it.item.id == ftId }
        assertTrue("Moved FreeText left should match target (~0.30)", kotlin.math.abs(movedFt.rect.left - targetRect.left) < 0.03f)
        assertTrue("Moved FreeText top should match target (~0.72)", kotlin.math.abs(movedFt.rect.top - targetRect.top) < 0.03f)

        PDDocument.load(f5).use { doc ->
            val annots = doc.getPage(0).annotations
            val arrowAnnot = annots.first { it.annotationName == arrowId }
            val le = arrowAnnot.cosObject.getDictionaryObject(COSName.LE) as? COSArray
            assertNotNull("Arrow must have /LE array", le)
            assertTrue("All 4 created annotations must have normal /AP /N streams", listOf(arrowId, rectId, circleId, ftId).all { id ->
                annots.first { it.annotationName == id }.appearance?.normalAppearance != null
            })
        }
    }

    @Test
    fun `Direct on-page Image Insert, CTM Move-Resize, Replace, and Delete preserve strict PDF validity`() {
        val src = tempFolder.newFile("img_src.pdf")
        createRichInteractivePdf(src)

        val bmpBlue = createSolidBitmap(Color.BLUE)
        val bmpGreen = createSolidBitmap(Color.GREEN)

        val f1 = tempFolder.newFile("img_inserted.pdf")
        PdfBoxDirectObjectWriter.addImageToPageFile(
            sourceFile = src,
            outputFile = f1,
            pageIndex = 0,
            bitmap = bmpBlue,
            targetNormRect = NormRect(0.15f, 0.25f, 0.45f, 0.45f)
        )

        val geo1 = PdfBoxPageGeometry.inspectPage(f1, 0)
        assertEquals("Inserted image must be detected via CTM tracking", 1, geo1.images.size)
        val imgBox = geo1.images.first()
        assertTrue("Inserted image left ~ 0.15", kotlin.math.abs(imgBox.rect.left - 0.15f) < 0.03f)

        val f2 = tempFolder.newFile("img_transformed.pdf")
        val movedRect = NormRect(0.45f, 0.50f, 0.85f, 0.78f)
        PdfBoxDirectObjectWriter.transformEmbeddedImageInFile(
            sourceFile = f1,
            outputFile = f2,
            pageIndex = 0,
            imageResourceName = imgBox.resourceName,
            occurrenceIndex = imgBox.occurrenceIndex,
            targetNormRect = movedRect
        )

        val geo2 = PdfBoxPageGeometry.inspectPage(f2, 0)
        assertEquals(1, geo2.images.size)
        assertTrue("Transformed image left ~ 0.45", kotlin.math.abs(geo2.images.first().rect.left - 0.45f) < 0.03f)
        assertTrue("Transformed image width ~ 0.40", kotlin.math.abs(geo2.images.first().rect.width - 0.40f) < 0.03f)

        val f3 = tempFolder.newFile("img_replaced.pdf")
        PdfBoxDirectObjectWriter.replaceEmbeddedImageInFile(
            sourceFile = f2,
            outputFile = f3,
            pageIndex = 0,
            imageResourceName = imgBox.resourceName,
            replacementBitmap = bmpGreen
        )

        val f4 = tempFolder.newFile("img_deleted.pdf")
        PdfBoxDirectObjectWriter.deleteEmbeddedImageInFile(
            sourceFile = f3,
            outputFile = f4,
            pageIndex = 0,
            imageResourceName = imgBox.resourceName,
            occurrenceIndex = 0
        )

        assertTrue(DefaultPdfOutputValidator.validateDetailed(f2).isValid)
        assertTrue(DefaultPdfOutputValidator.validateDetailed(f3).isValid)
        assertTrue(DefaultPdfOutputValidator.validateDetailed(f4).isValid)
        assertEquals("Deleted image must no longer appear on page", 0, PdfBoxPageGeometry.inspectPage(f4, 0).images.size)

        bmpBlue.recycle()
        bmpGreen.recycle()
    }

    @Test
    fun `ViewerVM direct on-page editing flow supports word-quad highlight, shape, FreeText, inline text edit, Undo-Redo, and Save Copy`() = runBlocking {
        val src = tempFolder.newFile("vm_direct_src.pdf")
        createRichInteractivePdf(src)
        val originalHash = sha256(src)
        val dest = tempFolder.newFile("vm_direct_saved.pdf")

        val dsFile = tempFolder.newFile("direct_store_${UUID.randomUUID()}.preferences_pb")
        val ds = PreferenceDataStoreFactory.create(scope = dataStoreScope) { dsFile }
        val tempFiles = TemporaryFileManager(tempFolder.newFolder("direct_tmp"))
        val draftMgr = DraftSessionManager(context, tempFiles, DefaultPdfOutputValidator)
        val saveMgr = PdfSaveManager(
            tempFileManager = tempFiles,
            openDestination = { uri -> FileOutputStream(File(uri.path!!)) },
            openSourceStream = { uri ->
                if (uri.scheme == "file") File(uri.path!!).inputStream()
                else context.contentResolver.openInputStream(uri)
            },
            validator = DefaultPdfOutputValidator
        )

        val fakeEngine = object : PdfEngine {
            override val backend: PdfBackend = PdfBackend.NATIVE_RENDERER
            override suspend fun open(uri: Uri, password: String?): PdfDocumentSession {
                return object : PdfDocumentSession {
                    override val sessionId: String = "direct_${System.nanoTime()}"
                    override val info = PdfDocumentInfo(
                        pageCount = 1,
                        isPasswordProtected = false,
                        hasForms = true,
                        backend = PdfBackend.NATIVE_RENDERER
                    )
                    override val pageCount: Int = 1
                    override suspend fun getPageSize(pageIndex: Int) = PdfPageSize(pageIndex, 612, 792)
                    override suspend fun renderPage(pageIndex: Int, targetWidth: Int): Bitmap =
                        Bitmap.createBitmap(100, 130, Bitmap.Config.ARGB_8888)
                    override fun search(query: String): Flow<List<PdfSearchMatch>> = flowOf(emptyList())
                    override suspend fun close() = Unit
                }
            }
        }

        val vm = ViewerVM(
            pdfEngine = fakeEngine,
            renderCache = PdfRenderCache(maxBytes = 2 * 1024 * 1024),
            saveManager = saveMgr,
            permissionGuard = UriPermissionGuard(context),
            recentsRepository = RecentDocumentsRepository(ds),
            bookmarksRepository = BookmarksRepository(ds),
            preferencesRepository = UserPreferencesRepository(ds),
            capabilitiesProvider = { PdfCapabilityDetector.detectFor(Build.VERSION_CODES.S, 13) },
            draftSessionManager = draftMgr,
            appContext = context
        )

        vm.openDocument(Uri.fromFile(src).toString())
        val loaded = vm.awaitState { it.loadState is ViewerLoadState.Loaded }
        assertEquals(1, loaded.pageCount)

        // Enter Edit Mode -> loads live pageGeometry and preserves PEN default
        vm.setEditMode(true)
        val editReady = vm.awaitState { it.isEditMode && it.pageGeometry.words.isNotEmpty() }
        assertEquals(AnnotationTool.PEN, editReady.editHistory.activeTool)

        // 1. Direct word-drag highlight
        val w1 = editReady.pageGeometry.words.first()
        vm.addTextMarkupWithQuads(TextMarkupKind.HIGHLIGHT, w1.quadPointsPdf, Triple(1f, 0.9f, 0.2f), 0.38f, "Key phrase")
        val afterHighlight = vm.awaitState { it.draftVersion >= 1 && !it.isMutatingDocument }
        assertTrue(afterHighlight.editHistory.hasUnsavedChanges)
        assertEquals(1, afterHighlight.pageGeometry.annotations.size)

        // 2. Direct vector arrow + styled FreeText + inline stream text edit
        vm.addShapeAnnotation(ShapeKind.ARROW, NormalizedPoint(0.2f, 0.3f), NormalizedPoint(0.6f, 0.35f), Triple(0.8f, 0.1f, 0.1f))
        val afterArrow = vm.awaitState { it.draftVersion >= 2 && !it.isMutatingDocument }
        assertEquals(2, afterArrow.pageGeometry.annotations.size)

        vm.addFreeTextAnnotation(NormRect(0.2f, 0.7f, 0.7f, 0.82f), "Direct Acrobat Box", FreeTextStyle(bold = true))
        val afterFreeText = vm.awaitState { it.draftVersion >= 3 && !it.isMutatingDocument }
        assertEquals(3, afterFreeText.pageGeometry.annotations.size)

        vm.replaceTextOnPage("Editable target paragraph line", "Rewritten inline paragraph line")
        val afterTextEdit = vm.awaitState { it.draftVersion >= 4 && !it.isMutatingDocument }
        assertEquals(3, afterTextEdit.pageGeometry.annotations.size)

        // 3. Real file-backed Undo & Redo
        assertTrue(vm.undoEdit())
        vm.awaitState { it.draftVersion >= 5 && !it.isMutatingDocument }
        assertTrue(vm.redoEdit())
        vm.awaitState { it.draftVersion >= 6 && !it.isMutatingDocument }

        // 4. Save Copy -> verify saved PDF content & untouched original source
        vm.saveCopyToDestination(Uri.fromFile(dest))
        val saved = vm.awaitState { it.saveState is SaveOperationState.Success || it.saveState is SaveOperationState.Failure }
        assertTrue("Save must succeed: ${saved.saveState}", saved.saveState is SaveOperationState.Success)
        assertFalse("Dirty state clears after verified save", saved.editHistory.hasUnsavedChanges)
        assertEquals("Original PDF must remain untouched", originalHash, sha256(src))

        val savedText = PDDocument.load(dest).use { PDFTextStripper().getText(it) }
        assertTrue("Saved PDF must contain rewritten inline text", savedText.contains("Rewritten inline paragraph line"))
        assertEquals("Saved PDF must preserve all 3 annotations", 3, PdfBoxPageGeometry.inspectPage(dest, 0).annotations.size)
    }
}
