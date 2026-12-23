package com.joking.jstudio_app.util

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object ColorExtractor {

    data class Seed(
        val argb: Int,
        val neutral: Boolean,
        val secondaryArgb: Int? = null,
        val tertiaryArgb: Int? = null,
    )

    data class RenderAdjust(
        val brightness: Float = 1f,
        val dim: Float = 0f,
        val opacity: Float = 1f,
        val pageBg: Int = Color.rgb(240, 243, 248),
    )

    private const val SAMPLE_SIZE = 64
    private const val MIN_LIGHTNESS = 0.16
    private const val MAX_LIGHTNESS = 0.96
    private const val MIN_CHROMA = 0.014
    private const val RELAXED_MIN_CHROMA = 0.005
    private const val NEUTRAL_CHROMA = 0.020
    private const val MIN_CHROMATIC_RATIO = 0.045f
    private const val ROLE_MIN_HUE_DISTANCE = 45.0
    private const val ROLE_MIN_CHROMA = 0.030
    private const val SECONDARY_MIN_WEIGHT_RATIO = 0.10
    private const val TERTIARY_MIN_WEIGHT_RATIO = 0.05
    private const val HUE_BINS = 36

    fun extractSeed(bitmap: Bitmap, adjust: RenderAdjust = RenderAdjust()): Seed? {
        if (bitmap.width <= 0 || bitmap.height <= 0) return null
        val sampled = sampleBitmap(bitmap)
        val w = sampled.width
        val h = sampled.height
        val pixels = IntArray(w * h)
        sampled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (sampled !== bitmap) sampled.recycle()

        val vivid = HueStats()
        val faint = HueStats()
        var chromatic = 0
        var total = 0

        for (source in pixels) {
            val pixel = adjust.transform(source)
            total++
            val oklch = ColorMath.toOklch(pixel)
            if (oklch.l < MIN_LIGHTNESS || oklch.l > MAX_LIGHTNESS) continue
            if (oklch.c >= MIN_CHROMA) {
                chromatic++
                vivid.addByHue(oklch)
            }
            if (oklch.c >= RELAXED_MIN_CHROMA) faint.addByHue(oklch)
        }

        if (total == 0) return null
        val dominant = vivid.dominantBin()
        if (dominant.weight > 0.0) {
            val neutral =
                dominant.chroma < NEUTRAL_CHROMA || chromatic < (total * MIN_CHROMATIC_RATIO).toInt() + 1
            val chroma = if (neutral) dominant.chroma.coerceAtMost(0.016) else dominant.chroma
            val secondary = vivid.distinctGroup(
                excludeHues = listOf(dominant.hue),
                minWeightRatio = SECONDARY_MIN_WEIGHT_RATIO,
            )
            val tertiary = vivid.distinctGroup(
                excludeHues = listOfNotNull(dominant.hue, secondary?.hue),
                minWeightRatio = TERTIARY_MIN_WEIGHT_RATIO,
            )
            return Seed(
                argb = ColorMath.toArgb(Oklch(dominant.lightness, chroma, dominant.hue)),
                neutral = neutral,
                secondaryArgb = secondary?.toArgb(),
                tertiaryArgb = tertiary?.toArgb(),
            )
        }
        val cast = faint.dominantBin()
        if (cast.weight <= 0.0) return Seed(Color.rgb(128, 128, 128), neutral = true)
        return Seed(ColorMath.toArgb(Oklch(cast.lightness, cast.chroma.coerceAtMost(0.016), cast.hue)), neutral = true)
    }

    internal data class HueGroup(
        val hue: Double,
        val chroma: Double,
        val lightness: Double,
        val weight: Double,
    ) {
        fun toArgb(): Int = ColorMath.toArgb(Oklch(lightness, chroma, hue))
    }

    internal class HueStats {
        private val weights = DoubleArray(HUE_BINS)
        private val sinSums = DoubleArray(HUE_BINS)
        private val cosSums = DoubleArray(HUE_BINS)
        private val chromaSums = DoubleArray(HUE_BINS)
        private val lightSums = DoubleArray(HUE_BINS)

        fun addByHue(oklch: Oklch) {
            val hueDeg = oklch.h / 360.0 * HUE_BINS
            val lower = hueDeg.toInt() % HUE_BINS
            val upper = (lower + 1) % HUE_BINS
            val fraction = hueDeg - hueDeg.toInt()
            val weight = sqrt(oklch.c)
            add(lower, oklch, weight * (1 - fraction))
            add(upper, oklch, weight * fraction)
        }

        private fun add(bin: Int, oklch: Oklch, weight: Double) {
            if (weight <= 0.0) return
            val rad = Math.toRadians(oklch.h)
            weights[bin] += weight
            sinSums[bin] += weight * sin(rad)
            cosSums[bin] += weight * cos(rad)
            chromaSums[bin] += weight * oklch.c
            lightSums[bin] += weight * oklch.l
        }

        private fun smoothedWeight(bin: Int): Double {
            val left = (bin + HUE_BINS - 1) % HUE_BINS
            val right = (bin + 1) % HUE_BINS
            return weights[bin] + 0.5 * (weights[left] + weights[right])
        }

        fun dominantBin(): HueGroup {
            var best = 0
            for (i in 1 until HUE_BINS) {
                if (smoothedWeight(i) > smoothedWeight(best)) best = i
            }
            return groupAt(best)
        }

        fun distinctGroup(excludeHues: List<Double>, minWeightRatio: Double): HueGroup? {
            val baseline = dominantBin().weight
            if (baseline <= 0.0) return null
            val minWeight = baseline * minWeightRatio
            val groups = (0 until HUE_BINS)
                .filter { weights[it] > 0.0 }
                .map { groupAt(it) }
                .sortedByDescending { it.weight }
            for (group in groups) {
                if (group.weight < minWeight) break
                if (group.chroma < ROLE_MIN_CHROMA) continue
                val distinct = excludeHues.all {
                    ColorMath.hueDistance(it, group.hue) >= ROLE_MIN_HUE_DISTANCE
                }
                if (distinct) return group
            }
            return null
        }

        private fun groupAt(best: Int): HueGroup {
            if (weights[best] <= 0.0) return HueGroup(0.0, 0.0, 0.5, 0.0)
            val left = (best + HUE_BINS - 1) % HUE_BINS
            val right = (best + 1) % HUE_BINS
            var wSum = 0.0
            var sinSum = 0.0
            var cosSum = 0.0
            var chromaSum = 0.0
            var lightSum = 0.0
            for ((index, factor) in listOf(best to 1.0, left to 0.5, right to 0.5)) {
                val w = weights[index] * factor
                if (w <= 0.0) continue
                wSum += w
                sinSum += sinSums[index] * factor
                cosSum += cosSums[index] * factor
                chromaSum += chromaSums[index] * factor
                lightSum += lightSums[index] * factor
            }
            val hue = ((Math.toDegrees(atan2(sinSum, cosSum)) % 360.0) + 360.0) % 360.0
            return HueGroup(
                hue = hue,
                chroma = chromaSum / wSum,
                lightness = (lightSum / wSum).coerceIn(0.25, 0.85),
                weight = wSum,
            )
        }
    }

    private fun RenderAdjust.transform(pixel: Int): Int {
        val b = brightness.coerceIn(0f, 2f)
        val cover = (Color.alpha(pixel) / 255f) * opacity.coerceIn(0f, 1f)
        val keep = 1f - cover
        val shade = 1f - dim.coerceIn(0f, 1f)
        fun channel(v: Int, bg: Int): Int =
            ((v * b * cover + bg * keep) * shade).roundToInt().coerceIn(0, 255)
        return Color.rgb(
            channel(Color.red(pixel), Color.red(pageBg)),
            channel(Color.green(pixel), Color.green(pageBg)),
            channel(Color.blue(pixel), Color.blue(pageBg)),
        )
    }

    private fun sampleBitmap(bitmap: Bitmap): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= SAMPLE_SIZE) return bitmap
        val ratio = SAMPLE_SIZE.toFloat() / maxSide
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        if (w == bitmap.width && h == bitmap.height) return bitmap
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }
}
