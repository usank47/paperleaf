package com.example.paperleaf.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BentoDarkSecondary
import com.example.ui.theme.BentoIndigo
import com.example.ui.theme.BentoMonoStyle
import com.example.ui.theme.InstrumentSansFontFamily
import com.example.ui.theme.LocalPaperleafDarkTheme
import com.example.ui.theme.NewsreaderSerifFontFamily
import com.example.ui.theme.PaperleafSplashBackSheetDark
import com.example.ui.theme.PaperleafSplashBackSheetLight
import com.example.ui.theme.PaperleafSplashBgDark
import com.example.ui.theme.PaperleafSplashBgLight
import com.example.ui.theme.PaperleafSplashLeafDark
import com.example.ui.theme.PaperleafSplashLeafLight
import com.example.ui.theme.PaperleafSplashMidSheetBorderDark
import com.example.ui.theme.PaperleafSplashMidSheetBorderLight
import com.example.ui.theme.PaperleafSplashMidSheetDark
import com.example.ui.theme.PaperleafSplashMidSheetLight
import com.example.ui.theme.PaperleafSplashMutedDark
import com.example.ui.theme.PaperleafSplashMutedLight
import com.example.ui.theme.PaperleafSplashShadowDark
import com.example.ui.theme.PaperleafSplashShadowLight
import com.example.ui.theme.PaperleafSplashSubtitleDark
import com.example.ui.theme.PaperleafSplashSubtitleLight
import com.example.ui.theme.PaperleafSplashTitleDark
import com.example.ui.theme.PaperleafSplashTitleLight
import com.example.ui.theme.PaperleafSplashTrackDark
import com.example.ui.theme.PaperleafSplashTrackLight
import com.example.ui.theme.PaperleafSplashVeinDark
import com.example.ui.theme.PaperleafSplashVeinLight
import kotlinx.coroutines.delay

@Immutable
private data class PaperleafSplashPalette(
    val background: Color,
    val backSheet: Color,
    val midSheet: Color,
    val midSheetBorder: Color,
    val leaf: Color,
    val vein: Color,
    val shadow: Color,
    val title: Color,
    val subtitle: Color,
    val muted: Color,
    val track: Color
)

@Composable
private fun rememberPaperleafSplashPalette(): PaperleafSplashPalette {
    val isDark = LocalPaperleafDarkTheme.current
    return remember(isDark) {
        if (isDark) {
            PaperleafSplashPalette(
                background = PaperleafSplashBgDark,
                backSheet = PaperleafSplashBackSheetDark,
                midSheet = PaperleafSplashMidSheetDark,
                midSheetBorder = PaperleafSplashMidSheetBorderDark,
                leaf = PaperleafSplashLeafDark,
                vein = PaperleafSplashVeinDark,
                shadow = PaperleafSplashShadowDark,
                title = PaperleafSplashTitleDark,
                subtitle = PaperleafSplashSubtitleDark,
                muted = PaperleafSplashMutedDark,
                track = PaperleafSplashTrackDark
            )
        } else {
            PaperleafSplashPalette(
                background = PaperleafSplashBgLight,
                backSheet = PaperleafSplashBackSheetLight,
                midSheet = PaperleafSplashMidSheetLight,
                midSheetBorder = PaperleafSplashMidSheetBorderLight,
                leaf = PaperleafSplashLeafLight,
                vein = PaperleafSplashVeinLight,
                shadow = PaperleafSplashShadowLight,
                title = PaperleafSplashTitleLight,
                subtitle = PaperleafSplashSubtitleLight,
                muted = PaperleafSplashMutedLight,
                track = PaperleafSplashTrackLight
            )
        }
    }
}

/**
 * Checks Android's system reduced-motion setting (`Settings.Global.ANIMATOR_DURATION_SCALE == 0f`).
 * Accepts an optional [override] for deterministic testing.
 */
@Composable
fun rememberReducedMotionEnabled(override: Boolean? = null): Boolean {
    if (override != null) return override
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        }.getOrDefault(false)
    }
}

private val OrganicMorphEasing = CubicBezierEasing(0.42f, 0.0f, 0.22f, 1.0f)

