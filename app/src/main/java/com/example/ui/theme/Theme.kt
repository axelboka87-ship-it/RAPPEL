package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.example.ui.components.AppBackground

val LocalRappelColors = compositionLocalOf { ForestRappelColors }

val rappelColors: RappelColors
    @Composable
    @ReadOnlyComposable
    get() = LocalRappelColors.current

val RappelShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun RappelTheme(
    selectedBackground: AppBackground = AppBackground.FOREST,
    content: @Composable () -> Unit
) {
    val palette = remember(selectedBackground.id) {
        paletteForBackgroundId(selectedBackground.id)
    }

    val dynamicColorScheme = remember(palette) {
        darkColorScheme(
            primary = palette.accentPrimary,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentContainer,
            onPrimaryContainer = palette.accentPrimary,
            secondary = palette.accentMuted,
            onSecondary = palette.onAccent,
            secondaryContainer = palette.glassPillFill,
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.overdueAmber,
            onTertiary = palette.onAccent,
            tertiaryContainer = palette.overdueContainer,
            onTertiaryContainer = palette.overdueAmber,
            background = palette.bgDeep,
            onBackground = palette.textPrimary,
            surface = palette.bgBase,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.bgElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.glassBorder,
            outlineVariant = palette.glassBorderSubtle,
            error = palette.dangerCoral,
            onError = palette.onAccent,
            errorContainer = palette.dangerContainer,
            onErrorContainer = palette.dangerCoral
        )
    }

    CompositionLocalProvider(LocalRappelColors provides palette) {
        MaterialTheme(
            colorScheme = dynamicColorScheme,
            typography = RappelTypography,
            shapes = RappelShapes,
            content = content
        )
    }
}
