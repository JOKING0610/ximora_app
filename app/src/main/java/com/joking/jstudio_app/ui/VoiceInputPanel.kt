package com.joking.jstudio_app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joking.jstudio_app.R
import com.joking.jstudio_app.speech.OfflineSpeechInput
import com.joking.jstudio_app.speech.SpeechInputState
import com.joking.jstudio_app.speech.SpeechRecognizerCache
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.LocalUiStyle
import com.joking.jstudio_app.ui.theme.UiStyle
import com.joking.jstudio_app.ui.theme.neumorphicRaised
import com.joking.jstudio_app.ui.theme.rememberNeuShadowStyle
import kotlinx.coroutines.flow.StateFlow

@Composable
fun VoiceInputPanel(
    onClose: () -> Unit,
    onResult: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val style = LocalUiStyle.current
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val neu = style == UiStyle.NEUMORPHIC
    val controller = remember(context) { OfflineSpeechInput(context) }
    val state by controller.state.collectAsState()
    val warmed by SpeechRecognizerCache.preloaded.collectAsState()
    val shadow = rememberNeuShadowStyle(dark)
    val shape = uiShape(20.dp)

    LaunchedEffect(controller) { controller.start() }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }

    val liveText = (state as? SpeechInputState.Listening)?.text.orEmpty()
    val textScroll = rememberScrollState()
    LaunchedEffect(liveText, textScroll.maxValue) {
        if (liveText.isNotBlank()) textScroll.scrollTo(textScroll.maxValue)
    }

    Surface(
        shape = shape,
        color = AppColors.surface(dark, style),
        border = if (neu) null else BorderStroke(uiBorderWidth(), AppColors.hairline(dark, style)),
        shadowElevation = 0.dp,
        modifier = modifier
            .widthIn(max = 420.dp)
            .then(if (neu) Modifier.neumorphicRaised(shape, shadow, intensity = 0.55f) else Modifier),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    MicIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = AppColors.primary(dark, style),
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    stringResource(R.string.voice_input_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = AppColors.text(dark, style),
                    modifier = Modifier.weight(1f),
                )
                if (state is SpeechInputState.Listening) {
                    MicLevelBars(
                        level = controller.level,
                        tint = AppColors.primary(dark, style),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                IconButton(
                    onClick = {
                        controller.stop()
                        onClose()
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.voice_cancel),
                        modifier = Modifier.size(17.dp),
                        tint = AppColors.muted(dark, style),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 92.dp, max = 150.dp),
            ) {
                when (val s = state) {
                    SpeechInputState.Idle, SpeechInputState.Preparing -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = AppColors.primary(dark, style),
                            )
                            Spacer(Modifier.width(9.dp))
                            Text(
                                stringResource(
                                    if (warmed) R.string.voice_preparing_mic else R.string.voice_preparing,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppColors.muted(dark, style),
                            )
                        }
                    }
                    is SpeechInputState.Listening -> {
                        Text(
                            s.text.ifBlank { stringResource(R.string.voice_speaking_hint) },
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (s.text.isBlank()) {
                                AppColors.muted(dark, style)
                            } else {
                                AppColors.text(dark, style)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(textScroll),
                        )
                    }
                    is SpeechInputState.Unavailable -> {
                        Text(
                            s.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppColors.muted(dark, style),
                        )
                    }
                    is SpeechInputState.Error -> {
                        Text(
                            s.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppColors.danger(dark, style),
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.voice_offline_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = AppColors.muted(dark, style),
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        controller.stop()
                        onClose()
                    },
                ) {
                    Text(stringResource(R.string.voice_cancel), color = AppColors.textSub(dark, style))
                }
                Spacer(Modifier.width(4.dp))
                SkyPrimaryButton(
                    onClick = {
                        controller.stop()
                        onResult(liveText.trim())
                    },
                    enabled = liveText.isNotBlank(),
                    leadingMark = false,
                ) {
                    Text(stringResource(R.string.voice_done))
                }
            }
        }
    }
}

@Composable
fun VoiceInputDialog(
    onClose: () -> Unit,
    onResult: (String) -> Unit,
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        VoiceInputPanel(onClose = onClose, onResult = onResult)
    }
}

@Composable
private fun MicLevelBars(
    level: StateFlow<Float>,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val value by level.collectAsState()
    val phases = remember { floatArrayOf(0.55f, 0.85f, 1f, 0.75f, 0.5f) }
    Row(
        modifier.height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        phases.forEachIndexed { index, phase ->
            val target = (0.14f + value * phase).coerceIn(0.14f, 1f)
            val bar by animateFloatAsState(
                targetValue = target,
                animationSpec = tween(durationMillis = 120),
                label = "voiceLevelBar$index",
            )
            Box(
                Modifier
                    .width(2.5.dp)
                    .height((3f + 13f * bar).dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = if (value > 0.06f) 0.85f else 0.4f)),
            )
        }
    }
}
