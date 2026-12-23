package com.joking.jstudio_app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joking.jstudio_app.R
import com.joking.jstudio_app.builder.BuilderViewModel
import com.joking.jstudio_app.builder.toolchain.InstallPhase
import com.joking.jstudio_app.builder.toolchain.ToolchainState
import com.joking.jstudio_app.builder.toolchain.ToolchainStatus
import com.joking.jstudio_app.data.RemoteRelease
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.LocalUiStyle

@Composable
fun BuilderWorkshopContent(
    viewModel: BuilderViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val uiState by viewModel.state.collectAsStateWithLifecycle()

    var confirmDeleteToolchain by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.notice) {
        uiState.notice?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearNotice()
        }
    }

    Column(modifier.widthIn(max = 680.dp)) {
        ToolchainCard(
            status = uiState.toolchain,
            loading = uiState.toolchainLoading,
            busy = uiState.toolchainBusy,
            progress = uiState.toolchainProgress,
            phase = uiState.toolchainPhase,
            remote = uiState.remoteToolchain,
            hasUpdate = uiState.toolchainHasUpdate,
            updateChecking = uiState.toolchainUpdateChecking,
            onInstall = { viewModel.installToolchain() },
            onCheckUpdate = { viewModel.checkToolchainUpdate() },
            onDelete = { confirmDeleteToolchain = true },
        )
        Spacer(Modifier.height(24.dp))
    }

    if (confirmDeleteToolchain) {
        AlertDialog(
            onDismissRequest = { confirmDeleteToolchain = false },
            title = { Text(stringResource(R.string.builder_toolchain_delete)) },
            text = { Text(stringResource(R.string.builder_toolchain_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteToolchain = false
                    viewModel.deleteToolchain()
                }) { Text(stringResource(R.string.builder_toolchain_delete), color = xmDanger(isDark())) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteToolchain = false }) { Text(stringResource(R.string.chat_cancel)) }
            },
        )
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolchainCard(
    status: ToolchainStatus,
    loading: Boolean,
    busy: Boolean,
    progress: Int?,
    phase: InstallPhase?,
    remote: RemoteRelease.ReleaseInfo?,
    hasUpdate: Boolean,
    updateChecking: Boolean,
    onInstall: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDelete: () -> Unit,
) {
    val dark = isDark()
    SettingsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.builder_toolchain_title),
                style = MaterialTheme.typography.titleMedium,
                color = xmText(dark),
                modifier = Modifier.weight(1f),
            )
            Text(
                when {
                    loading -> stringResource(R.string.builder_toolchain_checking)
                    else -> toolchainStateLabel(status.state)
                },
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    loading -> xmTextSub(dark)
                    status.state == ToolchainState.READY -> xmPrimary(dark)
                    status.state == ToolchainState.INSTALLING -> xmPrimary(dark)
                    else -> xmDanger(dark)
                },
            )
        }
        if (loading) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.builder_toolchain_loading),
                style = MaterialTheme.typography.bodySmall,
                color = xmMuted(dark),
            )
            Spacer(Modifier.height(8.dp))
            SkyPrimaryButton(onClick = onCheckUpdate, enabled = false, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                Text(stringResource(R.string.builder_toolchain_check_update), style = MaterialTheme.typography.labelMedium)
            }
            return@SettingsCard
        }
        status.version?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.builder_toolchain_version, it), style = MaterialTheme.typography.bodySmall, color = xmTextSub(dark))
        }
        if (status.missing.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.builder_toolchain_missing, status.missing.joinToString(", ")),
                style = MaterialTheme.typography.bodySmall,
                color = xmDanger(dark),
            )
        }
        status.abiMismatch?.let {
            Spacer(Modifier.height(2.dp))
            Text(stringResource(R.string.builder_toolchain_abi_mismatch, it), style = MaterialTheme.typography.bodySmall, color = xmDanger(dark))
        }
        if (status.message.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(status.message, style = MaterialTheme.typography.bodySmall, color = xmMuted(dark))
        }
        if (busy) {
            Spacer(Modifier.height(8.dp))
            when (phase) {
                null, InstallPhase.DOWNLOAD -> {
                    LinearProgressIndicator(
                        progress = { ((progress ?: 0).coerceIn(0, 100)) / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.builder_toolchain_progress, progress ?: 0),
                        style = MaterialTheme.typography.labelSmall,
                        color = xmMuted(dark),
                    )
                }
                InstallPhase.VERIFY -> PhaseLine(stringResource(R.string.builder_toolchain_phase_verify), dark)
                InstallPhase.EXTRACT -> PhaseLine(stringResource(R.string.builder_toolchain_phase_extract), dark)
                InstallPhase.PREFLIGHT -> PhaseLine(stringResource(R.string.builder_toolchain_phase_preflight), dark)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (status.state == ToolchainState.NOT_INSTALLED || status.state == ToolchainState.INCOMPLETE) {
            Text(
                stringResource(R.string.builder_toolchain_not_ready_hint),
                style = MaterialTheme.typography.labelSmall,
                color = xmMuted(dark),
            )
            Spacer(Modifier.height(8.dp))
        }
        val primaryLabel = when {
            status.transferFailed -> R.string.builder_toolchain_redownload
            hasUpdate -> R.string.builder_toolchain_install_update
            status.state == ToolchainState.NOT_INSTALLED || status.state == ToolchainState.INCOMPLETE ->
                R.string.builder_toolchain_install
            else -> R.string.builder_toolchain_check_update
        }
        val primaryIsInstall = primaryLabel != R.string.builder_toolchain_check_update
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SkyPrimaryButton(
                onClick = if (primaryIsInstall) onInstall else onCheckUpdate,
                enabled = !busy && (primaryIsInstall || !updateChecking),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    stringResource(primaryLabel),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            if (status.state != ToolchainState.NOT_INSTALLED) {
                TextButton(onClick = onDelete, enabled = !busy) {
                    Text(stringResource(R.string.builder_toolchain_delete), style = MaterialTheme.typography.labelMedium, color = xmDanger(dark))
                }
            }
        }
        if (updateChecking) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.builder_toolchain_update_checking),
                style = MaterialTheme.typography.bodySmall,
                color = xmMuted(dark),
            )
        } else if (remote != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(
                    if (hasUpdate) R.string.builder_toolchain_update_found else R.string.builder_toolchain_update_latest,
                    remote.version,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (hasUpdate) xmPrimary(dark) else xmTextSub(dark),
            )
            if (remote.notes.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                RichTextSegmentsContent(splitRichTextSegments(remote.notes))
            }
        }
    }
}