/**
 * Native Jetpack Compose recreation of Paperleaf's editorial loading screen:
 * - Warm ivory paper canvas (with a botanical dark-ink counterpart in Dark Mode)
 * - Layered 3-sheet emblem whose deep forest-pine hero smoothly morphs between a crisp
 *   stacked PDF page and a curved botanical leaf with delicate midrib & cross vein
 * - Classic Newsreader serif "Paperleaf" wordmark & "A little space to read." tagline
 * - Hairline gliding forest-green progress indicator with "Opening Paperleaf..."
 * - Grounded "PRIVATE BY DESIGN" padlock footer
 *
 * Transitions out immediately when [visible] becomes `false` (driven by real app readiness),
 * and honors system reduced-motion settings with a calm static composition.
 */
@Composable
fun PaperleafSplashLoadingOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    autoDismissMillis: Long? = null,
    statusText: String = "Opening Paperleaf...",
    reducedMotionOverride: Boolean? = null
) {
    val palette = rememberPaperleafSplashPalette()
    val reducedMotion = rememberReducedMotionEnabled(reducedMotionOverride)
    val latestOnFinished by rememberUpdatedState(onFinished)

    LaunchedEffect(visible, autoDismissMillis) {
        if (!visible || autoDismissMillis == null) return@LaunchedEffect
        delay(autoDismissMillis)
        latestOnFinished()
    }

    if (reducedMotion) {
        if (!visible) return
        val morphState = rememberPageToLeafMorphState(reducedMotion = true)
        val sweepState = rememberHairlineProgressState(reducedMotion = true)
        PaperleafSplashContent(
            morphState = morphState,
            sweepState = sweepState,
            reducedMotion = true,
            palette = palette,
            statusText = statusText,
            onTapDismiss = { latestOnFinished() },
            modifier = modifier
        )
        return
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 100)),
        exit = fadeOut(
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
        ),
        modifier = modifier
    ) {
        val morphState = rememberPageToLeafMorphState(reducedMotion = false)
        val sweepState = rememberHairlineProgressState(reducedMotion = false)
        PaperleafSplashContent(
            morphState = morphState,
            sweepState = sweepState,
            reducedMotion = false,
            palette = palette,
            statusText = statusText,
            onTapDismiss = { latestOnFinished() }
        )
    }
}

@Composable
private fun PaperleafSplashContent(
    morphState: State<Float>,
    sweepState: State<Float>,
    reducedMotion: Boolean,
    palette: PaperleafSplashPalette,
    statusText: String,
    onTapDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(palette.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTapDismiss
                )
                .testTag("paperleaf_splash_loading")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.weight(1.12f))

                // Native Page-to-Leaf Morphing Emblem
                PaperleafPageToLeafEmblem(
                    morphState = morphState,
                    palette = palette,
                    modifier = Modifier
                        .size(width = 172.dp, height = 148.dp)
                        .semantics { contentDescription = "Paperleaf emblem" }
                        .testTag("paperleaf_splash_emblem")
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Classic Editorial Serif Wordmark
                Text(
                    text = "Paperleaf",
                    fontFamily = NewsreaderSerifFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 42.sp,
                    lineHeight = 48.sp,
                    letterSpacing = (-0.6).sp,
                    color = palette.title,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("paperleaf_splash_title")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "A little space to read.",
                    fontFamily = InstrumentSansFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    letterSpacing = 0.1.sp,
                    color = palette.subtitle,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("paperleaf_splash_tagline")
                )

                Spacer(modifier = Modifier.weight(1.0f))

                // Minimal Hairline Progress Track
                PaperleafHairlineProgressBar(
                    sweepState = sweepState,
                    reducedMotion = reducedMotion,
                    trackColor = palette.track,
                    indicatorColor = palette.leaf,
                    modifier = Modifier
                        .width(116.dp)
                        .height(3.dp)
                        .testTag("paperleaf_splash_progress")
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = statusText,
                    fontFamily = InstrumentSansFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    letterSpacing = 0.1.sp,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("paperleaf_splash_status")
                )

                Spacer(modifier = Modifier.weight(0.52f))

                // Grounded Privacy Footer
                Row(
                    modifier = Modifier
                        .padding(bottom = 26.dp)
                        .testTag("paperleaf_splash_privacy"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = palette.muted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "PRIVATE BY DESIGN",
                        fontFamily = InstrumentSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        letterSpacing = 1.6.sp,
                        color = palette.muted
                    )
                }
            }
        }
}

/**
 * Animates the organic Page (0f) <-> Leaf (1f) morph cadence matching the reference video.
 * Under reduced motion, stays peacefully settled in the Leaf silhouette (1f) with zero animation work.
 */
