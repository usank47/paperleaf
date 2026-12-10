package com.example.paperleaf

import android.os.Build
import com.example.paperleaf.pdf.AnnotationTool
import com.example.paperleaf.pdf.EditHistoryManager
import com.example.paperleaf.pdf.PdfBackend
import com.example.paperleaf.pdf.PdfCapability
import com.example.paperleaf.pdf.PdfCapabilityDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfCapabilityAndEditHistoryTest {

    @Test
    fun `capability detector falls back to native renderer while keeping PDFBox search and tools enabled`() {
        val api28 = PdfCapabilityDetector.detectFor(sdkInt = 28, sExtensionVersion = 0)
        assertEquals(PdfBackend.NATIVE_RENDERER, api28.backend)
        assertTrue(api28.canView)
        assertTrue("Offline PDFBox text search works on API 28", api28.canSearch)
        assertTrue("Offline PDFBox page organizer works on API 28", api28.canOrganizePages)
        assertTrue("Offline OCR works on API 28", api28.canOcr)
        assertTrue("Offline content editor works on API 28", api28.canEditContent)
        assertTrue("Offline PDFBox annotations work on API 28", api28.canAnnotate)
        assertTrue("Offline PDFBox AcroForm filling works on API 28", api28.canFillForms)
        assertFalse("AndroidX Ink canvas still requires AndroidX S-Ext 13+", api28.hasAndroidXInkCanvas)

        val api31Ext12 = PdfCapabilityDetector.detectFor(
            sdkInt = Build.VERSION_CODES.S,
            sExtensionVersion = 12
        )
        assertEquals(PdfBackend.NATIVE_RENDERER, api31Ext12.backend)
        assertTrue(api31Ext12.canAnnotate)
        assertTrue(api31Ext12.canFillForms)
        assertFalse(api31Ext12.hasAndroidXInkCanvas)
    }

    @Test
    fun `capability detector enables AndroidX backend on Android 12+ with S extension 13+`() {
        val api31Ext13 = PdfCapabilityDetector.detectFor(
            sdkInt = Build.VERSION_CODES.S,
            sExtensionVersion = 13
        )
        assertEquals(PdfBackend.ANDROIDX, api31Ext13.backend)
        assertTrue(api31Ext13.canView)
        assertTrue(api31Ext13.canSearch)
        assertTrue(api31Ext13.canSelectText)
        assertTrue(api31Ext13.canAnnotate)
        assertTrue(api31Ext13.canFillForms)
        assertTrue(api31Ext13.canOrganizePages)
        assertTrue(api31Ext13.canEditContent)

        val matrix = api31Ext13.toMatrix().associateBy { it.capability }
        assertTrue(matrix.getValue(PdfCapability.PAGE_ORGANIZE).supported)
        assertTrue(matrix.getValue(PdfCapability.MERGE_SPLIT).supported)
        assertTrue(matrix.getValue(PdfCapability.OCR).supported)
        assertTrue(matrix.getValue(PdfCapability.TRUE_TEXT_EDIT).supported)
        assertTrue(matrix.getValue(PdfCapability.TRUE_IMAGE_EDIT).supported)
        assertFalse(matrix.getValue(PdfCapability.REDACTION).supported)
        assertFalse(matrix.getValue(PdfCapability.DIGITAL_CERTIFICATE_SIGNATURE).supported)
    }

    @Test
    fun `edit history preserves dirty state until file save is verified`() {
        val manager = EditHistoryManager()
        assertFalse(manager.state.value.hasUnsavedChanges)

        manager.selectTool(AnnotationTool.PEN)
        manager.recordEdit()
        manager.recordEdit()
        assertTrue(manager.state.value.canUndo)
        assertFalse(manager.state.value.canRedo)
        assertTrue(manager.state.value.hasUnsavedChanges)

        assertTrue(manager.undo())
        assertTrue(manager.state.value.canRedo)
        assertTrue(manager.state.value.hasUnsavedChanges)

        assertTrue(manager.redo())
        assertFalse(manager.state.value.canRedo)

        // Applying draft edits alone must NOT clear dirty state!
        manager.markDraftAppliedPendingSave()
        assertTrue(manager.state.value.hasUnsavedChanges)

        // Only verified file write clears unsaved changes.
        manager.markFileSaveVerified()
        assertFalse(manager.state.value.hasUnsavedChanges)
    }
}
