package com.joking.jstudio_app.builder.install

import android.content.Context
import com.joking.jstudio_app.core.localizedText
import java.io.File

object ApkInstallCoordinator {

    suspend fun install(
        context: Context,
        apk: File,
        mode: InstallMode,
        packageName: String? = null,
        onFallback: ((String) -> Unit)? = null,
    ): InstallResult = when (mode) {
        InstallMode.STANDARD -> ApkInstaller.install(context, apk, packageName)

        InstallMode.SILENT -> when (val silent = ShizukuApkInstaller.install(context, apk)) {
            is InstallResult.Success -> silent
            is InstallResult.Unsupported -> {
                onFallback?.invoke(
                    silent.reason.ifBlank {
                        localizedText("Shizuku 不可用，已回落标准安装", "Shizuku unavailable. Falling back to the standard installer.")
                    },
                )
                ApkInstaller.install(context, apk, packageName)
            }

            is InstallResult.Failure -> {
                onFallback?.invoke(
                    silent.message.ifBlank {
                        localizedText("静默安装失败，已回落标准安装", "Silent install failed. Falling back to the standard installer.")
                    },
                )
                ApkInstaller.install(context, apk, packageName)
            }

            is InstallResult.NeedsPermission -> {
                onFallback?.invoke(silent.message)
                ApkInstaller.install(context, apk, packageName)
            }
        }
    }
}
