package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.rappelColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class AppBackground(
    val id: String,
    val label: String,
    @DrawableRes val crispResId: Int,
    @DrawableRes val blurredResId: Int,
    val scrimTopAlpha: Float,
    val scrimMidAlpha: Float,
    val scrimBottomAlpha: Float,
    val isNew: Boolean = false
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
    AZURE_SAND(
        id = "AZURE_SAND",
        label = "Sable Azur",
        crispResId = R.drawable.img_bg_azure_sand,
        blurredResId = R.drawable.img_bg_azure_sand_blur,
        scrimTopAlpha = 0.60f,
        scrimMidAlpha = 0.50f,
        scrimBottomAlpha = 0.66f,
        isNew = true
    ),
    TURQUOISE_LAGOON(
        id = "TURQUOISE_LAGOON",
        label = "Lagon Bleu",
        crispResId = R.drawable.img_bg_turquoise_lagoon,
        blurredResId = R.drawable.img_bg_turquoise_lagoon_blur,
        scrimTopAlpha = 0.62f,
        scrimMidAlpha = 0.48f,
        scrimBottomAlpha = 0.64f,
        isNew = true
    ),
    GOLDEN_CROSSWALK(
        id = "GOLDEN_CROSSWALK",
        label = "Soleil Urbain",
        crispResId = R.drawable.img_bg_golden_crosswalk,
        blurredResId = R.drawable.img_bg_golden_crosswalk_blur,
        scrimTopAlpha = 0.56f,
        scrimMidAlpha = 0.40f,
        scrimBottomAlpha = 0.54f,
        isNew = true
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

private val backgroundBitmapCache = LruCache<Int, ImageBitmap>(6)
private val badgeBitmapCache = LruCache<Int, ImageBitmap>(4)

private fun computeSampleSize(
    rawWidth: Int,
    rawHeight: Int,
    reqWidth: Int,
    reqHeight: Int
): Int {
    var sampleSize = 1
    if (rawHeight > reqHeight || rawWidth > reqWidth) {
        val halfHeight = rawHeight / 2
        val halfWidth = rawWidth / 2
        while ((halfHeight / sampleSize) >= reqHeight && (halfWidth / sampleSize) >= reqWidth) {
            sampleSize *= 2
        }
    }
    return sampleSize.coerceAtLeast(1)
}

private fun decodeBackgroundBitmapSync(
    context: Context,
    @DrawableRes resId: Int
): ImageBitmap? {
    backgroundBitmapCache.get(resId)?.let { return it }
    val appCtx = context.applicationContext
    val metrics = appCtx.resources.displayMetrics
    val targetWidth = metrics.widthPixels.coerceIn(720, 1280)
    val targetHeight = metrics.heightPixels.coerceIn(1080, 1920)

    val boundsOpts = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
    }
    BitmapFactory.decodeResource(appCtx.resources, resId, boundsOpts)

    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = computeSampleSize(
            rawWidth = boundsOpts.outWidth,
            rawHeight = boundsOpts.outHeight,
            reqWidth = targetWidth,
            reqHeight = targetHeight
        )
        inPreferredConfig = Bitmap.Config.RGB_565
        inDither = true
    }
    return runCatching {
        BitmapFactory.decodeResource(appCtx.resources, resId, decodeOpts)?.asImageBitmap()
    }.getOrNull()?.also { decoded ->
        backgroundBitmapCache.put(resId, decoded)
    }
}

@Composable
fun rememberCachedSmallIconBitmap(
    @DrawableRes resId: Int,
    sampleSize: Int = 4
): ImageBitmap? {
    val context = LocalContext.current
    val cached = remember(resId) { badgeBitmapCache.get(resId) }
    val loaded by produceState(initialValue = cached, key1 = resId) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                badgeBitmapCache.get(resId) ?: runCatching {
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                    }
                    BitmapFactory.decodeResource(context.applicationContext.resources, resId, opts)
                        ?.asImageBitmap()
                }.getOrNull()?.also { decoded ->
                    badgeBitmapCache.put(resId, decoded)
                }
            }
        }
    }
    return loaded
}

private data class BackgroundLayerState(
    val bg: AppBackground,
    val blur: BlurIntensity,
    val resId: Int,
    val bitmap: ImageBitmap?
)

/**
 * Arrière-plan sélectionnable décodé de façon asynchrone à la résolution d'écran
 * avec mise en cache LRU et fondu fluide sans blocage du thread UI.
 */
@Composable
fun BotanicalBackground(
    selectedBackground: AppBackground,
    blurIntensity: BlurIntensity,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val colors = rappelColors
    val targetResId = when (blurIntensity) {
        BlurIntensity.LIGHT -> selectedBackground.crispResId
        BlurIntensity.MEDIUM, BlurIntensity.STRONG -> selectedBackground.blurredResId
    }

    var activeLayer by remember {
        mutableStateOf(
            BackgroundLayerState(
                bg = selectedBackground,
                blur = blurIntensity,
                resId = targetResId,
                bitmap = backgroundBitmapCache.get(targetResId)
            )
        )
    }

    LaunchedEffect(selectedBackground, blurIntensity, targetResId) {
        val readyBitmap = backgroundBitmapCache.get(targetResId) ?: withContext(Dispatchers.Default) {
            decodeBackgroundBitmapSync(context, targetResId)
        }
        activeLayer = BackgroundLayerState(
            bg = selectedBackground,
            blur = blurIntensity,
            resId = targetResId,
            bitmap = readyBitmap
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgDeep)
    ) {
        Crossfade(
            targetState = activeLayer,
            animationSpec = tween(durationMillis = 200),
            label = "bg_transition"
        ) { layer ->
            val extraVeil = when (layer.blur) {
                BlurIntensity.LIGHT -> -0.04f
                BlurIntensity.MEDIUM -> 0.0f
                BlurIntensity.STRONG -> 0.14f
            }
            val topAlpha = (layer.bg.scrimTopAlpha + extraVeil).coerceIn(0.25f, 0.88f)
            val midAlpha = (layer.bg.scrimMidAlpha + extraVeil).coerceIn(0.15f, 0.78f)
            val bottomAlpha = (layer.bg.scrimBottomAlpha + extraVeil).coerceIn(0.25f, 0.88f)
            val topColor = colors.bgDeep.copy(alpha = topAlpha)
            val midColor = colors.bgBase.copy(alpha = midAlpha)
            val bottomColor = colors.bgDeep.copy(alpha = bottomAlpha)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val scrimBrush = Brush.verticalGradient(
                            0.0f to topColor,
                            0.48f to midColor,
                            1.0f to bottomColor
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(brush = scrimBrush)
                        }
                    }
            ) {
                layer.bitmap?.let { img ->
                    Image(
                        bitmap = img,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        content()
    }
}

/**
 * Carte ou panneau verre dépoli léger : rendu optimisé à une seule passe avec reflet en cache GPU.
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
    Surface(
        modifier = modifier,
        shape = shape,
        color = fillColor,
        border = BorderStroke(borderWidth, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(
            modifier = Modifier.drawWithCache {
                val highlightBrush = Brush.verticalGradient(
                    0.0f to highlight,
                    1.0f to Color.Transparent
                )
                onDrawBehind {
                    drawRect(brush = highlightBrush)
                }
            },
            content = content
        )
    }
}
