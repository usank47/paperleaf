package com.example.paperleaf

import android.net.Uri
import com.example.paperleaf.pdf.PdfErrorKind
import com.example.paperleaf.pdf.PdfOutputValidator
import com.example.paperleaf.pdf.PdfSaveManager
import com.example.paperleaf.pdf.PdfSaveResult
import com.example.paperleaf.security.TemporaryFileManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfSaveManagerAndTempFileTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var cacheDir: File
    private lateinit var tempFileManager: TemporaryFileManager
    private lateinit var originalPdfFile: File

    private val minimalValidPdfBytes =
        "%PDF-1.4\n1 0 obj << /Type /Catalog >> endobj\n%%EOF\n".toByteArray(Charsets.US_ASCII)

    private val headerAndEofValidator = PdfOutputValidator { file ->
        if (!file.exists()) return@PdfOutputValidator false
        val text = file.readText(Charsets.US_ASCII)
        text.startsWith("%PDF-") && text.contains("%%EOF")
    }

    @Before
    fun setUp() {
        cacheDir = tempFolder.newFolder("cache")
        tempFileManager = TemporaryFileManager(cacheDir)
        originalPdfFile = tempFolder.newFile("original.pdf").apply {
            writeBytes(minimalValidPdfBytes)
        }
    }

    @Test
    fun `valid save writes verified copy and cleans temp staging file`() = runTest {
        val destinationBytes = ByteArrayOutputStream()
        val manager = PdfSaveManager(
            tempFileManager = tempFileManager,
            openDestination = { destinationBytes },
            openSourceStream = { originalPdfFile.inputStream() },
            validator = headerAndEofValidator
        )

        val result = manager.saveCopyFromUri(
            sourceUri = Uri.parse("content://docs/original.pdf"),
            destinationUri = Uri.parse("content://docs/copy.pdf")
        )

        assertTrue(result is PdfSaveResult.Success)
        assertTrue(destinationBytes.toByteArray().contentEquals(minimalValidPdfBytes))
        assertEquals(0L, tempFileManager.currentTempBytes())
        assertTrue(originalPdfFile.readBytes().contentEquals(minimalValidPdfBytes))
    }

    @Test
    fun `destination write failure or zero free space preserves original and cleans temp`() = runTest {
        val failingStream = object : OutputStream() {
            override fun write(b: Int) {
                throw IOException("ENOSPC: No space left on device")
            }
        }
        val manager = PdfSaveManager(
            tempFileManager = tempFileManager,
            openDestination = { failingStream },
            openSourceStream = { originalPdfFile.inputStream() },
            validator = headerAndEofValidator
        )

        val result = manager.saveCopyFromUri(
            sourceUri = Uri.parse("content://docs/original.pdf"),
            destinationUri = Uri.parse("content://docs/full_disk.pdf")
        )

        assertTrue(result is PdfSaveResult.Failure)
        assertEquals(PdfErrorKind.CANNOT_WRITE_DESTINATION, (result as PdfSaveResult.Failure).errorKind)
        assertEquals(0L, tempFileManager.currentTempBytes())
        assertTrue("Original PDF must remain intact", originalPdfFile.readBytes().contentEquals(minimalValidPdfBytes))
    }

    @Test
    fun `revoked source URI fails with PERMISSION_LOST and leaves original intact`() = runTest {
        val manager = PdfSaveManager(
            tempFileManager = tempFileManager,
            openDestination = { ByteArrayOutputStream() },
            openSourceStream = { throw SecurityException("Source URI permission revoked") },
            validator = headerAndEofValidator
        )

        val result = manager.saveCopyFromUri(
            sourceUri = Uri.parse("content://docs/revoked.pdf"),
            destinationUri = Uri.parse("content://docs/copy.pdf")
        )

        assertTrue(result is PdfSaveResult.Failure)
        assertEquals(PdfErrorKind.PERMISSION_LOST, (result as PdfSaveResult.Failure).errorKind)
        assertEquals(0L, tempFileManager.currentTempBytes())
        assertTrue(originalPdfFile.readBytes().contentEquals(minimalValidPdfBytes))
    }

    @Test
    fun `revoked destination URI fails with PERMISSION_LOST`() = runTest {
        val manager = PdfSaveManager(
            tempFileManager = tempFileManager,
            openDestination = { throw SecurityException("Destination URI permission revoked") },
            openSourceStream = { originalPdfFile.inputStream() },
            validator = headerAndEofValidator
        )

        val result = manager.saveCopyFromUri(
            sourceUri = Uri.parse("content://docs/original.pdf"),
            destinationUri = Uri.parse("content://docs/revoked_dest.pdf")
        )

        assertTrue(result is PdfSaveResult.Failure)
        assertEquals(PdfErrorKind.PERMISSION_LOST, (result as PdfSaveResult.Failure).errorKind)
        assertEquals(0L, tempFileManager.currentTempBytes())
    }

    @Test
    fun `corrupted staged output is rejected before touching destination`() = runTest {
        var destinationOpened = false
        val manager = PdfSaveManager(
            tempFileManager = tempFileManager,
            openDestination = {
                destinationOpened = true
                ByteArrayOutputStream()
            },
            openSourceStream = { "NOT_A_PDF".byteInputStream() },
            validator = headerAndEofValidator
        )

        val result = manager.saveCopyFromUri(
            sourceUri = Uri.parse("content://docs/corrupt.pdf"),
            destinationUri = Uri.parse("content://docs/copy.pdf")
        )

        assertTrue(result is PdfSaveResult.Failure)
        assertEquals(false, destinationOpened)
        assertEquals(0L, tempFileManager.currentTempBytes())
    }

    @Test
    fun `cancellation midway deletes temporary staging file`() = runTest {
        val manager = PdfSaveManager(
            tempFileManager = tempFileManager,
            openDestination = { ByteArrayOutputStream() },
            openSourceStream = { originalPdfFile.inputStream() },
            validator = headerAndEofValidator
        )

        val job = launch {
            manager.saveWithStagedWriter(Uri.parse("content://docs/cancelled.pdf")) { staging ->
                staging.writeBytes(minimalValidPdfBytes)
                cancel(CancellationException("User cancelled save"))
            }
        }
        job.join()

        assertEquals(0L, tempFileManager.currentTempBytes())
        assertTrue(originalPdfFile.readBytes().contentEquals(minimalValidPdfBytes))
    }

    @Test
    fun `temporary file manager crash recovery clears orphaned files`() = runTest {
        val orphan1 = tempFileManager.createTempFile("orphan_", ".pdf").apply {
            writeBytes(minimalValidPdfBytes)
        }
        val orphan2 = tempFileManager.createTempFile("orphan_", ".pdf").apply {
            writeBytes(minimalValidPdfBytes)
        }
        assertTrue(orphan1.exists() && orphan2.exists())

        val cleaned = tempFileManager.cleanupAll()
        assertEquals(2, cleaned)
        assertEquals(0L, tempFileManager.currentTempBytes())
    }
}
