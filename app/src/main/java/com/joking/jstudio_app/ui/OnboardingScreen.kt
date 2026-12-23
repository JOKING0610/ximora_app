package com.joking.jstudio_app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joking.jstudio_app.AppPreload
import com.joking.jstudio_app.R
import com.joking.jstudio_app.builder.BuilderViewModel
import com.joking.jstudio_app.builder.install.ApkInstaller
import com.joking.jstudio_app.builder.toolchain.InstallPhase
import com.joking.jstudio_app.builder.toolchain.ToolchainState
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.LocalUiStyle
import com.joking.jstudio_app.ui.theme.UiStyle
import com.joking.jstudio_app.util.AppPermission
import com.joking.jstudio_app.util.PermissionManager
import com.joking.jstudio_app.util.PermissionState
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.graphics.vector.rememberVectorPainter

@Composable
fun OnboardingScreen(onComplete: () -> Unit) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val style = LocalUiStyle.current

    var permRefresh by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permRefresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val requiredGranted = remember(permRefresh) {
        listOf(
            notificationGranted(context),
            AppPermission.NOTIFICATION_LISTENER.state(context) == PermissionState.GRANTED,
            PermissionManager.hasStoragePermission(context),
            AppPermission.BATTERY.state(context) == PermissionState.GRANTED,
            ApkInstaller.canInstall(context),
        )
    }
    val allRequiredGranted = requiredGranted.all { it }

    BackHandler { }

    val pagerState = rememberPagerState(pageCount = { 4 })
    val scope = rememberCoroutineScope()
    val page = pagerState.currentPage
    val isLast = page == 3

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                userScrollEnabled = false,
            ) { current ->
                when (current) {
                    0 -> WelcomePage()
                    1 -> RequiredPermissionsPage(
                        permRefresh = permRefresh,
                        requiredGranted = requiredGranted,
                    )
                    2 -> AdvancedFeaturesPage(permRefresh = permRefresh)
                    else -> ReadyPage()
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                SkyPrimaryButton(
                    onClick = {
                        if (isLast) {
                            onComplete()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(page + 1) }
                        }
                    },
                    enabled = if (page == 1) allRequiredGranted else true,
                    modifier = Modifier.heightIn(min = 44.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.primary(dark, style),
                        contentColor = AppColors.onPrimary(dark, style),
                    ),
                ) {
                    Text(
                        text = if (isLast) stringResource(R.string.onboarding_start)
                        else stringResource(R.string.onboarding_next_arrow),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}


@Composable
private fun WelcomePage() {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_app_icon_new),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(112.dp)
                .clip(CircleShape)
                .onboardingEnter(0),
        )
        Spacer(Modifier.height(28.dp))
        Text(
            text = stringResource(R.string.onboarding_welcome_title),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.onboardingEnter(1),
        )
    }
}


@Composable
private fun RequiredPermissionsPage(
    permRefresh: Int,
    requiredGranted: List<Boolean>,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.onboarding_required_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.onboardingEnter(0),
        )
        Spacer(Modifier.height(16.dp))
        SettingsCard(modifier = Modifier.onboardingEnter(1)) {
            GuidePermissionRow(
                name = stringResource(R.string.onboarding_perm_notification),
                desc = stringResource(R.string.onboarding_perm_notification_desc),
                granted = requiredGranted.getOrElse(0) { true },
                onGo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    { launchOrToast(context) { AppPermission.NOTIFICATION.jumpIntent(context) } }
                } else {
                    null
                },
            )
            GuideRowDivider()
            GuidePermissionRow(
                name = stringResource(R.string.onboarding_perm_notification_listener),
                desc = stringResource(R.string.onboarding_perm_notification_listener_desc),
                granted = requiredGranted.getOrElse(1) { true },
                onGo = { launchOrToast(context) { AppPermission.NOTIFICATION_LISTENER.jumpIntent(context) } },
            )
            GuideRowDivider()
            GuidePermissionRow(
                name = stringResource(R.string.onboarding_perm_storage),
                desc = stringResource(R.string.onboarding_perm_storage_desc),
                granted = requiredGranted.getOrElse(2) { true },
                onGo = { launchOrToast(context) { allFilesAccessIntent(context) } },
            )
            GuideRowDivider()
            GuidePermissionRow(
                name = stringResource(R.string.onboarding_perm_battery),
                desc = stringResource(R.string.onboarding_perm_battery_desc),
                granted = requiredGranted.getOrElse(3) { true },
                onGo = { launchOrToast(context) { AppPermission.BATTERY.jumpIntent(context) } },
            )
            GuideRowDivider()
            GuidePermissionRow(
                name = stringResource(R.string.onboarding_perm_install),
                desc = stringResource(R.string.onboarding_perm_install_desc),
                granted = requiredGranted.getOrElse(4) { true },
                onGo = { ApkInstaller.openInstallPermissionSettings(context) },
            )
        }
    }
}


