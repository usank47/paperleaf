package com.example.paperleaf.security

import android.content.Context
import android.net.Uri
import androidx.pdf.PdfDocument
import androidx.pdf.PdfPasswordException
import androidx.pdf.SandboxedPdfLoader as AndroidXSandboxedPdfLoader
import com.example.paperleaf.pdf.PdfErrorKind
import com.example.paperleaf.pdf.PdfLoadException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Security boundary wrapping AndroidX [AndroidXSandboxedPdfLoader] so untrusted PDFs are parsed
 * and rendered inside an isolated sandbox service process where supported by the Android runtime.
 *
 * Security guarantees:
 * - Never executes PDF JavaScript.
 * - Never persists or logs PDF passwords, text, or sensitive URI query parameters.
 * - Runs exclusively on [Dispatchers.IO].
 */
class SandboxedPdfLoader(
    private val context: Context
) {
    private val loader: AndroidXSandboxedPdfLoader by lazy {
        AndroidXSandboxedPdfLoader(context.applicationContext)
    }

    suspend fun openDocument(
        uri: Uri,
        password: String? = null
    ): PdfDocument = withContext(Dispatchers.IO) {
        try {
            loader.openDocument(uri = uri, password = password)
        } catch (e: PdfPasswordException) {
            val kind = if (password.isNullOrEmpty()) {
                PdfErrorKind.PASSWORD_REQUIRED
            } else {
                PdfErrorKind.WRONG_PASSWORD
            }
            throw PdfLoadException(kind, "Document requires a valid password", e)
        } catch (e: SecurityException) {
            throw PdfLoadException(PdfErrorKind.PERMISSION_LOST, "Read permission denied", e)
        } catch (e: FileNotFoundException) {
            throw PdfLoadException(PdfErrorKind.FILE_NOT_FOUND, "Document could not be found", e)
        } catch (e: OutOfMemoryError) {
            throw PdfLoadException(PdfErrorKind.OUT_OF_MEMORY_PREVENTED, "Memory limit reached", e)
        } catch (e: IOException) {
            throw PdfLoadException(PdfErrorKind.CORRUPT_PDF, "Unable to parse PDF document", e)
        } catch (e: IllegalArgumentException) {
            throw PdfLoadException(PdfErrorKind.CORRUPT_PDF, "Malformed PDF document", e)
        } catch (e: Throwable) {
            throw PdfLoadException(PdfErrorKind.UNSUPPORTED_PDF, "PDF engine failed to open document", e)
        }
    }
}
