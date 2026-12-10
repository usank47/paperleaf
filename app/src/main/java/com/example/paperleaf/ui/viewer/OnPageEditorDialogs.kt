package com.example.paperleaf.ui.viewer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.paperleaf.pdf.FreeTextAlign
import com.example.paperleaf.pdf.FreeTextFontFamily
import com.example.paperleaf.pdf.FreeTextStyle
import com.example.paperleaf.pdf.PageTextBlock
import com.example.paperleaf.pdf.PdfAnnotationItem
import com.example.paperleaf.pdf.PdfAnnotationKind
import com.example.paperleaf.pdf.PdfFormFieldItem
import kotlin.math.roundToInt

internal data class SwatchPreset(
    val label: String,
    val rgb: Triple<Float, Float, Float>,
    val color: Color
)

internal val INK_AND_SHAPE_SWATCHES = listOf(
    SwatchPreset("Forest", Triple(0.11f, 0.36f, 0.25f), Color(0xFF1D5C40)),
    SwatchPreset("Crimson", Triple(0.82f, 0.16f, 0.16f), Color(0xFFD12929)),
    SwatchPreset("Cobalt", Triple(0.12f, 0.38f, 0.78f), Color(0xFF1F61C7)),
    SwatchPreset("Charcoal", Triple(0.12f, 0.14f, 0.16f), Color(0xFF1F2429)),
    SwatchPreset("Amber", Triple(0.88f, 0.56f, 0.08f), Color(0xFFE08F14)),
    SwatchPreset("Plum", Triple(0.55f, 0.18f, 0.68f), Color(0xFF8C2EAD))
)

internal val MARKUP_SWATCHES = listOf(
    SwatchPreset("Sun", Triple(1.0f, 0.90f, 0.22f), Color(0xFFFFE538)),
    SwatchPreset("Mint", Triple(0.45f, 0.90f, 0.60f), Color(0xFF73E699)),
    SwatchPreset("Sky", Triple(0.42f, 0.80f, 1.0f), Color(0xFF6BCCFF)),
    SwatchPreset("Rose", Triple(1.0f, 0.55f, 0.66f), Color(0xFFFF8CA8)),
    SwatchPreset("Peach", Triple(1.0f, 0.72f, 0.38f), Color(0xFFFFB861)),
    SwatchPreset("Crimson", Triple(0.84f, 0.18f, 0.20f), Color(0xFFD62E33))
)

@Composable
internal fun ColorSwatchRow(
    swatches: List<SwatchPreset>,
    selectedRgb: Triple<Float, Float, Float>,
    onSelect: (Triple<Float, Float, Float>) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        swatches.forEach { preset ->
            val selected = preset.rgb == selectedRgb
            Box(
                modifier = Modifier
                    .size(if (selected) 32.dp else 26.dp)
                    .clip(CircleShape)
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
                    .padding(if (selected) 3.dp else 1.5.dp)
                    .clip(CircleShape)
                    .background(preset.color)
                    .clickable { onSelect(preset.rgb) }
                    .semantics { contentDescription = "${preset.label} color" }
            )
        }
    }
}

