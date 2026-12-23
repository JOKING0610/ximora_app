package com.joking.jstudio_app.ui.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.joking.jstudio_app.R

enum class UiStyle(val key: String, @StringRes val labelRes: Int) {
    FLAT("flat", R.string.ui_style_flat),
    NEUMORPHIC("neumorphic", R.string.ui_style_neumorphic);

    companion object {
        fun fromKey(key: String?): UiStyle = when (key) {
            NEUMORPHIC.key -> NEUMORPHIC
            else -> FLAT
        }
    }
}

enum class UiAnimMode(val key: String, @StringRes val labelRes: Int) {
    FULL("full", R.string.ui_anim_full),
    REDUCED("reduced", R.string.ui_anim_reduced),
    OFF("off", R.string.ui_anim_off);

    companion object {
        fun fromKey(key: String?): UiAnimMode = entries.firstOrNull { it.key == key } ?: FULL
    }
}

enum class BubbleStyle(val key: String, @StringRes val labelRes: Int) {
    FILLED("filled", R.string.bubble_style_filled),
    OUTLINE("outline", R.string.bubble_style_outline),
    OFF("off", R.string.bubble_style_off);

    companion object {
        fun fromKey(key: String?): BubbleStyle = entries.firstOrNull { it.key == key } ?: FILLED
    }
}

val BubbleStyle.transparent: Boolean
    get() = this == BubbleStyle.OUTLINE || this == BubbleStyle.OFF

const val NEUMORPHIC_CORNER_SCALE = 1.25f

const val NEUMORPHIC_CORNER_MAX_DP = 34f

val LocalUiStyle = staticCompositionLocalOf { UiStyle.FLAT }

object UiStyleState {
    @Volatile
    var current: UiStyle = UiStyle.FLAT
}

object AppColorState {
    @Volatile
    var customColor: Color? = null

    @Volatile
    var palette: AccentPalette? = null

    @Volatile
    var surfacePalette: AccentPalette? = null

    @Volatile
    var seedIsNeutral: Boolean = false
}

const val CORNER_BASE_DP = 16f

const val CORNER_MAX_DP = 28f

object ShapeParams {
    var cornerRadius: Int by mutableStateOf(16)

    var borderWidth: Int by mutableStateOf(1)

    val radiusScale: Float
        get() = cornerRadius / CORNER_BASE_DP

    val neumorphicRadiusScale: Float
        get() = radiusScale * NEUMORPHIC_CORNER_SCALE
}

object BubbleStyleState {
    @Volatile
    var current: BubbleStyle = BubbleStyle.FILLED
}

object BubbleColorsState {
    @Volatile
    var user: Color? = null

    @Volatile
    var assistant: Color? = null

    @Volatile
    var error: Color? = null
}

object FontColorState {
    var custom: Color? by mutableStateOf(null)

    var derived: Color? by mutableStateOf(null)

    var derivedSub: Color? by mutableStateOf(null)

    var derivedMuted: Color? by mutableStateOf(null)

    val effective: Color?
        get() = custom ?: derived
}

enum class FontColorSource { MANUAL, DYNAMIC, THEME }

object UiPaletteState {
    var pageBg: Color? by mutableStateOf(null)

    var surface: Color? by mutableStateOf(null)

    var inputBar: Color? by mutableStateOf(null)

    var topBar: Color? by mutableStateOf(null)

    var subText: Color? by mutableStateOf(null)

    var border: Color? by mutableStateOf(null)
}

val LocalCustomColor = staticCompositionLocalOf { AppColorState.customColor }

val LocalBubbleColors = staticCompositionLocalOf { BubbleColorsState }

val LocalBubbleStyle = staticCompositionLocalOf { BubbleStyle.FILLED }

val LocalFontColor = staticCompositionLocalOf { FontColorState }
