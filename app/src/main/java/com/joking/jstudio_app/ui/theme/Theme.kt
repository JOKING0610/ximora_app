package com.joking.jstudio_app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joking.jstudio_app.ui.AppAnim
import com.joking.jstudio_app.ui.DynamicSeed
import com.joking.jstudio_app.ui.LocalHairlineOf
import com.joking.jstudio_app.ui.LocalShapeOf
import com.joking.jstudio_app.ui.resolveChatFontFamily
import com.joking.jstudio_app.ui.uiShape
import com.joking.jstudio_app.ui.withBodyLineHeight
import com.joking.jstudio_app.ui.withFontFamily
import com.joking.jstudio_app.ui.withFontScale

private val DarkColorScheme = darkColorScheme(
    primary = BrandBlueDark,
    onPrimary = Color(0xFF08152E),
    primaryContainer = BrandBlueDarkSoft,
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = Color(0xFF8AB4FF),
    onSecondary = Color(0xFF08152E),
    secondaryContainer = Color(0xFF203657),
    onSecondaryContainer = Color(0xFFD6E6FF),
    tertiary = Color(0xFF4CC9F0),
    background = DarkPageBg,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceSubtle,
    onSurfaceVariant = DarkTextSub,
    surfaceContainerLowest = Color(0xFF060C16),
    surfaceContainerLow = Color(0xFF0F1A2A),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = Color(0xFF233652),
    surfaceContainerHighest = Color(0xFF2C4162),
    outline = DarkHairlineStrong,
    outlineVariant = DarkHairline,
    error = DarkDanger,
    onError = Color(0xFF2B0B0D),
    errorContainer = DarkDangerSoft,
    onErrorContainer = Color(0xFFFFD9D6),
)

private val LightColorScheme = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = BrandBlueSoft,
    onPrimaryContainer = Color(0xFF16306B),
    secondary = Color(0xFF4C6FFF),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8EEFF),
    onSecondaryContainer = Color(0xFF243B75),
    tertiary = SkyBlue,
    background = LightPageBg,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceSubtle,
    onSurfaceVariant = LightTextSub,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FBFF),
    surfaceContainer = LightSurfaceSubtle,
    surfaceContainerHigh = Color(0xFFE8F0F8),
    surfaceContainerHighest = Color(0xFFDDE8F3),
    outline = LightHairlineStrong,
    outlineVariant = LightHairline,
    error = LightDanger,
    onError = Color.White,
    errorContainer = LightDangerSoft,
    onErrorContainer = Color(0xFF7F1D1D),
)


