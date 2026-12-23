package com.joking.jstudio_app.builder

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.joking.jstudio_app.builder.toolchain.InstallPhase
import com.joking.jstudio_app.builder.toolchain.ToolchainManager
import com.joking.jstudio_app.builder.toolchain.ToolchainState
import com.joking.jstudio_app.builder.toolchain.ToolchainStatus
import com.joking.jstudio_app.core.localizedText
import com.joking.jstudio_app.data.RemoteRelease
import com.joking.jstudio_app.data.SettingsStore
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BuilderUiState(
    val toolchain: ToolchainStatus = ToolchainStatus(ToolchainState.NOT_INSTALLED),
    val toolchainLoading: Boolean = true,
    val toolchainProgress: Int? = null,
    val toolchainPhase: InstallPhase? = null,
    val toolchainBusy: Boolean = false,
    val remoteToolchain: RemoteRelease.ReleaseInfo? = null,
    val toolchainHasUpdate: Boolean = false,
    val toolchainUpdateChecking: Boolean = false,
    val notice: String? = null,
)

class BuilderViewModel(application: Application) : AndroidViewModel(application) {

    private val context get() = getApplication<Application>()

    private val _state = MutableStateFlow(BuilderUiState())
    val state: StateFlow<BuilderUiState> = _state.asStateFlow()

    private fun deviceAbi(): String = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"

    init {
        refreshToolchain()
    }


    fun clearNotice() {
        _state.update { it.copy(notice = null) }
    }

    private fun notify(message: String) {
        _state.update { it.copy(notice = message) }
    }


    fun refreshToolchain() {
        val abi = deviceAbi()
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) { ToolchainManager.status(context, abi) }
            _state.update { it.copy(toolchain = status, toolchainLoading = false) }
        }
    }

    fun checkToolchainUpdate() {
        if (_state.value.toolchainUpdateChecking || _state.value.toolchainBusy) return
        viewModelScope.launch {
            _state.update { it.copy(toolchainUpdateChecking = true) }
            val remote = RemoteRelease.fetchToolchain()
            var hasUpdate = false
            var newBaseline = 0L
            if (remote != null) {
                val baseline = SettingsStore.getToolchainReleaseTime(context)
                hasUpdate = when {
                    remote.publishedAt > 0L && baseline > 0L -> remote.publishedAt > baseline
                    remote.publishedAt <= 0L -> {
                        val local = withContext(Dispatchers.IO) { ToolchainManager.status(context, deviceAbi()) }
                        local.version.orEmpty() != remote.version
                    }
                    else -> {
                        val local = withContext(Dispatchers.IO) { ToolchainManager.status(context, deviceAbi()) }
                        val upToDate = local.state == ToolchainState.READY && local.version == remote.version
                        if (upToDate) newBaseline = remote.publishedAt
                        !upToDate
                    }
                }
            }
            if (newBaseline > 0L) SettingsStore.setToolchainReleaseTime(context, newBaseline)
            _state.update {
                it.copy(toolchainUpdateChecking = false, remoteToolchain = remote, toolchainHasUpdate = hasUpdate)
            }
            if (remote == null) {
                notify(localizedText("检查更新失败，请稍后重试", "Update check failed. Please try again later."))
            }
        }
    }

    fun installToolchain() {
        if (_state.value.toolchainBusy) return
        val abi = deviceAbi()
        viewModelScope.launch {
            val remote = RemoteRelease.fetchToolchain()
            if (remote == null) {
                notify(localizedText("安装失败，请检查网络后重试", "Install failed. Please check the network and try again."))
                return@launch
            }
            val local = withContext(Dispatchers.IO) { ToolchainManager.status(context, abi) }
            val baseline = SettingsStore.getToolchainReleaseTime(context)
            val upToDate = when {
                baseline > 0L && remote.publishedAt > 0L -> remote.publishedAt <= baseline
                else -> local.state == ToolchainState.READY && local.version == remote.version
            }
            if (local.state == ToolchainState.READY && upToDate) {
                if (baseline <= 0L && remote.publishedAt > 0L) {
                    SettingsStore.setToolchainReleaseTime(context, remote.publishedAt)
                }
                notify(localizedText("已是最新版本 ${remote.version}", "Already up to date (${remote.version})"))
                return@launch
            }
            FileLogger.log("builder", "开始安装拓展包(远程) url=${remote.url} version=${remote.version} abi=$abi")
            _state.update { it.copy(toolchainBusy = true, toolchainProgress = 0, toolchainPhase = null) }
            val status = ToolchainManager.installFromUrl(
                context = context,
                url = remote.url,
                version = remote.version,
                expectedSha256 = remote.sha256.ifBlank { null },
                abi = abi,
                onProgress = { phase, p ->
                    _state.update { it.copy(toolchainProgress = p, toolchainPhase = phase) }
                },
            )
            FileLogger.log("builder", "拓展包安装结束：state=${status.state} message=${status.message}")
            if (status.state == ToolchainState.READY && remote.publishedAt > 0L) {
                SettingsStore.setToolchainReleaseTime(context, remote.publishedAt)
            }
            _state.update {
                it.copy(
                    toolchain = status,
                    toolchainBusy = false,
                    toolchainProgress = null,
                    toolchainPhase = null,
                    remoteToolchain = if (status.state == ToolchainState.READY) null else it.remoteToolchain,
                    toolchainHasUpdate = if (status.state == ToolchainState.READY) false else it.toolchainHasUpdate,
                )
            }
        }
    }

    fun deleteToolchain() {
        FileLogger.log("builder", "删除拓展包")
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ToolchainManager.delete(context) }
            SettingsStore.setToolchainReleaseTime(context, 0L)
            _state.update { it.copy(remoteToolchain = null, toolchainHasUpdate = false) }
            notify(localizedText("拓展包已删除", "Extension pack deleted."))
            refreshToolchain()
        }
    }
}
