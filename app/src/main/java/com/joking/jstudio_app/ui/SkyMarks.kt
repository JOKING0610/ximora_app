package com.joking.jstudio_app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.joking.jstudio_app.overlay.BallStyle
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.LocalUiStyle
import com.joking.jstudio_app.ui.theme.UiStyle
import com.joking.jstudio_app.ui.theme.neuAccent
import com.joking.jstudio_app.ui.theme.neuBg
import com.joking.jstudio_app.ui.theme.neuHighlight
import com.joking.jstudio_app.ui.theme.neuShadow
import com.joking.jstudio_app.ui.theme.neuSurface
import com.joking.jstudio_app.ui.theme.neuTextMute
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun SkyMark(
    dark: Boolean,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    val ink = tint ?: MaterialTheme.colorScheme.primary
    if (LocalUiStyle.current == UiStyle.NEUMORPHIC) {
        val surface = neuSurface(dark)
        val shadow = neuShadow(dark)
        val highlight = neuHighlight(dark)
        Canvas(modifier) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.36f
            drawCircle(shadow, radius, center + Offset(2.dp.toPx(), 3.dp.toPx()))
            drawCircle(highlight, radius, center - Offset(1.dp.toPx(), 1.dp.toPx()))
            drawCircle(surface, radius, center)
            drawCircle(ink, radius * 0.30f, center)
        }
        return
    }
    Canvas(modifier) {
        val left = size.width * 0.16f
        val top = size.height * 0.12f
        val right = size.width * 0.84f
        val bottom = size.height * 0.88f
        val fold = size.minDimension * 0.26f
        val stroke = 1.4.dp.toPx()
        val page = Path().apply {
            moveTo(left, top)
            lineTo(right - fold, top)
            lineTo(right, top + fold)
            lineTo(right, bottom)
            lineTo(left, bottom)
            close()
        }
        drawPath(page, ink, style = Stroke(width = stroke))
        drawLine(ink, Offset(right - fold, top), Offset(right - fold, top + fold), strokeWidth = stroke)
        drawLine(ink, Offset(right - fold, top + fold), Offset(right, top + fold), strokeWidth = stroke)
        drawLine(
            ink.copy(alpha = 0.72f),
            Offset(left + fold * 0.35f, size.height * 0.56f),
            Offset(right - fold * 0.35f, size.height * 0.56f),
            strokeWidth = stroke,
        )
        drawLine(
            ink.copy(alpha = 0.45f),
            Offset(left + fold * 0.35f, size.height * 0.70f),
            Offset(right - fold * 0.75f, size.height * 0.70f),
            strokeWidth = stroke,
        )
    }
}

@Composable
internal fun BallFaceMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val d = s * 0.86f
        val r = d / 2f
        val cx = size.width / 2f
        val cy = size.height * 0.47f

        val shadowCenter = Offset(cx, cy + r * 0.62f)
        val shadowR = r * 0.95f
        withTransform({
            scale(1f, 0.34f, shadowCenter)
        }) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x2E000000), Color.Transparent),
                    center = shadowCenter,
                    radius = shadowR,
                ),
                radius = shadowR,
                center = shadowCenter,
            )
        }

        val bodyPath = Path().apply {
            val steps = 64
            for (i in 0..steps) {
                val theta = (2.0 * PI * i / steps).toFloat()
                val rr = r * (1f + 0.009f * sin(3f * theta + 0.7f) + 0.004f * cos(2f * theta - 1.1f))
                val x = cx + rr * cos(theta)
                val y = cy + rr * sin(theta)
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawPath(
            bodyPath,
            Brush.radialGradient(
                0f to Color(BallStyle.BODY_LIGHT),
                0.62f to Color(BallStyle.BODY_COLOR),
                1f to Color(BallStyle.BODY_DARK),
                center = Offset(cx - 0.12f * d, cy - 0.18f * d),
                radius = 0.85f * d,
            ),
        )

        val eyeRadius = d * BallStyle.EYE_DIAMETER_RATIO * 0.5f
        val eyeHalfGap = d * BallStyle.EYE_CENTER_GAP_RATIO * 0.5f
        val eyeY = cy - r + d * BallStyle.EYE_CENTER_Y_RATIO
        val eyeColor = Color(BallStyle.EYE_COLOR)
        drawCircle(eyeColor, eyeRadius, Offset(cx - eyeHalfGap, eyeY))
        drawCircle(eyeColor, eyeRadius, Offset(cx + eyeHalfGap, eyeY))
    }
}

