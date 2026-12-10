package com.example.paperleaf.ui.viewer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.paperleaf.data.PageColorFilter
import com.example.paperleaf.data.ReadingMode
import com.example.paperleaf.pdf.ReadAloudState
import com.example.paperleaf.viewmodel.SplitCompareState
import com.example.paperleaf.viewmodel.ViewerTab
import kotlin.math.roundToInt

@Composable
fun ViewerTabStrip(
    tabs: List<ViewerTab>,
    activeTabId: String?,
    isSplitActive: Boolean,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onOpenNewTab: () -> Unit,
    onToggleSplit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .fillMaxWidth()
            .testTag("viewer_tab_strip")
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tabs.forEach { tab ->
                val isSelected = tab.id == activeTabId
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .clickable { onSelectTab(tab.id) }
                        .testTag("viewer_tab_${tab.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tab.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 136.dp)
                        )
                        if (tabs.size > 1) {
                            IconButton(
                                onClick = { onCloseTab(tab.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close tab ${tab.displayName}",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            IconButton(
                onClick = onOpenNewTab,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("viewer_new_tab_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Open another PDF in new tab"
                )
            }

            FilterChip(
                selected = isSplitActive,
                onClick = onToggleSplit,
                label = { Text(if (isSplitActive) "Exit Split" else "Split Compare") },
                modifier = Modifier.testTag("viewer_split_toggle_chip")
            )
        }
    }
}

@Composable
fun SplitCompareHeaderBar(
    splitState: SplitCompareState,
    onToggleSync: () -> Unit,
    onCloseSplit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("split_compare_header")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${splitState.secondaryDisplayName} (${splitState.secondaryPageIndex + 1}/${splitState.secondaryPageCount.coerceAtLeast(1)})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = splitState.syncScroll,
                onClick = onToggleSync,
                label = { Text("Sync") },
                modifier = Modifier.testTag("split_sync_chip")
            )
            IconButton(
                onClick = onCloseSplit,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("split_close_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close split view"
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReadingDisplayBottomSheet(
    readingMode: ReadingMode,
    pageColorFilter: PageColorFilter,
    reflowFontScale: Float,
    reflowLineSpacing: Float = 1.55f,
    readAloudState: ReadAloudState,
    onReadingModeChange: (ReadingMode) -> Unit,
    onPageColorFilterChange: (PageColorFilter) -> Unit,
    onReflowFontScaleChange: (Float) -> Unit,
    onReflowLineSpacingChange: (Float) -> Unit = {},
    onResetReflowTypography: () -> Unit = {},
    onToggleReadAloud: () -> Unit,
    onReadAloudRateChange: (Float) -> Unit,
    onSelectReadAloudVoice: (String) -> Unit = {},
    onPrintPdf: () -> Unit,
    onOpenCopyTextSheet: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Reading Display & Accessibility",
                style = MaterialTheme.typography.titleMedium
            )

            // 1. Reading Modes
            Text(
                text = "Reading mode",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    ReadingMode.CONTINUOUS_VERTICAL to "Continuous",
                    ReadingMode.SINGLE_PAGE_HORIZONTAL to "Single Page",
                    ReadingMode.TWO_PAGE_SPREAD to "Two-Page Spread",
                    ReadingMode.REFLOW_READER to "Reflow (Liquid)"
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = readingMode == mode,
                        onClick = { onReadingModeChange(mode) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("reading_mode_${mode.name.lowercase()}")
                    )
                }
            }

            if (readingMode == ReadingMode.REFLOW_READER) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Reflow text size (${(reflowFontScale * 100).roundToInt()}%)",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.width(170.dp)
                    )
                    Slider(
                        value = reflowFontScale,
                        onValueChange = onReflowFontScaleChange,
                        valueRange = 0.8f..2.2f,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Line spacing (${"%.2f".format(reflowLineSpacing)}x)",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.width(170.dp)
                    )
                    Slider(
                        value = reflowLineSpacing,
                        onValueChange = onReflowLineSpacingChange,
                        valueRange = 1.15f..2.2f,
                        modifier = Modifier.weight(1f)
                    )
                }
                TextButton(
                    onClick = onResetReflowTypography,
                    modifier = Modifier.testTag("reflow_reset_typography_button")
                ) {
                    Text("Reset Reflow Typography")
                }
            }

            // 2. Page Color Filter (Sepia / Night Ink)
            Text(
                text = "Page color rendering",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    PageColorFilter.ORIGINAL to "Original",
                    PageColorFilter.SEPIA to "Sepia Paper",
                    PageColorFilter.NIGHT_INVERTED to "Night Inverted"
                ).forEach { (filter, label) ->
                    FilterChip(
                        selected = pageColorFilter == filter,
                        onClick = { onPageColorFilterChange(filter) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("page_color_${filter.name.lowercase()}")
                    )
                }
            }

            HorizontalDivider()

            // 3. Read Aloud (Text-to-Speech)
            Text(
                text = "Read Aloud (Offline Text-to-Speech)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onToggleReadAloud,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("read_aloud_toggle_button")
                ) {
                    Icon(
                        imageVector = if (readAloudState.isSpeaking) Icons.Filled.Close else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (readAloudState.isSpeaking) "Stop Reading" else "Read Current Page")
                }
                Text(
                    text = "${readAloudState.speechRate}x",
                    style = MaterialTheme.typography.labelLarge
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { rate ->
                    FilterChip(
                        selected = kotlin.math.abs(readAloudState.speechRate - rate) < 0.05f,
                        onClick = { onReadAloudRateChange(rate) },
                        label = { Text("${rate}x") }
                    )
                }
            }
            if (readAloudState.availableOfflineVoices.isNotEmpty()) {
                Text(
                    text = "Installed offline voices",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    readAloudState.availableOfflineVoices.take(8).forEach { voice ->
                        FilterChip(
                            selected = readAloudState.selectedVoiceName == voice.name,
                            onClick = { onSelectReadAloudVoice(voice.name) },
                            label = { Text(voice.displayLabel) }
                        )
                    }
                }
            }
            readAloudState.statusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            HorizontalDivider()

            // 4. Print & Universal Copy Text
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onPrintPdf()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("viewer_print_button")
                ) {
                    Text("Print PDF")
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenCopyTextSheet()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("viewer_copy_text_button")
                ) {
                    Text("Select / Copy Text")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageTextCopySheet(
    pageIndex: Int,
    extractPageText: suspend (Int) -> String,
    onCopiedNotice: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var pageText by remember(pageIndex) { mutableStateOf<String?>(null) }

    LaunchedEffect(pageIndex) {
        pageText = extractPageText(pageIndex)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Page ${pageIndex + 1} Text",
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(
                    enabled = !pageText.isNullOrBlank(),
                    onClick = {
                        val content = pageText.orEmpty()
                        clipboard.setText(AnnotatedString(content))
                        onCopiedNotice("Copied page ${pageIndex + 1} text to clipboard.")
                        onDismiss()
                    },
                    modifier = Modifier.testTag("copy_all_page_text_button")
                ) {
                    Text("Copy All")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            val content = pageText
            if (content == null) {
                CircularProgressIndicator(strokeWidth = 2.dp)
            } else if (content.isBlank()) {
                Text(
                    text = "No embedded text found on this page. Use Tools → Offline OCR to recognize scanned text.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                SelectionContainer {
                    Text(
                        text = content,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    )
                }
            }
        }
    }
}
