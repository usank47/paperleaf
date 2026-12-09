package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.paperleaf.PaperleafApplication
import com.example.paperleaf.ui.PaperleafApp

/**
 * Single-activity host extending [AppCompatActivity] as required by AndroidX PDF fragments
 * (`PdfViewerFragment` / `EditablePdfViewerFragment`), with edge-to-edge layout and
 * `ACTION_VIEW` ("Open with") PDF intent support.
 */
class MainActivity : AppCompatActivity() {

    private var incomingPdfUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            extractPdfUri(intent)?.let { incomingPdfUri = it }
        }

        val appContainer = (application as PaperleafApplication).container
        setContent {
            PaperleafApp(
                container = appContainer,
                incomingUri = incomingPdfUri,
                onIncomingUriConsumed = { incomingPdfUri = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractPdfUri(intent)?.let { incomingPdfUri = it }
    }

    private fun extractPdfUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.takeIf { it.scheme == "content" }
            else -> null
        }
    }
}
