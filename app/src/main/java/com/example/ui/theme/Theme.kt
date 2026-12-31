package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val FajarColorScheme = darkColorScheme(
    primary = DawnAmber,
    onPrimary = InkMidnight,
    primaryContainer = DeepBronze,
    onPrimaryContainer = WarmGold,
    secondary = SerenityBlue,
    onSecondary = MidnightObsidian,
    secondaryContainer = NightIndigo,
    onSecondaryContainer = SerenityBlue,
    tertiary = MistyLavender,
    onTertiary = MidnightObsidian,
    background = MidnightObsidian,
    onBackground = ChalkWhite,
    surface = DeepTwilight,
    onSurface = ChalkWhite,
    surfaceVariant = SlateSurface,
    onSurfaceVariant = SoftMist,
    surfaceContainerLowest = MidnightObsidian,
    surfaceContainerLow = DeepTwilight,
    surfaceContainer = SlateSurface,
    surfaceContainerHigh = ElevatedDusk,
    surfaceContainerHighest = HairlineDusk,
    outline = HairlineDusk,
    outlineVariant = NightIndigo,
    error = AlertRose,
    onError = MidnightObsidian
)

val FajarShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun FajarTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = FajarColorScheme,
        typography = FajarTypography,
        shapes = FajarShapes,
        content = content
    )
}