@Composable
private fun rememberPageToLeafMorphState(reducedMotion: Boolean): State<Float> {
    if (reducedMotion) {
        return remember { mutableFloatStateOf(1f) }
    }
    val infinite = rememberInfiniteTransition(label = "paperleaf_page_to_leaf_morph")
    return infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 2700
                1.0f at 0 using OrganicMorphEasing
                1.0f at 780 using OrganicMorphEasing
                0.0f at 1480 using OrganicMorphEasing
                0.04f at 1760 using OrganicMorphEasing
                1.0f at 2700
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "paperleaf_morph_value"
    )
}

/**
 * Drives the horizontal gliding hairline progress sweep cleanly in the draw phase.
 */
@Composable
private fun rememberHairlineProgressState(reducedMotion: Boolean): State<Float> {
    if (reducedMotion) {
        return remember { mutableFloatStateOf(0.5f) }
    }
    val infinite = rememberInfiniteTransition(label = "paperleaf_hairline_sweep")
    return infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "paperleaf_sweep_fraction"
    )
}

/**
 * Custom Canvas drawing the 3-layer Paperleaf emblem:
 * 1. Soft diffuse ground shadow beneath the stack
 * 2. Back-left sage paper sheet fanning gently behind the white sheet
 * 3. Clean upright white middle sheet with subtle paper depth
 * 4. Hero deep-pine front layer morphing seamlessly between a rectangular PDF page and an
 *    asymmetric organic leaf silhouette with delicate midrib stem and angled cross-vein
 *
 * Reads [morphState] exclusively inside the Canvas draw phase so 0 recompositions occur per frame.
 */
