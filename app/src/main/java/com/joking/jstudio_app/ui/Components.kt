package com.joking.jstudio_app.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.joking.jstudio_app.R
import com.joking.jstudio_app.ui.theme.CORNER_MAX_DP
import com.joking.jstudio_app.ui.theme.NEUMORPHIC_CORNER_MAX_DP
import com.joking.jstudio_app.ui.theme.ShapeParams
import com.joking.jstudio_app.ui.theme.UiAnimMode
import com.joking.jstudio_app.ui.theme.UiStyle
import com.joking.jstudio_app.ui.theme.UiStyleState
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

private val RoundedShapeCache = ConcurrentHashMap<Dp, Shape>()

fun uiRadius(dp: Dp): Dp {
    val scale = ShapeParams.radiusScale
    if (scale == 1f) return dp
    val value = (dp.value * scale).coerceIn(0f, CORNER_MAX_DP)
    return (Math.round(value * 2f) / 2f).dp
}

fun uiShape(dp: Dp): Shape {
    if (UiStyleState.current == UiStyle.NEUMORPHIC) {
        val value = (dp.value * ShapeParams.neumorphicRadiusScale)
            .coerceIn(0f, NEUMORPHIC_CORNER_MAX_DP)
        val radius = (Math.round(value * 2f) / 2f).dp
        return RoundedShapeCache.getOrPut(radius) { RoundedCornerShape(radius) }
    }
    val radius = uiRadius(dp)
    return RoundedShapeCache.getOrPut(radius) { RoundedCornerShape(radius) }
}

fun uiBorderWidth(): Dp = ShapeParams.borderWidth.dp

val LocalShapeOf = staticCompositionLocalOf<(Dp) -> Shape> { ::uiShape }

val LocalHairlineOf = staticCompositionLocalOf<() -> Dp> { ::uiBorderWidth }


object AppAnim {
    var mode: UiAnimMode by mutableStateOf(UiAnimMode.FULL)

    private const val COLOR_MS = 180
    private const val STATE_MS = 220
    private const val ENTER_MS = 260
    private const val PRESS_MS = 140

    private val scale: Float
        get() = when (mode) {
            UiAnimMode.FULL -> 1f
            UiAnimMode.REDUCED -> 0.5f
            UiAnimMode.OFF -> 0f
        }

    val ColorMs: Int
        get() = (COLOR_MS * scale).roundToInt()

    val StateMs: Int
        get() = (STATE_MS * scale).roundToInt()

    val EnterMs: Int
        get() = (ENTER_MS * scale).roundToInt()

    val Easing = FastOutSlowInEasing

    val PressSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    fun <T> colorSpec(): FiniteAnimationSpec<T> = tween(ColorMs, easing = Easing)

    fun <T> stateSpec(): FiniteAnimationSpec<T> = tween(StateMs, easing = Easing)

    fun <T> enterSpec(): FiniteAnimationSpec<T> = tween(EnterMs, easing = Easing)

    fun <T> pressSpec(): FiniteAnimationSpec<T> = tween((PRESS_MS * scale).roundToInt(), easing = Easing)

    fun pressFloatSpec(): FiniteAnimationSpec<Float> =
        if (mode == UiAnimMode.OFF) tween(0) else PressSpring
}

@Composable
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = AppAnim.pressFloatSpec(),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

val CardEnter: EnterTransition
    get() = fadeIn(AppAnim.enterSpec())

@Composable
fun AvatarImage(
    path: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
) {
    if (!path.isNullOrBlank()) {
        AsyncImage(
            model = File(path),
            contentDescription = stringResource(R.string.avatar_model_desc),
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(shape),
        )
    } else {
        Image(
            painter = painterResource(R.drawable.ic_app_icon_new),
            contentDescription = stringResource(R.string.avatar_model_desc),
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(shape),
        )
    }
}

private val MIME_EXTENSIONS = mapOf(
    "image/jpeg" to "jpg", "image/jpg" to "jpg", "image/png" to "png",
    "image/webp" to "webp", "image/gif" to "gif", "image/heic" to "heic",
    "image/heif" to "heif", "image/bmp" to "bmp", "image/svg+xml" to "svg",
    "video/mp4" to "mp4", "video/quicktime" to "mov", "video/x-matroska" to "mkv",
    "video/webm" to "webm", "video/3gpp" to "3gp", "video/3gpp2" to "3g2",
    "video/x-msvideo" to "avi", "video/m4v" to "m4v",
)

fun copyImageToInternal(context: Context, uri: Uri, dirName: String): String? {
    return try {
        val dir = File(context.filesDir, dirName).apply { mkdirs() }
        val mime = context.contentResolver.getType(uri)
        val ext = MIME_EXTENSIONS[mime]
            ?: runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            }.getOrNull()
                ?.substringAfterLast('.', "")?.lowercase()
                ?.takeIf { it.isNotBlank() && it.length in 2..5 }
            ?: "png"
        val dest = File(dir, "img_${System.currentTimeMillis()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { out -> input.copyTo(out) }
        } ?: return null
        dest.absolutePath
    } catch (e: Exception) {
        null
    }
}
