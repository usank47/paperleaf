package com.example.paperleaf.ui.viewer

import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.lifecycle.lifecycleScope
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfDocument
import androidx.pdf.PdfWriteHandle
import androidx.pdf.ink.EditablePdfViewerFragment
import java.io.File
import kotlinx.coroutines.cancelChildren

/**
 * Paperleaf host subclass of AndroidX [EditablePdfViewerFragment] (1.0.0-beta01).
 *
 * Defers enabling ink edit mode until [onLoadDocumentSuccess] has fired and guards view
 * creation/initialization so unexpected OEM or native-library errors gracefully fall back
 * instead of crashing the app.
 */
@OptIn(ExperimentalPdfApi::class)
class PaperleafEditablePdfFragment : EditablePdfViewerFragment() {

    var onDocumentLoadedCallback: ((PdfDocument) -> Unit)? = null
    var onDocumentLoadErrorCallback: ((Throwable) -> Unit)? = null
    var onWriteHandleReadyCallback: ((PdfWriteHandle) -> Unit)? = null
    var onApplyEditsFailedCallback: ((Throwable) -> Unit)? = null

    private var isDocumentLoaded: Boolean = false
    private var desiredEditMode: Boolean = false
    private var initializationFailed: Boolean = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return try {
            initializationFailed = false
            super.onCreateView(inflater, container, savedInstanceState)
        } catch (t: Throwable) {
            initializationFailed = true
            onDocumentLoadErrorCallback?.invoke(t)
            FrameLayout(inflater.context)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (initializationFailed) return
        try {
            super.onViewCreated(view, savedInstanceState)
        } catch (t: Throwable) {
            initializationFailed = true
            runCatching { viewLifecycleOwner.lifecycleScope.coroutineContext.cancelChildren() }
            onDocumentLoadErrorCallback?.invoke(t)
        }
    }

    fun loadUriIfChanged(uri: Uri) {
        if (initializationFailed) return
        if (documentUri != uri) {
            isDocumentLoaded = false
            runCatching {
                documentUri = uri
            }.onFailure { err ->
                onDocumentLoadErrorCallback?.invoke(err)
            }
        }
    }

    fun setSearchVisible(active: Boolean) {
        if (initializationFailed || !isAdded || view == null || !isDocumentLoaded) return
        runCatching {
            if (isTextSearchActive != active) {
                isTextSearchActive = active
            }
        }
    }

    fun setEditingEnabled(enabled: Boolean) {
        desiredEditMode = enabled
        if (initializationFailed || !isAdded || view == null) return
        if (!enabled) {
            runCatching {
                if (isEditModeEnabled) {
                    isEditModeEnabled = false
                }
            }
            return
        }
        if (isDocumentLoaded) {
            applyDesiredEditModeSafely()
        }
    }

    fun triggerApplyDraftEdits() {
        if (initializationFailed || !isAdded || view == null || !isDocumentLoaded) {
            onApplyEditsFailedCallback?.invoke(IllegalStateException("Document is still loading."))
            return
        }
        runCatching {
            applyDraftEdits()
        }.onFailure { err ->
            onApplyEditsFailedCallback?.invoke(err)
        }
    }

    private fun applyDesiredEditModeSafely() {
        val target = desiredEditMode
        view?.post {
            if (initializationFailed || !isAdded || view == null || !isDocumentLoaded) return@post
            runCatching {
                if (isEditModeEnabled != target) {
                    isEditModeEnabled = target
                }
            }.onFailure { err ->
                onDocumentLoadErrorCallback?.invoke(err)
            }
        }
    }

    override fun onLoadDocumentSuccess(document: PdfDocument) {
        if (initializationFailed) return
        super.onLoadDocumentSuccess(document)
        isDocumentLoaded = true
        onDocumentLoadedCallback?.invoke(document)
        if (desiredEditMode) {
            applyDesiredEditModeSafely()
        }
    }

    override fun onLoadDocumentError(error: Throwable) {
        isDocumentLoaded = false
        runCatching { super.onLoadDocumentError(error) }
        onDocumentLoadErrorCallback?.invoke(error)
    }

    override fun onApplyEditsSuccess(handle: PdfWriteHandle) {
        super.onApplyEditsSuccess(handle)
        onWriteHandleReadyCallback?.invoke(handle)
    }

    override fun onApplyEditsFailed(error: Throwable) {
        super.onApplyEditsFailed(error)
        onApplyEditsFailedCallback?.invoke(error)
    }

    override fun onDestroyView() {
        isDocumentLoaded = false
        runCatching { super.onDestroyView() }
    }

    companion object {
        /**
         * Writes an AndroidX [PdfWriteHandle] into a private staging [File] using a seekable
         * read-write [ParcelFileDescriptor], flushing and closing descriptors cleanly.
         */
        suspend fun writeHandleToStagingFile(handle: PdfWriteHandle, stagingFile: File) {
            ParcelFileDescriptor.open(
                stagingFile,
                ParcelFileDescriptor.MODE_CREATE or
                    ParcelFileDescriptor.MODE_TRUNCATE or
                    ParcelFileDescriptor.MODE_READ_WRITE
            ).use { pfd ->
                handle.writeTo(pfd)
                runCatching { pfd.fileDescriptor.sync() }
            }
        }
    }
}
