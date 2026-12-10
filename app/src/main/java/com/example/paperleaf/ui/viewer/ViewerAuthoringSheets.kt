package com.example.paperleaf.ui.viewer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.paperleaf.pdf.NormalizedPoint
import com.example.paperleaf.pdf.PdfAnnotationItem
import com.example.paperleaf.pdf.PdfAnnotationKind
import com.example.paperleaf.pdf.PdfFormFieldItem
import com.example.paperleaf.pdf.PdfFormFieldKind
import com.example.paperleaf.pdf.PdfFormInspection
import com.example.paperleaf.pdf.PdfInternalLink
import com.example.paperleaf.pdf.TextMarkupKind
import com.example.ui.theme.bentoCardColor
import kotlin.math.roundToInt

private val ANNOTATION_PALETTE = listOf(
    "Forest" to Triple(0.18f, 0.42f, 0.31f),
    "Sun" to Triple(0.98f, 0.84f, 0.20f),
    "Coral" to Triple(0.86f, 0.24f, 0.22f),
    "Sky" to Triple(0.16f, 0.48f, 0.85f),
    "Ink" to Triple(0.12f, 0.12f, 0.14f)
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnnotationsStudioSheet(
    pageIndex: Int,
    annotations: List<PdfAnnotationItem>,
    canUndo: Boolean,
    canRedo: Boolean,
    authorName: String,
    onAddInk: (List<List<NormalizedPoint>>, Triple<Float, Float, Float>, Float, Float, Boolean) -> Unit,
    onAddMarkup: (TextMarkupKind, String, Triple<Float, Float, Float>, Float, String?) -> Unit,
    onAddStickyNote: (Float, Float, String, Triple<Float, Float, Float>) -> Unit,
    onUpdateInk: (String, Float, Float, Float, Triple<Float, Float, Float>?, Float?, Float?) -> Unit,
    onUpdateMarkupStyle: (String, Triple<Float, Float, Float>?, Float?) -> Unit,
    onSetNote: (String, String) -> Unit,
    onClearNoteOnly: (String) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSaveCopy: () -> Unit,
    onCopiedNotice: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Ink, 1=Markup, 2=Note, 3=List
    var colorIndex by remember { mutableIntStateOf(0) }
    var strokeWidth by remember { mutableFloatStateOf(3f) }
    var opacity by remember { mutableFloatStateOf(0.85f) }
    var snapToShape by remember { mutableStateOf(false) }

    // Ink sketch strokes in normalized coordinates
    val liveStrokes = remember { mutableStateListOf<List<NormalizedPoint>>() }
    var currentStroke by remember { mutableStateOf<List<NormalizedPoint>>(emptyList()) }

    // Text markup inputs
    var markupKind by remember { mutableStateOf(TextMarkupKind.HIGHLIGHT) }
    var markupQuery by remember { mutableStateOf("") }
    var markupNote by remember { mutableStateOf("") }
    var markupOpacity by remember { mutableFloatStateOf(0.45f) }

    // Sticky note input
    var stickyText by remember { mutableStateOf("") }

    // Edit note dialog for existing annotation
    var editingNoteTarget by remember { mutableStateOf<PdfAnnotationItem?>(null) }
    var editingNoteDraft by remember { mutableStateOf("") }

    val selectedColor = ANNOTATION_PALETTE[colorIndex].second

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "PDF Annotations — Page ${pageIndex + 1}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (authorName.isNotBlank()) "Local author: $authorName" else "No author name set (Settings)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = onUndo,
                        enabled = canUndo,
                        modifier = Modifier.testTag("studio_undo_button")
                    ) { Text("Undo") }
                    TextButton(
                        onClick = onRedo,
                        enabled = canRedo,
                        modifier = Modifier.testTag("studio_redo_button")
                    ) { Text("Redo") }
                    FilledTonalButton(
                        onClick = onSaveCopy,
                        modifier = Modifier.testTag("studio_save_copy_button")
                    ) { Text("Save Copy") }
                }
            }

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Ink") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Markup") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Note") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("List (${annotations.size})") })
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        // Color swatches
                        ColorSwatchRow(selectedIndex = colorIndex, onSelect = { colorIndex = it })
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text("Width ${strokeWidth.roundToInt()}pt", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(86.dp))
                            Slider(value = strokeWidth, onValueChange = { strokeWidth = it }, valueRange = 1f..12f, modifier = Modifier.weight(1f))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text("Opacity ${(opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(96.dp))
                            Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.15f..1f, modifier = Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Snap straight lines & boxes to PDF shapes", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = snapToShape, onCheckedChange = { snapToShape = it })
                        }

                        // Drawing pad mapped to normalized PDF page space
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .testTag("ink_drawing_pad")
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                val ny = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                currentStroke = listOf(NormalizedPoint(nx, ny))
                                            },
                                            onDrag = { change, _ ->
                                                val pos = change.position
                                                val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                val ny = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                currentStroke = currentStroke + NormalizedPoint(nx, ny)
                                            },
                                            onDragEnd = {
                                                if (currentStroke.size >= 2) {
                                                    liveStrokes.add(currentStroke)
                                                }
                                                currentStroke = emptyList()
                                            }
                                        )
                                    }
                            ) {
                                val composeColor = Color(selectedColor.first, selectedColor.second, selectedColor.third, opacity)
                                val all = liveStrokes + listOfNotNull(currentStroke.takeIf { it.size >= 2 })
                                for (stroke in all) {
                                    val path = Path()
                                    stroke.forEachIndexed { idx, pt ->
                                        val px = pt.x * size.width
                                        val py = pt.y * size.height
                                        if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                    }
                                    drawPath(
                                        path = path,
                                        color = composeColor,
                                        style = Stroke(width = strokeWidth * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { liveStrokes.clear(); currentStroke = emptyList() },
                                enabled = liveStrokes.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) { Text("Clear Pad") }
                            Button(
                                onClick = {
                                    val copy = liveStrokes.toList()
                                    liveStrokes.clear()
                                    onAddInk(copy, selectedColor, strokeWidth, opacity, snapToShape)
                                },
                                enabled = liveStrokes.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("apply_ink_button")
                            ) { Text("Apply to PDF") }
                        }
                    }

                    1 -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                TextMarkupKind.HIGHLIGHT to "Highlight",
                                TextMarkupKind.UNDERLINE to "Underline",
                                TextMarkupKind.STRIKEOUT to "Strikeout"
                            ).forEach { (kind, label) ->
                                FilterChip(
                                    selected = markupKind == kind,
                                    onClick = {
                                        markupKind = kind
                                        markupOpacity = if (kind == TextMarkupKind.HIGHLIGHT) 0.45f else 1.0f
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("markup_kind_${kind.name.lowercase()}")
                                )
                            }
                        }
                        ColorSwatchRow(selectedIndex = colorIndex, onSelect = { colorIndex = it })
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text("Opacity ${(markupOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(96.dp))
                            Slider(value = markupOpacity, onValueChange = { markupOpacity = it }, valueRange = 0.15f..1f, modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(
                            value = markupQuery,
                            onValueChange = { markupQuery = it },
                            label = { Text("Exact word or phrase on page ${pageIndex + 1}") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("markup_phrase_input")
                        )
                        OutlinedTextField(
                            value = markupNote,
                            onValueChange = { markupNote = it },
                            label = { Text("Optional attached note") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                onAddMarkup(
                                    markupKind,
                                    markupQuery.trim(),
                                    selectedColor,
                                    markupOpacity,
                                    markupNote.trim().takeIf { it.isNotEmpty() }
                                )
                                markupQuery = ""
                                markupNote = ""
                            },
                            enabled = markupQuery.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("apply_markup_button")
                        ) { Text("Add ${markupKind.name.lowercase().replaceFirstChar { it.uppercase() }} Annotation") }
                    }

                    2 -> {
                        ColorSwatchRow(selectedIndex = colorIndex, onSelect = { colorIndex = it })
                        OutlinedTextField(
                            value = stickyText,
                            onValueChange = { stickyText = it },
                            label = { Text("Sticky note contents") },
                            minLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sticky_note_input")
                        )
                        Button(
                            onClick = {
                                onAddStickyNote(0.15f, 0.18f, stickyText.trim(), selectedColor)
                                stickyText = ""
                            },
                            enabled = stickyText.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("apply_sticky_note_button")
                        ) { Text("Place Sticky Note on Page ${pageIndex + 1}") }
                    }

                    3 -> {
                        if (annotations.isEmpty()) {
                            Text(
                                text = "No user annotations on page ${pageIndex + 1}. Add Ink, Highlight, Underline, Strikeout, or Sticky Note above.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            annotations.forEach { item ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = bentoCardColor(),
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${item.kind.name} · ${(item.opacity * 100).roundToInt()}% opacity",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            IconButton(
                                                onClick = { onDeleteAnnotation(item.id) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("delete_annot_${item.id}")
                                            ) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Delete annotation")
                                            }
                                        }
                                        if (!item.author.isNullOrBlank()) {
                                            Text("Author: ${item.author}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                        if (!item.contents.isNullOrBlank()) {
                                            Text(
                                                text = "Note: ${item.contents}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    editingNoteTarget = item
                                                    editingNoteDraft = item.contents.orEmpty()
                                                }
                                            ) { Text(if (item.contents.isNullOrBlank()) "Attach Note" else "Edit Note") }

                                            if (!item.contents.isNullOrBlank()) {
                                                OutlinedButton(
                                                    onClick = {
                                                        clipboard.setText(AnnotatedString(item.contents))
                                                        onCopiedNotice("Copied note text to clipboard.")
                                                    }
                                                ) { Text("Copy Note") }

                                                if (item.kind != PdfAnnotationKind.STICKY_NOTE) {
                                                    OutlinedButton(
                                                        onClick = { onClearNoteOnly(item.id) }
                                                    ) { Text("Clear Note Only") }
                                                }
                                            }

                                            if (item.kind == PdfAnnotationKind.INK) {
                                                OutlinedButton(
                                                    onClick = {
                                                        onUpdateInk(item.id, 18f, -12f, 1.0f, selectedColor, null, opacity)
                                                    }
                                                ) { Text("Nudge & Restyle") }
                                            } else if (item.kind == PdfAnnotationKind.HIGHLIGHT ||
                                                item.kind == PdfAnnotationKind.UNDERLINE ||
                                                item.kind == PdfAnnotationKind.STRIKEOUT
                                            ) {
                                                OutlinedButton(
                                                    onClick = { onUpdateMarkupStyle(item.id, selectedColor, markupOpacity) }
                                                ) { Text("Apply Color/Opacity") }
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
    }

    editingNoteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { editingNoteTarget = null },
            title = { Text("Annotation Note") },
            text = {
                OutlinedTextField(
                    value = editingNoteDraft,
                    onValueChange = { editingNoteDraft = it },
                    label = { Text("Note contents") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSetNote(target.id, editingNoteDraft.trim())
                        editingNoteTarget = null
                    }
                ) { Text("Save Note") }
            },
            dismissButton = {
                TextButton(onClick = { editingNoteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ColorSwatchRow(selectedIndex: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        ANNOTATION_PALETTE.forEachIndexed { idx, (name, rgb) ->
            val selected = idx == selectedIndex
            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                border = BorderStroke(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { onSelect(idx) }
                    .testTag("annot_color_${name.lowercase()}")
            ) {
                Box(
                    modifier = Modifier
                        .padding(if (selected) 3.dp else 1.5.dp)
                        .clip(CircleShape)
                        .background(Color(rgb.first, rgb.second, rgb.third))
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AcroFormFillerSheet(
    inspection: PdfFormInspection,
    formSuggestionsEnabled: Boolean,
    formSuggestions: List<String>,
    canUndo: Boolean,
    canRedo: Boolean,
    onSetText: (String, String) -> Unit,
    onSetCheckbox: (String, Boolean) -> Unit,
    onSetDropdown: (String, String) -> Unit,
    onResetField: (String) -> Unit,
    onResetAll: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSaveCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    var activeIndex by remember(inspection.fields.size) { mutableIntStateOf(0) }
    var showResetAllConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Interactive Form Fields", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onUndo, enabled = canUndo) { Text("Undo") }
                    TextButton(onClick = onRedo, enabled = canRedo) { Text("Redo") }
                    FilledTonalButton(onClick = onSaveCopy) { Text("Save Copy") }
                }
            }

            if (inspection.hasXfa) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "This PDF uses dynamic XFA forms, which are unsupported in offline editing. Original document bytes remain untouched.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else if (!inspection.hasAcroForm || inspection.fields.isEmpty()) {
                Text(
                    text = "No interactive AcroForm fields were detected in this PDF.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // Stitch Bento Ink Form Progress Card
                val editableFields = inspection.fields.filter { !it.isReadOnly }
                val filledCount = editableFields.count { field ->
                    when (field.kind) {
                        PdfFormFieldKind.CHECKBOX -> field.isChecked
                        else -> field.currentValue.isNotBlank()
                    }
                }
                val totalEditable = editableFields.size.coerceAtLeast(1)
                val progressFraction = filledCount.toFloat() / totalEditable.toFloat()
                val progressPct = (progressFraction * 100f).roundToInt()

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = bentoCardColor(),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Form Progress ($filledCount / ${editableFields.size})",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "$progressPct%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            if (progressFraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondary)
                                )
                            }
                        }
                    }
                }

                // Floating Pill Field Stepper (`Prev | Field X / N | Next | Reset`)
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Field ${activeIndex + 1} / ${inspection.fields.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { activeIndex = (activeIndex - 1).coerceAtLeast(0) },
                                enabled = activeIndex > 0,
                                shape = CircleShape,
                                modifier = Modifier.testTag("form_prev_field_button")
                            ) { Text("Prev") }
                            Button(
                                onClick = { activeIndex = (activeIndex + 1).coerceAtMost(inspection.fields.lastIndex) },
                                enabled = activeIndex < inspection.fields.lastIndex,
                                shape = CircleShape,
                                modifier = Modifier.testTag("form_next_field_button")
                            ) { Text("Next") }
                            TextButton(
                                onClick = { showResetAllConfirm = true },
                                modifier = Modifier.testTag("form_reset_all_button")
                            ) { Text("Reset") }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    inspection.fields.forEachIndexed { idx, field ->
                        FormFieldEditorCard(
                            field = field,
                            isFocused = idx == activeIndex,
                            suggestions = if (formSuggestionsEnabled) formSuggestions else emptyList(),
                            onFocus = { activeIndex = idx },
                            onSetText = { onSetText(field.fullyQualifiedName, it) },
                            onSetCheckbox = { onSetCheckbox(field.fullyQualifiedName, it) },
                            onSetDropdown = { onSetDropdown(field.fullyQualifiedName, it) },
                            onResetField = { onResetField(field.fullyQualifiedName) }
                        )
                    }
                }
            }
        }
    }

    if (showResetAllConfirm) {
        AlertDialog(
            onDismissRequest = { showResetAllConfirm = false },
            title = { Text("Reset editable form fields?") },
            text = { Text("All editable text, checkbox, and dropdown fields will return to their default values. Read-only fields will remain unchanged.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetAllConfirm = false
                        onResetAll()
                    }
                ) { Text("Reset All") }
            },
            dismissButton = {
                TextButton(onClick = { showResetAllConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormFieldEditorCard(
    field: PdfFormFieldItem,
    isFocused: Boolean,
    suggestions: List<String>,
    onFocus: () -> Unit,
    onSetText: (String) -> Unit,
    onSetCheckbox: (Boolean) -> Unit,
    onSetDropdown: (String) -> Unit,
    onResetField: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isFocused) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f)
        else bentoCardColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = if (isFocused) 2.dp else 1.dp,
            color = if (isFocused) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onFocus)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${field.label} (p.${field.pageIndex + 1})",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (field.isReadOnly) {
                    Text(
                        text = "Read-Only",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    TextButton(onClick = onResetField) { Text("Reset") }
                }
            }

            when (field.kind) {
                PdfFormFieldKind.TEXT -> {
                    var draft by remember(field.fullyQualifiedName, field.currentValue) {
                        mutableStateOf(field.currentValue)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { if (!field.isReadOnly) draft = it },
                            enabled = !field.isReadOnly,
                            readOnly = field.isReadOnly,
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("form_text_${field.fullyQualifiedName}")
                        )
                        if (!field.isReadOnly) {
                            Button(
                                onClick = { onSetText(draft) },
                                enabled = draft != field.currentValue
                            ) { Text("Apply") }
                        }
                    }
                    if (!field.isReadOnly && suggestions.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            suggestions.take(5).forEach { chipVal ->
                                FilterChip(
                                    selected = false,
                                    onClick = { draft = chipVal; onSetText(chipVal) },
                                    label = { Text(chipVal) }
                                )
                            }
                        }
                    }
                }

                PdfFormFieldKind.CHECKBOX -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = field.isChecked,
                            enabled = !field.isReadOnly,
                            onCheckedChange = { if (!field.isReadOnly) onSetCheckbox(it) },
                            modifier = Modifier.testTag("form_checkbox_${field.fullyQualifiedName}")
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (field.isChecked) "Checked" else "Unchecked", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                PdfFormFieldKind.DROPDOWN -> {
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(
                            onClick = { if (!field.isReadOnly) expanded = true },
                            enabled = !field.isReadOnly,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("form_dropdown_${field.fullyQualifiedName}")
                        ) {
                            Text(field.currentValue.ifBlank { "Select option…" })
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            field.options.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(opt) },
                                    onClick = {
                                        expanded = false
                                        onSetDropdown(opt)
                                    }
                                )
                            }
                        }
                    }
                }

                else -> {
                    Text(
                        text = "Current value: ${field.currentValue.ifBlank { "(empty)" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageLinksSheet(
    pageIndex: Int,
    links: List<PdfInternalLink>,
    onNavigateToPage: (Int) -> Unit,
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Internal Links on Page ${pageIndex + 1}",
                style = MaterialTheme.typography.titleMedium
            )
            if (links.isEmpty()) {
                Text(
                    text = "No internal PDF links found on this page.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                links.forEachIndexed { idx, link ->
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onNavigateToPage(link.destinationPageIndex)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("page_link_item_$idx")
                    ) {
                        Text(link.label)
                    }
                }
            }
        }
    }
}
