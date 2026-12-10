package com.example.paperleaf.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.R
import com.example.paperleaf.data.LocalSpace
import com.example.paperleaf.data.RecentDocument
import com.example.paperleaf.security.DocumentCapabilities
import com.example.paperleaf.ui.components.BentoAnimatedCounter
import com.example.paperleaf.ui.components.BentoBadgeTone
import com.example.paperleaf.ui.components.BentoCard
import com.example.paperleaf.ui.components.BentoFloatingNavDock
import com.example.paperleaf.ui.components.BentoGradientCard
import com.example.paperleaf.ui.components.BentoMotionDefaults
import com.example.paperleaf.ui.components.BentoNavDestination
import com.example.paperleaf.ui.components.BentoPillBadge
import com.example.paperleaf.ui.components.BentoPrimaryPillButton
import com.example.paperleaf.ui.components.BentoProgressBar
import com.example.paperleaf.ui.components.BentoStaggeredEntrance
import com.example.paperleaf.ui.components.BentoTabletNavRail
import com.example.paperleaf.ui.components.BentoTintedIconBox
import com.example.paperleaf.ui.components.bentoPressScale
import com.example.paperleaf.util.Formatters
import com.example.paperleaf.viewmodel.HomeLibraryTab
import com.example.paperleaf.viewmodel.HomeUiState
import com.example.ui.theme.BentoHeroWashEndDark
import com.example.ui.theme.BentoHeroWashEndLight
import com.example.ui.theme.BentoHeroWashStartDark
import com.example.ui.theme.BentoHeroWashStartLight
import com.example.ui.theme.BentoMonoMetricStyle
import com.example.ui.theme.BentoMonoStyle
import com.example.ui.theme.LocalPaperleafDarkTheme
import com.example.ui.theme.bentoCardColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenPdfPicker: () -> Unit,
    onOpenSamplePdf: () -> Unit,
    onOpenRecent: (RecentDocument) -> Unit,
    onShareRecent: (RecentDocument) -> Unit,
    onRemoveRecent: (RecentDocument) -> Unit,
    onOpenTools: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefreshRecents: () -> Unit,
    onDismissPrunedNotice: () -> Unit,
    canShareRecent: (RecentDocument) -> Boolean,
    onOpenImageViewer: () -> Unit = {},
    onOpenScanner: () -> Unit = onOpenTools,
    onMergePdfs: () -> Unit = onOpenTools,
    onSelectTab: (HomeLibraryTab) -> Unit = {},
    onToggleStar: (RecentDocument) -> Unit = {},
    onRenameRecent: (RecentDocument, String) -> Unit = { _, _ -> },
    onDeleteRecent: (RecentDocument) -> Unit = {},
    inspectFileCapabilities: (RecentDocument) -> DocumentCapabilities = { DocumentCapabilities() },
    onCreateSpace: (String, String) -> Unit = { _, _ -> },
    onUpdateSpace: (String, String, String) -> Unit = { _, _, _ -> },
    onAddDocToSpace: (String, RecentDocument) -> Unit = { _, _ -> },
    onRemoveDocFromSpace: (String, String) -> Unit = { _, _ -> },
    onMoveSpaceMember: (String, Int, Int) -> Unit = { _, _, _ -> },
    onDeleteSpace: (String) -> Unit = {},
    onOpenSpaceMemberUri: (String) -> Unit = {},
    onDismissStatus: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val prunedTemplate = stringResource(R.string.home_pruned_notice, state.prunedCountNotice)

    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<RecentDocument?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<RecentDocument?>(null) }
    var addToSpaceTarget by remember { mutableStateOf<RecentDocument?>(null) }
    var showCreateSpaceDialog by remember { mutableStateOf(false) }
    var editSpaceTarget by remember { mutableStateOf<LocalSpace?>(null) }

    val filteredRecents = remember(state.recents, searchQuery) {
        if (searchQuery.isBlank()) state.recents
        else state.recents.filter { it.displayName.contains(searchQuery.trim(), ignoreCase = true) }
    }
    val filteredStarred = remember(state.starred, searchQuery) {
        if (searchQuery.isBlank()) state.starred
        else state.starred.filter { it.displayName.contains(searchQuery.trim(), ignoreCase = true) }
    }
    val filteredSpaces = remember(state.spaces, searchQuery) {
        if (searchQuery.isBlank()) state.spaces
        else state.spaces.filter {
            it.title.contains(searchQuery.trim(), ignoreCase = true) ||
                it.notes.contains(searchQuery.trim(), ignoreCase = true)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshRecents()
    }

    LaunchedEffect(state.prunedCountNotice) {
        if (state.prunedCountNotice > 0) {
            snackbarHostState.showSnackbar(prunedTemplate)
            onDismissPrunedNotice()
        }
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onDismissStatus()
        }
    }

    val handleNavSelect: (BentoNavDestination) -> Unit = { dest ->
        when (dest) {
            BentoNavDestination.LIBRARY -> Unit
            BentoNavDestination.READER -> {
                val latest = state.recents.firstOrNull()
                if (latest != null) onOpenRecent(latest) else onOpenPdfPicker()
            }
            BentoNavDestination.TOOLS -> onOpenTools()
            BentoNavDestination.ORGANIZE -> onOpenTools()
            BentoNavDestination.SETTINGS -> onOpenSettings()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpandedTablet = maxWidth >= 840.dp

        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (isExpandedTablet) {
                BentoTabletNavRail(
                    selected = BentoNavDestination.LIBRARY,
                    onSelect = handleNavSelect,
                    showReaderItem = true,
                    showOrganizeItem = false,
                    modifier = Modifier
                        .statusBarsPadding()
                        .testTag("tablet_navigation_rail")
                )
            }

            Scaffold(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!isExpandedTablet) {
                        BentoFloatingNavDock(
                            selected = BentoNavDestination.LIBRARY,
                            onSelect = handleNavSelect,
                            showReaderItem = true,
                            showOrganizeItem = false
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 820.dp),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 20.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1. Bento Ink Header + Search / Ink-Black Open Pill
                        item(key = "bento_home_header") {
                            BentoStaggeredEntrance(index = 0) {
                                BentoHomeHeader(
                                    searchExpanded = searchExpanded,
                                    searchQuery = searchQuery,
                                    onToggleSearch = {
                                        searchExpanded = !searchExpanded
                                        if (!searchExpanded) searchQuery = ""
                                    },
                                    onSearchQueryChange = { searchQuery = it },
                                    onOpenPdfPicker = onOpenPdfPicker
                                )
                            }
                        }

                        // 2. 2-Column Overview KPI Bento Cards
                        item(key = "overview_kpis") {
                            BentoStaggeredEntrance(index = 1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    BentoOverviewKpiCard(
                                        label = "Recent PDFs",
                                        count = state.recents.size,
                                        badgeText = "Offline",
                                        badgeTone = BentoBadgeTone.EMERALD,
                                        selected = state.selectedTab == HomeLibraryTab.RECENTS,
                                        onClick = { onSelectTab(HomeLibraryTab.RECENTS) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    BentoOverviewKpiCard(
                                        label = "Starred Files",
                                        count = state.starred.size,
                                        badgeText = "Pinned",
                                        badgeTone = BentoBadgeTone.INDIGO,
                                        selected = state.selectedTab == HomeLibraryTab.STARRED,
                                        onClick = { onSelectTab(HomeLibraryTab.STARRED) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        // 3. Quick Actions 5-Tile Bento Card
                        item(key = "quick_actions") {
                            BentoStaggeredEntrance(index = 2) {
                                BentoQuickActionsCard(
                                    onOpenPdfPicker = onOpenPdfPicker,
                                    onOpenSamplePdf = onOpenSamplePdf,
                                    onOpenScanner = onOpenScanner,
                                    onMergePdfs = onMergePdfs,
                                    onOpenImageViewer = onOpenImageViewer,
                                    onOpenAllTools = onOpenTools
                                )
                            }
                        }

                        // 4. Featured Continue Reading Hero Bento Card
                        val showContinueHero = state.recents.isNotEmpty() && searchQuery.isBlank() && state.selectedTab == HomeLibraryTab.RECENTS
                        val heroDoc = if (showContinueHero) state.recents.first() else null
                        if (heroDoc != null) {
                            item(key = "continue_reading_hero") {
                                BentoStaggeredEntrance(index = 3) {
                                    ContinueReadingHeroCard(
                                        document = heroDoc,
                                        onResume = { onOpenRecent(heroDoc) }
                                    )
                                }
                            }
                        }

                        // 5. Segmented Bento Tab Switcher (Recents / Starred / Spaces)
                        item(key = "library_tabs") {
                            BentoStaggeredEntrance(index = 4) {
                                BentoLibraryTabBar(
                                    selectedTab = state.selectedTab,
                                    recentsCount = state.recents.size,
                                    starredCount = state.starred.size,
                                    spacesCount = state.spaces.size,
                                    onSelectTab = onSelectTab
                                )
                            }
                        }

                        // 6. Active Library Section
                        when (state.selectedTab) {
                            HomeLibraryTab.RECENTS -> {
                                val listRecents = if (heroDoc != null) filteredRecents.drop(1) else filteredRecents
                                if (filteredRecents.isEmpty()) {
                                    item(key = "empty_recents") {
                                        EmptyRecentsBentoCard(
                                            isFiltering = searchQuery.isNotBlank(),
                                            onOpenSamplePdf = onOpenSamplePdf,
                                            onOpenPdfPicker = onOpenPdfPicker
                                        )
                                    }
                                } else if (listRecents.isNotEmpty()) {
                                    item(key = "recent_files_group") {
                                        BentoFilesGroupCard(
                                            title = stringResource(R.string.home_recent_section),
                                            documents = listRecents,
                                            canShareRecent = canShareRecent,
                                            inspectFileCapabilities = inspectFileCapabilities,
                                            hasSpaces = state.spaces.isNotEmpty(),
                                            onOpenRecent = onOpenRecent,
                                            onToggleStar = onToggleStar,
                                            onShareRecent = onShareRecent,
                                            onAddToSpace = { addToSpaceTarget = it },
                                            onRename = { doc ->
                                                renameTarget = doc
                                                renameInput = doc.displayName
                                            },
                                            onRemoveRecent = onRemoveRecent,
                                            onDeletePermanently = { deleteTarget = it }
                                        )
                                    }
                                }
                            }

                            HomeLibraryTab.STARRED -> {
                                if (filteredStarred.isEmpty()) {
                                    item(key = "empty_starred") {
                                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                                            Text(
                                                text = if (searchQuery.isNotBlank()) {
                                                    "No starred PDFs match \"$searchQuery\"."
                                                } else {
                                                    "No starred PDFs yet. Tap the star icon on any recent document to pin it locally."
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    item(key = "starred_files_group") {
                                        BentoFilesGroupCard(
                                            title = "Starred Documents",
                                            documents = filteredStarred,
                                            canShareRecent = canShareRecent,
                                            inspectFileCapabilities = inspectFileCapabilities,
                                            hasSpaces = state.spaces.isNotEmpty(),
                                            onOpenRecent = onOpenRecent,
                                            onToggleStar = onToggleStar,
                                            onShareRecent = onShareRecent,
                                            onAddToSpace = { addToSpaceTarget = it },
                                            onRename = { doc ->
                                                renameTarget = doc
                                                renameInput = doc.displayName
                                            },
                                            onRemoveRecent = onRemoveRecent,
                                            onDeletePermanently = { deleteTarget = it }
                                        )
                                    }
                                }
                            }

                            HomeLibraryTab.SPACES -> {
                                item(key = "spaces_header") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Local Document Spaces",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Offline collections stored privately on this device",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        BentoPrimaryPillButton(
                                            text = "New Space",
                                            leadingIcon = Icons.Filled.Add,
                                            onClick = { showCreateSpaceDialog = true },
                                            modifier = Modifier.testTag("create_space_button"),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                                if (filteredSpaces.isEmpty()) {
                                    item(key = "empty_spaces") {
                                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                                            Text(
                                                text = "Create local offline collections to organize related PDFs with custom order and notes. No account or cloud sync is used.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    items(items = filteredSpaces, key = { it.id }) { space ->
                                        LocalSpaceBentoCard(
                                            space = space,
                                            onEdit = { editSpaceTarget = space },
                                            onDelete = { onDeleteSpace(space.id) },
                                            onOpenMember = onOpenSpaceMemberUri,
                                            onMoveMember = { from, to -> onMoveSpaceMember(space.id, from, to) },
                                            onRemoveMember = { uri -> onRemoveDocFromSpace(space.id, uri) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Rename Dialog (`CAN-FILE-007`)
    renameTarget?.let { doc ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename PDF") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("New filename") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameRecent(doc, renameInput)
                        renameTarget = null
                    },
                    enabled = renameInput.isNotBlank()
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    // Confirmed Permanent Delete Dialog (`CAN-FILE-008`)
    deleteTarget?.let { doc ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete PDF permanently?") },
            text = {
                Text(
                    "\"${doc.displayName}\" will be permanently deleted from storage if permitted by the file provider. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteRecent(doc)
                        deleteTarget = null
                    }
                ) { Text("Delete Permanently", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    // Add to Space Dialog
    addToSpaceTarget?.let { doc ->
        AlertDialog(
            onDismissRequest = { addToSpaceTarget = null },
            title = { Text("Add to Local Space") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.spaces.forEach { space ->
                        OutlinedButton(
                            onClick = {
                                onAddDocToSpace(space.id, doc)
                                addToSpaceTarget = null
                            },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(space.title) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { addToSpaceTarget = null }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }

    // Create / Edit Local Space Dialog
    if (showCreateSpaceDialog || editSpaceTarget != null) {
        val editing = editSpaceTarget
        var titleDraft by remember(editing?.id) { mutableStateOf(editing?.title.orEmpty()) }
        var notesDraft by remember(editing?.id) { mutableStateOf(editing?.notes.orEmpty()) }
        AlertDialog(
            onDismissRequest = {
                showCreateSpaceDialog = false
                editSpaceTarget = null
            },
            title = { Text(if (editing == null) "Create Local Space" else "Edit Local Space") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        label = { Text("Collection title") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notesDraft,
                        onValueChange = { notesDraft = it },
                        label = { Text("Personal notes / description (local only)") },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (editing == null) onCreateSpace(titleDraft, notesDraft)
                        else onUpdateSpace(editing.id, titleDraft, notesDraft)
                        showCreateSpaceDialog = false
                        editSpaceTarget = null
                    },
                    enabled = titleDraft.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateSpaceDialog = false; editSpaceTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun BentoHomeHeader(
    searchExpanded: Boolean,
    searchQuery: String,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenPdfPicker: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineLarge,
                    color = cs.onSurface
                )
                Text(
                    text = "Offline PDF Library",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }

            // Rounded-full Bento Search + Ink-Black Open PDF action cluster
            Surface(
                shape = CircleShape,
                color = bentoCardColor(),
                border = BorderStroke(1.dp, cs.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onToggleSearch,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .testTag("home_search_toggle")
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = if (searchExpanded) "Close library search" else "Search library",
                            tint = cs.onSurface
                        )
                    }
                    Surface(
                        onClick = onOpenPdfPicker,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_pdf_button"),
                        shape = CircleShape,
                        color = cs.primary,
                        contentColor = cs.onPrimary
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.action_open_pdf),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Open",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = searchExpanded,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Filter recents, starred, or spaces…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = bentoCardColor(),
                    unfocusedContainerColor = bentoCardColor(),
                    focusedBorderColor = cs.secondary,
                    unfocusedBorderColor = cs.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_search_input")
            )
        }
    }
}

@Composable
private fun BentoOverviewKpiCard(
    label: String,
    count: Int,
    badgeText: String,
    badgeTone: BentoBadgeTone,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    BentoCard(
        modifier = modifier,
        borderColor = if (selected) cs.primary else cs.outlineVariant,
        borderWidth = if (selected) 1.5.dp else 1.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(4.dp))
            BentoPillBadge(text = badgeText, tone = badgeTone)
        }
        Spacer(Modifier.height(4.dp))
        BentoAnimatedCounter(
            count = count,
            style = BentoMonoMetricStyle.copy(fontSize = 22.sp, lineHeight = 26.sp),
            color = cs.onSurface
        )
    }
}

@Composable
private fun BentoQuickActionsCard(
    onOpenPdfPicker: () -> Unit,
    onOpenSamplePdf: () -> Unit,
    onOpenScanner: () -> Unit,
    onMergePdfs: () -> Unit,
    onOpenImageViewer: () -> Unit,
    onOpenAllTools: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    BentoCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Quick Actions",
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurface
            )
            Text(
                text = "All tools",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = cs.secondary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenAllTools)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .testTag("home_tools_button")
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            QuickActionBentoTile(
                label = "Open",
                painter = painterResource(R.drawable.ic_folder_open),
                containerColor = cs.surfaceContainer,
                iconTint = cs.onSurface,
                onClick = onOpenPdfPicker,
                modifier = Modifier.weight(1f)
            )
            QuickActionBentoTile(
                label = "Sample",
                painter = painterResource(R.drawable.ic_document),
                containerColor = cs.secondaryContainer,
                iconTint = cs.onSecondaryContainer,
                onClick = onOpenSamplePdf,
                modifier = Modifier
                    .weight(1f)
                    .testTag("open_sample_pdf_button")
            )
            QuickActionBentoTile(
                label = "Scan",
                icon = Icons.Filled.AddCircle,
                containerColor = cs.tertiaryContainer,
                iconTint = cs.onTertiaryContainer,
                onClick = onOpenScanner,
                modifier = Modifier.weight(1f)
            )
            QuickActionBentoTile(
                label = "Merge",
                painter = painterResource(R.drawable.ic_tools),
                containerColor = cs.secondaryContainer,
                iconTint = cs.onSecondaryContainer,
                onClick = onMergePdfs,
                modifier = Modifier.weight(1f)
            )
            QuickActionBentoTile(
                label = "Image",
                painter = painterResource(R.drawable.ic_grid_view),
                containerColor = cs.surfaceContainer,
                iconTint = cs.onSurface,
                onClick = onOpenImageViewer,
                modifier = Modifier
                    .weight(1f)
                    .testTag("open_image_viewer_button")
            )
        }
    }
}

@Composable
private fun QuickActionBentoTile(
    label: String,
    containerColor: Color,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    painter: androidx.compose.ui.graphics.painter.Painter? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .bentoPressScale(interactionSource, pressedScale = 0.93f)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) {
            BentoTintedIconBox(
                icon = icon,
                containerColor = containerColor,
                iconTint = iconTint,
                size = 42.dp,
                iconSize = 20.dp,
                cornerRadius = 12.dp
            )
        } else if (painter != null) {
            BentoTintedIconBox(
                painter = painter,
                containerColor = containerColor,
                iconTint = iconTint,
                size = 42.dp,
                iconSize = 20.dp,
                cornerRadius = 12.dp
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ContinueReadingHeroCard(
    document: RecentDocument,
    onResume: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val dark = LocalPaperleafDarkTheme.current
    val gradient = Brush.linearGradient(
        colors = if (dark) {
            listOf(BentoHeroWashStartDark, BentoHeroWashEndDark)
        } else {
            listOf(BentoHeroWashStartLight, BentoHeroWashEndLight)
        }
    )

    val pageTotal = document.pageCount?.coerceAtLeast(1) ?: 1
    val currentPage = (document.lastPageIndex + 1).coerceIn(1, pageTotal)
    val progress = currentPage.toFloat() / pageTotal.toFloat()
    val pageBadge = if (document.pageCount != null && document.pageCount > 0) {
        "Page $currentPage / ${document.pageCount}"
    } else {
        "Page $currentPage"
    }

    BentoGradientCard(
        brush = gradient,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("continue_reading_card"),
        contentPadding = PaddingValues(14.dp),
        onClick = onResume
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BentoPillBadge(
                text = "Continue Reading",
                tone = BentoBadgeTone.INDIGO,
                painter = painterResource(R.drawable.ic_document)
            )
            BentoPillBadge(
                text = pageBadge,
                tone = BentoBadgeTone.NEUTRAL,
                useMono = true
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = document.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                val meta = listOfNotNull(
                    Formatters.formatFileSize(document.sizeBytes),
                    Formatters.formatRelativeTime(document.lastOpenedEpochMs)
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = BentoMonoStyle,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            BentoPrimaryPillButton(
                text = "Resume",
                leadingIcon = Icons.Filled.PlayArrow,
                onClick = onResume,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        BentoProgressBar(
            progress = progress,
            color = cs.secondary,
            trackColor = cs.surfaceContainerHighest.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun BentoLibraryTabBar(
    selectedTab: HomeLibraryTab,
    recentsCount: Int,
    starredCount: Int,
    spacesCount: Int,
    onSelectTab: (HomeLibraryTab) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        color = cs.surfaceContainer,
        border = BorderStroke(1.dp, cs.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BentoSegmentPill(
                label = "Recents ($recentsCount)",
                selected = selectedTab == HomeLibraryTab.RECENTS,
                onClick = { onSelectTab(HomeLibraryTab.RECENTS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("home_tab_recents")
            )
            BentoSegmentPill(
                label = "Starred ($starredCount)",
                selected = selectedTab == HomeLibraryTab.STARRED,
                onClick = { onSelectTab(HomeLibraryTab.STARRED) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("home_tab_starred")
            )
            BentoSegmentPill(
                label = "Spaces ($spacesCount)",
                selected = selectedTab == HomeLibraryTab.SPACES,
                onClick = { onSelectTab(HomeLibraryTab.SPACES) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("home_tab_spaces")
            )
        }
    }
}

@Composable
private fun BentoSegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (selected) cs.primary else Color.Transparent,
        animationSpec = tween(200),
        label = "segment_pill_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) cs.onPrimary else cs.onSurfaceVariant,
        animationSpec = tween(200),
        label = "segment_pill_fg"
    )
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .bentoPressScale(interactionSource, pressedScale = 0.96f)
            .minimumInteractiveComponentSize(),
        shape = CircleShape,
        color = bg,
        contentColor = fg
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BentoFilesGroupCard(
    title: String,
    documents: List<RecentDocument>,
    canShareRecent: (RecentDocument) -> Boolean,
    inspectFileCapabilities: (RecentDocument) -> DocumentCapabilities,
    hasSpaces: Boolean,
    onOpenRecent: (RecentDocument) -> Unit,
    onToggleStar: (RecentDocument) -> Unit,
    onShareRecent: (RecentDocument) -> Unit,
    onAddToSpace: (RecentDocument) -> Unit,
    onRename: (RecentDocument) -> Unit,
    onRemoveRecent: (RecentDocument) -> Unit,
    onDeletePermanently: (RecentDocument) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    BentoCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurface
            )
            Text(
                text = "${documents.size} files",
                style = BentoMonoStyle,
                color = cs.onSurfaceVariant
            )
        }
        HorizontalDivider(color = cs.outlineVariant, thickness = 1.dp)

        documents.forEachIndexed { index, doc ->
            RecentDocumentBentoRow(
                document = doc,
                index = index,
                canShareRecent = canShareRecent,
                inspectFileCapabilities = inspectFileCapabilities,
                hasSpaces = hasSpaces,
                onClick = { onOpenRecent(doc) },
                onToggleStar = { onToggleStar(doc) },
                onShare = { onShareRecent(doc) },
                onAddToSpace = { onAddToSpace(doc) },
                onRename = { onRename(doc) },
                onRemoveRecent = { onRemoveRecent(doc) },
                onDeletePermanently = { onDeletePermanently(doc) }
            )
            if (index < documents.lastIndex) {
                HorizontalDivider(
                    color = cs.outlineVariant,
                    thickness = 1.dp,
                    modifier = Modifier.padding(start = 68.dp, end = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun RecentDocumentBentoRow(
    document: RecentDocument,
    index: Int,
    canShareRecent: (RecentDocument) -> Boolean,
    inspectFileCapabilities: (RecentDocument) -> DocumentCapabilities,
    hasSpaces: Boolean,
    onClick: () -> Unit,
    onToggleStar: () -> Unit,
    onShare: () -> Unit,
    onAddToSpace: () -> Unit,
    onRename: () -> Unit,
    onRemoveRecent: () -> Unit,
    onDeletePermanently: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var canShare by remember(document.uriString) { mutableStateOf(true) }
    var fileCapabilities by remember(document.uriString) { mutableStateOf(DocumentCapabilities()) }

    // Defer ContentResolver capability & shareability queries off the main thread until the user
    // actually opens the row's overflow menu so Home scrolling never blocks on binder IPC.
    LaunchedEffect(menuExpanded, document.uriString) {
        if (menuExpanded) {
            val (shareable, caps) = withContext(Dispatchers.IO) {
                canShareRecent(document) to inspectFileCapabilities(document)
            }
            canShare = shareable
            fileCapabilities = caps
        }
    }

    val cs = MaterialTheme.colorScheme

    val (badgeBg, badgeFg) = when (index % 3) {
        0 -> cs.secondaryContainer to cs.onSecondaryContainer
        1 -> cs.tertiaryContainer to cs.onTertiaryContainer
        else -> cs.surfaceContainer to cs.onSurface
    }

    val pageLabel = if (document.pageCount != null && document.pageCount > 0) {
        stringResource(R.string.home_page_progress_total, document.lastPageIndex + 1, document.pageCount)
    } else {
        stringResource(R.string.home_page_progress, document.lastPageIndex + 1)
    }
    val metadataLine = remember(pageLabel, document.sizeBytes, document.lastOpenedEpochMs) {
        val sizeText = Formatters.formatFileSize(document.sizeBytes)
        val timeText = Formatters.formatRelativeTime(document.lastOpenedEpochMs)
        listOfNotNull(pageLabel, sizeText, timeText).joinToString(" · ")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recent_doc_item")
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = badgeBg,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_document),
                    contentDescription = null,
                    tint = badgeFg,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = document.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = metadataLine,
                style = BentoMonoStyle,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        val starScale by animateFloatAsState(
            targetValue = if (document.isStarred) 1.15f else 1.0f,
            animationSpec = BentoMotionDefaults.SnappySpring,
            label = "star_icon_scale"
        )
        val starTint by animateColorAsState(
            targetValue = if (document.isStarred) cs.secondary else cs.onSurfaceVariant.copy(alpha = 0.75f),
            animationSpec = tween(180),
            label = "star_icon_tint"
        )
        IconButton(
            onClick = onToggleStar,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("recent_doc_star_button")
        ) {
            Icon(
                imageVector = if (document.isStarred) Icons.Filled.Star else Icons.Outlined.Star,
                contentDescription = if (document.isStarred) "Unstar document" else "Star document",
                tint = starTint,
                modifier = Modifier.graphicsLayer {
                    scaleX = starScale
                    scaleY = starScale
                }
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("recent_doc_overflow")
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.action_more_options),
                    tint = cs.onSurfaceVariant
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text(if (document.isStarred) "Unstar locally" else "Star locally") },
                    onClick = { menuExpanded = false; onToggleStar() }
                )
                if (hasSpaces) {
                    DropdownMenuItem(
                        text = { Text("Add to Local Space") },
                        onClick = { menuExpanded = false; onAddToSpace() }
                    )
                }
                if (canShare) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_share)) },
                        onClick = { menuExpanded = false; onShare() }
                    )
                }
                if (fileCapabilities.canRename) {
                    DropdownMenuItem(
                        text = { Text("Rename PDF") },
                        onClick = { menuExpanded = false; onRename() }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Remove from recents (keeps file)") },
                    onClick = { menuExpanded = false; onRemoveRecent() }
                )
                if (fileCapabilities.canDelete) {
                    DropdownMenuItem(
                        text = { Text("Delete file permanently", color = cs.error) },
                        onClick = { menuExpanded = false; onDeletePermanently() }
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalSpaceBentoCard(
    space: LocalSpace,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenMember: (String) -> Unit,
    onMoveMember: (Int, Int) -> Unit,
    onRemoveMember: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    BentoCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = space.title, style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                if (space.notes.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = space.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onEdit) { Text("Edit") }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete space", tint = cs.error)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = cs.outlineVariant)
        Spacer(Modifier.height(8.dp))

        if (space.members.isEmpty()) {
            Text(
                text = "No documents yet. Open any Recent PDF's overflow menu to add it here.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        } else {
            space.members.forEachIndexed { idx, member ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenMember(member.uriString) }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BentoPillBadge(
                        text = "${idx + 1}",
                        tone = BentoBadgeTone.NEUTRAL,
                        useMono = true
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = member.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { if (idx > 0) onMoveMember(idx, idx - 1) },
                        enabled = idx > 0
                    ) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up")
                    }
                    IconButton(
                        onClick = { if (idx < space.members.lastIndex) onMoveMember(idx, idx + 1) },
                        enabled = idx < space.members.lastIndex
                    ) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down")
                    }
                    IconButton(onClick = { onRemoveMember(member.uriString) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Remove from space", tint = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyRecentsBentoCard(
    isFiltering: Boolean,
    onOpenSamplePdf: () -> Unit,
    onOpenPdfPicker: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    BentoCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_empty_state"),
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BentoTintedIconBox(
                painter = painterResource(R.drawable.ic_document),
                containerColor = cs.secondaryContainer,
                iconTint = cs.onSecondaryContainer,
                size = 52.dp,
                iconSize = 26.dp,
                cornerRadius = 16.dp
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (isFiltering) "No matching documents" else stringResource(R.string.home_empty_title),
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isFiltering) {
                    "Try a different filename or clear the filter."
                } else {
                    stringResource(R.string.home_empty_body)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )
            if (!isFiltering) {
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BentoPrimaryPillButton(
                        text = stringResource(R.string.action_open_pdf),
                        onClick = onOpenPdfPicker
                    )
                    OutlinedButton(
                        onClick = onOpenSamplePdf,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, cs.outlineVariant)
                    ) {
                        Text(stringResource(R.string.action_open_sample_pdf))
                    }
                }
            }
        }
    }
}
