package com.joking.jstudio_app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape

class OverlayGlassMaterial(val fill: Color, val modifier: Modifier)

@Composable
fun rememberOverlayGlassMaterial(
    dark: Boolean,
    shape: Shape = RectangleShape,
    subtle: Boolean = false,
): OverlayGlassMaterial {
    val style = LocalUiStyle.current
    val palette = AppColorState.surfacePalette
    val flat = remember(dark, style, subtle, palette) {
        if (subtle) AppColors.surfaceSubtle(dark, style) else AppColors.surface(dark, style)
    }
    if (style == UiStyle.NEUMORPHIC) {
        val neu = rememberNeuShadowStyle(dark)
        val raised = remember(shape, neu) {
            Modifier.neumorphicRaised(shape, neu, intensity = 0.85f)
        }
        return remember(flat, raised) { OverlayGlassMaterial(flat, raised) }
    }
    return remember(flat) { OverlayGlassMaterial(flat, Modifier) }
}
