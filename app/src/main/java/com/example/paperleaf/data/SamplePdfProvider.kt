package com.example.paperleaf.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Generates and caches an original, non-copyrighted 5-page PDF 1.4 sample document
 * (including mixed portrait and landscape pages and searchable embedded text) and serves it
 * through Paperleaf's [FileProvider] as a genuine `content://` URI.
 */
object SamplePdfProvider {

    const val SAMPLE_DIR_NAME = "paperleaf_samples"
    const val SAMPLE_FILE_NAME = "Paperleaf_Sample_Guide.pdf"

    suspend fun getOrCreateSampleFile(cacheRoot: File): File = withContext(Dispatchers.IO) {
        val dir = File(cacheRoot, SAMPLE_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
        val file = File(dir, SAMPLE_FILE_NAME)
        if (!file.exists() || file.length() < 512L) {
            file.writeBytes(buildSamplePdfBytes())
        }
        file
    }

    suspend fun getOrCreateSampleUri(context: Context): Uri {
        val file = getOrCreateSampleFile(context.cacheDir)
        val authority = "${context.packageName}.fileprovider"
        return FileProvider.getUriForFile(context, authority, file)
    }

    /**
     * Produces a standards-compliant 5-page PDF 1.4 document with accurate byte offsets in the
     * xref table, standard Type1 Helvetica font, embedded searchable text, and mixed portrait
     * (612x792) and landscape (792x612) pages.
     */
    fun buildSamplePdfBytes(): ByteArray {
        data class PageSpec(
            val width: Int,
            val height: Int,
            val title: String,
            val lines: List<String>
        )

        val pages = listOf(
            PageSpec(
                width = 612,
                height = 792,
                title = "Paperleaf Sample Document",
                lines = listOf(
                    "Page 1 of 5 - Welcome to Paperleaf",
                    "Paperleaf is a lightweight, completely offline Android PDF reader and editor.",
                    "Try pinch-to-zoom, double-tap zoom, vertical scrolling, and tapping to hide toolbars.",
                    "Tap the page indicator below to jump directly to any page or browse lazy thumbnails.",
                    "Zero accounts, zero network permissions, and strict original-file preservation."
                )
            ),
            PageSpec(
                width = 612,
                height = 792,
                title = "Offline Architecture & Security",
                lines = listOf(
                    "Page 2 of 5 - Security & Privacy Highlights",
                    "Untrusted PDFs are isolated via AndroidX SandboxedPdfLoader on supported devices.",
                    "Older Android 9 to 12 devices fall back smoothly to Android platform PdfRenderer.",
                    "Paperleaf never executes PDF JavaScript and never logs or persists PDF passwords.",
                    "Temporary working files live under private app cache and are purged automatically."
                )
            ),
            PageSpec(
                width = 792,
                height = 612,
                title = "Mixed Orientation Landscape Page",
                lines = listOf(
                    "Page 3 of 5 - Landscape Layout Test (792 x 612 pt)",
                    "This page uses landscape dimensions to verify mixed portrait and landscape handling.",
                    "Notice how Paperleaf preserves each page's true aspect ratio without stretching.",
                    "Try rotating your device or zooming in to verify crisp rendering and bounded memory."
                )
            ),
            PageSpec(
                width = 612,
                height = 792,
                title = "Search, Bookmarks & Resume",
                lines = listOf(
                    "Page 4 of 5 - Navigation & Organization",
                    "Use the Search icon on Android 12+ (SDK Ext 13+) to search keywords like Paperleaf.",
                    "Tap the Bookmark icon in the top bar to save this page with an optional note.",
                    "Open the overflow menu to inspect Bookmarks & Outline or view Document Information.",
                    "Paperleaf remembers your reading position locally in Preferences DataStore."
                )
            ),
            PageSpec(
                width = 612,
                height = 792,
                title = "Annotations & Safe Save As Copy",
                lines = listOf(
                    "Page 5 of 5 - Original Preservation Guarantee",
                    "On Android 12+ with SDK Extension 13+, tap Annotate to use pen, highlighter, and eraser.",
                    "Saving writes to a private staging file, validates PDF integrity, and exports via SAF.",
                    "Your original source PDF is never overwritten or truncated if a save fails.",
                    "End of Paperleaf Sample Guide."
                )
            )
        )

        // Object layout:
        // 1: Catalog
        // 2: Pages
        // 3: Font (Helvetica)
        // For each page i (0..4):
        //   pageObjId    = 4 + i * 2
        //   contentObjId = 5 + i * 2
        val out = ByteArrayOutputStream()
        fun writeAscii(text: String) {
            out.write(text.toByteArray(Charsets.US_ASCII))
        }

        val offsets = mutableListOf<Int>() // index 0 unused (obj 0)
        offsets.add(0)

        writeAscii("%PDF-1.4\n")

        // Obj 1: Catalog
        offsets.add(out.size())
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        // Obj 2: Pages
        val kidRefs = pages.indices.joinToString(" ") { idx -> "${4 + idx * 2} 0 R" }
        offsets.add(out.size())
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [ $kidRefs ] /Count ${pages.size} >>\nendobj\n")

        // Obj 3: Standard Type1 Helvetica Font
        offsets.add(out.size())
        writeAscii("3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n")

        // Page & Content objects
        pages.forEachIndexed { idx, spec ->
            val pageObjId = 4 + idx * 2
            val contentObjId = 5 + idx * 2

            offsets.add(out.size())
            writeAscii(
                "$pageObjId 0 obj\n" +
                    "<< /Type /Page /Parent 2 0 R " +
                    "/MediaBox [0 0 ${spec.width} ${spec.height}] " +
                    "/Resources << /Font << /F1 3 0 R >> >> " +
                    "/Contents $contentObjId 0 R >>\n" +
                    "endobj\n"
            )

            val streamBuilder = StringBuilder()
            // Subtle forest-green header bar on each page
            streamBuilder.append("0.176 0.416 0.310 rg\n")
            streamBuilder.append("48 ${spec.height - 84} ${spec.width - 96} 4 re f\n")
            streamBuilder.append("0.10 0.12 0.10 rg\n")
            streamBuilder.append("BT\n/F1 20 Tf\n48 ${spec.height - 68} Td\n")
            streamBuilder.append("(${escapePdfText(spec.title)}) Tj\nET\n")

            var yPos = spec.height - 120
            spec.lines.forEach { line ->
                streamBuilder.append("BT\n/F1 12 Tf\n48 $yPos Td\n")
                streamBuilder.append("(${escapePdfText(line)}) Tj\nET\n")
                yPos -= 24
            }

            // Footer page number
            streamBuilder.append("0.35 0.38 0.36 rg\n")
            streamBuilder.append("BT\n/F1 10 Tf\n48 36 Td\n")
            streamBuilder.append("(Paperleaf Offline Sample - Page ${idx + 1} / ${pages.size}) Tj\nET\n")

            val streamBytes = streamBuilder.toString().toByteArray(Charsets.US_ASCII)
            offsets.add(out.size())
            writeAscii("$contentObjId 0 obj\n<< /Length ${streamBytes.size} >>\nstream\n")
            out.write(streamBytes)
            writeAscii("\nendstream\nendobj\n")
        }

        val xrefOffset = out.size()
        val totalObjects = offsets.size
        writeAscii("xref\n0 $totalObjects\n")
        writeAscii("0000000000 65535 f \n")
        for (i in 1 until totalObjects) {
            writeAscii(String.format("%010d 00000 n \n", offsets[i]))
        }
        writeAscii("trailer\n<< /Size $totalObjects /Root 1 0 R >>\n")
        writeAscii("startxref\n$xrefOffset\n%%EOF\n")

        return out.toByteArray()
    }

    private fun escapePdfText(text: String): String {
        return text
            .replace("\\", "\\\\")
            .replace("(", "\\(")
            .replace(")", "\\)")
    }
}
