package com.joking.jstudio_app.ui

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.SurfaceTexture
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private val VIDEO_EXTENSIONS = setOf("mp4", "mov", "m4v", "webm", "3gp", "3g2", "mkv", "avi")

fun isVideoFile(path: String): Boolean =
    path.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS

fun isGifFile(path: String): Boolean {
    val ext = path.substringAfterLast('.', "").lowercase()
    return ext in setOf("gif", "heic", "heif")
}

fun isDynamicBackground(path: String): Boolean = isVideoFile(path) || isGifFile(path)

internal fun extractVideoThumbnail(context: Context, videoPath: String): String? {
    return try {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(videoPath)
        val bitmap = retriever.frameAtTime ?: run {
            retriever.release()
            return null
        }
        val thumbDir = File(context.filesDir, "video_thumbnails").apply { mkdirs() }
        val out = File(thumbDir, "thumb_${File(videoPath).name}.png")
        out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
        bitmap.recycle()
        retriever.release()
        out.absolutePath
    } catch (e: Exception) {
        null
    }
}

internal fun probeDynamicIntrinsicSize(path: String): IntSize {
    return try {
        if (isVideoFile(path)) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(path)
                var w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
                var h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
                if (rotation % 180 != 0) {
                    val t = w
                    w = h
                    h = t
                }
                if (w > 0 && h > 0) IntSize(w, h) else IntSize.Zero
            } finally {
                retriever.release()
            }
        } else {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, options)
            if (options.outWidth > 0 && options.outHeight > 0) {
                IntSize(options.outWidth, options.outHeight)
            } else {
                IntSize.Zero
            }
        }
    } catch (e: Exception) {
        IntSize.Zero
    }
}

@Composable
fun DynamicBackgroundLayer(
    path: String,
    opacity: Float,
    dim: Float,
    volume: Float = 0f,
    offsetX: Float = 0f,
    offsetY: Float = 0f,
    scale: Float = 1f,
    rotation: Int = 0,
    mirrorH: Boolean = false,
    mirrorV: Boolean = false,
    modifier: Modifier = Modifier,
    onIntrinsicSize: (IntSize) -> Unit = {},
) {
    var intrinsic by remember(path) { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(path) {
        val size = withContext(Dispatchers.IO) { probeDynamicIntrinsicSize(path) }
        intrinsic = size
        onIntrinsicSize(size)
    }
    Box(modifier = modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().clipToBounds()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .dynamicMediaCropLayout(intrinsic, scale, rotation, offsetX, offsetY),
            ) {
                if (isVideoFile(path)) {
                    VideoBackgroundView(
                        path = path,
                        opacity = opacity,
                        volume = volume,
                        rotation = rotation,
                        mirrorH = mirrorH,
                        mirrorV = mirrorV,
                    )
                } else if (isGifFile(path)) {
                    GifBackgroundView(
                        path = path,
                        opacity = opacity,
                        rotation = rotation,
                        mirrorH = mirrorH,
                        mirrorV = mirrorV,
                    )
                }
            }
        }
        if (dim > 0f) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
        }
    }
}