@Composable
private fun PaperleafPageToLeafEmblem(
    morphState: State<Float>,
    palette: PaperleafSplashPalette,
    modifier: Modifier = Modifier
) {
    val leafPath = remember { Path() }
    val veinPath = remember { Path() }

    Canvas(modifier = modifier) {
        val m = morphState.value.coerceIn(0f, 1f)
        val w = size.width
        val h = size.height

        // 1. Subtle diffuse ground shadow beneath the emblem
        val shadowCenterY = h * 0.90f
        val shadowRx = w * lerpFloat(0.27f, 0.33f, m)
        val shadowRy = h * 0.055f
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.shadow.copy(alpha = 0.55f),
                    palette.shadow.copy(alpha = 0.18f),
                    Color.Transparent
                ),
                center = Offset(w * 0.50f, shadowCenterY),
                radius = shadowRx
            ),
            topLeft = Offset(w * 0.50f - shadowRx, shadowCenterY - shadowRy),
            size = Size(shadowRx * 2f, shadowRy * 2f)
        )

        val sheetW = w * 0.43f
        val sheetH = h * 0.66f
        val baseLeft = (w - sheetW) * 0.50f
        val baseTop = h * 0.13f
        val pivot = Offset(w * 0.48f, h * 0.78f)

        // 2. Back-left translucent sage page
        val backAngle = lerpFloat(-8.2f, -11.8f, m)
        val backShiftX = lerpFloat(-13.dp.toPx(), -20.dp.toPx(), m)
        val backShiftY = lerpFloat(3.dp.toPx(), 4.dp.toPx(), m)
        val backRadius = CornerRadius(7.5.dp.toPx(), 7.5.dp.toPx())
        rotate(degrees = backAngle, pivot = pivot) {
            translate(left = backShiftX, top = backShiftY) {
                drawRoundRect(
                    color = palette.backSheet,
                    topLeft = Offset(baseLeft, baseTop + 2.dp.toPx()),
                    size = Size(sheetW * 0.94f, sheetH * 0.95f),
                    cornerRadius = backRadius
                )
            }
        }

        // 3. Middle clean white page with soft elevation shadow
        val midAngle = lerpFloat(-4.2f, -1.6f, m)
        val midShiftX = lerpFloat(-3.5.dp.toPx(), -8.5.dp.toPx(), m)
        val midShiftY = lerpFloat(1.dp.toPx(), 0.dp.toPx(), m)
        val midRadius = CornerRadius(8.5.dp.toPx(), 8.5.dp.toPx())
        rotate(degrees = midAngle, pivot = pivot) {
            translate(left = midShiftX, top = midShiftY) {
                // Soft paper drop shadow onto back sheet
                drawRoundRect(
                    color = palette.shadow.copy(alpha = 0.28f),
                    topLeft = Offset(baseLeft + 1.5.dp.toPx(), baseTop + 3.dp.toPx()),
                    size = Size(sheetW, sheetH),
                    cornerRadius = midRadius
                )
                drawRoundRect(
                    color = palette.midSheet,
                    topLeft = Offset(baseLeft, baseTop),
                    size = Size(sheetW, sheetH),
                    cornerRadius = midRadius
                )
                drawRoundRect(
                    color = palette.midSheetBorder,
                    topLeft = Offset(baseLeft, baseTop),
                    size = Size(sheetW, sheetH),
                    cornerRadius = midRadius,
                    style = Stroke(width = 0.8.dp.toPx())
                )
            }
        }

        // 4. Front Hero Page <-> Leaf morphing silhouette in deep forest pine
        val heroAngle = lerpFloat(-6.8f, 12.2f, m)
        val heroShiftX = lerpFloat(2.dp.toPx(), 14.5.dp.toPx(), m)
        val heroShiftY = lerpFloat(-2.dp.toPx(), 1.5.dp.toPx(), m)
        val heroW = sheetW * lerpFloat(1.01f, 0.97f, m)
        val heroH = sheetH * lerpFloat(0.99f, 1.02f, m)
        val heroRect = Rect(
            left = baseLeft,
            top = baseTop,
            right = baseLeft + heroW,
            bottom = baseTop + heroH
        )

        // Asymmetric corner radii smoothly morph a crisp page into an organic curved leaf:
        // Page state (m = 0): crisp rounded rectangle with gentle top-right softness
        // Leaf state (m = 1): pointed top-left & bottom-right corners + sweeping top-right & bottom-left leaf arcs
        val rTopLeft = lerpFloat(5.dp.toPx(), 4.5.dp.toPx(), m)
        val rTopRight = lerpFloat(14.dp.toPx(), heroW * 0.68f, m)
        val rBottomRight = lerpFloat(5.dp.toPx(), 4.5.dp.toPx(), m)
        val rBottomLeft = lerpFloat(5.dp.toPx(), heroW * 0.62f, m)

        buildAsymmetricRoundedPath(
            path = leafPath,
            rect = heroRect,
            topLeft = rTopLeft,
            topRight = rTopRight,
            bottomRight = rBottomRight,
            bottomLeft = rBottomLeft
        )

        rotate(degrees = heroAngle, pivot = pivot) {
            translate(left = heroShiftX, top = heroShiftY) {
                // Soft ambient shadow cast onto the middle page
                translate(left = -1.dp.toPx(), top = 3.dp.toPx()) {
                    drawPath(
                        path = leafPath,
                        color = palette.shadow.copy(alpha = 0.24f)
                    )
                }

                // Deep forest-pine fill
                drawPath(
                    path = leafPath,
                    color = palette.leaf
                )

                // Delicate organic leaf midrib + cross-vein accent
                val veinStroke = 1.25.dp.toPx()
                val veinColor = palette.vein.copy(alpha = lerpFloat(0.76f, 0.92f, m))

                val stemStartX = heroRect.left + heroW * lerpFloat(0.47f, 0.39f, m)
                val stemStartY = heroRect.top + heroH * 0.79f
                val stemEndX = heroRect.left + heroW * lerpFloat(0.57f, 0.67f, m)
                val stemEndY = heroRect.top + heroH * 0.27f
                val stemCtrlX = (stemStartX + stemEndX) * 0.5f - heroW * lerpFloat(0.01f, 0.035f, m)
                val stemCtrlY = (stemStartY + stemEndY) * 0.5f - heroH * 0.02f

                veinPath.reset()
                veinPath.moveTo(stemStartX, stemStartY)
                veinPath.quadraticTo(stemCtrlX, stemCtrlY, stemEndX, stemEndY)
                drawPath(
                    path = veinPath,
                    color = veinColor,
                    style = Stroke(width = veinStroke, cap = StrokeCap.Round)
                )

                // Fine angled branch vein crossing the midrib
                val branchStartX = heroRect.left + heroW * lerpFloat(0.43f, 0.42f, m)
                val branchStartY = heroRect.top + heroH * lerpFloat(0.55f, 0.52f, m)
                val branchEndX = heroRect.left + heroW * lerpFloat(0.64f, 0.67f, m)
                val branchEndY = heroRect.top + heroH * lerpFloat(0.49f, 0.46f, m)
                drawLine(
                    color = veinColor,
                    start = Offset(branchStartX, branchStartY),
                    end = Offset(branchEndX, branchEndY),
                    strokeWidth = veinStroke * 0.92f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

/**
 * Builds a clean closed path with four independently animated corner radii using cubic-Bezier
 * circle approximations so the page-to-leaf morph stays silky smooth at every frame.
 */
private fun buildAsymmetricRoundedPath(
    path: Path,
    rect: Rect,
    topLeft: Float,
    topRight: Float,
    bottomRight: Float,
    bottomLeft: Float
) {
    val maxR = minOf(rect.width, rect.height) * 0.82f
    val tl = topLeft.coerceIn(0f, maxR)
    val tr = topRight.coerceIn(0f, maxR)
    val br = bottomRight.coerceIn(0f, maxR)
    val bl = bottomLeft.coerceIn(0f, maxR)

    // Ensure adjacent corners never overlap along any edge
    val topScale = if (tl + tr > rect.width) rect.width / (tl + tr) else 1f
    val bottomScale = if (bl + br > rect.width) rect.width / (bl + br) else 1f
    val leftScale = if (tl + bl > rect.height) rect.height / (tl + bl) else 1f
    val rightScale = if (tr + br > rect.height) rect.height / (tr + br) else 1f

    val sTl = tl * minOf(topScale, leftScale)
    val sTr = tr * minOf(topScale, rightScale)
    val sBr = br * minOf(bottomScale, rightScale)
    val sBl = bl * minOf(bottomScale, leftScale)

    // Magic cubic-Bezier constant for quarter-circle arcs: 4/3 * (sqrt(2) - 1)
    val k = 0.5522848f

    path.reset()
    path.moveTo(rect.left + sTl, rect.top)
    path.lineTo(rect.right - sTr, rect.top)
    if (sTr > 0f) {
        path.cubicTo(
            rect.right - sTr * (1f - k), rect.top,
            rect.right, rect.top + sTr * (1f - k),
            rect.right, rect.top + sTr
        )
    }
    path.lineTo(rect.right, rect.bottom - sBr)
    if (sBr > 0f) {
        path.cubicTo(
            rect.right, rect.bottom - sBr * (1f - k),
            rect.right - sBr * (1f - k), rect.bottom,
            rect.right - sBr, rect.bottom
        )
    }
    path.lineTo(rect.left + sBl, rect.bottom)
    if (sBl > 0f) {
        path.cubicTo(
            rect.left + sBl * (1f - k), rect.bottom,
            rect.left, rect.bottom - sBl * (1f - k),
            rect.left, rect.bottom - sBl
        )
    }
    path.lineTo(rect.left, rect.top + sTl)
    if (sTl > 0f) {
        path.cubicTo(
            rect.left, rect.top + sTl * (1f - k),
            rect.left + sTl * (1f - k), rect.top,
            rect.left + sTl, rect.top
        )
    }
    path.close()
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

@Composable
private fun PaperleafHairlineProgressBar(
    sweepState: State<Float>,
    reducedMotion: Boolean,
    trackColor: Color,
    indicatorColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.clip(CircleShape)
    ) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        // Hairline background track
        drawRoundRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = radius
        )

        if (reducedMotion) {
            // Calm static centered indicator for reduced motion
            val segW = size.width * 0.36f
            drawRoundRect(
                color = indicatorColor,
                topLeft = Offset((size.width - segW) * 0.5f, 0f),
                size = Size(segW, size.height),
                cornerRadius = radius
            )
        } else {
            val t = sweepState.value
            // Gently expands mid-track and narrows cleanly at edges just like the reference video
            val widthFrac = 0.24f + 0.16f * kotlin.math.sin(t * kotlin.math.PI).toFloat()
            val segW = size.width * widthFrac
            val x = (size.width + segW) * t - segW
            drawRoundRect(
                color = indicatorColor,
                topLeft = Offset(x, 0f),
                size = Size(segW, size.height),
                cornerRadius = radius
            )
        }
    }
}

/**
 * Editorial Page-to-Leaf Document Loading view for ViewerScreen, split compare, and PDF open states.
 * Shares the same signature botanical Paperleaf emblem, hairline progress sweep, and reduced-motion support.
 */
@Composable
fun PaperleafDocumentLoadingView(
    message: String,
    modifier: Modifier = Modifier,
    subtitle: String? = "A little space to read.",
    reducedMotionOverride: Boolean? = null
) {
    val palette = rememberPaperleafSplashPalette()
    val reducedMotion = rememberReducedMotionEnabled(reducedMotionOverride)
    val morphState = rememberPageToLeafMorphState(reducedMotion = reducedMotion)
    val sweepState = rememberHairlineProgressState(reducedMotion = reducedMotion)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            PaperleafPageToLeafEmblem(
                morphState = morphState,
                palette = palette,
                modifier = Modifier.size(width = 138.dp, height = 120.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = message,
                fontFamily = NewsreaderSerifFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                color = palette.title,
                textAlign = TextAlign.Center
            )

            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    fontFamily = InstrumentSansFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 14.sp,
                    color = palette.subtitle,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            PaperleafHairlineProgressBar(
                sweepState = sweepState,
                reducedMotion = reducedMotion,
                trackColor = palette.track,
                indicatorColor = palette.leaf,
                modifier = Modifier
                    .width(116.dp)
                    .height(3.dp)
            )
        }
    }
}

