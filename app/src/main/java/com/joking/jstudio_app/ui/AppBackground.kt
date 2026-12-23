package com.joking.jstudio_app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.LocalUiStyle
import com.joking.jstudio_app.ui.theme.NeuDarkMistBottom
import com.joking.jstudio_app.ui.theme.NeuDarkMistTop
import com.joking.jstudio_app.ui.theme.NeuLightMistBottom
import com.joking.jstudio_app.ui.theme.NeuLightMistTop
import com.joking.jstudio_app.ui.theme.UiPaletteState
import com.joking.jstudio_app.ui.theme.UiStyle
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun AppBackground(settings: AppSettings, content: @Composable () -> Unit) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val dark = remember(surfaceColor) { surfaceColor.luminance() < 0.5f }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            BackgroundBase(dark)
            BackgroundMediaLayer(settings)
        }
        content()
    }
}

@Composable
private fun BackgroundMediaLayer(settings: AppSettings) {
    if (!settings.backgroundEnabled || settings.backgroundPath.isBlank()) return
    if (isDynamicBackground(settings.backgroundPath)) {
        DynamicBackgroundLayer(
            path = settings.backgroundPath,
            opacity = settings.backgroundOpacity,
            dim = settings.backgroundDim,
            volume = settings.backgroundVolume,
            offsetX = settings.backgroundOffsetX,
            offsetY = settings.backgroundOffsetY,
            scale = settings.backgroundScale,
            rotation = settings.backgroundRotation,
            mirrorH = settings.backgroundMirrorH,
            mirrorV = settings.backgroundMirrorV,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        BackgroundImage(
            path = settings.backgroundPath,
            offsetX = settings.backgroundOffsetX,
            offsetY = settings.backgroundOffsetY,
            scale = settings.backgroundScale,
            blurDp = settings.backgroundBlur,
            brightness = settings.backgroundBrightness,
            opacity = settings.backgroundOpacity,
            rotation = settings.backgroundRotation,
            mirrorH = settings.backgroundMirrorH,
            mirrorV = settings.backgroundMirrorV,
            modifier = Modifier.fillMaxSize(),
        )
        if (settings.backgroundDim > 0f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = settings.backgroundDim)),
            )
        }
    }
}

internal fun backgroundGradient(dark: Boolean, style: UiStyle = UiStyle.FLAT): Brush =
    Brush.verticalGradient(backgroundStops(dark, style))

internal fun backgroundStops(dark: Boolean, style: UiStyle = UiStyle.FLAT): List<Color> {
    return if (style == UiStyle.NEUMORPHIC) {
        val custom = UiPaletteState.pageBg
        if (custom != null) {
            listOf(custom, lerp(custom, Color.Black, if (dark) 0.06f else 0.035f))
        } else {
            if (dark) listOf(NeuDarkMistTop, NeuDarkMistBottom)
            else listOf(NeuLightMistTop, NeuLightMistBottom)
        }
    } else {
        listOf(AppColors.pageBg(dark, UiStyle.FLAT), AppColors.surfaceSubtle(dark, UiStyle.FLAT))
    }
}

@Composable
internal fun BackgroundBase(dark: Boolean, modifier: Modifier = Modifier) {
    val style = LocalUiStyle.current
    Box(
        modifier
            .fillMaxSize()
            .background(backgroundGradient(dark, style)),
    )
}

internal fun mediaDisplayRect(
    boxW: Float,
    boxH: Float,
    img: IntSize,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
): IntRect? {
    if (img.width <= 0 || img.height <= 0 || boxW <= 0f || boxH <= 0f) return null
    val s = scale.coerceIn(0.1f, 4f)
    val cover = max(boxW / img.width, boxH / img.height)
    val w = (img.width * cover * s).roundToInt().coerceAtLeast(1)
    val h = (img.height * cover * s).roundToInt().coerceAtLeast(1)
    val dx = ((boxW - w) / 2f + offsetX.coerceIn(-1f, 1f) * abs(boxW - w) / 2f).roundToInt()
    val dy = ((boxH - h) / 2f + offsetY.coerceIn(-1f, 1f) * abs(boxH - h) / 2f).roundToInt()
    return IntRect(dx, dy, dx + w, dy + h)
}

