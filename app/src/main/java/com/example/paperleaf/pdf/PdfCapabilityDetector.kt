package com.example.paperleaf.pdf

import android.os.Build
import android.os.ext.SdkExtensions

enum class PdfBackend {
    ANDROIDX,
    NATIVE_RENDERER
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
    ANNOTATION("Ink Annotations", "Editing"),
    FORM_FILL("Interactive Form Filling", "Editing"),
    PAGE_ORGANIZE("Page Organizer (Rotate/Reorder/Crop)", "Tools"),
    MERGE_SPLIT("Merge, Split & Compress PDFs", "Tools"),
    OCR("Offline On-Device OCR", "Tools"),
    TRUE_TEXT_EDIT("Content-Stream Text Editing", "Advanced"),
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
    val canAnnotate: Boolean = false,
    val canFillForms: Boolean = false,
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
                "Native AndroidX PDF async search"
            } else {
                "Offline Apache PDFBox text-layer search fallback"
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
            if (canAnnotate) "AndroidX EditablePdfViewerFragment (pen, highlighter, eraser, undo/redo)"
            else "Requires Android 12+ with SDK Extension 13+ system component"
        ),
        CapabilityEntry(
            PdfCapability.FORM_FILL,
            canFillForms,
            if (canFillForms) "Supported AcroForm text, checkbox, radio & dropdown fields"
            else "Requires Android 12+ with SDK Extension 13+ system component"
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
            "Offline on-device ML Kit Text Recognition embedding invisible searchable text layers"
        ),
        CapabilityEntry(
            PdfCapability.TRUE_TEXT_EDIT,
            canEditContent,
            "Direct PDF Tj/TJ content-stream text replacement & native text insertion (Save As Copy)"
        ),
        CapabilityEntry(
            PdfCapability.TRUE_IMAGE_EDIT,
            canEditContent,
            "In-place PDImageXObject replacement in page resource dictionaries (Save As Copy)"
        ),
        CapabilityEntry(
            PdfCapability.HANDWRITTEN_SIGNATURE,
            false,
            "Deferred — planned as visual ink placement (separate from cryptographic signing)"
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
 * Runtime capability detector checking Android API level and SDK extensions so unsupported
 * AndroidX capabilities gracefully degrade while offline PDFBox capabilities stay available.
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

        return if (supportsAndroidX) {
            PdfCapabilities(
                backend = PdfBackend.ANDROIDX,
                sdkInt = sdkInt,
                sExtensionVersion = sExtensionVersion,
                canView = true,
                canSearch = true,
                canSelectText = true,
                canAnnotate = true,
                canFillForms = true,
                canOrganizePages = true,
                canMergeSplit = true,
                canOcr = true,
                canEditContent = true
            )
        } else {
            PdfCapabilities(
                backend = PdfBackend.NATIVE_RENDERER,
                sdkInt = sdkInt,
                sExtensionVersion = sExtensionVersion,
                canView = true,
                canSearch = true,
                canSelectText = true,
                canAnnotate = false,
                canFillForms = false,
                canOrganizePages = true,
                canMergeSplit = true,
                canOcr = true,
                canEditContent = true
            )
        }
    }
}
