package com.joking.jstudio_app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.joking.jstudio_app.util.ColorMath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppColorsUiSlotTest {

    private val lightPage = Color(0xFFF5F8FC)

    @After
    fun resetState() {
        UiPaletteState.pageBg = null
        UiPaletteState.surface = null
        UiPaletteState.inputBar = null
        UiPaletteState.topBar = null
        UiPaletteState.subText = null
        UiPaletteState.border = null
        BubbleColorsState.user = null
        BubbleColorsState.assistant = null
        BubbleColorsState.error = null
        AppColorState.customColor = null
        AppColorState.palette = null
        AppColorState.surfacePalette = null
        AppColorState.seedIsNeutral = false
        FontColorState.custom = null
        FontColorState.derived = null
        FontColorState.derivedSub = null
        FontColorState.derivedMuted = null
    }

    @Test
    fun `custom element colors override tokens and derive secondary surfaces`() {
        val page = Color(0xFF101820)
        val panel = Color(0xFF203040)
        val input = Color(0xFF304050)
        val top = Color(0xFF405060)
        val sub = Color(0xFF9099A3)
        val border = Color(0xFF506070)
        UiPaletteState.pageBg = page
        UiPaletteState.surface = panel
        UiPaletteState.inputBar = input
        UiPaletteState.topBar = top
        UiPaletteState.subText = sub
        UiPaletteState.border = border

        assertEquals(page, AppColors.pageBg(false))
        assertEquals(page, AppColors.pageBg(true, UiStyle.NEUMORPHIC))
        assertEquals(panel, AppColors.surface(false))
        assertEquals(panel, AppColors.frost(false))
        assertEquals(panel, AppColors.assistantBubble(false))
        assertEquals(input, AppColors.inputBar(false))
        assertEquals(input, AppColors.inputBar(true, UiStyle.NEUMORPHIC))
        assertEquals(top, AppColors.topBar(false))
        assertEquals(top, AppColors.topBarOverride())
        assertEquals(sub, AppColors.textSub(false))
        assertEquals(border, AppColors.hairlineStrong(false))
        assertEquals(border.copy(alpha = border.alpha * 0.55f), AppColors.hairline(false))

        val subtle = AppColors.surfaceSubtle(false)
        val sunken = AppColors.surfaceSunken(false)
        val frostSubtle = AppColors.frostSubtle(false)
        assertNotEquals(panel, subtle)
        assertTrue("次级面板应比面板暗：${subtle.luminance()} vs ${panel.luminance()}", subtle.luminance() < panel.luminance())
        assertTrue("下沉槽应比次级面板暗：${sunken.luminance()} vs ${subtle.luminance()}", sunken.luminance() < subtle.luminance())
        assertTrue(frostSubtle.luminance() < panel.luminance())

        assertEquals(sub.copy(alpha = sub.alpha * 0.72f), AppColors.muted(false))
    }

    @Test
    fun `dynamic palette roles drive secondary and tertiary soft tokens`() {
        val palette = AccentPalette.fromSeed(
            seedArgb = 0xFF5B9BD5.toInt(),
            dark = false,
            neutral = false,
            pageBg = lightPage,
            surface = Color.White,
            secondaryArgb = 0xFFE07A5F.toInt(),
            tertiaryArgb = 0xFF7FA650.toInt(),
        )
        AppColorState.palette = palette
        AppColorState.surfacePalette = palette

        assertEquals(palette.secondaryContainer, AppColors.secondarySoft(false))
        assertEquals(palette.onSecondaryContainer, AppColors.onSecondarySoft(false))
        assertEquals(palette.tertiaryContainer, AppColors.tertiarySoft(false))
        assertEquals(palette.onTertiaryContainer, AppColors.onTertiarySoft(false))

        val surface = AppColors.surface(false)
        val input = AppColors.inputBar(false)
        assertNotEquals(surface, input)
        val surfaceOklch = ColorMath.toOklch(surface.toArgbInt())
        val inputOklch = ColorMath.toOklch(input.toArgbInt())
        assertTrue(
            "输入区染色应比卡片略深：input=${inputOklch.c} surface=${surfaceOklch.c}",
            inputOklch.c > surfaceOklch.c,
        )
        assertTrue("输入区应仍贴同色相：${inputOklch.h} vs ${surfaceOklch.h}", ColorMath.hueDistance(inputOklch.h, surfaceOklch.h) < 6.0)
    }

    @Test
    fun `role tokens fall back to defaults when no palette is active`() {
        AppColorState.palette = null
        AppColorState.surfacePalette = null
        assertEquals(AppColors.surfaceSubtle(false), AppColors.secondarySoft(false))
        assertEquals(AppColors.text(false), AppColors.onSecondarySoft(false))
        assertEquals(AppColors.primarySoft(false), AppColors.tertiarySoft(false))
        assertEquals(AppColors.primary(false), AppColors.onTertiarySoft(false))
        assertEquals(Color(0xFFFFFFFF), AppColors.surface(false, UiStyle.FLAT))
        assertEquals(Color(0xFFFFFFFF), AppColors.inputBar(false, UiStyle.FLAT))
        assertEquals(null, AppColors.topBarOverride())
    }
}
