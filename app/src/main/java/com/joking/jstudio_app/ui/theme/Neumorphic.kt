package com.joking.jstudio_app.ui.theme

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class NeuShadowStyle(
    val highlight: Color,
    val shadow: Color,
    val blur: Dp,
    val offset: Dp,
    val insetBlur: Dp,
    val insetOffset: Dp,
)

@Composable
fun rememberNeuShadowStyle(dark: Boolean): NeuShadowStyle = remember(dark) {
    val blur = 8.dp
    val offset = 4.dp
    val insetBlur = 4.dp
    val insetOffset = 2.dp
    NeuShadowStyle(
        highlight = neuHighlight(dark),
        shadow = neuShadow(dark),
        blur = blur,
        offset = offset,
        insetBlur = insetBlur,
        insetOffset = insetOffset,
    )
}

fun Modifier.neumorphicRaised(
    shape: Shape,
    style: NeuShadowStyle,
    intensity: Float = 1f,
): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val blur = (style.blur.toPx() * intensity).coerceAtLeast(1f)
    val offset = style.offset.toPx() * intensity
    val nativePath = outline.toAndroidPath()
    val shapePath = outline.toComposePath()
    val inverse = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(0f, 0f, size.width, size.height))
        addPath(shapePath)
    }
    val hw = Build.VERSION.SDK_INT >= 28
    val contactBlur = (blur * 0.5f).coerceAtLeast(1f)
    val contactOffset = offset * 0.55f
    val bevelBlur = (blur * 0.5f).coerceAtLeast(1f)
    val bevelOffset = offset * 0.45f
    val ambientHighlightPaint = if (hw) {
        shadowPaint(style.highlight.fade(0.40f), -offset * 0.9f, -offset * 0.9f, blur * 1.9f)
    } else {
        null
    }
    val ambientShadowPaint = if (hw) {
        shadowPaint(style.shadow.fade(0.30f), offset * 0.9f, offset * 0.9f, blur * 1.9f)
    } else {
        null
    }
    val contactHighlightPaint = if (hw) {
        shadowPaint(style.highlight.fade(0.70f), -contactOffset, -contactOffset, contactBlur)
    } else {
        null
    }
    val contactShadowPaint = if (hw) {
        shadowPaint(style.shadow.fade(0.55f), contactOffset, contactOffset, contactBlur)
    } else {
        null
    }
    val bevelHighlightPaint = if (hw) {
        shadowPaint(style.highlight.fade(0.35f), bevelOffset, bevelOffset, bevelBlur)
    } else {
        null
    }
    val bevelShadowPaint = if (hw) {
        shadowPaint(style.shadow.fade(0.32f), -bevelOffset, -bevelOffset, bevelBlur)
    } else {
        null
    }
    onDrawWithContent {
        if (
            hw && ambientHighlightPaint != null && ambientShadowPaint != null &&
            contactHighlightPaint != null && contactShadowPaint != null
        ) {
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                native.drawPath(nativePath, ambientHighlightPaint)
                native.drawPath(nativePath, ambientShadowPaint)
                native.drawPath(nativePath, contactHighlightPaint)
                native.drawPath(nativePath, contactShadowPaint)
            }
        } else {
            drawSoftShadowFallback(outline, style.highlight, -offset, -offset, blur)
            drawSoftShadowFallback(outline, style.shadow, offset, offset, blur)
        }
        drawContent()
        if (hw && bevelHighlightPaint != null && bevelShadowPaint != null) {
            clipPath(shapePath) {
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawPath(inverse.asAndroidPath(), bevelHighlightPaint)
                    canvas.nativeCanvas.drawPath(inverse.asAndroidPath(), bevelShadowPaint)
                }
            }
        }
    }
}

