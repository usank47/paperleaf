package com.example.paperleaf

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.paperleaf.security.TemporaryFileManager
import com.example.paperleaf.util.AppApkExporter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppApkExporterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var tempFileManager: TemporaryFileManager
    private lateinit var fakeInstalledApk: File
    private val sampleApkBytes = "PK\u0003\u0004paperleaf-test-apk-payload-1234567890".toByteArray()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        clearFileProviderCache()
        tempFileManager = TemporaryFileManager(context)
        fakeInstalledApk = tempFolder.newFile("base.apk").apply {
            writeBytes(sampleApkBytes)
        }
    }

    private fun clearFileProviderCache() {
        runCatching {
            val field = FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @Test
    fun `prepareShareableApk copies installed APK into FileProvider exports and builds valid share intent`() = runBlocking {
        val exporter = AppApkExporter(
            context = context,
            temporaryFileManager = tempFileManager,
            sourceApkProvider = { fakeInstalledApk },
            hasSplitApksProvider = { false }
        )

        val result = exporter.prepareShareableApk().getOrThrow()
        assertEquals("content", result.contentUri.scheme)
        assertTrue(result.fileName.startsWith("Paperleaf-v"))
        assertTrue(result.fileName.endsWith(".apk"))
        assertEquals(sampleApkBytes.size.toLong(), result.bytesWritten)

        val readBack = context.contentResolver.openInputStream(result.contentUri)?.use { it.readBytes() }
        assertNotNull(readBack)
        assertArrayEquals(sampleApkBytes, readBack)

        val chooserIntent = AppApkExporter.buildShareApkIntent(result.contentUri, result.fileName)
        assertEquals(Intent.ACTION_CHOOSER, chooserIntent.action)
        @Suppress("DEPRECATION")
        val targetIntent = chooserIntent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(targetIntent)
        assertEquals(Intent.ACTION_SEND, targetIntent?.action)
        assertEquals(AppApkExporter.MIME_TYPE_APK, targetIntent?.type)
        assertTrue((targetIntent?.flags ?: 0) and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun `saveApkToUri writes exact APK bytes to user destination URI`() = runBlocking {
        val exporter = AppApkExporter(
            context = context,
            temporaryFileManager = tempFileManager,
            sourceApkProvider = { fakeInstalledApk },
            hasSplitApksProvider = { false }
        )
        val destFile = tempFolder.newFile("Paperleaf-saved.apk")
        val destUri = Uri.fromFile(destFile)

        val summary = exporter.saveApkToUri(destUri).getOrThrow()
        assertEquals(sampleApkBytes.size.toLong(), summary.bytesWritten)
        assertArrayEquals(sampleApkBytes, destFile.readBytes())
    }
}
