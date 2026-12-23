package com.joking.jstudio_app.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Bitmap as AndroidBitmap
import android.util.Base64
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.core.content.FileProvider
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.joking.jstudio_app.R
import com.joking.jstudio_app.util.GallerySaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val VIEWER_MAX_EDGE = 2048

private const val VIEWER_MAX_SCALE = 5f

private const val VIEWER_DOUBLE_TAP_SCALE = 2.5f

internal data class ViewerImage(
    val name: String,
    val dataUrl: String,
    val filePath: String?,
    val mime: String,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImageViewerDialog(
    name: String,
    dataUrl: String,
    filePath: String?,
    mime: String,
    onDismiss: () -> Unit,
    images: List<ViewerImage> = emptyList(),
    initialIndex: Int = 0,
    showName: Boolean = true,
    showSwitcher: Boolean = true,
    showActions: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val entries = if (images.isNotEmpty()) images else listOf(ViewerImage(name, dataUrl, filePath, mime))
    var idx by remember { mutableIntStateOf(initialIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))) }
    LaunchedEffect(entries.size) {
        if (idx > entries.lastIndex) idx = entries.lastIndex
    }
    val cur = entries[idx.coerceIn(0, entries.lastIndex)]

    val decodeCache = remember { ViewerDecodeCache(3) }
    val prefetching = remember { mutableSetOf<String>() }
    var decoded by remember { mutableStateOf<ViewerDecoded?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failedKey by remember { mutableStateOf<String?>(null) }
    var reloadToken by remember { mutableIntStateOf(0) }
    var forceReload by remember { mutableStateOf(false) }

    fun prefetchAround(centerIdx: Int) {
        for (i in intArrayOf(centerIdx - 1, centerIdx + 1)) {
            val entry = entries.getOrNull(i) ?: continue
            val key = viewerKey(entry)
            if (decodeCache.get(key) != null || !prefetching.add(key)) continue
            scope.launch {
                try {
                    val result = withContext(Dispatchers.Default) { decodeViewerImage(entry, VIEWER_MAX_EDGE) }
                    if (result != null) decodeCache.put(key, result)
                } finally {
                    prefetching.remove(key)
                }
            }
        }
    }

    LaunchedEffect(cur.dataUrl, cur.filePath, cur.mime, reloadToken) {
        val key = viewerKey(cur)
        val cached = if (forceReload) null else decodeCache.get(key)
        forceReload = false
        if (cached != null) {
            failedKey = null
            loading = false
            if (decoded !== cached) decoded = cached
            prefetchAround(idx)
            return@LaunchedEffect
        }
        loading = true
        val result = withContext(Dispatchers.Default) { decodeViewerImage(cur, VIEWER_MAX_EDGE) }
        if (result != null) {
            decodeCache.put(key, result)
            decoded = result
            failedKey = null
        } else {
            failedKey = key
        }
        loading = false
        prefetchAround(idx)
    }
    val bmp = decoded?.image
    val lightImage = decoded?.lightBackdrop == true
    val loadFailed = failedKey == viewerKey(cur)
    val viewerBackdrop by animateColorAsState(
        targetValue = if (lightImage) Color(0xFFF2F2F5) else Color.Black,
        animationSpec = AppAnim.colorSpec(),
        label = "viewerBackdrop",
    )
    val viewerChrome by animateColorAsState(
        targetValue = if (lightImage) Color(0xFF1B1B1F) else Color.White,
        animationSpec = AppAnim.colorSpec(),
        label = "viewerChrome",
    )

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(Size.Zero) }
    var rotationTarget by remember { mutableFloatStateOf(0f) }
    val rotationAnim = remember { Animatable(0f) }
    val rotation = rotationAnim.value
    var animJob by remember { mutableStateOf<Job?>(null) }
    var chromeVisible by remember { mutableStateOf(true) }
    var busyAction by remember { mutableStateOf<ViewerBusyAction?>(null) }
    val actionBusy = busyAction != null
    LaunchedEffect(idx) {
        animJob?.cancel()
        scale = 1f
        offset = Offset.Zero
        val upright = viewerRotationUpright(rotationTarget)
        rotationTarget = upright
        rotationAnim.snapTo(upright)
    }

    fun fittedSize(): Size {
        val b = bmp ?: return Size.Zero
        if (containerSize == Size.Zero || b.width <= 0 || b.height <= 0) return Size.Zero
        val fit0 = min(containerSize.width / b.width, containerSize.height / b.height)
        val fitScale = rotationFitScale(b, containerSize, rotation)
        val rad = Math.toRadians((rotation % 360f).toDouble())
        val c = abs(cos(rad)).toFloat()
        val s = abs(sin(rad)).toFloat()
        val fw = b.width * fit0 * fitScale
        val fh = b.height * fit0 * fitScale
        return Size(fw * c + fh * s, fw * s + fh * c)
    }

    fun clampOffset() {
        val f = fittedSize()
        if (f == Size.Zero) return
        val maxX = ((f.width * scale - containerSize.width) / 2f).coerceAtLeast(0f)
        val maxY = ((f.height * scale - containerSize.height) / 2f).coerceAtLeast(0f)
        offset = Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
    }

    fun resetView() {
        animJob?.cancel()
        val startScale = scale
        val startOffset = offset
        val upright = viewerRotationUpright(rotationTarget)
        rotationTarget = upright
        scope.launch { rotationAnim.animateTo(upright, AppAnim.stateSpec()) }
        animJob = scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = AppAnim.stateSpec(),
            ) { t, _ ->
                scale = startScale + (1f - startScale) * t
                offset = Offset(startOffset.x * (1f - t), startOffset.y * (1f - t))
            }
        }
    }

    fun rotateClockwise() {
        animJob?.cancel()
        val target = ((rotationTarget / 90f).roundToInt() + 1) * 90f
        rotationTarget = target
        offset = Offset.Zero
        scope.launch { rotationAnim.animateTo(target, AppAnim.stateSpec()) }
    }

    fun toggleZoom() {
        animJob?.cancel()
        val targetScale = if (scale > 1.1f) 1f else VIEWER_DOUBLE_TAP_SCALE
        val startScale = scale
        val startOffset = offset
        animJob = scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = AppAnim.stateSpec(),
            ) { t, _ ->
                scale = startScale + (targetScale - startScale) * t
                offset = Offset(startOffset.x * (1f - t), startOffset.y * (1f - t))
            }
        }
    }

    fun imageBytes(): ByteArray? = when {
        cur.dataUrl.isNotBlank() -> {
            val comma = cur.dataUrl.indexOf(',')
            if (comma < 0) {
                null
            } else {
                try {
                    Base64.decode(cur.dataUrl.substring(comma + 1), Base64.DEFAULT)
                } catch (e: Exception) {
                    null
                }
            }
        }
        cur.filePath != null -> try {
            File(cur.filePath).readBytes()
        } catch (e: Exception) {
            null
        }
        else -> null
    }

    fun saveImage() {
        if (busyAction != null) return
        busyAction = ViewerBusyAction.SAVE
        scope.launch {
            try {
                val mimeValue = cur.mime.ifBlank { "image/png" }
                val savedPath = withContext(Dispatchers.IO) {
                    imageBytes()?.let { GallerySaver.save(context, viewerSaveName(cur.name, mimeValue), it, mimeValue) }
                }
                Toast.makeText(
                    context,
                    if (savedPath != null) context.getString(R.string.chat_viewer_saved_toast, savedPath)
                    else context.getString(R.string.chat_viewer_save_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            } finally {
                busyAction = null
            }
        }
    }

    fun shareImage() {
        if (busyAction != null) return
        busyAction = ViewerBusyAction.SHARE
        scope.launch {
            try {
                val mimeValue = cur.mime.ifBlank { "image/png" }
                val uri = withContext(Dispatchers.IO) {
                    try {
                        cur.filePath?.takeIf { File(it).isFile }?.let {
                            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(it))
                        } ?: imageBytes()?.let { bytes ->
                            val dir = File(context.cacheDir, "share").apply { mkdirs() }
                            val file = File(dir, viewerSaveName(cur.name, mimeValue))
                            file.writeBytes(bytes)
                            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        }
                    } catch (e: Exception) {
                        null
                    }
                }
                val shared = if (uri != null) {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = mimeValue
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { context.startActivity(Intent.createChooser(send, cur.name)) }.isSuccess
                } else {
                    false
                }
                if (!shared) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.chat_viewer_share_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            } finally {
                busyAction = null
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(viewerBackdrop)
                .onSizeChanged { containerSize = Size(it.width.toFloat(), it.height.toFloat()) }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        animJob?.cancel()
                        if (zoom != 1f) {
                            val newScale = (scale * zoom).coerceIn(1f, VIEWER_MAX_SCALE)
                            val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                            val ratio = newScale / scale
                            offset = (centroid - center) * (1f - ratio) + offset * ratio
                            scale = newScale
                        }
                        offset += pan
                        clampOffset()
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { chromeVisible = !chromeVisible },
                        onDoubleTap = { centroid ->
                            val targetScale: Float
                            val targetOffset: Offset
                            if (scale > 1.1f) {
                                targetScale = 1f
                                targetOffset = Offset.Zero
                            } else {
                                val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                                val ratio = VIEWER_DOUBLE_TAP_SCALE / scale
                                targetScale = VIEWER_DOUBLE_TAP_SCALE
                                targetOffset = (centroid - center) * (1f - ratio) + offset * ratio
                            }
                            val startScale = scale
                            val startOffset = offset
                            animJob?.cancel()
                            animJob = scope.launch {
                                animate(
                                    initialValue = 0f,
                                    targetValue = 1f,
                                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                                ) { t, _ ->
                                    scale = startScale + (targetScale - startScale) * t
                                    offset = startOffset + (targetOffset - startOffset) * t
                                }
                            }
                        },
                    )
                },
        ) {
            if (loadFailed) {
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(36.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.chat_viewer_load_failed),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ViewerPillButton(stringResource(R.string.chat_viewer_retry)) {
                            forceReload = true
                            reloadToken += 1
                        }
                        ViewerPillButton(stringResource(R.string.settings_close), onClick = onDismiss)
                    }
                }
            } else {
                Crossfade(
                    targetState = decoded,
                    animationSpec = AppAnim.enterSpec(),
                    label = "viewerImage",
                    modifier = Modifier.fillMaxSize(),
                ) { d ->
                    if (d != null) {
                        val imageModifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val fitScale = rotationFitScale(d.image, containerSize, rotation)
                                scaleX = scale * fitScale
                                scaleY = scale * fitScale
                                rotationZ = rotation
                                translationX = offset.x
                                translationY = offset.y
                            }
                        if (d.gifPath != null) {
                            GifImage(
                                path = d.gifPath,
                                contentDescription = stringResource(R.string.chat_image_preview),
                                modifier = imageModifier,
                                contentScale = ContentScale.Fit,
                            )
                        } else {
                            Image(
                                bitmap = d.image,
                                contentDescription = stringResource(R.string.chat_image_preview),
                                contentScale = ContentScale.Fit,
                                modifier = imageModifier,
                            )
                        }
                    }
                }
                if (loading) {
                    if (decoded == null) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(34.dp),
                        )
                    } else {
                        Box(
                            Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 60.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.42f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    viewerBackdrop.copy(alpha = 0.92f),
                                    viewerBackdrop.copy(alpha = 0.55f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        .statusBarsPadding()
                        .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ViewerRoundButton(
                        icon = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.settings_close),
                        tint = viewerChrome,
                        onClick = onDismiss,
                    )
                    if (showName) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            cur.name,
                            color = viewerChrome,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(max = 420.dp),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (showSwitcher && entries.size > 1) {
                        Row(
                            Modifier
                                .clip(CircleShape)
                                .background(viewerChrome.copy(alpha = 0.10f))
                                .border(1.dp, viewerChrome.copy(alpha = 0.14f), CircleShape)
                                .padding(start = 12.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${idx + 1}/${entries.size}",
                                color = viewerChrome.copy(alpha = 0.92f),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            ViewerRoundButton(
                                icon = Icons.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.chat_viewer_prev),
                                tint = viewerChrome,
                                enabled = idx > 0,
                                onClick = { if (idx > 0) idx -= 1 },
                            )
                            ViewerRoundButton(
                                icon = Icons.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.chat_viewer_next),
                                tint = viewerChrome,
                                enabled = idx < entries.lastIndex,
                                onClick = { if (idx < entries.lastIndex) idx += 1 },
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = chromeVisible && decoded != null && !loadFailed && showActions,
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    viewerBackdrop.copy(alpha = 0.55f),
                                    viewerBackdrop.copy(alpha = 0.92f),
                                ),
                            ),
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    FlowRow(
                        Modifier
                            .clip(CircleShape)
                            .background(viewerChrome.copy(alpha = 0.10f))
                            .border(1.dp, viewerChrome.copy(alpha = 0.15f), CircleShape)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (cur.filePath != null) {
                            ViewerActionButton(
                                labelRes = R.string.chat_viewer_open,
                                tint = viewerChrome,
                                enabled = !actionBusy,
                                onClick = { openLocalMedia(context, cur.filePath, cur.mime.ifBlank { "image/png" }) },
                            ) { c -> ViewerVectorGlyph(ViewerOpenIcon, R.string.chat_viewer_open, c) }
                        }
                        ViewerActionButton(
                            labelRes = R.string.chat_viewer_share,
                            tint = viewerChrome,
                            enabled = !actionBusy,
                            loading = busyAction == ViewerBusyAction.SHARE,
                            onClick = { shareImage() },
                        ) { c -> ViewerVectorGlyph(ViewerShareIcon, R.string.chat_viewer_share, c) }
                        ViewerActionButton(
                            labelRes = R.string.chat_viewer_save,
                            tint = viewerChrome,
                            enabled = !actionBusy,
                            loading = busyAction == ViewerBusyAction.SAVE,
                            onClick = { saveImage() },
                        ) { c -> ViewerVectorGlyph(ViewerSaveIcon, R.string.chat_viewer_save, c) }
                        ViewerActionButton(
                            labelRes = R.string.chat_viewer_rotate,
                            tint = viewerChrome,
                            enabled = !actionBusy,
                            active = (rotationTarget % 360f) != 0f,
                            onClick = { rotateClockwise() },
                        ) { c -> ViewerRotateGlyph(c) }
                        ViewerActionButton(
                            labelRes = R.string.chat_viewer_zoom,
                            tint = viewerChrome,
                            enabled = !actionBusy,
                            active = scale > 1.05f,
                            onClick = { toggleZoom() },
                        ) { c -> ViewerZoomGlyph(c) }
                        ViewerActionButton(
                            labelRes = R.string.chat_viewer_reset,
                            tint = viewerChrome,
                            enabled = !actionBusy,
                            onClick = { resetView() },
                        ) { c -> ViewerResetGlyph(c) }
                    }
                }
            }
        }
    }
}

