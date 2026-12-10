package com.example.paperleaf.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.paperleaf.AppContainer
import com.example.paperleaf.data.LocalSpace
import com.example.paperleaf.data.LocalSpacesRepository
import com.example.paperleaf.data.RecentDocument
import com.example.paperleaf.data.RecentDocumentsRepository
import com.example.paperleaf.pdf.PdfCapabilities
import com.example.paperleaf.pdf.PdfCapabilityDetector
import com.example.paperleaf.security.DocumentCapabilities
import com.example.paperleaf.security.LocalFileActions
import com.example.paperleaf.security.LocalFileMutationResult
import com.example.paperleaf.security.UriPermissionGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class HomeLibraryTab {
    RECENTS,
    STARRED,
    SPACES
}

data class HomeUiState(
    val recents: List<RecentDocument> = emptyList(),
    val starred: List<RecentDocument> = emptyList(),
    val spaces: List<LocalSpace> = emptyList(),
    val selectedTab: HomeLibraryTab = HomeLibraryTab.RECENTS,
    val prunedCountNotice: Int = 0,
    val statusMessage: String? = null,
    val capabilities: PdfCapabilities = PdfCapabilityDetector.detect(),
    val isRefreshingRecents: Boolean = false
)

class HomeVM(
    private val recentsRepository: RecentDocumentsRepository,
    private val permissionGuard: UriPermissionGuard,
    private val capabilitiesProvider: () -> PdfCapabilities = { PdfCapabilityDetector.detect() },
    private val spacesRepository: LocalSpacesRepository? = null,
    private val localFileActions: LocalFileActions? = null
) : ViewModel() {

    private val prunedNotice = MutableStateFlow(0)
    private val refreshing = MutableStateFlow(false)
    private val selectedTab = MutableStateFlow(HomeLibraryTab.RECENTS)
    private val statusMessage = MutableStateFlow<String?>(null)

    /**
     * Flips to `true` as soon as the initial local recents and spaces DataStore snapshot arrives
     * so the launch loading screen transitions immediately without any artificial delay.
     */
    val isInitialDataLoaded: StateFlow<Boolean> = combine(
        recentsRepository.recents,
        spacesRepository?.spaces ?: flowOf(emptyList())
    ) { _, _ -> true }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = false
    )

    val uiState: StateFlow<HomeUiState> = combine(
        recentsRepository.recents,
        spacesRepository?.spaces ?: flowOf(emptyList()),
        selectedTab,
        prunedNotice,
        combine(refreshing, statusMessage) { r, s -> r to s }
    ) { recents, spaces, tab, pruned, (isRefreshing, msg) ->
        HomeUiState(
            recents = recents,
            starred = recents.filter { it.isStarred },
            spaces = spaces,
            selectedTab = tab,
            prunedCountNotice = pruned,
            statusMessage = msg,
            capabilities = capabilitiesProvider(),
            isRefreshingRecents = isRefreshing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(capabilities = capabilitiesProvider())
    )

    fun selectTab(tab: HomeLibraryTab) {
        selectedTab.value = tab
    }

    fun dismissStatusMessage() {
        statusMessage.value = null
    }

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

    fun toggleStar(doc: RecentDocument) {
        viewModelScope.launch(Dispatchers.IO) {
            val nowStarred = recentsRepository.toggleStar(doc.uriString)
            statusMessage.value = if (nowStarred) {
                "Starred \"${doc.displayName}\" locally (file unchanged)."
            } else {
                "Removed star from \"${doc.displayName}\"."
            }
        }
    }

    fun removeRecent(doc: RecentDocument) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { Uri.parse(doc.uriString) }.getOrNull()?.let { uri ->
                if (doc.hasPersistedGrant) {
                    permissionGuard.releaseAccess(uri)
                }
            }
            recentsRepository.remove(doc.uriString)
            statusMessage.value = "Removed \"${doc.displayName}\" from Recents (PDF file untouched)."
        }
    }

    fun inspectFileCapabilities(doc: RecentDocument): DocumentCapabilities {
        val actions = localFileActions ?: return DocumentCapabilities()
        val uri = runCatching { Uri.parse(doc.uriString) }.getOrNull() ?: return DocumentCapabilities()
        return actions.inspectCapabilities(uri)
    }

    fun renameDocument(doc: RecentDocument, newName: String) {
        val actions = localFileActions ?: run {
            statusMessage.value = "File rename is unavailable."
            return
        }
        val uri = runCatching { Uri.parse(doc.uriString) }.getOrNull() ?: return
        viewModelScope.launch(Dispatchers.IO) {
            when (val res = actions.renameDocument(uri, newName)) {
                is LocalFileMutationResult.Renamed -> {
                    recentsRepository.updateRenamedEntry(
                        oldUriString = doc.uriString,
                        newUriString = res.newUri.toString(),
                        newDisplayName = res.newDisplayName
                    )
                    statusMessage.value = "Renamed to \"${res.newDisplayName}\"."
                }
                is LocalFileMutationResult.Failure -> {
                    statusMessage.value = res.reason
                }
                LocalFileMutationResult.Deleted -> Unit
            }
        }
    }

    fun deleteDocumentPermanently(doc: RecentDocument) {
        val actions = localFileActions ?: run {
            statusMessage.value = "File delete is unavailable."
            return
        }
        val uri = runCatching { Uri.parse(doc.uriString) }.getOrNull() ?: return
        viewModelScope.launch(Dispatchers.IO) {
            when (val res = actions.deleteDocument(uri)) {
                is LocalFileMutationResult.Deleted -> {
                    recentsRepository.remove(doc.uriString)
                    statusMessage.value = "Permanently deleted \"${doc.displayName}\"."
                }
                is LocalFileMutationResult.Failure -> {
                    statusMessage.value = res.reason
                }
                is LocalFileMutationResult.Renamed -> Unit
            }
        }
    }

    fun createSpace(title: String, notes: String = "") {
        val repo = spacesRepository ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val created = repo.createSpace(title, notes)
            statusMessage.value = "Created local collection \"${created.title}\"."
        }
    }

    fun updateSpace(spaceId: String, title: String, notes: String) {
        val repo = spacesRepository ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.updateSpace(spaceId, title, notes)
            statusMessage.value = "Updated collection."
        }
    }

    fun addDocumentToSpace(spaceId: String, doc: RecentDocument) {
        val repo = spacesRepository ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.addMember(spaceId, doc.uriString, doc.displayName)
            statusMessage.value = "Added \"${doc.displayName}\" to collection."
        }
    }

    fun removeDocumentFromSpace(spaceId: String, uriString: String) {
        val repo = spacesRepository ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.removeMember(spaceId, uriString)
            statusMessage.value = "Removed document from collection (PDF file untouched)."
        }
    }

    fun moveSpaceMember(spaceId: String, fromIndex: Int, toIndex: Int) {
        val repo = spacesRepository ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.moveMember(spaceId, fromIndex, toIndex)
        }
    }

    fun deleteSpace(spaceId: String) {
        val repo = spacesRepository ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteSpace(spaceId)
            statusMessage.value = "Deleted local collection (PDF files untouched)."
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
                permissionGuard = container.uriPermissionGuard,
                spacesRepository = container.localSpacesRepository,
                localFileActions = container.localFileActions
            ) as T
        }
    }
}
