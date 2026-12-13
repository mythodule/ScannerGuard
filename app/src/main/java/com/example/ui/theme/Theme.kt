package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val SampleGuardDarkColorScheme = darkColorScheme(
    primary = EmeraldBright,
    onPrimary = ObsidianNight,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldBright,
    secondary = CyanPulse,
    onSecondary = ObsidianNight,
    secondaryContainer = CyanDeep,
    onSecondaryContainer = CyanPulse,
    tertiary = AmberWarning,
    onTertiary = ObsidianNight,
    tertiaryContainer = AmberDeep,
    onTertiaryContainer = AmberWarning,
    error = CrimsonAlert,
    onError = Color.White,
    errorContainer = CrimsonDeep,
    onErrorContainer = CrimsonAlert,
    background = ObsidianNight,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline.copy(alpha = 0.55f)
)

private val SampleGuardLightColorScheme = lightColorScheme(
    primary = EmeraldLightPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldLightContainer,
    onPrimaryContainer = EmeraldDarkText,
    secondary = Color(0xFF007B8F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2F3F9),
    onSecondaryContainer = Color(0xFF004E5C),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF92400E),
    error = CrimsonLightError,
    onError = Color.White,
    errorContainer = CrimsonLightContainer,
    onErrorContainer = Color(0xFF8C1D1D),
    background = LightCanvas,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    outline = LightOutline,
    outlineVariant = LightOutline.copy(alpha = 0.6f)
)

val SampleGuardShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SampleGuardTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SampleGuardDarkColorScheme else SampleGuardLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SampleGuardTypography,
        shapes = SampleGuardShapes,
        content = content
    )
}
