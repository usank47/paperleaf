package com.example.paperleaf.pdf

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSInteger
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDAppearanceContentStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.font.encoding.WinAnsiEncoding
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceEntry
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.File

enum class PdfFormFieldKind {
    TEXT,
    CHECKBOX,
    DROPDOWN,
    RADIO,
    OTHER
}

data class PdfFormFieldItem(
    val fullyQualifiedName: String,
    val label: String,
    val kind: PdfFormFieldKind,
    val currentValue: String,
    val isChecked: Boolean = false,
    val options: List<String> = emptyList(),
    val isReadOnly: Boolean = false,
    val pageIndex: Int = 0
)

data class PdfFormInspection(
    val hasAcroForm: Boolean = false,
    val hasXfa: Boolean = false,
    val fields: List<PdfFormFieldItem> = emptyList()
)

class ReadOnlyFormFieldException(fieldName: String) :
    IllegalStateException("Field \"$fieldName\" is marked ReadOnly and cannot be modified.")

/**
 * Genuine Apache PDFBox AcroForm inspector & writer supporting:
 * - Text fields (`PDTextField`) — `CAN-FORM-001`
 * - Checkboxes (`PDCheckBox`) with synchronized `/V`, `/AS`, and clean `/AP /N` streams — `CAN-FORM-002`
 * - Dropdown / ComboBox (`PDComboBox`) with synchronized `/V`, `/I`, and clean `/AP /N` stream — `CAN-FORM-010`
 * - Strict ReadOnly field enforcement (`CAN-FORM-013`)
 * - XFA detection without corrupting source bytes (`CAN-FORM-006`)
 * - Selected-field and whole-form Reset (`CAN-FORM-003`)
 *
 * Explicitly builds clean, strictly Flate-decodable `/AP /N` appearance streams and NEVER silently
 * flattens the AcroForm.
 */
object PdfBoxFormEngine {

    fun inspectForm(
        sourceFile: File,
        password: String? = null
    ): PdfFormInspection {
        loadDoc(sourceFile, password).use { doc ->
            val acroForm = doc.documentCatalog.acroForm ?: return PdfFormInspection()
            val hasXfa = acroForm.hasXFA()
            val pageLookup = buildPageIndexMap(doc)
            val fields = mutableListOf<PdfFormFieldItem>()

            for (field in acroForm.fieldTree) {
                val widgets = field.widgets
                if (widgets.isEmpty()) continue
                val firstPage = widgets.firstNotNullOfOrNull { w ->
                    w.page?.let { p -> pageLookup[p.cosObject] }
                } ?: 0
                val readOnly = isEffectivelyReadOnly(field)
                val label = field.alternateFieldName?.takeIf { it.isNotBlank() }
                    ?: field.partialName?.takeIf { it.isNotBlank() }
                    ?: field.fullyQualifiedName

                when (field) {
                    is PDTextField -> fields.add(
                        PdfFormFieldItem(
                            fullyQualifiedName = field.fullyQualifiedName,
                            label = label,
                            kind = PdfFormFieldKind.TEXT,
                            currentValue = field.value.orEmpty(),
                            isReadOnly = readOnly,
                            pageIndex = firstPage
                        )
                    )
                    is PDCheckBox -> fields.add(
                        PdfFormFieldItem(
                            fullyQualifiedName = field.fullyQualifiedName,
                            label = label,
                            kind = PdfFormFieldKind.CHECKBOX,
                            currentValue = field.value.orEmpty(),
                            isChecked = field.isChecked,
                            isReadOnly = readOnly,
                            pageIndex = firstPage
                        )
                    )
                    is PDComboBox -> {
                        val selected = field.value.firstOrNull().orEmpty()
                        val opts = field.optionsDisplayValues?.takeIf { it.isNotEmpty() }
                            ?: field.options
                            ?: emptyList()
                        fields.add(
                            PdfFormFieldItem(
                                fullyQualifiedName = field.fullyQualifiedName,
                                label = label,
                                kind = PdfFormFieldKind.DROPDOWN,
                                currentValue = selected,
                                options = opts,
                                isReadOnly = readOnly,
                                pageIndex = firstPage
                            )
                        )
                    }
                    is PDRadioButton -> fields.add(
                        PdfFormFieldItem(
                            fullyQualifiedName = field.fullyQualifiedName,
                            label = label,
                            kind = PdfFormFieldKind.RADIO,
                            currentValue = field.value.orEmpty(),
                            options = field.onValues?.toList() ?: emptyList(),
                            isReadOnly = readOnly,
                            pageIndex = firstPage
                        )
                    )
                    else -> {
                        // Skip non-terminal container fields or signature fields cleanly
                    }
                }
            }
            return PdfFormInspection(
                hasAcroForm = true,
                hasXfa = hasXfa,
                fields = fields
            )
        }
    }