@Composable
private fun AdvancedFeaturesPage(permRefresh: Int) {
    val context = LocalContext.current
    val app = context.applicationContext as android.app.Application
    val builderVm = remember { AppPreload.builder() ?: BuilderViewModel(app) }
    val bs by builderVm.state.collectAsStateWithLifecycle()
    var installClicked by remember { mutableStateOf(false) }

    LaunchedEffect(builderVm) {
        builderVm.state.collect {
            if (it.notice != null) {
                Toast.makeText(context, it.notice, Toast.LENGTH_SHORT).show()
                builderVm.clearNotice()
            }
        }
    }

    val a11yGranted = remember(permRefresh) {
        AppPermission.ACCESSIBILITY.state(context) == PermissionState.GRANTED
    }
    val overlayGranted = remember(permRefresh) {
        AppPermission.OVERLAY.state(context) == PermissionState.GRANTED
    }
    val toolchainReady = bs.toolchain.state == ToolchainState.READY

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.onboarding_advanced_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.onboardingEnter(0),
        )
        SectionHeader(stringResource(R.string.onboarding_section_screen))
        SettingsCard(modifier = Modifier.onboardingEnter(1)) {
            GuidePermissionRow(
                name = stringResource(R.string.onboarding_perm_accessibility),
                desc = stringResource(R.string.onboarding_perm_accessibility_desc),
                granted = a11yGranted,
                onGo = { launchOrToast(context) { AppPermission.ACCESSIBILITY.jumpIntent(context) } },
            )
            GuideRowDivider()
            GuidePermissionRow(
                name = stringResource(R.string.onboarding_perm_overlay),
                desc = stringResource(R.string.onboarding_perm_overlay_desc),
                granted = overlayGranted,
                onGo = { launchOrToast(context) { AppPermission.OVERLAY.jumpIntent(context) } },
            )
        }
        SectionHeader(stringResource(R.string.onboarding_section_appdev))
        SettingsCard(modifier = Modifier.onboardingEnter(2)) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = stringResource(R.string.onboarding_toolchain_row),
                        style = MaterialTheme.typography.bodyLarge,
                        color = guideTextColor(),
                    )
                    Text(
                        text = stringResource(R.string.onboarding_toolchain_row_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = guideSubTextColor(),
                    )
                }
                if (toolchainReady) {
                    GuideStateBadge(granted = true, text = stringResource(R.string.onboarding_state_installed))
                } else {
                    SkyPrimaryButton(
                        onClick = {
                            installClicked = true
                            builderVm.installToolchain()
                        },
                        enabled = !bs.toolchainBusy,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 34.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_install),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = installClicked && !toolchainReady,
                enter = androidx.compose.animation.expandVertically() + fadeIn(),
                exit = androidx.compose.animation.shrinkVertically() + fadeOut(),
            ) {
                Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    val phase = bs.toolchainPhase
                    val progress = bs.toolchainProgress
                    if (bs.toolchainBusy) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = when (phase) {
                                    InstallPhase.VERIFY -> stringResource(R.string.onboarding_toolchain_phase_verify)
                                    InstallPhase.EXTRACT -> stringResource(R.string.onboarding_toolchain_phase_extract)
                                    InstallPhase.PREFLIGHT -> stringResource(R.string.onboarding_toolchain_phase_preflight)
                                    else -> stringResource(R.string.onboarding_toolchain_phase_download)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (phase == InstallPhase.DOWNLOAD && progress != null) {
                                Text(
                                    text = "$progress%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = guideSubTextColor(),
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        if (phase == InstallPhase.DOWNLOAD && progress != null) {
                            LinearProgressIndicator(
                                progress = { (progress.coerceIn(0, 100)) / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                            )
                        }
                    } else {
                        Text(
                            text = bs.toolchain.message.ifBlank {
                                stringResource(R.string.onboarding_state_installed)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (bs.toolchain.state == ToolchainState.READY) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun ReadyPage() {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_app_icon_new),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(120.dp).onboardingEnter(0),
        )
        Spacer(Modifier.height(28.dp))
        Text(
            text = stringResource(R.string.onboarding_ready_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.onboardingEnter(1),
        )
    }
}


@Composable
private fun GuidePermissionRow(
    name: String,
    desc: String,
    granted: Boolean,
    onGo: (() -> Unit)?,
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val style = LocalUiStyle.current
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = guideTextColor(),
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = guideSubTextColor(),
            )
        }
        if (granted) {
            GuideStateBadge(granted = true)
        } else if (onGo != null) {
            SkyTonalButton(
                onClick = onGo,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 34.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = AppColors.primary(dark, style).copy(alpha = 0.12f),
                    contentColor = AppColors.primary(dark, style),
                ),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_go_enable),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun GuideStateBadge(granted: Boolean, text: String? = null) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val style = LocalUiStyle.current
    val label = text ?: stringResource(
        if (granted) R.string.onboarding_state_on else R.string.onboarding_state_off,
    )
    val primary = AppColors.primary(dark, style)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(primary.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            painter = rememberVectorPainter(Icons.Filled.Check),
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = primary,
        )
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = primary)
    }
}

@Composable
private fun GuideRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 8.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    )
}

