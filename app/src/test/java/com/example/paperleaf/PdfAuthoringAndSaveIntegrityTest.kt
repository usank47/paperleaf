package com.example.paperleaf

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.paperleaf.data.BookmarksRepository
import com.example.paperleaf.data.RecentDocumentsRepository
import com.example.paperleaf.data.SamplePdfProvider
import com.example.paperleaf.data.UserPreferencesRepository
import com.example.paperleaf.pdf.DefaultPdfOutputValidator
import com.example.paperleaf.pdf.DraftSessionManager
import com.example.paperleaf.pdf.NormalizedPoint
import com.example.paperleaf.pdf.PdfAnnotationKind
import com.example.paperleaf.pdf.PdfBackend
import com.example.paperleaf.pdf.PdfBoxAnnotationWriter
import com.example.paperleaf.pdf.PdfBoxFormEngine
import com.example.paperleaf.pdf.PdfCapabilityDetector
import com.example.paperleaf.pdf.PdfDocumentInfo
import com.example.paperleaf.pdf.PdfDocumentSession
import com.example.paperleaf.pdf.PdfEngine
import com.example.paperleaf.pdf.PdfFormFieldKind
import com.example.paperleaf.pdf.PdfPageSize
import com.example.paperleaf.pdf.PdfRenderCache
import com.example.paperleaf.pdf.PdfSaveManager
import com.example.paperleaf.pdf.PdfSaveResult
import com.example.paperleaf.pdf.ReadOnlyFormFieldException
import com.example.paperleaf.pdf.TextMarkupKind
import com.example.paperleaf.security.TemporaryFileManager
import com.example.paperleaf.security.UriPermissionGuard
import com.example.paperleaf.viewmodel.SaveOperationState
import com.example.paperleaf.viewmodel.ViewerLoadState
import com.example.paperleaf.viewmodel.ViewerVM
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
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
import java.io.IOException
import java.io.OutputStream
import java.util.UUID

