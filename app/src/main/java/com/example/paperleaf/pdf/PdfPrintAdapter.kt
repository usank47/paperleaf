package com.example.paperleaf.pdf

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import java.io.FileOutputStream

/**
 * Native Android [PrintManager] integration allowing users to print any open PDF directly
 * from the Paperleaf viewer without uploading or copying files externally.
 */
object PdfPrintHelper {

    fun printPdf(context: Context, uri: Uri, documentName: String): Boolean {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return false
        val jobName = documentName.ifBlank { "Paperleaf Document" }
        val adapter = PdfUriPrintDocumentAdapter(
            context = context.applicationContext,
            uri = uri,
            documentName = jobName
        )
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
        return true
    }
}

private class PdfUriPrintDocumentAdapter(
    private val context: Context,
    private val uri: Uri,
    private val documentName: String
) : PrintDocumentAdapter() {

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder(documentName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor?,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        if (destination == null) {
            callback.onWriteFailed("Print destination unavailable")
            return
        }
        try {
            val input = context.contentResolver.openInputStream(uri)
            if (input == null) {
                callback.onWriteFailed("Unable to read PDF document")
                return
            }
            input.use { src ->
                FileOutputStream(destination.fileDescriptor).use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        if (cancellationSignal?.isCanceled == true) {
                            callback.onWriteCancelled()
                            return
                        }
                        val read = src.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (t: Throwable) {
            callback.onWriteFailed(t.message ?: "Failed to print PDF")
        }
    }
}