@Composable
internal fun StickyNoteComposerDialog(
    title: String,
    initialText: String = "",
    initialColor: Triple<Float, Float, Float> = Triple(1.0f, 0.86f, 0.24f),
    showColorPicker: Boolean = true,
    onConfirm: (String, Triple<Float, Float, Float>) -> Unit,
    onDismiss: () -> Unit
) {
    var noteText by remember(initialText) { mutableStateOf(initialText) }
    var colorRgb by remember(initialColor) { mutableStateOf(initialColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Comment / Note") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onpage_note_input")
                )
                if (showColorPicker) {
                    ColorSwatchRow(
                        swatches = MARKUP_SWATCHES,
                        selectedRgb = colorRgb,
                        onSelect = { colorRgb = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = noteText.trim()
                    if (trimmed.isNotEmpty()) onConfirm(trimmed, colorRgb)
                },
                enabled = noteText.trim().isNotEmpty(),
                modifier = Modifier.testTag("onpage_note_confirm")
            ) {
                Text("Save Note")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FreeTextComposerDialog(
    title: String,
    initialText: String = "",
    initialStyle: FreeTextStyle = FreeTextStyle(),
    onConfirm: (String, FreeTextStyle) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(initialText) { mutableStateOf(initialText) }
    var fontFamily by remember(initialStyle) { mutableStateOf(initialStyle.fontFamily) }
    var bold by remember(initialStyle) { mutableStateOf(initialStyle.bold) }
    var italic by remember(initialStyle) { mutableStateOf(initialStyle.italic) }
    var fontSize by remember(initialStyle) { mutableFloatStateOf(initialStyle.fontSizePt) }
    var colorRgb by remember(initialStyle) { mutableStateOf(initialStyle.textColorRgb) }
    var align by remember(initialStyle) { mutableStateOf(initialStyle.align) }
    var fillBg by remember(initialStyle) { mutableStateOf(initialStyle.fillBackground) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Text") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onpage_freetext_input")
                )
                Text("Font & Style", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FreeTextFontFamily.entries.forEach { fam ->
                        FilterChip(
                            selected = fontFamily == fam,
                            onClick = { fontFamily = fam },
                            label = { Text(fam.label) }
                        )
                    }
                    FilterChip(
                        selected = bold,
                        onClick = { bold = !bold },
                        label = { Text("B", fontWeight = FontWeight.Bold) }
                    )
                    FilterChip(
                        selected = italic,
                        onClick = { italic = !italic },
                        label = { Text("I") }
                    )
                }
                Text("Alignment", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FreeTextAlign.entries.forEach { a ->
                        FilterChip(
                            selected = align == a,
                            onClick = { align = a },
                            label = { Text(a.label) }
                        )
                    }
                }
                Text("Size: ${fontSize.roundToInt()} pt", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = fontSize,
                    onValueChange = { fontSize = it },
                    valueRange = 9f..36f
                )
                Text("Color", style = MaterialTheme.typography.labelMedium)
                ColorSwatchRow(
                    swatches = INK_AND_SHAPE_SWATCHES,
                    selectedRgb = colorRgb,
                    onSelect = { colorRgb = it }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Callout background fill", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = fillBg, onCheckedChange = { fillBg = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = text.trim()
                    if (trimmed.isNotEmpty()) {
                        onConfirm(
                            trimmed,
                            FreeTextStyle(
                                fontFamily = fontFamily,
                                bold = bold,
                                italic = italic,
                                fontSizePt = fontSize,
                                textColorRgb = colorRgb,
                                align = align,
                                fillBackground = fillBg
                            )
                        )
                    }
                },
                enabled = text.trim().isNotEmpty(),
                modifier = Modifier.testTag("onpage_freetext_confirm")
            ) {
                Text("Place Text")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun AnnotationStyleDialog(
    annotation: PdfAnnotationItem,
    onApplyInk: (Triple<Float, Float, Float>, Float, Float) -> Unit,
    onApplyMarkup: (Triple<Float, Float, Float>, Float) -> Unit,
    onDismiss: () -> Unit
) {
    val isMarkup = annotation.kind in listOf(
        PdfAnnotationKind.HIGHLIGHT,
        PdfAnnotationKind.UNDERLINE,
        PdfAnnotationKind.STRIKEOUT
    )
    var colorRgb by remember(annotation.id) { mutableStateOf(annotation.colorRgb) }
    var opacity by remember(annotation.id) { mutableFloatStateOf(annotation.opacity.coerceIn(0.2f, 1.0f)) }
    var strokeWidth by remember(annotation.id) { mutableFloatStateOf(annotation.strokeWidthPt.coerceIn(1f, 12f)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Style ${annotation.kind.name.lowercase().replaceFirstChar { it.uppercase() }}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Color", style = MaterialTheme.typography.labelMedium)
                ColorSwatchRow(
                    swatches = if (isMarkup) MARKUP_SWATCHES else INK_AND_SHAPE_SWATCHES,
                    selectedRgb = colorRgb,
                    onSelect = { colorRgb = it }
                )
                Text("Opacity: ${(opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.2f..1.0f)
                if (!isMarkup) {
                    Text("Stroke Width: ${"%.1f".format(strokeWidth)} pt", style = MaterialTheme.typography.labelMedium)
                    Slider(value = strokeWidth, onValueChange = { strokeWidth = it }, valueRange = 1f..12f)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (isMarkup) {
                    onApplyMarkup(colorRgb, opacity)
                } else {
                    onApplyInk(colorRgb, strokeWidth, opacity)
                }
            }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun DirectTextBlockEditDialog(
    block: PageTextBlock,
    onRewriteInPlace: (findText: String, replaceText: String) -> Unit,
    onPlaceFreeTextInstead: (newText: String, style: FreeTextStyle) -> Unit,
    onDismiss: () -> Unit
) {
    var editedText by remember(block.id) { mutableStateOf(block.text) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (block.isEditable) "Edit Page Text" else "Font-Restricted Text Block") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val bannerBg = if (block.isEditable) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                }
                val bannerFg = if (block.isEditable) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onErrorContainer
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = bannerBg,
                    contentColor = bannerFg,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Font: ${block.fontName} (${block.fontSizePt.roundToInt()} pt)",
                            style = MaterialTheme.typography.labelMedium,
                            color = bannerFg
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (block.isEditable) {
                                "Direct PDF content-stream edit supported. Rewrites text in place without masking."
                            } else {
                                block.ineligibleReason
                                    ?: "Subset/CID font cannot be rewritten in-place safely. You can place a styled FreeText box instead."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = bannerFg.copy(alpha = 0.90f)
                        )
                    }
                }
                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    label = { Text("Text content") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onpage_edit_text_input")
                )
            }
        },
        confirmButton = {
            if (block.isEditable) {
                Button(
                    onClick = {
                        if (editedText.isNotBlank() && editedText != block.text) {
                            onRewriteInPlace(block.text, editedText)
                        } else {
                            onDismiss()
                        }
                    },
                    enabled = editedText.isNotBlank(),
                    modifier = Modifier.testTag("onpage_edit_text_rewrite_confirm")
                ) {
                    Text("Rewrite In-Place")
                }
            } else {
                Button(
                    onClick = {
                        if (editedText.isNotBlank()) {
                            onPlaceFreeTextInstead(
                                editedText,
                                FreeTextStyle(
                                    fontSizePt = block.fontSizePt.coerceIn(9f, 32f),
                                    fillBackground = true
                                )
                            )
                        }
                    },
                    enabled = editedText.isNotBlank(),
                    modifier = Modifier.testTag("onpage_edit_text_freetext_fallback")
                ) {
                    Text("Place Text Box")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (block.isEditable) {
                    OutlinedButton(
                        onClick = {
                            if (editedText.isNotBlank()) {
                                onPlaceFreeTextInstead(
                                    editedText,
                                    FreeTextStyle(fontSizePt = block.fontSizePt.coerceIn(9f, 32f))
                                )
                            }
                        }
                    ) {
                        Text("As Text Box")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DirectFormFieldDialog(
    field: PdfFormFieldItem,
    formSuggestionsEnabled: Boolean,
    formSuggestions: List<String>,
    onCommitText: (String) -> Unit,
    onCommitDropdown: (String) -> Unit,
    onResetField: () -> Unit,
    onDismiss: () -> Unit
) {
    var valueText by remember(field.fullyQualifiedName, field.currentValue) { mutableStateOf(field.currentValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(field.label.ifBlank { field.fullyQualifiedName }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (field.isReadOnly) {
                    Text(
                        text = "This form field is marked read-only by the PDF and cannot be edited.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (field.options.isNotEmpty()) {
                    Text("Select an option:", style = MaterialTheme.typography.labelMedium)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        field.options.forEach { option ->
                            val selected = option == field.currentValue
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onCommitDropdown(option) }
                            ) {
                                Text(
                                    text = option,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = valueText,
                        onValueChange = { valueText = it },
                        label = { Text("Field value") },
                        singleLine = false,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onpage_form_text_input")
                    )
                    if (formSuggestionsEnabled && formSuggestions.isNotEmpty()) {
                        Text("Saved suggestions", style = MaterialTheme.typography.labelSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            formSuggestions.take(6).forEach { suggestion ->
                                SuggestionChip(
                                    onClick = { valueText = suggestion },
                                    label = { Text(suggestion) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!field.isReadOnly && field.options.isEmpty()) {
                Button(
                    onClick = { onCommitText(valueText) },
                    modifier = Modifier.testTag("onpage_form_text_save")
                ) {
                    Text("Apply")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!field.isReadOnly) {
                    TextButton(onClick = onResetField) { Text("Reset") }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}
