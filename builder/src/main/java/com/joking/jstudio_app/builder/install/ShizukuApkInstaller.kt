package com.joking.jstudio_app.builder.install

import android.content.Context
import com.joking.jstudio_app.core.DeviceResult
import com.joking.jstudio_app.core.ShellResult
import com.joking.jstudio_app.core.localizedText
import com.joking.jstudio_app.device.root.ShizukuShell
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ShizukuApkInstaller {

    suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        ShizukuShell.binderAlive() && ShizukuShell.hasPermission()
    }

    suspend fun install(context: Context, apk: File, onLine: ((String) -> Unit)? = null): InstallResult {
        if (!isAvailable()) {
            return InstallResult.Unsupported(
                localizedText(
                    "Shizuku 服务不可用或未授予权限",
                    "Shizuku is unavailable or permission was not granted.",
                ),
            )
        }
        if (!apk.isFile) {
            return InstallResult.Failure(localizedText("安装包不存在", "The APK file does not exist."))
        }
        val staged = stageApk(context, apk)
            ?: return InstallResult.Failure(
                localizedText("无法准备静默安装文件", "Failed to prepare the file for silent install."),
            )
        try {
            val size = staged.length()
            val splitName = apk.name.ifBlank { "base.apk" }

            val create = ShizukuShell.exec("pm install-create -r")
            (create as? DeviceResult.Success)?.value?.let { onLine?.invoke(it.stdout) }
            create.nonSuccess()?.let { return it }
            val createShell = (create as DeviceResult.Success).value
            val sessionId = PmInstallParser.parseSessionId(createShell.stdout + createShell.stderr)
                ?: return InstallResult.Failure(
                    localizedText("无法创建安装会话", "Failed to create an install session."),
                )

            val write = ShizukuShell.exec(
                "cat \"${staged.absolutePath}\" | pm install-write -S $size $sessionId \"$splitName\"",
            )
            (write as? DeviceResult.Success)?.value?.let { onLine?.invoke(it.stdout) }
            write.nonSuccess()?.let {
                abandon(sessionId)
                return it
            }
            val writeShell = (write as DeviceResult.Success).value
            if (!PmInstallParser.isSuccess(writeShell.stdout + writeShell.stderr)) {
                abandon(sessionId)
                return InstallResult.Failure(
                    localizedText("静默安装写入失败", "Silent install write failed."),
                )
            }

            val commit = ShizukuShell.exec("pm install-commit $sessionId")
            (commit as? DeviceResult.Success)?.value?.let { onLine?.invoke(it.stdout) }
            commit.nonSuccess()?.let {
                abandon(sessionId)
                return it
            }
            val commitShell = (commit as DeviceResult.Success).value
            return if (PmInstallParser.isSuccess(commitShell.stdout + commitShell.stderr)) {
                InstallResult.Success(localizedText("已通过 Shizuku 静默安装", "Installed silently via Shizuku."))
            } else {
                abandon(sessionId)
                InstallResult.Failure(localizedText("静默安装失败", "Silent install failed."))
            }
        } finally {
            runCatching { staged.delete() }
        }
    }

    private fun DeviceResult<ShellResult>.nonSuccess(): InstallResult? = when (this) {
        is DeviceResult.Success -> null
        is DeviceResult.Unsupported -> InstallResult.Unsupported(reason)
        is DeviceResult.SessionExpired -> InstallResult.Unsupported(reason)
        is DeviceResult.Failure -> InstallResult.Failure(reason, retryable)
    }

    private suspend fun abandon(sessionId: Int) {
        runCatching { ShizukuShell.exec("pm install-abandon $sessionId") }
    }

    private suspend fun stageApk(context: Context, apk: File): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.getExternalFilesDir(null), "builder-install").apply { mkdirs() }
            val target = File(dir, "${System.currentTimeMillis()}-${apk.name.ifBlank { "base.apk" }}")
            apk.inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
            target
        }.getOrNull()
    }
}

object PmInstallParser {

    private val SESSION_ID_REGEX = Regex("""\[(\d+)]""")
    private val CREATED_SESSION_REGEX = Regex("""install session \[(\d+)]""")

    fun parseSessionId(output: String): Int? {
        if (output.isBlank()) return null
        val match = CREATED_SESSION_REGEX.find(output) ?: SESSION_ID_REGEX.find(output)
        return match?.groupValues?.get(1)?.toIntOrNull()
    }

    fun isSuccess(output: String): Boolean = output.contains("Success", ignoreCase = true)
}
