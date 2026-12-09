package com.example.paperleaf.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.paperleaf.AppContainer
import com.example.paperleaf.data.RecentDocument
import com.example.paperleaf.data.RecentDocumentsRepository
import com.example.paperleaf.pdf.PdfCapabilities
import com.example.paperleaf.pdf.PdfCapabilityDetector
import com.example.paperleaf.security.UriPermissionGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HomeUiState(
    val recents: List<RecentDocument> = emptyList(),
    val prunedCountNotice: Int = 0,
    val capabilities: PdfCapabilities = PdfCapabilityDetector.detect(),
    val isRefreshingRecents: Boolean = false
)

class HomeVM(
    private val recentsRepository: RecentDocumentsRepository,
    private val permissionGuard: UriPermissionGuard,
    private val capabilitiesProvider: () -> PdfCapabilities = { PdfCapabilityDetector.detect() }
) : ViewModel() {

    private val prunedNotice = MutableStateFlow(0)
    private val refreshing = MutableStateFlow(false)

    val uiState: StateFlow<HomeUiState> = combine(
        recentsRepository.recents,
        prunedNotice,
        refreshing
    ) { recents, pruned, isRefreshing ->
        HomeUiState(
            recents = recents,
            prunedCountNotice = pruned,
            capabilities = capabilitiesProvider(),
            isRefreshingRecents = isRefreshing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(capabilities = capabilitiesProvider())
    )

    fun refreshAndPruneRecents() {
        viewModelScope.launch {
            refreshing.value = true
            try {
                val removed = withContext(Dispatchers.IO) {
                    recentsRepository.pruneInaccessible { doc ->
                        val uri = runCatching { Uri.parse(doc.uriString) }.getOrNull() ?: return@pruneInaccessible false
                        permissionGuard.isAccessibleNow(uri)
                    }
                }
                if (removed > 0) {
                    prunedNotice.value = removed
                }
            } finally {
                refreshing.value = false
            }
        }
    }

    fun dismissPrunedNotice() {
        prunedNotice.value = 0
    }

    fun removeRecent(doc: RecentDocument) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { Uri.parse(doc.uriString) }.getOrNull()?.let { uri ->
                if (doc.hasPersistedGrant) {
                    permissionGuard.releaseAccess(uri)
                }
            }
            recentsRepository.remove(doc.uriString)
        }
    }

    fun canShare(doc: RecentDocument): Boolean {
        val uri = runCatching { Uri.parse(doc.uriString) }.getOrNull() ?: return false
        return permissionGuard.isAccessibleNow(uri)
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeVM(
                recentsRepository = container.recentDocumentsRepository,
                permissionGuard = container.uriPermissionGuard
            ) as T
        }
    }
}
