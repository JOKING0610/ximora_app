package com.joking.jstudio_app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.joking.jstudio_app.R
import java.util.Locale
import kotlin.math.roundToInt

internal fun parseHexColor(text: String): Color? {
    val hex = text.trim().removePrefix("#")
    if (!Regex("^[0-9a-fA-F]{6}$").matches(hex)) return null
    return Color(android.graphics.Color.parseColor("#$hex"))
}

internal fun formatHexColor(color: Color): String =
    String.format(Locale.ROOT, "#%06X", color.toArgb() and 0xFFFFFF)

internal fun colorToHsv(color: Color): FloatArray =
    FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) }

internal fun hsvToColor(h: Float, s: Float, v: Float): Color =
    Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColorPaletteDialog(
    title: String,
    currentColor: String,
    restoreLabel: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val fallbackColor = MaterialTheme.colorScheme.primary
    val initial = remember(currentColor, fallbackColor) {
        parseHexColor(currentColor) ?: fallbackColor
    }
    val initialHsv = remember(initial) { colorToHsv(initial) }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var hexText by remember { mutableStateOf(formatHexColor(initial).removePrefix("#")) }
    var areaSize by remember { mutableStateOf(IntSize.Zero) }
    var hueTrackWidth by remember { mutableIntStateOf(0) }

    val current = hsvToColor(hue, saturation, value)
    val parsed = parseHexColor(hexText)
    val outline = MaterialTheme.colorScheme.outlineVariant
    val subColor = MaterialTheme.colorScheme.onSurfaceVariant

    fun syncHexFromHsv() {
        hexText = formatHexColor(hsvToColor(hue, saturation, value)).removePrefix("#")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ColorSwatch(color = parseHexColor(currentColor) ?: current, size = 30.dp, outline = outline)
                    Text(
                        "→",
                        style = MaterialTheme.typography.titleMedium,
                        color = subColor,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                    ColorSwatch(color = current, size = 30.dp, outline = outline)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = formatHexColor(current),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                val hueColor = hsvToColor(hue, 1f, 1f)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(uiShape(12.dp))
                        .background(Brush.horizontalGradient(listOf(Color.White, hueColor)))
                        .onSizeChanged { areaSize = it }
                        .pointerInput(Unit) {
                            detectTapGestures { pos ->
                                saturation = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                value = 1f - (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                syncHexFromHsv()
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                saturation = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                value = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                syncHexFromHsv()
                            }
                        },
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Black)),
                            ),
                    )
                    Box(
                        Modifier
                            .offset {
                                IntOffset(
                                    (saturation * areaSize.width).roundToInt(),
                                    ((1f - value) * areaSize.height).roundToInt(),
                                )
                            }
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(current)
                            .border(2.5.dp, Color.White, CircleShape)
                            .border(1.dp, Color(0x40000000), CircleShape),
                    )
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .clip(uiShape(12.dp))
                        .background(
                            Brush.horizontalGradient(
                                List(7) { i -> hsvToColor(i * 60f, 1f, 1f) },
                            ),
                        )
                        .onSizeChanged { hueTrackWidth = it.width }
                        .pointerInput(Unit) {
                            detectTapGestures { pos ->
                                hue = (pos.x / size.width.coerceAtLeast(1) * 360f).coerceIn(0f, 360f)
                                syncHexFromHsv()
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                hue = (change.position.x / size.width.coerceAtLeast(1) * 360f).coerceIn(0f, 360f)
                                syncHexFromHsv()
                            }
                        },
                ) {
                    Box(
                        Modifier
                            .offset { IntOffset((hue / 360f * hueTrackWidth).roundToInt(), -2) }
                            .size(width = 6.dp, height = 28.dp)
                            .clip(uiShape(3.dp))
                            .background(Color.White)
                            .border(1.dp, Color(0x40000000), uiShape(3.dp)),
                    )
                }

                OutlinedTextField(
                    value = hexText,
                    onValueChange = { raw ->
                        val cleaned = raw.trim().removePrefix("#").take(6)
                        hexText = cleaned
                        parseHexColor(cleaned)?.let { c ->
                            val hsv = colorToHsv(c)
                            hue = hsv[0]
                            saturation = hsv[1]
                            value = hsv[2]
                        }
                    },
                    label = { Text(stringResource(R.string.customize_palette_hex_label)) },
                    supportingText = {
                        Text(
                            if (hexText.length == 6 && parsed == null) {
                                stringResource(R.string.customize_palette_hex_invalid)
                            } else {
                                stringResource(R.string.customize_palette_hex_hint)
                            },
                        )
                    },
                    isError = hexText.length == 6 && parsed == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    modifier = Modifier.fillMaxWidth(),
                    prefix = { Text("#") },
                )

                Text(
                    stringResource(R.string.customize_palette_presets),
                    style = MaterialTheme.typography.labelMedium,
                    color = subColor,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PRESET_COLORS.forEach { preset ->
                        val presetColor = preset.toComposeColor()
                        val selected = current == presetColor
                        Box(
                            Modifier
                                .padding(bottom = 4.dp)
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(presetColor)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        outline
                                    },
                                    shape = CircleShape,
                                )
                                .clickable {
                                    val hsv = colorToHsv(presetColor)
                                    hue = hsv[0]
                                    saturation = hsv[1]
                                    value = hsv[2]
                                    syncHexFromHsv()
                                },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsed != null,
                onClick = { onSelect(formatHexColor(current)) },
            ) { Text(stringResource(R.string.customize_palette_confirm)) }
        },
        dismissButton = {
            Row {
                if (restoreLabel.isNotEmpty()) {
                    TextButton(onClick = { onSelect("") }) { Text(restoreLabel) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
            }
        },
    )
}

@Composable
private fun ColorSwatch(color: Color, size: Dp, outline: Color) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, outline, CircleShape),
    )
}
