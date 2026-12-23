package com.joking.jstudio_app.ui

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.joking.jstudio_app.R
import com.joking.jstudio_app.util.MediaFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private val AudioSpeedOptions = listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f)

internal object AudioPlaybackShared {
    var speed by mutableFloatStateOf(1.0f)
    private var activeOwner: Any? = null
    private var activePause: (() -> Unit)? = null

    fun activate(owner: Any, onPause: () -> Unit) {
        if (activeOwner !== owner) {
            runCatching { activePause?.invoke() }
        }
        activeOwner = owner
        activePause = onPause
    }

    fun release(owner: Any) {
        if (activeOwner === owner) {
            activeOwner = null
            activePause = null
        }
    }
}

@Composable
internal fun AudioMessageCard(
    path: String,
    name: String,
    mime: String,
    fg: Color,
    modifier: Modifier = Modifier,
    background: Color = fg.copy(alpha = 0.10f),
    borderColor: Color = fg.copy(alpha = 0.18f),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shape = uiShape(14.dp)

    val owner = remember(path) { Any() }
    var player by remember(path) { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(path) { mutableStateOf(false) }
    var playing by remember(path) { mutableStateOf(false) }
    var durationMs by remember(path) { mutableIntStateOf(0) }
    var positionMs by remember(path) { mutableIntStateOf(0) }
    val speed = AudioPlaybackShared.speed
    var menuOpen by remember(path) { mutableStateOf(false) }
    var speedMenuOpen by remember(path) { mutableStateOf(false) }

    DisposableEffect(path) {
        val mp = try {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                setDataSource(path)
                setOnPreparedListener { p ->
                    prepared = true
                    durationMs = p.duration.coerceAtLeast(0)
                    positionMs = 0
                    val target = AudioPlaybackShared.speed
                    if (target != 1.0f) {
                        runCatching {
                            p.playbackParams = PlaybackParams().setSpeed(target)
                            if (p.isPlaying) p.pause()
                        }
                    }
                }
                setOnCompletionListener { p ->
                    playing = false
                    positionMs = 0
                    AudioPlaybackShared.release(owner)
                    runCatching { p.seekTo(0) }
                }
                setOnErrorListener { _, _, _ ->
                    playing = false
                    prepared = false
                    AudioPlaybackShared.release(owner)
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            null
        }
        player = mp
        onDispose {
            playing = false
            AudioPlaybackShared.release(owner)
            runCatching { mp?.release() }
            player = null
        }
    }

    LaunchedEffect(playing, prepared, path) {
        while (playing && prepared) {
            val p = player
            if (p != null) {
                val pos = runCatching { p.currentPosition }.getOrDefault(positionMs)
                val dur = runCatching { p.duration }.getOrDefault(durationMs)
                positionMs = pos.coerceAtLeast(0)
                if (dur > 0) durationMs = dur
            }
            delay(100)
        }
    }

    fun togglePlay() {
        val p = player ?: return
        if (!prepared) return
        runCatching {
            if (p.isPlaying) {
                p.pause()
                playing = false
                AudioPlaybackShared.release(owner)
                positionMs = p.currentPosition.coerceAtLeast(0)
            } else {
                AudioPlaybackShared.activate(owner) {
                    runCatching { if (p.isPlaying) p.pause() }
                    playing = false
                    runCatching { positionMs = p.currentPosition.coerceAtLeast(0) }
                }
                if (durationMs > 0 && positionMs >= durationMs) p.seekTo(0)
                p.start()
                playing = true
            }
        }
    }

    fun seekToFraction(fraction: Float) {
        val p = player ?: return
        if (!prepared || durationMs <= 0) return
        val target = (durationMs * fraction.coerceIn(0f, 1f)).roundToInt().coerceIn(0, durationMs)
        runCatching { p.seekTo(target) }
        positionMs = target
    }

    fun applySpeed(target: Float) {
        val p = player ?: return
        if (!prepared) return
        runCatching {
            val wasPlaying = p.isPlaying
            p.playbackParams = PlaybackParams().setSpeed(target)
            if (wasPlaying) {
                if (!p.isPlaying) p.start()
            } else if (p.isPlaying) {
                p.pause()
            }
            playing = wasPlaying
        }
    }

    LaunchedEffect(speed, prepared) {
        if (prepared) applySpeed(speed)
    }

    fun saveToDevice() {
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    MediaFiles.exportAudio(context, File(path), mime.ifBlank { MediaFiles.mimeOf(path) })
                }.getOrNull()
            }
            Toast.makeText(
                context,
                if (saved != null) context.getString(R.string.audio_bubble_saved_toast, saved)
                else context.getString(R.string.audio_bubble_save_failed),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun shareAudio() {
        scope.launch {
            val shareMime = mime.ifBlank { MediaFiles.mimeOf(path) }
            val uri = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(path)
                    if (!file.isFile) return@runCatching null
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }.getOrNull()
            }
            if (uri != null) {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = shareMime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching { context.startActivity(Intent.createChooser(send, name)) }
            } else {
                Toast.makeText(context, R.string.audio_bubble_share_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    Column(
        modifier
            .fillMaxWidth()
            .background(background, shape)
            .border(uiBorderWidth(), borderColor, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            name,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${formatAudioTime(positionMs)}/${formatAudioTime(durationMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = fg.copy(alpha = 0.78f),
                maxLines = 1,
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .weight(1f)
                    .height(28.dp)
                    .pointerInput(durationMs, prepared, path) {
                        detectTapGestures { offset ->
                            if (size.width > 0) seekToFraction(offset.x / size.width)
                        }
                    }
                    .pointerInput(durationMs, prepared, path) {
                        detectDragGestures { change, _ ->
                            if (size.width > 0) {
                                seekToFraction(change.position.x / size.width)
                                change.consume()
                            }
                        }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                ) {
                    val radius = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        color = fg.copy(alpha = 0.22f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = radius,
                    )
                    if (progress > 0f) {
                        drawRoundRect(
                            color = fg,
                            topLeft = Offset.Zero,
                            size = Size(size.width * progress, size.height),
                            cornerRadius = radius,
                        )
                    }
                }
            }
            Spacer(Modifier.width(2.dp))
            IconButton(
                onClick = { togglePlay() },
                modifier = Modifier.size(36.dp),
                enabled = prepared,
            ) {
                Icon(
                    if (playing) AudioPauseIcon else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        if (playing) R.string.audio_bubble_pause else R.string.audio_bubble_play,
                    ),
                    tint = if (prepared) fg else fg.copy(alpha = 0.4f),
                    modifier = Modifier.size(22.dp),
                )
            }
            Box {
                Text(
                    formatAudioSpeed(speed),
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = 0.9f),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { speedMenuOpen = true }
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                )
                DropdownMenu(
                    expanded = speedMenuOpen,
                    onDismissRequest = { speedMenuOpen = false },
                ) {
                    AudioSpeedOptions.forEach { option ->
                        val selected = option == speed
                        DropdownMenuItem(
                            text = {
                                Text(
                                    formatAudioSpeed(option),
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Unspecified,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                speedMenuOpen = false
                                AudioPlaybackShared.speed = option
                            },
                        )
                    }
                }
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.audio_bubble_menu),
                        tint = fg.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.audio_bubble_save)) },
                        onClick = {
                            menuOpen = false
                            saveToDevice()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.audio_bubble_share)) },
                        onClick = {
                            menuOpen = false
                            shareAudio()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.audio_bubble_open_with)) },
                        onClick = {
                            menuOpen = false
                            openLocalMedia(context, path, mime.ifBlank { MediaFiles.mimeOf(path) })
                        },
                    )
                }
            }
        }
    }
}

private fun formatAudioTime(ms: Int): String {
    val totalSec = (ms.coerceAtLeast(0) / 1000)
    return "${totalSec / 60}:${(totalSec % 60).toString().padStart(2, '0')}"
}

private fun formatAudioSpeed(speed: Float): String = String.format(Locale.US, "%.1fx", speed)

private val AudioPauseIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Pause") {
        materialPath {
            moveTo(6f, 19f)
            horizontalLineToRelative(4f)
            verticalLineTo(5f)
            horizontalLineTo(6f)
            close()
            moveTo(14f, 5f)
            verticalLineToRelative(14f)
            horizontalLineToRelative(4f)
            verticalLineTo(5f)
            close()
        }
    }
}
