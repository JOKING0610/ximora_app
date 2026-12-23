package com.joking.jstudio_app.ui.theme

import androidx.compose.ui.graphics.Color
import com.joking.jstudio_app.util.ColorMath
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentPaletteTest {

    private val lightPage = Color(0xFFF0F3F8)
    private val lightSurface = Color(0xFFFFFFFF)
    private val darkPage = Color(0xFF0F1626)
    private val darkSurface = Color(0xFF1A2334)

    private val seeds = listOf(
        0xFF2665EC,
        0xFFE07A5F,
        0xFF7FA650,
        0xFF5B9BD5,
        0xFFE8A0BF,
        0xFF8E7CC3,
        0xFFD8C9AE,
        0xFFA8D5BA,
        0xFFD9534F,
        0xFF2E5E4E,
        0xFFE3B23C,
        0xFF8FA3B0,
    ).map { it.toInt() }

    @Test
    fun `dynamic accent stays readable as fill and as text`() {
        for (dark in listOf(false, true)) {
            val page = if (dark) darkPage else lightPage
            val surface = if (dark) darkSurface else lightSurface
            for (seed in seeds) {
                val palette = AccentPalette.fromSeed(
                    seedArgb = seed,
                    dark = dark,
                    neutral = false,
                    pageBg = page,
                    surface = surface,
                )
                val accent = palette.accent.toArgbInt()
                val tag = "seed=#${seed.toUInt().toString(16)} dark=$dark"
                assertTrue(
                    "$tag onAccent 对比度不足",
                    ColorMath.contrast(accent, palette.onAccent.toArgbInt()) >= 4.5,
                )
                assertTrue(
                    "$tag 号召色作为文字压在页面底色上对比度不足",
                    ColorMath.contrast(accent, page.toArgbInt()) >= 4.5,
                )
                assertTrue(
                    "$tag 号召色作为文字压在卡片上对比度不足",
                    ColorMath.contrast(accent, surface.toArgbInt()) >= 4.5,
                )
                assertTrue(
                    "$tag 号召色作为文字压在 accentSoft 上对比度不足",
                    ColorMath.contrast(accent, palette.accentSoft.toArgbInt()) >= 4.5,
                )
                assertTrue(
                    "$tag 派生正文色对比度不足",
                    ColorMath.contrast(palette.text.toArgbInt(), page.toArgbInt()) >= 7.0,
                )
            }
        }
    }

    @Test
    fun `dynamic roles keep their foreground readable`() {
        for (dark in listOf(false, true)) {
            val page = if (dark) darkPage else lightPage
            val surface = if (dark) darkSurface else lightSurface
            for (seed in seeds) {
                val palette = AccentPalette.fromSeed(
                    seedArgb = seed,
                    dark = dark,
                    neutral = false,
                    pageBg = page,
                    surface = surface,
                )
                val tag = "seed=#${seed.toUInt().toString(16)} dark=$dark"
                val pairs = listOf(
                    "onAccent" to (palette.accent to palette.onAccent),
                    "onAccentSoft" to (palette.accentSoft to palette.onAccentSoft),
                    "onAccentContainer" to (palette.accentContainer to palette.onAccentContainer),
                    "onSecondary" to (palette.secondary to palette.onSecondary),
                    "onSecondaryContainer" to (palette.secondaryContainer to palette.onSecondaryContainer),
                    "onTertiary" to (palette.tertiary to palette.onTertiary),
                    "onTertiaryContainer" to (palette.tertiaryContainer to palette.onTertiaryContainer),
                )
                for ((name, pair) in pairs) {
                    assertTrue(
                        "$tag $name 对比度不足",
                        ColorMath.contrast(pair.first.toArgbInt(), pair.second.toArgbInt()) >= 4.5,
                    )
                }
            }
        }
    }

    @Test
    fun `low chroma seed still produces visible accent chroma`() {
        for (dark in listOf(false, true)) {
            val page = if (dark) darkPage else lightPage
            val surface = if (dark) darkSurface else lightSurface
            val palette = AccentPalette.fromSeed(
                seedArgb = 0xFFB5A99A.toInt(),
                dark = dark,
                neutral = false,
                pageBg = page,
                surface = surface,
            )
            val chroma = ColorMath.toOklch(palette.accent.toArgbInt()).c
            assertTrue("暖灰壁纸的号召色彩度仍读作灰：$chroma", chroma >= 0.095)
        }
    }

    @Test
    fun `vivid seed reaches brand level chroma`() {
        for (dark in listOf(false, true)) {
            val page = if (dark) darkPage else lightPage
            val surface = if (dark) darkSurface else lightSurface
            val palette = AccentPalette.fromSeed(
                seedArgb = 0xFF2665EC.toInt(),
                dark = dark,
                neutral = false,
                pageBg = page,
                surface = surface,
            )
            val chroma = ColorMath.toOklch(palette.accent.toArgbInt()).c
            val minChroma = if (dark) 0.115 else 0.20
            assertTrue("鲜艳壁纸的号召色彩度过低：$chroma", chroma >= minChroma)
        }
    }

    @Test
    fun `white card picks up wallpaper tint instead of staying pure white`() {
        val palette = AccentPalette.fromSeed(
            seedArgb = 0xFFE07A5F.toInt(),
            dark = false,
            neutral = false,
            pageBg = lightPage,
            surface = lightSurface,
        )
        val card = palette.tinted(Color.White, 0.015)
        val oklch = ColorMath.toOklch(card.toArgbInt())
        assertTrue("纯白卡片应带上壁纸色相，实际彩度 ${oklch.c}", oklch.c >= 0.008)
        assertTrue("卡片仍应是浅色，实际 L ${oklch.l}", oklch.l > 0.90)
    }

    @Test
    fun `extracted image hues drive secondary and tertiary`() {
        val primarySeed = 0xFF5B9BD5.toInt()
        val secondarySeed = 0xFFE07A5F.toInt()
        val tertiarySeed = 0xFF7FA650.toInt()
        for (dark in listOf(false, true)) {
            val page = if (dark) darkPage else lightPage
            val surface = if (dark) darkSurface else lightSurface
            val palette = AccentPalette.fromSeed(
                seedArgb = primarySeed,
                dark = dark,
                neutral = false,
                pageBg = page,
                surface = surface,
                secondaryArgb = secondarySeed,
                tertiaryArgb = tertiarySeed,
            )
            val tag = "dark=$dark"
            assertHueNear("$tag secondary", palette.secondary.toArgbInt(), secondarySeed)
            assertHueNear("$tag tertiary", palette.tertiary.toArgbInt(), tertiarySeed)
        }
    }

    @Test
    fun `fallback roles still separate when image has no extra hues`() {
        val orangeSeed = 0xFFE07A5F.toInt()
        val palette = AccentPalette.fromSeed(
            seedArgb = orangeSeed,
            dark = false,
            neutral = false,
            pageBg = lightPage,
            surface = lightSurface,
        )
        val primaryHue = ColorMath.toOklch(orangeSeed).h
        val expected = (primaryHue + 300.0) % 360.0
        val actual = ColorMath.toOklch(palette.tertiary.toArgbInt()).h
        assertTrue(
            "第三色相未避开黄绿浊区：expected≈$expected actual=$actual",
            ColorMath.hueDistance(expected, actual) < 4.0,
        )
    }

    @Test
    fun `light palette keeps accents moderate and tonal surfaces pastel`() {
        val seeds = listOf(
            0xFF2665EC,
            0xFFE07A5F,
            0xFF7FA650,
            0xFFA8D5BA,
            0xFF1ABC9C,
            0xFFD8C9AE,
        ).map { it.toInt() }
        for (seed in seeds) {
            val palette = AccentPalette.fromSeed(
                seedArgb = seed,
                dark = false,
                neutral = false,
                pageBg = lightPage,
                surface = lightSurface,
            )
            val tag = "seed=#${seed.toUInt().toString(16)}"
            val accent = ColorMath.toOklch(palette.accent.toArgbInt())
            assertTrue("$tag 浅色号召色彩度应收在中间档，实际 ${accent.c}", accent.c in 0.09..0.215)
            assertTrue("$tag 浅色号召色明度不应过浅，实际 ${accent.l}", accent.l <= 0.56)

            val soft = ColorMath.toOklch(palette.accentSoft.toArgbInt())
            assertTrue("$tag 浅色 accentSoft 彩度成了荧光粉彩：${soft.c}", soft.c <= 0.060)
            assertTrue("$tag 浅色 accentSoft 应保持浅底：${soft.l}", soft.l >= 0.88)
            val container = ColorMath.toOklch(palette.accentContainer.toArgbInt())
            assertTrue("$tag 浅色 accentContainer 彩度成了荧光粉彩：${container.c}", container.c <= 0.068)
            assertTrue("$tag 浅色 accentContainer 应保持浅底：${container.l}", container.l >= 0.86)
            assertTrue(
                "$tag 浅色 secondaryContainer 彩度偏高",
                ColorMath.toOklch(palette.secondaryContainer.toArgbInt()).c <= 0.056,
            )
            assertTrue(
                "$tag 浅色 tertiaryContainer 彩度偏高",
                ColorMath.toOklch(palette.tertiaryContainer.toArgbInt()).c <= 0.051,
            )
        }
    }

    @Test
    fun `light derived text stays near neutral and surface tint stays gentle`() {
        val palette = AccentPalette.fromSeed(
            seedArgb = 0xFFE07A5F.toInt(),
            dark = false,
            neutral = false,
            pageBg = lightPage,
            surface = lightSurface,
        )
        val text = ColorMath.toOklch(palette.text.toArgbInt())
        val sub = ColorMath.toOklch(palette.textSub.toArgbInt())
        val muted = ColorMath.toOklch(palette.textMuted.toArgbInt())
        assertTrue("浅色正文彩度过高：${text.c}", text.c <= 0.025)
        assertTrue("浅色次要文字彩度过高：${sub.c}", sub.c <= 0.018)
        assertTrue("浅色弱化文字彩度过高：${muted.c}", muted.c <= 0.012)

        val page = ColorMath.toOklch(palette.tinted(lightPage, 0.024).toArgbInt())
        val card = ColorMath.toOklch(palette.tinted(Color.White, 0.015).toArgbInt())
        assertTrue("浅色页面染色过重：${page.c}", page.c <= 0.021)
        assertTrue("浅色页面仍应保留壁纸冷暖：${page.c}", page.c >= 0.012)
        assertTrue("浅色卡片染色过重：${card.c}", card.c <= 0.014)
        assertTrue("浅色卡片仍应带上壁纸色相：${card.c}", card.c >= 0.008)
    }

    private fun assertHueNear(tag: String, actualArgb: Int, expectedArgb: Int) {
        val expected = ColorMath.toOklch(expectedArgb).h
        val actual = ColorMath.toOklch(actualArgb).h
        assertTrue(
            "$tag 色相未跟随画面提取色：expected≈$expected actual=$actual",
            ColorMath.hueDistance(expected, actual) < 4.0,
        )
    }
}
