package com.joking.jstudio_app.ui

import androidx.compose.ui.graphics.Color
import com.joking.jstudio_app.ui.theme.NeuLightMistBottom
import com.joking.jstudio_app.ui.theme.NeuLightMistTop
import com.joking.jstudio_app.ui.theme.UiPaletteState
import com.joking.jstudio_app.ui.theme.UiStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundGradientTest {

    @After
    fun reset() {
        UiPaletteState.pageBg = null
    }

    @Test
    fun `neumorphic background follows custom page color`() {
        val custom = Color(0xFF123456)
        UiPaletteState.pageBg = custom
        val stops = backgroundStops(false, UiStyle.NEUMORPHIC)
        assertEquals(custom, stops.first())
        assertNotEquals("自定义底色应向下轻压一档形成渐变", stops.first(), stops.last())
        val end = stops.last()
        assertTrue(
            "底部应比顶部略暗：top=${custom.red},${custom.green},${custom.blue} end=${end.red},${end.green},${end.blue}",
            end.red < custom.red && end.green < custom.green && end.blue < custom.blue,
        )
    }

    @Test
    fun `neumorphic background falls back to mist gradient without custom color`() {
        assertEquals(
            listOf(NeuLightMistTop, NeuLightMistBottom),
            backgroundStops(false, UiStyle.NEUMORPHIC),
        )
    }

    @Test
    fun `flat background still follows custom page color`() {
        val custom = Color(0xFFF0E8FF)
        UiPaletteState.pageBg = custom
        val stops = backgroundStops(false, UiStyle.FLAT)
        assertEquals(custom, stops.first())
    }
}