fun Modifier.neumorphicInset(
    shape: Shape,
    style: NeuShadowStyle,
    intensity: Float = 1f,
): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val shapePath = outline.toComposePath()
    val blur = (style.insetBlur.toPx() * intensity).coerceAtLeast(1f)
    val offset = style.insetOffset.toPx() * intensity
    val inverse = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(0f, 0f, size.width, size.height))
        addPath(shapePath)
    }
    val softOffset = offset * 1.25f
    val softBlur = (blur * 1.8f).coerceAtLeast(1f)
    val tightOffset = offset * 0.6f
    val tightBlur = (blur * 0.5f).coerceAtLeast(1f)
    val softShadowPaint = if (Build.VERSION.SDK_INT >= 28) {
        shadowPaint(style.shadow.fade(0.5f), softOffset, softOffset, softBlur)
    } else {
        null
    }
    val softHighlightPaint = if (Build.VERSION.SDK_INT >= 28) {
        shadowPaint(style.highlight.fade(0.5f), -softOffset, -softOffset, softBlur)
    } else {
        null
    }
    val tightShadowPaint = if (Build.VERSION.SDK_INT >= 28) {
        shadowPaint(style.shadow.fade(0.7f), tightOffset, tightOffset, tightBlur)
    } else {
        null
    }
    val tightHighlightPaint = if (Build.VERSION.SDK_INT >= 28) {
        shadowPaint(style.highlight.fade(0.7f), -tightOffset, -tightOffset, tightBlur)
    } else {
        null
    }
    onDrawWithContent {
        drawContent()
        if (
            softShadowPaint != null && softHighlightPaint != null &&
            tightShadowPaint != null && tightHighlightPaint != null
        ) {
            clipPath(shapePath) {
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    native.drawPath(inverse.asAndroidPath(), softShadowPaint)
                    native.drawPath(inverse.asAndroidPath(), softHighlightPaint)
                    native.drawPath(inverse.asAndroidPath(), tightShadowPaint)
                    native.drawPath(inverse.asAndroidPath(), tightHighlightPaint)
                }
            }
        } else {
            clipPath(shapePath) {
                translate(offset, offset) {
                    drawPath(shapePath, style.shadow.copy(alpha = style.shadow.alpha * 0.5f), style = Stroke(blur * 0.9f))
                }
                translate(-offset, -offset) {
                    drawPath(shapePath, style.highlight.copy(alpha = style.highlight.alpha * 0.5f), style = Stroke(blur * 0.9f))
                }
            }
        }
    }
}

private fun Color.fade(factor: Float): Color =
    copy(alpha = (alpha * factor).coerceIn(0f, 1f))

private fun shadowPaint(color: Color, dx: Float, dy: Float, blur: Float): android.graphics.Paint =
    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = android.graphics.Color.argb(1, 0, 0, 0)
        setShadowLayer(blur, dx, dy, color.toArgb())
    }

private fun Outline.toAndroidPath(): android.graphics.Path = when (this) {
    is Outline.Rectangle -> android.graphics.Path().apply { addRect(rect.left, rect.top, rect.right, rect.bottom, android.graphics.Path.Direction.CW) }
    is Outline.Rounded -> android.graphics.Path().apply {
        addRoundRect(
            roundRect.left,
            roundRect.top,
            roundRect.right,
            roundRect.bottom,
            floatArrayOf(
                roundRect.topLeftCornerRadius.x, roundRect.topLeftCornerRadius.y,
                roundRect.topRightCornerRadius.x, roundRect.topRightCornerRadius.y,
                roundRect.bottomRightCornerRadius.x, roundRect.bottomRightCornerRadius.y,
                roundRect.bottomLeftCornerRadius.x, roundRect.bottomLeftCornerRadius.y,
            ),
            android.graphics.Path.Direction.CW,
        )
    }
    is Outline.Generic -> path.asAndroidPath()
}

private fun Outline.toComposePath(): Path = when (this) {
    is Outline.Rectangle -> Path().apply { addRect(rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
    is Outline.Generic -> path
}

private fun DrawScope.drawSoftShadowFallback(
    outline: Outline,
    color: Color,
    dx: Float,
    dy: Float,
    blur: Float,
) {
    if (color.alpha <= 0.001f) return
    val layers = 6
    for (i in 0 until layers) {
        val t = i / (layers - 1f)
        val grow = blur * (0.12f + 0.55f * t)
        val alpha = (color.alpha * (1f - t) * 0.22f).coerceIn(0f, 1f)
        val shiftX = dx * (0.55f + 0.45f * t)
        val shiftY = dy * (0.55f + 0.45f * t)
        val layerColor = color.copy(alpha = alpha)
        translate(shiftX, shiftY) {
            when (outline) {
                is Outline.Rectangle -> drawRect(
                    layerColor,
                    topLeft = Offset(-grow, -grow),
                    size = Size(size.width + grow * 2f, size.height + grow * 2f),
                )
                is Outline.Rounded -> drawRoundRect(
                    layerColor,
                    topLeft = Offset(-grow, -grow),
                    size = Size(size.width + grow * 2f, size.height + grow * 2f),
                    cornerRadius = CornerRadius(outline.roundRect.topLeftCornerRadius.x + grow),
                )
                is Outline.Generic -> drawPath(outline.path, layerColor)
            }
        }
    }
}
