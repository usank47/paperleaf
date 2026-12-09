package com.example.paperleaf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.paperleaf.data.SamplePdfProvider
import com.example.paperleaf.security.UriPermissionGuard
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SamplePdfProviderTest {

    @Test
    fun `generated sample PDF has valid PDF 1_4 structure, mixed portrait and landscape pages, and accurate xref offsets`() {
        val bytes = SamplePdfProvider.buildSamplePdfBytes()
        val text = String(bytes, Charsets.US_ASCII)

        assertTrue("Must begin with %PDF-1.4 header", text.startsWith("%PDF-1.4\n"))
        assertTrue("Must end with %%EOF marker", text.trimEnd().endsWith("%%EOF"))
        assertTrue("Must contain 5 pages", text.contains("/Count 5"))
        assertTrue("Must include portrait MediaBox", text.contains("/MediaBox [0 0 612 792]"))
        assertTrue("Must include landscape MediaBox", text.contains("/MediaBox [0 0 792 612]"))

        // Verify startxref points cleanly to the "xref" section
        val startXrefMatch = Regex("startxref\\n(\\d+)\\n%%EOF").find(text)
        assertTrue("startxref offset must exist", startXrefMatch != null)
        val xrefOffset = startXrefMatch!!.groupValues[1].toInt()
        assertTrue(
            "Byte offset $xrefOffset must point directly to xref table",
            text.substring(xrefOffset).startsWith("xref\n")
        )

        // Verify every object entry in the xref table points to its exact "N 0 obj" header
        val xrefLines = text.substring(xrefOffset).lines().drop(3).take(13)
        xrefLines.forEachIndexed { index, line ->
            val objNumber = index + 1
            val byteOffset = line.substring(0, 10).toInt()
            assertTrue(
                "Object $objNumber offset $byteOffset must point to '$objNumber 0 obj'",
                text.substring(byteOffset).startsWith("$objNumber 0 obj")
            )
        }
    }

    @Test
    fun `sample PDF resolves via FileProvider content URI and passes UriPermissionGuard metadata check`() = runTest {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uri = SamplePdfProvider.getOrCreateSampleUri(context)

        assertEquals("content", uri.scheme)
        assertTrue(uri.authority!!.endsWith(".fileprovider"))

        val guard = UriPermissionGuard(context)
        val meta = guard.inspectMetadata(uri)
        assertTrue("Sample PDF URI must be readable via ContentResolver", meta.isReadable)
        assertEquals(SamplePdfProvider.SAMPLE_FILE_NAME, meta.displayName)
        assertTrue("Sample PDF size must be > 500 bytes", (meta.sizeBytes ?: 0L) > 500L)
    }
}
