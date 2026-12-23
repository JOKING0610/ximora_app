package com.joking.jstudio_app.util

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorExtractorHueStatsTest {

    private fun stats(vararg clusters: Triple<Double, Double, Int>): ColorExtractor.HueStats {
        val stats = ColorExtractor.HueStats()
        for ((hue, chroma, count) in clusters) {
            repeat(count) { stats.addByHue(Oklch(0.6, chroma, hue)) }
        }
        return stats
    }

    @Test
    fun `three color regions map to primary secondary tertiary`() {
        val stats = stats(
            Triple(210.0, 0.12, 60),
            Triple(40.0, 0.10, 25),
            Triple(140.0, 0.08, 15),
        )
        val primary = stats.dominantBin()
        assertHueNear(210.0, primary.hue)

        val secondary = stats.distinctGroup(listOf(primary.hue), 0.10)
        assertTrue("应提取到橙色次要色", secondary != null)
        assertHueNear(40.0, secondary!!.hue)

        val tertiary = stats.distinctGroup(listOf(primary.hue, secondary.hue), 0.05)
        assertTrue("应提取到绿色第三色", tertiary != null)
        assertHueNear(140.0, tertiary!!.hue)
    }

    @Test
    fun `grayish second region is not promoted to a role`() {
        val stats = stats(
            Triple(210.0, 0.12, 60),
            Triple(40.0, 0.015, 40),
        )
        val primary = stats.dominantBin()
        assertHueNear(210.0, primary.hue)
        assertNull("低彩度区域不该被提成次要色", stats.distinctGroup(listOf(primary.hue), 0.05))
    }

    @Test
    fun `nearby hue is treated as the same family`() {
        val stats = stats(
            Triple(210.0, 0.12, 60),
            Triple(180.0, 0.10, 30),
        )
        val primary = stats.dominantBin()
        assertHueNear(210.0, primary.hue)
        assertNull("相邻色相不该被拆成第二个角色", stats.distinctGroup(listOf(primary.hue), 0.05))
    }

    @Test
    fun `gradient spread stays one dominant family`() {
        val stats = stats(
            Triple(200.0, 0.10, 30),
            Triple(210.0, 0.10, 30),
            Triple(220.0, 0.10, 30),
        )
        val primary = stats.dominantBin()
        assertTrue("渐变主色相应落在中段，实际 ${primary.hue}", primary.hue in 205.0..215.0)
        assertNull("同一渐变的相邻色阶不该成为次要色", stats.distinctGroup(listOf(primary.hue), 0.05))
    }

    private fun assertHueNear(expected: Double, actual: Double) {
        assertTrue(
            "expected hue≈$expected, actual=$actual",
            ColorMath.hueDistance(expected, actual) < 3.0,
        )
    }
}
