package com.example.paperleaf.ui.viewer

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.compose.AndroidFragment
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfWriteHandle
import com.example.paperleaf.data.PageColorFilter
import com.example.paperleaf.data.PageFitMode
import com.example.paperleaf.data.ReadingMode
import com.example.paperleaf.pdf.PdfPageSize
import com.example.paperleaf.ui.components.BentoPageShimmerPlaceholder
import com.example.ui.theme.BentoDarkSecondary
import com.example.ui.theme.BentoIndigo
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Produces genuine page-ink [ColorFilter] transforms for Sepia and Night-Inverted reading modes.
 */
fun pageColorFilterToComposeFilter(filter: PageColorFilter): ColorFilter? = when (filter) {
    PageColorFilter.ORIGINAL -> null
    PageColorFilter.SEPIA -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.96f, 0.04f, 0.00f, 0f, 0f,
                0.02f, 0.91f, 0.00f, 0f, -4f,
                0.00f, 0.02f, 0.78f, 0f, -10f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    PageColorFilter.NIGHT_INVERTED -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                -0.90f, 0f, 0f, 0f, 238f,
                0f, -0.90f, 0f, 0f, 238f,
                0f, 0f, -0.90f, 0f, 238f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
}

@OptIn(ExperimentalPdfApi::class)
@Composable
fun AndroidXPdfCanvasHost(
    uri: Uri,
    isSearchActive: Boolean,
    isEditMode: Boolean,
    pendingApplyEditsToken: Int,
    onWriteHandleReady: (PdfWriteHandle) -> Unit,
    onApplyEditsFailed: (Throwable) -> Unit,
    onFragmentError: (Throwable) -> Unit,
    modifier: Modifier = Modifier
) {
    var lastAppliedToken by remember { mutableStateOf(0) }

    AndroidFragment<PaperleafEditablePdfFragment>(
        modifier = modifier
            .fillMaxSize()
            .testTag("androidx_pdf_fragment_host"),
        onUpdate = { fragment ->
            fragment.onWriteHandleReadyCallback = onWriteHandleReady
            fragment.onApplyEditsFailedCallback = onApplyEditsFailed
            fragment.onDocumentLoadErrorCallback = onFragmentError
            fragment.loadUriIfChanged(uri)
            fragment.setSearchVisible(isSearchActive)
            fragment.setEditingEnabled(isEditMode)
            if (pendingApplyEditsToken > lastAppliedToken) {
                lastAppliedToken = pendingApplyEditsToken
                fragment.triggerApplyDraftEdits()
            }
        }
    )
}

/**
 * Unified reading canvas supporting all 4 Paperleaf reading modes:
 * - [ReadingMode.CONTINUOUS_VERTICAL]
 * - [ReadingMode.SINGLE_PAGE_HORIZONTAL]
 * - [ReadingMode.TWO_PAGE_SPREAD]
 * - [ReadingMode.REFLOW_READER] (Liquid-style clean text reflow)
 * plus [PageColorFilter.SEPIA] and [PageColorFilter.NIGHT_INVERTED].
 */
