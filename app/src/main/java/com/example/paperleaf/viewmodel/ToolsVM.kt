package com.example.paperleaf.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.paperleaf.AppContainer
import com.example.paperleaf.pdf.CompressionLevel
import com.example.paperleaf.pdf.ExportImageFormat
import com.example.paperleaf.pdf.OcrPdfProcessor
import com.example.paperleaf.pdf.PdfContentEditor
import com.example.paperleaf.pdf.PdfDocumentProcessor
import com.example.paperleaf.pdf.PdfEmbeddedImageItem
import com.example.paperleaf.pdf.PdfTextRunItem
import com.example.paperleaf.security.TemporaryFileManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class ToolsOperationState(
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val statusMessage: String? = null,
    val lastCreatedPdfUri: Uri? = null,
    val lastExportedImages: List<File> = emptyList(),
    val inspectedTextRuns: List<PdfTextRunItem> = emptyList(),
    val inspectedImages: List<PdfEmbeddedImageItem> = emptyList(),
    val isInspectingContent: Boolean = false
)

class ToolsVM(
    private val processor: PdfDocumentProcessor,
    private val contentEditor: PdfContentEditor,
    private val ocrProcessor: OcrPdfProcessor,
    private val tempFileManager: TemporaryFileManager
) : ViewModel() {

    private val _state = MutableStateFlow(ToolsOperationState())
    val state: StateFlow<ToolsOperationState> = _state.asStateFlow()

    fun dismissStatus() {
        _state.update { it.copy(statusMessage = null) }
    }

    fun clearLastCreated() {
        _state.update { it.copy(lastCreatedPdfUri = null, lastExportedImages = emptyList()) }
    }

    fun runRotatePages(source: Uri, destination: Uri, pageIndices: Set<Int>, degrees: Int, password: String?) {
        launchTool("Rotating selected pages…") {
            processor.rotatePages(source, destination, pageIndices, degrees, password)
                .fold(
                    onSuccess = {
                        finishSuccess("Rotated ${pageIndices.size} page(s) by $degrees° and saved safely.", destination)
                    },
                    onFailure = { finishError(it.message ?: "Failed to rotate pages.") }
                )
        }
    }

    fun runReorderPages(source: Uri, destination: Uri, newOrder: List<Int>, password: String?) {
        launchTool("Saving reordered pages…") {
            processor.reorderPages(source, destination, newOrder, password)
                .fold(
                    onSuccess = { finishSuccess("Saved reordered PDF (${newOrder.size} pages).", destination) },
                    onFailure = { finishError(it.message ?: "Failed to reorder pages.") }
                )
        }
    }

    fun runDeletePages(source: Uri, destination: Uri, pageIndices: Set<Int>, password: String?) {
        launchTool("Removing selected pages…") {
            processor.deletePages(source, destination, pageIndices, password)
                .fold(
                    onSuccess = { finishSuccess("Removed ${pageIndices.size} page(s) and saved copy.", destination) },
                    onFailure = { finishError(it.message ?: "Failed to delete pages.") }
                )
        }
    }

    fun runDuplicatePages(source: Uri, destination: Uri, pageIndices: Set<Int>, password: String?) {
        launchTool("Duplicating selected pages…") {
            processor.duplicatePages(source, destination, pageIndices, password)
                .fold(
                    onSuccess = { finishSuccess("Duplicated ${pageIndices.size} page(s) and saved copy.", destination) },
                    onFailure = { finishError(it.message ?: "Failed to duplicate pages.") }
                )
        }
    }

    fun runInsertBlankPage(source: Uri, destination: Uri, afterPageIndex: Int, password: String?) {
        launchTool("Inserting blank page…") {
            processor.insertBlankPage(source, destination, afterPageIndex, password)
                .fold(
                    onSuccess = { finishSuccess("Inserted blank page after page ${afterPageIndex + 1}.", destination) },
                    onFailure = { finishError(it.message ?: "Failed to insert blank page.") }
                )
        }
    }

    fun runCropPages(source: Uri, destination: Uri, pageIndices: Set<Int>, marginPoints: Float, password: String?) {
        launchTool("Cropping page margins…") {
            processor.cropPages(source, destination, pageIndices, marginPoints, password)
                .fold(
                    onSuccess = { finishSuccess("Cropped ${pageIndices.size} page(s) by ${marginPoints.toInt()}pt.", destination) },
                    onFailure = { finishError(it.message ?: "Failed to crop pages.") }
                )
        }
    }

    fun runExtractPages(source: Uri, destination: Uri, pageIndices: List<Int>, password: String?) {
        launchTool("Extracting selected pages…") {
            processor.extractPages(source, destination, pageIndices, password)
                .fold(
                    onSuccess = { finishSuccess("Extracted ${pageIndices.size} page(s) to new PDF.", destination) },
                    onFailure = { finishError(it.message ?: "Failed to extract pages.") }
                )
        }
    }

    fun runMergePdfs(sources: List<Uri>, destination: Uri) {
        launchTool("Merging ${sources.size} PDFs…") {
            processor.mergePdfs(sources, destination)
                .fold(
                    onSuccess = { totalPages ->
                        finishSuccess("Merged ${sources.size} files ($totalPages pages total).", destination)
                    },
                    onFailure = { finishError(it.message ?: "Failed to merge PDFs.") }
                )
        }
    }

    fun runSplitPdfRange(source: Uri, destination: Uri, fromInclusive: Int, toInclusive: Int, password: String?) {
        launchTool("Splitting pages ${fromInclusive + 1}–${toInclusive + 1}…") {
            processor.splitPdfRange(source, destination, fromInclusive, toInclusive, password)
                .fold(
                    onSuccess = { count ->
                        finishSuccess("Split $count page(s) into a new PDF.", destination)
                    },
                    onFailure = { finishError(it.message ?: "Failed to split PDF.") }
                )
        }
    }

    fun runCompressPdf(source: Uri, destination: Uri, level: CompressionLevel, password: String?) {
        launchTool("Compressing PDF (${level.label})…") {
            processor.compressPdf(source, destination, level, password)
                .fold(
                    onSuccess = { summary ->
                        val msg = if (summary.imagesReencoded > 0) {
                            "Compressed ${summary.imagesReencoded} embedded image(s), saving ${summary.savedPercent}%."
                        } else {
                            "Saved optimized PDF copy (${summary.compressedBytes / 1024} KB)."
                        }
                        finishSuccess(msg, destination)
                    },
                    onFailure = { finishError(it.message ?: "Compression failed.") }
                )
        }
    }

    fun runEncryptPdf(
        source: Uri,
        destination: Uri,
        userPassword: String,
        ownerPassword: String,
        allowPrinting: Boolean,
        allowCopy: Boolean,
        currentPassword: String?
    ) {
        launchTool("Encrypting PDF with AES-128…") {
            processor.encryptPdf(source, destination, userPassword, ownerPassword, allowPrinting, allowCopy, currentPassword)
                .fold(
                    onSuccess = { finishSuccess("Saved password-protected PDF copy.", destination) },
                    onFailure = { finishError(it.message ?: "Encryption failed.") }
                )
        }
    }

    fun runRemovePassword(source: Uri, destination: Uri, currentPassword: String) {
        launchTool("Removing password protection…") {
            processor.removePassword(source, destination, currentPassword)
                .fold(
                    onSuccess = { finishSuccess("Saved unlocked PDF copy.", destination) },
                    onFailure = { finishError(it.message ?: "Could not unlock PDF. Check the password.") }
                )
        }
    }

    fun runImagesToPdf(imageUris: List<Uri>, destination: Uri) {
        launchTool("Creating PDF from ${imageUris.size} image(s)…") {
            processor.imagesToPdf(imageUris, destination)
                .fold(
                    onSuccess = { pages -> finishSuccess("Created $pages-page PDF from selected images.", destination) },
                    onFailure = { finishError(it.message ?: "Failed to create PDF from images.") }
                )
        }
    }

    fun runBitmapsToPdf(bitmaps: List<Bitmap>, destination: Uri, onComplete: (Uri) -> Unit = {}) {
        launchTool("Saving ${bitmaps.size} scanned page(s) to PDF…") {
            processor.bitmapsToPdf(bitmaps, destination)
                .fold(
                    onSuccess = { pages ->
                        finishSuccess("Saved $pages-page scanned PDF.", destination)
                        onComplete(destination)
                    },
                    onFailure = { finishError(it.message ?: "Failed to save scanned PDF.") }
                )
        }
    }

    fun runExportPagesToImages(source: Uri, pageIndices: List<Int>, format: ExportImageFormat) {
        launchTool("Exporting pages as ${format.name}…") {
            val outDir = tempFileManager.createExportDir("pages_")
            processor.exportPagesToImages(source, outDir, pageIndices, format)
                .fold(
                    onSuccess = { files ->
                        _state.update {
                            it.copy(
                                isBusy = false,
                                busyLabel = "",
                                lastExportedImages = files,
                                statusMessage = "Exported ${files.size} ${format.name} image(s) locally."
                            )
                        }
                    },
                    onFailure = { finishError(it.message ?: "Image export failed.") }
                )
        }
    }

    fun runExportTextDocument(source: Uri, destination: Uri, asHtml: Boolean, password: String?) {
        launchTool(if (asHtml) "Exporting clean HTML…" else "Exporting plain text…") {
            processor.exportTextDocument(source, destination, asHtml, password)
                .fold(
                    onSuccess = { chars ->
                        val ext = if (asHtml) "HTML" else "TXT"
                        _state.update {
                            it.copy(
                                isBusy = false,
                                busyLabel = "",
                                statusMessage = "Exported $chars characters to $ext file."
                            )
                        }
                    },
                    onFailure = { finishError(it.message ?: "Text export failed.") }
                )
        }
    }

    fun runOfflineOcr(
        source: Uri,
        destination: Uri,
        password: String?,
        languageOption: com.example.paperleaf.pdf.OcrLanguageOption = com.example.paperleaf.pdf.OcrLanguageOption.LATIN_BUNDLED
    ) {
        launchTool("Running offline on-device OCR (${languageOption.displayName})…") {
            ocrProcessor.makeSearchablePdf(
                source = source,
                destination = destination,
                password = password,
                languageOption = languageOption
            ) { done, total ->
                _state.update { it.copy(busyLabel = "Running offline OCR: page $done / $total…") }
            }.fold(
                onSuccess = { summary ->
                    finishSuccess(
                        "Offline OCR finished (${summary.languageOption.displayName}): embedded ${summary.linesRecognized} searchable text line(s) across ${summary.pagesProcessed} page(s).",
                        summary.destinationUri
                    )
                },
                onFailure = { finishError(it.message ?: "Offline OCR failed.") }
            )
        }
    }

    fun inspectPageContent(uri: Uri, pageIndex: Int, password: String?) {
        viewModelScope.launch {
            _state.update { it.copy(isInspectingContent = true) }
            val textRuns = contentEditor.inspectPageTextRuns(uri, pageIndex, password).getOrDefault(emptyList())
            val images = contentEditor.inspectPageImages(uri, pageIndex, password).getOrDefault(emptyList())
            _state.update {
                it.copy(
                    isInspectingContent = false,
                    inspectedTextRuns = textRuns,
                    inspectedImages = images
                )
            }
        }
    }

    fun runReplaceTextInStream(
        source: Uri,
        destination: Uri,
        pageIndex: Int,
        findText: String,
        replaceText: String,
        password: String?
    ) {
        launchTool("Rewriting PDF text content stream…") {
            contentEditor.replaceTextInContentStream(source, destination, pageIndex, findText, replaceText, password)
                .fold(
                    onSuccess = { res ->
                        finishSuccess(
                            "Replaced ${res.replacementsMade} content-stream occurrence(s) on page ${pageIndex + 1}.",
                            res.destinationUri
                        )
                    },
                    onFailure = { finishError(it.message ?: "Content-stream text replacement failed.") }
                )
        }
    }

    fun runAddNativeText(
        source: Uri,
        destination: Uri,
        pageIndex: Int,
        text: String,
        xFraction: Float,
        yFractionFromTop: Float,
        fontSizePt: Float,
        password: String?
    ) {
        launchTool("Writing native PDF text run…") {
            contentEditor.addNativeTextToPage(source, destination, pageIndex, text, xFraction, yFractionFromTop, fontSizePt, password)
                .fold(
                    onSuccess = { outUri ->
                        finishSuccess("Inserted native PDF text into page ${pageIndex + 1}.", outUri)
                    },
                    onFailure = { finishError(it.message ?: "Failed to insert native text.") }
                )
        }
    }

    fun runReplaceEmbeddedImage(
        source: Uri,
        destination: Uri,
        pageIndex: Int,
        imageResourceName: String,
        replacementImageUri: Uri,
        password: String?
    ) {
        launchTool("Replacing embedded image $imageResourceName…") {
            contentEditor.replaceEmbeddedImage(source, destination, pageIndex, imageResourceName, replacementImageUri, password)
                .fold(
                    onSuccess = { outUri ->
                        finishSuccess("Replaced embedded image \"$imageResourceName\" on page ${pageIndex + 1}.", outUri)
                    },
                    onFailure = { finishError(it.message ?: "Image replacement failed.") }
                )
        }
    }

    private fun launchTool(label: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isBusy = true,
                    busyLabel = label,
                    statusMessage = null
                )
            }
            block()
        }
    }

    private fun finishSuccess(message: String, outputUri: Uri) {
        _state.update {
            it.copy(
                isBusy = false,
                busyLabel = "",
                statusMessage = message,
                lastCreatedPdfUri = outputUri
            )
        }
    }

    private fun finishError(message: String) {
        _state.update {
            it.copy(
                isBusy = false,
                busyLabel = "",
                statusMessage = message
            )
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ToolsVM(
                processor = container.pdfDocumentProcessor,
                contentEditor = container.pdfContentEditor,
                ocrProcessor = container.ocrPdfProcessor,
                tempFileManager = container.temporaryFileManager
            ) as T
        }
    }
}
