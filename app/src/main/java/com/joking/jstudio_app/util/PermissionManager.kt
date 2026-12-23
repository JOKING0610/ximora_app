package com.joking.jstudio_app.util

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import java.lang.ref.WeakReference

object PermissionManager {

    private const val REQ_STORAGE = 2001

    @Volatile
    private var activityRef: WeakReference<Activity>? = null

    private val lock = Any()
    private val pending = mutableListOf<CancellableStorageContinuation>()
    private var requesting = false

    private class CancellableStorageContinuation(val cont: kotlin.coroutines.Continuation<Boolean>) {
        var done = false
    }

    fun register(activity: Activity) {
        activityRef = WeakReference(activity)
    }

    fun hasStoragePermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            isAllFilesAccess()
        } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            granted(context, Manifest.permission.READ_EXTERNAL_STORAGE) &&
                granted(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            granted(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun isAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

    suspend fun ensureStoragePermission(context: Context): Boolean {
        if (hasStoragePermission(context)) return true
        return suspendCancellableCoroutine { cont ->
            synchronized(lock) {
                val p = CancellableStorageContinuation(cont)
                pending.add(p)
                cont.invokeOnCancellation {
                    synchronized(lock) {
                        p.done = true
                        pending.remove(p)
                    }
                }
                maybeRequest(context)
            }
        }
    }

    fun onRequestPermissionsResult(requestCode: Int, grantResults: IntArray?) {
        if (requestCode != REQ_STORAGE) return
        val granted = grantResults?.isNotEmpty() == true &&
            grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        synchronized(lock) {
            requesting = false
            val list = pending.toList()
            pending.clear()
            list.forEach { p ->
                if (!p.done) {
                    p.done = true
                    p.cont.resume(granted)
                }
            }
        }
    }

    private fun maybeRequest(context: Context) {
        if (requesting) return
        val act = activityRef?.get() ?: (context as? Activity) ?: return
        requesting = true
        act.runOnUiThread {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                requestAllFilesAccess(act)
            } else {
                act.requestPermissions(permissionsFor(context), REQ_STORAGE)
            }
        }
    }

    private fun requestAllFilesAccess(act: Activity) {
        val app = act.application
        val watcher = object : android.app.Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                if (activity.packageName != app.packageName) return
                app.unregisterActivityLifecycleCallbacks(this)
                finishAll(Environment.isExternalStorageManager())
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        }
        app.registerActivityLifecycleCallbacks(watcher)
        val launched = runCatching {
            act.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${act.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess || runCatching {
            act.startActivity(
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
        if (!launched) {
            app.unregisterActivityLifecycleCallbacks(watcher)
            finishAll(false)
        }
    }

    private fun finishAll(granted: Boolean) {
        synchronized(lock) {
            requesting = false
            val list = pending.toList()
            pending.clear()
            list.forEach { p ->
                if (!p.done) {
                    p.done = true
                    p.cont.resume(granted)
                }
            }
        }
    }

    private fun permissionsFor(context: Context): Array<String> {
        return if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            )
        }
    }
}