/**
 * Paper-color-aware animated shimmer skeleton for individual PDF pages while rendering bitmaps.
 * Guarantees crisp visibility on White, Sepia, and Night-Inverted paper in both Light and Dark themes.
 */
@Composable
fun BentoPageShimmerPlaceholder(
    pageNumber: Int,
    isDarkPaper: Boolean,
    isSepiaPaper: Boolean = false,
    modifier: Modifier = Modifier
) {
    val baseColor = when {
        isDarkPaper -> Color(0xFF282830)
        isSepiaPaper -> Color(0xFFE7DCC8)
        else -> Color(0xFFECECF1)
    }
    val highlightColor = when {
        isDarkPaper -> Color(0xFF3A3A46)
        isSepiaPaper -> Color(0xFFF6EFE2)
        else -> Color(0xFFF9F9FB)
    }
    val accentColor = if (isDarkPaper) BentoDarkSecondary else BentoIndigo
    val labelColor = when {
        isDarkPaper -> Color(0xFFB4B4C0)
        isSepiaPaper -> Color(0xFF5C4D3C)
        else -> Color(0xFF4A4A54)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BentoShimmerBox(
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .height(14.dp),
                shape = CircleShape,
                baseColor = baseColor,
                highlightColor = highlightColor
            )
            Spacer(modifier = Modifier.height(6.dp))
            repeat(5) { idx ->
                val widthFrac = when (idx) {
                    0 -> 0.96f
                    1 -> 0.90f
                    2 -> 0.94f
                    3 -> 0.82f
                    else -> 0.64f
                }
                BentoShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(widthFrac)
                        .height(9.dp),
                    shape = CircleShape,
                    baseColor = baseColor,
                    highlightColor = highlightColor
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            BentoShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp),
                shape = RoundedCornerShape(12.dp),
                baseColor = baseColor,
                highlightColor = highlightColor
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BentoPulseDot(color = accentColor, size = 7.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Rendering page $pageNumber…",
                style = BentoMonoStyle.copy(fontSize = 11.sp),
                color = labelColor
            )
        }
    }
}