internal fun neumorphicScheme(dark: Boolean) = if (dark) {
    darkColorScheme(
        primary = NeuDarkAccent,
        onPrimary = Color(0xFF1B2230),
        primaryContainer = NeuDarkAccentSoft,
        onPrimaryContainer = NeuDarkAccent,
        secondary = Color(0xFFA7B4C8),
        onSecondary = Color(0xFF111823),
        secondaryContainer = Color(0xFF2B3646),
        onSecondaryContainer = Color(0xFFD5DEEA),
        tertiary = Color(0xFFD2C9AB),
        onTertiary = Color(0xFF1D1C14),
        tertiaryContainer = Color(0xFF35322A),
        onTertiaryContainer = Color(0xFFE8E1CB),
        background = NeuDarkBg,
        onBackground = NeuDarkText,
        surface = NeuDarkSurface,
        onSurface = NeuDarkText,
        surfaceVariant = NeuDarkSubtle,
        onSurfaceVariant = NeuDarkTextSub,
        surfaceContainerLowest = NeuDarkSunken,
        surfaceContainerLow = NeuDarkBg,
        surfaceContainer = NeuDarkSurface,
        surfaceContainerHigh = NeuDarkSurface,
        surfaceContainerHighest = NeuDarkSubtle,
        outline = NeuDarkHairlineStrong,
        outlineVariant = NeuDarkHairline,
        error = NeuDarkDanger,
        onError = Color(0xFF2B0B0E),
        errorContainer = NeuDarkDangerSoft,
        onErrorContainer = NeuDarkText,
    )
} else {
    lightColorScheme(
        primary = NeuLightAccent,
        onPrimary = Color.White,
        primaryContainer = NeuLightAccentSoft,
        onPrimaryContainer = Color(0xFF1D2A46),
        secondary = Color(0xFF56637A),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE6EBF3),
        onSecondaryContainer = Color(0xFF2E3A4C),
        tertiary = Color(0xFF75612A),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFF1EBDC),
        onTertiaryContainer = Color(0xFF4A3C18),
        background = NeuLightBg,
        onBackground = NeuLightText,
        surface = NeuLightSurface,
        onSurface = NeuLightText,
        surfaceVariant = NeuLightSubtle,
        onSurfaceVariant = NeuLightTextSub,
        surfaceContainerLowest = NeuLightSunken,
        surfaceContainerLow = NeuLightBg,
        surfaceContainer = NeuLightSurface,
        surfaceContainerHigh = NeuLightSurface,
        surfaceContainerHighest = NeuLightSubtle,
        outline = NeuLightHairlineStrong,
        outlineVariant = NeuLightHairline,
        error = NeuLightDanger,
        onError = Color.White,
        errorContainer = NeuLightDangerSoft,
        onErrorContainer = Color(0xFF5C1119),
    )
}

private fun neumorphicShapes(cornerRadius: Int): Shapes {
    val scale = cornerRadius / CORNER_BASE_DP * NEUMORPHIC_CORNER_SCALE
    return Shapes(
        extraSmall = RoundedCornerShape(4.dp * scale),
        small = RoundedCornerShape(8.dp * scale),
        medium = RoundedCornerShape(12.dp * scale),
        large = RoundedCornerShape(16.dp * scale),
        extraLarge = RoundedCornerShape(28.dp * scale),
    )
}


private fun appShapes(cornerRadius: Int): Shapes {
    val scale = cornerRadius / CORNER_BASE_DP
    return Shapes(
        extraSmall = RoundedCornerShape(4.dp * scale),
        small = RoundedCornerShape(8.dp * scale),
        medium = RoundedCornerShape(12.dp * scale),
        large = RoundedCornerShape(16.dp * scale),
        extraLarge = RoundedCornerShape(24.dp * scale),
    )
}