    fun setTextFieldValue(
        sourceFile: File,
        outputFile: File,
        fieldName: String,
        newValue: String,
        password: String? = null
    ) {
        loadDoc(sourceFile, password).use { doc ->
            val acroForm = doc.documentCatalog.acroForm
                ?: throw IllegalStateException("Document contains no AcroForm.")
            val field = acroForm.getField(fieldName) as? PDTextField
                ?: throw IllegalArgumentException("Text field \"$fieldName\" not found.")
            if (isEffectivelyReadOnly(field)) {
                throw ReadOnlyFormFieldException(fieldName)
            }

            val safeText = sanitizeToWinAnsi(newValue)
            field.value = safeText
            for (widget in field.widgets) {
                widget.cosObject.setString(COSName.V, safeText)
                applyCleanTextAppearance(doc, widget, safeText)
            }
            acroForm.needAppearances = false
            doc.save(outputFile)
        }
    }

    fun setCheckboxValue(
        sourceFile: File,
        outputFile: File,
        fieldName: String,
        checked: Boolean,
        password: String? = null
    ) {
        loadDoc(sourceFile, password).use { doc ->
            val acroForm = doc.documentCatalog.acroForm
                ?: throw IllegalStateException("Document contains no AcroForm.")
            val field = acroForm.getField(fieldName) as? PDCheckBox
                ?: throw IllegalArgumentException("Checkbox \"$fieldName\" not found.")
            if (isEffectivelyReadOnly(field)) {
                throw ReadOnlyFormFieldException(fieldName)
            }

            val onName = resolveCheckboxOnStateName(field)
            if (checked) {
                field.cosObject.setName(COSName.V, onName)
            } else {
                field.cosObject.setName(COSName.V, COSName.Off.name)
            }

            for (widget in field.widgets) {
                val targetState = if (checked) onName else COSName.Off.name
                widget.cosObject.setName(COSName.V, targetState)
                widget.cosObject.setName(COSName.AS, targetState)
                applyCleanCheckboxAppearance(doc, widget, onName)
            }
            acroForm.needAppearances = false
            doc.save(outputFile)
        }
    }

    fun setDropdownValue(
        sourceFile: File,
        outputFile: File,
        fieldName: String,
        selectedOption: String,
        password: String? = null
    ) {
        loadDoc(sourceFile, password).use { doc ->
            val acroForm = doc.documentCatalog.acroForm
                ?: throw IllegalStateException("Document contains no AcroForm.")
            val field = acroForm.getField(fieldName) as? PDComboBox
                ?: throw IllegalArgumentException("Dropdown field \"$fieldName\" not found.")
            if (isEffectivelyReadOnly(field)) {
                throw ReadOnlyFormFieldException(fieldName)
            }

            val exportOpts = field.options ?: emptyList()
            val displayOpts = field.optionsDisplayValues?.takeIf { it.isNotEmpty() } ?: exportOpts
            val optionIndex = displayOpts.indexOf(selectedOption).takeIf { it >= 0 }
                ?: exportOpts.indexOf(selectedOption)

            val safeValue = sanitizeToWinAnsi(selectedOption)
            if (optionIndex >= 0 && optionIndex < exportOpts.size) {
                field.setValue(exportOpts[optionIndex])
                val idxArr = COSArray().apply { add(COSInteger.get(optionIndex.toLong())) }
                field.cosObject.setItem(COSName.I, idxArr)
            } else {
                field.cosObject.setString(COSName.V, safeValue)
                field.cosObject.removeItem(COSName.I)
            }

            val displayed = if (optionIndex in displayOpts.indices) {
                sanitizeToWinAnsi(displayOpts[optionIndex])
            } else {
                safeValue
            }
            for (widget in field.widgets) {
                widget.cosObject.setString(COSName.V, field.value.firstOrNull() ?: safeValue)
                if (optionIndex >= 0) {
                    widget.cosObject.setItem(COSName.I, COSArray().apply { add(COSInteger.get(optionIndex.toLong())) })
                }
                applyCleanTextAppearance(doc, widget, displayed)
            }
            acroForm.needAppearances = false
            doc.save(outputFile)
        }
    }

