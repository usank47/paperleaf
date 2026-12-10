package com.example.paperleaf.ui.tools

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.paperleaf.ui.components.BentoBadgeTone
import com.example.paperleaf.ui.components.BentoCard
import com.example.paperleaf.ui.components.BentoHeaderIconButton
import com.example.paperleaf.ui.components.BentoMotionDefaults
import com.example.paperleaf.ui.components.BentoPillBadge
import com.example.paperleaf.ui.components.BentoPrimaryPillButton
import com.example.paperleaf.ui.components.bentoPressScale
import com.example.paperleaf.viewmodel.ToolsOperationState
import com.example.ui.theme.BentoIndigo
import com.example.ui.theme.BentoMonoStyle
import com.example.ui.theme.bentoCardColor

/**
 * Paperleaf — Bento Ink Visual Page Organizer
 * Supports Rotate, Reorder, Delete, Duplicate, Insert Blank Page, Crop Margins, and Extract Selected Pages
 * with an adaptive Tablet Inspector Pane on wide screens (>= 840.dp).
 */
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
    val cs = MaterialTheme.colorScheme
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

    val allSelected = pageOrder.isNotEmpty() && selectedPositions.size == pageOrder.size

    Scaffold(
        containerColor = cs.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = bentoCardColor(),
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (toolsState.isBusy) {
                            LinearProgressIndicator(
                                color = cs.secondary,
                                trackColor = cs.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(toolsState.busyLabel, style = BentoMonoStyle, color = cs.onSurfaceVariant)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OrganizerPillAction(
                                label = "Rotate",
                                icon = Icons.Filled.Refresh,
                                enabled = selectedOriginalIndices.isNotEmpty() && !toolsState.isBusy,
                                onClick = { onRotateSelected(selectedOriginalIndices) },
                                modifier = Modifier.testTag("organizer_rotate_button")
                            )
                            OrganizerPillAction(
                                label = "Left",
                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                enabled = selectedPositions.size == 1 && selectedPositions.first() > 0 && !toolsState.isBusy,
                                onClick = {
                                    val pos = selectedPositions.first()
                                    val item = pageOrder.removeAt(pos)
                                    pageOrder.add(pos - 1, item)
                                    selectedPositions = setOf(pos - 1)
                                },
                                modifier = Modifier.testTag("organizer_move_left_button")
                            )
                            OrganizerPillAction(
                                label = "Right",
                                icon = Icons.AutoMirrored.Filled.ArrowForward,
                                enabled = selectedPositions.size == 1 && selectedPositions.first() < pageOrder.lastIndex && !toolsState.isBusy,
                                onClick = {
                                    val pos = selectedPositions.first()
                                    val item = pageOrder.removeAt(pos)
                                    pageOrder.add(pos + 1, item)
                                    selectedPositions = setOf(pos + 1)
                                },
                                modifier = Modifier.testTag("organizer_move_right_button")
                            )
                            OrganizerPillAction(
                                label = "Duplicate",
                                icon = Icons.Filled.Add,
                                enabled = selectedOriginalIndices.isNotEmpty() && !toolsState.isBusy,
                                onClick = { onDuplicateSelected(selectedOriginalIndices) },
                                modifier = Modifier.testTag("organizer_duplicate_button")
                            )
                            // Primary Ink Pill Extract CTA
                            OrganizerPillAction(
                                label = if (selectedOriginalIndices.isNotEmpty()) "Extract (${selectedOriginalIndices.size})" else "Extract",
                                icon = null,
                                enabled = selectedOriginalIndices.isNotEmpty() && !toolsState.isBusy,
                                containerColor = cs.primary,
                                contentColor = cs.onPrimary,
                                onClick = { onExtractSelected(selectedOriginalIndices.sorted()) },
                                modifier = Modifier.testTag("organizer_extract_button")
                            )
                            OrganizerPillAction(
                                label = "Crop",
                                icon = Icons.Filled.Edit,
                                enabled = selectedOriginalIndices.isNotEmpty() && !toolsState.isBusy,
                                onClick = { onCropSelected(selectedOriginalIndices) },
                                modifier = Modifier.testTag("organizer_crop_button")
                            )
                            OrganizerPillAction(
                                label = "Delete",
                                icon = Icons.Filled.Delete,
                                enabled = selectedOriginalIndices.isNotEmpty() && selectedOriginalIndices.size < pageCount && !toolsState.isBusy,
                                containerColor = cs.errorContainer,
                                contentColor = cs.onErrorContainer,
                                onClick = { onDeleteSelected(selectedOriginalIndices) },
                                modifier = Modifier.testTag("organizer_delete_button")
                            )
                        }

                        if (hasOrderChanged || toolsState.lastCreatedPdfUri != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (hasOrderChanged) {
                                    BentoPrimaryPillButton(
                                        text = "Save New Page Order",
                                        enabled = !toolsState.isBusy,
                                        onClick = { onSaveReordered(pageOrder.toList()) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("organizer_save_order_button")
                                    )
                                }
                                if (toolsState.lastCreatedPdfUri != null) {
                                    BentoPrimaryPillButton(
                                        text = "Open Saved PDF",
                                        containerColor = cs.tertiary,
                                        contentColor = cs.onTertiary,
                                        onClick = onOpenResultPdf,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("organizer_open_result_button")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Bento Organizer Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BentoHeaderIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Navigate back",
                    onClick = onBack,
                    modifier = Modifier.testTag("organizer_back_button")
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Organize Pages",
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurface
                    )
                    Text(
                        text = "${selectedPositions.size} selected · $pageCount pages · $documentName",
                        style = BentoMonoStyle,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (selectedOriginalIndices.isNotEmpty()) {
                    BentoPrimaryPillButton(
                        text = "Export",
                        enabled = !toolsState.isBusy,
                        onClick = { onExtractSelected(selectedOriginalIndices.sorted()) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            // Select All / Insert Blank Bento Strip
            BentoCard(
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = {
                            selectedPositions = if (allSelected) emptySet()
                            else pageOrder.indices.toSet()
                        },
                        shape = CircleShape,
                        color = if (allSelected) cs.primary else cs.surfaceContainer,
                        contentColor = if (allSelected) cs.onPrimary else cs.onSurface,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = if (allSelected) "Clear All" else "Select All",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }

                    Surface(
                        onClick = {
                            val after = selectedOriginalIndices.maxOrNull() ?: (pageCount - 1)
                            onInsertBlankAfter(after)
                        },
                        enabled = !toolsState.isBusy && pageCount > 0,
                        shape = CircleShape,
                        color = cs.secondaryContainer,
                        contentColor = cs.onSecondaryContainer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("organizer_insert_blank_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Blank Page",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp)
                            )
                        }
                    }
                }
            }

            // Adaptive Grid + Tablet Right Inspector Pane
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val showInspectorPane = maxWidth >= 800.dp
                val gridColumns = if (maxWidth >= 600.dp) GridCells.Adaptive(minSize = 140.dp) else GridCells.Fixed(2)

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LazyVerticalGrid(
                        columns = gridColumns,
                        contentPadding = PaddingValues(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("organizer_page_grid")
                    ) {
                        itemsIndexed(pageOrder, key = { pos, orig -> "${pos}_$orig" }) { pos, origIndex ->
                            val isSelected = pos in selectedPositions
                            OrganizerPageBentoTile(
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

                    if (showInspectorPane) {
                        BentoCard(
                            modifier = Modifier
                                .width(248.dp)
                                .fillMaxHeight(),
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Text("Selection Inspector", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${selectedPositions.size} of $pageCount selected",
                                style = BentoMonoStyle,
                                color = cs.secondary
                            )
                            Spacer(Modifier.height(12.dp))
                            HorizontalDivider(color = cs.outlineVariant)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "All page operations save a clean non-destructive copy to your chosen folder without overwriting the original PDF.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrganizerPillAction(
    label: String,
    icon: ImageVector?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (enabled) containerColor else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.60f),
        animationSpec = tween(180),
        label = "organizer_pill_bg"
    )
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .bentoPressScale(interactionSource, pressedScale = 0.94f, enabled = enabled)
            .minimumInteractiveComponentSize(),
        shape = CircleShape,
        color = bg,
        contentColor = if (enabled) contentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Text(text = label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp))
        }
    }
}

@Composable
private fun OrganizerPageBentoTile(
    displayPosition: Int,
    originalPageIndex: Int,
    isSelected: Boolean,
    renderThumbnail: suspend (Int, Int) -> Bitmap?,
    onToggleSelect: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var bmp by remember(originalPageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(originalPageIndex) {
        bmp = renderThumbnail(originalPageIndex, 240)
    }

    val selectionScale by animateFloatAsState(
        targetValue = if (isSelected) 0.97f else 1f,
        animationSpec = BentoMotionDefaults.SnappySpring,
        label = "organizer_tile_scale"
    )
    val thumbAlpha by animateFloatAsState(
        targetValue = if (bmp != null) 1f else 0f,
        animationSpec = tween(200),
        label = "organizer_thumb_alpha"
    )

    BentoCard(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = selectionScale
                scaleY = selectionScale
            }
            .testTag("organizer_tile_$originalPageIndex"),
        borderColor = if (isSelected) cs.secondary else cs.outlineVariant,
        borderWidth = if (isSelected) 2.dp else 1.dp,
        contentPadding = PaddingValues(10.dp),
        onClick = onToggleSelect
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White)
                .border(1.dp, Color(0xFFD4D4DC), RoundedCornerShape(10.dp))
        ) {
            val current = bmp
            if (current != null && !current.isRecycled) {
                Image(
                    bitmap = current.asImageBitmap(),
                    contentDescription = "Page ${originalPageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = thumbAlpha }
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "${originalPageIndex + 1}",
                        style = BentoMonoStyle,
                        color = Color(0xFF4A4A54)
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isSelected,
                enter = BentoMotionDefaults.popScaleEnter(),
                exit = BentoMotionDefaults.popScaleExit(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Selected",
                    tint = BentoIndigo,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            BentoPillBadge(
                text = if (displayPosition == originalPageIndex + 1) {
                    "Page $displayPosition"
                } else {
                    "#$displayPosition (was ${originalPageIndex + 1})"
                },
                tone = if (isSelected) BentoBadgeTone.INK else BentoBadgeTone.NEUTRAL,
                useMono = true
            )
        }
    }
}