@Composable
internal fun FlatStylePreview(dark: Boolean, modifier: Modifier = Modifier) {
    val page = AppColors.pageBg(dark, UiStyle.FLAT)
    val surface = AppColors.surface(dark, UiStyle.FLAT)
    val accent = AppColors.primary(dark, UiStyle.FLAT)
    val line = AppColors.hairline(dark, UiStyle.FLAT)
    Canvas(modifier) {
        drawRect(page)
        val left = size.width * 0.12f
        val top = size.height * 0.18f
        val panel = Size(size.width * 0.76f, size.height * 0.60f)
        val radius = CornerRadius(6.dp.toPx())
        drawRoundRect(surface, topLeft = Offset(left, top), size = panel, cornerRadius = radius)
        drawRoundRect(
            line,
            topLeft = Offset(left, top),
            size = panel,
            cornerRadius = radius,
            style = Stroke(width = 1.dp.toPx()),
        )
        drawRoundRect(
            accent,
            topLeft = Offset(left + 7.dp.toPx(), top + 8.dp.toPx()),
            size = Size(panel.width * 0.42f, 3.dp.toPx()),
            cornerRadius = CornerRadius(1.5.dp.toPx()),
        )
        drawRoundRect(
            line,
            topLeft = Offset(left + 7.dp.toPx(), top + 15.dp.toPx()),
            size = Size(panel.width * 0.62f, 2.dp.toPx()),
            cornerRadius = CornerRadius(1.dp.toPx()),
        )
        drawRoundRect(
            line,
            topLeft = Offset(left + 7.dp.toPx(), top + 21.dp.toPx()),
            size = Size(panel.width * 0.48f, 2.dp.toPx()),
            cornerRadius = CornerRadius(1.dp.toPx()),
        )
        drawCircle(
            accent,
            radius = 3.dp.toPx(),
            center = Offset(left + panel.width - 8.dp.toPx(), top + panel.height - 8.dp.toPx()),
        )
    }
}

@Composable
internal fun SkyStylePreview(dark: Boolean, modifier: Modifier = Modifier) {
    val paper = neuBg(dark)
    val surface = neuSurface(dark)
    val accent = neuAccent(dark)
    val shadow = neuShadow(dark)
    val highlight = neuHighlight(dark)
    val muted = neuTextMute(dark)
    Canvas(modifier) {
        drawRect(paper)
        val left = size.width * 0.16f
        val top = size.height * 0.20f
        val panelSize = Size(size.width * 0.68f, size.height * 0.50f)
        val radius = CornerRadius(8.dp.toPx())
        drawRoundRect(
            shadow,
            topLeft = Offset(left + 2.dp.toPx(), top + 3.dp.toPx()),
            size = panelSize,
            cornerRadius = radius,
        )
        drawRoundRect(
            highlight,
            topLeft = Offset(left - 1.dp.toPx(), top - 1.dp.toPx()),
            size = panelSize,
            cornerRadius = radius,
        )
        drawRoundRect(surface, topLeft = Offset(left, top), size = panelSize, cornerRadius = radius)
        drawRoundRect(
            accent,
            topLeft = Offset(left + 7.dp.toPx(), top + 7.dp.toPx()),
            size = Size(panelSize.width * 0.48f, 3.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx()),
        )
        drawRoundRect(
            muted.copy(alpha = 0.45f),
            topLeft = Offset(left + 7.dp.toPx(), top + 14.dp.toPx()),
            size = Size(panelSize.width * 0.68f, 2.dp.toPx()),
            cornerRadius = CornerRadius(1.dp.toPx()),
        )
    }
}