    /**
     * Resets either a specific [fieldName] or all editable (non-ReadOnly) fields in the AcroForm.
     * ReadOnly fields are strictly preserved (`CAN-FORM-003`, `CAN-FORM-013`).
     */
    fun resetFields(
        sourceFile: File,
        outputFile: File,
        fieldName: String? = null,
        password: String? = null
    ): Int {
        var resetCount = 0
        loadDoc(sourceFile, password).use { doc ->
            val acroForm = doc.documentCatalog.acroForm
                ?: throw IllegalStateException("Document contains no AcroForm.")
            val targets: List<PDField> = if (fieldName != null) {
                val single = acroForm.getField(fieldName)
                    ?: throw IllegalArgumentException("Field \"$fieldName\" not found.")
                if (isEffectivelyReadOnly(single)) {
                    throw ReadOnlyFormFieldException(fieldName)
                }
                listOf(single)
            } else {
                acroForm.fieldTree.filterNot { isEffectivelyReadOnly(it) }
            }

            for (field in targets) {
                when (field) {
                    is PDTextField -> {
                        val def = sanitizeToWinAnsi(field.defaultValue.orEmpty())
                        field.value = def
                        for (widget in field.widgets) {
                            widget.cosObject.setString(COSName.V, def)
                            applyCleanTextAppearance(doc, widget, def)
                        }
                        resetCount++
                    }
                    is PDCheckBox -> {
                        val onName = resolveCheckboxOnStateName(field)
                        field.cosObject.setName(COSName.V, COSName.Off.name)
                        for (widget in field.widgets) {
                            widget.cosObject.setName(COSName.V, COSName.Off.name)
                            widget.cosObject.setName(COSName.AS, COSName.Off.name)
                            applyCleanCheckboxAppearance(doc, widget, onName)
                        }
                        resetCount++
                    }
                    is PDComboBox -> {
                        val def = field.defaultValue?.firstOrNull().orEmpty()
                        if (def.isNotEmpty()) {
                            field.setValue(def)
                        } else {
                            field.cosObject.removeItem(COSName.V)
                            field.cosObject.removeItem(COSName.I)
                        }
                        for (widget in field.widgets) {
                            if (def.isNotEmpty()) widget.cosObject.setString(COSName.V, def)
                            else {
                                widget.cosObject.removeItem(COSName.V)
                                widget.cosObject.removeItem(COSName.I)
                            }
                            applyCleanTextAppearance(doc, widget, sanitizeToWinAnsi(def))
                        }
                        resetCount++
                    }
                }
            }
            acroForm.needAppearances = false
            doc.save(outputFile)
        }
        return resetCount
    }

    private fun isEffectivelyReadOnly(field: PDField): Boolean {
        if (field.isReadOnly) return true
        // Also check widget-level Ff bit 1 (ReadOnly = 1) or annotation ReadOnly flag (bit 6 = 64)
        return field.widgets.isNotEmpty() && field.widgets.all { w ->
            val widgetFf = w.cosObject.getInt(COSName.FF, 0)
            (widgetFf and 1) != 0 || w.isReadOnly
        }
    }

    private fun resolveCheckboxOnStateName(field: PDCheckBox): String {
        val fromField = runCatching { field.onValue }.getOrNull()?.takeIf { it.isNotBlank() && it != "Off" }
        if (fromField != null) return fromField
        for (widget in field.widgets) {
            val normal = widget.appearance?.normalAppearance
            if (normal != null && normal.isSubDictionary) {
                val key = normal.subDictionary.keys.firstOrNull { it != COSName.Off }
                if (key != null && key.name.isNotBlank()) return key.name
            }
        }
        return "Yes"
    }

