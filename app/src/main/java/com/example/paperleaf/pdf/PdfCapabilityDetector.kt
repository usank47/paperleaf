package com.example.paperleaf.pdf

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.ext.SdkExtensions
import com.tom_roush.pdfbox.pdmodel.PDDocument

enum class PdfBackend {
    ANDROIDX,
    NATIVE_RENDERER
}

/**
 * Per-document runtime permission & form-capability inspection (`CAN-SECURITY-002`, `CAN-FORM-006`).
 */
data class DocumentPermissionInfo(
    val isEncrypted: Boolean = false,
    val canModify: Boolean = true,
    val canModifyAnnotations: Boolean = true,
    val canFillForm: Boolean = true,
    val canExtractContent: Boolean = true,
    val canPrint: Boolean = true,
    val hasAcroForm: Boolean = false,
    val hasXfa: Boolean = false,
    val isSourceReadOnly: Boolean = true
) {
    val hasAnyRestriction: Boolean
        get() = !canModify || !canModifyAnnotations || !canFillForm || !canExtractContent || !canPrint || hasXfa

    fun restrictionSummary(): String? {
        val parts = mutableListOf<String>()
        if (!canModify) parts.add("Content editing restricted")
        if (!canModifyAnnotations) parts.add("Annotations restricted")
        if (!canFillForm) parts.add("Form filling restricted")
        if (!canExtractContent) parts.add("Text copy restricted")
        if (!canPrint) parts.add("Printing restricted")
        if (hasXfa) parts.add("Dynamic XFA form (unsupported; read-only)")
        return if (parts.isEmpty()) null else parts.joinToString(" · ")
    }
}

/**
 * Exhaustive feature capability taxonomy so Paperleaf always exposes honest capability status.
 */
enum class PdfCapability(
    val title: String,
    val phaseLabel: String
) {
    VIEW("PDF Viewing & Reading Modes", "Core"),
    SEARCH("Text Search (All APIs)", "Core"),
    TEXT_SELECTION("Text Selection & Copy", "Core"),
    ANNOTATION("Annotations (Ink, Highlight, Underline, Strikeout, Notes)", "Editing"),
    FORM_FILL("Interactive AcroForm Filling", "Editing"),
    PAGE_ORGANIZE("Page Organizer (Rotate/Reorder/Crop)", "Tools"),
    MERGE_SPLIT("Merge, Split & Compress PDFs", "Tools"),
    OCR("Offline On-Device OCR (Latin Bundled)", "Tools"),
    TRUE_TEXT_EDIT("Font-Aware Content-Stream Text Editing", "Advanced"),
    TRUE_IMAGE_EDIT("Embedded Image Replacement", "Advanced"),
    HANDWRITTEN_SIGNATURE("Handwritten Visual Signature", "Deferred"),
    REDACTION("Verified Content Redaction", "Deferred"),
    DIGITAL_CERTIFICATE_SIGNATURE("Digital Certificate (PAdES) Signing", "Deferred")
}

data class CapabilityEntry(
    val capability: PdfCapability,
    val supported: Boolean,
    val detail: String
)

