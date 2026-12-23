package com.joking.jstudio_app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.LocalUiStyle
import com.joking.jstudio_app.ui.theme.UiStyle
import com.joking.jstudio_app.ui.theme.neumorphicInset
import com.joking.jstudio_app.ui.theme.neumorphicRaised
import com.joking.jstudio_app.ui.theme.rememberNeuShadowStyle


@Composable
fun SkyPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = if (LocalUiStyle.current == UiStyle.NEUMORPHIC) RoundedCornerShape(18.dp) else RoundedCornerShape(10.dp),
    colors: ButtonColors? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    leadingMark: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    if (LocalUiStyle.current != UiStyle.NEUMORPHIC) {
        Button(
            onClick = onClick,
            modifier = modifier.heightIn(min = 48.dp),
            enabled = enabled,
            shape = shape,
            colors = colors ?: ButtonDefaults.buttonColors(),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
            contentPadding = contentPadding,
            content = content,
        )
        return
    }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val style = UiStyle.NEUMORPHIC
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val fill = when {
        !enabled -> AppColors.surfaceSunken(dark, style)
        pressed -> AppColors.primaryPressed(dark, style)
        else -> AppColors.primary(dark, style)
    }
    val foreground = if (enabled) AppColors.onPrimary(dark, style) else AppColors.muted(dark, style)
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        border = if (focused) BorderStroke(2.dp, AppColors.onPrimary(dark, style)) else null,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = foreground,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = foreground,
        ),
        elevation = null,
        contentPadding = contentPadding,
        interactionSource = interaction,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(fill)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = if (enabled) 0.10f else 0.05f), Color.Transparent),
                        center = Offset(size.width * 0.14f, size.height * -0.15f),
                        radius = size.maxDimension * 1.1f,
                    ),
                )
            },
    ) {
        if (enabled && leadingMark) {
            SkyMark(dark = dark, tint = foreground.copy(alpha = 0.9f), modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(8.dp))
        }
        content()
    }
}

@Composable
fun SkyTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = if (LocalUiStyle.current == UiStyle.NEUMORPHIC) RoundedCornerShape(18.dp) else RoundedCornerShape(10.dp),
    colors: ButtonColors? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    if (LocalUiStyle.current != UiStyle.NEUMORPHIC) {
        FilledTonalButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            colors = colors ?: ButtonDefaults.filledTonalButtonColors(),
            contentPadding = contentPadding,
            content = content,
        )
        return
    }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val shadow = rememberNeuShadowStyle(dark)
    val style = UiStyle.NEUMORPHIC
    val fill = if (enabled) AppColors.surface(dark, style) else AppColors.surfaceSunken(dark, style)
    val foreground = if (enabled) AppColors.primary(dark, style) else AppColors.muted(dark, style)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        border = if (focused) BorderStroke(2.dp, AppColors.primary(dark, style)) else null,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = foreground,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = foreground,
        ),
        elevation = null,
        contentPadding = contentPadding,
        interactionSource = interaction,
        modifier = modifier
            .heightIn(min = 44.dp)
            .then(
                if (!enabled) Modifier
                else if (pressed) Modifier.neumorphicInset(shape, shadow, intensity = 0.3f)
                else Modifier.neumorphicRaised(shape, shadow, intensity = 0.35f),
            )
            .clip(shape)
            .background(fill),
        content = content,
    )
}

@Composable
fun SkyOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = if (LocalUiStyle.current == UiStyle.NEUMORPHIC) RoundedCornerShape(18.dp) else RoundedCornerShape(10.dp),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    if (LocalUiStyle.current != UiStyle.NEUMORPHIC) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            contentPadding = contentPadding,
            content = content,
        )
        return
    }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val style = UiStyle.NEUMORPHIC
    val foreground = if (enabled) AppColors.primary(dark, style) else AppColors.muted(dark, style)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        border = BorderStroke(
            if (focused) 2.dp else maxOf(uiBorderWidth(), 1.dp),
            if (focused) {
                AppColors.primary(dark, style)
            } else {
                AppColors.hairline(dark, style)
            },
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (pressed) {
                AppColors.surfaceSunken(dark, style)
            } else {
                AppColors.surface(dark, style)
            },
            contentColor = foreground,
            disabledContainerColor = AppColors.surfaceSunken(dark, style),
            disabledContentColor = foreground,
        ),
        elevation = null,
        contentPadding = contentPadding,
        interactionSource = interaction,
        modifier = modifier.heightIn(min = 44.dp),
        content = content,
    )
}