@Composable
fun NativePdfScrollCanvas(
    pageCount: Int,
    currentPageIndex: Int = 0,
    targetPageToJump: Int?,
    pageFitMode: PageFitMode,
    readingMode: ReadingMode = ReadingMode.CONTINUOUS_VERTICAL,
    pageColorFilter: PageColorFilter = PageColorFilter.ORIGINAL,
    reflowFontScale: Float = 1.0f,
    reflowLineSpacing: Float = 1.55f,
    draftVersion: Int = 0,
    getPageSize: suspend (Int) -> PdfPageSize?,
    renderPage: suspend (Int, Int) -> Bitmap?,
    extractPageText: suspend (Int) -> String = { "" },
    onCurrentPageChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    onJumpHandled: () -> Unit,
    onPrefetchAdjacent: (Int, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val composeColorFilter = remember(pageColorFilter) {
        pageColorFilterToComposeFilter(pageColorFilter)
    }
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

    when (readingMode) {
        ReadingMode.CONTINUOUS_VERTICAL -> ContinuousVerticalCanvas(
            pageCount = pageCount,
            initialPage = currentPageIndex,
            targetPageToJump = targetPageToJump,
            pageFitMode = pageFitMode,
            canvasBackground = canvasBackground,
            pageCardColor = pageCardColor,
            colorFilter = composeColorFilter,
            draftVersion = draftVersion,
            getPageSize = getPageSize,
            renderPage = renderPage,
            onCurrentPageChanged = onCurrentPageChanged,
            onToggleChrome = onToggleChrome,
            onJumpHandled = onJumpHandled,
            onPrefetchAdjacent = onPrefetchAdjacent,
            modifier = modifier
        )

        ReadingMode.SINGLE_PAGE_HORIZONTAL -> SinglePageHorizontalCanvas(
            pageCount = pageCount,
            initialPage = currentPageIndex,
            targetPageToJump = targetPageToJump,
            canvasBackground = canvasBackground,
            pageCardColor = pageCardColor,
            colorFilter = composeColorFilter,
            draftVersion = draftVersion,
            getPageSize = getPageSize,
            renderPage = renderPage,
            onCurrentPageChanged = onCurrentPageChanged,
            onToggleChrome = onToggleChrome,
            onJumpHandled = onJumpHandled,
            onPrefetchAdjacent = onPrefetchAdjacent,
            modifier = modifier
        )

        ReadingMode.TWO_PAGE_SPREAD -> TwoPageSpreadCanvas(
            pageCount = pageCount,
            initialPage = currentPageIndex,
            targetPageToJump = targetPageToJump,
            canvasBackground = canvasBackground,
            pageCardColor = pageCardColor,
            colorFilter = composeColorFilter,
            draftVersion = draftVersion,
            getPageSize = getPageSize,
            renderPage = renderPage,
            onCurrentPageChanged = onCurrentPageChanged,
            onToggleChrome = onToggleChrome,
            onJumpHandled = onJumpHandled,
            onPrefetchAdjacent = onPrefetchAdjacent,
            modifier = modifier
        )

        ReadingMode.REFLOW_READER -> ReflowReaderCanvas(
            pageCount = pageCount,
            initialPage = currentPageIndex,
            targetPageToJump = targetPageToJump,
            pageColorFilter = pageColorFilter,
            fontScale = reflowFontScale,
            lineSpacingMultiplier = reflowLineSpacing,
            extractPageText = extractPageText,
            onCurrentPageChanged = onCurrentPageChanged,
            onToggleChrome = onToggleChrome,
            onJumpHandled = onJumpHandled,
            modifier = modifier
        )
    }
}

@Composable
private fun ContinuousVerticalCanvas(
    pageCount: Int,
    initialPage: Int,
    targetPageToJump: Int?,
    pageFitMode: PageFitMode,
    canvasBackground: Color,
    pageCardColor: Color,
    colorFilter: ColorFilter?,
    draftVersion: Int,
    getPageSize: suspend (Int) -> PdfPageSize?,
    renderPage: suspend (Int, Int) -> Bitmap?,
    onCurrentPageChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    onJumpHandled: () -> Unit,
    onPrefetchAdjacent: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState: LazyListState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    )
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val currentVisiblePage by remember {
        derivedStateOf {
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) {
                listState.firstVisibleItemIndex
            } else {
                val viewportCenter =
                    (listState.layoutInfo.viewportStartOffset + listState.layoutInfo.viewportEndOffset) / 2
                visibleItems.minByOrNull { item ->
                    kotlin.math.abs((item.offset + item.size / 2) - viewportCenter)
                }?.index ?: listState.firstVisibleItemIndex
            }
        }
    }

    LaunchedEffect(currentVisiblePage, pageCount) {
        if (pageCount > 0) {
            onCurrentPageChanged(currentVisiblePage.coerceIn(0, pageCount - 1))
        }
    }

    LaunchedEffect(targetPageToJump, pageCount) {
        if (targetPageToJump != null && targetPageToJump in 0 until pageCount) {
            listState.scrollToItem(targetPageToJump)
            onJumpHandled()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBackground)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onToggleChrome() },
                    onDoubleTap = {
                        if (zoomScale > 1.15f) {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        } else {
                            zoomScale = 2.25f
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (zoomScale * zoom).coerceIn(1f, 4f)
                    zoomScale = newScale
                    if (newScale <= 1.01f) {
                        panOffset = Offset.Zero
                    } else {
                        val maxX = (size.width * (newScale - 1f)) / 2f
                        val nextX = (panOffset.x + pan.x).coerceIn(-maxX, maxX)
                        panOffset = Offset(nextX, 0f)
                    }
                }
            }
            .testTag("native_pdf_canvas")
    ) {
        val density = LocalDensity.current
        val baseWidthPx = with(density) { maxWidth.toPx() }.roundToInt().coerceIn(320, 2048)
        val effectiveRenderWidthPx = remember(baseWidthPx, zoomScale) {
            val factor = if (zoomScale > 1.6f) 1.5f else 1f
            (baseWidthPx * factor).roundToInt().coerceIn(320, 2048)
        }

        LaunchedEffect(currentVisiblePage, effectiveRenderWidthPx, draftVersion, pageCount) {
            if (pageCount > 1) {
                onPrefetchAdjacent(currentVisiblePage.coerceIn(0, pageCount - 1), effectiveRenderWidthPx)
            }
        }

        val horizontalPadding = if (pageFitMode == PageFitMode.FIT_PAGE) 20.dp else 8.dp

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                },
            contentPadding = PaddingValues(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 72.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(
                count = pageCount,
                key = { pageIndex -> pageIndex },
                contentType = { "pdf_page" }
            ) { pageIndex ->
                LazyPdfPageCard(
                    pageIndex = pageIndex,
                    targetWidthPx = effectiveRenderWidthPx,
                    draftVersion = draftVersion,
                    cardColor = pageCardColor,
                    colorFilter = colorFilter,
                    getPageSize = getPageSize,
                    renderPage = renderPage
                )
            }
        }
    }
}

