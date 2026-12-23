package com.joking.jstudio_app.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.joking.jstudio_app.R
import com.joking.jstudio_app.device.root.ShizukuShell
import com.joking.jstudio_app.service.StarAccessibilityService
import com.joking.jstudio_app.service.StarNotificationListenerService

enum class PermissionState { GRANTED, NOT_GRANTED, NOT_INSTALLED, RUNTIME, NOT_AVAILABLE }

enum class AppPermission(
    val nameRes: Int,
    val descRes: Int,
    private val minSdk: Int = 1,
    private val maxSdk: Int = Int.MAX_VALUE,
    private val check: (Context) -> PermissionState,
    private val jump: (Context) -> Intent? = { null },
) {
    NOTIFICATION(
        nameRes = R.string.perm_notification_name,
        descRes = R.string.perm_notification_desc,
        minSdk = Build.VERSION_CODES.TIRAMISU,
        check = { ctx ->
            val granted = ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) PermissionState.GRANTED else PermissionState.NOT_GRANTED
        },
        jump = { ctx ->
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
    ),

    STORAGE(
        nameRes = R.string.perm_storage_name,
        descRes = R.string.perm_storage_desc,
        maxSdk = Build.VERSION_CODES.S_V2,
        check = { ctx ->
            if (PermissionManager.hasStoragePermission(ctx)) PermissionState.GRANTED
            else PermissionState.NOT_GRANTED
        },
        jump = { ctx -> appDetailsIntent(ctx) },
    ),

    ACCESSIBILITY(
        nameRes = R.string.perm_accessibility_name,
        descRes = R.string.perm_accessibility_desc,
        check = { ctx ->
            if (isAccessibilityEnabled(ctx)) PermissionState.GRANTED else PermissionState.NOT_GRANTED
        },
        jump = {
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
    ),

    NOTIFICATION_LISTENER(
        nameRes = R.string.perm_notification_listener_name,
        descRes = R.string.perm_notification_listener_desc,
        check = { ctx ->
            if (StarNotificationListenerService.permissionGranted(ctx)) PermissionState.GRANTED
            else PermissionState.NOT_GRANTED
        },
        jump = {
            Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
    ),

    OVERLAY(
        nameRes = R.string.perm_overlay_name,
        descRes = R.string.perm_overlay_desc,
        check = { ctx ->
            if (Settings.canDrawOverlays(ctx)) PermissionState.GRANTED else PermissionState.NOT_GRANTED
        },
        jump = { ctx ->
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${ctx.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
    ),

    BATTERY(
        nameRes = R.string.perm_battery_name,
        descRes = R.string.perm_battery_desc,
        minSdk = Build.VERSION_CODES.M,
        check = { ctx ->
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
                PermissionState.GRANTED
            } else {
                PermissionState.NOT_GRANTED
            }
        },
        jump = { ctx ->
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${ctx.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
    ),

    SHIZUKU(
        nameRes = R.string.perm_shizuku_name,
        descRes = R.string.perm_shizuku_desc,
        check = { ctx ->
            when {
                !shizukuInstalled(ctx) -> PermissionState.NOT_INSTALLED
                ShizukuShell.binderAlive() && ShizukuShell.hasPermission() -> PermissionState.GRANTED
                else -> PermissionState.NOT_GRANTED
            }
        },
        jump = { ctx ->
            val pkg = if (
                ctx.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) != null
            ) SHIZUKU_PACKAGE else SHIZUKU_PACKAGE_LEGACY
            ctx.packageManager.getLaunchIntentForPackage(pkg)
        },
    ),

    PROJECTION(
        nameRes = R.string.perm_projection_name,
        descRes = R.string.perm_projection_desc,
        check = { PermissionState.RUNTIME },
    ),
    ;

    fun state(context: Context): PermissionState = check(context)

    fun jumpIntent(context: Context): Intent? =
        if (supported()) jump(context) else null

    fun supported(): Boolean = Build.VERSION.SDK_INT in minSdk..maxSdk

    companion object {
        private const val SHIZUKU_PACKAGE = "moe.shizuku.manager"
        private const val SHIZUKU_PACKAGE_LEGACY = "moe.shizuku.privileged.api"

        fun visible(): List<AppPermission> = entries.filter { it.supported() }

        private fun appDetailsIntent(context: Context): Intent =
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        private fun isAccessibilityEnabled(context: Context): Boolean {
            if (StarAccessibilityService.instance != null) return true
            val enabled = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                )
            }.getOrNull().orEmpty()
            if (enabled.isBlank()) return false
            val pkg = context.packageName
            return enabled.split(':').any { entry ->
                entry.startsWith("$pkg/") && entry.contains("AccessibilityService", ignoreCase = true)
            }
        }

        private fun shizukuInstalled(context: Context): Boolean =
            runCatching {
                context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) != null ||
                    context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE_LEGACY) != null
            }.getOrDefault(false)
    }
}
