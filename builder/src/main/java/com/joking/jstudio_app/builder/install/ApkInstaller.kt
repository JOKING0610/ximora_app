package com.joking.jstudio_app.builder.install

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.joking.jstudio_app.core.localizedText
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

enum class InstallMode { STANDARD, SILENT }

sealed interface InstallResult {
    data class Success(val message: String = "") : InstallResult

    data class NeedsPermission(val message: String) : InstallResult

    data class Failure(val message: String, val retryable: Boolean = false) : InstallResult

    data class Unsupported(val reason: String) : InstallResult
}

object ApkInstaller {

    private const val ACTION_INSTALL_COMMIT = "com.joking.jstudio_app.builder.install.ACTION_INSTALL_COMMIT"

    fun canInstall(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    private fun installStatusName(status: Int): String = when (status) {
        -1 -> "INVALID_URI"
        -2 -> "NO_SPACE"
        -3 -> "ALREADY_INSTALLED"
        -4 -> "UPDATE_INCOMPATIBLE（签名不一致）"
        -5 -> "SHARED_USER_INCOMPATIBLE"
        -6 -> "MISSING_SHARED_LIBRARY"
        -7 -> "DUPLICATE_PERMISSION"
        -8 -> "NO_SHARED_USER"
        -9 -> "DUPLICATE_PACKAGE"
        -10 -> "NO_KEY"
        -11 -> "INVALID_APK"
        -12 -> "INVALID_URI"
        -13 -> "MISSING_ANDROID_PACKAGE_NAME"
        -14 -> "MISSING_SPLIT"
        -15 -> "NO_MATCHING_SPLIT"
        -16 -> "ABORTED"
        -17 -> "CONTAINER_UNAVAILABLE"
        -1000 -> "VERSION_DOWNGRADE"
        -1001 -> "PERMISSION_NOT_GRANTED"
        -1002 -> "INVALID_INSTALL_LOCATION"
        -1003 -> "MEDIA_UNAVAILABLE"
        -1004 -> "SPLIT_REQUIRED"
        -1005 -> "ABORTED（用户取消）"
        -1006 -> "CONFIGURATION_CHANGE"
        -1007 -> "LOCALE_CHANGED"
        -1008 -> "TOUCHED"
        else -> "FAILED($status)"
    }

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    suspend fun install(context: Context, apk: File, packageName: String? = null): InstallResult {
        val appContext = context.applicationContext
        if (!canInstall(appContext)) {
            return InstallResult.NeedsPermission(
                localizedText(
                    "请在系统设置中允许本应用安装未知应用",
                    "Allow this app to install unknown apps in system settings.",
                ),
            )
        }
        if (!apk.isFile) {
            return InstallResult.Failure(localizedText("安装包不存在", "The APK file does not exist."))
        }

        val installer = appContext.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { setInstallLocation(PackageInfo.INSTALL_LOCATION_AUTO) }
            }
        }
        val sessionId = runCatching { installer.createSession(params) }.getOrElse { error ->
            return InstallResult.Failure(
                localizedText("无法创建安装会话：${error.message}", "Failed to create install session: ${error.message}"),
            )
        }
        val session = runCatching { installer.openSession(sessionId) }.getOrElse { error ->
            runCatching { installer.abandonSession(sessionId) }
            return InstallResult.Failure(
                localizedText("无法打开安装会话：${error.message}", "Failed to open install session: ${error.message}"),
            )
        }
        val splitName = apk.name.ifBlank { "base.apk" }
        try {
            session.openWrite(splitName, 0L, apk.length()).use { output ->
                apk.inputStream().use { input -> input.copyTo(output) }
                session.fsync(output)
            }
        } catch (error: Exception) {
            runCatching { session.abandon() }
            return InstallResult.Failure(
                localizedText("写入安装包失败：${error.message}", "Failed to write the APK: ${error.message}"),
            )
        }

        return suspendCancellableCoroutine { cont ->
            val action = ACTION_INSTALL_COMMIT
            val settled = AtomicBoolean(false)
            lateinit var receiver: BroadcastReceiver

            fun settle(result: InstallResult) {
                if (!settled.compareAndSet(false, true)) return
                runCatching { appContext.unregisterReceiver(receiver) }
                if (cont.isActive) cont.resume(result)
            }

            receiver = object : BroadcastReceiver() {
                override fun onReceive(receiverContext: Context?, intent: Intent?) {
                    if (intent == null) return
                    if (intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != sessionId) return
                    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                    val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                    when (status) {
                        PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                            val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                            if (confirm != null) {
                                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { appContext.startActivity(confirm) }
                            }
                        }

                        PackageInstaller.STATUS_SUCCESS -> settle(
                            InstallResult.Success(
                                localizedText("安装成功", "Installed successfully."),
                            ),
                        )

                        else -> {
                            val codeName = installStatusName(status)
                            val detail = if (statusMessage.isBlank()) codeName else "$codeName — $statusMessage"
                            settle(
                                InstallResult.Failure(
                                    localizedText(
                                        "安装失败（$detail）",
                                        "Install failed ($detail).",
                                    ),
                                ),
                            )
                        }
                    }
                }
            }

            ContextCompat.registerReceiver(
                appContext,
                receiver,
                IntentFilter(action),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            cont.invokeOnCancellation { runCatching { appContext.unregisterReceiver(receiver) } }

            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(
                appContext,
                sessionId,
                Intent(action).setPackage(appContext.packageName),
                flags,
            )
            runCatching { session.commit(pendingIntent.intentSender) }.onFailure { error ->
                settle(
                    InstallResult.Failure(
                        localizedText("提交安装失败：${error.message}", "Failed to commit the install: ${error.message}"),
                    ),
                )
            }
        }
    }
}
