package com.joking.jstudio_app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.joking.jstudio_app.ui.ToolCameraActivity
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

object ToolCameraBridge {

    const val EXTRA_FRONT = "camera_front"
    const val EXTRA_OUTPUT_URI = "camera_output_uri"

    private val pending = AtomicReference<CompletableDeferred<Uri?>?>(null)

    suspend fun capture(context: Context, front: Boolean, outputUri: Uri): Uri? {
        val deferred = CompletableDeferred<Uri?>()
        if (!pending.compareAndSet(null, deferred)) return null
        val started = runCatching {
            context.startActivity(
                Intent(context, ToolCameraActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(EXTRA_FRONT, front)
                    .putExtra(EXTRA_OUTPUT_URI, outputUri),
            )
        }.isSuccess
        if (!started) {
            pending.set(null)
            return null
        }
        return try {
            withTimeoutOrNull(120_000L) { deferred.await() }
        } finally {
            pending.set(null)
        }
    }

    fun deliver(uri: Uri?) {
        pending.getAndSet(null)?.complete(uri)
    }
}
