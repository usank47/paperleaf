package com.example.paperleaf.pdf

import android.net.Uri

/**
 * Selects the primary [AndroidXPdfEngine] on Android 12+ (S Extension 13+) runtimes and
 * falls back cleanly to [NativePdfEngine] on older runtimes or when the sandboxed PDF service
 * is unavailable on the device image.
 */
class CompositePdfEngine(
    private val capabilitiesProvider: () -> PdfCapabilities,
    private val androidXEngine: PdfEngine,
    private val nativeEngine: PdfEngine
) : PdfEngine {

    override val backend: PdfBackend
        get() = capabilitiesProvider().backend

    override suspend fun open(
        uri: Uri,
        password: String?
    ): PdfDocumentSession {
        val caps = capabilitiesProvider()
        if (caps.backend == PdfBackend.ANDROIDX) {
            return try {
                androidXEngine.open(uri = uri, password = password)
            } catch (e: PdfLoadException) {
                when (e.kind) {
                    PdfErrorKind.PASSWORD_REQUIRED,
                    PdfErrorKind.WRONG_PASSWORD,
                    PdfErrorKind.PERMISSION_LOST,
                    PdfErrorKind.FILE_NOT_FOUND,
                    PdfErrorKind.CORRUPT_PDF,
                    PdfErrorKind.OUT_OF_MEMORY_PREVENTED -> throw e
                    PdfErrorKind.UNSUPPORTED_PDF,
                    PdfErrorKind.CANNOT_WRITE_DESTINATION,
                    PdfErrorKind.EDITING_UNSUPPORTED -> nativeEngine.open(uri = uri, password = password)
                }
            } catch (_: LinkageError) {
                nativeEngine.open(uri = uri, password = password)
            } catch (_: UnsupportedOperationException) {
                nativeEngine.open(uri = uri, password = password)
            }
        }
        return nativeEngine.open(uri = uri, password = password)
    }
}
