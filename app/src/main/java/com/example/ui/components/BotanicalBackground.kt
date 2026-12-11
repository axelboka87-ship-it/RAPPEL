package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.rappelColors

enum class AppBackground(
    val id: String,
    val label: String,
    @DrawableRes val crispResId: Int,
    @DrawableRes val blurredResId: Int,
    val scrimTopAlpha: Float,
    val scrimMidAlpha: Float,
    val scrimBottomAlpha: Float
) {
    FOREST(
        id = "FOREST",
        label = "Forêt",
        crispResId = R.drawable.img_forest_botanical_1796816542171,
        blurredResId = R.drawable.img_bg_forest_blur,
        scrimTopAlpha = 0.54f,
        scrimMidAlpha = 0.24f,
        scrimBottomAlpha = 0.42f
    ),
    DESK_PLANNER(
        id = "DESK_PLANNER",
        label = "Bureau",
        crispResId = R.drawable.img_bg_desk_planner_1796816839303,
        blurredResId = R.drawable.img_bg_desk_blur,
        scrimTopAlpha = 0.56f,
        scrimMidAlpha = 0.38f,
        scrimBottomAlpha = 0.54f
    ),
    SKETCHBOOK(
        id = "SKETCHBOOK",
        label = "Atelier",
        crispResId = R.drawable.img_bg_sketchbook_1796816839962,
        blurredResId = R.drawable.img_bg_sketch_blur,
        scrimTopAlpha = 0.56f,
        scrimMidAlpha = 0.38f,
        scrimBottomAlpha = 0.54f
    ),
    SLATE_LATTE(
        id = "SLATE_LATTE",
        label = "Ardoise",
        crispResId = R.drawable.img_bg_slate_latte_1796816840248,
        blurredResId = R.drawable.img_bg_slate_blur,
        scrimTopAlpha = 0.48f,
        scrimMidAlpha = 0.26f,
        scrimBottomAlpha = 0.46f
    ),
    GOLD_ESPRESSO(
        id = "GOLD_ESPRESSO",
        label = "Or & Café",
        crispResId = R.drawable.img_bg_gold_espresso_1796816840698,
        blurredResId = R.drawable.img_bg_gold_blur,
        scrimTopAlpha = 0.46f,
        scrimMidAlpha = 0.24f,
        scrimBottomAlpha = 0.44f
    ),
    PEBBLES_SEA(
        id = "PEBBLES_SEA",
        label = "Galets & Mer",
        crispResId = R.drawable.img_bg_pebbles_sea,
        blurredResId = R.drawable.img_bg_pebbles_sea_blur,
        scrimTopAlpha = 0.60f,
        scrimMidAlpha = 0.44f,
        scrimBottomAlpha = 0.62f
    ),
    ZEN_STONES(
        id = "ZEN_STONES",
        label = "Pierres Zen",
        crispResId = R.drawable.img_bg_zen_stones,
        blurredResId = R.drawable.img_bg_zen_stones_blur,
        scrimTopAlpha = 0.56f,
        scrimMidAlpha = 0.40f,
        scrimBottomAlpha = 0.58f
    ),
    WHITE_BEACH(
        id = "WHITE_BEACH",
        label = "Plage Blanche",
        crispResId = R.drawable.img_bg_white_beach,
        blurredResId = R.drawable.img_bg_white_beach_blur,
        scrimTopAlpha = 0.64f,
        scrimMidAlpha = 0.50f,
        scrimBottomAlpha = 0.66f
    ),
    SOFT_BLUE_ROOM(
        id = "SOFT_BLUE_ROOM",
        label = "Salon Bleu",
        crispResId = R.drawable.img_bg_soft_blue_room,
        blurredResId = R.drawable.img_bg_soft_blue_room_blur,
        scrimTopAlpha = 0.62f,
        scrimMidAlpha = 0.48f,
        scrimBottomAlpha = 0.64f
    ),
    FRESH_GREEN(
        id = "FRESH_GREEN",
        label = "Sauge Lumière",
        crispResId = R.drawable.img_bg_fresh_green,
        blurredResId = R.drawable.img_bg_fresh_green_blur,
        scrimTopAlpha = 0.62f,
        scrimMidAlpha = 0.46f,
        scrimBottomAlpha = 0.64f
    );

    companion object {
        fun fromId(id: String): AppBackground =
            entries.firstOrNull { it.id == id } ?: FOREST
    }
}

enum class BlurIntensity(
    val id: String,
    val label: String
) {
    LIGHT(id = "LIGHT", label = "Léger"),
    MEDIUM(id = "MEDIUM", label = "Doux"),
    STRONG(id = "STRONG", label = "Prononcé");

    companion object {
        fun fromId(id: String): BlurIntensity =
            entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

/**
 * Arrière-plan sélectionnable à une seule couche d'image pour un rendu 60 fps fluide
 * avec flou léger pré-calculé et voile sombre transparent pour la lisibilité.
 */
@Composable
fun BotanicalBackground(
    selectedBackground: AppBackground,
    blurIntensity: BlurIntensity,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = rappelColors
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgDeep)
    ) {
        Crossfade(
            targetState = selectedBackground to blurIntensity,
            animationSpec = tween(durationMillis = 240),
            label = "bg_transition"
        ) { (bg, blur) ->
            val resId = when (blur) {
                BlurIntensity.LIGHT -> bg.crispResId
                BlurIntensity.MEDIUM, BlurIntensity.STRONG -> bg.blurredResId
            }
            val extraVeil = when (blur) {
                BlurIntensity.LIGHT -> -0.04f
                BlurIntensity.MEDIUM -> 0.0f
                BlurIntensity.STRONG -> 0.14f
            }
            val scrimBrush = remember(bg, blur, colors.bgDeep, colors.bgBase) {
                Brush.verticalGradient(
                    0.0f to colors.bgDeep.copy(
                        alpha = (bg.scrimTopAlpha + extraVeil).coerceIn(0.25f, 0.88f)
                    ),
                    0.48f to colors.bgBase.copy(
                        alpha = (bg.scrimMidAlpha + extraVeil).coerceIn(0.15f, 0.78f)
                    ),
                    1.0f to colors.bgDeep.copy(
                        alpha = (bg.scrimBottomAlpha + extraVeil).coerceIn(0.25f, 0.88f)
                    )
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(scrimBrush)
                )
            }
        }

        content()
    }
}

/**
 * Carte ou panneau verre dépoli léger : fond translucide, reflet subtil et fine bordure blanche ~20 %.
 */
@Composable
fun FrostedGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    fillColor: Color = rappelColors.glassCardFill,
    borderColor: Color = rappelColors.glassBorder,
    borderWidth: Dp = 1.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val highlight = rappelColors.glassCardHighlight
    val highlightBrush = remember(highlight) {
        Brush.verticalGradient(
            0.0f to highlight,
            1.0f to Color.Transparent
        )
    }
    Surface(
        modifier = modifier,
        shape = shape,
        color = fillColor,
        border = BorderStroke(borderWidth, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(
            modifier = Modifier.background(highlightBrush),
            content = content
        )
    }
}
