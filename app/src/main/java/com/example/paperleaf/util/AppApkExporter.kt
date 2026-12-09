package com.example.paperleaf.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.paperleaf.security.TemporaryFileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

data class ApkExportSummary(
    val fileName: String,
    val bytesWritten: Long,
    val hasSplitApks: Boolean
)

data class ShareableApkResult(
    val contentUri: Uri,
    val fileName: String,
    val bytesWritten: Long,
    val hasSplitApks: Boolean
)

/**
 * Offline, zero-permission utility for exporting and sharing Paperleaf's own installed APK.
 *
 * - Reads the app's own base APK via [android.content.pm.ApplicationInfo.publicSourceDir].
 * - Shares via [FileProvider] from private `cacheDir/paperleaf_exports/` (zero storage permissions).
 * - Saves to user-chosen device storage via SAF `CreateDocument` URI (zero storage permissions).
 */
class AppApkExporter(
    private val context: Context,
    private val temporaryFileManager: TemporaryFileManager,
    private val sourceApkProvider: () -> File? = { defaultLocateBaseApk(context) },
    private val hasSplitApksProvider: () -> Boolean = {
        !context.applicationInfo.splitPublicSourceDirs.isNullOrEmpty()
    }
) {
    suspend fun prepareShareableApk(): Result<ShareableApkResult> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceApk = sourceApkProvider()
                ?: throw IOException("Installed APK could not be located on this device.")
            if (!sourceApk.exists() || !sourceApk.canRead() || sourceApk.length() <= 0L) {
                throw IOException("Installed APK file is unavailable or unreadable.")
            }

            val fileName = suggestedApkFileName()
            val exportDir = temporaryFileManager.createExportDir("apk_")
            val targetFile = File(exportDir, fileName)

            val bytesWritten = sourceApk.inputStream().buffered().use { input ->
                targetFile.outputStream().buffered().use { output ->
                    input.copyTo(output, bufferSize = COPY_BUFFER_BYTES)
                }
            }
            if (bytesWritten <= 0L || !targetFile.exists()) {
                throw IOException("Failed to prepare APK copy for sharing.")
            }

            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, targetFile)
            ShareableApkResult(
                contentUri = contentUri,
                fileName = fileName,
                bytesWritten = bytesWritten,
                hasSplitApks = hasSplitApksProvider()
            )
        }
    }

    suspend fun saveApkToUri(destinationUri: Uri): Result<ApkExportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceApk = sourceApkProvider()
                ?: throw IOException("Installed APK could not be located on this device.")
            if (!sourceApk.exists() || !sourceApk.canRead() || sourceApk.length() <= 0L) {
                throw IOException("Installed APK file is unavailable or unreadable.")
            }

            val outputStream = context.contentResolver.openOutputStream(destinationUri, "w")
                ?: throw IOException("Unable to open destination file for writing.")

            val bytesWritten = sourceApk.inputStream().buffered().use { input ->
                outputStream.buffered().use { output ->
                    input.copyTo(output, bufferSize = COPY_BUFFER_BYTES)
                }
            }
            if (bytesWritten <= 0L) {
                throw IOException("No bytes were written to the destination APK file.")
            }

            ApkExportSummary(
                fileName = suggestedApkFileName(),
                bytesWritten = bytesWritten,
                hasSplitApks = hasSplitApksProvider()
            )
        }
    }

    companion object {
        const val MIME_TYPE_APK = "application/vnd.android.package-archive"
        private const val COPY_BUFFER_BYTES = 64 * 1024

        fun suggestedApkFileName(versionName: String = BuildConfig.VERSION_NAME): String {
            val safeVersion = versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            return "Paperleaf-v$safeVersion.apk"
        }

        fun defaultLocateBaseApk(context: Context): File? {
            val appInfo = context.applicationInfo ?: return null
            val path = appInfo.publicSourceDir?.takeIf { it.isNotBlank() }
                ?: appInfo.sourceDir?.takeIf { it.isNotBlank() }
                ?: return null
            return File(path).takeIf { it.exists() && it.canRead() }
        }

        fun buildShareApkIntent(apkUri: Uri, fileName: String): Intent {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = MIME_TYPE_APK
                putExtra(Intent.EXTRA_STREAM, apkUri)
                putExtra(Intent.EXTRA_SUBJECT, fileName)
                putExtra(Intent.EXTRA_TITLE, fileName)
                clipData = ClipData.newRawUri(fileName, apkUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            return Intent.createChooser(sendIntent, "Share $fileName")
        }
    }
}
