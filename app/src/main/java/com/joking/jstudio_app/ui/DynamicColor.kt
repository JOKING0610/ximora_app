package com.joking.jstudio_app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.ui.theme.DarkPageBg
import com.joking.jstudio_app.ui.theme.LightPageBg
import com.joking.jstudio_app.ui.theme.toArgbInt
import com.joking.jstudio_app.util.ColorExtractor
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

private const val SAMPLE_MAX_SIDE = 128

private const val SEED_CACHE_MAX = 12

private val seedCache = ConcurrentHashMap<String, ColorExtractor.Seed>()

data class DynamicSeed(
    val argb: Int,
    val neutral: Boolean,
    val secondaryArgb: Int? = null,
    val tertiaryArgb: Int? = null,
)

private fun backgroundUsable(settings: AppSettings): Boolean =
    settings.backgroundEnabled && settings.backgroundPath.isNotBlank()

@Composable
fun rememberDynamicSeed(settings: AppSettings, dark: Boolean): DynamicSeed? {
    val context = LocalContext.current
    val usable = settings.dynamicColorEnabled && backgroundUsable(settings)
    val key = if (usable) seedCacheKey(settings, dark) else null
    var seed by remember { mutableStateOf<DynamicSeed?>(null) }
    LaunchedEffect(key) {
        seed = if (key == null) {
            null
        } else {
            val extracted = withContext(Dispatchers.Default) {
                extractSeed(context.applicationContext, settings, dark)
            }
            extracted?.let {
                DynamicSeed(it.argb, it.neutral, it.secondaryArgb, it.tertiaryArgb)
            } ?: seed
        }
    }
    return seed
}

private fun seedCacheKey(settings: AppSettings, dark: Boolean): String =
    settings.backgroundPath + '|' + settings.backgroundBrightness + '|' +
        settings.backgroundDim + '|' + settings.backgroundOpacity + '|' + dark

private fun extractSeed(context: Context, settings: AppSettings, dark: Boolean): ColorExtractor.Seed? {
    val key = seedCacheKey(settings, dark)
    seedCache[key]?.let { return it }
    val adjust = ColorExtractor.RenderAdjust(
        brightness = settings.backgroundBrightness,
        dim = settings.backgroundDim,
        opacity = settings.backgroundOpacity,
        pageBg = (if (dark) DarkPageBg else LightPageBg).toArgbInt(),
    )
    val seed = dominantSeedOfBackground(context, settings.backgroundPath, adjust) ?: return null
    if (seedCache.size >= SEED_CACHE_MAX) seedCache.clear()
    seedCache[key] = seed
    return seed
}

private fun dominantSeedOfBackground(
    context: Context,
    path: String,
    adjust: ColorExtractor.RenderAdjust,
): ColorExtractor.Seed? {
    val source = if (isVideoFile(path)) extractVideoThumbnail(context, path) else path
    if (source.isNullOrEmpty()) return null
    val bitmap = decodeDownsampled(source, SAMPLE_MAX_SIDE) ?: return null
    return try {
        ColorExtractor.extractSeed(bitmap, adjust)
    } finally {
        bitmap.recycle()
    }
}

private fun decodeDownsampled(path: String, maxSide: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    val longSide = max(bounds.outWidth, bounds.outHeight)
    if (longSide <= 0) return null
    var sample = 1
    while (longSide / (sample * 2) >= maxSide) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(path, options)
}