@Composable
private fun SinglePageHorizontalCanvas(
    pageCount: Int,
    initialPage: Int,
    targetPageToJump: Int?,
    canvasBackground: Color,
    pageCardColor: Color,
    colorFilter: ColorFilter?,
    draftVersion: Int,
    getPageSize: suspend (Int) -> PdfPageSize?,
    renderPage: suspend (Int, Int) -> Bitmap?,
    onCurrentPageChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    onJumpHandled: () -> Unit,
    onPrefetchAdjacent: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeCount = pageCount.coerceAtLeast(1)
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, safeCount - 1),
        pageCount = { safeCount }
    )
    var zoomScale by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(pagerState.currentPage, pageCount) {
        if (pageCount > 0) {
            onCurrentPageChanged(pagerState.currentPage.coerceIn(0, pageCount - 1))
        }
    }

    LaunchedEffect(targetPageToJump, pageCount) {
        if (targetPageToJump != null && targetPageToJump in 0 until pageCount) {
            pagerState.scrollToPage(targetPageToJump)
            onJumpHandled()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBackground)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onToggleChrome() },
                    onDoubleTap = { zoomScale = if (zoomScale > 1.15f) 1f else 2.0f }
                )
            }
            .testTag("single_page_horizontal_canvas")
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.roundToInt().coerceIn(320, 2048)

        LaunchedEffect(pagerState.currentPage, widthPx, draftVersion, pageCount) {
            if (pageCount > 1) {
                onPrefetchAdjacent(pagerState.currentPage.coerceIn(0, pageCount - 1), widthPx)
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 72.dp),
            pageSpacing = 12.dp
        ) { pageIndex ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                    },
                contentAlignment = Alignment.Center
            ) {
                LazyPdfPageCard(
                    pageIndex = pageIndex,
                    targetWidthPx = widthPx,
                    draftVersion = draftVersion,
                    cardColor = pageCardColor,
                    colorFilter = colorFilter,
                    getPageSize = getPageSize,
                    renderPage = renderPage
                )
            }
        }
    }
}