/**
 * Compact animated Bento Ink progress card for PDF Tools, Page Organizer, and Content Editor operations.
 */
@Composable
fun PaperleafInlineLoadingCard(
    message: String,
    modifier: Modifier = Modifier,
    reducedMotionOverride: Boolean? = null
) {
    val cs = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotionEnabled(reducedMotionOverride)
    val barOffset = if (reducedMotion) {
        remember { mutableFloatStateOf(0.5f) }
    } else {
        val infinite = rememberInfiniteTransition(label = "inline_loading_bar")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1050, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "inline_loading_sweep"
        )
    }

    BentoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("inline_loading_card"),
        containerColor = cs.secondaryContainer,
        borderColor = cs.secondary.copy(alpha = 0.35f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!reducedMotion) {
                BentoPulseDot(color = cs.secondary, size = 9.dp)
            }
            Text(
                text = message,
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(cs.surface.copy(alpha = 0.45f))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val segWidth = size.width * 0.38f
                val x = if (reducedMotion) {
                    (size.width - segWidth) * 0.5f
                } else {
                    (size.width + segWidth) * barOffset.value - segWidth
                }
                drawRoundRect(
                    color = cs.secondary,
                    topLeft = Offset(x, 0f),
                    size = Size(segWidth, size.height),
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                )
            }
        }
    }
}