@Composable
private fun Modifier.onboardingEnter(index: Int): Modifier {
    val delayMs = index * 60
    val alpha = remember { Animatable(0f) }
    val offsetY = remember { Animatable(14f) }
    LaunchedEffect(Unit) {
        launch {
            alpha.animateTo(1f, tween(AppAnim.EnterMs, delayMillis = delayMs, easing = AppAnim.Easing))
        }
        launch {
            offsetY.animateTo(0f, tween(AppAnim.EnterMs, delayMillis = delayMs, easing = AppAnim.Easing))
        }
    }
    return graphicsLayer {
        this.alpha = alpha.value
        translationY = offsetY.value
    }
}


@Composable
private fun guideTextColor(): Color = AppColors.text(
    MaterialTheme.colorScheme.surface.luminance() < 0.5f,
    LocalUiStyle.current,
)

@Composable
private fun guideSubTextColor(): Color = AppColors.textSub(
    MaterialTheme.colorScheme.surface.luminance() < 0.5f,
    LocalUiStyle.current,
)

private fun notificationGranted(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        AppPermission.NOTIFICATION.state(context) == PermissionState.GRANTED

private fun allFilesAccessIntent(context: android.content.Context): Intent {
    val appDetails = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    )
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return appDetails
    val perApp = runCatching {
        Intent(
            "android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION",
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }.getOrNull()
    return perApp ?: Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

private inline fun launchOrToast(
    context: android.content.Context,
    intent: () -> Intent?,
) {
    val i = intent() ?: run {
        Toast.makeText(context, context.getString(R.string.onboarding_open_failed), Toast.LENGTH_SHORT).show()
        return
    }
    runCatching { context.startActivity(i) }.onFailure {
        Toast.makeText(context, context.getString(R.string.onboarding_open_failed), Toast.LENGTH_SHORT).show()
    }
}