@Composable
private fun PhaseLine(label: String, dark: Boolean) {
    LinearProgressIndicator(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp)),
    )
    Spacer(Modifier.height(4.dp))
    Text(label, style = MaterialTheme.typography.labelSmall, color = xmMuted(dark))
}

@Composable
private fun toolchainStateLabel(state: ToolchainState): String = when (state) {
    ToolchainState.READY -> stringResource(R.string.builder_toolchain_state_ready)
    ToolchainState.INSTALLING -> stringResource(R.string.builder_toolchain_state_installing)
    ToolchainState.INCOMPLETE -> stringResource(R.string.builder_toolchain_state_incomplete)
    ToolchainState.NOT_INSTALLED -> stringResource(R.string.builder_toolchain_state_not_installed)
}

@Composable
private fun isDark(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
private fun xmText(dark: Boolean): Color = AppColors.text(dark, LocalUiStyle.current)

@Composable
private fun xmTextSub(dark: Boolean): Color = AppColors.textSub(dark, LocalUiStyle.current)

@Composable
private fun xmMuted(dark: Boolean): Color = AppColors.muted(dark, LocalUiStyle.current)

@Composable
private fun xmPrimary(dark: Boolean): Color = AppColors.primary(dark, LocalUiStyle.current)

@Composable
private fun xmDanger(dark: Boolean): Color = AppColors.danger(dark, LocalUiStyle.current)
