package com.example.paperleaf.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BentoMonoStyle
import com.example.ui.theme.bentoCardColor

/**
 * Core Paperleaf Bento Ink card container:
 * Flat 0dp elevation, 18.dp rounded corners, 1.dp hairline border (`outlineVariant`),
 * pure white surface in light mode and elevated zinc (#18181B) in dark mode.
 */
@Composable
fun BentoCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    containerColor: Color = bentoCardColor(),
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    borderWidth: Dp = 1.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val animatedBg by animateColorAsState(
        targetValue = containerColor,
        animationSpec = tween(200),
        label = "bento_card_bg"
    )
    val animatedBorder by animateColorAsState(
        targetValue = borderColor,
        animationSpec = tween(200),
        label = "bento_card_border"
    )
    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = modifier.bentoPressScale(interactionSource, pressedScale = 0.978f),
            shape = shape,
            color = animatedBg,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(borderWidth, animatedBorder),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = animatedBg,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(borderWidth, animatedBorder),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

/**
 * Bento Card with a soft pastel gradient wash (used for featured Continue Reading hero card).
 */
@Composable
fun BentoGradientCard(
    brush: Brush,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scaleMod = if (onClick != null) {
        Modifier.bentoPressScale(interactionSource, pressedScale = 0.98f)
    } else {
        Modifier
    }
    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = androidx.compose.material3.ripple(),
            onClick = onClick
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .then(scaleMod)
            .clip(shape)
            .background(brush)
            .border(1.dp, borderColor, shape)
            .then(clickMod)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/**
 * Crisp Bento top-bar square icon button (14.dp corners, 1.dp border, 48.dp touch target).
 */
@Composable
fun BentoHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = bentoCardColor(),
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val animatedBg by animateColorAsState(containerColor, tween(180), label = "header_btn_bg")
    val animatedTint by animateColorAsState(
        if (enabled) iconTint else iconTint.copy(alpha = 0.38f),
        tween(180),
        label = "header_btn_tint"
    )
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .bentoPressScale(interactionSource, pressedScale = 0.92f, enabled = enabled)
            .minimumInteractiveComponentSize()
            .size(44.dp),
        shape = RoundedCornerShape(14.dp),
        color = animatedBg,
        contentColor = animatedTint,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = animatedTint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * High-contrast Ink Black (or pure white in dark mode) rounded-full pill primary CTA.
 */
@Composable
fun BentoPrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    leadingPainter: Painter? = null,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .bentoPressScale(interactionSource, pressedScale = 0.95f, enabled = enabled)
            .minimumInteractiveComponentSize(),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        contentPadding = contentPadding,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
        } else if (leadingPainter != null) {
            Icon(
                painter = leadingPainter,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

enum class BentoBadgeTone { NEUTRAL, INDIGO, EMERALD, CORAL, INK }

/**
 * Compact rounded-full semantic pill badge (e.g., "Offline", "Device Only", "2026 · 24p", "82%").
 */
@Composable
fun BentoPillBadge(
    text: String,
    modifier: Modifier = Modifier,
    tone: BentoBadgeTone = BentoBadgeTone.NEUTRAL,
    icon: ImageVector? = null,
    painter: Painter? = null,
    useMono: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = when (tone) {
        BentoBadgeTone.NEUTRAL -> cs.surfaceContainer to cs.onSurfaceVariant
        BentoBadgeTone.INDIGO -> cs.secondaryContainer to cs.onSecondaryContainer
        BentoBadgeTone.EMERALD -> cs.tertiaryContainer to cs.onTertiaryContainer
        BentoBadgeTone.CORAL -> cs.errorContainer to cs.onErrorContainer
        BentoBadgeTone.INK -> cs.primary to cs.onPrimary
    }
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = bg,
        contentColor = fg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(13.dp)
                )
            } else if (painter != null) {
                Icon(
                    painter = painter,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = text,
                style = if (useMono) BentoMonoStyle.copy(fontSize = 11.sp) else MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MaterialTheme.typography.labelLarge.fontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Tinted rounded square icon badge used inside Quick Actions, Recent Files, PDF Actions, and Settings rows.
 */
@Composable
fun BentoTintedIconBox(
    icon: ImageVector,
    containerColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    cornerRadius: Dp = 12.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun BentoTintedIconBox(
    painter: Painter,
    containerColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    cornerRadius: Dp = 12.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painter,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Clean 6.dp rounded pill storage / progress indicator bar.
 */
@Composable
fun BentoProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    height: Dp = 6.dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = BentoMotionDefaults.GentleSpring,
        label = "bento_progress_fill"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        if (animatedProgress > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/**
 * Top-level destinations represented in the signature Bento Ink floating pill navigation dock.
 */
enum class BentoNavDestination(
    val label: String,
    val contentDesc: String,
    val tag: String
) {
    LIBRARY("Library", "Library", "bento_nav_library"),
    READER("Reader", "Reader", "bento_nav_reader"),
    TOOLS("Tools", "PDF tools", "bento_nav_tools"),
    ORGANIZE("Organize", "Organize pages", "bento_nav_organize"),
    SETTINGS("Settings", "Settings", "bento_nav_settings")
}

@Composable
private fun BentoNavIcon(
    dest: BentoNavDestination,
    selected: Boolean,
    tint: Color,
    size: Dp
) {
    when (dest) {
        BentoNavDestination.LIBRARY -> Icon(
            imageVector = if (selected) Icons.Filled.Home else Icons.Outlined.Home,
            contentDescription = dest.contentDesc,
            tint = tint,
            modifier = Modifier.size(size)
        )
        BentoNavDestination.READER -> Icon(
            painter = painterResource(R.drawable.ic_document),
            contentDescription = dest.contentDesc,
            tint = tint,
            modifier = Modifier.size(size)
        )
        BentoNavDestination.TOOLS -> Icon(
            painter = painterResource(R.drawable.ic_tools),
            contentDescription = dest.contentDesc,
            tint = tint,
            modifier = Modifier.size(size)
        )
        BentoNavDestination.ORGANIZE -> Icon(
            painter = painterResource(R.drawable.ic_grid_view),
            contentDescription = dest.contentDesc,
            tint = tint,
            modifier = Modifier.size(size)
        )
        BentoNavDestination.SETTINGS -> Icon(
            imageVector = if (selected) Icons.Filled.Settings else Icons.Outlined.Settings,
            contentDescription = dest.contentDesc,
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}

/**
 * Signature Paperleaf Bento Ink Floating Pill Bottom Navigation Dock:
 * Floating white / dark-zinc rounded-full pill bar with 1.dp hairline border,
 * ink-black active pill (`icon + label + small dot`), and circular inactive buttons.
 */
@Composable
fun BentoFloatingNavDock(
    selected: BentoNavDestination,
    onSelect: (BentoNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    showReaderItem: Boolean = true,
    showOrganizeItem: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    val items = buildList {
        add(BentoNavDestination.LIBRARY)
        if (showReaderItem) add(BentoNavDestination.READER)
        add(BentoNavDestination.TOOLS)
        if (showOrganizeItem) add(BentoNavDestination.ORGANIZE)
        add(BentoNavDestination.SETTINGS)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
            shape = CircleShape,
            color = bentoCardColor(),
            border = BorderStroke(1.dp, cs.outlineVariant),
            shadowElevation = 6.dp,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { dest ->
                    val isSelected = dest == selected
                    val interactionSource = remember { MutableInteractionSource() }
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) cs.primary else cs.surfaceContainer,
                        animationSpec = tween(220),
                        label = "bento_nav_bg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (isSelected) cs.onPrimary else cs.onSurfaceVariant,
                        animationSpec = tween(220),
                        label = "bento_nav_fg"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.06f else 1f,
                        animationSpec = BentoMotionDefaults.SnappySpring,
                        label = "bento_nav_icon_scale"
                    )

                    Row(
                        modifier = Modifier
                            .testTag(dest.tag)
                            .bentoPressScale(interactionSource, pressedScale = 0.93f)
                            .minimumInteractiveComponentSize()
                            .animateContentSize(
                                animationSpec = spring(
                                    dampingRatio = 0.78f,
                                    stiffness = 460f
                                )
                            )
                            .clip(CircleShape)
                            .background(bg)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = androidx.compose.material3.ripple(),
                                role = Role.Tab
                            ) { onSelect(dest) }
                            .padding(
                                horizontal = if (isSelected) 16.dp else 12.dp,
                                vertical = 10.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier.graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                        ) {
                            BentoNavIcon(
                                dest = dest,
                                selected = isSelected,
                                tint = fg,
                                size = if (isSelected) 18.dp else 20.dp
                            )
                        }
                        AnimatedVisibility(
                            visible = isSelected,
                            enter = fadeIn(tween(180)) + expandHorizontally(
                                animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f)
                            ),
                            exit = fadeOut(tween(120)) + shrinkHorizontally(
                                animationSpec = tween(160)
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(start = 8.dp)
                            ) {
                                Text(
                                    text = dest.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = fg,
                                    maxLines = 1
                                )
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(fg)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Adaptive Tablet Left Bento Navigation Rail (84.dp wide rounded floating rail)
 * matching the Stitch Paperleaf Tablet Reader & Organizer layouts.
 */
@Composable
fun BentoTabletNavRail(
    selected: BentoNavDestination,
    onSelect: (BentoNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    showReaderItem: Boolean = true,
    showOrganizeItem: Boolean = true
) {
    val cs = MaterialTheme.colorScheme
    val items = buildList {
        add(BentoNavDestination.LIBRARY)
        if (showReaderItem) add(BentoNavDestination.READER)
        add(BentoNavDestination.TOOLS)
        if (showOrganizeItem) add(BentoNavDestination.ORGANIZE)
        add(BentoNavDestination.SETTINGS)
    }

    Surface(
        modifier = modifier
            .width(80.dp)
            .fillMaxHeight()
            .padding(vertical = 12.dp, horizontal = 8.dp),
        shape = RoundedCornerShape(22.dp),
        color = bentoCardColor(),
        border = BorderStroke(1.dp, cs.outlineVariant),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items.forEach { dest ->
                val isSelected = dest == selected
                val interactionSource = remember { MutableInteractionSource() }
                val bg by animateColorAsState(
                    targetValue = if (isSelected) cs.primary else Color.Transparent,
                    animationSpec = tween(200),
                    label = "rail_bg"
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) cs.onPrimary else cs.onSurfaceVariant,
                    animationSpec = tween(200),
                    label = "rail_fg"
                )
                Column(
                    modifier = Modifier
                        .testTag("${dest.tag}_rail")
                        .bentoPressScale(interactionSource, pressedScale = 0.93f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = androidx.compose.material3.ripple(),
                            role = Role.Tab
                        ) { onSelect(dest) }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    BentoNavIcon(
                        dest = dest,
                        selected = isSelected,
                        tint = fg,
                        size = 20.dp
                    )
                    Text(
                        text = dest.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MaterialTheme.typography.labelLarge.fontFamily,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = fg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
