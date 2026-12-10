package com.example.paperleaf.ui.tools

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.paperleaf.pdf.CapabilityEntry
import com.example.paperleaf.pdf.CompressionLevel
import com.example.paperleaf.pdf.ExportImageFormat
import com.example.paperleaf.ui.components.BentoBadgeTone
import com.example.paperleaf.ui.components.BentoCard
import com.example.paperleaf.ui.components.BentoFloatingNavDock
import com.example.paperleaf.ui.components.BentoHeaderIconButton
import com.example.paperleaf.ui.components.BentoNavDestination
import com.example.paperleaf.ui.components.BentoPillBadge
import com.example.paperleaf.ui.components.BentoPrimaryPillButton
import com.example.paperleaf.ui.components.BentoProgressBar
import com.example.paperleaf.ui.components.BentoStaggeredEntrance
import com.example.paperleaf.ui.components.PaperleafInlineLoadingCard
import com.example.paperleaf.ui.components.bentoPressScale
import com.example.paperleaf.ui.components.BentoTintedIconBox
import com.example.paperleaf.viewmodel.SettingsUiState
import com.example.paperleaf.viewmodel.ToolsOperationState
import com.example.ui.theme.BentoMonoMetricStyle
import com.example.ui.theme.BentoMonoStyle

@OptIn(ExperimentalLayoutApi::class)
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
    onNavigateSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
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
        containerColor = cs.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (onNavigateSettings != null) {
                BentoFloatingNavDock(
                    selected = BentoNavDestination.TOOLS,
                    onSelect = { dest ->
                        when (dest) {
                            BentoNavDestination.LIBRARY -> onBack()
                            BentoNavDestination.READER -> onOpenPdf()
                            BentoNavDestination.TOOLS -> Unit
                            BentoNavDestination.ORGANIZE -> onOpenPageOrganizer?.invoke()
                            BentoNavDestination.SETTINGS -> onNavigateSettings()
                        }
                    },
                    showReaderItem = false,
                    showOrganizeItem = onOpenPageOrganizer != null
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
                    .widthIn(max = 760.dp)
                    .testTag("tools_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header: Tools & Storage + Device Only pill
                item(key = "tools_bento_header") {
                    BentoStaggeredEntrance(index = 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            BentoHeaderIconButton(
                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.nav_back),
                                onClick = onBack,
                                modifier = Modifier.testTag("tools_back_button")
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Tools & Storage",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = cs.onSurface
                                )
                                Text(
                                    text = "100% local on-device PDF toolkit",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            BentoPillBadge(
                                text = "Device Only",
                                tone = BentoBadgeTone.EMERALD
                            )
                        }
                    }
                }

                if (toolsState.isBusy) {
                    item(key = "tools_progress") {
                        PaperleafInlineLoadingCard(message = toolsState.busyLabel)
                    }
                }

                if (toolsState.lastCreatedPdfUri != null) {
                    item(key = "open_last_created") {
                        BentoPrimaryPillButton(
                            text = "Open Newly Created PDF in Viewer",
                            onClick = onOpenLastCreatedPdf,
                            containerColor = cs.tertiary,
                            contentColor = cs.onTertiary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tools_open_created_pdf_button")
                        )
                    }
                }

                if (toolsState.lastExportedImages.isNotEmpty()) {
                    item(key = "share_exported_images") {
                        BentoPrimaryPillButton(
                            text = "Share ${toolsState.lastExportedImages.size} Exported Page Image(s)",
                            onClick = onShareExportedImages,
                            containerColor = cs.secondary,
                            contentColor = cs.onSecondary,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Create & Combine Bento Card (Top for immediate access & test visibility)
                item(key = "create_grid") {
                    BentoCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Create & Combine",
                                style = MaterialTheme.typography.titleSmall,
                                color = cs.onSurface
                            )
                            BentoPillBadge(text = "Offline", tone = BentoBadgeTone.NEUTRAL)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            BentoActionTileButton(
                                label = "Camera Scan",
                                icon = Icons.Filled.AddCircle,
                                containerColor = cs.primary,
                                contentColor = cs.onPrimary,
                                enabled = !toolsState.isBusy,
                                onClick = onOpenDocumentScanner,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tools_scanner_button")
                            )
                            BentoActionTileButton(
                                label = "Images → PDF",
                                painter = painterResource(R.drawable.ic_grid_view),
                                containerColor = cs.secondaryContainer,
                                contentColor = cs.onSecondaryContainer,
                                enabled = !toolsState.isBusy,
                                onClick = onPickImagesToPdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tools_images_to_pdf_button")
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            BentoActionTileButton(
                                label = "Merge PDFs",
                                painter = painterResource(R.drawable.ic_tools),
                                containerColor = cs.tertiaryContainer,
                                contentColor = cs.onTertiaryContainer,
                                enabled = !toolsState.isBusy,
                                onClick = onMergePdfsClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tools_merge_pdfs_button")
                            )
                            BentoActionTileButton(
                                label = stringResource(R.string.action_open_pdf),
                                painter = painterResource(R.drawable.ic_folder_open),
                                containerColor = cs.surfaceContainer,
                                contentColor = cs.onSurface,
                                enabled = true,
                                onClick = onOpenPdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tools_open_pdf_button")
                            )
                        }
                    }
                }

                // Device Storage Health Bento Card
                item(key = "storage_health_card") {
                    val supportedCount = state.capabilityMatrix.count { it.supported }
                    val totalCaps = state.capabilityMatrix.size.coerceAtLeast(1)
                    BentoCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Device Storage & Engine",
                                style = MaterialTheme.typography.titleSmall,
                                color = cs.onSurface
                            )
                            BentoPillBadge(
                                text = "$supportedCount / $totalCaps ready",
                                tone = BentoBadgeTone.INDIGO,
                                useMono = true
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StorageMiniKpi(
                                label = "Active Pages",
                                value = if (activePageCount > 0) "$activePageCount" else "—",
                                modifier = Modifier.weight(1f)
                            )
                            StorageMiniKpi(
                                label = "Offline Tools",
                                value = "$supportedCount",
                                modifier = Modifier.weight(1f)
                            )
                            StorageMiniKpi(
                                label = "Cloud Sync",
                                value = "0 B",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        BentoProgressBar(
                            progress = supportedCount.toFloat() / totalCaps.toFloat(),
                            color = cs.secondary
                        )
                    }
                }

                // Active Document Operations & Cache Management Bento Card
                item(key = "active_ops_card") {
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
                                Text(
                                    text = "PDF Actions",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cs.onSurface
                                )
                                Text(
                                    text = activeDocumentName ?: "Open a PDF to enable document actions",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (activeDocumentName != null) {
                                BentoPillBadge(
                                    text = "${activePageCount}p",
                                    tone = BentoBadgeTone.NEUTRAL,
                                    useMono = true
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BentoToolPill(
                                label = "Organize Pages",
                                painter = painterResource(R.drawable.ic_grid_view),
                                enabled = onOpenPageOrganizer != null && !toolsState.isBusy,
                                onClick = { onOpenPageOrganizer?.invoke() },
                                modifier = Modifier.testTag("tools_page_organizer_button")
                            )
                            BentoToolPill(
                                label = "Split Range",
                                icon = Icons.Filled.Build,
                                enabled = onSplitRangeSubmit != null && !toolsState.isBusy,
                                onClick = { showSplitDialog = true },
                                modifier = Modifier.testTag("tools_split_pdf_button")
                            )
                            BentoToolPill(
                                label = "Compress PDF",
                                painter = painterResource(R.drawable.ic_tools),
                                enabled = onCompressSubmit != null && !toolsState.isBusy,
                                onClick = { showCompressDialog = true },
                                modifier = Modifier.testTag("tools_compress_pdf_button")
                            )
                            BentoToolPill(
                                label = "Password & Security",
                                icon = Icons.Outlined.Lock,
                                enabled = onEncryptSubmit != null && !toolsState.isBusy,
                                onClick = { showSecurityDialog = true },
                                modifier = Modifier.testTag("tools_security_pdf_button")
                            )
                            BentoToolPill(
                                label = "Offline OCR",
                                icon = Icons.Filled.Search,
                                enabled = onRunOfflineOcr != null && !toolsState.isBusy,
                                onClick = { onRunOfflineOcr?.invoke() },
                                modifier = Modifier.testTag("tools_ocr_button")
                            )
                            BentoToolPill(
                                label = "Edit Text / Images",
                                icon = Icons.Filled.Edit,
                                enabled = onOpenContentEditor != null && !toolsState.isBusy,
                                onClick = { onOpenContentEditor?.invoke() },
                                modifier = Modifier.testTag("tools_content_editor_button")
                            )
                            BentoToolPill(
                                label = "Export Images / Text",
                                icon = Icons.Filled.Share,
                                enabled = onExportImagesSubmit != null && !toolsState.isBusy,
                                onClick = { showExportDialog = true },
                                modifier = Modifier.testTag("tools_export_button")
                            )
                            BentoToolPill(
                                label = "Print PDF",
                                painter = painterResource(R.drawable.ic_document),
                                enabled = onPrintActive != null && !toolsState.isBusy,
                                onClick = { onPrintActive?.invoke() },
                                modifier = Modifier.testTag("tools_print_button")
                            )
                        }

                        if (onSaveActiveCopy != null || onShareActiveDocument != null) {
                            Spacer(Modifier.height(12.dp))
                            HorizontalDivider(color = cs.outlineVariant)
                            Spacer(Modifier.height(12.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (onSaveActiveCopy != null) {
                                    BentoPrimaryPillButton(
                                        text = stringResource(R.string.action_save_copy),
                                        leadingPainter = painterResource(R.drawable.ic_save),
                                        onClick = onSaveActiveCopy,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("tools_save_copy_button")
                                    )
                                }
                                if (onShareActiveDocument != null) {
                                    OutlinedButton(
                                        onClick = onShareActiveDocument,
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, cs.outlineVariant),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("tools_share_button")
                                    ) {
                                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_share))
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onClearTempCache,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, cs.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("tools_clear_cache_button")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.tools_clear_cache_title))
                        }
                    }
                }

                item(key = "section_matrix") {
                    Text(
                        text = stringResource(R.string.tools_capabilities_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    )
                }

                items(state.capabilityMatrix, key = { it.capability.name }) { entry ->
                    CapabilityRowBentoCard(entry)
                }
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
private fun BentoActionTileButton(
    label: String,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    painter: Painter? = null
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(14.dp),
        color = if (enabled) containerColor else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (enabled) contentColor else MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            } else if (painter != null) {
                Icon(painter = painter, contentDescription = null, modifier = Modifier.size(18.dp))
            }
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
private fun StorageMiniKpi(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(cs.surfaceContainer)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = BentoMonoMetricStyle.copy(fontSize = 16.sp),
            color = cs.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun BentoToolPill(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    painter: Painter? = null
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (enabled) cs.surfaceContainer else cs.surfaceContainer.copy(alpha = 0.60f),
        animationSpec = tween(180),
        label = "tool_pill_bg"
    )
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .bentoPressScale(interactionSource, pressedScale = 0.95f, enabled = enabled)
            .minimumInteractiveComponentSize(),
        shape = CircleShape,
        color = bg,
        contentColor = if (enabled) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.58f),
        border = BorderStroke(1.dp, cs.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            } else if (painter != null) {
                Icon(painter = painter, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Text(text = label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp))
        }
    }
}

@Composable
private fun CapabilityRowBentoCard(entry: CapabilityEntry) {
    val cs = MaterialTheme.colorScheme
    BentoCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.capability.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = entry.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            BentoPillBadge(
                text = if (entry.supported) "Available" else entry.capability.phaseLabel,
                tone = if (entry.supported) BentoBadgeTone.EMERALD else BentoBadgeTone.NEUTRAL
            )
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
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = toStr,
                    onValueChange = { toStr = it.filter(Char::isDigit) },
                    label = { Text("To page (1..$pageCount)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                shape = CircleShape,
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
            Button(shape = CircleShape, onClick = { onConfirm(selected) }) { Text("Compress & Save") }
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
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = ownerPass,
                    onValueChange = { ownerPass = it },
                    label = { Text("Owner password (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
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
                shape = CircleShape,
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
                BentoPrimaryPillButton(text = "Export Pages as PNG Images", onClick = onExportPng, modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = onExportJpeg, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Pages as JPEG Images")
                }
                OutlinedButton(onClick = onExportTxt, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Text Document (.txt)")
                }
                OutlinedButton(onClick = onExportHtml, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Clean Web Document (.html)")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
