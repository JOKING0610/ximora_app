package com.joking.jstudio_app.util

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal data class Oklch(val l: Double, val c: Double, val h: Double)

internal object ColorMath {

    private fun toLinear(channel: Double): Double =
        if (channel <= 0.04045) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

    private fun toSrgb(channel: Double): Double =
        if (channel <= 0.0031308) channel * 12.92 else 1.055 * channel.pow(1.0 / 2.4) - 0.055

    fun toOklch(argb: Int): Oklch {
        val r = toLinear(channel(argb, 16))
        val g = toLinear(channel(argb, 8))
        val b = toLinear(channel(argb, 0))
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514456434 * b)
        val m = cbrt(0.2119034982 * r + 0.6807188166 * g + 0.1071557005 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6300109124 * b)
        val labL = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
        val labA = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        val labB = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
        val chroma = sqrt(labA * labA + labB * labB)
        val hue = Math.toDegrees(atan2(labB, labA)).let { if (it < 0) it + 360.0 else it }
        return Oklch(labL, chroma, if (chroma < 1e-6) 0.0 else hue)
    }

    private fun toLinearRgb(o: Oklch): DoubleArray {
        val hueRad = Math.toRadians(o.h)
        val a = o.c * cos(hueRad)
        val b = o.c * sin(hueRad)
        val l = (o.l + 0.3963377794 * a + 0.2158037573 * b).let { it * it * it }
        val m = (o.l - 0.1055613458 * a - 0.0638541728 * b).let { it * it * it }
        val s = (o.l - 0.0894841775 * a - 1.2914855480 * b).let { it * it * it }
        return doubleArrayOf(
            4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.7076805059 * s,
        )
    }

    fun isInGamut(o: Oklch): Boolean {
        val rgb = toLinearRgb(o)
        return rgb.all { it > -0.0005 && it < 1.0005 }
    }

    fun fit(o: Oklch): Oklch {
        val clamped = o.copy(l = o.l.coerceIn(0.0, 1.0), c = o.c.coerceAtLeast(0.0))
        if (isInGamut(clamped)) return clamped
        var low = 0.0
        var high = clamped.c
        repeat(14) {
            val mid = (low + high) / 2.0
            if (isInGamut(clamped.copy(c = mid))) low = mid else high = mid
        }
        return clamped.copy(c = low)
    }

    fun toArgb(o: Oklch): Int {
        val fitted = fit(o)
        val rgb = toLinearRgb(fitted)
        fun channel(v: Double): Int = (toSrgb(v.coerceIn(0.0, 1.0)) * 255.0).roundToInt().coerceIn(0, 255)
        return argb(255, channel(rgb[0]), channel(rgb[1]), channel(rgb[2]))
    }

    fun luminance(argb: Int): Double {
        val r = toLinear(channel(argb, 16))
        val g = toLinear(channel(argb, 8))
        val b = toLinear(channel(argb, 0))
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrast(fg: Int, bg: Int): Double {
        val a = luminance(fg)
        val b = luminance(bg)
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }

    fun contrast(o: Oklch, bgArgb: Int): Double = contrast(toArgb(o), bgArgb)

    fun ensureContrast(o: Oklch, bgArgb: Int, target: Double, towardLight: Boolean): Oklch {
        var current = fit(o)
        if (contrast(current, bgArgb) >= target) return current
        val step = if (towardLight) 0.02 else -0.02
        repeat(50) {
            val next = fit(current.copy(l = (current.l + step).coerceIn(0.0, 1.0)))
            if (contrast(next, bgArgb) >= target) return next
            if (next.l == current.l) return next
            current = next
        }
        return current
    }

    fun hueDistance(a: Double, b: Double): Double {
        val raw = abs(a - b) % 360.0
        return min(raw, 360.0 - raw)
    }

    private fun channel(argb: Int, shift: Int): Double = ((argb shr shift) and 0xFF) / 255.0

    private fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    private fun cbrt(v: Double): Double = Math.cbrt(v)
}