/**
 * Verification suite for Repair Priorities 1 & 2, ISO 32000-1 PDF Annotations (`CAN-ANNOT-*`,
 * `CAN-COMMENT-*`), and Interactive AcroForms (`CAN-FORM-001..003`, `CAN-FORM-006`,
 * `CAN-FORM-010`, `CAN-FORM-013`).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfAuthoringAndSaveIntegrityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val mainDispatcher = UnconfinedTestDispatcher()
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var context: Context
    private lateinit var tempFileManager: TemporaryFileManager
    private lateinit var sampleFile: File
    private lateinit var sampleUri: Uri

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        runCatching {
            val field = FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
        tempFileManager = TemporaryFileManager(tempFolder.newFolder("authoring_tmp"))
        runBlocking {
            sampleFile = SamplePdfProvider.getOrCreateSampleFile(context.cacheDir)
            sampleUri = SamplePdfProvider.getOrCreateSampleUri(context)
        }
    }

    @After
    fun tearDown() {
        dataStoreScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `repair 2 strict validator rejects truncated files and corrupt Flate streams while passing clean PDFs`() {
        val validReport = DefaultPdfOutputValidator.validateDetailed(sampleFile)
        assertTrue("Sample PDF must pass strict validator: ${validReport.failureReason}", validReport.isValid)
        assertEquals(5, validReport.pageCount)

        // Truncated PDF fails
        val truncated = tempFolder.newFile("truncated.pdf").apply {
            writeBytes(sampleFile.readBytes().copyOf(sampleFile.length().toInt() / 2))
        }
        val truncReport = DefaultPdfOutputValidator.validateDetailed(truncated)
        assertFalse("Truncated PDF must fail validation", truncReport.isValid)

        // PDF with intentionally corrupted Flate stream must fail strict Inflater check
        val corruptFlate = tempFolder.newFile("corrupt_flate.pdf")
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.LETTER)
            doc.addPage(page)
            val badStream = COSStream()
            badStream.setItem(COSName.FILTER, COSName.FLATE_DECODE)
            badStream.createRawOutputStream().use { out ->
                // Garbage non-zlib bytes inside a /FlateDecode stream
                out.write(byteArrayOf(0x78, 0x01, 0x7F, 0x11, 0x22, 0x33, 0x44))
            }
            page.cosObject.setItem(COSName.CONTENTS, badStream)
            doc.save(corruptFlate)
        }
        val flateReport = DefaultPdfOutputValidator.validateDetailed(corruptFlate)
        assertFalse("Corrupt Flate stream must fail strict Inflater decompression", flateReport.isValid)
        assertTrue(
            "Failure reason should identify Flate error: ${flateReport.failureReason}",
            flateReport.failureReason.orEmpty().contains("Flate", ignoreCase = true)
        )
    }

    @Test
    fun `repair 2 PdfSaveManager performs SHA-256 destination readback verification and flags partial writes honestly`() = runBlocking {
        val destMap = mutableMapOf<Uri, File>()
        val destFile = tempFolder.newFile("verified_copy.pdf")
        val destUri = Uri.parse("content://paperleaf.verify/verified_copy.pdf")
        destMap[destUri] = destFile

        val sourceHashBefore = PdfSaveManager.computeSha256(sampleFile)

        val saveManager = PdfSaveManager(
            tempFileManager = tempFileManager,
            openDestination = { uri -> FileOutputStream(destMap.getValue(uri)) },
            openSourceStream = { uri -> destMap[uri]?.let { FileInputStream(it) } },
            validator = DefaultPdfOutputValidator,
            verifyDestinationReadback = true
        )

        val result = saveManager.saveCopyFromFile(sampleFile, destUri)
        assertTrue("Expected verified success, got $result", result is PdfSaveResult.Success)
        val success = result as PdfSaveResult.Success
        assertTrue("Readback must be explicitly verified", success.destinationReadbackVerified)
        assertEquals(sampleFile.length(), success.bytesWritten)
        assertEquals(sourceHashBefore, PdfSaveManager.computeSha256(destFile))
        assertEquals(sourceHashBefore, PdfSaveManager.computeSha256(sampleFile))

        // Simulate a buggy provider that drops bytes during destination write -> readback MUST catch it!
        val truncatedDestFile = tempFolder.newFile("truncated_dest.pdf")
        val truncatedUri = Uri.parse("content://paperleaf.verify/truncated_dest.pdf")
        destMap[truncatedUri] = truncatedDestFile
        val corruptProviderSaveManager = PdfSaveManager(
            tempFileManager = tempFileManager,
            openDestination = { uri ->
                val target = destMap.getValue(uri)
                object : OutputStream() {
                    private var written = 0
                    private val real = FileOutputStream(target)
                    override fun write(b: Int) {
                        if (written < 128) {
                            real.write(b)
                            written++
                        }
                    }
                    override fun write(b: ByteArray, off: Int, len: Int) {
                        val allow = (128 - written).coerceAtLeast(0).coerceAtMost(len)
                        if (allow > 0) {
                            real.write(b, off, allow)
                            written += allow
                        }
                    }
                    override fun close() = real.close()
                }
            },
            openSourceStream = { uri -> destMap[uri]?.let { FileInputStream(it) } },
            validator = DefaultPdfOutputValidator,
            verifyDestinationReadback = true
        )

        val failedRes = corruptProviderSaveManager.saveCopyFromFile(sampleFile, truncatedUri)
        assertTrue("Truncated destination must fail readback check", failedRes is PdfSaveResult.Failure)
        assertTrue(
            "Failure must honestly report incompleteDestinationPossible",
            (failedRes as PdfSaveResult.Failure).incompleteDestinationPossible
        )
        assertEquals("Original source must remain untouched", sourceHashBefore, PdfSaveManager.computeSha256(sampleFile))
        assertEquals("Temp staging files cleaned up", 0L, tempFileManager.currentTempBytes())
    }

    @Test
    fun `repair 1 DraftSessionManager and ViewerVM preserve edits across mode toggles, picker cancel, save failure, and real undo redo`() = runBlocking {
        val originalHash = PdfSaveManager.computeSha256(sampleFile)
        val ds = PreferenceDataStoreFactory.create(scope = dataStoreScope) {
            tempFolder.newFile("draft_vm_${UUID.randomUUID()}.preferences_pb")
        }
        val draftManager = DraftSessionManager(context, tempFileManager, DefaultPdfOutputValidator)
        val destFile = tempFolder.newFile("saved_from_draft.pdf")
        val destUri = Uri.parse("content://paperleaf.draft/saved_from_draft.pdf")
        var failDestination = true

        val saveManager = PdfSaveManager(
            tempFileManager = tempFileManager,
            openDestination = {
                if (failDestination) throw IOException("Simulated destination error")
                FileOutputStream(destFile)
            },
            openSourceStream = { uri ->
                if (uri == destUri) FileInputStream(destFile) else context.contentResolver.openInputStream(uri)
            },
            validator = DefaultPdfOutputValidator
        )

        val vm = ViewerVM(
            pdfEngine = StubDraftEngine(pageCount = 5),
            renderCache = PdfRenderCache(maxBytes = 1024 * 1024),
            saveManager = saveManager,
            permissionGuard = UriPermissionGuard(context),
            recentsRepository = RecentDocumentsRepository(ds),
            bookmarksRepository = BookmarksRepository(ds),
            preferencesRepository = UserPreferencesRepository(ds),
            capabilitiesProvider = { PdfCapabilityDetector.detectFor(34, 13) },
            draftSessionManager = draftManager,
            appContext = context
        )

        vm.openDocument(sampleUri.toString())
        withTimeout(5_000L) {
            vm.uiState.first { it.loadState is ViewerLoadState.Loaded }
        }

        // 1. Add real Sticky Note + real Ink stroke via ViewerVM
        vm.addStickyNote(xFraction = 0.25f, yFractionFromTop = 0.25f, contents = "Draft note 1")
        withTimeout(5_000L) {
            vm.uiState.first { it.currentPageAnnotations.size == 1 && it.editHistory.hasUnsavedChanges }
        }
        vm.addInkStroke(
            strokes = listOf(listOf(NormalizedPoint(0.1f, 0.2f), NormalizedPoint(0.4f, 0.35f))),
            colorRgb = Triple(0.18f, 0.42f, 0.31f),
            strokeWidthPt = 3f,
            opacity = 0.9f,
            snapToShape = false
        )
        withTimeout(5_000L) {
            vm.uiState.first { it.currentPageAnnotations.size == 2 }
        }

        // 2. Toggle Edit -> Read -> Edit: draft MUST survive!
        vm.setEditMode(true)
        vm.setEditMode(false)
        assertTrue("Dirty state must survive exiting Edit Mode", vm.uiState.value.editHistory.hasUnsavedChanges)
        assertEquals(2, vm.uiState.value.currentPageAnnotations.size)

        // 3. Cancel SAF save picker: draft MUST survive!
        vm.onSavePickerCancelled()
        assertTrue("Dirty state must survive SAF picker cancel", vm.uiState.value.editHistory.hasUnsavedChanges)
        assertEquals(2, vm.uiState.value.currentPageAnnotations.size)

        // 4. Real Undo removes the Ink stroke, leaving Sticky Note; Redo brings Ink back!
        assertTrue(vm.undoEdit())
        withTimeout(5_000L) {
            vm.uiState.first { it.currentPageAnnotations.size == 1 && it.editHistory.canRedo }
        }
        assertTrue(vm.redoEdit())
        withTimeout(5_000L) {
            vm.uiState.first { it.currentPageAnnotations.size == 2 && !it.editHistory.canRedo }
        }

        // 5. Failed Save As Copy keeps draft dirty & original untouched
        vm.saveCopyToDestination(destUri)
        withTimeout(5_000L) {
            vm.uiState.first { it.saveState is SaveOperationState.Failure }
        }
        assertTrue("Draft must remain dirty after failed save", vm.uiState.value.editHistory.hasUnsavedChanges)
        assertEquals(originalHash, PdfSaveManager.computeSha256(sampleFile))

        // 6. Successful Save As Copy writes verified PDF with both annotations & clears dirty state
        failDestination = false
        vm.saveCopyToDestination(destUri)
        withTimeout(5_000L) {
            vm.uiState.first { it.saveState is SaveOperationState.Success }
        }
        assertFalse("Dirty state clears after verified save", vm.uiState.value.editHistory.hasUnsavedChanges)

        // Independently inspect saved destination PDF and confirm every annotation has a valid /AP /N stream
        val savedValidation = DefaultPdfOutputValidator.validateDetailed(destFile)
        assertTrue("Saved PDF must pass strict validation: ${savedValidation.failureReason}", savedValidation.isValid)
        PDDocument.load(destFile).use { doc ->
            val annots = doc.getPage(0).annotations
            assertEquals(2, annots.size)
            annots.forEach { annot ->
                val apStream = annot.normalAppearanceStream
                assertNotNull("Annotation ${annot.subtype} must include /AP /N stream", apStream)
                assertTrue("Annotation /AP /N stream must be non-empty", apStream!!.contents.use { it.readBytes().isNotEmpty() })
            }
        }
        val savedAnnots = PdfBoxAnnotationWriter.inspectAnnotations(destFile, pageIndex = 0)
        assertEquals(2, savedAnnots.size)
        assertTrue(savedAnnots.any { it.kind == PdfAnnotationKind.STICKY_NOTE && it.contents == "Draft note 1" })
        assertTrue(savedAnnots.any { it.kind == PdfAnnotationKind.INK })
        assertEquals("Original sample PDF hash must remain byte-for-byte identical", originalHash, PdfSaveManager.computeSha256(sampleFile))
    }

    @Test
    fun `ISO 32000-1 annotations ink move resize restyle snap-to-shape markup notes and independent note clear`() {
        val work0 = tempFolder.newFile("annot_0.pdf").apply { writeBytes(sampleFile.readBytes()) }
        val work1 = tempFolder.newFile("annot_1.pdf")
        val work2 = tempFolder.newFile("annot_2.pdf")
        val work3 = tempFolder.newFile("annot_3.pdf")
        val work4 = tempFolder.newFile("annot_4.pdf")
        val work5 = tempFolder.newFile("annot_5.pdf")
        val work6 = tempFolder.newFile("annot_6.pdf")
        val work7 = tempFolder.newFile("annot_7.pdf")
        val work8 = tempFolder.newFile("annot_8.pdf")

        // 1. Add Ink annotation with color, stroke width, opacity, author
        val inkId = PdfBoxAnnotationWriter.addInkAnnotation(
            sourceFile = work0,
            outputFile = work1,
            pageIndex = 0,
            strokesNormalized = listOf(
                listOf(NormalizedPoint(0.15f, 0.20f), NormalizedPoint(0.28f, 0.30f), NormalizedPoint(0.40f, 0.22f))
            ),
            colorRgb = Triple(0.1f, 0.2f, 0.9f),
            strokeWidthPt = 3.0f,
            opacity = 0.75f,
            author = "Alex Reviewer"
        )
        val afterInk = PdfBoxAnnotationWriter.inspectAnnotations(work1, 0).single { it.id == inkId }
        assertEquals(PdfAnnotationKind.INK, afterInk.kind)
        assertEquals("Alex Reviewer", afterInk.author)
        assertEquals(0.75f, afterInk.opacity, 0.02f)
        assertEquals(3.0f, afterInk.strokeWidthPt, 0.05f)

        // 2. Move, scale & restyle existing Ink annotation
        PdfBoxAnnotationWriter.updateInkAnnotation(
            sourceFile = work1,
            outputFile = work2,
            pageIndex = 0,
            annotationId = inkId,
            deltaXPt = 25f,
            deltaYPt = -15f,
            scaleFactor = 1.25f,
            newColorRgb = Triple(0.85f, 0.15f, 0.15f),
            newStrokeWidthPt = 5.0f,
            newOpacity = 0.6f
        )
        val movedInk = PdfBoxAnnotationWriter.inspectAnnotations(work2, 0).single { it.id == inkId }
        assertTrue("Ink bounding box width must grow when scaled 1.25x", (movedInk.rectRight - movedInk.rectLeft) > (afterInk.rectRight - afterInk.rectLeft))
        assertEquals(0.85f, movedInk.colorRgb.first, 0.02f)
        assertEquals(5.0f, movedInk.strokeWidthPt, 0.05f)

        // 3. Snap-to-Shape straight line -> /Subtype /Line
        val lineId = PdfBoxAnnotationWriter.addInkAnnotation(
            sourceFile = work2,
            outputFile = work3,
            pageIndex = 0,
            strokesNormalized = listOf(
                listOf(NormalizedPoint(0.10f, 0.50f), NormalizedPoint(0.30f, 0.502f), NormalizedPoint(0.55f, 0.50f))
            ),
            colorRgb = Triple(0.2f, 0.5f, 0.3f),
            strokeWidthPt = 2.5f,
            snapToShape = true
        )
        val snappedLine = PdfBoxAnnotationWriter.inspectAnnotations(work3, 0).single { it.id == lineId }
        assertEquals("Straight gesture with snapToShape must write /Subtype /Line", PdfAnnotationKind.LINE, snappedLine.kind)

        // 4. Find real glyph QuadPoints for "Paperleaf" and write Highlight + Underline + StrikeOut
        val quads = PdfBoxAnnotationWriter.findTextQuadPoints(work3, pageIndex = 0, queryText = "Paperleaf")
        assertNotNull("Must locate real QuadPoints for 'Paperleaf' on page 1", quads)
        val hlId = PdfBoxAnnotationWriter.addTextMarkupAnnotation(
            sourceFile = work3,
            outputFile = work4,
            pageIndex = 0,
            kind = TextMarkupKind.HIGHLIGHT,
            quadPointsPdf = quads!!,
            colorRgb = Triple(1.0f, 0.92f, 0.23f),
            opacity = 0.45f,
            author = "Alex Reviewer",
            contents = "Initial highlight comment"
        )
        // Change Highlight color & opacity
        PdfBoxAnnotationWriter.updateTextMarkupStyle(
            sourceFile = work4,
            outputFile = work5,
            pageIndex = 0,
            annotationId = hlId,
            newColorRgb = Triple(0.3f, 0.85f, 0.5f),
            newOpacity = 0.65f
        )
        val restyledHl = PdfBoxAnnotationWriter.inspectAnnotations(work5, 0).single { it.id == hlId }
        assertEquals(PdfAnnotationKind.HIGHLIGHT, restyledHl.kind)
        assertEquals(0.65f, restyledHl.opacity, 0.02f)
        assertEquals("Initial highlight comment", restyledHl.contents)

        // 5. Edit attached note, then clear ONLY the attached note -> Highlight MUST remain!
        PdfBoxAnnotationWriter.setAnnotationNoteContents(
            sourceFile = work5,
            outputFile = work6,
            pageIndex = 0,
            annotationId = hlId,
            newContents = "Updated review note"
        )
        assertEquals("Updated review note", PdfBoxAnnotationWriter.inspectAnnotations(work6, 0).single { it.id == hlId }.contents)

        PdfBoxAnnotationWriter.clearAttachedNoteOnly(
            sourceFile = work6,
            outputFile = work7,
            pageIndex = 0,
            annotationId = hlId
        )
        val clearedHl = PdfBoxAnnotationWriter.inspectAnnotations(work7, 0).single { it.id == hlId }
        assertEquals("Parent Highlight MUST remain intact after clearing note", PdfAnnotationKind.HIGHLIGHT, clearedHl.kind)
        assertNull("Attached note /Contents must be cleared", clearedHl.contents)

        // 6. Targeted delete of lineId preserves inkId, hlId, and page text
        PdfBoxAnnotationWriter.deleteAnnotation(work7, work8, pageIndex = 0, annotationId = lineId)
        val finalAnnots = PdfBoxAnnotationWriter.inspectAnnotations(work8, 0)
        assertEquals(2, finalAnnots.size)
        assertTrue(finalAnnots.any { it.id == inkId })
        assertTrue(finalAnnots.any { it.id == hlId })
        assertFalse(finalAnnots.any { it.id == lineId })

        val report = DefaultPdfOutputValidator.validateDetailed(work8)
        assertTrue("Final annotated PDF must pass strict validation: ${report.failureReason}", report.isValid)
        PDDocument.load(work8).use { doc ->
            val annots = doc.getPage(0).annotations
            assertEquals(2, annots.size)
            annots.forEach { annot ->
                val apStream = annot.normalAppearanceStream
                assertNotNull("Annotation ${annot.subtype} must include /AP /N stream", apStream)
                assertTrue("Annotation /AP /N stream must be non-empty", apStream!!.contents.use { it.readBytes().isNotEmpty() })
            }
            val text = PDFTextStripper().apply { startPage = 1; endPage = 1 }.getText(doc)
            assertTrue("Original page text must stay intact", text.contains("Paperleaf"))
        }
    }

    @Test
    fun `AcroForm text checkbox dropdown read-only enforcement reset and strict appearance validation`() {
        val formPdf = buildSyntheticAcroFormPdf(tempFolder.newFile("acroform_src.pdf"))
        val out1 = tempFolder.newFile("acroform_1.pdf")
        val out2 = tempFolder.newFile("acroform_2.pdf")
        val out3 = tempFolder.newFile("acroform_3.pdf")
        val out4 = tempFolder.newFile("acroform_4.pdf")
        val out5 = tempFolder.newFile("acroform_5.pdf")

        // 1. Inspect initial fields
        val initial = PdfBoxFormEngine.inspectForm(formPdf)
        assertTrue(initial.hasAcroForm)
        assertFalse(initial.hasXfa)
        assertEquals(4, initial.fields.size)
        assertEquals(PdfFormFieldKind.TEXT, initial.fields.first { it.fullyQualifiedName == "full_name" }.kind)
        assertEquals(PdfFormFieldKind.CHECKBOX, initial.fields.first { it.fullyQualifiedName == "agree_terms" }.kind)
        assertEquals(PdfFormFieldKind.DROPDOWN, initial.fields.first { it.fullyQualifiedName == "flower_choice" }.kind)
        assertTrue(initial.fields.first { it.fullyQualifiedName == "doc_code" }.isReadOnly)

        // 2. Fill Text field
        PdfBoxFormEngine.setTextFieldValue(formPdf, out1, "full_name", "Elena Vance")
        // 3. Check Checkbox
        PdfBoxFormEngine.setCheckboxValue(out1, out2, "agree_terms", checked = true)
        // 4. Select Dropdown "Maple" (replacing initial "Orchid")
        PdfBoxFormEngine.setDropdownValue(out2, out3, "flower_choice", "Maple")

        val afterEdits = PdfBoxFormEngine.inspectForm(out3)
        assertEquals("Elena Vance", afterEdits.fields.first { it.fullyQualifiedName == "full_name" }.currentValue)
        assertTrue(afterEdits.fields.first { it.fullyQualifiedName == "agree_terms" }.isChecked)
        assertEquals("Maple", afterEdits.fields.first { it.fullyQualifiedName == "flower_choice" }.currentValue)

        // Independently verify Checkbox /V, /AS and Dropdown /V, /I, and clean /AP /N stream!
        PDDocument.load(out3).use { doc ->
            val form = doc.documentCatalog.acroForm
            assertNotNull("AcroForm must NEVER be flattened", form)

            val cb = form.getField("agree_terms") as PDCheckBox
            val cbWidget = cb.widgets.first()
            assertEquals(cb.cosObject.getNameAsString(COSName.V), cbWidget.cosObject.getNameAsString(COSName.AS))
            assertNotEquals("Off", cbWidget.cosObject.getNameAsString(COSName.AS))

            val dd = form.getField("flower_choice") as PDComboBox
            assertEquals(listOf("Maple"), dd.value)
            val ddWidget = dd.widgets.first()
            val apDict = ddWidget.cosObject.getDictionaryObject(COSName.AP) as COSDictionary
            val apNormal = apDict.getDictionaryObject(COSName.N) as COSStream
            val apBytes = apNormal.createInputStream().use { it.readBytes() }.toString(Charsets.ISO_8859_1)
            assertTrue("Dropdown /AP /N must render 'Maple'", apBytes.contains("Maple"))
            assertFalse("Dropdown /AP /N must NOT leak stale 'Orchid' option", apBytes.contains("Orchid"))
        }

        // 5. ReadOnly field mutation MUST fail with ReadOnlyFormFieldException and leave bytes untouched
        val hashBeforeRoAttempt = PdfSaveManager.computeSha256(out3)
        try {
            PdfBoxFormEngine.setTextFieldValue(out3, tempFolder.newFile("ro_fail.pdf"), "doc_code", "HACKED")
            fail("Expected ReadOnlyFormFieldException when editing ReadOnly field")
        } catch (_: ReadOnlyFormFieldException) {
            // Expected
        }
        assertEquals(hashBeforeRoAttempt, PdfSaveManager.computeSha256(out3))

        // 6. Selected-field reset clears ONLY full_name
        PdfBoxFormEngine.resetFields(out3, out4, fieldName = "full_name")
        val afterSingleReset = PdfBoxFormEngine.inspectForm(out4)
        assertEquals("", afterSingleReset.fields.first { it.fullyQualifiedName == "full_name" }.currentValue)
        assertEquals("Maple", afterSingleReset.fields.first { it.fullyQualifiedName == "flower_choice" }.currentValue)
        assertEquals("LOCKED-42", afterSingleReset.fields.first { it.fullyQualifiedName == "doc_code" }.currentValue)

        // 7. Whole-form reset resets all editable fields while strictly preserving ReadOnly doc_code
        PdfBoxFormEngine.resetFields(out4, out5, fieldName = null)
        val afterAllReset = PdfBoxFormEngine.inspectForm(out5)
        assertEquals("", afterAllReset.fields.first { it.fullyQualifiedName == "full_name" }.currentValue)
        assertFalse(afterAllReset.fields.first { it.fullyQualifiedName == "agree_terms" }.isChecked)
        assertEquals("", afterAllReset.fields.first { it.fullyQualifiedName == "flower_choice" }.currentValue)
        assertEquals("LOCKED-42", afterAllReset.fields.first { it.fullyQualifiedName == "doc_code" }.currentValue)

        val validation = DefaultPdfOutputValidator.validateDetailed(out5)
        assertTrue("Final AcroForm PDF must pass strict Flate validation: ${validation.failureReason}", validation.isValid)
        assertTrue(validation.checkedFlateStreams > 0)
    }

    private fun buildSyntheticAcroFormPdf(outputFile: File): File {
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.LETTER)
            doc.addPage(page)

            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 14f)
                cs.newLineAtOffset(50f, 740f)
                cs.showText("Paperleaf AcroForm Test Fixture")
                cs.endText()
            }

            val acroForm = PDAcroForm(doc)
            val resources = PDResources()
            resources.put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA)
            acroForm.defaultResources = resources
            doc.documentCatalog.acroForm = acroForm

            // 1. Editable Text field
            val nameField = PDTextField(acroForm).apply {
                partialName = "full_name"
                alternateFieldName = "Full Name"
                defaultAppearance = "/Helv 11 Tf 0 g"
            }
            nameField.widgets.first().apply {
                rectangle = PDRectangle(50f, 660f, 220f, 24f)
                this.page = page
                page.annotations.add(this)
            }
            acroForm.fields.add(nameField)

            // 2. Checkbox
            val agreeField = PDCheckBox(acroForm).apply {
                partialName = "agree_terms"
                alternateFieldName = "Agree to Offline Terms"
            }
            agreeField.widgets.first().apply {
                rectangle = PDRectangle(50f, 610f, 20f, 20f)
                this.page = page
                page.annotations.add(this)
            }
            acroForm.fields.add(agreeField)

            // 3. Dropdown (Orchid / Maple / Cedar) initially Orchid
            val comboField = PDComboBox(acroForm).apply {
                partialName = "flower_choice"
                alternateFieldName = "Plant Choice"
                defaultAppearance = "/Helv 11 Tf 0 g"
                setOptions(listOf("Orchid", "Maple", "Cedar"))
                setValue("Orchid")
            }
            comboField.widgets.first().apply {
                rectangle = PDRectangle(50f, 550f, 180f, 24f)
                this.page = page
                page.annotations.add(this)
            }
            acroForm.fields.add(comboField)

            // 4. ReadOnly Text field
            val roField = PDTextField(acroForm).apply {
                partialName = "doc_code"
                alternateFieldName = "Document Code"
                defaultAppearance = "/Helv 11 Tf 0 g"
                value = "LOCKED-42"
                isReadOnly = true
            }
            roField.widgets.first().apply {
                rectangle = PDRectangle(50f, 490f, 160f, 24f)
                this.page = page
                page.annotations.add(this)
            }
            acroForm.fields.add(roField)

            doc.save(outputFile)
        }
        return outputFile
    }
}

private class StubDraftEngine(private val pageCount: Int) : PdfEngine {
    override val backend: PdfBackend = PdfBackend.ANDROIDX
    override suspend fun open(uri: Uri, password: String?): PdfDocumentSession {
        return object : PdfDocumentSession {
            override val sessionId: String = UUID.randomUUID().toString()
            override val pageCount: Int = this@StubDraftEngine.pageCount
            override val info: PdfDocumentInfo = PdfDocumentInfo(
                pageCount = this@StubDraftEngine.pageCount,
                backend = PdfBackend.ANDROIDX
            )
            override suspend fun getPageSize(pageIndex: Int): PdfPageSize = PdfPageSize(pageIndex, 612, 792)
            override suspend fun renderPage(pageIndex: Int, targetWidth: Int): android.graphics.Bitmap =
                android.graphics.Bitmap.createBitmap(32, 32, android.graphics.Bitmap.Config.ARGB_8888)
            override suspend fun close() = Unit
        }
    }
}
