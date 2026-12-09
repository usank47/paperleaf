package com.example.paperleaf.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.paperleaf.viewmodel.ToolsOperationState
import kotlin.math.roundToInt

/**
 * Genuine Phase-3 PDF Content Editor UI:
 * - Tab 1: Inspects actual PDF `Tj`/`TJ` content-stream text runs, supports in-stream Find & Replace,
 *   and supports inserting native Helvetica text runs directly into the PDF content stream.
 * - Tab 2: Lists actual `PDImageXObject` entries on the page and replaces any embedded image in-place
 *   using Android's zero-permission Photo Picker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentEditorScreen(
    documentName: String,
    pageCount: Int,
    initialPageIndex: Int,
    toolsState: ToolsOperationState,
    onBack: () -> Unit,
    onInspectPage: (Int) -> Unit,
    onReplaceStreamText: (pageIndex: Int, findText: String, replaceText: String) -> Unit,
    onAddNativeText: (pageIndex: Int, text: String, fontSizePt: Float, yFractionFromTop: Float) -> Unit,
    onReplaceEmbeddedImage: (pageIndex: Int, resourceName: String) -> Unit,
    onOpenResultPdf: () -> Unit,
    onDismissStatus: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedPage by remember(initialPageIndex, pageCount) {
        mutableIntStateOf(initialPageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0)))
    }
    var activeTab by remember { mutableIntStateOf(0) }
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var newNativeText by remember { mutableStateOf("") }
    var newFontSize by remember { mutableFloatStateOf(14f) }
    var newYFraction by remember { mutableFloatStateOf(0.18f) }

    LaunchedEffect(selectedPage) {
        onInspectPage(selectedPage)
    }

    LaunchedEffect(toolsState.statusMessage) {
        toolsState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onDismissStatus()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Edit PDF Content", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "$documentName • Page ${selectedPage + 1} of $pageCount",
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
                            .testTag("content_editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Navigate back")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (toolsState.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = toolsState.busyLabel,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // Page switcher bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    enabled = selectedPage > 0,
                    onClick = { selectedPage-- }
                ) { Text("Prev Page") }
                Text("Page ${selectedPage + 1} / $pageCount", style = MaterialTheme.typography.titleSmall)
                OutlinedButton(
                    enabled = selectedPage < pageCount - 1,
                    onClick = { selectedPage++ }
                ) { Text("Next Page") }
            }

            if (toolsState.lastCreatedPdfUri != null) {
                Button(
                    onClick = onOpenResultPdf,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("content_editor_open_result_button")
                ) {
                    Text("Open Edited PDF in Viewer")
                }
            }

            TabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Text Stream (${toolsState.inspectedTextRuns.size})") }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Embedded Images (${toolsState.inspectedImages.size})") }
                )
            }

            if (toolsState.isInspectingContent) {
                BoxProgressNotice("Parsing PDF content stream…")
            } else if (activeTab == 0) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("content_editor_text_list")
                ) {
                    item(key = "replace_card") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Replace Embedded Stream Text", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Rewrites real Tj/TJ PDF string operators in-place (never draws opaque cover boxes). Tap any detected run below to prefill.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = findText,
                                    onValueChange = { findText = it },
                                    label = { Text("Exact text in stream") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("content_find_input")
                                )
                                OutlinedTextField(
                                    value = replaceText,
                                    onValueChange = { replaceText = it },
                                    label = { Text("Replacement text") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("content_replace_input")
                                )
                                Button(
                                    enabled = findText.isNotEmpty() && !toolsState.isBusy,
                                    onClick = { onReplaceStreamText(selectedPage, findText, replaceText) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("content_replace_submit_button")
                                ) {
                                    Text("Rewrite Stream & Save Copy")
                                }
                            }
                        }
                    }

                    item(key = "insert_native_text") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Insert Native PDF Text Run", style = MaterialTheme.typography.titleSmall)
                                OutlinedTextField(
                                    value = newNativeText,
                                    onValueChange = { newNativeText = it },
                                    label = { Text("Text to embed (Helvetica)") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("content_add_text_input")
                                )
                                Text(
                                    text = "Font size: ${newFontSize.roundToInt()} pt • Vertical position: ${(newYFraction * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Slider(
                                    value = newFontSize,
                                    onValueChange = { newFontSize = it },
                                    valueRange = 9f..36f
                                )
                                Slider(
                                    value = newYFraction,
                                    onValueChange = { newYFraction = it },
                                    valueRange = 0.08f..0.90f
                                )
                                FilledTonalButton(
                                    enabled = newNativeText.isNotBlank() && !toolsState.isBusy,
                                    onClick = {
                                        onAddNativeText(selectedPage, newNativeText, newFontSize, newYFraction)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("content_add_text_button")
                                ) {
                                    Text("Embed Native Text & Save Copy")
                                }
                            }
                        }
                    }

                    item(key = "detected_runs_header") {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Detected Editable Text Runs on Page ${selectedPage + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (toolsState.inspectedTextRuns.isEmpty()) {
                        item(key = "no_runs") {
                            Text(
                                text = "No uncompressed WinAnsi text runs detected on this page. Scanned pages require Offline OCR first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(toolsState.inspectedTextRuns, key = { "${it.pageIndex}_${it.index}" }) { run ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        findText = run.text
                                        replaceText = run.text
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "${run.operatorName} #${run.index + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(text = run.text, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("content_editor_images_list")
                ) {
                    if (toolsState.inspectedImages.isEmpty()) {
                        item(key = "no_images") {
                            Text(
                                text = "No embedded PDImageXObject images found on page ${selectedPage + 1}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(toolsState.inspectedImages, key = { it.resourceName }) { img ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Image /${img.resourceName}", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "${img.width} × ${img.height} px",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        enabled = !toolsState.isBusy,
                                        onClick = { onReplaceEmbeddedImage(selectedPage, img.resourceName) },
                                        modifier = Modifier.testTag("replace_image_${img.resourceName}")
                                    ) {
                                        Text("Replace")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxProgressNotice(label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(strokeWidth = 2.dp)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