internal class MediaPlacement(
    val width: Int,
    val height: Int,
    val left: Int,
    val top: Int,
    val panHalfX: Float,
    val panHalfY: Float,
)

internal fun mediaPlacement(
    boxW: Float,
    boxH: Float,
    img: IntSize,
    scale: Float,
    rotation: Int,
): MediaPlacement? {
    if (img.width <= 0 || img.height <= 0 || boxW <= 0f || boxH <= 0f) return null
    val odd = (((rotation % 4) + 4) % 4) % 2 != 0
    val rect = (
        if (odd) mediaDisplayRect(boxH, boxW, img, scale, 0f, 0f)
        else mediaDisplayRect(boxW, boxH, img, scale, 0f, 0f)
        ) ?: return null
    val visualW = if (odd) rect.height.toFloat() else rect.width.toFloat()
    val visualH = if (odd) rect.width.toFloat() else rect.height.toFloat()
    return MediaPlacement(
        width = rect.width,
        height = rect.height,
        left = ((boxW - rect.width) / 2f).roundToInt(),
        top = ((boxH - rect.height) / 2f).roundToInt(),
        panHalfX = abs(boxW - visualW) / 2f,
        panHalfY = abs(boxH - visualH) / 2f,
    )
}

internal fun panShiftHalves(
    boxW: Float,
    boxH: Float,
    img: IntSize,
    scale: Float,
    rotation: Int = 0,
): Pair<Float, Float> {
    val placement = mediaPlacement(boxW, boxH, img, scale, rotation) ?: return 0f to 0f
    return placement.panHalfX to placement.panHalfY
}

@Composable
internal fun BackgroundImage(
    path: String,
    offsetX: Float,
    offsetY: Float,
    scale: Float,
    blurDp: Int,
    brightness: Float,
    opacity: Float,
    rotation: Int = 0,
    mirrorH: Boolean = false,
    mirrorV: Boolean = false,
    modifier: Modifier = Modifier,
    onIntrinsicSize: (IntSize) -> Unit = {},
) {
    var intrinsic by remember { mutableStateOf(IntSize.Zero) }
    var imageModifier = modifier
        .clipToBounds()
        .layout { measurable, constraints ->
            val placement = mediaPlacement(
                constraints.maxWidth.toFloat(),
                constraints.maxHeight.toFloat(),
                intrinsic,
                scale,
                rotation,
            )
            if (placement == null) {
                val placeable = measurable.measure(constraints)
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
            } else {
                val panX = offsetX.coerceIn(-1f, 1f) * placement.panHalfX
                val panY = offsetY.coerceIn(-1f, 1f) * placement.panHalfY
                val placeable = measurable.measure(Constraints.fixed(placement.width, placement.height))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(
                        (placement.left + panX).roundToInt(),
                        (placement.top + panY).roundToInt(),
                    )
                }
            }
        }
        .rotate(rotation * 90f)
        .graphicsLayer {
            scaleX = if (mirrorH) -1f else 1f
            scaleY = if (mirrorV) -1f else 1f
        }
    if (blurDp > 0) imageModifier = imageModifier.blur(blurDp.dp)
    AsyncImage(
        model = File(path),
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        alpha = opacity,
        colorFilter = if (brightness >= 0.999f) null else ColorFilter.colorMatrix(
            ColorMatrix().apply { setToScale(brightness, brightness, brightness, 1f) },
        ),
        onSuccess = { state ->
            val size = state.painter.intrinsicSize
            if (size.width > 0f && size.height > 0f) {
                val next = IntSize(size.width.roundToInt(), size.height.roundToInt())
                intrinsic = next
                onIntrinsicSize(next)
            }
        },
        modifier = imageModifier,
    )
}
