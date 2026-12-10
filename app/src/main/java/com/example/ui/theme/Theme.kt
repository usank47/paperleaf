package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.paperleaf.data.ThemeMode

val LightBentoInkColorScheme = lightColorScheme(
    primary = BentoLightPrimary,
    onPrimary = BentoLightOnPrimary,
    primaryContainer = BentoLightPrimaryContainer,
    onPrimaryContainer = BentoLightOnPrimaryContainer,
    secondary = BentoLightSecondary,
    onSecondary = BentoLightOnSecondary,
    secondaryContainer = BentoLightSecondaryContainer,
    onSecondaryContainer = BentoLightOnSecondaryContainer,
    tertiary = BentoLightTertiary,
    onTertiary = BentoLightOnTertiary,
    tertiaryContainer = BentoLightTertiaryContainer,
    onTertiaryContainer = BentoLightOnTertiaryContainer,
    background = BentoLightBackground,
    onBackground = BentoLightOnSurface,
    surface = BentoLightSurface,
    onSurface = BentoLightOnSurface,
    surfaceVariant = BentoLightSurfaceContainer,
    onSurfaceVariant = BentoLightOnSurfaceVariant,
    surfaceTint = BentoLightPrimary,
    surfaceContainerLowest = BentoLightSurfaceContainerLowest,
    surfaceContainerLow = BentoLightSurfaceContainerLow,
    surfaceContainer = BentoLightSurfaceContainer,
    surfaceContainerHigh = BentoLightSurfaceContainerHigh,
    surfaceContainerHighest = BentoLightSurfaceContainerHighest,
    inverseSurface = BentoLightInverseSurface,
    inverseOnSurface = BentoLightInverseOnSurface,
    inversePrimary = BentoDarkPrimary,
    outline = BentoLightOutline,
    outlineVariant = BentoLightOutlineVariant,
    scrim = Color.Black,
    error = BentoLightError,
    onError = BentoLightOnError,
    errorContainer = BentoLightErrorContainer,
    onErrorContainer = BentoLightOnErrorContainer
)

val DarkBentoInkColorScheme = darkColorScheme(
    primary = BentoDarkPrimary,
    onPrimary = BentoDarkOnPrimary,
    primaryContainer = BentoDarkPrimaryContainer,
    onPrimaryContainer = BentoDarkOnPrimaryContainer,
    secondary = BentoDarkSecondary,
    onSecondary = BentoDarkOnSecondary,
    secondaryContainer = BentoDarkSecondaryContainer,
    onSecondaryContainer = BentoDarkOnSecondaryContainer,
    tertiary = BentoDarkTertiary,
    onTertiary = BentoDarkOnTertiary,
    tertiaryContainer = BentoDarkTertiaryContainer,
    onTertiaryContainer = BentoDarkOnTertiaryContainer,
    background = BentoDarkBackground,
    onBackground = BentoDarkOnSurface,
    surface = BentoDarkSurface,
    onSurface = BentoDarkOnSurface,
    surfaceVariant = BentoDarkSurfaceContainer,
    onSurfaceVariant = BentoDarkOnSurfaceVariant,
    surfaceTint = BentoDarkPrimary,
    surfaceContainerLowest = BentoDarkSurfaceContainerLowest,
    surfaceContainerLow = BentoDarkSurfaceContainerLow,
    surfaceContainer = BentoDarkSurfaceContainer,
    surfaceContainerHigh = BentoDarkSurfaceContainerHigh,
    surfaceContainerHighest = BentoDarkSurfaceContainerHighest,
    inverseSurface = BentoDarkInverseSurface,
    inverseOnSurface = BentoDarkInverseOnSurface,
    inversePrimary = BentoLightPrimary,
    outline = BentoDarkOutline,
    outlineVariant = BentoDarkOutlineVariant,
    scrim = Color.Black,
    error = BentoDarkError,
    onError = BentoDarkOnError,
    errorContainer = BentoDarkErrorContainer,
    onErrorContainer = BentoDarkOnErrorContainer
)

val BentoShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

val LocalPaperleafDarkTheme = staticCompositionLocalOf { false }

/**
 * Crisp bento card surface color:
 * - Light mode: pure white (#FFFFFF) over alabaster canvas (#F5F5F7)
 * - Dark mode: elevated zinc (#18181B) over deep ink canvas (#0E0F12)
 */
@Composable
fun bentoCardColor(colorScheme: ColorScheme = MaterialTheme.colorScheme): Color {
    return if (LocalPaperleafDarkTheme.current) {
        colorScheme.surfaceContainerLow
    } else {
        colorScheme.surfaceContainerLowest
    }
}

@Composable
fun PaperleafTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalPaperleafDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkBentoInkColorScheme else LightBentoInkColorScheme,
            typography = PaperleafTypography,
            shapes = BentoShapes,
            content = content
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