    private fun applyCleanTextAppearance(
        doc: PDDocument,
        widget: PDAnnotationWidget,
        text: String
    ) {
        val rect = widget.rectangle ?: PDRectangle(0f, 0f, 120f, 20f)
        val w = rect.width.coerceAtLeast(10f)
        val h = rect.height.coerceAtLeast(10f)

        val stream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, w, h)
            resources = PDResources()
        }
        PDAppearanceContentStream(stream).use { cs ->
            // Clean white background + subtle border so no stale glyphs can ever show through
            cs.setNonStrokingColor(1f, 1f, 1f)
            cs.addRect(0f, 0f, w, h)
            cs.fill()
            cs.setStrokingColor(0.55f, 0.55f, 0.55f)
            cs.setLineWidth(0.75f)
            cs.addRect(0.5f, 0.5f, (w - 1f).coerceAtLeast(1f), (h - 1f).coerceAtLeast(1f))
            cs.stroke()

            if (text.isNotEmpty()) {
                val font = PDType1Font.HELVETICA
                val fontSize = (h * 0.58f).coerceIn(8f, 14f)
                val baselineY = ((h - fontSize) / 2f + 2f).coerceIn(2f, (h - 2f).coerceAtLeast(2f))
                cs.beginText()
                cs.setNonStrokingColor(0.08f, 0.08f, 0.08f)
                cs.setFont(font, fontSize)
                cs.newLineAtOffset(4f, baselineY)
                cs.showText(text.replace("\r", "").replace("\n", " "))
                cs.endText()
            }
        }
        widget.appearance = PDAppearanceDictionary().apply { setNormalAppearance(stream) }
    }

    private fun applyCleanCheckboxAppearance(
        doc: PDDocument,
        widget: PDAnnotationWidget,
        onStateName: String
    ) {
        val rect = widget.rectangle ?: PDRectangle(0f, 0f, 16f, 16f)
        val w = rect.width.coerceAtLeast(10f)
        val h = rect.height.coerceAtLeast(10f)

        val onStream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, w, h)
            resources = PDResources()
        }
        PDAppearanceContentStream(onStream).use { cs ->
            cs.setNonStrokingColor(1f, 1f, 1f)
            cs.addRect(0f, 0f, w, h)
            cs.fill()
            cs.setStrokingColor(0.18f, 0.42f, 0.31f)
            cs.setLineWidth(1.2f)
            cs.addRect(0.6f, 0.6f, (w - 1.2f).coerceAtLeast(1f), (h - 1.2f).coerceAtLeast(1f))
            cs.stroke()
            // Crisp checkmark
            cs.setLineWidth((minOf(w, h) * 0.14f).coerceIn(1.2f, 3f))
            cs.moveTo(w * 0.20f, h * 0.50f)
            cs.lineTo(w * 0.42f, h * 0.25f)
            cs.lineTo(w * 0.80f, h * 0.76f)
            cs.stroke()
        }

        val offStream = PDAppearanceStream(doc).apply {
            bBox = PDRectangle(0f, 0f, w, h)
            resources = PDResources()
        }
        PDAppearanceContentStream(offStream).use { cs ->
            cs.setNonStrokingColor(1f, 1f, 1f)
            cs.addRect(0f, 0f, w, h)
            cs.fill()
            cs.setStrokingColor(0.45f, 0.45f, 0.45f)
            cs.setLineWidth(1.0f)
            cs.addRect(0.6f, 0.6f, (w - 1.2f).coerceAtLeast(1f), (h - 1.2f).coerceAtLeast(1f))
            cs.stroke()
        }

        val subDict = COSDictionary().apply {
            setItem(COSName.getPDFName(onStateName), onStream.cosObject)
            setItem(COSName.Off, offStream.cosObject)
        }
        val ap = PDAppearanceDictionary()
        ap.setNormalAppearance(PDAppearanceEntry(subDict))
        widget.appearance = ap
    }

    private fun buildPageIndexMap(doc: PDDocument): Map<COSDictionary, Int> {
        val map = HashMap<COSDictionary, Int>()
        for (i in 0 until doc.numberOfPages) {
            map[doc.getPage(i).cosObject] = i
        }
        return map
    }

    private fun sanitizeToWinAnsi(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch == '\n' || ch == '\t' -> sb.append(' ')
                WinAnsiEncoding.INSTANCE.contains(ch.code) -> sb.append(ch)
                ch.code in 32..126 -> sb.append(ch)
                else -> sb.append(' ')
            }
        }
        return sb.toString()
    }

    private fun loadDoc(file: File, password: String?): PDDocument {
        return if (password.isNullOrEmpty()) PDDocument.load(file) else PDDocument.load(file, password)
    }
}
