package com.joking.jstudio_app.ui.theme

import androidx.compose.ui.graphics.Color
import com.joking.jstudio_app.util.ColorMath
import com.joking.jstudio_app.util.Oklch
import kotlin.math.roundToInt

internal fun colorFromArgb(argb: Int): Color = Color(argb.toLong() and 0xFFFFFFFFL)

internal fun Color.toArgbInt(): Int {
    fun channel(v: Float): Int = (v * 255f).roundToInt().coerceIn(0, 255)
    return (channel(alpha) shl 24) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue)
}

class AccentPalette private constructor(
    seed: Oklch,
    val dark: Boolean,
    val isNeutralSeed: Boolean,
    private val pageBg: Color,
    private val surface: Color,
    private val preserveLightness: Boolean,
    secondarySeed: Oklch? = null,
    tertiarySeed: Oklch? = null,
) {

    private val hue = seed.h
    private val seedChroma = seed.c
    private val seedLightness = seed.l

    private val accentChroma: Double = when {
        isNeutralSeed -> seedChroma.coerceAtMost(0.02)
        preserveLightness -> seedChroma
        dark -> (seedChroma * ACCENT_CHROMA_BOOST)
            .coerceIn(ACCENT_C_MIN_DARK, hueChromaCeil(hue))
        else -> (seedChroma * LIGHT_ACCENT_CHROMA_BOOST)
            .coerceIn(ACCENT_C_MIN_LIGHT, hueChromaCeil(hue))
    }

    private val accentSoftChroma: Double
        get() = if (dark) accentChroma * 0.65 else
            (accentChroma * LIGHT_SOFT_CHROMA_SCALE).coerceAtMost(LIGHT_SOFT_CHROMA_MAX)

    private val accentContainerChroma: Double
        get() = if (dark) accentChroma * 0.62 else
            (accentChroma * LIGHT_CONTAINER_CHROMA_SCALE).coerceAtMost(LIGHT_CONTAINER_CHROMA_MAX)

    private val textChroma: Double
        get() = if (dark) (accentChroma * 0.13).coerceAtMost(0.030)
        else (accentChroma * 0.10).coerceAtMost(0.020)
    private val textSubChroma: Double
        get() = if (dark) (accentChroma * 0.09).coerceAtMost(0.020)
        else (accentChroma * 0.07).coerceAtMost(0.014)
    private val textMutedChroma: Double
        get() = if (dark) (accentChroma * 0.06).coerceAtMost(0.013)
        else (accentChroma * 0.045).coerceAtMost(0.009)

    private fun hueChromaCeil(h: Double): Double {
        val base = if (dark) ACCENT_C_MAX_DARK else ACCENT_C_MAX_LIGHT
        return if (h in 60.0..150.0) base * 0.9 else base
    }

    private val tintCeil: Double = when {
        isNeutralSeed -> (seedChroma * 1.5).coerceAtMost(0.012)
        else -> accentChroma.coerceAtMost(0.038)
    }

    private val secondarySource: Oklch? = secondarySeed?.takeIf { it.c >= 0.004 }
    private val tertiarySource: Oklch? = tertiarySeed?.takeIf { it.c >= 0.004 }

    private val secondaryHue: Double = secondarySource?.h ?: hue
    private val secondaryChroma: Double = when {
        secondarySource == null -> accentChroma * 0.42
        else -> (accentChroma * 0.55)
            .coerceAtMost(secondarySource.c * 1.5 + 0.02)
            .coerceAtMost(0.18)
    }

    private val tertiaryHue: Double = tertiarySource?.h ?: run {
        val plus = (hue + 60.0) % 360.0
        val minus = (hue + 300.0) % 360.0
        val candidates = listOf(plus, minus)
            .filterNot { it in 65.0..135.0 }
            .ifEmpty { listOf(plus, minus) }
        candidates.maxByOrNull { ColorMath.hueDistance(it, secondaryHue) } ?: plus
    }

    private val tertiaryChroma: Double = when {
        tertiarySource == null -> (accentChroma * 0.55).coerceAtMost(0.14)
        else -> (accentChroma * 0.60)
            .coerceAtMost(tertiarySource.c * 1.5 + 0.02)
            .coerceAtMost(0.16)
            .coerceAtLeast(accentChroma * 0.30)
    }

    val accent: Color
    val onAccent: Color
    val accentPressed: Color
    val accentSoft: Color
    val onAccentSoft: Color
    val accentContainer: Color
    val onAccentContainer: Color
    val secondary: Color
    val onSecondary: Color
    val secondaryContainer: Color
    val onSecondaryContainer: Color
    val tertiary: Color
    val onTertiary: Color
    val tertiaryContainer: Color
    val onTertiaryContainer: Color

    val inversePrimary: Color

    val inkOnContainer: Color
    val paperOnContainer: Color
    val secondaryInkOnContainer: Color
    val secondaryPaperOnContainer: Color
    val tertiaryInkOnContainer: Color
    val tertiaryPaperOnContainer: Color

    val text: Color
    val textSub: Color
    val textMuted: Color

    init {
        val (accentArgb, accentLightness) = buildAccent()
        accent = colorFromArgb(accentArgb)
        onAccent = colorFromArgb(foregroundFor(accentArgb, accentChroma, hue))
        val pressedArgb = ColorMath.toArgb(
            Oklch((accentLightness - 0.07).coerceAtLeast(0.05), accentChroma, hue),
        )
        accentPressed =
            if (ColorMath.contrast(pressedArgb, pageBg.toArgbInt()) >= 2.0) colorFromArgb(pressedArgb) else accent

        val (soft, onSoft) = fillPair(if (dark) SOFT_L_DARK else SOFT_L_LIGHT, accentSoftChroma)
        accentSoft = soft
        onAccentSoft = onSoft
        val (container, onContainer) = fillPair(
            if (dark) CONTAINER_L_DARK else CONTAINER_L_LIGHT,
            accentContainerChroma,
        )
        accentContainer = container
        onAccentContainer = onContainer

        val (secondaryFill, onSecondaryFill) = fillPair(
            if (dark) ACCENT_L_DARK else ACCENT_L_LIGHT,
            secondaryChroma,
            secondaryHue,
        )
        secondary = secondaryFill
        onSecondary = onSecondaryFill
        val secondaryContainerChroma = if (dark) secondaryChroma * 0.70 else
            (secondaryChroma * LIGHT_SECONDARY_CONTAINER_SCALE).coerceAtMost(LIGHT_SECONDARY_CONTAINER_MAX)
        val (secondaryContainerFill, onSecondaryContainerFill) = fillPair(
            if (dark) CONTAINER_L_DARK else CONTAINER_L_LIGHT,
            secondaryContainerChroma,
            secondaryHue,
        )
        secondaryContainer = secondaryContainerFill
        onSecondaryContainer = onSecondaryContainerFill

        val (tertiaryArgb, _) = readableAccent(
            baseLightness = if (dark) ACCENT_L_DARK + 0.02 else ACCENT_L_LIGHT + 0.02,
            chroma = tertiaryChroma,
            forHue = tertiaryHue,
            textSafe = true,
        )
        tertiary = colorFromArgb(tertiaryArgb)
        onTertiary = colorFromArgb(foregroundFor(tertiaryArgb, tertiaryChroma, tertiaryHue))
        val tertiaryContainerChroma = if (dark) tertiaryChroma * 0.45 else
            (tertiaryChroma * LIGHT_TERTIARY_CONTAINER_SCALE).coerceAtMost(LIGHT_TERTIARY_CONTAINER_MAX)
        val tertiaryContainerArgb = ColorMath.toArgb(
            Oklch(
                if (dark) CONTAINER_L_DARK else CONTAINER_L_LIGHT,
                tertiaryContainerChroma,
                tertiaryHue,
            ),
        )
        tertiaryContainer = colorFromArgb(tertiaryContainerArgb)
        onTertiaryContainer =
            colorFromArgb(foregroundFor(tertiaryContainerArgb, tertiaryContainerChroma, tertiaryHue))

        inversePrimary = colorFromArgb(
            ColorMath.toArgb(Oklch(if (dark) ACCENT_L_LIGHT else ACCENT_L_DARK, accentChroma, hue)),
        )
        inkOnContainer = containerInk(hue, accentChroma)
        paperOnContainer = containerPaper(hue, accentChroma)
        secondaryInkOnContainer = containerInk(secondaryHue, secondaryChroma)
        secondaryPaperOnContainer = containerPaper(secondaryHue, secondaryChroma)
        tertiaryInkOnContainer = containerInk(tertiaryHue, tertiaryChroma)
        tertiaryPaperOnContainer = containerPaper(tertiaryHue, tertiaryChroma)

        text = textTone(
            if (dark) TEXT_L_DARK else TEXT_L_LIGHT,
            textChroma,
            7.2,
        )
        textSub = textTone(
            if (dark) TEXT_SUB_L_DARK else TEXT_SUB_L_LIGHT,
            textSubChroma,
            5.6,
        )
        textMuted = textTone(
            if (dark) TEXT_MUTE_L_DARK else TEXT_MUTE_L_LIGHT,
            textMutedChroma,
            4.8,
        )
    }

    private val tintCache = HashMap<Long, Color>()

    fun tinted(base: Color, chroma: Double): Color {
        val scaled = if (dark || isNeutralSeed) chroma else chroma * LIGHT_TINT_SCALE
        val target = scaled.coerceAtMost(tintCeil)
        if (target < 0.0015) return base
        val argb = base.toArgbInt()
        val key = (argb.toLong() shl 16) or (target * 1000).toLong()
        tintCache[key]?.let { return it }
        var lightness = ColorMath.toOklch(argb).l
        var step = 0
        while (!ColorMath.isInGamut(Oklch(lightness, target, hue)) && step < 6) {
            lightness = (lightness - 0.005).coerceAtLeast(0.0)
            step++
        }
        val tinted = colorFromArgb(ColorMath.toArgb(Oklch(lightness, target, hue))).copy(alpha = base.alpha)
        if (tintCache.size > 64) tintCache.clear()
        tintCache[key] = tinted
        return tinted
    }

    private fun accentLightnessTarget(): Double {
        val base = if (dark) ACCENT_L_DARK else ACCENT_L_LIGHT
        val lean = ((seedLightness - 0.5) * 0.12).coerceIn(-0.04, 0.04)
        return (base + lean).coerceIn(0.2, 0.9)
    }

    private fun buildAccent(): Pair<Int, Double> {
        if (preserveLightness) {
            return ColorMath.toArgb(Oklch(seedLightness, accentChroma, hue)) to seedLightness
        }
        val softFillChroma = if (dark) accentChroma * 0.55 else accentSoftChroma
        val softFill = ColorMath.toArgb(
            Oklch(if (dark) SOFT_L_DARK else SOFT_L_LIGHT, softFillChroma, hue),
        )
        val page = pageBg.toArgbInt()
        val card = surface.toArgbInt()
        var lightness = accentLightnessTarget()
        var fill = ColorMath.toArgb(Oklch(lightness, accentChroma, hue))
        repeat(32) {
            val on = foregroundFor(fill, accentChroma, hue)
            val fillReadable = ColorMath.contrast(on, fill) >= MIN_TEXT_CONTRAST
            val asTextReadable =
                ColorMath.contrast(fill, page) >= MIN_TEXT_CONTRAST &&
                    ColorMath.contrast(fill, card) >= MIN_TEXT_CONTRAST &&
                    ColorMath.contrast(fill, softFill) >= MIN_TEXT_CONTRAST
            if (fillReadable && asTextReadable) return fill to lightness
            val next = if (dark) {
                (lightness + 0.01).coerceAtMost(0.96)
            } else {
                (lightness - 0.01).coerceAtLeast(0.16)
            }
            if (next == lightness) return fill to lightness
            lightness = next
            fill = ColorMath.toArgb(Oklch(lightness, accentChroma, hue))
        }
        return fill to lightness
    }

    private fun readableAccent(
        baseLightness: Double,
        chroma: Double,
        forHue: Double,
        textSafe: Boolean,
    ): Pair<Int, Double> {
        val page = pageBg.toArgbInt()
        val card = surface.toArgbInt()
        var lightness = baseLightness
        var fill = ColorMath.toArgb(Oklch(lightness, chroma, forHue))
        repeat(24) {
            val on = foregroundFor(fill, chroma, forHue)
            val readable = ColorMath.contrast(on, fill) >= MIN_TEXT_CONTRAST &&
                (!textSafe || (
                    ColorMath.contrast(fill, page) >= MIN_TEXT_CONTRAST &&
                        ColorMath.contrast(fill, card) >= MIN_TEXT_CONTRAST
                    ))
            if (readable) return fill to lightness
            val next = if (dark) {
                (lightness + 0.01).coerceAtMost(0.96)
            } else {
                (lightness - 0.01).coerceAtLeast(0.16)
            }
            if (next == lightness) return fill to lightness
            lightness = next
            fill = ColorMath.toArgb(Oklch(lightness, chroma, forHue))
        }
        return fill to lightness
    }

    private fun fillPair(lightness: Double, chroma: Double, forHue: Double = hue): Pair<Color, Color> {
        val argb = ColorMath.toArgb(Oklch(lightness, chroma, forHue))
        return colorFromArgb(argb) to colorFromArgb(foregroundFor(argb, chroma, forHue))
    }

    private fun containerInk(forHue: Double, chroma: Double): Color =
        colorFromArgb(
            ColorMath.toArgb(Oklch(CONTAINER_INK_L, (chroma * 0.55).coerceAtMost(0.08), forHue)),
        )

    private fun containerPaper(forHue: Double, chroma: Double): Color =
        colorFromArgb(
            ColorMath.toArgb(Oklch(CONTAINER_PAPER_L, (chroma * 0.35).coerceAtMost(0.06), forHue)),
        )

    private fun foregroundFor(fillArgb: Int, chroma: Double, forHue: Double): Int {
        val ink = ColorMath.toArgb(
            Oklch(if (dark) INK_L_DARK else INK_L_LIGHT, (chroma * 0.30).coerceAtMost(0.045), forHue),
        )
        val paper = ColorMath.toArgb(Oklch(PAPER_L, (chroma * 0.12).coerceAtMost(0.015), forHue))
        val preferPaper = ColorMath.contrast(paper, fillArgb) >= ColorMath.contrast(ink, fillArgb)
        val chosen = if (preferPaper) paper else ink
        if (ColorMath.contrast(chosen, fillArgb) >= MIN_TEXT_CONTRAST) return chosen
        return ColorMath.toArgb(
            ColorMath.ensureContrast(ColorMath.toOklch(chosen), fillArgb, MIN_TEXT_CONTRAST, preferPaper),
        )
    }

    private fun textTone(lightness: Double, chroma: Double, target: Double): Color {
        val bgPage = pageBg.toArgbInt()
        val bgSurface = surface.toArgbInt()
        var o = Oklch(lightness, chroma, hue)
        repeat(30) {
            val worst = minOf(ColorMath.contrast(o, bgPage), ColorMath.contrast(o, bgSurface))
            if (worst >= target) return colorFromArgb(ColorMath.toArgb(o))
            val next = if (dark) (o.l + 0.02).coerceAtMost(1.0) else (o.l - 0.02).coerceAtLeast(0.0)
            if (next == o.l) return colorFromArgb(ColorMath.toArgb(o))
            o = o.copy(l = next)
        }
        return colorFromArgb(ColorMath.toArgb(o))
    }

    companion object {
        private const val MIN_TEXT_CONTRAST = 4.5

        private const val ACCENT_C_MIN_LIGHT = 0.115
        private const val ACCENT_C_MIN_DARK = 0.15
        private const val ACCENT_C_MAX_LIGHT = 0.205
        private const val ACCENT_C_MAX_DARK = 0.22
        private const val ACCENT_CHROMA_BOOST = 1.8
        private const val LIGHT_ACCENT_CHROMA_BOOST = 1.28

        private const val LIGHT_SOFT_CHROMA_SCALE = 0.28
        private const val LIGHT_SOFT_CHROMA_MAX = 0.055
        private const val LIGHT_CONTAINER_CHROMA_SCALE = 0.32
        private const val LIGHT_CONTAINER_CHROMA_MAX = 0.062
        private const val LIGHT_SECONDARY_CONTAINER_SCALE = 0.55
        private const val LIGHT_SECONDARY_CONTAINER_MAX = 0.050
        private const val LIGHT_TERTIARY_CONTAINER_SCALE = 0.38
        private const val LIGHT_TERTIARY_CONTAINER_MAX = 0.045
        private const val LIGHT_TINT_SCALE = 0.72

        private const val ACCENT_L_LIGHT = 0.52
        private const val ACCENT_L_DARK = 0.74
        private const val CONTAINER_L_LIGHT = 0.90
        private const val CONTAINER_L_DARK = 0.32
        private const val SOFT_L_LIGHT = 0.93
        private const val SOFT_L_DARK = 0.26
        private const val TEXT_L_LIGHT = 0.26
        private const val TEXT_L_DARK = 0.91
        private const val CONTAINER_INK_L = 0.28
        private const val CONTAINER_PAPER_L = 0.92
        private const val TEXT_SUB_L_LIGHT = 0.45
        private const val TEXT_SUB_L_DARK = 0.76
        private const val TEXT_MUTE_L_LIGHT = 0.55
        private const val TEXT_MUTE_L_DARK = 0.65
        private const val INK_L_LIGHT = 0.16
        private const val INK_L_DARK = 0.19
        private const val PAPER_L = 0.985

        fun fromSeed(
            seedArgb: Int,
            dark: Boolean,
            neutral: Boolean,
            pageBg: Color,
            surface: Color,
            secondaryArgb: Int? = null,
            tertiaryArgb: Int? = null,
        ) = AccentPalette(
            ColorMath.toOklch(seedArgb),
            dark,
            neutral,
            pageBg,
            surface,
            preserveLightness = false,
            secondarySeed = secondaryArgb?.let { ColorMath.toOklch(it) },
            tertiarySeed = tertiaryArgb?.let { ColorMath.toOklch(it) },
        )

        fun fromAccent(
            accentArgb: Int,
            dark: Boolean,
            pageBg: Color,
            surface: Color,
            secondaryArgb: Int? = null,
            tertiaryArgb: Int? = null,
        ) = AccentPalette(
            ColorMath.toOklch(accentArgb),
            dark,
            false,
            pageBg,
            surface,
            preserveLightness = true,
            secondarySeed = secondaryArgb?.let { ColorMath.toOklch(it) },
            tertiarySeed = tertiaryArgb?.let { ColorMath.toOklch(it) },
        )
    }
}
