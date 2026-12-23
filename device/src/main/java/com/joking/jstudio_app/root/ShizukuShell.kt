package com.joking.jstudio_app.device.root

import android.content.pm.PackageManager
import com.joking.jstudio_app.core.AgentLog
import com.joking.jstudio_app.core.DeviceResult
import com.joking.jstudio_app.core.ShellResult
import com.joking.jstudio_app.core.localizedText
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

object ShizukuShell {

    private const val REQUEST_CODE = 72
    private const val DEFAULT_TIMEOUT_MS = 15_000L
    private const val MAX_OUTPUT_CHARS = 32_000

    fun binderAlive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasPermission(): Boolean =
        runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
            .getOrDefault(false)

    suspend fun ensurePermission(): Boolean {
        if (!binderAlive()) return false
        if (hasPermission()) return true
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(true)) return false
        return suspendCancellableCoroutine { cont ->
            val listener = object : Shizuku.OnRequestPermissionResultListener {
                override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                    if (requestCode != REQUEST_CODE) return
                    runCatching { Shizuku.removeRequestPermissionResultListener(this) }
                    if (cont.isActive) cont.resume(grantResult == PackageManager.PERMISSION_GRANTED)
                }
            }
            runCatching {
                Shizuku.addRequestPermissionResultListener(listener)
                cont.invokeOnCancellation {
                    runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
                }
                Shizuku.requestPermission(REQUEST_CODE)
            }.onFailure {
                runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    suspend fun exec(command: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): DeviceResult<ShellResult> =
        withContext(Dispatchers.IO) {
            if (!binderAlive()) {
                return@withContext DeviceResult.Unsupported(
                    localizedText("未检测到 Shizuku 服务，请先安装并启动 Shizuku", "Shizuku service not found. Install and start Shizuku first."),
                )
            }
            if (!ensurePermission()) {
                return@withContext DeviceResult.Unsupported(
                    localizedText("Shizuku 授权被拒绝", "Shizuku permission was denied."),
                )
            }
            try {
                val process = Shizuku::class.java.getDeclaredMethod(
                    "newProcess",
                    Array<String>::class.java,
                    Array<String>::class.java,
                    String::class.java,
                ).apply { isAccessible = true }
                    .invoke(null, arrayOf("sh", "-c", command), null, null) as Process
                val stdout = async { process.inputStream.readBytes().toString(Charsets.UTF_8).take(MAX_OUTPUT_CHARS) }
                val stderr = async { process.errorStream.readBytes().toString(Charsets.UTF_8).take(MAX_OUTPUT_CHARS) }
                val finished = runCatching { process.waitFor(timeoutMs, TimeUnit.MILLISECONDS) }.getOrDefault(false)
                if (!finished) {
                    runCatching { process.destroy() }
                    return@withContext DeviceResult.Failure(
                        localizedText("命令超时（${timeoutMs}ms），已终止", "Command timed out (${timeoutMs}ms) and was killed."),
                    )
                }
                DeviceResult.Success(ShellResult(process.exitValue(), stdout.await(), stderr.await()))
            } catch (error: Exception) {
                AgentLog.e("Shizuku", error) { "shell_exec_failed" }
                DeviceResult.Failure(error.message ?: localizedText("Shizuku 命令执行失败", "Shizuku command failed."))
            }
        }
}
