package com.joking.jstudio_app.builder.toolchain

import android.content.Context
import android.net.Uri
import com.joking.jstudio_app.core.localizedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ToolchainInstaller {

    suspend fun importZip(
        context: Context,
        uri: Uri,
        version: String,
        expectedSha256: String?,
        abi: String,
        onProgress: (InstallPhase, Int) -> Unit,
    ): ToolchainStatus {
        onProgress(InstallPhase.VERIFY, 0)
        val temp = File(context.cacheDir, "toolchain-import-$version-${System.nanoTime()}.zip")
        try {
            val copied = withContext(Dispatchers.IO) {
                val input = context.contentResolver.openInputStream(uri)
                if (input == null) {
                    false
                } else {
                    input.use { source -> temp.outputStream().use { sink -> source.copyTo(sink) } }
                    true
                }
            }
            if (!copied) {
                return ToolchainStatus(
                    state = ToolchainState.INCOMPLETE,
                    version = version,
                    message = localizedText("无法读取所选文件", "Unable to read the selected file."),
                )
            }
            return ToolchainManager.installFromZip(context, temp, version, expectedSha256, abi, onProgress)
        } catch (e: Exception) {
            return ToolchainStatus(
                state = ToolchainState.INCOMPLETE,
                version = version,
                message = localizedText("导入工具链失败：${e.message}", "Failed to import toolchain: ${e.message}"),
            )
        } finally {
            temp.delete()
        }
    }
}