private enum class ViewerBusyAction { SAVE, SHARE }

@Composable
private fun ViewerRoundButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val fg = if (enabled) tint else tint.copy(alpha = 0.35f)
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.10f))
                .border(1.dp, tint.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = fg,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ViewerPillButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun ViewerActionButton(
    labelRes: Int,
    tint: Color = Color.White,
    enabled: Boolean = true,
    active: Boolean = false,
    loading: Boolean = false,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val fg = if (enabled) tint else tint.copy(alpha = 0.4f)
    Column(
        Modifier
            .clip(CircleShape)
            .background(if (active) tint.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            if (loading) {
                CircularProgressIndicator(
                    color = fg,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                icon(fg)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(labelRes),
            color = fg,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun ViewerVectorGlyph(icon: ImageVector, labelRes: Int, tint: Color) {
    Icon(
        icon,
        contentDescription = stringResource(labelRes),
        tint = tint,
        modifier = Modifier.size(22.dp),
    )
}

@Composable
private fun ViewerRotateGlyph(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val strokeW = size.minDimension * 0.095f
        val stroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val cx = size.width / 2f
        val cy = size.height * 0.52f
        val r = size.minDimension * 0.31f
        drawArc(
            color = tint,
            startAngle = -155f,
            sweepAngle = 275f,
            useCenter = false,
            topLeft = Offset(cx - r, cy - r),
            size = Size(r * 2f, r * 2f),
            style = stroke,
        )
        val rad = Math.toRadians(120.0)
        val endX = cx + r * cos(rad).toFloat()
        val endY = cy + r * sin(rad).toFloat()
        val tangent = Offset(-sin(rad).toFloat(), cos(rad).toFloat())
        val radial = Offset(cos(rad).toFloat(), sin(rad).toFloat())
        val headLen = size.minDimension * 0.24f
        val headHalf = size.minDimension * 0.15f
        val tip = Offset(endX + tangent.x * headLen * 0.55f, endY + tangent.y * headLen * 0.55f)
        val base = Offset(endX - tangent.x * headLen * 0.45f, endY - tangent.y * headLen * 0.45f)
        val p1 = Offset(base.x + radial.x * headHalf, base.y + radial.y * headHalf)
        val p2 = Offset(base.x - radial.x * headHalf, base.y - radial.y * headHalf)
        val head = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(p1.x, p1.y)
            lineTo(p2.x, p2.y)
            close()
        }
        drawPath(head, color = tint)
    }
}

@Composable
private fun ViewerZoomGlyph(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val sw = size.minDimension * 0.095f
        val r = size.minDimension * 0.27f
        val cx = size.width * 0.44f
        val cy = size.height * 0.44f
        drawCircle(color = tint, radius = r, center = Offset(cx, cy), style = Stroke(sw))
        val d = r * 0.7071f
        drawLine(
            color = tint,
            start = Offset(cx + d, cy + d),
            end = Offset(size.width * 0.86f, size.height * 0.86f),
            strokeWidth = sw,
            cap = StrokeCap.Round,
        )
        val plus = r * 0.46f
        drawLine(tint, Offset(cx - plus, cy), Offset(cx + plus, cy), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(cx, cy - plus), Offset(cx, cy + plus), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun ViewerResetGlyph(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val sw = size.minDimension * 0.095f
        val a = size.minDimension * 0.19f
        val b = size.minDimension * 0.81f
        val arm = size.minDimension * 0.24f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            val path = Path().apply {
                moveTo(x + dx * arm, y)
                lineTo(x, y)
                lineTo(x, y + dy * arm)
            }
            drawPath(path, color = tint, style = stroke)
        }
        corner(a, a, 1f, 1f)
        corner(b, a, -1f, 1f)
        corner(b, b, -1f, -1f)
        corner(a, b, 1f, -1f)
    }
}

private data class ViewerDecoded(
    val image: ImageBitmap,
    val lightBackdrop: Boolean,
    val gifPath: String? = null,
)

private fun decodeViewerImage(img: ViewerImage, maxEdge: Int): ViewerDecoded? {
    val raw = when {
        img.dataUrl.isNotBlank() -> decodeDataUrlBitmap(img.dataUrl, maxEdge)
        img.filePath != null -> decodeViewerFileBitmap(img.filePath, maxEdge)
        else -> null
    } ?: return null
    return ViewerDecoded(
        image = raw.asImageBitmap(),
        lightBackdrop = isLightImage(raw),
        gifPath = img.filePath?.takeIf { isGifPath(it, img.mime) },
    )
}

private fun viewerKey(img: ViewerImage): String =
    if (img.dataUrl.isNotBlank()) "data:${img.dataUrl}" else "file:${img.filePath.orEmpty()}"

private class ViewerDecodeCache(private val maxEntries: Int) {
    private val map = object : LinkedHashMap<String, ViewerDecoded>(maxEntries + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ViewerDecoded>?): Boolean =
            size > maxEntries
    }

    fun get(key: String): ViewerDecoded? = map[key]

    fun put(key: String, value: ViewerDecoded) {
        map[key] = value
    }
}

private fun viewerRotationUpright(deg: Float): Float = (deg / 360f).roundToInt() * 360f

private fun rotationFitScale(bitmap: ImageBitmap, container: Size, deg: Float): Float {
    if (container == Size.Zero || bitmap.width <= 0 || bitmap.height <= 0) return 1f
    val fit0 = min(container.width / bitmap.width, container.height / bitmap.height)
    if (fit0 <= 0f) return 1f
    val fw = bitmap.width * fit0
    val fh = bitmap.height * fit0
    val rad = Math.toRadians((deg % 360f).toDouble())
    val c = abs(cos(rad)).toFloat()
    val s = abs(sin(rad)).toFloat()
    val boxW = fw * c + fh * s
    val boxH = fw * s + fh * c
    if (boxW <= 0f || boxH <= 0f) return 1f
    return min(container.width / boxW, container.height / boxH)
}

private fun isLightImage(bitmap: AndroidBitmap): Boolean {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return false
    val step = (min(w, h) / 24).coerceAtLeast(1)
    var sum = 0.0
    var count = 0
    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val p = bitmap.getPixel(x, y)
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            sum += 0.2126 * r + 0.7152 * g + 0.0722 * b
            count++
            x += step
        }
        y += step
    }
    if (count == 0) return false
    return sum / count / 255.0 >= 0.58
}

private fun viewerSaveName(name: String, mime: String): String {
    val base = name.substringAfterLast('/').replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(60)
    val cleaned = base.ifEmpty { "image" }
    return if (cleaned.contains('.')) cleaned else "$cleaned.${viewerMimeExtension(mime)}"
}

private fun viewerMimeExtension(mime: String): String = when (mime.substringAfter('/', "").lowercase()) {
    "jpeg" -> "jpg"
    "png" -> "png"
    "webp" -> "webp"
    "gif" -> "gif"
    "bmp" -> "bmp"
    else -> "png"
}

private fun decodeViewerFileBitmap(path: String, maxEdge: Int): android.graphics.Bitmap? {
    return try {
        if (maxEdge <= 0) return BitmapFactory.decodeFile(path)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return BitmapFactory.decodeFile(path)
        var sample = 1
        while (bounds.outWidth / sample > maxEdge || bounds.outHeight / sample > maxEdge) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (e: Exception) {
        null
    }
}

private val ViewerSaveIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Download") {
        materialPath {
            moveTo(19f, 9f)
            horizontalLineToRelative(-4f)
            verticalLineTo(3f)
            horizontalLineTo(9f)
            verticalLineToRelative(6f)
            horizontalLineTo(5f)
            lineToRelative(7f, 7f)
            lineToRelative(7f, -7f)
            close()
            moveTo(5f, 18f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(14f)
            verticalLineToRelative(-2f)
            horizontalLineTo(5f)
            close()
        }
    }
}

private val ViewerShareIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Share") {
        materialPath {
            moveTo(18f, 16.08f)
            curveToRelative(-0.76f, 0f, -1.44f, 0.3f, -1.96f, 0.77f)
            lineTo(8.91f, 12.7f)
            curveToRelative(0.05f, -0.23f, 0.09f, -0.46f, 0.09f, -0.7f)
            reflectiveCurveToRelative(-0.04f, -0.47f, -0.09f, -0.7f)
            lineToRelative(7.05f, -4.11f)
            curveToRelative(0.54f, 0.5f, 1.25f, 0.81f, 2.04f, 0.81f)
            curveToRelative(1.66f, 0f, 3f, -1.34f, 3f, -3f)
            reflectiveCurveToRelative(-1.34f, -3f, -3f, -3f)
            reflectiveCurveToRelative(-3f, 1.34f, -3f, 3f)
            curveToRelative(0f, 0.24f, 0.04f, 0.47f, 0.09f, 0.7f)
            lineTo(8.04f, 9.81f)
            curveTo(7.5f, 9.31f, 6.79f, 9f, 6f, 9f)
            curveToRelative(-1.66f, 0f, -3f, 1.34f, -3f, 3f)
            reflectiveCurveToRelative(1.34f, 3f, 3f, 3f)
            curveToRelative(0.79f, 0f, 1.5f, -0.31f, 2.04f, -0.81f)
            lineToRelative(7.12f, 4.16f)
            curveToRelative(-0.05f, 0.21f, -0.08f, 0.43f, -0.08f, 0.65f)
            curveToRelative(0f, 1.61f, 1.31f, 2.92f, 2.92f, 2.92f)
            curveToRelative(1.61f, 0f, 2.92f, -1.31f, 2.92f, -2.92f)
            reflectiveCurveToRelative(-1.31f, -2.92f, -2.92f, -2.92f)
            close()
        }
    }
}

private val ViewerOpenIcon: ImageVector by lazy {
    materialIcon(name = "Filled.OpenInNew") {
        materialPath {
            moveTo(19f, 19f)
            lineTo(5f, 19f)
            lineTo(5f, 5f)
            horizontalLineToRelative(7f)
            verticalLineTo(3f)
            horizontalLineTo(5f)
            curveToRelative(-1.11f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 2f, 2f)
            horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineToRelative(-7f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(7f)
            close()
            moveTo(14f, 3f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(3.59f)
            lineToRelative(-9.83f, 9.83f)
            lineToRelative(1.41f, 1.41f)
            lineTo(19f, 6.41f)
            verticalLineTo(10f)
            horizontalLineToRelative(2f)
            verticalLineTo(3f)
            horizontalLineToRelative(-7f)
            close()
        }
    }
}
