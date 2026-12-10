package com.example.paperleaf.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.res.painterResource
import com.example.R
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.paperleaf.ui.components.BentoBadgeTone
import com.example.paperleaf.ui.components.BentoCard
import com.example.paperleaf.ui.components.BentoHeaderIconButton
import com.example.paperleaf.ui.components.BentoPillBadge
import com.example.paperleaf.ui.components.BentoPrimaryPillButton
import com.example.paperleaf.ui.components.BentoTintedIconBox
import com.example.paperleaf.viewmodel.ToolsOperationState
import com.example.ui.theme.BentoMonoStyle
import kotlin.math.roundToInt

/**
 * Paperleaf — Bento Ink PDF Content Editor UI:
 * - Text Stream Tab: Inspects actual PDF `Tj`/`TJ` content-stream text runs, supports in-stream
 *   Find & Replace, and embeds native Helvetica text runs directly into the PDF content stream.
 * - Embedded Images Tab: Lists actual `PDImageXObject` entries and replaces any embedded image
 *   in-place using Android's zero-permission Photo Picker.
 */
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
    val cs = MaterialTheme.colorScheme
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
        containerColor = cs.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
            ) {
                // Bento Contextual Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BentoHeaderIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Navigate back",
                        onClick = onBack,
                        modifier = Modifier.testTag("content_editor_back_button")
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Edit PDF Content", style = MaterialTheme.typography.titleLarge, color = cs.onSurface)
                        Text(
                            text = "$documentName · Page ${selectedPage + 1} / $pageCount",
                            style = BentoMonoStyle,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BentoPillBadge(text = "Stream", tone = BentoBadgeTone.INDIGO)
                }

                if (toolsState.isBusy) {
                    LinearProgressIndicator(
                        color = cs.secondary,
                        trackColor = cs.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = toolsState.busyLabel,
                        style = BentoMonoStyle,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                // Page switcher + Text | Image Pill Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        enabled = selectedPage > 0,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, cs.outlineVariant),
                        onClick = { selectedPage-- }
                    ) { Text("Prev") }

                    BentoPillBadge(
                        text = "Page ${selectedPage + 1} / $pageCount",
                        tone = BentoBadgeTone.NEUTRAL,
                        useMono = true
                    )

                    OutlinedButton(
                        enabled = selectedPage < pageCount - 1,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, cs.outlineVariant),
                        onClick = { selectedPage++ }
                    ) { Text("Next") }
                }

                if (toolsState.lastCreatedPdfUri != null) {
                    BentoPrimaryPillButton(
                        text = "Open Edited PDF in Viewer",
                        containerColor = cs.tertiary,
                        contentColor = cs.onTertiary,
                        onClick = onOpenResultPdf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("content_editor_open_result_button")
                    )
                }

                // Stitch Bento Ink "Text | Image" Segmented Pill Switcher
                Surface(
                    shape = CircleShape,
                    color = cs.surfaceContainer,
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val textSelected = activeTab == 0
                        Surface(
                            onClick = { activeTab = 0 },
                            shape = CircleShape,
                            color = if (textSelected) cs.primary else Color.Transparent,
                            contentColor = if (textSelected) cs.onPrimary else cs.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Text (${toolsState.inspectedTextRuns.size})",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        val imgSelected = activeTab == 1
                        Surface(
                            onClick = { activeTab = 1 },
                            shape = CircleShape,
                            color = if (imgSelected) cs.primary else Color.Transparent,
                            contentColor = if (imgSelected) cs.onPrimary else cs.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Images (${toolsState.inspectedImages.size})",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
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
                            BentoCard(
                                modifier = Modifier.fillMaxWidth(),
                                borderColor = if (findText.isNotEmpty()) cs.secondary else cs.outlineVariant,
                                borderWidth = if (findText.isNotEmpty()) 1.5.dp else 1.dp,
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                Text("Replace Embedded Stream Text", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Rewrites real Tj/TJ PDF string operators in-place (never draws opaque cover boxes). Tap any detected run below to prefill.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = findText,
                                    onValueChange = { findText = it },
                                    label = { Text("Exact text in stream") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("content_find_input")
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = replaceText,
                                    onValueChange = { replaceText = it },
                                    label = { Text("Replacement text") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("content_replace_input")
                                )
                                Spacer(Modifier.height(12.dp))
                                BentoPrimaryPillButton(
                                    text = "Rewrite Stream & Save Copy",
                                    enabled = findText.isNotEmpty() && !toolsState.isBusy,
                                    onClick = { onReplaceStreamText(selectedPage, findText, replaceText) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("content_replace_submit_button")
                                )
                            }
                        }

                        item(key = "insert_native_text") {
                            BentoCard(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                Text("Insert Native PDF Text Run", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = newNativeText,
                                    onValueChange = { newNativeText = it },
                                    label = { Text("Text to embed (Helvetica)") },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("content_add_text_input")
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Font size: ${newFontSize.roundToInt()} pt · Vertical position: ${(newYFraction * 100).roundToInt()}%",
                                    style = BentoMonoStyle,
                                    color = cs.onSurfaceVariant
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
                                BentoPrimaryPillButton(
                                    text = "Embed Native Text & Save Copy",
                                    containerColor = cs.secondary,
                                    contentColor = cs.onSecondary,
                                    enabled = newNativeText.isNotBlank() && !toolsState.isBusy,
                                    onClick = {
                                        onAddNativeText(selectedPage, newNativeText, newFontSize, newYFraction)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("content_add_text_button")
                                )
                            }
                        }

                        item(key = "detected_runs_header") {
                            HorizontalDivider(color = cs.outlineVariant)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Detected Editable Text Runs on Page ${selectedPage + 1}",
                                style = MaterialTheme.typography.titleSmall,
                                color = cs.secondary
                            )
                        }

                        if (toolsState.inspectedTextRuns.isEmpty()) {
                            item(key = "no_runs") {
                                BentoCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "No uncompressed WinAnsi text runs detected on this page. Scanned pages require Offline OCR first.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(toolsState.inspectedTextRuns, key = { "${it.pageIndex}_${it.index}" }) { run ->
                                val isPicked = findText == run.text
                                BentoCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    borderColor = if (isPicked) cs.secondary else cs.outlineVariant,
                                    borderWidth = if (isPicked) 1.5.dp else 1.dp,
                                    contentPadding = PaddingValues(14.dp),
                                    onClick = {
                                        findText = run.text
                                        replaceText = run.text
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        BentoPillBadge(
                                            text = "${run.operatorName} #${run.index + 1}",
                                            tone = if (isPicked) BentoBadgeTone.INDIGO else BentoBadgeTone.NEUTRAL,
                                            useMono = true
                                        )
                                        if (isPicked) {
                                            BentoPillBadge(text = "Selected", tone = BentoBadgeTone.EMERALD)
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(text = run.text, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("content_editor_images_list")
                    ) {
                        if (toolsState.inspectedImages.isEmpty()) {
                            item(key = "no_images") {
                                BentoCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "No embedded PDImageXObject images found on page ${selectedPage + 1}.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(toolsState.inspectedImages, key = { it.resourceName }) { img ->
                                BentoCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        BentoTintedIconBox(
                                            painter = painterResource(R.drawable.ic_document),
                                            containerColor = cs.secondaryContainer,
                                            iconTint = cs.onSecondaryContainer
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Image /${img.resourceName}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = cs.onSurface
                                            )
                                            Text(
                                                text = "${img.width} × ${img.height} px",
                                                style = BentoMonoStyle,
                                                color = cs.onSurfaceVariant
                                            )
                                        }
                                        BentoPrimaryPillButton(
                                            text = "Replace",
                                            enabled = !toolsState.isBusy,
                                            onClick = { onReplaceEmbeddedImage(selectedPage, img.resourceName) },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                            modifier = Modifier.testTag("replace_image_${img.resourceName}")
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
