package com.example.paperleaf.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.paperleaf.viewmodel.ToolsOperationState

/**
 * Interactive visual Page Organizer screen supporting Rotate, Reorder, Delete, Duplicate,
 * Insert Blank Page, Crop Margins, and Extract Selected Pages (all non-destructive Save As Copy).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageOrganizerScreen(
    documentName: String,
    pageCount: Int,
    toolsState: ToolsOperationState,
    renderThumbnail: suspend (Int, Int) -> Bitmap?,
    onBack: () -> Unit,
    onRotateSelected: (Set<Int>) -> Unit,
    onSaveReordered: (List<Int>) -> Unit,
    onDeleteSelected: (Set<Int>) -> Unit,
    onDuplicateSelected: (Set<Int>) -> Unit,
    onInsertBlankAfter: (Int) -> Unit,
    onCropSelected: (Set<Int>) -> Unit,
    onExtractSelected: (List<Int>) -> Unit,
    onOpenResultPdf: () -> Unit,
    onDismissStatus: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val pageOrder = remember(pageCount) {
        mutableStateListOf<Int>().apply { addAll(0 until pageCount) }
    }
    var selectedPositions by remember(pageCount) { mutableStateOf(setOf<Int>()) }
    val hasOrderChanged = remember(pageOrder.toList(), pageCount) {
        pageOrder.toList() != (0 until pageCount).toList()
    }

    LaunchedEffect(toolsState.statusMessage) {
        toolsState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onDismissStatus()
        }
    }

    val selectedOriginalIndices: Set<Int> = selectedPositions
        .mapNotNull { pos -> pageOrder.getOrNull(pos) }
        .toSet()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Organize Pages", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "$documentName • ${selectedPositions.size} selected",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("organizer_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Navigate back")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (toolsState.isBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(toolsState.busyLabel, style = MaterialTheme.typography.labelMedium)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            enabled = selectedOriginalIndices.isNotEmpty() && !toolsState.isBusy,
                            onClick = { onRotateSelected(selectedOriginalIndices) },
                            modifier = Modifier.testTag("organizer_rotate_button")
                        ) { Text("Rotate 90°") }

                        FilledTonalButton(
                            enabled = selectedPositions.size == 1 && selectedPositions.first() > 0 && !toolsState.isBusy,
                            onClick = {
                                val pos = selectedPositions.first()
                                val item = pageOrder.removeAt(pos)
                                pageOrder.add(pos - 1, item)
                                selectedPositions = setOf(pos - 1)
                            },
                            modifier = Modifier.testTag("organizer_move_left_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                            Text(" Move")
                        }

                        FilledTonalButton(
                            enabled = selectedPositions.size == 1 && selectedPositions.first() < pageOrder.lastIndex && !toolsState.isBusy,
                            onClick = {
                                val pos = selectedPositions.first()
                                val item = pageOrder.removeAt(pos)
                                pageOrder.add(pos + 1, item)
                                selectedPositions = setOf(pos + 1)
                            },
                            modifier = Modifier.testTag("organizer_move_right_button")
                        ) {
                            Text("Move ")
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                        }

                        OutlinedButton(
                            enabled = selectedOriginalIndices.isNotEmpty() && !toolsState.isBusy,
                            onClick = { onDuplicateSelected(selectedOriginalIndices) },
                            modifier = Modifier.testTag("organizer_duplicate_button")
                        ) { Text("Duplicate") }

                        OutlinedButton(
                            enabled = !toolsState.isBusy && pageCount > 0,
                            onClick = {
                                val after = selectedOriginalIndices.maxOrNull() ?: (pageCount - 1)
                                onInsertBlankAfter(after)
                            },
                            modifier = Modifier.testTag("organizer_insert_blank_button")
                        ) { Text("+ Blank Page") }

                        OutlinedButton(
                            enabled = selectedOriginalIndices.isNotEmpty() && !toolsState.isBusy,
                            onClick = { onCropSelected(selectedOriginalIndices) },
                            modifier = Modifier.testTag("organizer_crop_button")
                        ) { Text("Crop 24pt") }

                        OutlinedButton(
                            enabled = selectedOriginalIndices.isNotEmpty() && !toolsState.isBusy,
                            onClick = { onExtractSelected(selectedOriginalIndices.sorted()) },
                            modifier = Modifier.testTag("organizer_extract_button")
                        ) { Text("Extract") }

                        OutlinedButton(
                            enabled = selectedOriginalIndices.isNotEmpty() && selectedOriginalIndices.size < pageCount && !toolsState.isBusy,
                            onClick = { onDeleteSelected(selectedOriginalIndices) },
                            modifier = Modifier.testTag("organizer_delete_button")
                        ) { Text("Delete") }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (hasOrderChanged) {
                            Button(
                                enabled = !toolsState.isBusy,
                                onClick = { onSaveReordered(pageOrder.toList()) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("organizer_save_order_button")
                            ) {
                                Text("Save New Page Order")
                            }
                        }
                        if (toolsState.lastCreatedPdfUri != null) {
                            Button(
                                onClick = onOpenResultPdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("organizer_open_result_button")
                            ) {
                                Text("Open Saved PDF")
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 108.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("organizer_page_grid")
        ) {
            itemsIndexed(pageOrder, key = { pos, orig -> "${pos}_$orig" }) { pos, origIndex ->
                val isSelected = pos in selectedPositions
                OrganizerPageTile(
                    displayPosition = pos + 1,
                    originalPageIndex = origIndex,
                    isSelected = isSelected,
                    renderThumbnail = renderThumbnail,
                    onToggleSelect = {
                        selectedPositions = if (isSelected) {
                            selectedPositions - pos
                        } else {
                            selectedPositions + pos
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun OrganizerPageTile(
    displayPosition: Int,
    originalPageIndex: Int,
    isSelected: Boolean,
    renderThumbnail: suspend (Int, Int) -> Bitmap?,
    onToggleSelect: () -> Unit
) {
    var bmp by remember(originalPageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(originalPageIndex) {
        bmp = renderThumbnail(originalPageIndex, 224)
    }

    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(role = Role.Checkbox, onClick = onToggleSelect)
            .testTag("organizer_tile_$originalPageIndex")
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f),
            shape = RoundedCornerShape(8.dp),
            color = Color.White,
            border = BorderStroke(if (isSelected) 3.dp else 1.dp, borderColor),
            shadowElevation = if (isSelected) 3.dp else 1.dp
        ) {
            val current = bmp
            if (current != null && !current.isRecycled) {
                Image(
                    bitmap = current.asImageBitmap(),
                    contentDescription = "Page ${originalPageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Text("${originalPageIndex + 1}", color = Color.DarkGray)
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (displayPosition == originalPageIndex + 1) {
                "Page $displayPosition"
            } else {
                "#$displayPosition (was ${originalPageIndex + 1})"
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
