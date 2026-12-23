package com.joking.jstudio_app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.joking.jstudio_app.ui.ToolFilePickerActivity
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

object ToolFilePickerBridge {

    const val EXTRA_KIND = "picker_kind"
    const val EXTRA_MULTIPLE = "picker_multiple"

    private val pending = AtomicReference<CompletableDeferred<List<Uri>>?>(null)

    suspend fun pick(context: Context, kind: String, multiple: Boolean): List<Uri> {
        val deferred = CompletableDeferred<List<Uri>>()
        if (!pending.compareAndSet(null, deferred)) return emptyList()
        val started = runCatching {
            context.startActivity(
                Intent(context, ToolFilePickerActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(EXTRA_KIND, kind)
                    .putExtra(EXTRA_MULTIPLE, multiple),
            )
        }.isSuccess
        if (!started) {
            pending.set(null)
            return emptyList()
        }
        return try {
            withTimeoutOrNull(120_000L) { deferred.await() } ?: emptyList()
        } finally {
            pending.set(null)
        }
    }

    fun deliver(uris: List<Uri>) {
        pending.getAndSet(null)?.complete(uris)
    }
}
