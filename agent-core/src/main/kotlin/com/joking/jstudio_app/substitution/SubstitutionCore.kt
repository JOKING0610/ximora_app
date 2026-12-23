package com.joking.jstudio_app.core.substitution

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class DotState { LIT, EMPTY, UNKNOWN }

enum class TimerSide { SELF, ENEMY }

data class DotSample(
    val meanR: Float,
    val meanG: Float,
    val meanB: Float,
    val meanHue: Float,
    val meanSaturation: Float,
    val meanValue: Float,
    val colorVariance: Float,
) {
    companion object {
        val EMPTY = DotSample(0f, 0f, 0f, 0f, 0f, 0f, Float.MAX_VALUE)

        fun of(argb: IntArray): DotSample {
            if (argb.isEmpty()) return EMPTY
            var r = 0f; var g = 0f; var b = 0f
            var hue = 0f; var sat = 0f; var value = 0f
            var sq = 0.0
            for (c in argb) {
                val cr = ((c ushr 16) and 0xFF) / 255f
                val cg = ((c ushr 8) and 0xFF) / 255f
                val cb = (c and 0xFF) / 255f
                r += cr; g += cg; b += cb
                val hsv = rgbToHsv(cr, cg, cb)
                hue += hsv[0]; sat += hsv[1]; value += hsv[2]
                sq += cr * cr + cg * cg + cb * cb
            }
            val n = argb.size.toFloat()
            r /= n; g /= n; b /= n; hue /= n; sat /= n; value /= n
            val variance = (sq / argb.size - (r * r + g * g + b * b)).toFloat().coerceAtLeast(0f)
            return DotSample(r, g, b, hue, sat, value, variance)
        }

        fun rgbToHsv(r: Float, g: Float, b: Float): FloatArray {
            val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
            val d = mx - mn
            val h = when {
                d <= 0f -> 0f
                mx == r -> 60f * (((g - b) / d) % 6f).let { if (it < 0) it + 6f else it }
                mx == g -> 60f * ((b - r) / d + 2f)
                else -> 60f * ((r - g) / d + 4f)
            }
            return floatArrayOf(h, if (mx <= 0f) 0f else d / mx, mx)
        }
    }
}

data class RgbBox(
    val minR: Int, val minG: Int, val minB: Int,
    val maxR: Int, val maxG: Int, val maxB: Int,
) {
    fun contains(argb: Int): Boolean {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return r in minR..maxR && g in minG..maxG && b in minB..maxB
    }
}

data class DetectionTuning(
    val litCyanBox: RgbBox = RgbBox(0, 120, 170, 225, 255, 255),
    val litGoldBox: RgbBox = RgbBox(179, 19, 1, 255, 255, 206),
    val dimBox: RgbBox = RgbBox(0, 0, 0, 90, 100, 150),
    val litPixelMinRatio: Float = 0.12f,
    val dimPixelMinRatio: Float = 0.40f,
    val sampleGrid: Int = 7,
    val cellInnerFraction: Float = 0.6f,
    val confirmFrames: Int = 3,
    val maxUnknownRatio: Float = 0.5f,
    val invalidBaselineTimeoutMs: Long = 2000,
    val dedupeMs: Long = 800,
    val conflictWindowFraction: Float = 0.5f,
    val minStableBeforeDropMs: Long = 1200,
    val pendingVerifyMs: Long = 1500,
    val fastReboundCancelMs: Long = 600,
)

class DotClassifier(private val tuning: DetectionTuning = DetectionTuning()) {
    data class Result(val state: DotState, val confidence: Float, val litRatio: Float, val dimRatio: Float)

    fun classify(argb: IntArray, side: TimerSide): Result {
        if (argb.isEmpty()) return Result(DotState.UNKNOWN, 0f, 0f, 0f)
        var lit = 0
        var dim = 0
        for (px in argb) {
            if (tuning.litCyanBox.contains(px) || tuning.litGoldBox.contains(px)) lit++
            else if (tuning.dimBox.contains(px)) dim++
        }
        val n = argb.size.toFloat()
        val litRatio = lit / n
        val dimRatio = dim / n
        return when {
            litRatio >= tuning.litPixelMinRatio -> Result(DotState.LIT, litRatio.coerceIn(0.05f, 1f), litRatio, dimRatio)
            dimRatio >= tuning.dimPixelMinRatio -> Result(DotState.EMPTY, dimRatio.coerceIn(0.05f, 1f), litRatio, dimRatio)
            else -> Result(DotState.UNKNOWN, 0f, litRatio, dimRatio)
        }
    }
}

data class NormalizedRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    init {
        require(left in 0f..1f && top in 0f..1f && right in 0f..1f && bottom in 0f..1f) {
            "归一化坐标必须在 0..1：$this"
        }
        require(right > left && bottom > top) { "矩形必须非空：$this" }
    }

    fun toPixel(contentLeft: Int, contentTop: Int, contentWidth: Int, contentHeight: Int): IntArray =
        intArrayOf(
            (contentLeft + left * contentWidth).toInt(),
            (contentTop + top * contentHeight).toInt(),
            (contentLeft + right * contentWidth).toInt(),
            (contentTop + bottom * contentHeight).toInt(),
        )

    companion object {
        fun of(l: Float, t: Float, r: Float, b: Float) =
            NormalizedRect(l.coerceIn(0f, 1f), t.coerceIn(0f, 1f), r.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
    }
}

data class TimerLayout(
    val contentRect: NormalizedRect = NormalizedRect(0f, 0f, 1f, 1f),
    val selfDots: NormalizedRect = NormalizedRect(0.03f, 0.13f, 0.22f, 0.20f),
    val enemyDots: NormalizedRect = NormalizedRect(0.78f, 0.13f, 0.97f, 0.20f),
    val dotsPerSide: Int = 4,
) {
    init { require(dotsPerSide in 1..8) { "dotsPerSide 必须在 1..8" } }

    fun dotCells(side: TimerSide, frameW: Int, frameH: Int): List<IntArray> {
        val c = contentRect.toPixel(0, 0, frameW, frameH)
        val rect = (if (side == TimerSide.SELF) selfDots else enemyDots)
            .toPixel(c[0], c[1], c[2] - c[0], c[3] - c[1])
        val w = (rect[2] - rect[0]).coerceAtLeast(1)
        return List(dotsPerSide) { i ->
            intArrayOf(
                rect[0] + w * i / dotsPerSide,
                rect[1],
                rect[0] + w * (i + 1) / dotsPerSide,
                rect[3],
            )
        }
    }
}

data class TimerConfig(
    val enabled: Boolean = true,
    val autoStartOnAppOpen: Boolean = true,
    val gamePackage: String = "",
    val showSelfTimer: Boolean = true,
    val cooldownMs: Long = 15_000,
    val frameIntervalMs: Long = 80,
    val layout: TimerLayout = TimerLayout(),
    val tuning: DetectionTuning = DetectionTuning(),
    val calibrated: Boolean = false,
    val swapSides: Boolean = false,
    val overlayX: Int? = null,
    val overlayY: Int? = null,
)

data class SideTimer(
    val side: TimerSide,
    val active: Boolean = false,
    val endAtMs: Long = 0,
    val suspected: Boolean = true,
    val conflict: Boolean = false,
    val eventAtMs: Long = 0,
    val pending: Boolean = false,
) {
    fun remaining(nowMs: Long) = max(0L, endAtMs - nowMs)
}