private fun Modifier.dynamicMediaCropLayout(
    intrinsic: IntSize,
    scale: Float,
    rotation: Int,
    offsetX: Float,
    offsetY: Float,
): Modifier = layout { measurable, constraints ->
    val placement = mediaPlacement(
        constraints.maxWidth.toFloat(),
        constraints.maxHeight.toFloat(),
        intrinsic,
        scale,
        rotation,
    )
    if (placement == null) {
        val placeable = measurable.measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
    } else {
        val panX = offsetX.coerceIn(-1f, 1f) * placement.panHalfX
        val panY = offsetY.coerceIn(-1f, 1f) * placement.panHalfY
        val placeable = measurable.measure(Constraints.fixed(placement.width, placement.height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(
                (placement.left + panX).roundToInt(),
                (placement.top + panY).roundToInt(),
            )
        }
    }
}

@Composable
private fun VideoBackgroundView(
    path: String,
    opacity: Float,
    volume: Float,
    rotation: Int,
    mirrorH: Boolean,
    mirrorV: Boolean,
) {
    AndroidView(
        factory = { ctx -> VideoTextureView(ctx) },
        update = { view ->
            view.setSource(path)
            view.setPlaybackVolume(volume)
            view.setMediaTransform(rotation, mirrorH, mirrorV)
            view.alpha = opacity.coerceIn(0f, 1f)
        },
        modifier = Modifier.fillMaxSize(),
    )
}

private class VideoTextureView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private var sourcePath: String? = null
    private var player: MediaPlayer? = null
    private var volume = 0f
    private var windowVisible = true

    init {
        surfaceTextureListener = this
    }

    fun setSource(path: String) {
        if (path == sourcePath) return
        sourcePath = path
        releasePlayer()
        prepareIfPossible()
    }

    fun setPlaybackVolume(value: Float) {
        volume = value.coerceIn(0f, 1f)
        player?.runCatching { setVolume(volume, volume) }
    }

    fun setMediaTransform(rotationQuarter: Int, mirrorH: Boolean, mirrorV: Boolean) {
        rotation = rotationQuarter * 90f
        scaleX = if (mirrorH) -1f else 1f
        scaleY = if (mirrorV) -1f else 1f
    }

    private fun prepareIfPossible() {
        val texture = surfaceTexture ?: return
        val path = sourcePath ?: return
        if (player != null) return
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setDataSource(path)
            mp.setSurface(Surface(texture))
            mp.isLooping = true
            mp.setVolume(volume, volume)
            mp.setOnPreparedListener { prepared ->
                if (player === prepared && windowVisible) prepared.start()
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            runCatching { mp.release() }
            player = null
        }
    }

    private fun releasePlayer() {
        val mp = player ?: return
        player = null
        runCatching { if (mp.isPlaying) mp.stop() }
        runCatching { mp.release() }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        windowVisible = visibility == View.VISIBLE
        if (windowVisible) resumePlayback() else pausePlayback()
    }

    private fun pausePlayback() {
        player?.runCatching { if (isPlaying) pause() }
    }

    private fun resumePlayback() {
        player?.runCatching { if (!isPlaying) start() }
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        prepareIfPossible()
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        releasePlayer()
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
}

private class GifImageView(context: Context) : ImageView(context) {
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        val anim = drawable as? AnimatedImageDrawable ?: return
        if (visibility == View.VISIBLE) anim.start() else anim.stop()
    }
}

@Composable
private fun GifBackgroundView(
    path: String,
    opacity: Float,
    rotation: Int,
    mirrorH: Boolean,
    mirrorV: Boolean,
) {
    val context = LocalContext.current
    val imageView = remember {
        GifImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    }

    LaunchedEffect(path) {
        val drawable = withContext(Dispatchers.IO) { decodeBackgroundDrawable(context.resources, path) }
        imageView.setImageDrawable(drawable)
        (drawable as? AnimatedImageDrawable)?.start()
    }

    DisposableEffect(imageView) {
        onDispose { imageView.setImageDrawable(null) }
    }

    AndroidView(
        factory = { imageView },
        update = { view ->
            view.rotation = rotation * 90f
            view.scaleX = if (mirrorH) -1f else 1f
            view.scaleY = if (mirrorV) -1f else 1f
            view.alpha = opacity.coerceIn(0f, 1f)
        },
        modifier = Modifier.fillMaxSize(),
    )
}

private fun decodeBackgroundDrawable(resources: Resources, path: String): Drawable? {
    val file = File(path)
    val animated = if (Build.VERSION.SDK_INT >= 28) {
        runCatching {
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) as? AnimatedImageDrawable
        }.getOrNull()
    } else {
        null
    }
    if (animated != null) return animated
    return runCatching {
        BitmapFactory.decodeFile(file.absolutePath)?.let { BitmapDrawable(resources, it) }
    }.getOrNull()
}