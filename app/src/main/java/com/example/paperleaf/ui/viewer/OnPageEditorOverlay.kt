package com.example.paperleaf.ui.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.paperleaf.data.PageColorFilter
import com.example.paperleaf.pdf.AnnotationTool
import com.example.paperleaf.pdf.FreeTextStyle
import com.example.paperleaf.pdf.NormRect
import com.example.ui.theme.BentoCoral
import com.example.ui.theme.BentoDarkError
import com.example.ui.theme.BentoDarkSecondary
import com.example.ui.theme.BentoIndigo
import com.example.ui.theme.bentoCardColor
import com.example.paperleaf.pdf.NormalizedPoint
import com.example.paperleaf.pdf.PageAnnotationBox
import com.example.paperleaf.pdf.PageFormWidgetBox
import com.example.paperleaf.pdf.PageImageBox
import com.example.paperleaf.pdf.PageInteractiveGeometry
import com.example.paperleaf.pdf.PageTextBlock
import com.example.paperleaf.pdf.PdfAnnotationKind
import com.example.paperleaf.pdf.PdfBoxPageGeometry
import com.example.paperleaf.pdf.PdfFormFieldKind
import com.example.paperleaf.pdf.PdfPageSize
import com.example.paperleaf.pdf.ShapeKind
import com.example.paperleaf.pdf.TextMarkupKind
import com.example.paperleaf.pdf.WordSelectionResult
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class DragInteractionMode {
    NONE,
    DRAW_INK,
    DRAW_SHAPE,
    SELECT_WORDS,
    MOVE_ANNOTATION,
    RESIZE_ANNOTATION,
    MOVE_IMAGE,
    RESIZE_IMAGE
}

/**
 * Unified Acrobat-style Direct On-Page Interactive PDF Editing Canvas.
 *
 * Places the rendered PDF page [Image] and the interactive touch/Canvas overlay inside the EXACT
 * SAME `aspectRatio` [Box] so normalized `(0f..1f, 0f..1f)` PDF geometry stays pixel-aligned at
 * every screen size, orientation, and zoom level.
 */
