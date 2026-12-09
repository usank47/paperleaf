package com.example.paperleaf

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.example.paperleaf.data.BookmarksRepository
import com.example.paperleaf.data.RecentDocumentsRepository
import com.example.paperleaf.data.UserPreferencesRepository
import com.example.paperleaf.pdf.AndroidXPdfEngine
import com.example.paperleaf.pdf.CompositePdfEngine
import com.example.paperleaf.pdf.NativePdfEngine
import com.example.paperleaf.pdf.OcrPdfProcessor
import com.example.paperleaf.pdf.PdfBoxDocumentProcessor
import com.example.paperleaf.pdf.PdfBoxTextExtractor
import com.example.paperleaf.pdf.PdfCapabilityDetector
import com.example.paperleaf.pdf.PdfContentEditor
import com.example.paperleaf.pdf.PdfDocumentProcessor
import com.example.paperleaf.pdf.PdfEngine
import com.example.paperleaf.pdf.PdfRenderCache
import com.example.paperleaf.pdf.PdfSaveManager
import com.example.paperleaf.pdf.ReadAloudController
import com.example.paperleaf.security.SandboxedPdfLoader
import com.example.paperleaf.security.TemporaryFileManager
import com.example.paperleaf.security.UriPermissionGuard
import com.example.paperleaf.util.AppApkExporter
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val Context.paperleafDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "paperleaf_local_store"
)

/**
 * Manual dependency injection container for Paperleaf.
 * Keeps startup lightweight without Hilt/Dagger code generation overhead and avoids retaining
 * Activity contexts anywhere in long-lived components.
 */
class AppContainer(appContext: Context) {
    private val context = appContext.applicationContext

    val temporaryFileManager: TemporaryFileManager = TemporaryFileManager(context)
    val uriPermissionGuard: UriPermissionGuard = UriPermissionGuard(context)
    val sandboxedPdfLoader: SandboxedPdfLoader = SandboxedPdfLoader(context)
    val pdfRenderCache: PdfRenderCache = PdfRenderCache(PdfRenderCache.DEFAULT_MAX_BYTES)
    val pdfBoxTextExtractor: PdfBoxTextExtractor = PdfBoxTextExtractor(context)

    val nativePdfEngine: PdfEngine = NativePdfEngine(
        context = context,
        tempFileManager = temporaryFileManager,
        textExtractor = pdfBoxTextExtractor
    )

    val androidXPdfEngine: PdfEngine = AndroidXPdfEngine(
        sandboxedLoader = sandboxedPdfLoader
    )

    val pdfEngine: PdfEngine = CompositePdfEngine(
        capabilitiesProvider = { PdfCapabilityDetector.detect() },
        androidXEngine = androidXPdfEngine,
        nativeEngine = nativePdfEngine
    )

    val pdfSaveManager: PdfSaveManager = PdfSaveManager(
        context = context,
        tempFileManager = temporaryFileManager
    )

    val pdfDocumentProcessor: PdfDocumentProcessor = PdfBoxDocumentProcessor(
        context = context,
        saveManager = pdfSaveManager,
        tempFileManager = temporaryFileManager
    )

    val pdfContentEditor: PdfContentEditor = PdfContentEditor(
        context = context,
        saveManager = pdfSaveManager
    )

    val ocrPdfProcessor: OcrPdfProcessor = OcrPdfProcessor(
        context = context,
        saveManager = pdfSaveManager,
        tempFileManager = temporaryFileManager
    )

    val readAloudController: ReadAloudController = ReadAloudController(context)

    val appApkExporter: AppApkExporter = AppApkExporter(
        context = context,
        temporaryFileManager = temporaryFileManager
    )

    val userPreferencesRepository: UserPreferencesRepository =
        UserPreferencesRepository(context.paperleafDataStore)

    val recentDocumentsRepository: RecentDocumentsRepository =
        RecentDocumentsRepository(context.paperleafDataStore)

    val bookmarksRepository: BookmarksRepository =
        BookmarksRepository(context.paperleafDataStore)
}

class PaperleafApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        container = AppContainer(this)

        // Crash-recovery hygiene: clear any orphaned staging files left by an unexpected process kill.
        applicationScope.launch {
            container.temporaryFileManager.cleanupAll()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!::container.isInitialized) return
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> container.pdfRenderCache.clear()
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> container.pdfRenderCache.trimMemory()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (::container.isInitialized) {
            container.pdfRenderCache.clear()
        }
    }
}
