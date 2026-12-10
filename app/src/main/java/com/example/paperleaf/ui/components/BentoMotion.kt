package com.example.paperleaf.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Shared Bento Ink motion tokens: fast, tactile springs and crisp under-300ms transitions.
 */
object BentoMotionDefaults {
    const val STANDARD_DURATION_MS = 180
    const val QUICK_DURATION_MS = 125
    const val STAGGER_STEP_MS = 24

    val SnappySpring = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = 620f
    )

    val GentleSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 460f
    )

    fun screenEnter(): EnterTransition =
        slideInHorizontally(
            initialOffsetX = { fullWidth -> (fullWidth * 0.12f).toInt() },
            animationSpec = tween(STANDARD_DURATION_MS, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(STANDARD_DURATION_MS, easing = FastOutSlowInEasing))

    fun screenExit(): ExitTransition =
        slideOutHorizontally(
            targetOffsetX = { fullWidth -> -(fullWidth * 0.06f).toInt() },
            animationSpec = tween(QUICK_DURATION_MS, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(QUICK_DURATION_MS, easing = FastOutSlowInEasing))

    fun screenPopEnter(): EnterTransition =
        slideInHorizontally(
            initialOffsetX = { fullWidth -> -(fullWidth * 0.10f).toInt() },
            animationSpec = tween(STANDARD_DURATION_MS, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(STANDARD_DURATION_MS, easing = FastOutSlowInEasing))

    fun screenPopExit(): ExitTransition =
        slideOutHorizontally(
            targetOffsetX = { fullWidth -> (fullWidth * 0.12f).toInt() },
            animationSpec = tween(QUICK_DURATION_MS, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(QUICK_DURATION_MS, easing = FastOutSlowInEasing))

    fun topBarEnter(): EnterTransition =
        slideInVertically(
            initialOffsetY = { -it },
            animationSpec = tween(170, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(140))

    fun topBarExit(): ExitTransition =
        slideOutVertically(
            targetOffsetY = { -it },
            animationSpec = tween(140, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(120))

    fun bottomBarEnter(): EnterTransition =
        slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(180, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(140))

    fun bottomBarExit(): ExitTransition =
        slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(140, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(120))

    fun popScaleEnter(): EnterTransition =
        scaleIn(
            initialScale = 0.90f,
            animationSpec = tween(160, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(140))

    fun popScaleExit(): ExitTransition =
        scaleOut(
            targetScale = 0.92f,
            animationSpec = tween(130, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(110))
}

/**
 * Tactile spring press scale feedback driven by [InteractionSource].
 */
fun Modifier.bentoPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.965f,
    enabled: Boolean = true
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) pressedScale else 1f,
        animationSpec = BentoMotionDefaults.SnappySpring,
        label = "bento_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Subtle staggered vertical glide-in and fade reveal for Bento cards & dashboard rows.
 * Plays once per composition mount and stays under 300ms per item for a crisp, unhurried feel.
 */
@Composable
fun BentoStaggeredEntrance(
    index: Int,
    modifier: Modifier = Modifier,
    maxDelayIndex: Int = 7,
    slideOffsetPx: Float = 24f,
    content: @Composable () -> Unit
) {
    val alpha = remember { Animatable(0f) }
    val offsetY = remember { Animatable(slideOffsetPx) }

    LaunchedEffect(Unit) {
        val delayMs = (index.coerceIn(0, maxDelayIndex) * BentoMotionDefaults.STAGGER_STEP_MS).toLong()
        if (delayMs > 0L) delay(delayMs)
        launch {
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 165, easing = FastOutSlowInEasing)
            )
        }
        launch {
            offsetY.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.84f,
                    stiffness = 560f
                )
            )
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha.value
            this.translationY = offsetY.value
        }
    ) {
        content()
    }
}

/**
 * Smooth vertical rolling numeric counter for KPI badges and document tallies.
 */
@Composable
fun BentoAnimatedCounter(
    count: Int,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = count,
        transitionSpec = {
            if (targetState >= initialState) {
                ContentTransform(
                    targetContentEnter = slideInVertically(
                        initialOffsetY = { it / 2 },
                        animationSpec = tween(200, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(180)),
                    initialContentExit = slideOutVertically(
                        targetOffsetY = { -it / 2 },
                        animationSpec = tween(160, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(140))
                )
            } else {
                ContentTransform(
                    targetContentEnter = slideInVertically(
                        initialOffsetY = { -it / 2 },
                        animationSpec = tween(200, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(180)),
                    initialContentExit = slideOutVertically(
                        targetOffsetY = { it / 2 },
                        animationSpec = tween(160, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(140))
                )
            }
        },
        modifier = modifier,
        label = "bento_animated_counter"
    ) { target ->
        Text(
            text = target.toString(),
            style = style,
            color = color
        )
    }
}

/**
 * Smooth diagonal shimmer placeholder block used in loading screens and PDF page skeletons.
 */
@Composable
fun BentoShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
    baseColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    highlightColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest
) {
    val infiniteTransition = rememberInfiniteTransition(label = "bento_shimmer_transition")
    val shimmerShift = infiniteTransition.animateFloat(
        initialValue = -1.2f,
        targetValue = 2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bento_shimmer_shift"
    )
    val gradientColors = remember(baseColor, highlightColor) {
        listOf(baseColor, highlightColor, baseColor)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                val shift = shimmerShift.value
                drawRect(
                    brush = Brush.linearGradient(
                        colors = gradientColors,
                        start = Offset(x = shift * size.width.coerceAtLeast(320f), y = 0f),
                        end = Offset(x = (shift + 1f) * size.width.coerceAtLeast(320f), y = size.height.coerceAtLeast(160f))
                    )
                )
            }
    )
}

/**
 * Subtle breathing live status dot (e.g., active offline engine or loading progress indicator).
 * Reads animation state strictly in the graphics layer phase to avoid recompositions.
 */
@Composable
fun BentoPulseDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 7.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "bento_pulse_dot")
    val pulse = infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bento_pulse_alpha"
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val p = pulse.value
                alpha = p
                val s = 0.88f + (p - 0.55f) * 0.35f
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .background(color)
    )
}
