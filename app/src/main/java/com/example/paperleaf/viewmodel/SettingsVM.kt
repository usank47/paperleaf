package com.example.paperleaf.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.paperleaf.AppContainer
import com.example.paperleaf.data.PageFitMode
import com.example.paperleaf.data.RecentDocumentsRepository
import com.example.paperleaf.data.ThemeMode
import com.example.paperleaf.data.UserPreferences
import com.example.paperleaf.data.UserPreferencesRepository
import com.example.paperleaf.pdf.CapabilityEntry
import com.example.paperleaf.pdf.PdfCapabilities
import com.example.paperleaf.pdf.PdfCapabilityDetector
import com.example.paperleaf.pdf.PdfRenderCache
import com.example.paperleaf.security.TemporaryFileManager
import com.example.paperleaf.util.AppApkExporter
import com.example.paperleaf.util.Formatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class OpenSourceLicenseItem(
    val name: String,
    val version: String,
    val license: String,
    val purpose: String,
    val homepage: String
)

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val capabilities: PdfCapabilities = PdfCapabilityDetector.detect(),
    val capabilityMatrix: List<CapabilityEntry> = PdfCapabilityDetector.detect().toMatrix(),
    val tempCacheBytes: Long = 0L,
    val isExportingApk: Boolean = false,
    val statusMessage: String? = null,
    val licenses: List<OpenSourceLicenseItem> = DEFAULT_LICENSES
) {
    companion object {
        val DEFAULT_LICENSES = listOf(
            OpenSourceLicenseItem(
                name = "AndroidX PDF (pdf-viewer, pdf-viewer-fragment, pdf-document-service, pdf-ink)",
                version = "1.0.0-beta01",
                license = "Apache License 2.0",
                purpose = "Sandboxed PDF parsing, rendering, text search, selection, forms, and ink annotations",
                homepage = "https://developer.android.com/jetpack/androidx/releases/pdf"
            ),
            OpenSourceLicenseItem(
                name = "Jetpack Compose & Material 3",
                version = "BOM 2024.09.00",
                license = "Apache License 2.0",
                purpose = "Native declarative Material 3 user interface",
                homepage = "https://developer.android.com/jetpack/compose"
            ),
            OpenSourceLicenseItem(
                name = "AndroidX Navigation Compose",
                version = "2.8.9",
                license = "Apache License 2.0",
                purpose = "Single-activity type-safe screen navigation",
                homepage = "https://developer.android.com/jetpack/androidx/releases/navigation"
            ),
            OpenSourceLicenseItem(
                name = "AndroidX Preferences DataStore",
                version = "1.1.7",
                license = "Apache License 2.0",
                purpose = "Lightweight local persistence for preferences, recents metadata, and bookmarks",
                homepage = "https://developer.android.com/topic/libraries/architecture/datastore"
            ),
            OpenSourceLicenseItem(
                name = "AndroidX AppCompat, Fragment & Core KTX",
                version = "1.7.1 / 1.8.6 / 1.18.0",
                license = "Apache License 2.0",
                purpose = "Lifecycle, Fragment hosting for AndroidX PDF fragments, and edge-to-edge support",
                homepage = "https://developer.android.com/jetpack/androidx"
            ),
            OpenSourceLicenseItem(
                name = "Kotlinx Coroutines",
                version = "1.10.2",
                license = "Apache License 2.0",
                purpose = "Structured asynchronous background PDF loading, rendering, and search",
                homepage = "https://github.com/Kotlin/kotlinx.coroutines"
            ),
            OpenSourceLicenseItem(
                name = "Kotlinx Serialization JSON",
                version = "1.8.1",
                license = "Apache License 2.0",
                purpose = "Compact local serialization of recent metadata and user bookmarks",
                homepage = "https://github.com/Kotlin/kotlinx.serialization"
            ),
            OpenSourceLicenseItem(
                name = "Apache PDFBox-Android (TomRoush)",
                version = "2.0.27.0",
                license = "Apache License 2.0",
                purpose = "Offline page organizer, merge/split, compression, AES encryption, fallback text search, reflow, and content-stream editing",
                homepage = "https://github.com/TomRoush/PdfBox-Android"
            ),
            OpenSourceLicenseItem(
                name = "AndroidX CameraX",
                version = "1.5.0",
                license = "Apache License 2.0",
                purpose = "Offline camera document scanning preview and capture",
                homepage = "https://developer.android.com/training/camerax"
            ),
            OpenSourceLicenseItem(
                name = "ML Kit Text Recognition (Bundled Latin Model)",
                version = "16.0.1",
                license = "Google APIs Terms of Service (Offline On-Device)",
                purpose = "On-device optical character recognition for searchable PDFs without network calls",
                homepage = "https://developers.google.com/ml-kit/vision/text-recognition"
            )
        )
    }
}