data class PdfCapabilities(
    val backend: PdfBackend,
    val sdkInt: Int,
    val sExtensionVersion: Int,
    val canView: Boolean = true,
    val canSearch: Boolean = true,
    val canSelectText: Boolean = true,
    val canAnnotate: Boolean = true,
    val canFillForms: Boolean = true,
    val hasAndroidXInkCanvas: Boolean = false,
    val canOrganizePages: Boolean = true,
    val canMergeSplit: Boolean = true,
    val canOcr: Boolean = true,
    val canEditContent: Boolean = true
) {
    fun toMatrix(): List<CapabilityEntry> = listOf(
        CapabilityEntry(
            PdfCapability.VIEW,
            canView,
            if (backend == PdfBackend.ANDROIDX) {
                "AndroidX Sandboxed PDF + Continuous, Single-Page, Two-Page Spread, Reflow & Sepia/Night filters (API $sdkInt)"
            } else {
                "Native PdfRenderer + Continuous, Single-Page, Two-Page Spread, Reflow & Sepia/Night filters (API $sdkInt)"
            }
        ),
        CapabilityEntry(
            PdfCapability.SEARCH,
            canSearch,
            if (backend == PdfBackend.ANDROIDX) {
                "Native AndroidX PDF + Offline PDFBox cancellable search"
            } else {
                "Offline Apache PDFBox cancellable text-layer search"
            }
        ),
        CapabilityEntry(
            PdfCapability.TEXT_SELECTION,
            canSelectText,
            if (backend == PdfBackend.ANDROIDX) {
                "Native selection + Reflow/Copy text panel"
            } else {
                "Offline PDFBox page text extraction & copy panel"
            }
        ),
        CapabilityEntry(
            PdfCapability.ANNOTATION,
            canAnnotate,
            if (hasAndroidXInkCanvas) {
                "PDFBox real ISO annotations (Ink, Highlight, Underline, Strikeout, Sticky/Attached Notes, Snap-to-Shape, Opacity, Undo/Redo) + AndroidX Ink Canvas"
            } else {
                "PDFBox real ISO annotations (Ink, Highlight, Underline, Strikeout, Sticky/Attached Notes, Snap-to-Shape, Opacity, Undo/Redo)"
            }
        ),
        CapabilityEntry(
            PdfCapability.FORM_FILL,
            canFillForms,
            "PDFBox AcroForm text, checkbox, dropdown & reset with strict ReadOnly denial and XFA detection"
        ),
        CapabilityEntry(
            PdfCapability.PAGE_ORGANIZE,
            canOrganizePages,
            "Rotate, reorder, duplicate, insert blank, crop, delete & extract via Apache PDFBox"
        ),
        CapabilityEntry(
            PdfCapability.MERGE_SPLIT,
            canMergeSplit,
            "Merge multiple PDFs, split ranges, compress images, AES-128 password protection & PrintManager"
        ),
        CapabilityEntry(
            PdfCapability.OCR,
            canOcr,
            "Offline on-device ML Kit Latin Text Recognition (rotated/cropped aware, accented/Unicode text layer)"
        ),
        CapabilityEntry(
            PdfCapability.TRUE_TEXT_EDIT,
            canEditContent,
            "Font-aware Tj/TJ content-stream text replacement (protects CID/subset fonts) & native text insertion"
        ),
        CapabilityEntry(
            PdfCapability.TRUE_IMAGE_EDIT,
            canEditContent,
            "In-place PDImageXObject replacement with shared-resource isolation (Save As Copy)"
        ),
        CapabilityEntry(
            PdfCapability.HANDWRITTEN_SIGNATURE,
            false,
            "Deferred — kept out of current phase per project scope"
        ),
        CapabilityEntry(
            PdfCapability.REDACTION,
            false,
            "Intentionally deferred — requires verified stream sanitization, never opaque boxes"
        ),
        CapabilityEntry(
            PdfCapability.DIGITAL_CERTIFICATE_SIGNATURE,
            false,
            "Intentionally deferred — requires cryptographic PKI / PAdES verification stack"
        )
    )
}

/**
 * Runtime capability detector checking both device SDK/extension level and per-document
 * PDF access permissions (`CAN-SECURITY-002`).
 */
object PdfCapabilityDetector {

    const val REQUIRED_S_EXTENSION_VERSION = 13

    fun detect(): PdfCapabilities {
        val sdkInt = Build.VERSION.SDK_INT
        val sExt = if (sdkInt >= Build.VERSION_CODES.S) {
            try {
                SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S)
            } catch (_: Throwable) {
                0
            }
        } else {
            0
        }
        return detectFor(sdkInt = sdkInt, sExtensionVersion = sExt)
    }

    internal fun detectFor(
        sdkInt: Int,
        sExtensionVersion: Int
    ): PdfCapabilities {
        val supportsAndroidX =
            sdkInt >= Build.VERSION_CODES.S && sExtensionVersion >= REQUIRED_S_EXTENSION_VERSION

        return PdfCapabilities(
            backend = if (supportsAndroidX) PdfBackend.ANDROIDX else PdfBackend.NATIVE_RENDERER,
            sdkInt = sdkInt,
            sExtensionVersion = sExtensionVersion,
            canView = true,
            canSearch = true,
            canSelectText = true,
            canAnnotate = true,
            canFillForms = true,
            hasAndroidXInkCanvas = supportsAndroidX,
            canOrganizePages = true,
            canMergeSplit = true,
            canOcr = true,
            canEditContent = true
        )
    }

    /**
     * Inspects actual per-document PDF access permissions (`AccessPermission`) and AcroForm/XFA
     * metadata so restricted PDFs disable disallowed actions honestly (`CAN-SECURITY-002`).
     */
    fun inspectDocumentPermissions(
        context: Context,
        uri: Uri,
        password: String? = null
    ): DocumentPermissionInfo {
        val isWritable = runCatching {
            context.contentResolver.openFileDescriptor(uri, "rw")?.use { true } ?: false
        }.getOrDefault(false)

        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val doc = if (password.isNullOrEmpty()) PDDocument.load(input) else PDDocument.load(input, password)
                doc.use { pdDoc ->
                    val perm = pdDoc.currentAccessPermission
                    val acroForm = pdDoc.documentCatalog.acroForm
                    val hasXfa = acroForm?.hasXFA() == true
                    DocumentPermissionInfo(
                        isEncrypted = pdDoc.isEncrypted,
                        canModify = perm.canModify(),
                        canModifyAnnotations = perm.canModifyAnnotations(),
                        canFillForm = perm.canFillInForm() && !hasXfa,
                        canExtractContent = perm.canExtractContent(),
                        canPrint = perm.canPrint(),
                        hasAcroForm = acroForm != null,
                        hasXfa = hasXfa,
                        isSourceReadOnly = !isWritable
                    )
                }
            } ?: DocumentPermissionInfo(isSourceReadOnly = !isWritable)
        }.getOrDefault(DocumentPermissionInfo(isSourceReadOnly = !isWritable))
    }
}