@Composable
fun InteractiveEditPageCanvas(
    pageIndex: Int,
    pageCount: Int,
    draftVersion: Int,
    activeTool: AnnotationTool,
    pageColorFilter: PageColorFilter,
    pageGeometry: PageInteractiveGeometry,
    isMutatingDocument: Boolean,
    formSuggestionsEnabled: Boolean,
    formSuggestions: List<String>,
    getPageSize: suspend (Int) -> PdfPageSize?,
    renderPage: suspend (Int, Int) -> Bitmap?,
    onPageChanged: (Int) -> Unit,
    onAddInk: (List<List<NormalizedPoint>>, Triple<Float, Float, Float>, Float, Float, Boolean) -> Unit,
    onAddMarkupWithQuads: (TextMarkupKind, FloatArray, Triple<Float, Float, Float>, Float, String?) -> Unit,
    onAddShape: (ShapeKind, NormalizedPoint, NormalizedPoint, Triple<Float, Float, Float>, Float, Float) -> Unit,
    onAddStickyNote: (Float, Float, String, Triple<Float, Float, Float>) -> Unit,
    onAddFreeText: (NormRect, String, FreeTextStyle) -> Unit,
    onUpdateFreeText: (String, String, FreeTextStyle) -> Unit,
    onMoveOrResizeAnnotation: (String, NormRect) -> Unit,
    onUpdateInkStyle: (String, Triple<Float, Float, Float>, Float, Float) -> Unit,
    onUpdateMarkupStyle: (String, Triple<Float, Float, Float>, Float) -> Unit,
    onSetNote: (String, String) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onReplaceTextOnPage: (String, String) -> Unit,
    onRequestInsertImage: (NormRect) -> Unit,
    onRequestReplaceImage: (String) -> Unit,
    onTransformImage: (String, Int, NormRect) -> Unit,
    onDeleteImage: (String, Int) -> Unit,
    onSetFormText: (String, String) -> Unit,
    onSetFormCheckbox: (String, Boolean) -> Unit,
    onSetFormDropdown: (String, String) -> Unit,
    onResetFormField: (String) -> Unit,
    onResetFormAll: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colorFilter = remember(pageColorFilter) { pageColorFilterToComposeFilter(pageColorFilter) }
    val canvasBackground = when (pageColorFilter) {
        PageColorFilter.ORIGINAL -> MaterialTheme.colorScheme.surfaceContainer
        PageColorFilter.SEPIA -> Color(0xFFEDE4D3)
        PageColorFilter.NIGHT_INVERTED -> Color(0xFF121212)
    }
    val pageCardColor = when (pageColorFilter) {
        PageColorFilter.ORIGINAL -> Color.White
        PageColorFilter.SEPIA -> Color(0xFFF6EFE2)
        PageColorFilter.NIGHT_INVERTED -> Color(0xFF181818)
    }

    var aspectRatio by remember(pageIndex) { mutableFloatStateOf(0.707f) }
    var bitmap by remember(pageIndex, draftVersion) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(pageIndex, draftVersion) { mutableStateOf(true) }
    var zoomScale by remember { mutableFloatStateOf(1f) }

    // Active tool style preferences
    var inkColorRgb by remember { mutableStateOf(INK_AND_SHAPE_SWATCHES[0].rgb) }
    var inkStrokeWidthPt by remember { mutableFloatStateOf(3.0f) }
    var inkOpacity by remember { mutableFloatStateOf(1.0f) }
    var snapToShape by remember { mutableStateOf(false) }
    var markupColorRgb by remember { mutableStateOf(MARKUP_SWATCHES[0].rgb) }

    // Selection & inline composer state
    var selectedAnnotationId by remember(pageIndex, draftVersion, activeTool) { mutableStateOf<String?>(null) }
    var selectedImageKey by remember(pageIndex, draftVersion, activeTool) { mutableStateOf<Pair<String, Int>?>(null) }
    var activeWordSelection by remember(pageIndex, draftVersion, activeTool) { mutableStateOf<WordSelectionResult?>(null) }
    var activeFormIndex by remember(pageIndex, draftVersion) { mutableIntStateOf(0) }

    // Live drag preview state
    var dragMode by remember(pageIndex, activeTool) { mutableStateOf(DragInteractionMode.NONE) }
    var liveStrokePoints by remember { mutableStateOf<List<NormalizedPoint>>(emptyList()) }
    var dragStartNorm by remember { mutableStateOf<NormalizedPoint?>(null) }
    var dragCurrentNorm by remember { mutableStateOf<NormalizedPoint?>(null) }
    var previewRect by remember { mutableStateOf<NormRect?>(null) }
    var initialDragRect by remember { mutableStateOf<NormRect?>(null) }

    // Inline modal state
    var pendingStickyNotePoint by remember { mutableStateOf<NormalizedPoint?>(null) }
    var pendingFreeTextRect by remember { mutableStateOf<NormRect?>(null) }
    var editingFreeTextAnnot by remember { mutableStateOf<PageAnnotationBox?>(null) }
    var editingNoteAnnot by remember { mutableStateOf<PageAnnotationBox?>(null) }
    var stylingAnnot by remember { mutableStateOf<PageAnnotationBox?>(null) }
    var pendingWordSelectionNote by remember { mutableStateOf<WordSelectionResult?>(null) }
    var editingTextBlock by remember { mutableStateOf<PageTextBlock?>(null) }
    var editingFormWidget by remember { mutableStateOf<PageFormWidgetBox?>(null) }

    val selectedAnnotBox = remember(selectedAnnotationId, pageGeometry.annotations) {
        pageGeometry.annotations.firstOrNull { it.item.id == selectedAnnotationId }
    }
    val selectedImageBox = remember(selectedImageKey, pageGeometry.images) {
        selectedImageKey?.let { (res, occ) ->
            pageGeometry.images.firstOrNull { it.resourceName == res && it.occurrenceIndex == occ }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBackground)
            .testTag("interactive_edit_page_canvas")
    ) {
        val density = LocalDensity.current
        val renderWidthPx = remember(maxWidth, zoomScale) {
            val base = with(density) { (maxWidth - 24.dp).toPx() }.roundToInt().coerceIn(480, 2048)
            (base * if (zoomScale > 1.4f) 1.4f else 1f).roundToInt().coerceIn(480, 2048)
        }

        LaunchedEffect(pageIndex, renderWidthPx, draftVersion) {
            isLoading = true
            val size = getPageSize(pageIndex)
            if (size != null && size.widthPoints > 0 && size.heightPoints > 0) {
                aspectRatio = (size.widthPoints.toFloat() / size.heightPoints.toFloat()).coerceIn(0.35f, 2.8f)
            } else if (pageGeometry.pageWidthPt > 0f && pageGeometry.pageHeightPt > 0f) {
                aspectRatio = (pageGeometry.pageWidthPt / pageGeometry.pageHeightPt).coerceIn(0.35f, 2.8f)
            }
            bitmap = renderPage(pageIndex, renderWidthPx)
            isLoading = false
        }

        // Centered Zoomable PDF Page + Pixel-Aligned Direct Overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 114.dp, bottom = 148.dp, start = 12.dp, end = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val isDarkPaper = pageColorFilter == PageColorFilter.NIGHT_INVERTED
            val canvasAccent = if (isDarkPaper) BentoDarkSecondary else BentoIndigo
            val canvasSecondary = if (isDarkPaper) Color(0xFF60A5FA) else Color(0xFF1D4ED8)
            val canvasWarning = if (isDarkPaper) Color(0xFFFBBF24) else Color(0xFFB45309)
            val canvasError = if (isDarkPaper) BentoDarkError else BentoCoral
            val canvasReadOnly = if (isDarkPaper) Color(0xFFA1A1AA) else Color(0xFF52525B)
            val handleFillColor = if (isDarkPaper) Color(0xFF181818) else Color.White

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspectRatio)
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                    },
                shape = RoundedCornerShape(6.dp),
                color = pageCardColor,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isDarkPaper) Color(0xFF34343D) else Color(0xFFD4D4DC)
                ),
                shadowElevation = 4.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val bmp = bitmap
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Editable PDF page ${pageIndex + 1}",
                            contentScale = ContentScale.FillBounds,
                            colorFilter = colorFilter,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (isLoading) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = canvasAccent,
                                strokeWidth = 2.5.dp
                            )
                        }
                    }

                    // Pixel-aligned Interactive Overlay inside the exact same aspectRatio Box
                    // Uses paper-aware high-contrast colors so guides never disappear white-on-white in Dark Mode.
                    val primaryColor = canvasAccent
                    val tertiaryColor = canvasWarning
                    val errorColor = canvasError

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("onpage_interactive_overlay")
                            .pointerInput(
                                activeTool,
                                pageGeometry,
                                selectedAnnotationId,
                                selectedImageKey,
                                inkColorRgb,
                                inkStrokeWidthPt,
                                inkOpacity,
                                snapToShape,
                                markupColorRgb
                            ) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    fun Offset.toNorm() = NormalizedPoint(
                                        x = (x / w).coerceIn(0f, 1f),
                                        y = (y / h).coerceIn(0f, 1f)
                                    )
                                    val startPt = down.position.toNorm()
                                    dragStartNorm = startPt
                                    dragCurrentNorm = startPt
                                    var movedDistance = 0f

                                    // Determine drag interaction mode on pointer down
                                    when (activeTool) {
                                        AnnotationTool.PEN -> {
                                            dragMode = DragInteractionMode.DRAW_INK
                                            liveStrokePoints = listOf(startPt)
                                        }
                                        AnnotationTool.SHAPE_ARROW,
                                        AnnotationTool.SHAPE_RECT,
                                        AnnotationTool.SHAPE_CIRCLE -> {
                                            dragMode = DragInteractionMode.DRAW_SHAPE
                                        }
                                        AnnotationTool.HIGHLIGHTER,
                                        AnnotationTool.UNDERLINE,
                                        AnnotationTool.STRIKEOUT -> {
                                            dragMode = DragInteractionMode.SELECT_WORDS
                                            activeWordSelection = PdfBoxPageGeometry.resolveWordSelection(
                                                pageGeometry.words, startPt, startPt
                                            )
                                        }
                                        AnnotationTool.SELECT -> {
                                            val selAnnot = pageGeometry.annotations.firstOrNull { it.item.id == selectedAnnotationId }
                                            if (selAnnot != null && isNearBottomRightHandle(startPt, selAnnot.rect)) {
                                                dragMode = DragInteractionMode.RESIZE_ANNOTATION
                                                initialDragRect = selAnnot.rect
                                                previewRect = selAnnot.rect
                                            } else if (selAnnot != null && selAnnot.rect.contains(startPt.x, startPt.y, pad = 0.02f)) {
                                                dragMode = DragInteractionMode.MOVE_ANNOTATION
                                                initialDragRect = selAnnot.rect
                                                previewRect = selAnnot.rect
                                            } else {
                                                val hitAnnot = findAnnotationAt(pageGeometry.annotations, startPt)
                                                if (hitAnnot != null) {
                                                    selectedAnnotationId = hitAnnot.item.id
                                                    activeWordSelection = null
                                                    dragMode = DragInteractionMode.MOVE_ANNOTATION
                                                    initialDragRect = hitAnnot.rect
                                                    previewRect = hitAnnot.rect
                                                } else {
                                                    dragMode = DragInteractionMode.SELECT_WORDS
                                                }
                                            }
                                        }
                                        AnnotationTool.EDIT_IMAGE -> {
                                            val selImg = selectedImageKey?.let { (r, o) ->
                                                pageGeometry.images.firstOrNull { it.resourceName == r && it.occurrenceIndex == o }
                                            }
                                            if (selImg != null && isNearBottomRightHandle(startPt, selImg.rect)) {
                                                dragMode = DragInteractionMode.RESIZE_IMAGE
                                                initialDragRect = selImg.rect
                                                previewRect = selImg.rect
                                            } else if (selImg != null && selImg.rect.contains(startPt.x, startPt.y, pad = 0.02f)) {
                                                dragMode = DragInteractionMode.MOVE_IMAGE
                                                initialDragRect = selImg.rect
                                                previewRect = selImg.rect
                                            } else {
                                                val hitImg = findImageAt(pageGeometry.images, startPt)
                                                if (hitImg != null) {
                                                    selectedImageKey = hitImg.resourceName to hitImg.occurrenceIndex
                                                    dragMode = DragInteractionMode.MOVE_IMAGE
                                                    initialDragRect = hitImg.rect
                                                    previewRect = hitImg.rect
                                                } else {
                                                    dragMode = DragInteractionMode.NONE
                                                }
                                            }
                                        }
                                        else -> {
                                            dragMode = DragInteractionMode.NONE
                                        }
                                    }

                                    // Track pointer until lift
                                    var lastPos = down.position
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull() ?: break
                                        if (!change.pressed) {
                                            change.consume()
                                            break
                                        }
                                        val curPos = change.position
                                        movedDistance += hypot(curPos.x - lastPos.x, curPos.y - lastPos.y)
                                        lastPos = curPos
                                        val curPt = curPos.toNorm()
                                        dragCurrentNorm = curPt

                                        when (dragMode) {
                                            DragInteractionMode.DRAW_INK -> {
                                                change.consume()
                                                val prev = liveStrokePoints.lastOrNull()
                                                if (prev == null || hypot(curPt.x - prev.x, curPt.y - prev.y) > 0.004f) {
                                                    liveStrokePoints = liveStrokePoints + curPt
                                                }
                                            }
                                            DragInteractionMode.DRAW_SHAPE -> {
                                                change.consume()
                                            }
                                            DragInteractionMode.SELECT_WORDS -> {
                                                if (movedDistance > 8f) {
                                                    change.consume()
                                                    activeWordSelection = PdfBoxPageGeometry.resolveWordSelection(
                                                        pageGeometry.words, startPt, curPt
                                                    )
                                                }
                                            }
                                            DragInteractionMode.MOVE_ANNOTATION,
                                            DragInteractionMode.MOVE_IMAGE -> {
                                                val base = initialDragRect
                                                if (base != null && movedDistance > 6f) {
                                                    change.consume()
                                                    val dx = curPt.x - startPt.x
                                                    val dy = curPt.y - startPt.y
                                                    previewRect = translateNormRect(base, dx, dy)
                                                }
                                            }
                                            DragInteractionMode.RESIZE_ANNOTATION,
                                            DragInteractionMode.RESIZE_IMAGE -> {
                                                val base = initialDragRect
                                                if (base != null && movedDistance > 4f) {
                                                    change.consume()
                                                    previewRect = NormRect(
                                                        left = base.left,
                                                        top = base.top,
                                                        right = curPt.x.coerceIn(base.left + 0.04f, 0.99f),
                                                        bottom = curPt.y.coerceIn(base.top + 0.03f, 0.99f)
                                                    )
                                                }
                                            }
                                            DragInteractionMode.NONE -> Unit
                                        }
                                    }

                                    // Commit gesture on finger lift
                                    val endPt = dragCurrentNorm ?: startPt
                                    val isTap = movedDistance < 14f

                                    when (activeTool) {
                                        AnnotationTool.PEN -> {
                                            val pts = liveStrokePoints
                                            if (pts.size >= 2) {
                                                onAddInk(listOf(pts), inkColorRgb, inkStrokeWidthPt, inkOpacity, snapToShape)
                                            }
                                        }
                                        AnnotationTool.SHAPE_ARROW -> {
                                            if (!isTap) {
                                                onAddShape(ShapeKind.ARROW, startPt, endPt, inkColorRgb, inkStrokeWidthPt, inkOpacity)
                                            }
                                        }
                                        AnnotationTool.SHAPE_RECT -> {
                                            if (!isTap) {
                                                onAddShape(ShapeKind.RECTANGLE, startPt, endPt, inkColorRgb, inkStrokeWidthPt, inkOpacity)
                                            }
                                        }
                                        AnnotationTool.SHAPE_CIRCLE -> {
                                            if (!isTap) {
                                                onAddShape(ShapeKind.CIRCLE, startPt, endPt, inkColorRgb, inkStrokeWidthPt, inkOpacity)
                                            }
                                        }
                                        AnnotationTool.HIGHLIGHTER,
                                        AnnotationTool.UNDERLINE,
                                        AnnotationTool.STRIKEOUT -> {
                                            val sel = PdfBoxPageGeometry.resolveWordSelection(pageGeometry.words, startPt, endPt)
                                            if (sel != null) {
                                                val kind = when (activeTool) {
                                                    AnnotationTool.HIGHLIGHTER -> TextMarkupKind.HIGHLIGHT
                                                    AnnotationTool.UNDERLINE -> TextMarkupKind.UNDERLINE
                                                    else -> TextMarkupKind.STRIKEOUT
                                                }
                                                val alpha = if (kind == TextMarkupKind.HIGHLIGHT) 0.38f else 0.95f
                                                onAddMarkupWithQuads(kind, sel.quadPointsPdf, markupColorRgb, alpha, null)
                                            } else {
                                                onShowMessage("Drag across selectable words (for scanned PDFs, run Offline OCR first).")
                                            }
                                            activeWordSelection = null
                                        }
                                        AnnotationTool.STICKY_NOTE -> {
                                            pendingStickyNotePoint = startPt
                                        }
                                        AnnotationTool.FREE_TEXT -> {
                                            val left = startPt.x.coerceIn(0.04f, 0.56f)
                                            val top = startPt.y.coerceIn(0.04f, 0.86f)
                                            pendingFreeTextRect = NormRect(left, top, (left + 0.40f).coerceAtMost(0.96f), (top + 0.10f).coerceAtMost(0.96f))
                                        }
                                        AnnotationTool.EDIT_TEXT -> {
                                            val hitBlock = findTextBlockAt(pageGeometry.textBlocks, startPt)
                                            if (hitBlock != null) {
                                                editingTextBlock = hitBlock
                                            } else {
                                                onShowMessage("Tap any outlined text block to edit, or tap + Text Box.")
                                            }
                                        }
                                        AnnotationTool.EDIT_IMAGE -> {
                                            if (!isTap && previewRect != null && selectedImageKey != null &&
                                                (dragMode == DragInteractionMode.MOVE_IMAGE || dragMode == DragInteractionMode.RESIZE_IMAGE)
                                            ) {
                                                val (resName, occIdx) = selectedImageKey!!
                                                onTransformImage(resName, occIdx, previewRect!!)
                                            } else if (isTap) {
                                                val hitImg = findImageAt(pageGeometry.images, startPt)
                                                selectedImageKey = hitImg?.let { it.resourceName to it.occurrenceIndex }
                                            }
                                        }
                                        AnnotationTool.FORMS -> {
                                            val hitWidget = findFormWidgetAt(pageGeometry.formWidgets, startPt)
                                            if (hitWidget != null) {
                                                activeFormIndex = pageGeometry.formWidgets.indexOf(hitWidget).coerceAtLeast(0)
                                                handleDirectFormWidgetTap(
                                                    widget = hitWidget,
                                                    onSetCheckbox = onSetFormCheckbox,
                                                    onOpenEditor = { editingFormWidget = it },
                                                    onShowMessage = onShowMessage
                                                )
                                            }
                                        }
                                        AnnotationTool.ERASER -> {
                                            val hitAnnot = findAnnotationAt(pageGeometry.annotations, startPt)
                                            if (hitAnnot != null) {
                                                onDeleteAnnotation(hitAnnot.item.id)
                                            } else {
                                                onShowMessage("Tap directly on an annotation to erase it.")
                                            }
                                        }
                                        AnnotationTool.SELECT, AnnotationTool.NONE -> {
                                            if (!isTap && previewRect != null && selectedAnnotationId != null &&
                                                (dragMode == DragInteractionMode.MOVE_ANNOTATION || dragMode == DragInteractionMode.RESIZE_ANNOTATION)
                                            ) {
                                                onMoveOrResizeAnnotation(selectedAnnotationId!!, previewRect!!)
                                            } else if (!isTap && dragMode == DragInteractionMode.SELECT_WORDS) {
                                                activeWordSelection = PdfBoxPageGeometry.resolveWordSelection(
                                                    pageGeometry.words, startPt, endPt
                                                )
                                                if (activeWordSelection != null) {
                                                    selectedAnnotationId = null
                                                }
                                            } else if (isTap) {
                                                val hitAnnot = findAnnotationAt(pageGeometry.annotations, startPt)
                                                val hitForm = findFormWidgetAt(pageGeometry.formWidgets, startPt)
                                                when {
                                                    hitAnnot != null -> {
                                                        selectedAnnotationId = hitAnnot.item.id
                                                        activeWordSelection = null
                                                    }
                                                    hitForm != null -> {
                                                        selectedAnnotationId = null
                                                        activeWordSelection = null
                                                        handleDirectFormWidgetTap(
                                                            widget = hitForm,
                                                            onSetCheckbox = onSetFormCheckbox,
                                                            onOpenEditor = { editingFormWidget = it },
                                                            onShowMessage = onShowMessage
                                                        )
                                                    }
                                                    else -> {
                                                        selectedAnnotationId = null
                                                        activeWordSelection = null
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Reset transient live previews
                                    dragMode = DragInteractionMode.NONE
                                    liveStrokePoints = emptyList()
                                    dragStartNorm = null
                                    dragCurrentNorm = null
                                    previewRect = null
                                    initialDragRect = null
                                }
                            }
                    ) {
                        val cw = size.width
                        val ch = size.height
                        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

                        // 1. Tool-specific passive object guides
                        when (activeTool) {
                            AnnotationTool.EDIT_TEXT -> {
                                pageGeometry.textBlocks.forEach { blk ->
                                    val c = if (blk.isEditable) primaryColor else tertiaryColor
                                    drawRect(
                                        color = c.copy(alpha = 0.08f),
                                        topLeft = Offset(blk.rect.left * cw, blk.rect.top * ch),
                                        size = Size(blk.rect.width * cw, blk.rect.height * ch)
                                    )
                                    drawRect(
                                        color = c.copy(alpha = 0.72f),
                                        topLeft = Offset(blk.rect.left * cw, blk.rect.top * ch),
                                        size = Size(blk.rect.width * cw, blk.rect.height * ch),
                                        style = Stroke(width = 1.6f, pathEffect = dashEffect)
                                    )
                                }
                            }
                            AnnotationTool.EDIT_IMAGE -> {
                                pageGeometry.images.forEach { img ->
                                    val isSel = selectedImageKey == (img.resourceName to img.occurrenceIndex)
                                    val r = if (isSel && previewRect != null) previewRect!! else img.rect
                                    val frameColor = if (isSel) primaryColor else canvasSecondary
                                    drawRect(
                                        color = frameColor.copy(alpha = if (isSel) 0.14f else 0.08f),
                                        topLeft = Offset(r.left * cw, r.top * ch),
                                        size = Size(r.width * cw, r.height * ch)
                                    )
                                    drawRect(
                                        color = frameColor,
                                        topLeft = Offset(r.left * cw, r.top * ch),
                                        size = Size(r.width * cw, r.height * ch),
                                        style = Stroke(width = if (isSel) 3.5f else 2f)
                                    )
                                    if (isSel) {
                                        drawResizeHandle(Offset(r.right * cw, r.bottom * ch), frameColor, handleFillColor)
                                    }
                                }
                            }
                            AnnotationTool.FORMS -> {
                                pageGeometry.formWidgets.forEachIndexed { idx, wBox ->
                                    val active = idx == activeFormIndex
                                    val c = when {
                                        wBox.field.isReadOnly -> canvasReadOnly
                                        active -> primaryColor
                                        else -> canvasSecondary
                                    }
                                    drawRoundRect(
                                        color = c.copy(alpha = if (active) 0.18f else 0.10f),
                                        topLeft = Offset(wBox.rect.left * cw, wBox.rect.top * ch),
                                        size = Size(wBox.rect.width * cw, wBox.rect.height * ch),
                                        cornerRadius = CornerRadius(4f, 4f)
                                    )
                                    drawRoundRect(
                                        color = c.copy(alpha = 0.85f),
                                        topLeft = Offset(wBox.rect.left * cw, wBox.rect.top * ch),
                                        size = Size(wBox.rect.width * cw, wBox.rect.height * ch),
                                        cornerRadius = CornerRadius(4f, 4f),
                                        style = Stroke(width = if (active) 3f else 1.8f)
                                    )
                                }
                            }
                            AnnotationTool.ERASER -> {
                                pageGeometry.annotations.forEach { annot ->
                                    drawRect(
                                        color = errorColor.copy(alpha = 0.12f),
                                        topLeft = Offset(annot.rect.left * cw, annot.rect.top * ch),
                                        size = Size(annot.rect.width * cw, annot.rect.height * ch)
                                    )
                                    drawRect(
                                        color = errorColor.copy(alpha = 0.78f),
                                        topLeft = Offset(annot.rect.left * cw, annot.rect.top * ch),
                                        size = Size(annot.rect.width * cw, annot.rect.height * ch),
                                        style = Stroke(width = 2f, pathEffect = dashEffect)
                                    )
                                }
                            }
                            AnnotationTool.SELECT -> {
                                // Subtle hover-like hints for interactive form fields in SELECT mode
                                pageGeometry.formWidgets.forEach { wBox ->
                                    drawRect(
                                        color = canvasSecondary.copy(alpha = 0.10f),
                                        topLeft = Offset(wBox.rect.left * cw, wBox.rect.top * ch),
                                        size = Size(wBox.rect.width * cw, wBox.rect.height * ch)
                                    )
                                }
                            }
                            else -> Unit
                        }

                        // 2. Active selected annotation bounding box + corner drag handle
                        selectedAnnotBox?.let { sel ->
                            val r = previewRect ?: sel.rect
                            drawRect(
                                color = primaryColor.copy(alpha = 0.12f),
                                topLeft = Offset(r.left * cw, r.top * ch),
                                size = Size(r.width * cw, r.height * ch)
                            )
                            drawRect(
                                color = primaryColor,
                                topLeft = Offset(r.left * cw, r.top * ch),
                                size = Size(r.width * cw, r.height * ch),
                                style = Stroke(width = 3f)
                            )
                            if (sel.item.kind !in listOf(
                                    PdfAnnotationKind.HIGHLIGHT,
                                    PdfAnnotationKind.UNDERLINE,
                                    PdfAnnotationKind.STRIKEOUT
                                )
                            ) {
                                drawResizeHandle(Offset(r.right * cw, r.bottom * ch), primaryColor, handleFillColor)
                            }
                        }

                        // 3. Live word selection preview (for SELECT drag or HIGHLIGHT/UNDERLINE/STRIKEOUT)
                        activeWordSelection?.let { sel ->
                            val fillColor = when (activeTool) {
                                AnnotationTool.HIGHLIGHTER,
                                AnnotationTool.UNDERLINE,
                                AnnotationTool.STRIKEOUT -> Color(markupColorRgb.first, markupColorRgb.second, markupColorRgb.third)
                                else -> primaryColor
                            }
                            sel.selectedWords.forEach { word ->
                                val wl = word.rect.left * cw
                                val wt = word.rect.top * ch
                                val ww = word.rect.width * cw
                                val wh = word.rect.height * ch
                                when (activeTool) {
                                    AnnotationTool.UNDERLINE -> {
                                        drawLine(
                                            color = fillColor,
                                            start = Offset(wl, wt + wh),
                                            end = Offset(wl + ww, wt + wh),
                                            strokeWidth = 4f
                                        )
                                    }
                                    AnnotationTool.STRIKEOUT -> {
                                        drawLine(
                                            color = fillColor,
                                            start = Offset(wl, wt + wh * 0.52f),
                                            end = Offset(wl + ww, wt + wh * 0.52f),
                                            strokeWidth = 4f
                                        )
                                    }
                                    else -> {
                                        drawRect(
                                            color = fillColor.copy(alpha = 0.36f),
                                            topLeft = Offset(wl, wt),
                                            size = Size(ww, wh)
                                        )
                                    }
                                }
                            }
                        }

                        // 4. Live freehand ink preview
                        if (liveStrokePoints.size >= 2) {
                            val strokeColor = Color(inkColorRgb.first, inkColorRgb.second, inkColorRgb.third, inkOpacity)
                            val path = Path().apply {
                                moveTo(liveStrokePoints.first().x * cw, liveStrokePoints.first().y * ch)
                                for (k in 1 until liveStrokePoints.size) {
                                    lineTo(liveStrokePoints[k].x * cw, liveStrokePoints[k].y * ch)
                                }
                            }
                            drawPath(
                                path = path,
                                color = strokeColor,
                                style = Stroke(
                                    width = (inkStrokeWidthPt * 1.4f).coerceIn(2f, 24f),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        // 5. Live vector shape preview (Arrow / Rect / Circle)
                        if (dragMode == DragInteractionMode.DRAW_SHAPE && dragStartNorm != null && dragCurrentNorm != null) {
                            val s = dragStartNorm!!
                            val e = dragCurrentNorm!!
                            val shapeColor = Color(inkColorRgb.first, inkColorRgb.second, inkColorRgb.third, inkOpacity)
                            val sw = (inkStrokeWidthPt * 1.4f).coerceIn(2f, 22f)
                            val sx = s.x * cw
                            val sy = s.y * ch
                            val ex = e.x * cw
                            val ey = e.y * ch
                            when (activeTool) {
                                AnnotationTool.SHAPE_ARROW -> {
                                    drawLine(color = shapeColor, start = Offset(sx, sy), end = Offset(ex, ey), strokeWidth = sw, cap = StrokeCap.Round)
                                    val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                                    val headLen = max(sw * 4.0, 22.0)
                                    val spread = Math.toRadians(26.0)
                                    val arrowPath = Path().apply {
                                        moveTo(ex, ey)
                                        lineTo((ex - headLen * cos(angle - spread)).toFloat(), (ey - headLen * sin(angle - spread)).toFloat())
                                        lineTo((ex - headLen * cos(angle + spread)).toFloat(), (ey - headLen * sin(angle + spread)).toFloat())
                                        close()
                                    }
                                    drawPath(path = arrowPath, color = shapeColor)
                                }
                                AnnotationTool.SHAPE_RECT -> {
                                    drawRect(
                                        color = shapeColor,
                                        topLeft = Offset(min(sx, ex), min(sy, ey)),
                                        size = Size(kotlin.math.abs(ex - sx), kotlin.math.abs(ey - sy)),
                                        style = Stroke(width = sw)
                                    )
                                }
                                AnnotationTool.SHAPE_CIRCLE -> {
                                    drawOval(
                                        color = shapeColor,
                                        topLeft = Offset(min(sx, ex), min(sy, ey)),
                                        size = Size(kotlin.math.abs(ex - sx), kotlin.math.abs(ey - sy)),
                                        style = Stroke(width = sw)
                                    )
                                }
                                else -> Unit
                            }
                        }
                    }

                    if (isMutatingDocument) {
                        LinearProgressIndicator(
                            color = canvasAccent,
                            trackColor = canvasAccent.copy(alpha = 0.22f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                        )
                    }
                }
            }
        }

        // Compact Top-Center Page & Zoom Pill (sits neatly below the top edit bar)
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 68.dp)
                .testTag("onpage_edit_page_zoom_pill"),
            shape = RoundedCornerShape(22.dp),
            color = bentoCardColor().copy(alpha = 0.97f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 3.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = { if (pageIndex > 0) onPageChanged(pageIndex - 1) },
                    enabled = pageIndex > 0,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Previous page")
                }
                Text(
                    text = "${pageIndex + 1} / ${pageCount.coerceAtLeast(1)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = { if (pageIndex < pageCount - 1) onPageChanged(pageIndex + 1) },
                    enabled = pageIndex < pageCount - 1,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Next page")
                }
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(
                    onClick = { zoomScale = (zoomScale - 0.35f).coerceAtLeast(1f) },
                    enabled = zoomScale > 1.01f
                ) { Text("−") }
                TextButton(onClick = { zoomScale = 1f }) {
                    Text("${(zoomScale * 100).roundToInt()}%")
                }
                TextButton(
                    onClick = { zoomScale = (zoomScale + 0.35f).coerceAtMost(3.2f) },
                    enabled = zoomScale < 3.15f
                ) { Text("+") }
            }
        }

        // Contextual Floating Sub-Bar right above the main bottom tool dock
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp, start = 12.dp, end = 12.dp)
        ) {
            when {
                // Priority 1: Selected words floating Acrobat-style popup bar (in SELECT mode)
                activeWordSelection != null && activeTool == AnnotationTool.SELECT -> {
                    val sel = activeWordSelection!!
                    ContextualFloatingPill(tag = "onpage_word_selection_bar") {
                        TextButton(onClick = {
                            onAddMarkupWithQuads(TextMarkupKind.HIGHLIGHT, sel.quadPointsPdf, markupColorRgb, 0.38f, null)
                            activeWordSelection = null
                        }) { Text("Highlight") }
                        TextButton(onClick = {
                            onAddMarkupWithQuads(TextMarkupKind.UNDERLINE, sel.quadPointsPdf, INK_AND_SHAPE_SWATCHES[0].rgb, 0.95f, null)
                            activeWordSelection = null
                        }) { Text("Underline") }
                        TextButton(onClick = {
                            onAddMarkupWithQuads(TextMarkupKind.STRIKEOUT, sel.quadPointsPdf, INK_AND_SHAPE_SWATCHES[1].rgb, 0.95f, null)
                            activeWordSelection = null
                        }) { Text("Strike") }
                        TextButton(onClick = {
                            copyToClipboard(context, sel.selectedText)
                            onShowMessage("Copied: \"${sel.selectedText.take(40)}\"")
                            activeWordSelection = null
                        }) { Text("Copy") }
                        TextButton(onClick = { pendingWordSelectionNote = sel }) { Text("Note") }
                        IconButton(onClick = { activeWordSelection = null }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear selection")
                        }
                    }
                }

                // Priority 2: Selected Annotation action bar (Drag to move, corner handle to resize)
                selectedAnnotBox != null && activeTool == AnnotationTool.SELECT -> {
                    val annot = selectedAnnotBox
                    ContextualFloatingPill(tag = "onpage_annotation_action_bar") {
                        if (annot.item.kind == PdfAnnotationKind.FREE_TEXT) {
                            TextButton(onClick = { editingFreeTextAnnot = annot }) { Text("Edit Text") }
                        }
                        if (annot.item.kind in listOf(
                                PdfAnnotationKind.INK,
                                PdfAnnotationKind.HIGHLIGHT,
                                PdfAnnotationKind.UNDERLINE,
                                PdfAnnotationKind.STRIKEOUT
                            )
                        ) {
                            TextButton(onClick = { stylingAnnot = annot }) { Text("Style") }
                        }
                        TextButton(onClick = { editingNoteAnnot = annot }) { Text("Note") }
                        TextButton(onClick = {
                            onDeleteAnnotation(annot.item.id)
                            selectedAnnotationId = null
                        }) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                        IconButton(onClick = { selectedAnnotationId = null }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Deselect")
                        }
                    }
                }

                // Priority 3: Draw & Shapes compact style pill
                activeTool in listOf(
                    AnnotationTool.PEN,
                    AnnotationTool.SHAPE_ARROW,
                    AnnotationTool.SHAPE_RECT,
                    AnnotationTool.SHAPE_CIRCLE
                ) -> {
                    ContextualFloatingPill(tag = "onpage_ink_style_bar") {
                        ColorSwatchRow(
                            swatches = INK_AND_SHAPE_SWATCHES,
                            selectedRgb = inkColorRgb,
                            onSelect = { inkColorRgb = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        listOf("S" to 1.8f, "M" to 3.2f, "L" to 6.0f).forEach { (lbl, wPt) ->
                            FilterChip(
                                selected = kotlin.math.abs(inkStrokeWidthPt - wPt) < 0.5f,
                                onClick = { inkStrokeWidthPt = wPt },
                                label = { Text(lbl) }
                            )
                        }
                        if (activeTool == AnnotationTool.PEN) {
                            FilterChip(
                                selected = snapToShape,
                                onClick = { snapToShape = !snapToShape },
                                label = { Text("Snap") }
                            )
                        }
                    }
                }

                // Priority 4: Text Markup color swatch pill
                activeTool in listOf(
                    AnnotationTool.HIGHLIGHTER,
                    AnnotationTool.UNDERLINE,
                    AnnotationTool.STRIKEOUT
                ) -> {
                    ContextualFloatingPill(tag = "onpage_markup_style_bar") {
                        Text("Drag across words:", style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.width(6.dp))
                        ColorSwatchRow(
                            swatches = MARKUP_SWATCHES,
                            selectedRgb = markupColorRgb,
                            onSelect = { markupColorRgb = it }
                        )
                    }
                }

                // Priority 5: Direct Text Editing helper pill
                activeTool == AnnotationTool.EDIT_TEXT -> {
                    ContextualFloatingPill(tag = "onpage_edit_text_bar") {
                        Text(
                            text = if (pageGeometry.textBlocks.isEmpty()) {
                                "No editable text blocks on page"
                            } else {
                                "Tap any outlined text block (${pageGeometry.textBlocks.size})"
                            },
                            style = MaterialTheme.typography.labelMedium
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        TextButton(onClick = {
                            pendingFreeTextRect = NormRect(0.15f, 0.25f, 0.72f, 0.36f)
                        }) { Text("+ Text Box") }
                    }
                }

                // Priority 6: Direct Image Editing helper pill
                activeTool == AnnotationTool.EDIT_IMAGE -> {
                    ContextualFloatingPill(tag = "onpage_edit_image_bar") {
                        if (selectedImageBox != null) {
                            Text(
                                text = "Drag to move/resize",
                                style = MaterialTheme.typography.labelMedium
                            )
                            TextButton(onClick = { onRequestReplaceImage(selectedImageBox.resourceName) }) {
                                Text("Replace")
                            }
                            TextButton(onClick = {
                                onDeleteImage(selectedImageBox.resourceName, selectedImageBox.occurrenceIndex)
                                selectedImageKey = null
                            }) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        } else {
                            Text(
                                text = if (pageGeometry.images.isEmpty()) "No embedded images" else "Tap image to move/resize",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        TextButton(
                            onClick = { onRequestInsertImage(NormRect(0.22f, 0.28f, 0.74f, 0.58f)) },
                            modifier = Modifier.testTag("onpage_insert_image_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Insert Photo")
                        }
                    }
                }

                // Priority 7: Direct On-Page AcroForm Stepper pill
                activeTool == AnnotationTool.FORMS -> {
                    val widgets = pageGeometry.formWidgets
                    ContextualFloatingPill(tag = "onpage_forms_bar") {
                        if (widgets.isEmpty()) {
                            Text("No AcroForm fields on page ${pageIndex + 1}", style = MaterialTheme.typography.labelMedium)
                        } else {
                            val safeIdx = activeFormIndex.coerceIn(0, widgets.lastIndex)
                            Text("Field ${safeIdx + 1}/${widgets.size}", style = MaterialTheme.typography.labelMedium)
                            TextButton(onClick = {
                                val next = (safeIdx - 1).mod(widgets.size)
                                activeFormIndex = next
                                handleDirectFormWidgetTap(widgets[next], onSetFormCheckbox, { editingFormWidget = it }, onShowMessage)
                            }) { Text("Prev") }
                            TextButton(onClick = {
                                val next = (safeIdx + 1).mod(widgets.size)
                                activeFormIndex = next
                                handleDirectFormWidgetTap(widgets[next], onSetFormCheckbox, { editingFormWidget = it }, onShowMessage)
                            }) { Text("Next") }
                            TextButton(onClick = onResetFormAll) { Text("Reset All") }
                        }
                    }
                }

                // Priority 8: Brief contextual tip for Sticky Note, FreeText, Eraser, or Select
                else -> {
                    val hint = when (activeTool) {
                        AnnotationTool.STICKY_NOTE -> "Tap anywhere on the page to pin a sticky note"
                        AnnotationTool.FREE_TEXT -> "Tap anywhere on the page to place a styled text box"
                        AnnotationTool.ERASER -> "Tap any outlined annotation to erase"
                        else -> "Tap annotation/form to edit, or drag words to select"
                    }
                    ContextualFloatingPill(tag = "onpage_hint_bar") {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }

    // ---- Inline Composer & Inspector Dialogs ----

    pendingStickyNotePoint?.let { pt ->
        StickyNoteComposerDialog(
            title = "Add Sticky Note",
            onConfirm = { text, color ->
                onAddStickyNote(pt.x, pt.y, text, color)
                pendingStickyNotePoint = null
            },
            onDismiss = { pendingStickyNotePoint = null }
        )
    }

    pendingWordSelectionNote?.let { sel ->
        StickyNoteComposerDialog(
            title = "Highlight & Attach Note",
            onConfirm = { text, color ->
                onAddMarkupWithQuads(TextMarkupKind.HIGHLIGHT, sel.quadPointsPdf, color, 0.38f, text)
                pendingWordSelectionNote = null
                activeWordSelection = null
            },
            onDismiss = { pendingWordSelectionNote = null }
        )
    }

    pendingFreeTextRect?.let { rect ->
        FreeTextComposerDialog(
            title = "Add Styled Text Box",
            onConfirm = { text, style ->
                onAddFreeText(rect, text, style)
                pendingFreeTextRect = null
            },
            onDismiss = { pendingFreeTextRect = null }
        )
    }

    editingFreeTextAnnot?.let { annot ->
        FreeTextComposerDialog(
            title = "Edit Text Box",
            initialText = annot.item.contents.orEmpty(),
            initialStyle = FreeTextStyle(textColorRgb = annot.item.colorRgb),
            onConfirm = { text, style ->
                onUpdateFreeText(annot.item.id, text, style)
                editingFreeTextAnnot = null
            },
            onDismiss = { editingFreeTextAnnot = null }
        )
    }

    editingNoteAnnot?.let { annot ->
        StickyNoteComposerDialog(
            title = "Annotation Note",
            initialText = annot.item.contents.orEmpty(),
            showColorPicker = false,
            onConfirm = { text, _ ->
                onSetNote(annot.item.id, text)
                editingNoteAnnot = null
            },
            onDismiss = { editingNoteAnnot = null }
        )
    }

    stylingAnnot?.let { annot ->
        AnnotationStyleDialog(
            annotation = annot.item,
            onApplyInk = { rgb, widthPt, op ->
                onUpdateInkStyle(annot.item.id, rgb, widthPt, op)
                stylingAnnot = null
            },
            onApplyMarkup = { rgb, op ->
                onUpdateMarkupStyle(annot.item.id, rgb, op)
                stylingAnnot = null
            },
            onDismiss = { stylingAnnot = null }
        )
    }

    editingTextBlock?.let { blk ->
        DirectTextBlockEditDialog(
            block = blk,
            onRewriteInPlace = { find, replace ->
                onReplaceTextOnPage(find, replace)
                editingTextBlock = null
            },
            onPlaceFreeTextInstead = { newText, style ->
                val expanded = NormRect(
                    left = blk.rect.left.coerceIn(0.02f, 0.85f),
                    top = blk.rect.top.coerceIn(0.02f, 0.90f),
                    right = max(blk.rect.right, blk.rect.left + 0.30f).coerceAtMost(0.98f),
                    bottom = max(blk.rect.bottom, blk.rect.top + 0.06f).coerceAtMost(0.98f)
                )
                onAddFreeText(expanded, newText, style)
                editingTextBlock = null
            },
            onDismiss = { editingTextBlock = null }
        )
    }

    editingFormWidget?.let { wBox ->
        DirectFormFieldDialog(
            field = wBox.field,
            formSuggestionsEnabled = formSuggestionsEnabled,
            formSuggestions = formSuggestions,
            onCommitText = { value ->
                onSetFormText(wBox.field.fullyQualifiedName, value)
                editingFormWidget = null
            },
            onCommitDropdown = { option ->
                onSetFormDropdown(wBox.field.fullyQualifiedName, option)
                editingFormWidget = null
            },
            onResetField = {
                onResetFormField(wBox.field.fullyQualifiedName)
                editingFormWidget = null
            },
            onDismiss = { editingFormWidget = null }
        )
    }
}

@Composable
private fun ContextualFloatingPill(
    tag: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = bentoCardColor().copy(alpha = 0.97f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 4.dp,
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            content()
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawResizeHandle(
    center: Offset,
    color: Color,
    fillColor: Color = Color.White
) {
    drawCircle(color = fillColor, radius = 14f, center = center)
    drawCircle(color = color, radius = 14f, center = center, style = Stroke(width = 4f))
    drawCircle(color = color, radius = 5f, center = center)
}

private fun isNearBottomRightHandle(pt: NormalizedPoint, rect: NormRect): Boolean {
    return hypot(pt.x - rect.right, pt.y - rect.bottom) <= 0.055f
}

private fun translateNormRect(base: NormRect, dx: Float, dy: Float): NormRect {
    val w = base.width.coerceAtLeast(0.03f)
    val h = base.height.coerceAtLeast(0.025f)
    val newLeft = (base.left + dx).coerceIn(0.01f, (0.99f - w).coerceAtLeast(0.01f))
    val newTop = (base.top + dy).coerceIn(0.01f, (0.99f - h).coerceAtLeast(0.01f))
    return NormRect(newLeft, newTop, newLeft + w, newTop + h)
}

private fun findAnnotationAt(annotations: List<PageAnnotationBox>, pt: NormalizedPoint): PageAnnotationBox? {
    return annotations.lastOrNull { it.rect.contains(pt.x, pt.y, pad = 0.022f) }
}

private fun findImageAt(images: List<PageImageBox>, pt: NormalizedPoint): PageImageBox? {
    return images.lastOrNull { it.rect.contains(pt.x, pt.y, pad = 0.015f) }
}

private fun findTextBlockAt(blocks: List<PageTextBlock>, pt: NormalizedPoint): PageTextBlock? {
    return blocks.firstOrNull { it.rect.contains(pt.x, pt.y, pad = 0.012f) }
}

private fun findFormWidgetAt(widgets: List<PageFormWidgetBox>, pt: NormalizedPoint): PageFormWidgetBox? {
    return widgets.firstOrNull { it.rect.contains(pt.x, pt.y, pad = 0.015f) }
}

private fun handleDirectFormWidgetTap(
    widget: PageFormWidgetBox,
    onSetCheckbox: (String, Boolean) -> Unit,
    onOpenEditor: (PageFormWidgetBox) -> Unit,
    onShowMessage: (String) -> Unit
) {
    if (widget.field.isReadOnly) {
        onShowMessage("\"${widget.field.label}\" is a read-only form field.")
        return
    }
    if (widget.field.kind == PdfFormFieldKind.CHECKBOX) {
        onSetCheckbox(widget.field.fullyQualifiedName, !widget.field.isChecked)
    } else {
        onOpenEditor(widget)
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("PDF Text", text))
}