@Composable
private fun TwoPageSpreadCanvas(
    pageCount: Int,
    initialPage: Int,
    targetPageToJump: Int?,
    canvasBackground: Color,
    pageCardColor: Color,
    colorFilter: ColorFilter?,
    draftVersion: Int,
    getPageSize: suspend (Int) -> PdfPageSize?,
    renderPage: suspend (Int, Int) -> Bitmap?,
    onCurrentPageChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    onJumpHandled: () -> Unit,
    onPrefetchAdjacent: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val spreadCount = ceil(pageCount.coerceAtLeast(1) / 2.0).toInt().coerceAtLeast(1)
    val pagerState = rememberPagerState(
        initialPage = (initialPage / 2).coerceIn(0, spreadCount - 1),
        pageCount = { spreadCount }
    )

    LaunchedEffect(pagerState.currentPage, pageCount) {
        if (pageCount > 0) {
            onCurrentPageChanged((pagerState.currentPage * 2).coerceIn(0, pageCount - 1))
        }
    }

    LaunchedEffect(targetPageToJump, pageCount) {
        if (targetPageToJump != null && targetPageToJump in 0 until pageCount) {
            pagerState.scrollToPage((targetPageToJump / 2).coerceIn(0, spreadCount - 1))
            onJumpHandled()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBackground)
            .pointerInput(Unit) { detectTapGestures(onTap = { onToggleChrome() }) }
            .testTag("two_page_spread_canvas")
    ) {
        val density = LocalDensity.current
        val halfWidthPx = (with(density) { maxWidth.toPx() } / 2f).roundToInt().coerceIn(280, 1400)

        LaunchedEffect(pagerState.currentPage, halfWidthPx, draftVersion, pageCount) {
            if (pageCount > 2) {
                onPrefetchAdjacent((pagerState.currentPage * 2 + 1).coerceIn(0, pageCount - 1), halfWidthPx)
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 72.dp),
            pageSpacing = 16.dp
        ) { spreadIndex ->
            val leftPage = spreadIndex * 2
            val rightPage = leftPage + 1
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    LazyPdfPageCard(
                        pageIndex = leftPage,
                        targetWidthPx = halfWidthPx,
                        draftVersion = draftVersion,
                        cardColor = pageCardColor,
                        colorFilter = colorFilter,
                        getPageSize = getPageSize,
                        renderPage = renderPage
                    )
                }
                if (rightPage < pageCount) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        LazyPdfPageCard(
                            pageIndex = rightPage,
                            targetWidthPx = halfWidthPx,
                            draftVersion = draftVersion,
                            cardColor = pageCardColor,
                            colorFilter = colorFilter,
                            getPageSize = getPageSize,
                            renderPage = renderPage
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ReflowReaderCanvas(
    pageCount: Int,
    initialPage: Int,
    targetPageToJump: Int?,
    pageColorFilter: PageColorFilter,
    fontScale: Float,
    lineSpacingMultiplier: Float,
    extractPageText: suspend (Int) -> String,
    onCurrentPageChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    onJumpHandled: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeCount = pageCount.coerceAtLeast(1)
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, safeCount - 1),
        pageCount = { safeCount }
    )

    LaunchedEffect(pagerState.currentPage, pageCount) {
        if (pageCount > 0) {
            onCurrentPageChanged(pagerState.currentPage.coerceIn(0, pageCount - 1))
        }
    }

    LaunchedEffect(targetPageToJump, pageCount) {
        if (targetPageToJump != null && targetPageToJump in 0 until pageCount) {
            pagerState.scrollToPage(targetPageToJump)
            onJumpHandled()
        }
    }

    val (bgColor, textColor, mutedColor) = when (pageColorFilter) {
        PageColorFilter.ORIGINAL -> Triple(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.onBackground,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        PageColorFilter.SEPIA -> Triple(Color(0xFFF6EFE2), Color(0xFF34291E), Color(0xFF6B5B4A))
        PageColorFilter.NIGHT_INVERTED -> Triple(Color(0xFF141414), Color(0xFFE6E6E6), Color(0xFF9E9E9E))
    }

    HorizontalPager(
        state = pagerState,
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .pointerInput(Unit) { detectTapGestures(onTap = { onToggleChrome() }) }
            .testTag("reflow_reader_canvas")
    ) { pageIndex ->
        var text by remember(pageIndex) { mutableStateOf<String?>(null) }

        LaunchedEffect(pageIndex) {
            text = extractPageText(pageIndex)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 84.dp)
        ) {
            Text(
                text = "Reflow Reader — Page ${pageIndex + 1} of $pageCount",
                style = MaterialTheme.typography.labelMedium,
                color = mutedColor
            )
            Spacer(modifier = Modifier.height(14.dp))
            val loaded = text
            if (loaded == null) {
                CircularProgressIndicator(
                    color = textColor,
                    strokeWidth = 2.dp
                )
            } else if (loaded.isBlank()) {
                Text(
                    text = "No embedded text detected on page ${pageIndex + 1}. Run Tools → Offline OCR to make scanned pages reflowable and searchable.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = mutedColor
                )
            } else {
                SelectionContainer {
                    Text(
                        text = loaded,
                        color = textColor,
                        fontSize = (16f * fontScale).sp,
                        lineHeight = (16f * fontScale * lineSpacingMultiplier).sp
                    )
                }
            }
        }
    }
}

@Composable
private fun LazyPdfPageCard(
    pageIndex: Int,
    targetWidthPx: Int,
    draftVersion: Int = 0,
    cardColor: Color,
    colorFilter: ColorFilter?,
    getPageSize: suspend (Int) -> PdfPageSize?,
    renderPage: suspend (Int, Int) -> Bitmap?
) {
    var aspectRatio by remember(pageIndex) { mutableFloatStateOf(0.707f) }
    var bitmap by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(pageIndex, draftVersion) { mutableStateOf(true) }

    LaunchedEffect(pageIndex, targetWidthPx, draftVersion) {
        if (bitmap == null || bitmap?.isRecycled == true) {
            isLoading = true
        }
        val size = getPageSize(pageIndex)
        if (size != null && size.widthPoints > 0 && size.heightPoints > 0) {
            aspectRatio = (size.widthPoints.toFloat() / size.heightPoints.toFloat())
                .coerceIn(0.35f, 2.8f)
        }
        val rendered = renderPage(pageIndex, targetWidthPx)
        if (rendered != null && !rendered.isRecycled) {
            bitmap = rendered
        }
        isLoading = false
    }

    val isDarkCard = cardColor.red < 0.25f && cardColor.green < 0.25f && cardColor.blue < 0.25f
    val isSepiaCard = !isDarkCard && cardColor.blue < 0.92f
    val cardBorderColor = if (isDarkCard) Color(0xFF34343D) else Color(0xFFD4D4DC)
    val pageAlpha = animateFloatAsState(
        targetValue = if (bitmap != null) 1f else 0f,
        animationSpec = tween(durationMillis = 110),
        label = "pdf_page_fade_in"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio),
        shape = RoundedCornerShape(4.dp),
        color = cardColor,
        border = BorderStroke(1.dp, cardBorderColor),
        shadowElevation = 2.dp
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val currentBitmap = bitmap
            if (currentBitmap != null && !currentBitmap.isRecycled) {
                Image(
                    bitmap = currentBitmap.asImageBitmap(),
                    contentDescription = "PDF page ${pageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    colorFilter = colorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = pageAlpha.value }
                )
            } else if (isLoading) {
                BentoPageShimmerPlaceholder(
                    pageNumber = pageIndex + 1,
                    isDarkPaper = isDarkCard,
                    isSepiaPaper = isSepiaCard
                )
            } else {
                Text(
                    text = "Page ${pageIndex + 1}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDarkCard) Color(0xFFD0D5D2) else Color(0xFF4A4A54)
                )
            }
        }
    }
}
