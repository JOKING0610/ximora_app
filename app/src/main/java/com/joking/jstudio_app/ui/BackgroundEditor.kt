package com.joking.jstudio_app.ui

import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.joking.jstudio_app.R
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.ui.theme.AppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackgroundEditDialog(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onSave: (scale: Float, offsetX: Float, offsetY: Float, rotation: Int, mirrorH: Boolean, mirrorV: Boolean) -> Unit,
) {
    var scale by remember { mutableFloatStateOf(settings.backgroundScale) }
    var offsetX by remember { mutableFloatStateOf(settings.backgroundOffsetX) }
    var offsetY by remember { mutableFloatStateOf(settings.backgroundOffsetY) }
    var rotation by remember { mutableIntStateOf(settings.backgroundRotation) }
    var mirrorH by remember { mutableStateOf(settings.backgroundMirrorH) }
    var mirrorV by remember { mutableStateOf(settings.backgroundMirrorV) }
    var intrinsic by remember { mutableStateOf(IntSize.Zero) }
    val screenAspect = LocalConfiguration.current.let {
        it.screenWidthDp.toFloat() / it.screenHeightDp.toFloat()
    }
    var boxWidthPx by remember { mutableFloatStateOf(0f) }
    var boxHeightPx by remember { mutableFloatStateOf(0f) }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = AppColors.pageBg(dark)) {
            Scaffold(
                containerColor = AppColors.pageBg(dark),
                topBar = {
                    TopAppBar(
                        title = { Text(stringResource(R.string.bg_editor_title), fontWeight = FontWeight.SemiBold) },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    Icons.Filled.ArrowBack,
                                    stringResource(R.string.bg_editor_cancel),
                                )
                            }
                        },
                        actions = {
                            TextButton(onClick = {
                                onSave(scale, offsetX, offsetY, rotation, mirrorH, mirrorV)
                            }) { Text(stringResource(R.string.bg_editor_save)) }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = AppColors.pageBg(dark),
                        ),
                    )
                },
            ) { innerPadding ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .aspectRatio(screenAspect)
                                .clip(uiShape(16.dp))
                                .onSizeChanged {
                                    boxWidthPx = it.width.toFloat()
                                    boxHeightPx = it.height.toFloat()
                                }
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        scale = (scale * zoom).coerceIn(0.1f, 4f)
                                        val (shiftX, shiftY) = panShiftHalves(
                                            boxWidthPx, boxHeightPx, intrinsic, scale, rotation,
                                        )
                                        offsetX = (offsetX + pan.x / shiftX.coerceAtLeast(1f))
                                            .coerceIn(-1f, 1f)
                                        offsetY = (offsetY + pan.y / shiftY.coerceAtLeast(1f))
                                            .coerceIn(-1f, 1f)
                                    }
                                },
                        ) {
                            BackgroundBase(dark, Modifier.matchParentSize())
                            if (isDynamicBackground(settings.backgroundPath)) {
                                DynamicBackgroundLayer(
                                    path = settings.backgroundPath,
                                    opacity = 1f,
                                    dim = 0f,
                                    volume = 0f,
                                    offsetX = offsetX,
                                    offsetY = offsetY,
                                    scale = scale,
                                    rotation = rotation,
                                    mirrorH = mirrorH,
                                    mirrorV = mirrorV,
                                    onIntrinsicSize = { intrinsic = it },
                                    modifier = Modifier.matchParentSize(),
                                )
                            } else {
                                BackgroundImage(
                                    path = settings.backgroundPath,
                                    offsetX = offsetX,
                                    offsetY = offsetY,
                                    scale = scale,
                                    blurDp = settings.backgroundBlur,
                                    brightness = settings.backgroundBrightness,
                                    opacity = 1f,
                                    rotation = rotation,
                                    mirrorH = mirrorH,
                                    mirrorV = mirrorV,
                                    modifier = Modifier.matchParentSize(),
                                    onIntrinsicSize = { intrinsic = it },
                                )
                            }
                        }
                    }
                    Text(
                        stringResource(R.string.bg_editor_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SliderRow(
                        label = stringResource(R.string.bg_editor_scale_label),
                        display = { "${(it * 100).toInt()}%" },
                        value = scale,
                        range = 0.1f..4f,
                        step = 0.05f,
                    ) { scale = it }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        TextButton(onClick = { rotation = (rotation + 1) % 4 }) {
                            Text(stringResource(R.string.bg_editor_rotate, (rotation * 90)))
                        }
                        TextButton(onClick = { mirrorH = !mirrorH }) {
                            Text(stringResource(if (mirrorH) R.string.bg_editor_mirror_h_on else R.string.bg_editor_mirror_h_off))
                        }
                        TextButton(onClick = { mirrorV = !mirrorV }) {
                            Text(stringResource(if (mirrorV) R.string.bg_editor_mirror_v_on else R.string.bg_editor_mirror_v_off))
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        TextButton(onClick = {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        }) { Text(stringResource(R.string.bg_editor_reset)) }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.bg_editor_cancel)) }
                    }
                }
            }
        }
    }
}