@Composable
fun JStudioAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    uiStyle: UiStyle = UiStyle.FLAT,
    customThemeColor: Color? = null,
    cornerRadius: Int = 16,
    borderWidth: Int = 1,
    animMode: UiAnimMode = UiAnimMode.FULL,
    userBubbleColor: Color? = null,
    assistantBubbleColor: Color? = null,
    errorBubbleColor: Color? = null,
    pageBgColor: Color? = null,
    surfaceColor: Color? = null,
    inputBarColor: Color? = null,
    topBarColor: Color? = null,
    subTextColor: Color? = null,
    borderColor: Color? = null,
    bubbleStyle: BubbleStyle = BubbleStyle.FILLED,
    fontColor: Color? = null,
    dynamicFontColor: Boolean = false,
    dynamicSeed: DynamicSeed? = null,
    chatFont: String = "system",
    chatFontScale: Float = 1f,
    chatLineHeight: Float = 1f,
    content: @Composable () -> Unit
) {
    UiStyleState.current = uiStyle
    ShapeParams.cornerRadius = cornerRadius.coerceIn(8, 24)
    ShapeParams.borderWidth = borderWidth.coerceIn(0, 3)
    AppAnim.mode = animMode
    BubbleColorsState.user = userBubbleColor
    BubbleColorsState.assistant = assistantBubbleColor
    BubbleColorsState.error = errorBubbleColor
    BubbleStyleState.current = bubbleStyle
    UiPaletteState.pageBg = pageBgColor
    UiPaletteState.surface = surfaceColor
    UiPaletteState.inputBar = inputBarColor
    UiPaletteState.topBar = topBarColor
    UiPaletteState.subText = subTextColor
    UiPaletteState.border = borderColor
    FontColorState.custom = fontColor

    val context = LocalContext.current
    val supportsDynamicColor = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val dark = darkTheme
    val baseScheme = remember(dark, uiStyle) {
        when (uiStyle) {
            UiStyle.NEUMORPHIC -> neumorphicScheme(dark)
            UiStyle.FLAT -> if (dark) DarkColorScheme else LightColorScheme
        }
    }
    val systemScheme = remember(supportsDynamicColor, dark, context) {
        if (supportsDynamicColor) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            null
        }
    }
    val systemAccent = systemScheme?.primary
    val seedArgb = dynamicSeed?.argb
    val seedNeutral = dynamicSeed?.neutral == true
    val seedSecondary = dynamicSeed?.secondaryArgb
    val seedTertiary = dynamicSeed?.tertiaryArgb
    val seedPalette = remember(
        seedArgb, seedNeutral, seedSecondary, seedTertiary, dark, baseScheme,
    ) {
        seedArgb?.let {
            AccentPalette.fromSeed(
                it,
                dark,
                seedNeutral,
                baseScheme.background,
                baseScheme.surface,
                secondaryArgb = seedSecondary,
                tertiaryArgb = seedTertiary,
            )
        }
    }
    val accent = if (seedPalette != null && !seedNeutral) {
        seedPalette.accent
    } else {
        systemAccent ?: customThemeColor
    }
    AppColorState.customColor = accent
    val rolePalette = remember(seedPalette, dark, accent, systemScheme, customThemeColor, baseScheme) {
        when {
            accent == null -> null
            seedPalette != null && accent == seedPalette.accent -> seedPalette
            else -> {
                val sys = systemScheme?.takeIf { accent == it.primary }
                AccentPalette.fromAccent(
                    accent.toArgbInt(),
                    dark,
                    baseScheme.background,
                    baseScheme.surface,
                    secondaryArgb = sys?.secondary?.toArgbInt(),
                    tertiaryArgb = sys?.tertiary?.toArgbInt(),
                )
            }
        }
    }
    AppColorState.palette = rolePalette
    AppColorState.seedIsNeutral = seedPalette?.isNeutralSeed == true
    val textPalette = if (dynamicFontColor) seedPalette else null
    FontColorState.derived = textPalette?.text
    FontColorState.derivedSub = textPalette?.textSub
    FontColorState.derivedMuted = textPalette?.textMuted
    val tintPalette = seedPalette ?: rolePalette
    AppColorState.surfacePalette = tintPalette
    val colorScheme = remember(dark, uiStyle, baseScheme, rolePalette, tintPalette) {
        val tinted = if (uiStyle == UiStyle.NEUMORPHIC || tintPalette == null) {
            baseScheme
        } else {
            tintedNeutrals(baseScheme, tintPalette)
        }
        if (accent == null || rolePalette == null) tinted else accentScheme(tinted, rolePalette, uiStyle)
    }

    val finalScheme = remember(colorScheme, pageBgColor, surfaceColor, subTextColor, borderColor) {
        var scheme = colorScheme
        if (pageBgColor != null) {
            scheme = scheme.copy(background = pageBgColor)
        }
        if (surfaceColor != null) {
            scheme = scheme.copy(
                surface = surfaceColor,
                surfaceContainerLowest = surfaceColor,
                surfaceContainerLow = surfaceColor,
                surfaceContainer = surfaceColor,
                surfaceContainerHigh = surfaceColor,
                surfaceContainerHighest = surfaceColor,
            )
        }
        if (subTextColor != null) {
            scheme = scheme.copy(onSurfaceVariant = subTextColor)
        }
        if (borderColor != null) {
            scheme = scheme.copy(
                outline = borderColor,
                outlineVariant = borderColor.copy(alpha = borderColor.alpha * 0.55f),
            )
        }
        scheme
    }

    val chatFontFamily = remember(chatFont, context) { resolveChatFontFamily(chatFont, context) }
    val typography = remember(Typography, chatFontFamily, chatFontScale, chatLineHeight) {
        Typography
            .withFontFamily(chatFontFamily)
            .withFontScale(chatFontScale.coerceIn(0.5f, 1.4f))
            .withBodyLineHeight(chatLineHeight.coerceIn(1f, 2f))
    }

    val shapes = remember(uiStyle, ShapeParams.cornerRadius) {
        when (uiStyle) {
            UiStyle.NEUMORPHIC -> neumorphicShapes(cornerRadius)
            UiStyle.FLAT -> appShapes(cornerRadius)
        }
    }
    CompositionLocalProvider(
        LocalUiStyle provides uiStyle,
        LocalCustomColor provides accent,
        LocalBubbleColors provides BubbleColorsState,
        LocalBubbleStyle provides bubbleStyle,
        LocalFontColor provides FontColorState,
    ) {
        MaterialTheme(
            colorScheme = finalScheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}

private fun tintedNeutrals(base: ColorScheme, palette: AccentPalette): ColorScheme = base.copy(
    background = palette.tinted(base.background, 0.024),
    surface = palette.tinted(base.surface, 0.015),
    surfaceVariant = palette.tinted(base.surfaceVariant, 0.026),
    surfaceContainerLowest = palette.tinted(base.surfaceContainerLowest, 0.017),
    surfaceContainerLow = palette.tinted(base.surfaceContainerLow, 0.017),
    surfaceContainer = palette.tinted(base.surfaceContainer, 0.019),
    surfaceContainerHigh = palette.tinted(base.surfaceContainerHigh, 0.021),
    surfaceContainerHighest = palette.tinted(base.surfaceContainerHighest, 0.023),
    onBackground = palette.tinted(base.onBackground, 0.012),
    onSurface = palette.tinted(base.onSurface, 0.012),
    onSurfaceVariant = palette.tinted(base.onSurfaceVariant, 0.026),
    outline = palette.tinted(base.outline, 0.032),
    outlineVariant = palette.tinted(base.outlineVariant, 0.028),
)

private fun accentScheme(base: ColorScheme, palette: AccentPalette, uiStyle: UiStyle): ColorScheme {
    val styled = base.copy(
        primary = palette.accent,
        onPrimary = palette.onAccent,
        primaryContainer = palette.accentContainer,
        onPrimaryContainer = palette.onAccentContainer,
        inversePrimary = palette.inversePrimary,
        surfaceTint = palette.accent,
    )
    if (uiStyle == UiStyle.NEUMORPHIC) {
        return styled
    }
    return styled.copy(
        secondary = palette.secondary,
        onSecondary = palette.onSecondary,
        secondaryContainer = palette.secondaryContainer,
        onSecondaryContainer = palette.onSecondaryContainer,
        tertiary = palette.tertiary,
        onTertiary = palette.onTertiary,
        tertiaryContainer = palette.tertiaryContainer,
        onTertiaryContainer = palette.onTertiaryContainer,
    )
}

@Composable
fun StartupSurfaceTheme(content: @Composable () -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val style = LocalUiStyle.current
    CompositionLocalProvider(
        LocalShapeOf provides { radius: Dp -> uiShape(radius) },
        LocalHairlineOf provides { 1.dp },
    ) {
        MaterialTheme(
            colorScheme = when {
                style == UiStyle.NEUMORPHIC -> neumorphicScheme(dark)
                dark -> DarkColorScheme
                else -> LightColorScheme
            },
            typography = MaterialTheme.typography,
            shapes = if (style == UiStyle.NEUMORPHIC) neumorphicShapes(16) else appShapes(16),
            content = content,
        )
    }
}