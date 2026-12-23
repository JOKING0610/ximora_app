package com.joking.jstudio_app.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import android.widget.ImageView
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal fun isGifPath(path: String?, mime: String = ""): Boolean =
    path?.substringAfterLast('.', "")?.equals("gif", ignoreCase = true) == true ||
        mime.equals("image/gif", ignoreCase = true)

@Composable
internal fun GifImage(
    path: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
) {
    val context = LocalContext.current
    val drawable by produceState<Drawable?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) { decodeLocalDrawable(context, path) }
    }
    DisposableEffect(drawable) {
        onDispose { (drawable as? AnimatedImageDrawable)?.stop() }
    }
    val intrinsicRatio = drawable?.let { d ->
        val w = d.intrinsicWidth
        val h = d.intrinsicHeight
        if (w > 0 && h > 0) w.toFloat() / h.toFloat() else null
    }
    AndroidView(
        modifier = if (intrinsicRatio != null) modifier.aspectRatio(intrinsicRatio) else modifier,
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = contentScale.toImageViewScaleType()
                setContentDescription(contentDescription)
            }
        },
        update = { iv ->
            if (iv.drawable !== drawable) {
                iv.setImageDrawable(drawable)
                (drawable as? AnimatedImageDrawable)?.start()
            }
        },
    )
}

private fun ContentScale.toImageViewScaleType(): ImageView.ScaleType = when {
    this == ContentScale.Crop -> ImageView.ScaleType.CENTER_CROP
    this == ContentScale.FillBounds -> ImageView.ScaleType.FIT_XY
    this == ContentScale.FillHeight || this == ContentScale.FillWidth -> ImageView.ScaleType.CENTER_CROP
    this == ContentScale.None -> ImageView.ScaleType.CENTER
    this == ContentScale.Inside -> ImageView.ScaleType.CENTER_INSIDE
    else -> ImageView.ScaleType.FIT_CENTER
}

private fun decodeLocalDrawable(context: Context, path: String): Drawable? {
    val file = File(path)
    if (!file.isFile) return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val animated = runCatching {
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)).also { d ->
                (d as? AnimatedImageDrawable)?.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            }
        }.getOrNull()
        if (animated != null) return animated
    }
    runCatching { Movie.decodeFile(path) }.getOrNull()?.let {
        return MovieDrawable(it)
    }
    return runCatching {
        BitmapFactory.decodeFile(path)?.let { BitmapDrawable(context.resources, it) }
    }.getOrNull()
}

private class MovieDrawable(private val movie: Movie) : Drawable() {
    private val startMs = SystemClock.uptimeMillis()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    override fun getIntrinsicWidth(): Int = movie.width()

    override fun getIntrinsicHeight(): Int = movie.height()

    override fun draw(canvas: Canvas) {
        val duration = movie.duration()
        val t = if (duration > 0) {
            ((SystemClock.uptimeMillis() - startMs) % duration).toInt()
        } else 0
        movie.setTime(t)
        val b = bounds
        if (b.isEmpty) return
        val sx = b.width().toFloat() / movie.width().coerceAtLeast(1)
        val sy = b.height().toFloat() / movie.height().coerceAtLeast(1)
        val save = canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.scale(sx, sy)
        movie.draw(canvas, 0f, 0f, paint)
        canvas.restoreToCount(save)
        if (duration > 0 && isVisible) invalidateSelf()
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun isStateful(): Boolean = false
}
