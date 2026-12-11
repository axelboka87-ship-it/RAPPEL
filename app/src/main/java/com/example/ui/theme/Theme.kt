package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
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
    val target = paletteForBackgroundId(selectedBackground.id)
    val animSpec = remember { tween<androidx.compose.ui.graphics.Color>(durationMillis = 280) }

    val bgDeep by animateColorAsState(target.bgDeep, animSpec, label = "bgDeep")
    val bgBase by animateColorAsState(target.bgBase, animSpec, label = "bgBase")
    val bgElevated by animateColorAsState(target.bgElevated, animSpec, label = "bgElevated")
    val glassCardFill by animateColorAsState(target.glassCardFill, animSpec, label = "glassCardFill")
    val glassNavFill by animateColorAsState(target.glassNavFill, animSpec, label = "glassNavFill")
    val glassSheetFill by animateColorAsState(target.glassSheetFill, animSpec, label = "glassSheetFill")
    val glassPillFill by animateColorAsState(target.glassPillFill, animSpec, label = "glassPillFill")
    val glassBorder by animateColorAsState(target.glassBorder, animSpec, label = "glassBorder")
    val glassBorderSubtle by animateColorAsState(target.glassBorderSubtle, animSpec, label = "glassBorderSubtle")
    val accentPrimary by animateColorAsState(target.accentPrimary, animSpec, label = "accentPrimary")
    val accentPressed by animateColorAsState(target.accentPressed, animSpec, label = "accentPressed")
    val accentMuted by animateColorAsState(target.accentMuted, animSpec, label = "accentMuted")
    val accentContainer by animateColorAsState(target.accentContainer, animSpec, label = "accentContainer")
    val onAccent by animateColorAsState(target.onAccent, animSpec, label = "onAccent")
    val alarmGlow by animateColorAsState(target.alarmGlow, animSpec, label = "alarmGlow")
    val textPrimary by animateColorAsState(target.textPrimary, animSpec, label = "textPrimary")
    val textSecondary by animateColorAsState(target.textSecondary, animSpec, label = "textSecondary")
    val textMuted by animateColorAsState(target.textMuted, animSpec, label = "textMuted")
    val overdueAmber by animateColorAsState(target.overdueAmber, animSpec, label = "overdueAmber")

    val animatedPalette = remember(
        bgDeep, bgBase, bgElevated, glassCardFill, glassNavFill, glassSheetFill,
        glassPillFill, glassBorder, glassBorderSubtle, accentPrimary, accentPressed,
        accentMuted, accentContainer, onAccent, alarmGlow, textPrimary, textSecondary,
        textMuted, overdueAmber, target
    ) {
        RappelColors(
            bgDeep = bgDeep,
            bgBase = bgBase,
            bgElevated = bgElevated,
            glassCardFill = glassCardFill,
            glassCardHighlight = target.glassCardHighlight,
            glassNavFill = glassNavFill,
            glassSheetFill = glassSheetFill,
            glassPillFill = glassPillFill,
            glassBorder = glassBorder,
            glassBorderSubtle = glassBorderSubtle,
            accentPrimary = accentPrimary,
            accentPressed = accentPressed,
            accentMuted = accentMuted,
            accentContainer = accentContainer,
            onAccent = onAccent,
            alarmGlow = alarmGlow,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            textMuted = textMuted,
            overdueAmber = overdueAmber,
            overdueContainer = target.overdueContainer,
            dangerCoral = target.dangerCoral,
            dangerContainer = target.dangerContainer
        )
    }

    val dynamicColorScheme = remember(animatedPalette) {
        darkColorScheme(
            primary = animatedPalette.accentPrimary,
            onPrimary = animatedPalette.onAccent,
            primaryContainer = animatedPalette.accentContainer,
            onPrimaryContainer = animatedPalette.accentPrimary,
            secondary = animatedPalette.accentMuted,
            onSecondary = animatedPalette.onAccent,
            secondaryContainer = animatedPalette.glassPillFill,
            onSecondaryContainer = animatedPalette.textPrimary,
            tertiary = animatedPalette.overdueAmber,
            onTertiary = animatedPalette.onAccent,
            tertiaryContainer = animatedPalette.overdueContainer,
            onTertiaryContainer = animatedPalette.overdueAmber,
            background = animatedPalette.bgDeep,
            onBackground = animatedPalette.textPrimary,
            surface = animatedPalette.bgBase,
            onSurface = animatedPalette.textPrimary,
            surfaceVariant = animatedPalette.bgElevated,
            onSurfaceVariant = animatedPalette.textSecondary,
            outline = animatedPalette.glassBorder,
            outlineVariant = animatedPalette.glassBorderSubtle,
            error = animatedPalette.dangerCoral,
            onError = animatedPalette.onAccent,
            errorContainer = animatedPalette.dangerContainer,
            onErrorContainer = animatedPalette.dangerCoral
        )
    }

    CompositionLocalProvider(LocalRappelColors provides animatedPalette) {
        MaterialTheme(
            colorScheme = dynamicColorScheme,
            typography = RappelTypography,
            shapes = RappelShapes,
            content = content
        )
    }
}
