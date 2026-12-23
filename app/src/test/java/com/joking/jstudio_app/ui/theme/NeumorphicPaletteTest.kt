package com.joking.jstudio_app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.joking.jstudio_app.util.ColorMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NeumorphicPaletteTest {

    private val cases = listOf(false, true)

    private fun contrast(a: Color, b: Color): Double =
        ColorMath.contrast(a.toArgbInt(), b.toArgbInt())

    @Test
    fun `text tiers keep AA contrast on page and surface`() {
        for (dark in cases) {
            val page = neuBg(dark)
            val surfaces = listOf(
                "page" to page,
                "surface" to neuSurface(dark),
                "subtle" to neuSubtle(dark),
                "sunken" to neuSunken(dark),
            )
            val tag = "dark=$dark"
            for ((name, color) in listOf(
                "text" to neuText(dark),
                "textSub" to neuTextSub(dark),
                "muted" to neuTextMute(dark),
            )) {
                for ((surfaceName, surface) in surfaces) {
                    assertTrue(
                        "$tag $name 对 $surfaceName 对比度不足：${contrast(color, surface)}",
                        contrast(color, surface) >= 4.5,
                    )
                }
            }
        }
    }

    @Test
    fun `accent and danger stay readable as text on soft surfaces`() {
        for (dark in cases) {
            val tag = "dark=$dark"
            val accent = neuAccent(dark)
            val danger = neuDanger(dark)
            for ((surfaceName, surface) in listOf(
                "page" to neuBg(dark),
                "surface" to neuSurface(dark),
                "subtle" to neuSubtle(dark),
                "sunken" to neuSunken(dark),
            )) {
                assertTrue("$tag 号召色对 $surfaceName 不足", contrast(accent, surface) >= 4.5)
                assertTrue("$tag 危险色对 $surfaceName 不足", contrast(danger, surface) >= 4.5)
            }
            assertTrue("$tag 号召色对浅底不足", contrast(accent, neuAccentSoft(dark)) >= 4.5)
            assertTrue("$tag 危险色对浅底不足", contrast(danger, neuDangerSoft(dark)) >= 4.5)
        }
    }

    @Test
    fun `user bubble has a readable foreground in both themes`() {
        for (dark in cases) {
            val bubble = neuBubble(dark)
            val white = Color.White
            val ink = if (dark) Color(0xFF08152E) else Color(0xFF0F172A)
            val best = maxOf(contrast(white, bubble), contrast(ink, bubble))
            assertTrue("dark=$dark 用户气泡前景对比度不足：$best", best >= 4.5)
        }
    }

    @Test
    fun `neumorphic surfaces keep a soft tonal hierarchy`() {
        for (dark in cases) {
            val page = neuBg(dark)
            val surface = neuSurface(dark)
            val subtle = neuSubtle(dark)
            val sunken = neuSunken(dark)
            val tag = "dark=$dark"
            assertTrue("$tag 卡片应比页底亮一档", surface.luminance() > page.luminance())
            assertTrue("$tag 次级面应比页底压暗一档", subtle.luminance() < page.luminance())
            assertTrue("$tag 沉槽应比次级面更深", sunken.luminance() < subtle.luminance())
            assertTrue("$tag 卡片与页底反差过大", contrast(surface, page) in 1.02..1.25)
            assertTrue("$tag 页底与沉槽反差过大", contrast(page, sunken) in 1.02..1.25)
            val scheme = neumorphicScheme(dark)
            assertEquals("$tag Material surface 应对齐卡片层", surface, scheme.surface)
            assertEquals("$tag Material surfaceVariant 应对齐次级面", subtle, scheme.surfaceVariant)
            assertEquals("$tag Material surfaceContainerLowest 应对齐沉槽", sunken, scheme.surfaceContainerLowest)
            assertEquals("$tag Material surfaceContainerLow 应对齐页底", page, scheme.surfaceContainerLow)
            assertEquals("$tag Material surfaceContainer 应对齐卡片层", surface, scheme.surfaceContainer)
            assertEquals("$tag Material surfaceContainerHighest 应对齐次级面", subtle, scheme.surfaceContainerHighest)
        }
    }

    @Test
    fun `neumorphic hairlines are soft seams rather than wireframes`() {
        for (dark in cases) {
            val page = neuBg(dark)
            val subtle = neuSubtle(dark)
            val sunken = neuSunken(dark)
            val hairline = neuHairline(dark)
            val strong = neuHairlineStrong(dark)
            val tag = "dark=$dark"
            assertTrue("$tag 发丝拼缝过淡", contrast(hairline, page) in 1.15..1.6)
            assertTrue("$tag 发丝拼缝过硬", contrast(strong, page) in 1.3..2.2)
            assertTrue("$tag 强拼缝不得比发丝拼缝更淡", contrast(strong, page) > contrast(hairline, page))
            assertTrue("$tag 发丝拼缝在次级面上过淡", contrast(hairline, subtle) >= 1.1)
            assertTrue("$tag 发丝拼缝在沉槽上过淡", contrast(hairline, sunken) >= 1.08)
            val scheme = neumorphicScheme(dark)
            assertEquals("$tag Material outline 应使用软拼缝", strong, scheme.outline)
            assertEquals("$tag Material outlineVariant 应使用发丝拼缝", hairline, scheme.outlineVariant)
        }
    }

    @Test
    fun `flat blue white palette keeps AA contrast`() {
        for (dark in cases) {
            val page = if (dark) DarkPageBg else LightPageBg
            val surface = if (dark) DarkSurface else LightSurface
            val colors = listOf(
                if (dark) DarkText else LightText,
                if (dark) DarkTextSub else LightTextSub,
                if (dark) DarkTextMuted else LightTextMuted,
                if (dark) BrandBlueDark else BrandBlue,
            )
            for (color in colors) {
                assertTrue("dark=$dark 蓝白主题页底对比度不足", contrast(color, page) >= 4.5)
                assertTrue("dark=$dark 蓝白主题卡片对比度不足", contrast(color, surface) >= 4.5)
            }
        }
    }

    @Test
    fun `dark neutral tiers are visibly separated`() {
        val page = DarkPageBg.luminance()
        val subtle = DarkSurfaceSubtle.luminance()
        val surface = DarkSurface.luminance()
        val high = Color(0xFF233652).luminance()
        val highest = Color(0xFF2C4162).luminance()
        assertTrue("下沉面应比页底更暗", DarkSurfaceSunken.luminance() < page)
        assertTrue("页底与次级面缺少层次", subtle - page > 0.004f)
        assertTrue("次级面与卡片缺少层次", surface - subtle > 0.004f)
        assertTrue("卡片与高层缺少层次", high - surface > 0.006f)
        assertTrue("高层与最高层缺少层次", highest - high > 0.004f)
    }

    @Test
    fun `blue white and neumorphic keys resolve with safe fallback`() {
        assertEquals(UiStyle.FLAT, UiStyle.fromKey("flat"))
        assertEquals(UiStyle.NEUMORPHIC, UiStyle.fromKey("neumorphic"))
        for (key in listOf("glass", "atelier", "starry", "neumorphic-old", null)) {
            assertEquals(UiStyle.FLAT, UiStyle.fromKey(key))
        }
    }
}
