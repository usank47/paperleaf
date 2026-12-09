package com.example.paperleaf.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.paperleaf.pdf.CapabilityEntry
import com.example.paperleaf.pdf.CompressionLevel
import com.example.paperleaf.pdf.ExportImageFormat
import com.example.paperleaf.viewmodel.SettingsUiState
import com.example.paperleaf.viewmodel.ToolsOperationState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(
    state: SettingsUiState,
    activeDocumentName: String?,
    activePageCount: Int = 0,
    toolsState: ToolsOperationState = ToolsOperationState(),
    onBack: () -> Unit,
    onOpenPdf: () -> Unit,
    onSaveActiveCopy: (() -> Unit)?,
    onShareActiveDocument: (() -> Unit)?,
    onClearTempCache: () -> Unit,
    onDismissStatus: () -> Unit,
    onOpenPageOrganizer: (() -> Unit)? = null,
    onOpenContentEditor: (() -> Unit)? = null,
    onOpenDocumentScanner: () -> Unit = {},
    onPickImagesToPdf: () -> Unit = {},
    onMergePdfsClick: () -> Unit = {},
    onSplitRangeSubmit: ((fromPage: Int, toPage: Int) -> Unit)? = null,
    onCompressSubmit: ((CompressionLevel) -> Unit)? = null,
    onEncryptSubmit: ((userPass: String, ownerPass: String, allowPrint: Boolean, allowCopy: Boolean) -> Unit)? = null,
    onUnlockSubmit: ((currentPass: String) -> Unit)? = null,
    onExportImagesSubmit: ((ExportImageFormat) -> Unit)? = null,
    onExportTextSubmit: ((asHtml: Boolean) -> Unit)? = null,
    onRunOfflineOcr: (() -> Unit)? = null,
    onPrintActive: (() -> Unit)? = null,
    onOpenLastCreatedPdf: () -> Unit = {},
    onShareExportedImages: () -> Unit = {},
    onDismissToolsStatus: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showSplitDialog by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onDismissStatus()
        }
    }

    LaunchedEffect(toolsState.statusMessage) {
        toolsState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onDismissToolsStatus()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tools_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("tools_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back)
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 680.dp)
                .testTag("tools_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (toolsState.isBusy) {
                item(key = "tools_progress") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                            Text(toolsState.busyLabel, style = MaterialTheme.typography.labelLarge)
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            if (toolsState.lastCreatedPdfUri != null) {
                item(key = "open_last_created") {
                    Button(
                        onClick = onOpenLastCreatedPdf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tools_open_created_pdf_button")
                    ) {
                        Text("Open Newly Created PDF in Viewer")
                    }
                }
            }

            if (toolsState.lastExportedImages.isNotEmpty()) {
                item(key = "share_exported_images") {
                    FilledTonalButton(
                        onClick = onShareExportedImages,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Share ${toolsState.lastExportedImages.size} Exported Page Image(s)")
                    }
                }
            }

            // Section 1: Create & Combine (always available, even without an open PDF)
            item(key = "section_create") {
                SectionHeader("Create & Combine (100% Offline)")
            }
            item(key = "create_grid") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                enabled = !toolsState.isBusy,
                                onClick = onOpenDocumentScanner,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("tools_scanner_button")
                            ) { Text("Camera Scan") }

                            FilledTonalButton(
                                enabled = !toolsState.isBusy,
                                onClick = onPickImagesToPdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("tools_images_to_pdf_button")
                            ) { Text("Images → PDF") }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                enabled = !toolsState.isBusy,
                                onClick = onMergePdfsClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("tools_merge_pdfs_button")
                            ) { Text("Merge PDFs") }

                            OutlinedButton(
                                onClick = onOpenPdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("tools_open_pdf_button")
                            ) { Text(stringResource(R.string.action_open_pdf)) }
                        }
                    }
                }
            }

            // Section 2: Active Document Operations
            item(key = "section_active") {
                SectionHeader(
                    if (activeDocumentName != null) "Active PDF: $activeDocumentName"
                    else "Active PDF Tools (Open a PDF first)"
                )
            }

            item(key = "active_ops_card") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                enabled = onOpenPageOrganizer != null && !toolsState.isBusy,
                                onClick = { onOpenPageOrganizer?.invoke() },
                                modifier = Modifier.testTag("tools_page_organizer_button")
                            ) { Text("Organize Pages") }

                            FilledTonalButton(
                                enabled = onSplitRangeSubmit != null && !toolsState.isBusy,
                                onClick = { showSplitDialog = true },
                                modifier = Modifier.testTag("tools_split_pdf_button")
                            ) { Text("Split Range") }

                            FilledTonalButton(
                                enabled = onCompressSubmit != null && !toolsState.isBusy,
                                onClick = { showCompressDialog = true },
                                modifier = Modifier.testTag("tools_compress_pdf_button")
                            ) { Text("Compress PDF") }

                            FilledTonalButton(
                                enabled = onEncryptSubmit != null && !toolsState.isBusy,
                                onClick = { showSecurityDialog = true },
                                modifier = Modifier.testTag("tools_security_pdf_button")
                            ) { Text("Password & Security") }

                            FilledTonalButton(
                                enabled = onRunOfflineOcr != null && !toolsState.isBusy,
                                onClick = { onRunOfflineOcr?.invoke() },
                                modifier = Modifier.testTag("tools_ocr_button")
                            ) { Text("Offline OCR") }

                            FilledTonalButton(
                                enabled = onOpenContentEditor != null && !toolsState.isBusy,
                                onClick = { onOpenContentEditor?.invoke() },
                                modifier = Modifier.testTag("tools_content_editor_button")
                            ) { Text("Edit Text / Images") }

                            OutlinedButton(
                                enabled = onExportImagesSubmit != null && !toolsState.isBusy,
                                onClick = { showExportDialog = true },
                                modifier = Modifier.testTag("tools_export_button")
                            ) { Text("Export Images / Text") }

                            OutlinedButton(
                                enabled = onPrintActive != null && !toolsState.isBusy,
                                onClick = { onPrintActive?.invoke() },
                                modifier = Modifier.testTag("tools_print_button")
                            ) { Text("Print PDF") }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (onSaveActiveCopy != null) {
                                OutlinedButton(
                                    onClick = onSaveActiveCopy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("tools_save_copy_button")
                                ) { Text(stringResource(R.string.action_save_copy)) }
                            }
                            if (onShareActiveDocument != null) {
                                OutlinedButton(
                                    onClick = onShareActiveDocument,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("tools_share_button")
                                ) { Text(stringResource(R.string.action_share)) }
                            }
                        }

                        OutlinedButton(
                            onClick = onClearTempCache,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tools_clear_cache_button")
                        ) { Text(stringResource(R.string.tools_clear_cache_title)) }
                    }
                }
            }

            item(key = "section_matrix") {
                SectionHeader(stringResource(R.string.tools_capabilities_section))
            }

            items(state.capabilityMatrix, key = { it.capability.name }) { entry ->
                CapabilityRowCard(entry)
            }
        }
    }

    if (showSplitDialog && onSplitRangeSubmit != null) {
        SplitRangeDialog(
            pageCount = activePageCount.coerceAtLeast(1),
            onConfirm = { fromIdx, toIdx ->
                showSplitDialog = false
                onSplitRangeSubmit(fromIdx, toIdx)
            },
            onDismiss = { showSplitDialog = false }
        )
    }

    if (showCompressDialog && onCompressSubmit != null) {
        CompressDialog(
            onConfirm = { level ->
                showCompressDialog = false
                onCompressSubmit(level)
            },
            onDismiss = { showCompressDialog = false }
        )
    }

    if (showSecurityDialog && onEncryptSubmit != null) {
        PasswordSecurityDialog(
            onEncrypt = { u, o, print, copy ->
                showSecurityDialog = false
                onEncryptSubmit(u, o, print, copy)
            },
            onUnlock = { curr ->
                showSecurityDialog = false
                onUnlockSubmit?.invoke(curr)
            },
            onDismiss = { showSecurityDialog = false }
        )
    }

    if (showExportDialog) {
        ExportOptionsDialog(
            onExportPng = {
                showExportDialog = false
                onExportImagesSubmit?.invoke(ExportImageFormat.PNG)
            },
            onExportJpeg = {
                showExportDialog = false
                onExportImagesSubmit?.invoke(ExportImageFormat.JPEG)
            },
            onExportTxt = {
                showExportDialog = false
                onExportTextSubmit?.invoke(false)
            },
            onExportHtml = {
                showExportDialog = false
                onExportTextSubmit?.invoke(true)
            },
            onDismiss = { showExportDialog = false }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun CapabilityRowCard(entry: CapabilityEntry) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = entry.capability.title, style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = entry.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (entry.supported) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                }
            ) {
                Text(
                    text = if (entry.supported) "Available" else entry.capability.phaseLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.supported) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun SplitRangeDialog(
    pageCount: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var fromStr by remember { mutableStateOf("1") }
    var toStr by remember { mutableStateOf(pageCount.toString()) }
    val fromNum = fromStr.toIntOrNull()
    val toNum = toStr.toIntOrNull()
    val valid = fromNum != null && toNum != null && fromNum in 1..pageCount && toNum in fromNum..pageCount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split PDF by Page Range") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Document has $pageCount page(s). Choose start and end pages to save into a new PDF.")
                OutlinedTextField(
                    value = fromStr,
                    onValueChange = { fromStr = it.filter(Char::isDigit) },
                    label = { Text("From page (1..$pageCount)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = toStr,
                    onValueChange = { toStr = it.filter(Char::isDigit) },
                    label = { Text("To page (1..$pageCount)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = { onConfirm((fromNum ?: 1) - 1, (toNum ?: pageCount) - 1) }
            ) { Text("Split & Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CompressDialog(
    onConfirm: (CompressionLevel) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember { mutableStateOf(CompressionLevel.BALANCED) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compress PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Re-encodes embedded images locally and saves a smaller copy without touching the original file.")
                CompressionLevel.entries.forEach { level ->
                    FilterChip(
                        selected = selected == level,
                        onClick = { selected = level },
                        label = { Text(level.label) }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selected) }) { Text("Compress & Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PasswordSecurityDialog(
    onEncrypt: (String, String, Boolean, Boolean) -> Unit,
    onUnlock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var userPass by remember { mutableStateOf("") }
    var ownerPass by remember { mutableStateOf("") }
    var allowPrint by remember { mutableStateOf(true) }
    var allowCopy by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("PDF Password & Security") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = userPass,
                    onValueChange = { userPass = it },
                    label = { Text("Password (to protect or unlock)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = ownerPass,
                    onValueChange = { ownerPass = it },
                    label = { Text("Owner password (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allowPrint, onCheckedChange = { allowPrint = it })
                    Text("Allow printing")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allowCopy, onCheckedChange = { allowCopy = it })
                    Text("Allow text copying")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = userPass.isNotBlank(),
                onClick = { onEncrypt(userPass, ownerPass, allowPrint, allowCopy) }
            ) { Text("Protect Copy") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    enabled = userPass.isNotBlank(),
                    onClick = { onUnlock(userPass) }
                ) { Text("Remove Password") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
private fun ExportOptionsDialog(
    onExportPng: () -> Unit,
    onExportJpeg: () -> Unit,
    onExportTxt: () -> Unit,
    onExportHtml: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export PDF Locally") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onExportPng, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Pages as PNG Images")
                }
                FilledTonalButton(onClick = onExportJpeg, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Pages as JPEG Images")
                }
                OutlinedButton(onClick = onExportTxt, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Text Document (.txt)")
                }
                OutlinedButton(onClick = onExportHtml, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Clean Web Document (.html)")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
