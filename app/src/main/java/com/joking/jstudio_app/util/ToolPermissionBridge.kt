package com.joking.jstudio_app.util

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.joking.jstudio_app.ui.ToolPermissionActivity
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

object ToolPermissionBridge {

    const val EXTRA_PERMISSIONS = "tool_permissions"

    private val pending = AtomicReference<CompletableDeferred<Boolean>?>(null)

    suspend fun ensure(context: Context, permissions: List<String>): Boolean {
        val missing = permissions.distinct().filter { permission ->
            ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) return true
        val deferred = CompletableDeferred<Boolean>()
        if (!pending.compareAndSet(null, deferred)) return false
        val started = runCatching {
            context.startActivity(
                Intent(context, ToolPermissionActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(EXTRA_PERMISSIONS, missing.toTypedArray()),
            )
        }.isSuccess
        if (!started) {
            pending.set(null)
            return false
        }
        return try {
            withTimeoutOrNull(60_000L) { deferred.await() } ?: false
        } finally {
            pending.set(null)
        }
    }

    fun deliver(granted: Boolean) {
        pending.getAndSet(null)?.complete(granted)
    }

    val LOCATION = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    val CALENDAR_READ = listOf(Manifest.permission.READ_CALENDAR)
    val CALENDAR_WRITE = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    val CONTACTS_READ = listOf(Manifest.permission.READ_CONTACTS)
    val CONTACTS_WRITE = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    val SMS_READ = listOf(Manifest.permission.READ_SMS)
    val SMS_SEND = listOf(Manifest.permission.SEND_SMS)
    val CALL = listOf(Manifest.permission.CALL_PHONE)
    val CALL_LOG = listOf(Manifest.permission.READ_CALL_LOG)
    val MICROPHONE = listOf(Manifest.permission.RECORD_AUDIO)
}
