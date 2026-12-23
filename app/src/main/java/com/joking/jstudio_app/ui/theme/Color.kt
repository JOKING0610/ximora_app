package com.joking.jstudio_app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlin.math.pow


internal fun relativeLuminance(c: Color): Double {
    fun linear(v: Float): Double {
        val d = v.toDouble()
        return if (d <= 0.04045) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * linear(c.red) + 0.7152 * linear(c.green) + 0.0722 * linear(c.blue)
}

internal fun contrastRatio(fg: Color, bg: Color): Double {
    val l1 = relativeLuminance(fg)
    val l2 = relativeLuminance(bg)
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}


val BrandBlue = Color(0xFF2563EB)
val BrandBluePressed = Color(0xFF1D4ED8)
val BrandBlueSoft = Color(0xFFEAF1FF)
val BrandBlueDark = Color(0xFF5B9CFF)
val BrandBlueDarkSoft = Color(0xFF1C2B4A)
val SkyBlue = Color(0xFF0EA5E9)

val LightPageBg = Color(0xFFF5F8FC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceSubtle = Color(0xFFF0F5FA)
val LightSurfaceSunken = Color(0xFFE7EEF6)
val LightHairline = Color(0xFFDCE5F0)
val LightHairlineStrong = Color(0xFFC5D3E5)
val LightText = Color(0xFF122033)
val LightTextSub = Color(0xFF52647A)
val LightTextMuted = Color(0xFF5F6F83)
val LightDanger = Color(0xFFCC333A)
val LightDangerSoft = Color(0xFFFDF0F0)

val DarkPageBg = Color(0xFF080F1C)
val DarkSurface = Color(0xFF1A2940)
val DarkSurfaceSubtle = Color(0xFF121E30)
val DarkSurfaceSunken = Color(0xFF040A12)
val DarkHairline = Color(0xFF2F4362)
val DarkHairlineStrong = Color(0xFF465F86)
val DarkText = Color(0xFFF2F6FD)
val DarkTextSub = Color(0xFFB7C6DB)
val DarkTextMuted = Color(0xFF8CA0BA)
val DarkDanger = Color(0xFFFF7B72)
val DarkDangerSoft = Color(0xFF431F25)

val NeuLightBg = Color(0xFFE7EDF4)
val NeuLightBgDeep = NeuLightBg
val NeuLightMistTop = NeuLightBg
val NeuLightMistBottom = NeuLightBg
val NeuLightSurface = Color(0xFFEEF3F9)
val NeuLightSubtle = Color(0xFFDFE7F1)
val NeuLightSunken = Color(0xFFD9E2EE)
val NeuLightHairline = Color(0xFFC6D1DF)
val NeuLightHairlineStrong = Color(0xFFAAB9CE)
val NeuLightText = Color(0xFF26303C)
val NeuLightTextSub = Color(0xFF4E5A6B)
val NeuLightTextMute = Color(0xFF556273)
val NeuLightAccent = Color(0xFF365EB3)
val NeuLightAccentPressed = Color(0xFF2C4E99)
val NeuLightAccentSoft = Color(0xFFD8E3F4)
val NeuLightBubble = Color(0xFF365EB3)
val NeuLightDanger = Color(0xFFA3414C)
val NeuLightDangerSoft = Color(0xFFF7DFE3)
val NeuLightSunDisc = Color(0xFFDCCBA4)
val NeuLightSunRing = Color(0xFFB9A880)

val NeuDarkBg = Color(0xFF1A2230)
val NeuDarkBgDeep = NeuDarkBg
val NeuDarkMistTop = NeuDarkBg
val NeuDarkMistBottom = NeuDarkBg
val NeuDarkSurface = Color(0xFF202A3A)
val NeuDarkSubtle = Color(0xFF151D29)
val NeuDarkSunken = Color(0xFF111822)
val NeuDarkHairline = Color(0xFF313C4E)
val NeuDarkHairlineStrong = Color(0xFF46536A)
val NeuDarkText = Color(0xFFEDF1F7)
val NeuDarkTextSub = Color(0xFFB2BECF)
val NeuDarkTextMute = Color(0xFF8D99AA)
val NeuDarkAccent = Color(0xFF8AA3D8)
val NeuDarkAccentPressed = Color(0xFF7690C6)
val NeuDarkAccentSoft = Color(0xFF2B3A52)
val NeuDarkBubble = Color(0xFF3F5A9E)
val NeuDarkDanger = Color(0xFFE08A90)
val NeuDarkDangerSoft = Color(0xFF3E2731)
val NeuDarkMoonDisc = Color(0xFFDCD5BE)
val NeuDarkMoonRing = Color(0xFF4A5364)
val NeuDarkStar = Color(0xFFC9D2E0)


internal fun neuBg(dark: Boolean) = if (dark) NeuDarkBg else NeuLightBg
internal fun neuSurface(dark: Boolean) = if (dark) NeuDarkSurface else NeuLightSurface
internal fun neuSubtle(dark: Boolean) = if (dark) NeuDarkSubtle else NeuLightSubtle
internal fun neuSunken(dark: Boolean) = if (dark) NeuDarkSunken else NeuLightSunken
internal fun neuHairline(dark: Boolean) = if (dark) NeuDarkHairline else NeuLightHairline
internal fun neuHairlineStrong(dark: Boolean) = if (dark) NeuDarkHairlineStrong else NeuLightHairlineStrong
internal fun neuText(dark: Boolean) = if (dark) NeuDarkText else NeuLightText
internal fun neuTextSub(dark: Boolean) = if (dark) NeuDarkTextSub else NeuLightTextSub
internal fun neuTextMute(dark: Boolean) = if (dark) NeuDarkTextMute else NeuLightTextMute
internal fun neuAccent(dark: Boolean) = if (dark) NeuDarkAccent else NeuLightAccent
internal fun neuAccentPressed(dark: Boolean) = if (dark) NeuDarkAccentPressed else NeuLightAccentPressed
internal fun neuAccentSoft(dark: Boolean) = if (dark) NeuDarkAccentSoft else NeuLightAccentSoft
internal fun neuBubble(dark: Boolean) = if (dark) NeuDarkBubble else NeuLightBubble
internal fun neuDanger(dark: Boolean) = if (dark) NeuDarkDanger else NeuLightDanger
internal fun neuDangerSoft(dark: Boolean) = if (dark) NeuDarkDangerSoft else NeuLightDangerSoft
private fun Color.shiftOklabLightness(delta: Float): Color {
    val lab = convert(ColorSpaces.Oklab)
    return Color(
        colorSpace = ColorSpaces.Oklab,
        red = (lab.red + delta).coerceIn(0f, 1f),
        green = lab.green,
        blue = lab.blue,
        alpha = alpha,
    ).convert(ColorSpaces.Srgb)
}

private fun neuBase(dark: Boolean) = if (dark) NeuDarkBg else NeuLightBg

internal fun neuHighlight(dark: Boolean) = if (dark) {
    neuBase(true).shiftOklabLightness(0.14f).copy(alpha = 0.16f)
} else {
    neuBase(false).shiftOklabLightness(0.12f).copy(alpha = 0.65f)
}

internal fun neuShadow(dark: Boolean) = if (dark) {
    neuBase(true).shiftOklabLightness(-0.16f).copy(alpha = 0.55f)
} else {
    neuBase(false).shiftOklabLightness(-0.14f).copy(alpha = 0.42f)
}

private class FontTints(val source: Color) {
    val sub: Color = source.copy(alpha = 0.78f)
    val muted: Color = source.copy(alpha = 0.55f)
}

@Volatile
private var fontTintsCache: FontTints? = null

private fun fontTints(source: Color): FontTints {
    fontTintsCache?.let { if (it.source == source) return it }
    return FontTints(source).also { fontTintsCache = it }
}

private fun tintSurface(base: Color, style: UiStyle, chroma: Double): Color {
    if (style == UiStyle.NEUMORPHIC) return base
    return AppColorState.surfacePalette?.tinted(base, chroma) ?: base
}

private fun darkenSurface(base: Color, amount: Float): Color =
    lerp(base, Color.Black, amount).copy(alpha = base.alpha)

object AppColors {
    fun pageBg(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        return UiPaletteState.pageBg ?: tintSurface(
            when (style) {
                UiStyle.NEUMORPHIC -> neuBg(dark)
                UiStyle.FLAT -> if (dark) DarkPageBg else LightPageBg
            },
            style, 0.024,
        )
    }

    fun surface(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        return UiPaletteState.surface ?: tintSurface(
            when (style) {
                UiStyle.NEUMORPHIC -> neuSurface(dark)
                UiStyle.FLAT -> if (dark) DarkSurface else LightSurface
            },
            style, 0.015,
        )
    }

    fun surfaceSubtle(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        UiPaletteState.surface?.let { return darkenSurface(it, if (dark) 0.10f else 0.055f) }
        return tintSurface(
            when (style) {
                UiStyle.NEUMORPHIC -> neuSubtle(dark)
                UiStyle.FLAT -> if (dark) DarkSurfaceSubtle else LightSurfaceSubtle
            },
            style, 0.019,
        )
    }

    fun surfaceSunken(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        UiPaletteState.surface?.let { return darkenSurface(it, if (dark) 0.20f else 0.085f) }
        return tintSurface(
            when (style) {
                UiStyle.NEUMORPHIC -> neuSunken(dark)
                UiStyle.FLAT -> if (dark) DarkSurfaceSunken else LightSurfaceSunken
            },
            style, 0.021,
        )
    }

    fun hairline(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        UiPaletteState.border?.let { return it.copy(alpha = it.alpha * 0.55f) }
        return tintSurface(
            when (style) {
                UiStyle.NEUMORPHIC -> neuHairline(dark)
                UiStyle.FLAT -> if (dark) DarkHairline else LightHairline
            },
            style, 0.028,
        )
    }

    fun hairlineStrong(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        return UiPaletteState.border ?: tintSurface(
            when (style) {
                UiStyle.NEUMORPHIC -> neuHairlineStrong(dark)
                UiStyle.FLAT -> if (dark) DarkHairlineStrong else LightHairlineStrong
            },
            style, 0.032,
        )
    }

    fun text(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        return FontColorState.custom ?: FontColorState.derived
            ?: when (style) {
                UiStyle.NEUMORPHIC -> neuText(dark)
                UiStyle.FLAT -> if (dark) DarkText else LightText
            }
    }

    fun activeTextSource(): FontColorSource = when {
        FontColorState.custom != null -> FontColorSource.MANUAL
        FontColorState.derived != null -> FontColorSource.DYNAMIC
        else -> FontColorSource.THEME
    }

    fun textSub(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        UiPaletteState.subText?.let { return it }
        val custom = FontColorState.custom
        return when {
            custom != null -> fontTints(custom).sub
            else -> FontColorState.derivedSub
                ?: when (style) {
                    UiStyle.NEUMORPHIC -> neuTextSub(dark)
                    UiStyle.FLAT -> if (dark) DarkTextSub else LightTextSub
                }
        }
    }

    fun muted(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        val custom = FontColorState.custom
        if (custom != null) return fontTints(custom).muted
        UiPaletteState.subText?.let { return it.copy(alpha = it.alpha * 0.72f) }
        return FontColorState.derivedMuted
            ?: when (style) {
                UiStyle.NEUMORPHIC -> neuTextMute(dark)
                UiStyle.FLAT -> if (dark) DarkTextMuted else LightTextMuted
            }
    }

    fun primary(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        AppColorState.customColor?.let { return it }
        if (style == UiStyle.NEUMORPHIC) return neuAccent(dark)
        return if (dark) BrandBlueDark else BrandBlue
    }

    fun primaryWith(dark: Boolean, style: UiStyle = UiStyle.FLAT, customColor: Color?): Color {
        if (customColor != null) return customColor
        AppColorState.customColor?.let { return it }
        if (style == UiStyle.NEUMORPHIC) return neuAccent(dark)
        return if (dark) BrandBlueDark else BrandBlue
    }

    fun primaryPressed(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        AppColorState.palette?.let { return it.accentPressed }
        AppColorState.customColor?.let { pressed -> return pressed.copy(alpha = 0.75f) }
        if (style == UiStyle.NEUMORPHIC) return neuAccentPressed(dark)
        return if (dark) Color(0xFF7FB4FF) else BrandBluePressed
    }

    fun onPrimaryFor(primaryColor: Color, dark: Boolean, style: UiStyle): Color {
        val lum = primaryColor.luminance()
        val ink = when (style) {
            UiStyle.NEUMORPHIC -> if (dark) Color(0xFF1B2230) else Color(0xFF1D2A46)
            UiStyle.FLAT -> if (dark) DarkPageBg else LightText
        }
        val light = when (style) {
            UiStyle.NEUMORPHIC -> if (dark) NeuDarkText else Color.White
            UiStyle.FLAT -> Color.White
        }
        fun ratio(fg: Color): Double {
            val l = fg.luminance()
            return (maxOf(l, lum) + 0.05) / (minOf(l, lum) + 0.05)
        }
        return if (ratio(light) >= ratio(ink)) light else ink
    }

    fun onPrimary(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        return onPrimaryFor(primary(dark, style), dark, style)
    }

    fun primarySoft(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        AppColorState.customColor?.let { custom ->
            if (style == UiStyle.FLAT) AppColorState.palette?.let { return it.accentSoft }
            return if (dark) custom.copy(alpha = 0.28f) else custom.copy(alpha = 0.14f)
        }
        if (style == UiStyle.NEUMORPHIC) return neuAccentSoft(dark)
        return if (dark) BrandBlueDarkSoft else BrandBlueSoft
    }

    fun userBubble(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        BubbleColorsState.user?.let { return it }
        AppColorState.customColor?.let { custom -> return custom }
        return when (style) {
            UiStyle.NEUMORPHIC -> neuBubble(dark)
            UiStyle.FLAT -> if (dark) Color(0xFF2A62E0) else BrandBlue
        }
    }

    fun danger(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        return when (style) {
            UiStyle.NEUMORPHIC -> neuDanger(dark)
            UiStyle.FLAT -> if (dark) DarkDanger else LightDanger
        }
    }

    fun dangerSoft(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        return when (style) {
            UiStyle.NEUMORPHIC -> neuDangerSoft(dark)
            UiStyle.FLAT -> if (dark) DarkDangerSoft else LightDangerSoft
        }
    }

    fun frost(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        return UiPaletteState.surface ?: tintSurface(
            when (style) {
                UiStyle.NEUMORPHIC -> neuSurface(dark)
                UiStyle.FLAT -> if (dark) DarkSurface else LightSurface
            },
            style, 0.013,
        )
    }

    fun frostSubtle(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        UiPaletteState.surface?.let { return darkenSurface(it, if (dark) 0.07f else 0.04f) }
        return tintSurface(
            when (style) {
                UiStyle.NEUMORPHIC -> neuSurface(dark)
                UiStyle.FLAT -> if (dark) DarkSurfaceSubtle else LightSurfaceSubtle
            },
            style, 0.014,
        )
    }

    fun topBarOverride(): Color? = UiPaletteState.topBar

    fun topBar(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        return UiPaletteState.topBar
            ?: if (style == UiStyle.NEUMORPHIC) neuSurface(dark) else surface(dark, UiStyle.FLAT)
    }

    fun inputBarOverride(): Color? = UiPaletteState.inputBar

    fun inputBar(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        UiPaletteState.inputBar?.let { return it }
        return when (style) {
            UiStyle.NEUMORPHIC ->
                if (UiPaletteState.surface != null) surfaceSunken(dark, style) else neuSunken(dark)
            UiStyle.FLAT -> {
                val base = if (dark) Color(0xFF233652) else LightSurface
                val palette = AppColorState.surfacePalette
                if (palette != null) palette.tinted(base, if (dark) 0.030 else 0.026) else base
            }
        }
    }

    fun secondarySoft(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        return AppColorState.palette?.secondaryContainer ?: surfaceSubtle(dark, style)
    }

    fun onSecondarySoft(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        return AppColorState.palette?.onSecondaryContainer ?: text(dark, style)
    }

    fun tertiarySoft(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        return AppColorState.palette?.tertiaryContainer ?: primarySoft(dark, style)
    }

    fun onTertiarySoft(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        return AppColorState.palette?.onTertiaryContainer ?: primary(dark, style)
    }

    fun assistantBubble(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        BubbleColorsState.assistant?.let { return it }
        UiPaletteState.surface?.let { return it }
        return tintSurface(
            when (style) {
                UiStyle.NEUMORPHIC -> neuSurface(dark)
                UiStyle.FLAT -> if (dark) DarkSurface else LightSurface
            },
            style, 0.013,
        )
    }

    fun errorBubble(dark: Boolean, style: UiStyle = UiStyle.FLAT): Color {
        BubbleColorsState.error?.let { return it.copy(alpha = 1f) }
        val color = when (style) {
            UiStyle.NEUMORPHIC -> neuDangerSoft(dark)
            UiStyle.FLAT -> if (dark) DarkDangerSoft else LightDangerSoft
        }
        return color.copy(alpha = 1f)
    }

    fun onBubble(bubbleBg: Color, dark: Boolean): Color = synchronized(onBubbleCache) {
        val key = bubbleBg to dark
        onBubbleCache.getOrPut(key) {
            if (onBubbleCache.size > 32) onBubbleCache.clear()
            val ink = if (dark) DarkPageBg else LightText
            if (contrastRatio(Color.White, bubbleBg) >= contrastRatio(ink, bubbleBg)) Color.White else ink
        }
    }
}

private val onBubbleCache = HashMap<Pair<Color, Boolean>, Color>()