class SettingsVM(
    private val preferencesRepository: UserPreferencesRepository,
    private val recentsRepository: RecentDocumentsRepository,
    private val temporaryFileManager: TemporaryFileManager,
    private val renderCache: PdfRenderCache,
    private val appApkExporter: AppApkExporter? = null,
    private val capabilitiesProvider: () -> PdfCapabilities = { PdfCapabilityDetector.detect() }
) : ViewModel() {

    private val tempBytes = MutableStateFlow(0L)
    private val isExportingApk = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    /**
     * Emits `null` until DataStore delivers the real persisted theme, then stays hot across
     * Activity recreations so `AppCompatDelegate.setDefaultNightMode` never oscillates.
     */
    val loadedThemeMode: StateFlow<ThemeMode?> = preferencesRepository.preferences
        .map { it.themeMode }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferences,
        tempBytes,
        isExportingApk,
        statusMessage
    ) { prefs, bytes, exportingApk, msg ->
        val caps = capabilitiesProvider()
        SettingsUiState(
            preferences = prefs,
            capabilities = caps,
            capabilityMatrix = caps.toMatrix(),
            tempCacheBytes = bytes,
            isExportingApk = exportingApk,
            statusMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(
            capabilities = capabilitiesProvider(),
            capabilityMatrix = capabilitiesProvider().toMatrix()
        )
    )

    init {
        refreshTempCacheSize()
    }

    fun refreshTempCacheSize() {
        viewModelScope.launch {
            tempBytes.value = temporaryFileManager.currentTempBytes()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDefaultPageFit(fit: PageFitMode) {
        viewModelScope.launch { preferencesRepository.setDefaultPageFit(fit) }
    }

    fun setKeepScreenAwake(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setKeepScreenAwake(enabled) }
    }

    fun setRememberReadingPosition(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setRememberReadingPosition(enabled) }
    }

    fun setAnnotationAuthorName(name: String) {
        viewModelScope.launch {
            preferencesRepository.setAnnotationAuthorName(name)
            statusMessage.value = if (name.isBlank()) {
                "Cleared local annotation author name."
            } else {
                "Saved local annotation author: ${name.trim()}"
            }
        }
    }

    fun setFormSuggestionsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setFormSuggestionsEnabled(enabled) }
    }

    fun clearFormSuggestions() {
        viewModelScope.launch {
            preferencesRepository.clearFormSuggestions()
            statusMessage.value = "Cleared saved local form word suggestions."
        }
    }

    fun setRelatedFileSuggestionsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setRelatedFileSuggestionsEnabled(enabled) }
    }

    fun setPreferredOcrLanguage(option: com.example.paperleaf.pdf.OcrLanguageOption) {
        if (!option.isBundledOffline) {
            statusMessage.value = option.availabilityNote
            return
        }
        viewModelScope.launch {
            preferencesRepository.setPreferredOcrLanguage(option)
            statusMessage.value = "Offline OCR language set to ${option.displayName}."
        }
    }

    fun clearRecents() {
        viewModelScope.launch {
            recentsRepository.clearAll()
            statusMessage.value = "Recent documents cleared."
        }
    }

    fun clearTemporaryCache() {
        viewModelScope.launch {
            temporaryFileManager.cleanupAll()
            renderCache.clear()
            refreshTempCacheSize()
            statusMessage.value = "Temporary files cleared."
        }
    }

    fun prepareApkForSharing(onReady: (Uri, String) -> Unit) {
        val exporter = appApkExporter ?: run {
            statusMessage.value = "APK export is unavailable in this configuration."
            return
        }
        if (isExportingApk.value) return
        viewModelScope.launch {
            isExportingApk.value = true
            exporter.prepareShareableApk().fold(
                onSuccess = { result ->
                    isExportingApk.value = false
                    refreshTempCacheSize()
                    if (result.hasSplitApks) {
                        statusMessage.value = "Prepared base APK (${Formatters.formatFileSize(result.bytesWritten) ?: ""}). Note: split APKs installed via App Bundle may not install standalone on other devices."
                    }
                    onReady(result.contentUri, result.fileName)
                },
                onFailure = { err ->
                    isExportingApk.value = false
                    statusMessage.value = err.message ?: "Could not prepare APK for sharing."
                }
            )
        }
    }

    fun saveApkToDevice(destinationUri: Uri) {
        val exporter = appApkExporter ?: run {
            statusMessage.value = "APK export is unavailable in this configuration."
            return
        }
        if (isExportingApk.value) return
        viewModelScope.launch {
            isExportingApk.value = true
            exporter.saveApkToUri(destinationUri).fold(
                onSuccess = { summary ->
                    isExportingApk.value = false
                    val sizeLabel = Formatters.formatFileSize(summary.bytesWritten) ?: "${summary.bytesWritten} B"
                    statusMessage.value = if (summary.hasSplitApks) {
                        "Saved base APK (${summary.fileName}, $sizeLabel). Note: device uses split APKs."
                    } else {
                        "Saved ${summary.fileName} ($sizeLabel) to device storage."
                    }
                },
                onFailure = { err ->
                    isExportingApk.value = false
                    statusMessage.value = err.message ?: "Could not save APK to device."
                }
            )
        }
    }

    fun dismissStatusMessage() {
        statusMessage.value = null
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsVM(
                preferencesRepository = container.userPreferencesRepository,
                recentsRepository = container.recentDocumentsRepository,
                temporaryFileManager = container.temporaryFileManager,
                renderCache = container.pdfRenderCache,
                appApkExporter = container.appApkExporter
            ) as T
        }
    }
}
