package com.joking.jstudio_app.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusModifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.joking.jstudio_app.R
import com.joking.jstudio_app.speech.SpeechRecognizerCache
import com.joking.jstudio_app.agent.ApprovalMode
import com.joking.jstudio_app.agent.AskQuestion
import com.joking.jstudio_app.agent.ToolResultInfo
import com.joking.jstudio_app.agent.tools.AgentWorkspace
import com.joking.jstudio_app.service.StarAccessibilityService
import com.joking.jstudio_app.builder.install.ApkInstaller
import com.joking.jstudio_app.builder.install.InstallResult
import com.joking.jstudio_app.builder.project.ProjectStore
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.CustomProviders
import com.joking.jstudio_app.data.MediaOptions
import com.joking.jstudio_app.data.ModelCategory
import com.joking.jstudio_app.data.ProviderModelDefaults
import com.joking.jstudio_app.data.RemoteModelEntry
import com.joking.jstudio_app.data.SessionEntity
import com.joking.jstudio_app.data.SessionRepository
import com.joking.jstudio_app.data.SettingsStore
import com.joking.jstudio_app.data.ThinkingLevels
import com.joking.jstudio_app.data.findByModelKey
import com.joking.jstudio_app.data.modelKey
import com.joking.jstudio_app.data.skill.InstalledSkill
import com.joking.jstudio_app.data.skill.SkillRepository
import com.joking.jstudio_app.util.AppPermission
import com.joking.jstudio_app.util.MediaFiles
import com.joking.jstudio_app.util.PermissionManager
import com.joking.jstudio_app.util.PermissionState
import com.joking.jstudio_app.ui.theme.AppColorState
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.BubbleColorsState
import com.joking.jstudio_app.ui.theme.BubbleStyle
import com.joking.jstudio_app.ui.theme.LocalBubbleStyle
import com.joking.jstudio_app.ui.theme.LocalUiStyle
import com.joking.jstudio_app.ui.theme.ShapeParams
import com.joking.jstudio_app.ui.theme.UiAnimMode
import com.joking.jstudio_app.ui.theme.UiStyle
import com.joking.jstudio_app.ui.theme.UiStyleState
import com.joking.jstudio_app.ui.theme.neumorphicInset
import com.joking.jstudio_app.ui.theme.neumorphicRaised
import com.joking.jstudio_app.ui.theme.rememberNeuShadowStyle
import com.joking.jstudio_app.ui.theme.rememberOverlayGlassMaterial
import com.joking.jstudio_app.ui.theme.transparent
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.vector.rememberVectorPainter


@Composable
private fun isDark(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
private fun xmSurface(dark: Boolean) = AppColors.surface(dark, LocalUiStyle.current)

@Composable
private fun xmSurfaceSubtle(dark: Boolean) = AppColors.surfaceSubtle(dark, LocalUiStyle.current)

@Composable
private fun xmSurfaceSunken(dark: Boolean) = AppColors.surfaceSunken(dark, LocalUiStyle.current)

@Composable
private fun xmFrost(dark: Boolean) = AppColors.frost(dark, LocalUiStyle.current)

@Composable
private fun xmBorder(dark: Boolean) = AppColors.hairline(dark, LocalUiStyle.current)

@Composable
private fun xmPrimary(dark: Boolean) = AppColors.primary(dark, LocalUiStyle.current)

@Composable
private fun xmPrimarySoft(dark: Boolean) = AppColors.primarySoft(dark, LocalUiStyle.current)

@Composable
private fun xmUserBubble(dark: Boolean) = AppColors.userBubble(dark, LocalUiStyle.current)

@Composable
private fun xmAssistantBubble(dark: Boolean) = AppColors.assistantBubble(dark, LocalUiStyle.current)

@Composable
private fun xmDangerBg(dark: Boolean) = AppColors.dangerSoft(dark, LocalUiStyle.current)

@Composable
private fun xmErrorBubble(dark: Boolean) = AppColors.errorBubble(dark, LocalUiStyle.current)

@Composable
private fun xmText(dark: Boolean) = AppColors.text(dark, LocalUiStyle.current)

@Composable
private fun xmTextSub(dark: Boolean) = AppColors.textSub(dark, LocalUiStyle.current)

@Composable
private fun xmMuted(dark: Boolean) = AppColors.muted(dark, LocalUiStyle.current)

@Composable
private fun xmDanger(dark: Boolean) = AppColors.danger(dark, LocalUiStyle.current)

@Composable
private fun xmOnPrimary(dark: Boolean) = AppColors.onPrimary(dark, LocalUiStyle.current)

private val CONTENT_MAX_WIDTH = 760.dp


private fun dayStart(ts: Long): Long = java.util.Calendar.getInstance().apply {
    timeInMillis = ts
    set(java.util.Calendar.HOUR_OF_DAY, 0)
    set(java.util.Calendar.MINUTE, 0)
    set(java.util.Calendar.SECOND, 0)
    set(java.util.Calendar.MILLISECOND, 0)
}.timeInMillis

private fun formatSessionTime(ts: Long): String {
    if (ts <= 0L) return ""
    val now = System.currentTimeMillis()
    val diff = now - ts
    val start = dayStart(now)
    val locale = java.util.Locale.getDefault()
    return when {
        diff < 60_000L -> sessionTimeJustNow(locale)
        diff < 3_600_000L -> sessionTimeMinutesAgo(locale, diff / 60_000L)
        dayStart(ts) == start -> java.text.SimpleDateFormat("HH:mm", locale).format(java.util.Date(ts))
        dayStart(ts) == start - 86_400_000L -> sessionTimeYesterday(locale)
        else -> java.text.SimpleDateFormat("MM/dd", locale).format(java.util.Date(ts))
    }
}

private fun sessionTimeJustNow(locale: java.util.Locale): String =
    if (locale.language.equals("zh", ignoreCase = true)) "刚刚" else "Just now"

private fun sessionTimeMinutesAgo(locale: java.util.Locale, minutes: Long): String =
    if (locale.language.equals("zh", ignoreCase = true)) "${minutes} 分钟前" else "$minutes min ago"

private fun sessionTimeYesterday(locale: java.util.Locale): String =
    if (locale.language.equals("zh", ignoreCase = true)) "昨天" else "Yesterday"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel = viewModel(),
    onOpenSettings: () -> Unit,
    onOpenTasks: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onOpenSkills: () -> Unit = {},
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var screenPermRefresh by remember { mutableIntStateOf(0) }
    val screenPermLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(screenPermLifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) screenPermRefresh++
        }
        screenPermLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { screenPermLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val screenAccessGranted = remember(screenPermRefresh) { StarAccessibilityService.instance != null }
    val screenPermissionsGranted = remember(screenPermRefresh) {
        listOf(
            AppPermission.ACCESSIBILITY,
            AppPermission.NOTIFICATION_LISTENER,
            AppPermission.OVERLAY,
        ).all { it.state(context) == PermissionState.GRANTED }
    }
    LaunchedEffect(settings.accessMode, screenAccessGranted) {
        if (settings.accessMode != "off" && !screenAccessGranted) {
            SettingsStore.setAccessMode(context, "off")
        }
    }
    val onOpenScreenPermission = remember(onOpenSettings) {
        {
            SettingsNav.pendingPage = SettingsPage.PHONE.key
            onOpenSettings()
        }
    }
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val messagesState = viewModel.messages.collectAsStateWithLifecycle()
    val currentSessionId by viewModel.currentSessionId.collectAsStateWithLifecycle()
    val sessionLoaded by viewModel.currentSessionLoaded.collectAsStateWithLifecycle()
    val sessionInitDone by viewModel.sessionInitDone.collectAsStateWithLifecycle()
    val isStreaming by viewModel.isStreamingCurrent.collectAsStateWithLifecycle()
    val queuedBySession by viewModel.queuedMessages.collectAsStateWithLifecycle()
    val queuedForCurrent = currentSessionId?.let { queuedBySession[it] }.orEmpty()
    val compressionBySession by viewModel.compressionBySession.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val contextUsage by viewModel.contextUsage.collectAsStateWithLifecycle()
    var contextPanelOpen by rememberSaveable { mutableStateOf(false) }
    var workspacePickerOpen by rememberSaveable { mutableStateOf(false) }
    var browserPreviewOpen by rememberSaveable { mutableStateOf(false) }
    var browserPreviewHeightDp by rememberSaveable { mutableStateOf(0f) }
    var browserPreviewWidthDp by rememberSaveable { mutableStateOf(0f) }
    var browserPreviewTopDp by rememberSaveable { mutableStateOf(0f) }
    var browserPreviewLeftDp by rememberSaveable { mutableStateOf(-1f) }
    val previewFileChooser = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        val uris: Array<android.net.Uri>? = when {
            result.resultCode != android.app.Activity.RESULT_OK || data == null -> null
            data.clipData != null -> {
                val clip = data.clipData!!
                Array(clip.itemCount) { i -> clip.getItemAt(i).uri }
            }
            data.data != null -> arrayOf(data.data!!)
            else -> null
        }
        com.joking.jstudio_app.browser.WebFileChooser.deliver(uris)
    }
    DisposableEffect(browserPreviewOpen) {
        if (browserPreviewOpen) {
            com.joking.jstudio_app.browser.WebFileChooser.register { intent ->
                runCatching { previewFileChooser.launch(intent) }
            }
        }
        onDispose {
            if (browserPreviewOpen) com.joking.jstudio_app.browser.WebFileChooser.register(null)
        }
    }
    val browserOverlayOpen = BrowserNav.pendingUrl != null
    val streamingSessions by viewModel.streamingSessions.collectAsStateWithLifecycle()
    val unreadSessions by viewModel.unreadSessions.collectAsStateWithLifecycle()
    val emptySessions by viewModel.emptySessionIds.collectAsStateWithLifecycle()
    val chatMode by viewModel.chatMode.collectAsStateWithLifecycle()
    val currentWorkspacePath = sessions.firstOrNull { it.id == currentSessionId }?.workspacePath
    val askRequests by viewModel.askRequests.collectAsStateWithLifecycle()
    val customModels by viewModel.customModels.collectAsStateWithLifecycle()
    val modelNotice by viewModel.modelNotice.collectAsStateWithLifecycle()
    val modelNoticeTick by viewModel.modelNoticeTick.collectAsStateWithLifecycle()
    var lastHandledNoticeTick by rememberSaveable {
        mutableIntStateOf(viewModel.modelNoticeTick.value)
    }
    val hasChatModel = remember(customModels) {
        customModels.any {
            ModelCategory.supportsChat(it.category) &&
                it.baseUrl.isNotBlank() && it.upstreamModelId.isNotBlank()
        }
    }
    val onOpenApiSettings: () -> Unit = remember(onOpenSettings) {
        {
            SettingsNav.pendingPage = SettingsPage.CUSTOM_API.key
            onOpenSettings()
        }
    }
    val thinkingModel = remember(customModels, settings.selectedModelId) {
        customModels.findByModelKey(settings.selectedModelId)
    }
    val availableThinkingKeys = remember(thinkingModel) { resolveThinkingKeys(thinkingModel) }
    LaunchedEffect(availableThinkingKeys, settings.thinking, settings.thinkingStrength) {
        val current = if (!settings.thinking) "off" else settings.thinkingStrength
        if (current !in availableThinkingKeys) {
            val fallback = availableThinkingKeys.firstOrNull { it != "off" } ?: "off"
            SettingsStore.setThinking(context, fallback != "off")
            if (fallback != "off") SettingsStore.setThinkingStrength(context, fallback)
        }
    }

    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val wideSidebarOpen = rememberSaveable { mutableStateOf(true) }
    val sidebarOpen = rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val chatScope = rememberCoroutineScope()
    var pendingQueueDeleteId by remember { mutableStateOf<String?>(null) }
    val dark = isDark()

    var input by rememberSaveable { mutableStateOf("") }
    val inputDrafts by viewModel.inputDrafts.collectAsStateWithLifecycle()

    var attachments by remember { mutableStateOf<List<Attachment>>(emptyList()) }

    val selectedMediaEntry = customModels.findByModelKey(settings.selectedModelId)
    val selectedCategory = ModelCategory.normalize(selectedMediaEntry?.category)
    val mediaMode = selectedCategory == ModelCategory.IMAGE ||
        selectedCategory == ModelCategory.VIDEO || selectedCategory == ModelCategory.TTS
    val mediaOptions = remember(selectedMediaEntry, selectedCategory) {
        selectedMediaEntry?.mediaOptions ?: MediaOptions.forCategory(selectedCategory)
    }
    var mediaImageSize by rememberSaveable { mutableStateOf("1024x1024") }
    var mediaImageCount by rememberSaveable { mutableStateOf(1) }
    var mediaImageQuality by rememberSaveable { mutableStateOf("auto") }
    var mediaImageBackground by rememberSaveable { mutableStateOf("auto") }
    var mediaImageOutputFormat by rememberSaveable { mutableStateOf("png") }
    var mediaImageStyle by rememberSaveable { mutableStateOf("vivid") }
    var mediaImageModeration by rememberSaveable { mutableStateOf("auto") }
    var mediaImageResolution by rememberSaveable { mutableStateOf("auto") }
    var mediaImageAspect by rememberSaveable { mutableStateOf("auto") }
    var mediaImageFrameCount by rememberSaveable { mutableStateOf("8") }
    var mediaImageFrameDuration by rememberSaveable { mutableStateOf("100") }
    var mediaVideoSize by rememberSaveable { mutableStateOf("1280x720") }
    var mediaVideoSeconds by rememberSaveable { mutableStateOf("8") }
    var mediaVideoAspect by rememberSaveable { mutableStateOf("16:9") }
    var mediaVideoResolution by rememberSaveable { mutableStateOf("720p") }
    var mediaTtsVoice by rememberSaveable { mutableStateOf("") }
    var mediaTtsFormat by rememberSaveable { mutableStateOf("mp3") }
    var mediaTtsSpeed by rememberSaveable { mutableStateOf("1.0") }
    LaunchedEffect(mediaMode, mediaOptions.allowReference) {
        if (mediaMode && !mediaOptions.allowReference) {
            attachments = attachments.filterNot { it.kind == "image" }
        }
    }
    LaunchedEffect(selectedMediaEntry?.modelKey, selectedCategory, mediaOptions) {
        fun pick(options: List<String>, current: String, fallback: String): String =
            when {
                options.isEmpty() -> current
                current in options -> current
                fallback in options -> fallback
                else -> options.first()
            }
        when (selectedCategory) {
            ModelCategory.IMAGE -> {
                mediaImageSize = pick(mediaOptions.sizes, mediaImageSize, mediaOptions.size)
                mediaImageQuality = pick(mediaOptions.qualities, mediaImageQuality, mediaOptions.quality)
                mediaImageBackground = pick(
                    mediaOptions.backgrounds, mediaImageBackground, mediaOptions.background,
                )
                mediaImageOutputFormat = pick(
                    mediaOptions.outputFormats, mediaImageOutputFormat, mediaOptions.outputFormat,
                )
                mediaImageStyle = pick(mediaOptions.styles, mediaImageStyle, mediaOptions.style)
                mediaImageModeration = pick(
                    mediaOptions.moderations, mediaImageModeration, mediaOptions.moderation,
                )
                mediaImageResolution = pick(
                    mediaOptions.resolutions, mediaImageResolution, mediaOptions.resolution,
                )
                mediaImageAspect = pick(
                    mediaOptions.aspectRatios, mediaImageAspect, mediaOptions.aspectRatio,
                )
                mediaImageFrameCount = pick(
                    mediaOptions.frameCounts, mediaImageFrameCount, mediaOptions.frameCount,
                )
                mediaImageFrameDuration = pick(
                    mediaOptions.frameDurations, mediaImageFrameDuration, mediaOptions.frameDurationMs,
                )
                mediaImageCount = 1
            }
            ModelCategory.VIDEO -> {
                mediaVideoSize = pick(mediaOptions.sizes, mediaVideoSize, mediaOptions.size)
                mediaVideoSeconds = pick(
                    mediaOptions.videoSecondsChoices(), mediaVideoSeconds, mediaOptions.videoSecondsDefault(),
                )
                mediaVideoResolution = pick(
                    mediaOptions.resolutions, mediaVideoResolution, mediaOptions.resolution,
                )
                mediaVideoAspect = pick(
                    mediaOptions.aspectRatios, mediaVideoAspect, mediaOptions.aspectRatio,
                )
            }
            ModelCategory.TTS -> {
                mediaTtsVoice = pick(mediaOptions.voices, mediaTtsVoice, mediaOptions.voice)
                mediaTtsFormat = pick(
                    mediaOptions.audioFormats, mediaTtsFormat, mediaOptions.audioFormat,
                ).ifBlank { "mp3" }
                mediaTtsSpeed = pick(mediaOptions.speeds, mediaTtsSpeed, mediaOptions.speed)
            }
        }
    }

    LaunchedEffect(currentSessionId) {
        input = currentSessionId?.let { inputDrafts[it] } ?: ""
    }

    fun onInputChange(newValue: String) {
        input = newValue
        currentSessionId?.let { viewModel.setInputDraft(it, newValue) }
    }

    LaunchedEffect(errorMessage) {
        errorMessage?.let { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(modelNoticeTick) {
        if (modelNoticeTick > lastHandledNoticeTick) {
            lastHandledNoticeTick = modelNoticeTick
            val message = modelNotice ?: context.getString(R.string.chat_no_model_configured)
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = context.getString(R.string.chat_no_model_action),
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) onOpenApiSettings()
        }
    }

    val onNewSession = remember(viewModel) { { viewModel.openOrCreateEmptySession() } }
    val onSelectSession = remember(viewModel) { { id: String -> viewModel.selectSession(id) } }
    val onDeleteSession = remember(viewModel) { { id: String -> viewModel.deleteSession(id) } }
    val onDeleteSessions = remember(viewModel) { { ids: List<String> -> viewModel.deleteSessions(ids) } }
    val onRenameSession = remember(viewModel) { { id: String, title: String -> viewModel.renameSession(id, title) } }
    val onTogglePin = remember(viewModel) { { id: String -> viewModel.toggleSessionPin(id) } }
    val onSendMessage = remember(viewModel) { { text: String, atts: List<Attachment>? -> viewModel.send(text, atts) } }
    val onSendWithSkills = remember(viewModel) {
        { text: String, atts: List<Attachment>?, skillIds: List<String> ->
            viewModel.send(text, atts, skillIds)
        }
    }
    val onStop = remember(viewModel) { { viewModel.stop() } }
    val onEditResend = remember(viewModel) {
        { id: String, text: String, atts: List<Attachment> -> viewModel.editAndResend(id, text, atts) }
    }
    val onRegenerate = remember(viewModel) { { viewModel.regenerateLastAssistant() } }
    val onSaveTaskAsGoal = remember(viewModel) { { goal: String -> viewModel.saveMessageAsTask(goal) } }
    val onMenu = remember(sidebarOpen) { { sidebarOpen.value = true } }

    val currentTitle = sessions.firstOrNull { it.id == currentSessionId }?.title ?: stringResource(R.string.app_name)
    val onMenuAction: () -> Unit = if (wide) {
        remember(wideSidebarOpen) { { wideSidebarOpen.value = !wideSidebarOpen.value } }
    } else {
        onMenu
    }

    val chatArea: @Composable () -> Unit = {
        var overlayHeightPx by remember { mutableStateOf(0f) }
        val density = LocalDensity.current
        val overlayHeightDp = with(density) { overlayHeightPx.toDp() }
        var inputMenuOpen by remember { mutableStateOf(false) }
        var selectedSkills by remember { mutableStateOf<List<InstalledSkill>>(emptyList()) }
        var installedSkills by remember { mutableStateOf<List<InstalledSkill>>(emptyList()) }
        LaunchedEffect(currentSessionId) { selectedSkills = emptyList() }
        LaunchedEffect(mediaMode) { if (mediaMode) selectedSkills = emptyList() }
        LaunchedEffect(inputMenuOpen) {
            if (!inputMenuOpen) return@LaunchedEffect
            installedSkills = runCatching {
                SkillRepository.getInstance(context).loadAll()
            }.getOrDefault(emptyList()).filter { it.enabled }
        }
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Box(
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = inputMenuOpen,
                    ) { inputMenuOpen = false },
                ) {
                    ChatTopBar(
                        title = currentTitle,
                        onMenu = onMenuAction,
                        contextUsed = contextUsage.used,
                        contextTotal = contextUsage.total,
                        compression = currentSessionId?.let { compressionBySession[it] },
                        onContextClick = { contextPanelOpen = true },
                        onOpenBrowserPreview = { browserPreviewOpen = !browserPreviewOpen },
                        browserPreviewOpen = browserPreviewOpen,
                        transparent = settings.overlayTransparent,
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Box(Modifier.fillMaxSize()) {
                MessageArea(
                    messagesState = messagesState,
                    loading = !sessionInitDone || !sessionLoaded,
                    listState = listState,
                    sessionId = currentSessionId,
                    workspacePath = currentWorkspacePath,
                    avatarPath = settings.avatarPath,
                    showWelcome = settings.welcomeEnabled,
                    showThinking = settings.showThinking,
                    openWithPackage = settings.openWithPackage,
                    useOpenWith = settings.useOpenWith,
                    isStreaming = isStreaming,
                    compressing = currentSessionId?.let { compressionBySession[it]?.phase } ==
                        ContextCompressionPhase.COMPRESSING,
                    navEnabled = settings.navJumpEnabled,
                    navPosition = settings.navJumpPosition,
                    showScrollBottom = settings.showScrollBottom,
                    onRetry = onSendMessage,
                    onEditResend = onEditResend,
                    onRegenerate = onRegenerate,
                    onSaveTaskAsGoal = onSaveTaskAsGoal,
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding() + 10.dp,
                        bottom = overlayHeightDp + 18.dp,
                    ),
                    bottomOverlay = overlayHeightDp,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = CONTENT_MAX_WIDTH),
                )
                if (inputMenuOpen) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { inputMenuOpen = false },
                    )
                }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .widthIn(max = CONTENT_MAX_WIDTH)
                        .onSizeChanged { overlayHeightPx = it.height.toFloat() }
                        .background(
                            when {
                                settings.overlayTransparent -> Color.Transparent
                                AppColors.inputBarOverride() != null ->
                                    AppColors.inputBar(dark, LocalUiStyle.current)
                                else -> xmSurface(dark)
                            },
                        )
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    AskUserPanel(
                        request = currentSessionId?.let { askRequests[it] },
                        onAnswer = { answer ->
                            currentSessionId?.let { viewModel.answerAsk(it, answer) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    AnimatedVisibility(
                        visible = queuedForCurrent.isNotEmpty(),
                        enter = expandVertically(AppAnim.stateSpec()) + fadeIn(AppAnim.colorSpec()),
                        exit = shrinkVertically(AppAnim.stateSpec()) + fadeOut(AppAnim.colorSpec()),
                    ) {
                        QueuedMessagesBar(
                            queued = queuedForCurrent,
                            isStreaming = isStreaming,
                            onEdit = { item ->
                                val sid = currentSessionId ?: return@QueuedMessagesBar
                                val restored = viewModel.pullQueuedMessage(sid, item.id)
                                    ?: return@QueuedMessagesBar
                                input = restored.text
                                attachments = restored.attachments
                                viewModel.setInputDraft(sid, restored.text)
                                chatScope.launch {
                                    if (restored.skillIds.isNotEmpty()) {
                                        val all = runCatching {
                                            SkillRepository.getInstance(context).loadAll()
                                        }.getOrDefault(emptyList())
                                        selectedSkills = all.filter { it.id in restored.skillIds }
                                    }
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.chat_queue_edited),
                                    )
                                }
                            },
                            onInterject = { item ->
                                currentSessionId?.let { viewModel.interjectQueued(it, item.id) }
                                chatScope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.chat_queue_interjected),
                                    )
                                }
                            },
                            onDelete = { item -> pendingQueueDeleteId = item.id },
                            onSendNow = { viewModel.sendQueuedNow() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (!hasChatModel) {
                        ApiNotConfiguredBanner(
                            onClick = onOpenApiSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                    InputBar(
                        value = input,
                        onValueChange = ::onInputChange,
                        attachments = attachments,
                        onAttachmentsChange = {
                            attachments = when {
                                selectedCategory == ModelCategory.TTS -> emptyList()
                                mediaMode -> it.take(1)
                                else -> it
                            }
                        },
                        isStreaming = isStreaming,
                        mediaCategory = selectedCategory,
                        skillTags = selectedSkills,
                        onRemoveSkill = { id -> selectedSkills = selectedSkills.filterNot { it.id == id } },
                        menuOpen = inputMenuOpen,
                        onMenuOpenChange = { inputMenuOpen = it },
                        onSend = {
                            val canSend = if (mediaMode && selectedCategory == ModelCategory.TTS) {
                                input.isNotBlank()
                            } else {
                                input.isNotBlank() || attachments.isNotEmpty()
                            }
                            if (mediaMode && selectedMediaEntry != null) {
                                if (canSend) {
                                    viewModel.generateMedia(
                                        prompt = input,
                                        attachments = attachments,
                                        mediaSize = when (selectedCategory) {
                                            ModelCategory.IMAGE -> mediaImageSize
                                            ModelCategory.VIDEO -> mediaVideoSize
                                            else -> ""
                                        },
                                        mediaCount = mediaImageCount,
                                        videoSeconds = mediaVideoSeconds,
                                        videoAspect = mediaVideoAspect,
                                        videoResolution = mediaVideoResolution,
                                        imageQuality = mediaImageQuality,
                                        imageBackground = mediaImageBackground,
                                        imageOutputFormat = mediaImageOutputFormat,
                                        imageStyle = mediaImageStyle,
                                        imageModeration = mediaImageModeration,
                                        imageResolution = mediaImageResolution,
                                        imageAspect = mediaImageAspect,
                                        imageFrameCount = mediaImageFrameCount,
                                        imageFrameDurationMs = mediaImageFrameDuration,
                                        ttsVoice = mediaTtsVoice,
                                        ttsFormat = mediaTtsFormat,
                                        ttsSpeed = mediaTtsSpeed,
                                    )
                                }
                            } else {
                                onSendWithSkills(
                                    input,
                                    attachments.takeIf { it.isNotEmpty() },
                                    selectedSkills.map { it.id },
                                )
                            }
                            if (canSend) {
                                input = ""
                                attachments = emptyList()
                                selectedSkills = emptyList()
                                currentSessionId?.let { viewModel.setInputDraft(it, "") }
                                if (isStreaming) {
                                    chatScope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.chat_queued_notice),
                                        )
                                    }
                                }
                            }
                        },
                        onStop = onStop,
                        modelLabel = currentModelLabel(customModels, settings.selectedModelId),
                        modelMissing = !hasChatModel,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ChatStatusBar(
                        mode = chatMode,
                        onModeChange = { viewModel.setChatMode(it) },
                        approvalMode = settings.approvalMode,
                        workspacePath = currentWorkspacePath,
                        workspaceEditable = messagesState.value.isEmpty(),
                        onPickWorkspace = { workspacePickerOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                AnimatedVisibility(
                    visible = inputMenuOpen,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(0.68f)
                        .widthIn(max = 248.dp)
                        .padding(start = 12.dp, bottom = overlayHeightDp + 8.dp),
                    enter = fadeIn(AppAnim.enterSpec()),
                    exit = fadeOut(AppAnim.enterSpec()),
                ) {
                    InputActionMenu(
                        settings = settings,
                        customModels = customModels,
                        modelNotice = modelNotice,
                        selectedModelId = settings.selectedModelId,
                        onSelectModel = { viewModel.selectModel(it) },
                        mode = chatMode,
                        onModeChange = { viewModel.setChatMode(it) },
                        skills = installedSkills,
                        selectedSkillIds = selectedSkills.mapTo(HashSet()) { it.id },
                        onToggleSkill = { skill ->
                            selectedSkills = if (selectedSkills.any { it.id == skill.id }) {
                                selectedSkills.filterNot { it.id == skill.id }
                            } else {
                                selectedSkills + skill
                            }
                        },
                        onClearSkills = { selectedSkills = emptyList() },
                        onOpenSkills = {
                            inputMenuOpen = false
                            onOpenSkills()
                        },
                        mediaCategory = selectedCategory,
                        mediaOptions = mediaOptions,
                        mediaSize = when (selectedCategory) {
                            ModelCategory.IMAGE -> mediaImageSize
                            ModelCategory.VIDEO -> mediaVideoSize
                            else -> ""
                        },
                        mediaCount = mediaImageCount,
                        mediaSeconds = mediaVideoSeconds,
                        mediaAspect = mediaVideoAspect,
                        mediaResolution = mediaVideoResolution,
                        mediaQuality = mediaImageQuality,
                        mediaBackground = mediaImageBackground,
                        mediaOutputFormat = mediaImageOutputFormat,
                        mediaStyle = mediaImageStyle,
                        mediaModeration = mediaImageModeration,
                        mediaImageResolution = mediaImageResolution,
                        mediaImageAspect = mediaImageAspect,
                        mediaImageFrameCount = mediaImageFrameCount,
                        mediaImageFrameDuration = mediaImageFrameDuration,
                        mediaVoice = mediaTtsVoice,
                        mediaAudioFormat = mediaTtsFormat,
                        mediaSpeed = mediaTtsSpeed,
                        onMediaSizeChange = {
                            if (selectedCategory == ModelCategory.IMAGE) mediaImageSize = it else mediaVideoSize = it
                        },
                        onMediaQualityChange = { mediaImageQuality = it },
                        onMediaBackgroundChange = { mediaImageBackground = it },
                        onMediaOutputFormatChange = { mediaImageOutputFormat = it },
                        onMediaStyleChange = { mediaImageStyle = it },
                        onMediaModerationChange = { mediaImageModeration = it },
                        onMediaCountChange = { mediaImageCount = it },
                        onMediaSecondsChange = { mediaVideoSeconds = it },
                        onMediaAspectChange = { mediaVideoAspect = it },
                        onMediaResolutionChange = { mediaVideoResolution = it },
                        onMediaImageResolutionChange = { mediaImageResolution = it },
                        onMediaImageAspectChange = { mediaImageAspect = it },
                        onMediaImageFrameCountChange = { mediaImageFrameCount = it },
                        onMediaImageFrameDurationChange = { mediaImageFrameDuration = it },
                        onMediaVoiceChange = { mediaTtsVoice = it },
                        onMediaAudioFormatChange = { mediaTtsFormat = it },
                        onMediaSpeedChange = { mediaTtsSpeed = it },
                        attachments = attachments,
                        onAttachmentsChange = {
                            attachments = when {
                                selectedCategory == ModelCategory.TTS -> emptyList()
                                mediaMode -> it.take(1)
                                else -> it
                            }
                        },
                        screenPermissionsGranted = screenPermissionsGranted,
                        onOpenScreenPermission = onOpenScreenPermission,
                        onOpenSettings = {
                            inputMenuOpen = false
                            onOpenSettings()
                        },
                        onOpenApiSettings = {
                            inputMenuOpen = false
                            onOpenApiSettings()
                        },
                        onClose = { inputMenuOpen = false },
                    )
                }
                if (browserPreviewOpen && !browserOverlayOpen) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val topInset = innerPadding.calculateTopPadding()
                        val maxPanelH = (maxHeight - topInset).coerceAtLeast(0.dp)
                        val minPanelH = minOf(120.dp, maxPanelH)
                        val defaultH = (LocalConfiguration.current.screenHeightDp * 0.3f).dp
                        val panelH = (if (browserPreviewHeightDp > 0f) browserPreviewHeightDp.dp else defaultH)
                            .coerceIn(minPanelH, maxPanelH)
                        val minPanelW = minOf(240.dp, maxWidth)
                        val panelW = (if (browserPreviewWidthDp > 0f) browserPreviewWidthDp.dp else maxWidth * 0.86f)
                            .coerceIn(minPanelW, maxWidth)
                        val maxTop = (maxHeight - topInset - panelH).coerceAtLeast(0.dp)
                        val maxLeft = (maxWidth - panelW).coerceAtLeast(0.dp)
                        val topOffset = browserPreviewTopDp.dp.coerceIn(0.dp, maxTop)
                        val leftOffset = (if (browserPreviewLeftDp >= 0f) browserPreviewLeftDp.dp else (maxWidth - panelW) / 2)
                            .coerceIn(0.dp, maxLeft)
                        BrowserPreviewPanel(
                            modifier = Modifier
                                .offset(x = leftOffset, y = topInset + topOffset)
                                .width(panelW)
                                .height(panelH),
                            onMove = { dx, dy ->
                                val newLeft = (leftOffset + dx.dp).coerceIn(0.dp, maxLeft)
                                browserPreviewLeftDp = newLeft.value
                                browserPreviewTopDp = (browserPreviewTopDp + dy).coerceIn(0f, maxTop.value)
                            },
                            onResize = { dx, dy ->
                                val newW = (panelW + dx.dp).coerceIn(minPanelW, maxWidth)
                                val newH = (panelH + dy.dp).coerceIn(minPanelH, maxPanelH)
                                browserPreviewWidthDp = newW.value
                                browserPreviewHeightDp = newH.value
                                val newMaxTop = (maxHeight - topInset - newH).coerceAtLeast(0.dp)
                                val newMaxLeft = (maxWidth - newW).coerceAtLeast(0.dp)
                                browserPreviewTopDp = browserPreviewTopDp.coerceIn(0f, newMaxTop.value)
                                if (browserPreviewLeftDp >= 0f) {
                                    browserPreviewLeftDp = browserPreviewLeftDp.coerceIn(0f, newMaxLeft.value)
                                }
                            },
                            onFullscreen = {
                                browserPreviewOpen = false
                                onOpenBrowser()
                            },
                            onClose = { browserPreviewOpen = false },
                        )
                    }
                }
            }
        }
    }

    if (wide) {
        WideSidebarLayout(
            open = wideSidebarOpen,
            dark = dark,
            sessions = sessions,
            currentSessionId = currentSessionId,
            streamingIds = streamingSessions,
            unreadIds = unreadSessions,
            emptyIds = emptySessions,
            onNew = onNewSession,
            onSelect = onSelectSession,
            onDelete = onDeleteSession,
            onDeleteMany = onDeleteSessions,
            onRename = onRenameSession,
            onTogglePin = onTogglePin,
            onOpenSettings = onOpenSettings,
            onOpenTasks = onOpenTasks,
            onOpenBrowser = onOpenBrowser,
            onOpenSkills = onOpenSkills,
            chatArea = chatArea,
        )
    } else {
        NarrowSidebarLayout(
            open = sidebarOpen,
            dark = dark,
            sessions = sessions,
            currentSessionId = currentSessionId,
            streamingIds = streamingSessions,
            unreadIds = unreadSessions,
            emptyIds = emptySessions,
            onNew = onNewSession,
            onSelect = onSelectSession,
            onDelete = onDeleteSession,
            onDeleteMany = onDeleteSessions,
            onRename = onRenameSession,
            onTogglePin = onTogglePin,
            onOpenSettings = onOpenSettings,
            onOpenTasks = onOpenTasks,
            onOpenBrowser = onOpenBrowser,
            onOpenSkills = onOpenSkills,
            chatArea = chatArea,
        )
    }

    if (contextPanelOpen) {
        val latestSummary = messagesState.value.lastOrNull {
            it.role == SessionRepository.SUMMARY_ROLE
        }
        ContextPanelDialog(
            usage = contextUsage,
            thresholdPercent = settings.compressThresholdPercent,
            status = currentSessionId?.let { compressionBySession[it] },
            latestSummary = latestSummary,
            streaming = isStreaming,
            onCompress = { viewModel.compressContextNow() },
            onDismiss = { contextPanelOpen = false },
        )
    }

    val pendingDelete = pendingQueueDeleteId?.let { id ->
        queuedForCurrent.firstOrNull { it.id == id }
    }
    if (pendingDelete != null) {
        val rawLabel = pendingDelete.text
        val deleteLabel = if (rawLabel.isBlank()) {
            stringResource(R.string.chat_queue_attachment)
        } else {
            rawLabel.take(40)
        }
        AlertDialog(
            onDismissRequest = { pendingQueueDeleteId = null },
            title = { Text(stringResource(R.string.chat_queue_delete_title)) },
            text = { Text(stringResource(R.string.chat_queue_delete_message, deleteLabel)) },
            confirmButton = {
                TextButton(onClick = {
                    currentSessionId?.let { viewModel.removeQueuedMessage(it, pendingDelete.id) }
                    pendingQueueDeleteId = null
                }) {
                    Text(
                        stringResource(R.string.chat_queue_delete_confirm),
                        color = xmDanger(dark),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingQueueDeleteId = null }) {
                    Text(stringResource(R.string.chat_queue_delete_cancel))
                }
            },
        )
    }

    if (workspacePickerOpen) {
        WorkspacePickerDialog(
            currentName = workspaceDirName(currentWorkspacePath),
            onDismiss = { workspacePickerOpen = false },
            onPick = { name, createNew ->
                viewModel.applyWorkspace(name, createNew) { ok, message ->
                    if (ok) {
                        android.widget.Toast.makeText(
                            context,
                            context.getString(R.string.chat_workspace_bound, name),
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                        workspacePickerOpen = false
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            message ?: context.getString(
                                R.string.chat_workspace_failed,
                                context.getString(R.string.chat_workspace_invalid),
                            ),
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
        )
    }
}


@Composable
private fun WideSidebarLayout(
    open: MutableState<Boolean>,
    dark: Boolean,
    sessions: List<SessionEntity>,
    currentSessionId: String?,
    streamingIds: Set<String>,
    unreadIds: Set<String>,
    emptyIds: Set<String>,
    onNew: () -> Unit,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDeleteMany: (List<String>) -> Unit,
    onRename: (String, String) -> Unit,
    onTogglePin: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenSkills: () -> Unit,
    chatArea: @Composable () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    LaunchedEffect(open.value) { if (open.value) focusManager.clearFocus() }
    Row(Modifier.fillMaxSize()) {
        if (open.value) {
            val wideNeu = LocalUiStyle.current == UiStyle.NEUMORPHIC
            Surface(
                color = xmSurface(dark),
                shadowElevation = if (wideNeu) 2.dp else 0.dp,
                modifier = Modifier.fillMaxHeight(),
            ) {
                SessionSidebar(
                    sessions = sessions,
                    currentSessionId = currentSessionId,
                    streamingIds = streamingIds,
                    unreadIds = unreadIds,
                    emptyIds = emptyIds,
                    onNew = onNew,
                    onSelect = onSelect,
                    onDelete = onDelete,
                    onDeleteMany = onDeleteMany,
                    onRename = onRename,
                    onTogglePin = onTogglePin,
                    onOpenSettings = onOpenSettings,
                    onOpenTasks = onOpenTasks,
                    onOpenBrowser = onOpenBrowser,
                    onOpenSkills = onOpenSkills,
                    widthDp = 240.dp,
                )
            }
            if (!wideNeu) {
                VerticalDivider(color = xmBorder(dark))
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            chatArea()
        }
    }
}

@Composable
private fun NarrowSidebarLayout(
    open: MutableState<Boolean>,
    dark: Boolean,
    sessions: List<SessionEntity>,
    currentSessionId: String?,
    streamingIds: Set<String>,
    unreadIds: Set<String>,
    emptyIds: Set<String>,
    onNew: () -> Unit,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDeleteMany: (List<String>) -> Unit,
    onRename: (String, String) -> Unit,
    onTogglePin: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenSkills: () -> Unit,
    chatArea: @Composable () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    LaunchedEffect(open.value) { if (open.value) focusManager.clearFocus() }
    val drawerWidth = run {
        val config = LocalConfiguration.current
        (config.screenWidthDp * 0.45f)
            .coerceAtLeast(240f)
            .coerceAtMost(config.screenWidthDp * 0.92f)
            .dp
    }
    val drawerWidthPx = with(LocalDensity.current) { drawerWidth.toPx() }
    val sidebarProgress by animateFloatAsState(
        targetValue = if (open.value) 1f else 0f,
        animationSpec = tween(AppAnim.EnterMs, easing = AppAnim.Easing),
        label = "sidebarPush",
    )
    BackHandler(enabled = open.value) { open.value = false }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = sidebarProgress * drawerWidthPx },
        ) {
            chatArea()
        }
        if (open.value) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = sidebarProgress * 0.45f }
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { open.value = false },
            )
        }
        val drawerNeu = LocalUiStyle.current == UiStyle.NEUMORPHIC
        val drawerShape = RoundedCornerShape(topEnd = uiRadius(24.dp), bottomEnd = uiRadius(24.dp))
        val drawerShadow = rememberNeuShadowStyle(dark)
        Surface(
            color = xmSurface(dark),
            shape = drawerShape,
            border = if (drawerNeu) null else BorderStroke(uiBorderWidth(), xmBorder(dark)),
            shadowElevation = if (drawerNeu) 0.dp else 8.dp,
            modifier = Modifier
                .fillMaxHeight()
                .width(drawerWidth)
                .graphicsLayer { translationX = (sidebarProgress - 1f) * drawerWidthPx }
                .then(
                    if (drawerNeu) {
                        Modifier.neumorphicRaised(drawerShape, drawerShadow, intensity = 0.6f)
                    } else {
                        Modifier
                    },
                ),
        ) {
            SessionSidebar(
                sessions = sessions,
                currentSessionId = currentSessionId,
                streamingIds = streamingIds,
                unreadIds = unreadIds,
                emptyIds = emptyIds,
                onNew = {
                    onNew()
                    open.value = false
                },
                onSelect = {
                    onSelect(it)
                    open.value = false
                },
                onDelete = onDelete,
                onDeleteMany = onDeleteMany,
                onRename = onRename,
                onTogglePin = onTogglePin,
                onOpenSettings = {
                    open.value = false
                    onOpenSettings()
                },
                onOpenTasks = {
                    open.value = false
                    onOpenTasks()
                },
                onOpenBrowser = {
                    open.value = false
                    onOpenBrowser()
                },
                onOpenSkills = {
                    open.value = false
                    onOpenSkills()
                },
                widthDp = drawerWidth,
            )
        }
    }
}

@Composable
private fun SessionSidebar(
    sessions: List<SessionEntity>,
    currentSessionId: String?,
    streamingIds: Set<String>,
    unreadIds: Set<String>,
    emptyIds: Set<String>,
    onNew: () -> Unit,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDeleteMany: (List<String>) -> Unit,
    onRename: (String, String) -> Unit,
    onTogglePin: (String) -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenTasks: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onOpenSkills: () -> Unit = {},
    widthDp: Dp? = null,
) {
    val dark = isDark()
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    val neuShadow = rememberNeuShadowStyle(dark)
    val visibleSessions = remember(sessions, emptyIds) { sessions.filter { it.id !in emptyIds } }
    val pinnedSessions = remember(visibleSessions) { visibleSessions.filter { it.pinned } }
    val recentSessions = remember(visibleSessions) { visibleSessions.filterNot { it.pinned } }
    val sideWidth = widthDp ?: (LocalConfiguration.current.screenWidthDp * 0.45f).dp
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var confirmBatchDelete by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var editText by remember { mutableStateOf("") }
    var deletingId by remember { mutableStateOf<String?>(null) }
    val sidebarListState = rememberLazyListState()
    val topSessionId = visibleSessions.firstOrNull()?.id
    LaunchedEffect(topSessionId) { sidebarListState.scrollToItem(0) }
    Column(
        Modifier
            .fillMaxSize()
            .width(sideWidth)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 6.dp)
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (neu) {
                Box(
                    Modifier
                        .size(44.dp)
                        .neumorphicRaised(CircleShape, neuShadow, intensity = 0.4f)
                        .clip(CircleShape)
                        .background(xmSurface(dark)),
                    contentAlignment = Alignment.Center,
                ) {
                    AvatarImage(null, 36.dp)
                }
            } else {
                AvatarImage(null, 38.dp)
            }
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                color = xmText(dark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        SidebarSecondaryButton(rememberVectorPainter(Icons.Filled.Add), stringResource(R.string.chat_new_chat)) { onNew() }
        Spacer(Modifier.height(8.dp))
        if (TASKS_FEATURE_ENABLED) {
            SidebarSecondaryButton(rememberVectorPainter(Icons.Filled.List), stringResource(R.string.chat_tasks)) { onOpenTasks() }
            Spacer(Modifier.height(8.dp))
        }
        SidebarSecondaryButton(rememberVectorPainter(GlobeIcon), stringResource(R.string.chat_browser)) { onOpenBrowser() }
        Spacer(Modifier.height(8.dp))
        SidebarSecondaryButton(rememberVectorPainter(SkillStoreIcon), stringResource(R.string.skill_store_entry)) { onOpenSkills() }
        Spacer(Modifier.height(8.dp))
        SidebarSecondaryButton(rememberVectorPainter(Icons.Filled.Settings), stringResource(R.string.chat_settings)) { onOpenSettings() }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (selectionMode) stringResource(R.string.chat_selected_count, selectedIds.size)
                else stringResource(R.string.chat_recent_sessions),
                style = MaterialTheme.typography.labelSmall,
                color = if (selectionMode) xmPrimary(dark) else xmMuted(dark),
                modifier = Modifier.weight(1f),
            )
            if (!selectionMode && visibleSessions.isNotEmpty()) {
                Text(
                    stringResource(R.string.chat_select),
                    style = MaterialTheme.typography.labelSmall,
                    color = xmPrimary(dark),
                    modifier = Modifier
                        .then(
                            if (neu) {
                                Modifier.neumorphicRaised(uiShape(8.dp), neuShadow, intensity = 0.3f)
                            } else {
                                Modifier.border(uiBorderWidth(), xmBorder(dark), uiShape(8.dp))
                            },
                        )
                        .clip(uiShape(8.dp))
                        .background(if (neu) xmSurface(dark) else Color.Transparent)
                        .clickable {
                            selectionMode = true
                            selectedIds = emptySet()
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
        LazyColumn(
            state = sidebarListState,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 10.dp),
        ) {
            if (pinnedSessions.isNotEmpty()) {
                item(key = "section_pinned") {
                    SidebarSectionLabel(stringResource(R.string.chat_pinned_section), dark)
                }
                items(pinnedSessions, key = { it.id }) { session ->
                    SessionRow(
                        modifier = Modifier.animateItem(),
                        session = session,
                        selected = session.id == currentSessionId,
                        streaming = session.id in streamingIds,
                        unread = session.id in unreadIds,
                        selectionMode = selectionMode,
                        checked = session.id in selectedIds,
                        onSelect = {
                            if (selectionMode) {
                                selectedIds = if (session.id in selectedIds) {
                                    selectedIds - session.id
                                } else {
                                    selectedIds + session.id
                                }
                            } else {
                                onSelect(session.id)
                            }
                        },
                        onRename = {
                            editText = session.title
                            editingId = session.id
                        },
                        onTogglePin = { onTogglePin(session.id) },
                        onDelete = { deletingId = session.id },
                    )
                }
            }
            items(recentSessions, key = { it.id }) { session ->
                SessionRow(
                    modifier = Modifier.animateItem(),
                    session = session,
                    selected = session.id == currentSessionId,
                    streaming = session.id in streamingIds,
                    unread = session.id in unreadIds,
                    selectionMode = selectionMode,
                    checked = session.id in selectedIds,
                    onSelect = {
                        if (selectionMode) {
                            selectedIds = if (session.id in selectedIds) {
                                selectedIds - session.id
                            } else {
                                selectedIds + session.id
                            }
                        } else {
                            onSelect(session.id)
                        }
                    },
                    onRename = {
                        editText = session.title
                        editingId = session.id
                    },
                    onTogglePin = { onTogglePin(session.id) },
                    onDelete = { deletingId = session.id },
                )
            }
            if (visibleSessions.isEmpty()) {
                item(key = "section_empty") { SidebarEmptyHint() }
            }
        }

        if (neu) {
            Spacer(Modifier.height(10.dp))
        } else {
            HorizontalDivider(color = xmBorder(dark))
        }
        if (selectionMode) {
            val allSelected = selectedIds.size == visibleSessions.size && visibleSessions.isNotEmpty()
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        selectedIds = if (allSelected) emptySet() else visibleSessions.map { it.id }.toSet()
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) {
                    Text(if (allSelected) stringResource(R.string.chat_clear_selection) else stringResource(R.string.chat_select_all), style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = { confirmBatchDelete = true },
                    enabled = selectedIds.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) {
                    Text(
                        stringResource(R.string.chat_delete_selected),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selectedIds.isEmpty()) xmMuted(dark) else xmDanger(dark),
                    )
                }
                TextButton(
                    onClick = {
                        selectionMode = false
                        selectedIds = emptySet()
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) {
                    Text(stringResource(R.string.chat_cancel), style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        editingId?.let { id ->
            AlertDialog(
                onDismissRequest = { editingId = null },
                title = { Text(stringResource(R.string.chat_edit_title)) },
                text = {
                    OutlinedTextField(
                        value = editText,
                        onValueChange = { if (it.length <= 10) editText = it },
                        label = { Text(stringResource(R.string.chat_title_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onRename(id, editText.trim())
                            editingId = null
                        },
                        enabled = editText.isNotBlank(),
                    ) { Text(stringResource(R.string.chat_save)) }
                },
                dismissButton = {
                    TextButton(onClick = { editingId = null }) { Text(stringResource(R.string.chat_cancel)) }
                },
            )
        }

        deletingId?.let { id ->
            AlertDialog(
                onDismissRequest = { deletingId = null },
                title = { Text(stringResource(R.string.chat_delete_session)) },
                text = { Text(stringResource(R.string.chat_delete_session_confirm)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onDelete(id)
                            deletingId = null
                        },
                    ) { Text(stringResource(R.string.chat_delete_selected)) }
                },
                dismissButton = {
                    TextButton(onClick = { deletingId = null }) { Text(stringResource(R.string.chat_cancel)) }
                },
            )
        }

        if (confirmBatchDelete) {
            val count = selectedIds.size
            AlertDialog(
                onDismissRequest = { confirmBatchDelete = false },
                title = { Text(stringResource(R.string.chat_delete_session)) },
                text = { Text(stringResource(R.string.chat_delete_sessions_confirm, count)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onDeleteMany(selectedIds.toList())
                            confirmBatchDelete = false
                            selectionMode = false
                            selectedIds = emptySet()
                        },
                    ) { Text(stringResource(R.string.chat_delete_selected), color = xmDanger(dark)) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmBatchDelete = false }) { Text(stringResource(R.string.chat_cancel)) }
                },
            )
        }
    }
}

@Composable
private fun SessionRow(
    session: SessionEntity,
    selected: Boolean,
    streaming: Boolean,
    unread: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onTogglePin: () -> Unit = {},
    selectionMode: Boolean = false,
    checked: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val dark = isDark()
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    val neuShadow = rememberNeuShadowStyle(dark)
    val rowShape = uiShape(if (neu) 16.dp else 12.dp)
    var menu by remember { mutableStateOf(false) }
    val highlighted = if (selectionMode) checked else selected
    val highlightColor by animateColorAsState(
        targetValue = if (highlighted) {
            if (neu) xmSurface(dark) else xmPrimarySoft(dark)
        } else {
            Color.Transparent
        },
        animationSpec = AppAnim.colorSpec<Color>(),
        label = "sessionRowHighlight",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (neu) 3.dp else 0.dp,
                vertical = if (neu) 3.dp else 1.dp,
            )
            .then(
                if (neu && highlighted) {
                    Modifier.neumorphicRaised(rowShape, neuShadow, intensity = 0.5f)
                } else {
                    Modifier
                },
            )
            .clip(rowShape)
            .background(highlightColor)
            .clickable(onClick = onSelect)
            .padding(
                start = 14.dp,
                end = 6.dp,
                top = if (neu) 9.dp else 7.dp,
                bottom = if (neu) 9.dp else 7.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                session.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
                color = if (highlighted) xmPrimary(dark) else xmText(dark),
            )
            Spacer(Modifier.height(2.dp))
            val timeText = remember(session.id, session.updatedAt) { formatSessionTime(session.updatedAt) }
            Text(
                timeText,
                style = MaterialTheme.typography.labelSmall,
                color = xmMuted(dark),
            )
        }
        if (session.pinned) {
            Spacer(Modifier.width(6.dp))
            Icon(
                rememberVectorPainter(PushPinIcon),
                null,
                modifier = Modifier.size(12.dp),
                tint = if (highlighted) xmPrimary(dark) else xmMuted(dark),
            )
        }
        if (streaming) {
            Spacer(Modifier.width(6.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(11.dp),
                strokeWidth = 1.5.dp,
                color = xmPrimary(dark),
            )
        } else if (unread) {
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(7.dp)
                    .background(Color(0xFF396655), CircleShape),
            )
        }
        if (selectionMode) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(if (checked) xmPrimary(dark) else Color.Transparent)
                    .border(uiBorderWidth(), if (checked) xmPrimary(dark) else xmBorder(dark), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) Icon(rememberVectorPainter(Icons.Filled.Check), null, Modifier.size(12.dp), tint = xmOnPrimary(dark))
            }
        } else {
            Box {
                val moreLabel = stringResource(R.string.chat_more_actions)
                val renameLabel = stringResource(R.string.chat_rename)
                val deleteLabel = stringResource(R.string.chat_delete_selected)
                val pinLabel = stringResource(
                    if (session.pinned) R.string.chat_unpin else R.string.chat_pin,
                )
                IconButton(
                    onClick = { menu = true },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        rememberVectorPainter(Icons.Filled.MoreVert),
                        moreLabel,
                        modifier = Modifier.size(16.dp),
                        tint = if (menu) xmPrimary(dark) else xmMuted(dark),
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(pinLabel) },
                        leadingIcon = { Icon(rememberVectorPainter(PushPinIcon), null, Modifier.size(16.dp)) },
                        onClick = {
                            menu = false
                            onTogglePin()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(renameLabel) },
                        leadingIcon = { Icon(rememberVectorPainter(Icons.Filled.Edit), null, Modifier.size(16.dp)) },
                        onClick = {
                            menu = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(deleteLabel, color = xmDanger(dark)) },
                        leadingIcon = { Icon(rememberVectorPainter(Icons.Filled.Delete), null, Modifier.size(16.dp), tint = xmDanger(dark)) },
                        onClick = {
                            menu = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarSectionLabel(text: String, dark: Boolean) {
    Text(
        text,
        modifier = Modifier.padding(start = 14.dp, end = 12.dp, top = 6.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        color = xmMuted(dark),
    )
}

@Composable
private fun SidebarEmptyHint() {
    val dark = isDark()
    Text(
        stringResource(R.string.chat_sessions_empty),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 28.dp),
        style = MaterialTheme.typography.labelMedium,
        color = xmMuted(dark),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun SidebarSecondaryButton(icon: Painter, label: String, onClick: () -> Unit) {
    val dark = isDark()
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    val capsule = CircleShape
    val neuShadow = rememberNeuShadowStyle(dark)
    Surface(
        onClick = onClick,
        shape = capsule,
        color = xmSurface(dark),
        border = if (neu) null else BorderStroke(uiBorderWidth(), xmBorder(dark)),
        shadowElevation = if (neu) 0.dp else 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .heightIn(min = 44.dp)
            .then(
                if (neu) {
                    Modifier.neumorphicRaised(capsule, neuShadow, intensity = 0.45f)
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painter = icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = xmPrimary(dark))
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = xmText(dark),
                maxLines = 1,
            )
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatTopBar(
    title: String,
    onMenu: () -> Unit,
    contextUsed: Int,
    contextTotal: Int,
    compression: CompressionStatus? = null,
    onContextClick: () -> Unit = {},
    onOpenBrowserPreview: () -> Unit = {},
    browserPreviewOpen: Boolean = false,
    transparent: Boolean = true,
) {
    val dark = isDark()
    val topStyle = LocalUiStyle.current
    val titleShape = CircleShape
    val titleNeuShadow = rememberNeuShadowStyle(dark)
    TopAppBar(
        title = {
            Surface(
                shape = titleShape,
                color = xmFrost(dark),
                border = if (topStyle == UiStyle.NEUMORPHIC) null else BorderStroke(uiBorderWidth(), xmBorder(dark)),
                shadowElevation = if (topStyle == UiStyle.NEUMORPHIC) 0.dp else 2.dp,
                modifier = Modifier.then(
                    if (topStyle == UiStyle.NEUMORPHIC) {
                        Modifier.neumorphicRaised(titleShape, titleNeuShadow, intensity = 0.4f)
                    } else {
                        Modifier
                    },
                ),
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = xmText(dark),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onMenu) {
                Icon(rememberVectorPainter(Icons.Filled.Menu), stringResource(R.string.chat_menu), tint = xmTextSub(dark))
            }
        },
        actions = {
            IconButton(onClick = onOpenBrowserPreview) {
                Icon(
                    rememberVectorPainter(if (browserPreviewOpen) Icons.Filled.Close else GlobeIcon),
                    stringResource(if (browserPreviewOpen) R.string.chat_browser_close else R.string.chat_browser),
                    tint = xmTextSub(dark),
                )
            }
            CompressionBadge(status = compression)
            ContextUsageIndicator(used = contextUsed, total = contextTotal, onClick = onContextClick)
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = when {
                AppColors.topBarOverride() != null -> AppColors.topBar(dark, topStyle)
                transparent -> Color.Transparent
                else -> xmSurface(dark)
            },
            titleContentColor = xmText(dark),
            navigationIconContentColor = xmTextSub(dark),
            actionIconContentColor = xmTextSub(dark),
        ),
    )
}

private fun formatContextCount(n: Int): String {
    if (n < 1000) return n.toString()
    val k = n / 1000.0
    return if (k < 10) "${Math.round(k * 10) / 10.0}k" else "${Math.round(k)}k"
}

@Composable
private fun CompressionBadge(status: CompressionStatus?) {
    val phase = status?.phase ?: return
    val dark = isDark()
    val badgeStyle = LocalUiStyle.current
    val textStyle = MaterialTheme.typography.labelSmall.copy(
        shadow = if (badgeStyle == UiStyle.NEUMORPHIC) {
            Shadow(AppColors.pageBg(dark, badgeStyle).copy(alpha = 0.92f), blurRadius = 12f)
        } else {
            Shadow(Color.Black.copy(alpha = 0.45f), blurRadius = 10f)
        },
    )
    Row(
        modifier = Modifier.padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (phase) {
            ContextCompressionPhase.COMPRESSING -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(11.dp),
                    strokeWidth = 1.5.dp,
                    color = xmPrimary(dark),
                )
                Spacer(Modifier.width(5.dp))
                Text(stringResource(R.string.chat_compressing), style = textStyle, color = xmTextSub(dark), maxLines = 1)
            }
            ContextCompressionPhase.DONE -> {
                Text(stringResource(R.string.chat_compression_done), style = textStyle, color = xmPrimary(dark), maxLines = 1)
            }
            ContextCompressionPhase.FAILED -> {
                Text(stringResource(R.string.chat_compression_failed), style = textStyle, color = xmDanger(dark), maxLines = 1)
            }
        }
    }
}

@Composable
private fun CompressionRecordCard(item: ChatItem) {
    val dark = isDark()
    var expanded by remember(item.id) { mutableStateOf(false) }
    val meta = item.compression
    val stats = if (meta != null && meta.beforeTokens > 0) {
        stringResource(
            R.string.chat_compression_card_stats,
            meta.compressedCount,
            formatContextCount(meta.beforeTokens),
            formatContextCount(meta.afterTokens),
            formatSessionTime(item.createdAt),
        )
    } else {
        stringResource(
            R.string.chat_compression_card_legacy,
            item.content.length,
            formatSessionTime(item.createdAt),
        )
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        val cardShape = RoundedCornerShape(uiRadius(14.dp))
        val recordNeu = UiStyleState.current == UiStyle.NEUMORPHIC
        val recordNeuShadow = rememberNeuShadowStyle(dark)
        Surface(
            shape = cardShape,
            color = xmSurfaceSunken(dark),
            border = if (recordNeu) null else BorderStroke(uiBorderWidth(), xmBorder(dark)),
            modifier = Modifier
                .widthIn(max = bubbleMaxWidth())
                .then(
                    if (recordNeu) Modifier.neumorphicInset(cardShape, recordNeuShadow, intensity = 0.75f) else Modifier,
                )
                .clickable { expanded = !expanded },
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        rememberVectorPainter(Icons.Filled.List),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = xmPrimary(dark),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        stringResource(R.string.chat_compression_card_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = xmText(dark),
                        maxLines = 1,
                    )
                    Spacer(Modifier.weight(1f))
                    if (meta != null) {
                        Text(
                            stringResource(
                                if (meta.trigger == "manual") {
                                    R.string.chat_compression_trigger_manual
                                } else {
                                    R.string.chat_compression_trigger_auto
                                },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = xmMuted(dark),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(
                        if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = xmMuted(dark),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stats,
                    style = MaterialTheme.typography.labelSmall,
                    color = xmMuted(dark),
                )
                AnimatedVisibility(visible = expanded) {
                    Column {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = xmBorder(dark))
                        Spacer(Modifier.height(8.dp))
                        SelectionContainer {
                            Text(
                                item.content,
                                style = MaterialTheme.typography.bodySmall,
                                color = xmTextSub(dark),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompressingBubble(avatarPath: String?) {
    val dark = isDark()
    val shell = buildBubbleShell(
        bubbleStyle = LocalBubbleStyle.current,
        isUser = false,
        isError = false,
        dark = dark,
        baseShape = uiShape(20.dp),
    )
    val shape = shell.shape
    val bg = shell.bg
    val fg = shell.fg
    val appear = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(visibleState = appear, enter = CardEnter) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.Top,
        ) {
            AvatarImage(avatarPath, 32.dp)
            Spacer(Modifier.width(8.dp))
            Surface(shape = shape, color = bg, border = shell.border) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ThinkingDots(fg)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.chat_compressing_bubble),
                        style = MaterialTheme.typography.bodyMedium,
                        color = fg,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextRing(
    diameter: Dp,
    stroke: Dp,
    ratio: Float,
    ringColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(diameter)) {
        val strokePx = stroke.toPx()
        val arcSize = Size(diameter.toPx() - strokePx, diameter.toPx() - strokePx)
        val topLeft = Offset(strokePx / 2f, strokePx / 2f)
        val cap = Stroke(width = strokePx, cap = StrokeCap.Round)
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = cap,
        )
        if (ratio > 0f) {
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * ratio.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = cap,
            )
        }
    }
}

@Composable
private fun ContextUsageIndicator(used: Int, total: Int, onClick: () -> Unit = {}) {
    val dark = isDark()
    val ratio = if (total <= 0) 0f else (used.toFloat() / total).coerceIn(0f, 1f)
    val ringDesc = stringResource(R.string.chat_context_usage, formatContextCount(used), formatContextCount(total))
    val accent = if (ratio >= 0.9f) xmDanger(dark) else xmPrimary(dark)
    val ringColor by animateColorAsState(
        targetValue = accent,
        animationSpec = AppAnim.colorSpec(),
        label = "contextRingColor",
    )
    val trackColor = xmSurfaceSunken(dark)
    val tileShape = uiShape(11.dp)
    Box(
        modifier = Modifier
            .padding(start = 4.dp, end = 8.dp)
            .size(36.dp)
            .clip(tileShape)
            .background(xmSurface(dark).copy(alpha = 0.72f))
            .border(uiBorderWidth(), xmMuted(dark).copy(alpha = 0.4f), tileShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = ringDesc },
        contentAlignment = Alignment.Center,
    ) {
        ContextRing(
            diameter = 26.dp,
            stroke = 2.5.dp,
            ratio = ratio,
            ringColor = ringColor,
            trackColor = trackColor,
        )
        Text(
            "${Math.round(ratio * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = ringColor,
        )
    }
}

@Composable
private fun ContextPanelDialog(
    usage: ContextUsage,
    thresholdPercent: Int,
    status: CompressionStatus?,
    latestSummary: ChatItem?,
    streaming: Boolean,
    onCompress: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dark = isDark()
    val meta = latestSummary?.compression
    val thresholdTokens = ((usage.total.toLong() * thresholdPercent) / 100).toInt()
    val compressing = status?.phase == ContextCompressionPhase.COMPRESSING
    val danger = usage.ratio >= 0.9f
    val accentColor = if (danger) xmDanger(dark) else xmPrimary(dark)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_context_panel_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(contentAlignment = Alignment.Center) {
                        ContextRing(
                            diameter = 54.dp,
                            stroke = 5.dp,
                            ratio = usage.ratio,
                            ringColor = accentColor,
                            trackColor = xmSurfaceSunken(dark),
                        )
                        Text(
                            "${Math.round(usage.ratio * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = accentColor,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            formatContextCount(usage.used),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (danger) xmDanger(dark) else xmText(dark),
                        )
                        Text(
                            stringResource(R.string.chat_context_panel_total, formatContextCount(usage.total)),
                            style = MaterialTheme.typography.labelMedium,
                            color = xmMuted(dark),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { usage.ratio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = accentColor,
                    trackColor = xmSurfaceSunken(dark),
                )
                Spacer(Modifier.height(6.dp))
                PanelInfoRow(
                    label = stringResource(R.string.chat_context_panel_label_threshold),
                    value = stringResource(
                        R.string.chat_context_panel_threshold_value,
                        thresholdPercent,
                        formatContextCount(thresholdTokens),
                    ),
                    dark = dark,
                )
                HorizontalDivider(color = xmBorder(dark))
                PanelInfoRow(
                    label = stringResource(R.string.chat_context_panel_label_summary),
                    value = when {
                        meta != null -> buildString {
                            append(
                                stringResource(
                                    R.string.chat_context_panel_summary_stats,
                                    meta.compressedCount,
                                    formatContextCount((meta.beforeTokens - meta.afterTokens).coerceAtLeast(0)),
                                ),
                            )
                            val at = formatSessionTime(meta.createdAt.takeIf { it > 0 } ?: (latestSummary?.createdAt ?: 0L))
                            if (at.isNotEmpty()) append('\n').append(at)
                        }
                        latestSummary != null -> stringResource(
                            R.string.chat_context_panel_legacy_summary,
                            latestSummary.content.length,
                        )
                        else -> stringResource(R.string.chat_context_panel_no_summary)
                    },
                    dark = dark,
                    valueColor = when {
                        meta != null -> xmTextSub(dark)
                        else -> xmMuted(dark)
                    },
                )
                when (status?.phase) {
                    ContextCompressionPhase.COMPRESSING -> {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 1.5.dp,
                                color = xmPrimary(dark),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.chat_context_panel_compressing),
                                style = MaterialTheme.typography.bodySmall,
                                color = xmTextSub(dark),
                            )
                        }
                    }
                    ContextCompressionPhase.DONE -> status?.let { s ->
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(
                                R.string.chat_context_panel_success,
                                formatContextCount(s.beforeTokens),
                                formatContextCount(s.afterTokens),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = xmPrimary(dark),
                        )
                    }
                    ContextCompressionPhase.FAILED -> status?.let { s ->
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(
                                R.string.chat_context_panel_failed,
                                s.message.orEmpty(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = xmDanger(dark),
                        )
                    }
                    null -> Unit
                }
                if (streaming) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.chat_context_panel_busy),
                        style = MaterialTheme.typography.bodySmall,
                        color = xmMuted(dark),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.chat_context_panel_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = xmMuted(dark),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onCompress, enabled = !streaming && !compressing) {
                Text(
                    stringResource(
                        if (compressing) R.string.chat_context_panel_compressing
                        else R.string.chat_context_panel_compress_now,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.chat_context_panel_close))
            }
        },
    )
}

@Composable
private fun PanelInfoRow(
    label: String,
    value: String,
    dark: Boolean,
    valueColor: Color = xmTextSub(dark),
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = xmMuted(dark),
            modifier = Modifier.padding(top = 1.dp),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = valueColor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}


private fun resolveThinkingKeys(entry: RemoteModelEntry?): List<String> {
    val configured = ThinkingLevels.sanitize(entry?.thinkingLevels.orEmpty())
        .ifEmpty {
            if (entry != null && entry.providerId.isNotBlank()) {
                ThinkingLevels.sanitize(ProviderModelDefaults.inferThinkingLevels(entry.upstreamModelId))
            } else {
                emptyList()
            }
        }
    return if (configured.isEmpty()) emptyList() else listOf("off") + ThinkingLevels.ordered(configured)
}

@Composable
private fun thinkingOptionLabel(key: String): String = when (key) {
    "off" -> stringResource(R.string.chat_thinking_off)
    "default" -> stringResource(R.string.chat_thinking_default)
    "none" -> stringResource(R.string.chat_thinking_none)
    "low" -> stringResource(R.string.chat_thinking_low)
    "medium" -> stringResource(R.string.chat_thinking_medium)
    "high" -> stringResource(R.string.chat_thinking_high)
    "xhigh" -> stringResource(R.string.chat_thinking_xhigh)
    "adaptive" -> stringResource(R.string.chat_thinking_adaptive)
    "extended" -> stringResource(R.string.chat_thinking_extended)
    "max" -> stringResource(R.string.chat_thinking_max)
    else -> key
}

@Composable
private fun ControlDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = isDark()
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = uiShape(16.dp),
        containerColor = xmFrost(dark),
        border = BorderStroke(uiBorderWidth(), xmBorder(dark)),
        content = content,
    )
}

@Composable
private fun ModelTagChips(tags: List<String>, dark: Boolean) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .padding(top = 3.dp)
            .horizontalScroll(rememberScrollState()),
    ) {
        tags.forEach { tag ->
            Text(
                text = tag,
                style = MaterialTheme.typography.labelSmall,
                color = xmPrimary(dark),
                maxLines = 1,
                modifier = Modifier
                    .background(xmPrimarySoft(dark), uiShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }
}

private enum class InputMenuPanel { ROOT, MODELS, MODEL_PROVIDER, THINKING, SCREEN, SKILLS }

private data class ModelProviderGroup(
    val label: String,
    val models: List<RemoteModelEntry>,
)

@Composable
private fun InputActionMenu(
    settings: AppSettings,
    customModels: List<RemoteModelEntry>,
    modelNotice: String?,
    selectedModelId: String,
    onSelectModel: (String) -> Unit,
    mode: String,
    onModeChange: (String) -> Unit,
    skills: List<InstalledSkill>,
    selectedSkillIds: Set<String>,
    onToggleSkill: (InstalledSkill) -> Unit,
    onClearSkills: () -> Unit,
    onOpenSkills: () -> Unit,
    mediaCategory: String,
    mediaOptions: MediaOptions,
    mediaSize: String,
    mediaCount: Int,
    mediaSeconds: String,
    mediaAspect: String,
    mediaResolution: String,
    mediaQuality: String,
    mediaBackground: String,
    mediaOutputFormat: String,
    mediaStyle: String,
    mediaModeration: String,
    mediaImageResolution: String,
    mediaImageAspect: String,
    mediaImageFrameCount: String,
    mediaImageFrameDuration: String,
    mediaVoice: String,
    mediaAudioFormat: String,
    mediaSpeed: String,
    onMediaSizeChange: (String) -> Unit,
    onMediaCountChange: (Int) -> Unit,
    onMediaSecondsChange: (String) -> Unit,
    onMediaAspectChange: (String) -> Unit,
    onMediaResolutionChange: (String) -> Unit,
    onMediaQualityChange: (String) -> Unit,
    onMediaBackgroundChange: (String) -> Unit,
    onMediaOutputFormatChange: (String) -> Unit,
    onMediaStyleChange: (String) -> Unit,
    onMediaModerationChange: (String) -> Unit,
    onMediaImageResolutionChange: (String) -> Unit,
    onMediaImageAspectChange: (String) -> Unit,
    onMediaImageFrameCountChange: (String) -> Unit,
    onMediaImageFrameDurationChange: (String) -> Unit,
    onMediaVoiceChange: (String) -> Unit,
    onMediaAudioFormatChange: (String) -> Unit,
    onMediaSpeedChange: (String) -> Unit,
    attachments: List<Attachment>,
    onAttachmentsChange: (List<Attachment>) -> Unit,
    screenPermissionsGranted: Boolean,
    onOpenScreenPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenApiSettings: () -> Unit,
    onClose: () -> Unit,
) {
    val dark = isDark()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    val neuShadow = rememberNeuShadowStyle(dark)
    val shape = uiShape(14.dp)
    val mediaMode = mediaCategory == ModelCategory.IMAGE || mediaCategory == ModelCategory.VIDEO ||
        mediaCategory == ModelCategory.TTS
    var panel by remember { mutableStateOf(InputMenuPanel.ROOT) }
    var selectedModelGroup by remember { mutableStateOf<ModelProviderGroup?>(null) }
    val latestAttachments by rememberUpdatedState(attachments)

    val selectedEntry = customModels.findByModelKey(selectedModelId)
    val availableThinkingKeys = remember(selectedEntry) { resolveThinkingKeys(selectedEntry) }
    val customProviders by CustomProviders.providers.collectAsStateWithLifecycle()
    val customOnlyModels = remember(customModels, customProviders) {
        val providerIds = customProviders.mapTo(HashSet()) { it.id }
        customModels.filter { it.providerId.isBlank() || it.providerId !in providerIds }
    }
    val providerGroups = remember(customModels, customProviders) {
        customProviders.mapNotNull { provider ->
            val models = customModels.filter { it.providerId == provider.id }.distinctBy { it.id }
            if (models.isEmpty()) null else ModelProviderGroup(label = provider.name, models = models)
        }
    }

    fun appendPicked(uris: List<Uri>, kind: String) {
        if (uris.isEmpty()) {
            onClose()
            return
        }
        scope.launch {
            val (added, errors) = processUriAttachments(context, uris, kind)
            if (errors.isNotEmpty()) {
                val suffix = if (errors.size > 1) {
                    context.getString(R.string.chat_tools_failed_count, errors.size)
                } else {
                    ""
                }
                android.widget.Toast.makeText(
                    context,
                    errors.first() + suffix,
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
            val merged = latestAttachments + added
            onAttachmentsChange(if (mediaMode) merged.take(1) else merged)
            onClose()
        }
    }

    val imageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents(),
    ) { uris -> appendPicked(uris, "image") }
    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents(),
    ) { uris -> appendPicked(uris, "file") }

    BackHandler {
        if (panel == InputMenuPanel.MODEL_PROVIDER) {
            panel = InputMenuPanel.MODELS
        } else if (panel != InputMenuPanel.ROOT) {
            panel = InputMenuPanel.ROOT
        } else {
            onClose()
        }
    }

    val modelLabel = currentModelLabel(customModels, selectedModelId)
    val thinkingKey = if (!settings.thinking) "off" else settings.thinkingStrength
    val thinkingLabel = thinkingOptionLabel(thinkingKey)

    val menuFill = when {
        neu -> AppColors.surface(dark, UiStyle.NEUMORPHIC)
        LocalBubbleStyle.current == BubbleStyle.OFF -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surface
    }
    Surface(
        shape = shape,
        color = menuFill,
        border = if (neu) null else BorderStroke(uiBorderWidth(), xmBorder(dark)),
        shadowElevation = if (neu) 0.dp else 8.dp,
        modifier = Modifier
            .heightIn(max = 360.dp)
            .then(
                if (neu) {
                    Modifier.neumorphicRaised(shape, neuShadow, intensity = 0.55f)
                } else {
                    Modifier
                },
            ),
    ) {
        Column(Modifier.padding(vertical = 6.dp)) {
            when (panel) {
                InputMenuPanel.MODELS -> InputMenuSubHeader(
                    title = context.getString(R.string.chat_menu_select_model),
                    onBack = { panel = InputMenuPanel.ROOT },
                )

                InputMenuPanel.MODEL_PROVIDER -> InputMenuSubHeader(
                    title = selectedModelGroup?.label ?: context.getString(R.string.chat_menu_select_model),
                    onBack = { panel = InputMenuPanel.MODELS },
                )

                InputMenuPanel.THINKING -> InputMenuSubHeader(
                    title = context.getString(R.string.chat_menu_thinking_level),
                    onBack = { panel = InputMenuPanel.ROOT },
                )

                InputMenuPanel.SKILLS -> InputMenuSubHeader(
                    title = context.getString(R.string.chat_menu_select_skills),
                    onBack = { panel = InputMenuPanel.ROOT },
                )

                InputMenuPanel.SCREEN -> InputMenuSubHeader(
                    title = context.getString(R.string.chat_menu_screen),
                    onBack = { panel = InputMenuPanel.ROOT },
                )

                InputMenuPanel.ROOT -> Unit
            }
            val panelScroll = remember(panel) { ScrollState(0) }
            AnimatedContent(
                targetState = panel,
                transitionSpec = {
                    (fadeIn(AppAnim.enterSpec()) + slideInHorizontally(AppAnim.enterSpec()) { it / 6 }) togetherWith
                        (fadeOut(AppAnim.colorSpec()) + slideOutHorizontally(AppAnim.colorSpec()) { -it / 6 })
                },
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(panelScroll),
                label = "inputMenuPanel",
            ) { current ->
                Column(Modifier.fillMaxWidth()) {
                when (current) {
                InputMenuPanel.ROOT -> {
                    InputMenuSectionLabel(context.getString(R.string.chat_menu_group_chat))
                    if (!mediaMode) {
                        InputMenuModeRow(mode = mode, onModeChange = onModeChange)
                    }
                    InputMenuRow(
                        icon = rememberVectorPainter(ModelChipIcon),
                        label = context.getString(R.string.chat_menu_model),
                        value = modelLabel,
                        showChevron = true,
                        onClick = { panel = InputMenuPanel.MODELS },
                    )
                    if (!mediaMode) {
                        InputMenuRow(
                            icon = rememberVectorPainter(SparkleIcon),
                            label = context.getString(R.string.chat_menu_thinking),
                            value = thinkingLabel,
                            showChevron = true,
                            onClick = { panel = InputMenuPanel.THINKING },
                        )
                    }
                    InputMenuGroupDivider()
                    InputMenuSectionLabel(context.getString(R.string.chat_menu_group_input))
                    if (!mediaMode) {
                        InputMenuRow(
                            icon = rememberVectorPainter(SkillStoreIcon),
                            label = context.getString(R.string.chat_menu_skills),
                            value = if (selectedSkillIds.isEmpty()) {
                                context.getString(R.string.chat_menu_skills_none)
                            } else {
                                context.getString(R.string.chat_menu_skills_count, selectedSkillIds.size)
                            },
                            showChevron = true,
                            onClick = { panel = InputMenuPanel.SKILLS },
                        )
                        InputMenuRow(
                            icon = rememberVectorPainter(ImageUploadIcon),
                            label = context.getString(R.string.chat_menu_image),
                            onClick = { imageLauncher.launch("image/*") },
                        )
                        InputMenuRow(
                            icon = rememberVectorPainter(AttachFileIcon),
                            label = context.getString(R.string.chat_menu_file),
                            onClick = { fileLauncher.launch("*/*") },
                        )
                    } else {
                        if (mediaOptions.allowReference) {
                            InputMenuRow(
                                icon = rememberVectorPainter(ImageUploadIcon),
                                label = context.getString(R.string.chat_menu_reference),
                                onClick = { imageLauncher.launch("image/*") },
                            )
                        }
                        if (mediaOptions.sizes.isNotEmpty()) {
                            InputMenuChoiceRow(
                                label = context.getString(R.string.chat_media_size, mediaSize),
                                options = mediaOptions.sizes,
                                onSelect = onMediaSizeChange,
                            )
                        }
                        if (mediaCategory == ModelCategory.IMAGE) {
                            InputMenuChoiceRow(
                                label = context.getString(R.string.chat_media_count, mediaCount),
                                options = listOf("1", "2", "3", "4"),
                                onSelect = { onMediaCountChange(it.toIntOrNull()?.coerceIn(1, 4) ?: 1) },
                            )
                            if (mediaOptions.qualities.isNotEmpty()) {
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_quality, mediaQuality),
                                    options = mediaOptions.qualities,
                                    onSelect = onMediaQualityChange,
                                )
                            }
                            if (mediaOptions.backgrounds.isNotEmpty()) {
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_background, mediaBackground),
                                    options = mediaOptions.backgrounds,
                                    onSelect = onMediaBackgroundChange,
                                )
                            }
                            if (mediaOptions.outputFormats.isNotEmpty()) {
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_output_format, mediaOutputFormat),
                                    options = mediaOptions.outputFormats,
                                    onSelect = onMediaOutputFormatChange,
                                )
                            }
                            if (mediaOptions.resolutions.isNotEmpty()) {
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_resolution, mediaImageResolution),
                                    options = mediaOptions.resolutions,
                                    onSelect = onMediaImageResolutionChange,
                                )
                            }
                            if (mediaOptions.aspectRatios.isNotEmpty()) {
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_aspect, mediaImageAspect),
                                    options = mediaOptions.aspectRatios,
                                    onSelect = onMediaImageAspectChange,
                                )
                            }
                            if (mediaOptions.styles.isNotEmpty()) {
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_style, mediaStyle),
                                    options = mediaOptions.styles,
                                    onSelect = onMediaStyleChange,
                                )
                            }
                            if (mediaOptions.moderations.isNotEmpty()) {
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_moderation, mediaModeration),
                                    options = mediaOptions.moderations,
                                    onSelect = onMediaModerationChange,
                                )
                            }
                            if (mediaOutputFormat.equals("gif", ignoreCase = true)) {
                                val frameCounts = mediaOptions.frameCounts.ifEmpty {
                                    listOf("2", "4", "6", "8", "12", "16")
                                }
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_frame_count, mediaImageFrameCount),
                                    options = frameCounts,
                                    onSelect = onMediaImageFrameCountChange,
                                )
                                val frameDurations = mediaOptions.frameDurations.ifEmpty {
                                    listOf("50", "80", "100", "150", "200")
                                }
                                InputMenuChoiceRow(
                                    label = context.getString(
                                        R.string.chat_media_frame_duration, mediaImageFrameDuration,
                                    ),
                                    options = frameDurations,
                                    onSelect = onMediaImageFrameDurationChange,
                                )
                            }
                        } else if (mediaCategory == ModelCategory.TTS) {
                            if (mediaOptions.voices.isNotEmpty()) {
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_voice, mediaVoice),
                                    options = mediaOptions.voices,
                                    onSelect = onMediaVoiceChange,
                                )
                            }
                            if (mediaOptions.audioFormats.isNotEmpty()) {
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_output_format, mediaAudioFormat),
                                    options = mediaOptions.audioFormats,
                                    onSelect = onMediaAudioFormatChange,
                                )
                            }
                            if (mediaOptions.speeds.isNotEmpty()) {
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_speed, mediaSpeed),
                                    options = mediaOptions.speeds,
                                    onSelect = onMediaSpeedChange,
                                )
                            }
                        } else {
                            val secondsChoices = mediaOptions.videoSecondsChoices()
                            if (secondsChoices.isNotEmpty()) {
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_duration, mediaSeconds),
                                    options = secondsChoices,
                                    onSelect = onMediaSecondsChange,
                                )
                            }
                            if (mediaOptions.resolutions.isNotEmpty()) {
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_resolution, mediaResolution),
                                    options = mediaOptions.resolutions,
                                    onSelect = onMediaResolutionChange,
                                )
                            }
                            if (mediaOptions.aspectRatios.isNotEmpty()) {
                                InputMenuChoiceRow(
                                    label = context.getString(R.string.chat_media_aspect, mediaAspect),
                                    options = mediaOptions.aspectRatios,
                                    onSelect = onMediaAspectChange,
                                )
                            }
                        }
                    }
                    InputMenuGroupDivider()
                    InputMenuSectionLabel(context.getString(R.string.chat_menu_group_device))
                    if (!mediaMode) {
                        InputMenuRow(
                            icon = rememberVectorPainter(SmartphoneIcon),
                            label = context.getString(R.string.chat_menu_screen),
                            value = context.getString(screenModeLabelRes(settings.accessMode)),
                            showChevron = true,
                            onClick = { panel = InputMenuPanel.SCREEN },
                        )
                    }
                    InputMenuRow(
                        icon = rememberVectorPainter(Icons.Filled.Settings),
                        label = context.getString(R.string.chat_menu_settings),
                        showChevron = true,
                        onClick = onOpenSettings,
                    )
                }

                InputMenuPanel.MODELS -> {
                    if (customOnlyModels.isEmpty() && providerGroups.isEmpty()) {
                        InputMenuModelEmptyState(
                            notice = modelNotice,
                            onOpenApiSettings = onOpenApiSettings,
                        )
                    } else {
                        if (!modelNotice.isNullOrBlank()) {
                            ModelNoticeBanner(text = modelNotice, dark = dark)
                        }
                        if (customOnlyModels.isNotEmpty()) {
                            InputMenuSectionLabel(context.getString(R.string.chat_model_section_custom))
                            customOnlyModels.forEach { m ->
                                InputMenuModelRow(
                                    model = m,
                                    selected = m.modelKey == selectedModelId,
                                    dark = dark,
                                    onClick = {
                                        onSelectModel(m.modelKey)
                                        panel = InputMenuPanel.ROOT
                                    },
                                )
                            }
                        }
                        if (providerGroups.isNotEmpty()) {
                            if (customOnlyModels.isNotEmpty()) {
                                HorizontalDivider(Modifier.padding(vertical = 4.dp), color = xmBorder(dark))
                            }
                            InputMenuSectionLabel(context.getString(R.string.chat_model_section_providers))
                            providerGroups.forEach { group ->
                                InputMenuRow(
                                    icon = rememberVectorPainter(ModelChipIcon),
                                    label = group.label,
                                    value = group.models.size.toString(),
                                    showChevron = true,
                                    onClick = {
                                        selectedModelGroup = group
                                        panel = InputMenuPanel.MODEL_PROVIDER
                                    },
                                )
                            }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = xmBorder(dark))
                        InputMenuRow(
                            icon = rememberVectorPainter(Icons.Filled.Settings),
                            label = context.getString(R.string.chat_model_manage_api),
                            showChevron = true,
                            onClick = onOpenApiSettings,
                        )
                    }
                }

                InputMenuPanel.MODEL_PROVIDER -> {
                    val group = selectedModelGroup
                    group?.models?.forEach { m ->
                        InputMenuModelRow(
                            model = m,
                            selected = m.modelKey == selectedModelId,
                            dark = dark,
                            onClick = {
                                onSelectModel(m.modelKey)
                                panel = InputMenuPanel.ROOT
                            },
                        )
                    }
                    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = xmBorder(dark))
                    InputMenuRow(
                        icon = rememberVectorPainter(Icons.Filled.Settings),
                        label = context.getString(R.string.chat_model_manage_api),
                        showChevron = true,
                        onClick = onOpenApiSettings,
                    )
                }

                InputMenuPanel.THINKING -> {
                    val effortKeys = availableThinkingKeys.filter { it != "off" }
                    val pickerKeys = listOf("off") + effortKeys
                    val pickerSelected = if (settings.thinking && thinkingKey in effortKeys) thinkingKey else "off"
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 2.dp)) {
                        Text(
                            "$modelLabel · $thinkingLabel",
                            style = MaterialTheme.typography.titleSmall,
                            color = xmText(dark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (effortKeys.isEmpty()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                context.getString(R.string.chat_thinking_unsupported),
                                style = MaterialTheme.typography.labelSmall,
                                color = xmMuted(dark),
                            )
                        }
                    }
                    if (effortKeys.isNotEmpty()) {
                        ThinkingEffortPicker(
                            keys = pickerKeys,
                            selected = pickerSelected,
                            maxEffortKey = remember(effortKeys) { ThinkingLevels.highest(effortKeys) },
                            onSelect = { key ->
                                scope.launch {
                                    if (key == "off") {
                                        SettingsStore.setThinking(context, false)
                                    } else {
                                        SettingsStore.setThinking(context, true)
                                        SettingsStore.setThinkingStrength(context, key)
                                    }
                                }
                            },
                        )
                    }
                }

                InputMenuPanel.SKILLS -> {
                    if (skills.isEmpty()) {
                        Text(
                            context.getString(R.string.chat_menu_skills_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = xmMuted(dark),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                        InputMenuRow(
                            icon = rememberVectorPainter(SkillStoreIcon),
                            label = context.getString(R.string.chat_menu_skills_open_store),
                            showChevron = true,
                            onClick = onOpenSkills,
                        )
                    } else {
                        skills.forEach { skill ->
                            InputMenuSelectableRow(
                                label = skill.displayName,
                                selected = skill.id in selectedSkillIds,
                                onClick = { onToggleSkill(skill) },
                            )
                        }
                        if (selectedSkillIds.isNotEmpty()) {
                            HorizontalDivider(
                                Modifier.padding(vertical = 4.dp),
                                color = xmBorder(dark),
                            )
                            InputMenuRow(
                                icon = rememberVectorPainter(Icons.Filled.Close),
                                label = context.getString(R.string.chat_menu_skills_clear),
                                onClick = onClearSkills,
                            )
                        }
                    }
                    Text(
                        context.getString(R.string.chat_menu_skills_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = xmMuted(dark),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }

                InputMenuPanel.SCREEN -> {
                    listOf(
                        "off" to R.string.chat_menu_screen_off,
                        "observe" to R.string.chat_menu_screen_observe,
                        "control" to R.string.chat_menu_screen_control,
                    ).forEach { (value, labelRes) ->
                        InputMenuSelectableRow(
                            label = context.getString(labelRes),
                            selected = settings.accessMode == value,
                            onClick = {
                                if (value != "off" && !screenPermissionsGranted) {
                                    scope.launch { SettingsStore.setAccessMode(context, "off") }
                                } else {
                                    scope.launch { SettingsStore.setAccessMode(context, value) }
                                    panel = InputMenuPanel.ROOT
                                }
                            },
                        )
                    }
                    if (!screenPermissionsGranted) {
                        Text(
                            context.getString(R.string.chat_menu_screen_perm_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = xmDanger(dark),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                        )
                        InputMenuRow(
                            icon = rememberVectorPainter(Icons.Filled.Build),
                            label = context.getString(R.string.chat_menu_screen_perm_open),
                            onClick = onOpenScreenPermission,
                        )
                    }
                }
                }
                }
            }
        }
    }
}

@Composable
private fun InputMenuSectionLabel(text: String) {
    val dark = isDark()
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = xmMuted(dark),
        modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun InputMenuGroupDivider() {
    val dark = isDark()
    HorizontalDivider(
        Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        color = xmBorder(dark).copy(alpha = 0.6f),
    )
}

@Composable
private fun InputMenuRow(
    icon: Painter,
    label: String,
    value: String? = null,
    showChevron: Boolean = false,
    onClick: () -> Unit,
) {
    val dark = isDark()
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painter = icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = xmMuted(dark))
        Spacer(Modifier.width(9.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = xmText(dark))
        Spacer(Modifier.weight(1f))
        if (!value.isNullOrBlank()) {
            Text(
                value,
                style = MaterialTheme.typography.labelSmall,
                color = xmMuted(dark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 118.dp),
            )
            Spacer(Modifier.width(2.dp))
        }
        if (showChevron) {
            Icon(
                Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = xmMuted(dark),
            )
        }
    }
}

@Composable
private fun InputMenuModeRow(mode: String, onModeChange: (String) -> Unit) {
    val dark = isDark()
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    val neuShadow = rememberNeuShadowStyle(dark)
    val trackShape = uiShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            rememberVectorPainter(ChatBubbleIcon),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = xmMuted(dark),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            stringResource(R.string.chat_menu_mode),
            style = MaterialTheme.typography.bodyMedium,
            color = xmText(dark),
        )
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.width(5.dp))
        Row(
            Modifier
                .then(
                    if (neu) {
                        Modifier.neumorphicInset(trackShape, neuShadow, intensity = 0.45f)
                    } else {
                        Modifier.border(uiBorderWidth(), xmBorder(dark), trackShape)
                    },
                )
                .clip(trackShape)
                .background(xmSurfaceSubtle(dark))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            listOf(
                SessionEntity.MODE_CHAT to stringResource(R.string.chat_mode_chat) to ChatBubbleIcon,
                SessionEntity.MODE_AGENT to stringResource(R.string.chat_mode_agent) to AgentRobotIcon,
            ).forEach { (pair, icon) ->
                val (value, label) = pair
                val selected = mode == value
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(uiShape(8.dp))
                        .background(if (selected) xmPrimarySoft(dark) else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = LocalIndication.current,
                        ) { onModeChange(value) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(
                        rememberVectorPainter(icon),
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = if (selected) xmPrimary(dark) else xmMuted(dark),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) xmPrimary(dark) else xmTextSub(dark),
                    )
                }
            }
        }
    }
}

private fun screenModeLabelRes(mode: String): Int = when (mode) {
    "observe" -> R.string.chat_menu_screen_observe
    "control" -> R.string.chat_menu_screen_control
    else -> R.string.chat_menu_screen_off
}

@Composable
private fun InputMenuSwitchRow(
    icon: Painter,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val dark = isDark()
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    val thumbX by animateDpAsState(
        targetValue = if (checked) 16.dp else 2.dp,
        animationSpec = AppAnim.stateSpec(),
        label = "inputMenuSwitchThumb",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
            ) { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painter = icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = xmMuted(dark))
        Spacer(Modifier.width(9.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = xmText(dark))
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .size(width = 34.dp, height = 20.dp)
                .clip(CircleShape)
                .background(if (checked) xmPrimary(dark) else xmSurfaceSunken(dark))
                .then(
                    if (!checked && !neu) {
                        Modifier.border(uiBorderWidth(), xmBorder(dark), CircleShape)
                    } else {
                        Modifier
                    },
                ),
        ) {
            Box(
                Modifier
                    .padding(start = thumbX, top = 2.dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (checked) xmOnPrimary(dark) else MaterialTheme.colorScheme.surface),
            )
        }
    }
}

@Composable
private fun ThinkingEffortPicker(
    keys: List<String>,
    selected: String,
    maxEffortKey: String?,
    onSelect: (String) -> Unit,
) {
    if (keys.isEmpty()) return
    val dark = isDark()
    val primary = xmPrimary(dark)
    val trackColor = xmSurfaceSunken(dark)
    val mutedColor = xmMuted(dark)
    val selectedIndex = keys.indexOf(selected).let { if (it >= 0) it else 0 }
    val maxIndex = maxEffortKey?.let { keys.indexOf(it) } ?: -1
    var trackWidth by remember { mutableStateOf(1f) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val lastPicked = remember { intArrayOf(-1) }
    val latestOnSelect by rememberUpdatedState(onSelect)

    val thumbPx = with(LocalDensity.current) { 19.dp.toPx() }

    fun centerFraction(index: Int): Float = (index + 0.5f) / keys.size

    fun ratioFor(x: Float): Float {
        val width = trackWidth.coerceAtLeast(1f)
        val start = width * centerFraction(0)
        val end = width * centerFraction(keys.lastIndex)
        val span = (end - start).takeIf { it > 0f } ?: width
        return ((x - start) / span).coerceIn(0f, 1f)
    }

    fun pick(x: Float) {
        val ratio = ratioFor(x)
        dragFraction = ratio
        val index = if (keys.size <= 1) {
            0
        } else {
            (ratio * keys.lastIndex + 0.5f).toInt().coerceIn(keys.indices)
        }
        if (index == lastPicked[0]) return
        lastPicked[0] = index
        latestOnSelect(keys[index])
    }

    val targetLevel = dragFraction
        ?: if (keys.size <= 1) 0f else selectedIndex.toFloat() / keys.lastIndex
    val levelFraction by animateFloatAsState(
        targetValue = targetLevel,
        animationSpec = if (dragFraction != null) tween(70) else AppAnim.stateSpec(),
        label = "thinkingEffortLevel",
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (dragFraction != null) 1.08f else 1f,
        animationSpec = AppAnim.stateSpec(),
        label = "thinkingEffortThumbScale",
    )
    var particlePhase by remember { mutableStateOf(0.0) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
                    val speed = 0.2f + 0.8f * levelFraction
                    particlePhase += dt * speed
                }
                last = now
            }
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 8.dp),
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .onSizeChanged { trackWidth = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(keys) {
                    detectTapGestures { offset ->
                        lastPicked[0] = -1
                        pick(offset.x)
                        dragFraction = null
                    }
                }
                .pointerInput(keys) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            lastPicked[0] = -1
                            pick(offset.x)
                        },
                        onDragEnd = { dragFraction = null },
                        onDragCancel = { dragFraction = null },
                        onDrag = { change, _ ->
                            change.consume()
                            pick(change.position.x)
                        },
                    )
                },
        ) {
            val cy = size.height / 2f
            val trackHeight = 34.dp.toPx()
            val thumbRadius = thumbPx * thumbScale
            val level = levelFraction.coerceIn(0f, 1f)
            val offIdle = dragFraction == null && selectedIndex == 0
            val capInset = trackHeight / 2f + 1.dp.toPx()
            val trackStart = size.width * centerFraction(0)
            val trackEnd = size.width * centerFraction(keys.lastIndex)
            val trackLeft = (trackStart - thumbPx).coerceAtLeast(capInset)
            val trackRight = (trackEnd + thumbPx).coerceAtMost(size.width - capInset)
            drawLine(
                color = trackColor,
                start = Offset(trackLeft, cy),
                end = Offset(trackRight, cy),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round,
            )
            val ballX = trackStart + (trackEnd - trackStart) * level
            val capPx = trackHeight / 2f
            val fillVisual = ballX + thumbPx * level
            val fillEnd = (fillVisual - capPx).coerceAtLeast(trackLeft + 1f)
            val headColor = Color(
                red = 0.30f + 0.64f * level,
                green = 0.42f - 0.06f * level,
                blue = 1.00f - 0.33f * level,
            )
            val progressBrush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFF4C6FFF).copy(alpha = 0.60f + 0.40f * level),
                    Color(0xFF7B5CFF).copy(alpha = 0.72f + 0.28f * level),
                    Color(0xFFB85CFF).copy(alpha = 0.76f + 0.24f * level),
                    headColor,
                ),
                startX = trackLeft,
                endX = trackRight.coerceAtLeast(trackLeft + 1f),
            )
            if (keys.size > 1 && !offIdle) {
                drawLine(
                    brush = progressBrush,
                    start = Offset(trackLeft, cy),
                    end = Offset(fillEnd, cy),
                    strokeWidth = trackHeight,
                    cap = StrokeCap.Round,
                )
            }
            if (!offIdle) {
                val phase = particlePhase.toFloat()
                val visibleSpan = (fillVisual - trackLeft).coerceAtLeast(1f)
                val particleCount = (16f + 24f * level).roundToInt()
                for (i in 0 until particleCount) {
                    val seed = i * 2.39996f
                    val r1 = (seed * 7.13f) % 1f
                    val r2 = (seed * 3.71f + 0.19f) % 1f
                    val r3 = (seed * 9.37f + 0.53f) % 1f
                    val speedFactor = 0.75f + 0.35f * r1
                    val flow = ((phase * (0.5f + 0.5f * level) * speedFactor + seed * 3.7f) % 1f + 1f) % 1f
                    val x = trackLeft + visibleSpan * flow
                    val baseDy = (r2 - 0.5f) * 2f * (4.5f + 3.5f * level).dp.toPx()
                    val drift = kotlin.math.sin(phase * (1.2f + 0.9f * r1) + seed * 1.3f) *
                        (1.5f + 1.5f * level).dp.toPx() +
                        kotlin.math.sin(phase * (2.5f + 1.3f * r3) + seed * 2.9f) * 0.9.dp.toPx()
                    val jitterX = kotlin.math.sin(phase * (1.9f + 1.1f * r3) + seed * 5.3f) *
                        (0.8f + 0.8f * level).dp.toPx()
                    val wave = 0.5f + 0.5f * kotlin.math.sin(phase * (1.4f + 0.6f * r2) + seed * 1.7f)
                    val envelope = (flow / 0.07f).coerceIn(0f, 1f) * ((1f - flow) / 0.07f).coerceIn(0f, 1f)
                    drawCircle(
                        color = Color.White.copy(alpha = (0.40f + 0.22f * wave) * envelope),
                        radius = if (i % 4 == 0) 1.3.dp.toPx() else 0.85.dp.toPx(),
                        center = Offset(x + jitterX, cy + baseDy + drift),
                    )
                }
                val dragNow = dragFraction
                val sparkleIndex = if (dragNow != null) {
                    (dragNow * keys.lastIndex + 0.5f).toInt().coerceIn(keys.indices)
                } else {
                    selectedIndex
                }
                val sparkleOn = maxIndex >= 0 && sparkleIndex == maxIndex
                if (sparkleOn) for (i in 0 until 16) {
                    val seed = 100f + i * 2.39996f
                    val r1 = (seed * 7.13f) % 1f
                    val r2 = (seed * 3.71f + 0.19f) % 1f
                    val r3 = (seed * 9.37f + 0.53f) % 1f
                    val speedFactor = 0.75f + 0.35f * r1
                    val flow = ((phase * (0.5f + 0.5f * level) * speedFactor + seed * 3.7f) % 1f + 1f) % 1f
                    val x = trackLeft + visibleSpan * flow
                    val baseDy = (r2 - 0.5f) * 2f * (4.5f + 3.5f * level).dp.toPx()
                    val drift = kotlin.math.sin(phase * (1.2f + 0.9f * r1) + seed * 1.3f) *
                        (1.5f + 1.5f * level).dp.toPx() +
                        kotlin.math.sin(phase * (2.5f + 1.3f * r3) + seed * 2.9f) * 0.9.dp.toPx()
                    val jitterX = kotlin.math.sin(phase * (1.9f + 1.1f * r3) + seed * 5.3f) *
                        (0.8f + 0.8f * level).dp.toPx()
                    val twinkle = 0.5f + 0.5f * kotlin.math.sin(phase * (1.6f + 0.8f * r2) + seed * 1.1f)
                    val sr = (1.7f + 1.5f * r3 + 0.9f * level).dp.toPx() * (0.55f + 0.45f * twinkle)
                    val sx = x + jitterX
                    val sy = cy + baseDy + drift
                    val inner = sr * 0.22f
                    val sparkle = Path().apply {
                        moveTo(sx, sy - sr)
                        quadraticBezierTo(sx + inner, sy - inner, sx + sr, sy)
                        quadraticBezierTo(sx + inner, sy + inner, sx, sy + sr)
                        quadraticBezierTo(sx - inner, sy + inner, sx - sr, sy)
                        quadraticBezierTo(sx - inner, sy - inner, sx, sy - sr)
                        close()
                    }
                    val envelope = (flow / 0.07f).coerceIn(0f, 1f) * ((1f - flow) / 0.07f).coerceIn(0f, 1f)
                    drawPath(sparkle, color = Color.White.copy(alpha = (0.48f + 0.30f * twinkle) * envelope))
                }
            }
            keys.forEachIndexed { index, _ ->
                val cx = size.width * centerFraction(index)
                val onProgress = cx <= fillVisual + 1.7.dp.toPx()
                val isSelectedTick = index == selectedIndex
                val tickRadius = if (isSelectedTick) 2.2.dp.toPx() else 1.7.dp.toPx()
                val tickColor = if (onProgress) {
                    Color.White.copy(alpha = if (isSelectedTick) 0.85f else 0.55f)
                } else {
                    mutedColor.copy(alpha = 0.4f)
                }
                if (isSelectedTick) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.14f),
                        radius = tickRadius + 2.2.dp.toPx(),
                        center = Offset(cx, cy),
                    )
                }
                val path = Path().apply {
                    moveTo(cx, cy - tickRadius)
                    lineTo(cx + tickRadius, cy)
                    lineTo(cx, cy + tickRadius)
                    lineTo(cx - tickRadius, cy)
                    close()
                }
                drawPath(path, color = tickColor)
            }
            val glowRadius = if (offIdle) {
                0f
            } else {
                (thumbRadius * (1.45f + 0.35f * level)).coerceAtMost(
                    minOf(
                        size.height / 2f - 1.dp.toPx(),
                        ballX - 1.dp.toPx(),
                        size.width - ballX - 1.dp.toPx(),
                    ).coerceAtLeast(0f),
                )
            }
            if (glowRadius > 0f) {
                drawCircle(
                    color = headColor.copy(alpha = 0.10f + 0.16f * level),
                    radius = glowRadius,
                    center = Offset(ballX, cy),
                )
            }
            drawCircle(
                color = Color.Black.copy(alpha = if (dark) 0.35f else 0.18f),
                radius = thumbRadius + 1.5.dp.toPx(),
                center = Offset(ballX, cy + 1.5.dp.toPx()),
            )
            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = Offset(ballX, cy),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            keys.forEachIndexed { index, key ->
                val isSelected = index == selectedIndex
                Text(
                    thinkingOptionLabel(key),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) primary else mutedColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun InputMenuChoiceRow(
    label: String,
    options: List<String>,
    onSelect: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        InputMenuRow(
            icon = rememberVectorPainter(TuneIcon),
            label = label,
            showChevron = true,
            onClick = { open = true },
        )
        ControlDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun InputMenuSubHeader(
    title: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val dark = isDark()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Filled.ArrowBack,
                contentDescription = stringResource(R.string.chat_menu_back),
                modifier = Modifier.size(17.dp),
                tint = xmTextSub(dark),
            )
        }
        Spacer(Modifier.width(2.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = xmText(dark),
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

@Composable
private fun InputMenuSelectableRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val dark = isDark()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .height(44.dp)
            .clip(uiShape(10.dp))
            .background(if (selected) xmPrimarySoft(dark) else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) xmPrimary(dark) else xmText(dark),
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                rememberVectorPainter(Icons.Filled.Check),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = xmPrimary(dark),
            )
        }
    }
}

@Composable
private fun ModelNoticeBanner(text: String, dark: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .clip(uiShape(10.dp))
            .background(xmPrimarySoft(dark))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            rememberVectorPainter(Icons.Filled.Warning),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = xmPrimary(dark),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = xmPrimary(dark),
        )
    }
}

@Composable
private fun InputMenuModelEmptyState(notice: String?, onOpenApiSettings: () -> Unit) {
    val dark = isDark()
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(xmPrimarySoft(dark)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                rememberVectorPainter(ModelChipIcon),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = xmPrimary(dark),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.chat_model_empty_title),
            style = MaterialTheme.typography.titleSmall,
            color = xmText(dark),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.chat_model_empty_desc),
            style = MaterialTheme.typography.labelSmall,
            color = xmMuted(dark),
        )
        if (!notice.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            ModelNoticeBanner(text = notice, dark = dark)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.chat_model_empty_hint),
            style = MaterialTheme.typography.labelSmall,
            color = xmMuted(dark),
        )
        Spacer(Modifier.height(10.dp))
        SkyPrimaryButton(
            onClick = onOpenApiSettings,
            modifier = Modifier.fillMaxWidth(),
            leadingMark = false,
        ) {
            Text(stringResource(R.string.chat_model_empty_action))
        }
    }
}

@Composable
private fun InputMenuModelRow(
    model: RemoteModelEntry,
    selected: Boolean,
    dark: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .clip(uiShape(10.dp))
            .background(if (selected) xmPrimarySoft(dark) else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                model.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) xmPrimary(dark) else xmText(dark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    if (model.provider.isNotBlank()) append(model.provider).append(" · ")
                    append(
                        context.getString(
                            R.string.chat_model_context_output,
                            formatContextCount(model.contextLength),
                            formatContextCount(model.outputLength),
                        ),
                    )
                },
                style = MaterialTheme.typography.labelSmall,
                color = xmMuted(dark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (model.tags.isNotEmpty()) {
                ModelTagChips(model.tags, dark)
            }
        }
        if (selected) {
            Spacer(Modifier.width(6.dp))
            Icon(
                rememberVectorPainter(Icons.Filled.Check),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = xmPrimary(dark),
            )
        }
    }
}


private val LocalSessionImages = compositionLocalOf<List<ViewerImage>> { emptyList() }

private fun List<ChatItem>.toViewerImages(): List<ViewerImage> =
    flatMap { item ->
        item.attachments.filter {
            it.kind == "image" && (it.dataUrl.isNotBlank() || !it.localPath.isNullOrBlank())
        }
    }.map { ViewerImage(it.name, it.dataUrl, it.localPath, it.mime.ifBlank { "image/png" }) }

@Composable
private fun MessageArea(
    messagesState: State<List<ChatItem>>,
    loading: Boolean = false,
    listState: LazyListState,
    sessionId: String?,
    workspacePath: String? = null,
    avatarPath: String?,
    showWelcome: Boolean,
    showThinking: Boolean,
    openWithPackage: String,
    useOpenWith: Boolean,
    isStreaming: Boolean,
    compressing: Boolean = false,
    navEnabled: Boolean = true,
    navPosition: String = "bottom",
    showScrollBottom: Boolean = true,
    onRetry: (String, List<Attachment>?) -> Unit,
    onEditResend: (String, String, List<Attachment>) -> Unit = { _, _, _ -> },
    onRegenerate: () -> Unit = {},
    onSaveTaskAsGoal: (String) -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(top = 10.dp, bottom = 18.dp),
    bottomOverlay: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val messages by messagesState
    val scope = rememberCoroutineScope()
    var editingItem by remember { mutableStateOf<ChatItem?>(null) }
    var taskDraftItem by remember { mutableStateOf<ChatItem?>(null) }

    var autoFollow by remember { mutableStateOf(true) }
    val bottomTolerancePx = with(LocalDensity.current) {
        (BOTTOM_TOLERANCE_DP + bottomOverlay).toPx().toInt()
    }

    var flashId by remember { mutableStateOf<String?>(null) }
    var jumpSeq by remember { mutableIntStateOf(0) }
    var jumpTarget by remember { mutableStateOf<String?>(null) }
    val jumpRequest = jumpTarget?.let { NavJumpRequest(it, jumpSeq.toLong()) }
    fun requestJump(messageId: String) {
        jumpSeq++
        jumpTarget = messageId
    }
    LaunchedEffect(jumpRequest) {
        val req = jumpRequest ?: return@LaunchedEffect
        autoFollow = false
        var waited = 0
        while (messagesState.value.firstOrNull { it.id == req.messageId } == null) {
            delay(16)
            if (++waited > 120) return@LaunchedEffect
        }
        val index = messagesState.value.indexOfFirst { it.id == req.messageId }
        if (index < 0) return@LaunchedEffect
        flashId = req.messageId
        listState.smoothScrollToTop(index)
        delay(1200)
        if (flashId == req.messageId) flashId = null
    }

    val followConnection = remember(listState, bottomTolerancePx) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if ((consumed.y > 0f || available.y > 0f) && !listState.isAtBottom(bottomTolerancePx)) {
                    autoFollow = false
                } else if (listState.isAtBottom(bottomTolerancePx)) {
                    autoFollow = true
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (available.y > 0f && !listState.isAtBottom(bottomTolerancePx)) autoFollow = false
                return Velocity.Zero
            }
        }
    }

    LaunchedEffect(sessionId) {
        autoFollow = true
        if (messages.isNotEmpty()) listState.scrollToBottom(messages.lastIndex)
    }

    val lastItem = messages.lastOrNull()
    val followKey = listOf(
        messages.size,
        lastItem?.content?.length ?: 0,
        lastItem?.toolCalls?.size ?: 0,
        lastItem?.toolResults?.size ?: 0,
        lastItem?.segments?.size ?: 0,
        (lastItem?.segments?.lastOrNull() as? ReplySegment.Ask)?.answer != null,
        isStreaming,
        compressing,
    )
    LaunchedEffect(followKey) {
        if (autoFollow && messages.isNotEmpty()) {
            listState.requestScrollToItem(messages.lastIndex, SCROLL_TO_BOTTOM_OFFSET)
        }
    }

    fun findRetryTarget(index: Int): ChatItem? =
        messages.take(index).lastOrNull { it.role == "user" }

    val turnSignature = messages.filter { it.role == "user" }.joinToString("\u0000") { it.id }
    val navTurns = remember(turnSignature) { messages.toNavTurns() }

    Box(modifier.nestedScroll(followConnection), contentAlignment = Alignment.TopCenter) {
        if (loading) {
            SessionLoadingIndicator()
        } else if (messages.isEmpty()) {
            if (showWelcome) {
                EmptyChat(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = CONTENT_MAX_WIDTH),
                    avatarPath = avatarPath,
                )
            }
        } else {
            val lastIndex = messages.lastIndex
            val sessionImages by remember { derivedStateOf { messages.toViewerImages() } }
            CompositionLocalProvider(LocalSessionImages provides sessionImages) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = CONTENT_MAX_WIDTH),
                    contentPadding = contentPadding,
                ) {
                    itemsIndexed(
                        messages,
                        key = { _, item -> item.id },
                        contentType = { _, item -> item.role },
                    ) { index, item ->
                        if (item.role == SessionRepository.SUMMARY_ROLE) {
                            CompressionRecordCard(item)
                        } else {
                            val isErrorItem = item.role == "assistant" && !item.isStreaming &&
                                item.content.startsWith(ERROR_CONTENT_PREFIX)
                            val editUser = remember(item) { { editingItem = item } }
                            val saveTask = remember(item) { { taskDraftItem = item } }
                            MessageItem(
                                item = item,
                                avatarPath = avatarPath,
                                showThinking = showThinking,
                                workspacePath = workspacePath,
                                openWithPackage = openWithPackage,
                                useOpenWith = useOpenWith,
                                retryTarget = if (isErrorItem) findRetryTarget(index) else null,
                                onRetrySend = onRetry,
                                isLast = index == lastIndex,
                                canMutate = !isStreaming,
                                onEditUser = editUser,
                                onRegenerate = onRegenerate,
                                onSaveTask = saveTask,
                                jumpHighlight = item.id == flashId,
                            )
                        }
                    }
                    if (compressing) {
                        item(key = "compressing", contentType = "compressing") {
                            CompressingBubble(avatarPath)
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = showScrollBottom && !autoFollow && messages.isNotEmpty(),
            enter = CardEnter + scaleIn(initialScale = 0.85f, animationSpec = AppAnim.enterSpec()),
            exit = fadeOut(AppAnim.enterSpec()) + scaleOut(targetScale = 0.85f, animationSpec = AppAnim.enterSpec()),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 16.dp,
                    bottom = 14.dp + bottomOverlay + (if (navEnabled) navBarReserve() else 0.dp),
                ),
        ) {
            ScrollToBottomButton(
                streaming = isStreaming,
                onClick = {
                    scope.launch {
                        autoFollow = true
                        if (messages.isNotEmpty()) listState.smoothScrollToBottom(messages.lastIndex)
                    }
                },
            )
        }

        if (navEnabled && navTurns.isNotEmpty() && !loading) {
            val navAlign = when (navPosition) {
                "left" -> Alignment.CenterStart
                "right" -> Alignment.CenterEnd
                else -> Alignment.BottomCenter
            }
            val navPadding = when (navPosition) {
                "left" -> PaddingValues(start = 6.dp, bottom = bottomOverlay)
                "right" -> PaddingValues(end = 6.dp, bottom = bottomOverlay)
                else -> PaddingValues(bottom = bottomOverlay + 6.dp)
            }
            Box(
                Modifier
                    .align(navAlign)
                    .padding(navPadding),
            ) {
                MessageNavigator(
                    turns = navTurns,
                    messages = messages,
                    listState = listState,
                    onJump = ::requestJump,
                    vertical = navPosition == "left" || navPosition == "right",
                    alignTicksEnd = navPosition == "right",
                )
            }
        }

        editingItem?.let { target ->
            var draft by remember(target.id) { mutableStateOf(target.content) }
            AlertDialog(
                onDismissRequest = { editingItem = null },
                title = { Text(stringResource(R.string.chat_edit_and_resend)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            minLines = 2,
                            maxLines = 8,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(
                                if (target.attachments.isEmpty()) {
                                    R.string.chat_edit_resend_desc_all
                                } else {
                                    R.string.chat_edit_resend_desc_keep_attachment
                                },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = xmMuted(isDark()),
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = draft.isNotBlank() || target.attachments.isNotEmpty(),
                        onClick = {
                            val t = editingItem
                            editingItem = null
                            if (t != null) onEditResend(t.id, draft, t.attachments)
                        },
                    ) { Text(stringResource(R.string.chat_resend)) }
                },
                dismissButton = {
                    TextButton(onClick = { editingItem = null }) { Text(stringResource(R.string.chat_cancel)) }
                },
            )
        }

        taskDraftItem?.let { source ->
            var goalDraft by remember(source.id) { mutableStateOf(source.content.take(2000)) }
            AlertDialog(
                onDismissRequest = { taskDraftItem = null },
                title = { Text(stringResource(R.string.chat_save_as_task)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        OutlinedTextField(
                            value = goalDraft,
                            onValueChange = { goalDraft = it },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            minLines = 3,
                            maxLines = 8,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.chat_save_task_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = xmMuted(isDark()),
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = goalDraft.isNotBlank(),
                        onClick = {
                            val g = goalDraft.trim()
                            taskDraftItem = null
                            onSaveTaskAsGoal(g)
                        },
                    ) { Text(stringResource(R.string.chat_create_task)) }
                },
                dismissButton = {
                    TextButton(onClick = { taskDraftItem = null }) { Text(stringResource(R.string.chat_cancel)) }
                },
            )
        }
    }
}

data class NavJumpRequest(val messageId: String, val seq: Long)

private fun navBarReserve(): Dp = 38.dp + 6.dp

private val BOTTOM_TOLERANCE_DP = 24.dp

private const val SCROLL_TO_BOTTOM_OFFSET = Int.MAX_VALUE / 2

private fun LazyListState.isAtBottom(tolerancePx: Int): Boolean {
    val info = layoutInfo
    val last = info.visibleItemsInfo.lastOrNull() ?: return true
    return last.index >= info.totalItemsCount - 1 &&
        last.offset + last.size <= info.viewportEndOffset + tolerancePx
}

private suspend fun LazyListState.scrollToBottom(index: Int) {
    scrollToItem(index, SCROLL_TO_BOTTOM_OFFSET)
}

private suspend fun LazyListState.smoothScrollToTop(index: Int) {
    animateScrollToItem(index)
}

private suspend fun LazyListState.smoothScrollToBottom(index: Int) {
    animateScrollToItem(index, SCROLL_TO_BOTTOM_OFFSET)
}

@Composable
private fun ScrollToBottomButton(streaming: Boolean, onClick: () -> Unit) {
    val dark = isDark()
    val glass = rememberOverlayGlassMaterial(dark, CircleShape)
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = glass.fill,
        border = if (neu) null else BorderStroke(uiBorderWidth(), xmBorder(dark)),
        shadowElevation = if (neu) 0.dp else 3.dp,
        modifier = Modifier.size(38.dp).then(glass.modifier),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.chat_scroll_to_bottom),
                tint = if (streaming) xmPrimary(dark) else xmTextSub(dark),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}


private const val NAV_KEY_SLOT = 10

private val NAV_PANEL_MAX_HEIGHT = 300.dp

@Composable
private fun MessageNavigator(
    turns: List<NavTurn>,
    messages: List<ChatItem>,
    listState: LazyListState,
    onJump: (String) -> Unit,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    alignTicksEnd: Boolean = false,
) {
    val dark = isDark()
    var expanded by rememberSaveable { mutableStateOf(false) }
    var activeTurn by remember { mutableStateOf<Int?>(null) }
    var openedRounds by remember { mutableStateOf(emptySet<Int>()) }
    var filterQuery by remember { mutableStateOf("") }

    LaunchedEffect(listState, turns) {
        if (turns.isEmpty()) {
            activeTurn = null
            return@LaunchedEffect
        }
        snapshotFlow {
            val visible = listState.layoutInfo.visibleItemsInfo
            visible.firstOrNull { it.offset + it.size > 0 }?.index ?: -1
        }
            .distinctUntilChanged()
            .collect { index ->
                if (index < 0) return@collect
                activeTurn = (turns.lastOrNull { it.anchorIndex <= index } ?: turns.first()).index
            }
    }

    val shownTurns = remember(turns, messages, filterQuery) {
        val q = filterQuery.trim()
        if (q.isEmpty()) turns
        else turns.filter { it.question.contains(q, true) || navAnswerPreview(messages, it).contains(q, true) }
    }

    val firstAnchor = turns.firstOrNull()?.anchorId
    LaunchedEffect(firstAnchor) {
        filterQuery = ""
        openedRounds = emptySet()
        expanded = false
    }

    if (turns.isEmpty()) return

    val glass = rememberOverlayGlassMaterial(dark, uiShape(16.dp), subtle = true)
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    Surface(
        shape = uiShape(16.dp),
        color = glass.fill,
        border = if (neu) null else BorderStroke(uiBorderWidth(), xmBorder(dark)),
        shadowElevation = if (neu) 0.dp else if (expanded) 6.dp else 2.dp,
        modifier = modifier.then(glass.modifier),
    ) {
        if (expanded) {
            ExpandedNavigator(
                shownTurns = shownTurns,
                messages = messages,
                activeTurn = activeTurn,
                openedRounds = openedRounds,
                filterQuery = filterQuery,
                onFilterChange = { filterQuery = it },
                onToggleOpen = { round ->
                    openedRounds =
                        if (round in openedRounds) openedRounds - round else openedRounds + round
                },
                onJump = onJump,
                onClose = { expanded = false },
            )
        } else {
            CollapsedNavigator(
                turns = turns,
                activeTurn = activeTurn,
                onExpand = { expanded = true },
                onJump = onJump,
                vertical = vertical,
                alignTicksEnd = alignTicksEnd,
            )
        }
    }
}

@Composable
private fun CollapsedNavigator(
    turns: List<NavTurn>,
    activeTurn: Int?,
    onExpand: () -> Unit,
    onJump: (String) -> Unit,
    vertical: Boolean = false,
    alignTicksEnd: Boolean = false,
) {
    val dark = isDark()
    val railState = rememberScrollState()
    val slotPx = with(LocalDensity.current) { NAV_KEY_SLOT.dp.roundToPx() }
    var railViewportPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(activeTurn, railViewportPx, turns.size) {
        val idx = activeTurn?.let { a -> turns.indexOfFirst { it.index == a } } ?: -1
        if (idx >= 0 && railViewportPx > 0) {
            railState.animateScrollTo(
                (idx * slotPx - (railViewportPx - slotPx) / 2).coerceIn(0, railState.maxValue),
            )
        }
    }

    fun keyLenFor(turn: NavTurn): Dp {
        val distance = activeTurn?.let { kotlin.math.abs(turn.index - it) } ?: Int.MAX_VALUE
        return when {
            turn.index == activeTurn -> 17.dp
            distance <= 1 -> 12.dp
            distance <= 3 -> 9.dp
            else -> 6.dp
        }
    }

    if (vertical) {
        Column(
            Modifier
                .heightIn(min = 38.dp)
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IconButton(
                onClick = onExpand,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    rememberVectorPainter(Icons.Filled.List),
                    stringResource(R.string.chat_nav_open),
                    tint = xmTextSub(dark),
                    modifier = Modifier.size(16.dp),
                )
            }
            Column(
                modifier = Modifier
                    .heightIn(max = 240.dp)
                    .onSizeChanged { railViewportPx = it.height }
                    .verticalScroll(railState),
            ) {
                turns.forEach { turn ->
                    val distance = activeTurn?.let { kotlin.math.abs(turn.index - it) } ?: Int.MAX_VALUE
                    val isActive = turn.index == activeTurn
                    val keyColor = when {
                        isActive -> xmPrimary(dark)
                        distance <= 3 -> xmTextSub(dark).copy(alpha = 0.55f)
                        else -> xmMuted(dark).copy(alpha = 0.32f)
                    }
                    Box(
                        Modifier
                            .width(22.dp)
                            .height(NAV_KEY_SLOT.dp)
                            .clickable { onJump(turn.anchorId) },
                        contentAlignment = if (alignTicksEnd) Alignment.CenterEnd else Alignment.CenterStart,
                    ) {
                        Box(
                            Modifier
                                .padding(start = 5.dp, end = 5.dp)
                                .width(keyLenFor(turn))
                                .height(if (isActive) 3.dp else 2.dp)
                                .clip(uiShape(2.dp))
                                .background(keyColor),
                        )
                    }
                }
            }
        }
        return
    }
    Row(
        modifier = Modifier.heightIn(min = 38.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onExpand,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                rememberVectorPainter(Icons.Filled.List),
                stringResource(R.string.chat_nav_open),
                tint = xmTextSub(dark),
                modifier = Modifier.size(16.dp),
            )
        }
        Row(
            modifier = Modifier
                .widthIn(max = 240.dp)
                .onSizeChanged { railViewportPx = it.width }
                .horizontalScroll(railState),
            verticalAlignment = Alignment.Bottom,
        ) {
            turns.forEach { turn ->
                val distance = activeTurn?.let { kotlin.math.abs(turn.index - it) } ?: Int.MAX_VALUE
                val isActive = turn.index == activeTurn
                val keyLen = keyLenFor(turn)
                val keyColor = when {
                    isActive -> xmPrimary(dark)
                    distance <= 3 -> xmTextSub(dark).copy(alpha = 0.55f)
                    else -> xmMuted(dark).copy(alpha = 0.32f)
                }
                Box(
                    Modifier
                        .width(NAV_KEY_SLOT.dp)
                        .height(22.dp)
                        .clickable { onJump(turn.anchorId) },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier
                            .padding(bottom = 5.dp)
                            .height(keyLen)
                            .width(if (isActive) 3.dp else 2.dp)
                            .clip(uiShape(2.dp))
                            .background(keyColor),
                    )
                }
            }
        }
        Spacer(Modifier.width(6.dp))
    }
}

@Composable
private fun ExpandedNavigator(
    shownTurns: List<NavTurn>,
    messages: List<ChatItem>,
    activeTurn: Int?,
    openedRounds: Set<Int>,
    filterQuery: String,
    onFilterChange: (String) -> Unit,
    onToggleOpen: (Int) -> Unit,
    onJump: (String) -> Unit,
    onClose: () -> Unit,
) {
    val dark = isDark()
    Column(Modifier.width(300.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.chat_nav_title),
                style = MaterialTheme.typography.labelMedium,
                color = xmText(dark),
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    rememberVectorPainter(Icons.Filled.Close),
                    stringResource(R.string.chat_nav_close),
                    tint = xmTextSub(dark),
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        BasicTextField(
            value = filterQuery,
            onValueChange = onFilterChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(color = xmText(dark)),
            cursorBrush = SolidColor(xmPrimary(dark)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .clip(uiShape(10.dp))
                .background(xmSurfaceSunken(dark))
                .padding(horizontal = 9.dp, vertical = 6.dp),
            decorationBox = { inner ->
                Box {
                    if (filterQuery.isEmpty()) {
                        Text(
                            stringResource(R.string.chat_nav_search_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = xmMuted(dark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        if (shownTurns.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().height(110.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.chat_nav_no_match),
                    style = MaterialTheme.typography.bodySmall,
                    color = xmMuted(dark),
                )
            }
            return
        }
        val scrollState = rememberScrollState()
        var viewportPx by remember { mutableIntStateOf(0) }
        val rowHeights = remember { mutableMapOf<String, Int>() }
        LaunchedEffect(activeTurn, shownTurns, openedRounds, viewportPx) {
            val turn = activeTurn?.let { a -> shownTurns.firstOrNull { it.index == a } }
                ?: return@LaunchedEffect
            val h = rowHeights[turn.anchorId] ?: return@LaunchedEffect
            if (viewportPx <= 0) return@LaunchedEffect
            var top = 0
            for (t in shownTurns) {
                if (t.anchorId == turn.anchorId) break
                top += rowHeights[t.anchorId] ?: return@LaunchedEffect
                if (t.index in openedRounds) top += rowHeights["preview-${t.anchorId}"] ?: 0
            }
            scrollState.animateScrollTo(
                (top - (viewportPx - h) / 2).coerceIn(0, scrollState.maxValue),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = NAV_PANEL_MAX_HEIGHT)
                .onSizeChanged { viewportPx = it.height }
                .verticalScroll(scrollState)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            shownTurns.forEach { turn ->
                Box(
                    Modifier.onSizeChanged { rowHeights[turn.anchorId] = it.height },
                ) {
                    NavigatorTurnRow(
                        turn = turn,
                        active = turn.index == activeTurn,
                        opened = turn.index in openedRounds,
                        highlight = filterQuery.trim(),
                        onToggleOpen = { onToggleOpen(turn.index) },
                        onJump = { onJump(turn.anchorId) },
                    )
                }
                if (turn.index in openedRounds) {
                    Box(
                        Modifier.onSizeChanged { rowHeights["preview-${turn.anchorId}"] = it.height },
                    ) {
                        NavigatorAnswerPreview(
                            text = navAnswerPreview(messages, turn),
                            highlight = filterQuery.trim(),
                            onJump = { onJump(turn.anchorId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavigatorTurnRow(
    turn: NavTurn,
    active: Boolean,
    opened: Boolean,
    highlight: String,
    onToggleOpen: () -> Unit,
    onJump: () -> Unit,
) {
    val dark = isDark()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(uiShape(10.dp))
            .background(if (active) xmPrimarySoft(dark) else Color.Transparent)
            .clickable { onJump() }
            .padding(start = 2.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            if (opened) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            null,
            tint = xmMuted(dark),
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
                .clip(CircleShape)
                .clickable { onToggleOpen() },
        )
        Spacer(Modifier.width(2.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.chat_nav_round, turn.index),
                style = MaterialTheme.typography.labelSmall,
                color = if (active) xmPrimary(dark) else xmMuted(dark),
                maxLines = 1,
            )
            NavigatorHighlightText(
                text = turn.question.lineSummary(),
                highlight = highlight,
                style = MaterialTheme.typography.bodySmall,
                baseColor = if (active) xmText(dark) else xmTextSub(dark),
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun NavigatorAnswerPreview(
    text: String,
    highlight: String,
    onJump: () -> Unit,
) {
    val dark = isDark()
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 2.dp, top = 1.dp, bottom = 5.dp)
            .clip(uiShape(8.dp))
            .background(xmSurfaceSunken(dark))
            .clickable { onJump() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        if (text.isBlank()) {
            Text("…", style = MaterialTheme.typography.bodySmall, color = xmMuted(dark))
        } else {
            NavigatorHighlightText(
                text = text,
                highlight = highlight,
                style = MaterialTheme.typography.bodySmall,
                baseColor = xmTextSub(dark),
                maxLines = 12,
            )
        }
    }
}

@Composable
private fun NavigatorHighlightText(
    text: String,
    highlight: String,
    style: TextStyle,
    baseColor: Color,
    maxLines: Int,
) {
    val dark = isDark()
    val hlBg = xmPrimary(dark).copy(alpha = 0.3f)
    val annotated = remember(text, highlight, hlBg) {
        if (highlight.isBlank()) {
            AnnotatedString(text)
        } else {
            buildAnnotatedString {
                val lower = text.lowercase()
                val needle = highlight.lowercase()
                var cursor = 0
                while (true) {
                    val hit = lower.indexOf(needle, cursor)
                    if (hit < 0) {
                        append(text.substring(cursor))
                        break
                    }
                    append(text.substring(cursor, hit))
                    withStyle(
                        SpanStyle(
                            background = hlBg,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    ) { append(text.substring(hit, hit + needle.length)) }
                    cursor = hit + needle.length
                }
            }
        }
    }
    Text(
        annotated,
        style = style,
        color = baseColor,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

private fun String.lineSummary(): String = replace('\n', ' ').trim()

@Composable
private fun MessageItem(
    item: ChatItem,
    avatarPath: String?,
    showThinking: Boolean,
    workspacePath: String? = null,
    openWithPackage: String = "",
    useOpenWith: Boolean = false,
    retryTarget: ChatItem? = null,
    onRetrySend: (String, List<Attachment>?) -> Unit = { _, _ -> },
    isLast: Boolean = false,
    canMutate: Boolean = false,
    onEditUser: () -> Unit = {},
    onRegenerate: () -> Unit = {},
    onSaveTask: () -> Unit = {},
    jumpHighlight: Boolean = false,
) {
    val dark = isDark()
    val isUser = item.role == "user"
    val isError = !item.isStreaming && !isUser && item.content.startsWith(ERROR_CONTENT_PREFIX)
    val thinkingVisible = !isUser && showThinking && !item.thinking.isNullOrBlank()
    val hasTimeline = !isUser && item.segments.isNotEmpty()
    val flashAlpha by animateFloatAsState(
        targetValue = if (jumpHighlight) 1f else 0f,
        animationSpec = tween(if (jumpHighlight) 0 else 1200),
        label = "navJumpFlash",
    )
    val flashColor = xmPrimary(dark).copy(alpha = flashAlpha * 0.9f)
    val flashRadiusPx = with(LocalDensity.current) { 16.dp.toPx() }
    val fileRefRevision = item.toolResults.size * 31 + item.toolCalls.size + item.segments.size
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .drawBehind {
                if (flashColor.alpha > 0.004f) {
                    drawRoundRect(
                        color = flashColor,
                        cornerRadius = CornerRadius(flashRadiusPx),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            },
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (!isUser) {
            AvatarImage(avatarPath, 28.dp)
            Spacer(Modifier.width(8.dp))
        }
        Column(
            modifier = Modifier.widthIn(
                max = if (isUser) bubbleMaxWidth() * 0.82f else bubbleMaxWidth(),
            ),
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        ) {
            if (!isUser && !hasTimeline && thinkingVisible) {
                ThinkingBlock(
                    item.thinking,
                    defaultExpanded = item.isStreaming,
                    streaming = item.isStreaming,
                    durationMs = null,
                )
                Spacer(Modifier.height(6.dp))
            }
            if (isUser || !hasTimeline) {
                if (item.content.isNotBlank() || item.attachments.isNotEmpty() ||
                    (item.isStreaming && item.content.isBlank() && !thinkingVisible &&
                        item.mediaStatus == null)
                ) {
                    MessageBubble(
                        content = item.content,
                        isUser = isUser,
                        isStreaming = item.isStreaming,
                        attachments = item.attachments,
                        skillTags = item.skillTags,
                        workspacePath = workspacePath,
                        fileRefRevision = fileRefRevision,
                        openDownload = item.openDownload,
                        openWithPackage = openWithPackage,
                        useOpenWith = useOpenWith,
                        isError = isError,
                        onRetry = if (isError && retryTarget != null) {
                            { onRetrySend(retryTarget.content, retryTarget.attachments.takeIf { it.isNotEmpty() }) }
                        } else {
                            null
                        },
                    )
                }
            } else {
                val lastIndex = item.segments.lastIndex
                val hasText = item.segments.any { it is ReplySegment.Text }
                val hasMediaSegments = item.segments.any {
                    it is ReplySegment.Media && it.paths.isNotEmpty()
                }
                item.segments.forEachIndexed { segIndex, seg ->
                    when (seg) {
                        is ReplySegment.Thinking -> if (showThinking && seg.content.isNotBlank()) {
                            val active = item.isStreaming && segIndex == lastIndex
                            ThinkingBlock(
                                seg.content,
                                defaultExpanded = active,
                                streaming = active,
                                durationMs = seg.durationMs,
                            )
                        }
                        is ReplySegment.Text -> MessageBubble(
                            content = seg.content,
                            isUser = false,
                            isStreaming = item.isStreaming && segIndex == lastIndex,
                            workspacePath = workspacePath,
                            fileRefRevision = fileRefRevision,
                            openDownload = item.openDownload.takeIf { segIndex == lastIndex },
                            openWithPackage = openWithPackage,
                            useOpenWith = useOpenWith,
                            isError = isError && segIndex == lastIndex,
                            onRetry = if (isError && retryTarget != null && segIndex == lastIndex) {
                                { onRetrySend(retryTarget.content, retryTarget.attachments.takeIf { it.isNotEmpty() }) }
                            } else {
                                null
                            },
                        )
                        is ReplySegment.ToolGroup -> ToolGroupCard(
                            seg.calls,
                            item.toolResults,
                            item.toolLiveOutputs,
                        )
                        is ReplySegment.Media -> {
                            val media = seg.paths.mapNotNull { path ->
                                item.attachments.firstOrNull { it.localPath == path }
                            }
                            if (media.isNotEmpty()) {
                                MessageBubble(
                                    content = "",
                                    isUser = false,
                                    isStreaming = false,
                                    attachments = media,
                                )
                            }
                        }
                        is ReplySegment.Ask -> AskSegmentCard(seg)
                        is ReplySegment.SubAgent -> SubAgentCard(seg.agent, workspacePath, fileRefRevision)
                    }
                    if (segIndex != lastIndex) Spacer(Modifier.height(6.dp))
                }
                if (item.attachments.isNotEmpty() && !hasMediaSegments) {
                    Spacer(Modifier.height(6.dp))
                    MessageBubble(
                        content = "",
                        isUser = false,
                        isStreaming = false,
                        attachments = item.attachments,
                    )
                }
                if (item.isStreaming && !hasText && item.mediaStatus == null &&
                    item.attachments.isEmpty()
                ) {
                    MessageBubble(
                        content = "",
                        isUser = false,
                        isStreaming = true,
                        openWithPackage = openWithPackage,
                        useOpenWith = useOpenWith,
                    )
                }
            }
            if (!isUser && item.isStreaming && item.mediaStatus != null) {
                Spacer(Modifier.height(6.dp))
                MediaStatusBubble(item.mediaStatus, item.mediaAspect)
            }
            MessageFooter(
                item = item,
                isUser = isUser,
                isLast = isLast,
                canMutate = canMutate,
                onEdit = onEditUser,
                onRegenerate = onRegenerate,
                onSaveTask = onSaveTask,
            )
        }
    }
}

@Composable
private fun MessageFooter(
    item: ChatItem,
    isUser: Boolean,
    isLast: Boolean = false,
    canMutate: Boolean = false,
    onEdit: () -> Unit = {},
    onRegenerate: () -> Unit = {},
    onSaveTask: () -> Unit = {},
) {
    val dark = isDark()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val usageText = if (item.isStreaming) {
        null
    } else {
        item.usage?.let { formatRoundUsage(context, it) }
    }
    val showCopy = !item.isStreaming && item.content.isNotBlank()
    val showEdit = isUser && canMutate && !item.isStreaming && (item.content.isNotBlank() || item.attachments.isNotEmpty())
    val isErrorBubble = !isUser && item.content.startsWith(ERROR_CONTENT_PREFIX)
    val showRegenerate = !isUser && isLast && canMutate && !item.isStreaming && !isErrorBubble
    val showSaveTask = TASKS_FEATURE_ENABLED && !item.isStreaming && item.content.isNotBlank()
    if (usageText == null && !showCopy && !showEdit && !showRegenerate && !showSaveTask) return

    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (usageText != null) {
            Text(
                usageText,
                style = MaterialTheme.typography.labelSmall,
                color = xmMuted(dark).copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (showEdit) {
            Spacer(Modifier.width(4.dp))
            FooterMiniButton(label = stringResource(R.string.chat_edit), dark = dark, onClick = onEdit)
        }
        if (showRegenerate) {
            Spacer(Modifier.width(4.dp))
            FooterMiniButton(label = stringResource(R.string.chat_regenerate), dark = dark, onClick = onRegenerate)
        }
        if (showSaveTask) {
            Spacer(Modifier.width(4.dp))
            FooterMiniButton(label = stringResource(R.string.chat_save_as_task), dark = dark, onClick = onSaveTask)
        }
        if (showCopy) {
            Spacer(Modifier.width(4.dp))
            FooterMiniButton(
                label = if (copied) stringResource(R.string.chat_copied) else stringResource(R.string.chat_copy),
                dark = dark,
                active = copied,
            ) {
                clipboard.setText(AnnotatedString(item.content))
                copied = true
                scope.launch {
                    delay(1500)
                    copied = false
                }
            }
        }
    }
}

@Composable
private fun FooterMiniButton(label: String, dark: Boolean, active: Boolean = false, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
        modifier = Modifier.height(22.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) xmPrimary(dark) else xmMuted(dark),
        )
    }
}

@Composable
private fun PendingShotBar(name: String, onClear: () -> Unit) {
    val dark = isDark()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 3.dp)
            .clip(uiShape(10.dp))
            .background(xmSurfaceSubtle(dark))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("📷", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.chat_screenshot_ready, name),
            style = MaterialTheme.typography.labelSmall,
            color = xmTextSub(dark),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onClear, modifier = Modifier.size(24.dp)) {
            Icon(
                rememberVectorPainter(Icons.Filled.Close), stringResource(R.string.chat_remove_screenshot),
                modifier = Modifier.size(14.dp), tint = xmMuted(dark),
            )
        }
    }
}

@Composable
private fun BubbleSkillTag(tag: MessageSkillTag, color: Color) {
    Row(
        Modifier
            .clip(uiShape(9.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            rememberVectorPainter(SkillStoreIcon),
            contentDescription = null,
            modifier = Modifier.size(11.dp),
            tint = color,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            tag.name,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 140.dp),
        )
    }
}

private data class BubbleShell(
    val shape: Shape,
    val bg: Color,
    val border: BorderStroke?,
    val fg: Color,
    val transparent: Boolean,
)

private data class AuxShell(
    val fill: Color,
    val border: BorderStroke?,
    val transparent: Boolean,
)

@Composable
private fun auxCardShell(fill: Color, borderColor: Color): AuxShell {
    return when (LocalBubbleStyle.current) {
        BubbleStyle.OFF -> AuxShell(Color.Transparent, null, transparent = true)
        BubbleStyle.OUTLINE -> AuxShell(
            fill = Color.Transparent,
            border = BorderStroke(maxOf(uiBorderWidth(), 1.dp), borderColor),
            transparent = true,
        )
        BubbleStyle.FILLED -> when {
            LocalUiStyle.current == UiStyle.NEUMORPHIC -> AuxShell(fill, null, transparent = false)
            uiBorderWidth() > 0.dp -> AuxShell(fill, BorderStroke(uiBorderWidth(), borderColor), transparent = false)
            else -> AuxShell(fill, null, transparent = false)
        }
    }
}

private val AuxShell.shellVisible: Boolean
    get() = !transparent || border != null

@Composable
private fun auxNeuInset(shell: AuxShell, shape: Shape, dark: Boolean, intensity: Float = 0.38f): Modifier =
    if (!shell.transparent && LocalUiStyle.current == UiStyle.NEUMORPHIC) {
        Modifier.neumorphicInset(shape, rememberNeuShadowStyle(dark), intensity)
    } else {
        Modifier
    }

@Composable
private fun buildBubbleShell(
    bubbleStyle: BubbleStyle,
    isUser: Boolean,
    isError: Boolean,
    dark: Boolean,
    baseShape: Shape,
): BubbleShell {
    val transparent = bubbleStyle.transparent
    val shape = when (bubbleStyle) {
        BubbleStyle.OFF -> RectangleShape
        else -> baseShape
    }
    val bg = when {
        transparent -> Color.Transparent
        isUser -> xmUserBubble(dark)
        isError -> xmErrorBubble(dark)
        else -> xmAssistantBubble(dark)
    }
    val border = when {
        bubbleStyle == BubbleStyle.OFF -> null
        bubbleStyle == BubbleStyle.OUTLINE -> when {
            isUser -> BorderStroke(maxOf(uiBorderWidth(), 1.dp), xmPrimary(dark).copy(alpha = 0.55f))
            isError -> BorderStroke(maxOf(uiBorderWidth(), 1.dp), xmDanger(dark).copy(alpha = 0.35f))
            else -> BorderStroke(maxOf(uiBorderWidth(), 1.dp), xmBorder(dark))
        }
        isUser -> null
        isError -> BorderStroke(uiBorderWidth(), xmDanger(dark).copy(alpha = 0.35f))
        else -> if (LocalUiStyle.current == UiStyle.NEUMORPHIC) {
            null
        } else {
            BorderStroke(uiBorderWidth(), xmBorder(dark))
        }
    }
    val fg = when {
        transparent -> if (isError) xmDanger(dark) else xmText(dark)
        isUser -> AppColors.onBubble(bg, dark)
        isError -> if (BubbleColorsState.error != null) AppColors.onBubble(bg, dark) else xmDanger(dark)
        else -> if (BubbleColorsState.assistant != null) AppColors.onBubble(bg, dark) else xmText(dark)
    }
    return BubbleShell(shape, bg, border, fg, transparent)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageBubble(
    content: String,
    isUser: Boolean,
    isStreaming: Boolean,
    attachments: List<Attachment> = emptyList(),
    skillTags: List<MessageSkillTag> = emptyList(),
    workspacePath: String? = null,
    fileRefRevision: Int = 0,
    openDownload: OpenFileInfo? = null,
    openWithPackage: String = "",
    useOpenWith: Boolean = false,
    isError: Boolean = false,
    onRetry: (() -> Unit)? = null,
) {
    val dark = isDark()
    val context = LocalContext.current
    val baseShape = if (isUser) {
        RoundedCornerShape(
            topStart = 16.dp,
            topEnd = 16.dp,
            bottomEnd = 6.dp,
            bottomStart = 16.dp,
        )
    } else {
        uiShape(16.dp)
    }
    val shell = buildBubbleShell(
        bubbleStyle = LocalBubbleStyle.current,
        isUser = isUser,
        isError = isError,
        dark = dark,
        baseShape = baseShape,
    )
    val shape = shell.shape
    val bg = shell.bg
    val border = shell.border
    val fg = shell.fg
    val uiStyle = LocalUiStyle.current
    val linkColor = if (isUser && !shell.transparent) fg else xmPrimary(dark)
    val neu = uiStyle == UiStyle.NEUMORPHIC && !shell.transparent && !isUser && !isError
    val neuShadow = rememberNeuShadowStyle(dark)
    val resolvedFileRefs = rememberFileRefResolver(workspacePath, fileRefRevision)
    val bubbleFileRefs = if (isUser || isError) null else resolvedFileRefs
    val bubbleModifier = if (neu) {
        Modifier.widthIn(max = bubbleMaxWidth()).neumorphicRaised(shape, neuShadow, intensity = 0.5f)
    } else {
        Modifier.widthIn(max = bubbleMaxWidth())
    }
    Surface(
        shape = shape,
        color = bg,
        contentColor = fg,
        border = border,
        modifier = bubbleModifier,
    ) {
        CompositionLocalProvider(LocalLinkColor provides linkColor) {
        val mediaOnly = attachments.isNotEmpty() && content.isBlank() && skillTags.isEmpty()
        Column(
            Modifier.padding(
                horizontal = if (mediaOnly) 6.dp else 14.dp,
                vertical = when {
                    mediaOnly -> 6.dp
                    isUser -> 10.dp
                    else -> 12.dp
                },
            ),
        ) {
            if (skillTags.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(
                        bottom = if (content.isNotBlank() || attachments.isNotEmpty()) 8.dp else 0.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    skillTags.forEach { tag -> BubbleSkillTag(tag, fg) }
                }
            }
            if (attachments.isNotEmpty()) {
                AttachmentsInBubble(
                    attachments,
                    fg,
                    Modifier.padding(bottom = if (content.isNotBlank()) 8.dp else 0.dp),
                    fullWidth = !isUser,
                )
            }
            AnimatedVisibility(
                visible = isStreaming && content.isBlank() && attachments.isEmpty(),
                exit = fadeOut(AppAnim.enterSpec()),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.chat_model_responding),
                        style = MaterialTheme.typography.bodyMedium,
                        color = fg,
                    )
                    Spacer(Modifier.width(8.dp))
                    ThinkingDots(fg)
                }
            }
            if (content.isNotBlank()) {
                SelectionContainer {
                    if (isError && !isStreaming) {
                        Text(content, style = MaterialTheme.typography.bodyLarge, color = fg)
                    } else {
                        AutoMarkdownContent(content, isStreaming, fileRefs = bubbleFileRefs)
                    }
                }
            }
            if (!isUser && !isStreaming && openDownload != null) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    onClick = {
                        openDownloadedFile(context, openDownload, useOpenWith = false, openWithPackage = "")
                    },
                    shape = uiShape(12.dp),
                    color = xmPrimarySoft(dark),
                    border = BorderStroke(uiBorderWidth(), xmPrimary(dark).copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            rememberVectorPainter(AttachFileIcon),
                            null,
                            modifier = Modifier.size(15.dp),
                            tint = xmPrimary(dark),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            openDownload.fileName,
                            style = MaterialTheme.typography.labelMedium,
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(R.string.chat_viewer_open),
                            style = MaterialTheme.typography.labelMedium,
                            color = xmOnPrimary(dark),
                            modifier = Modifier
                                .clip(uiShape(8.dp))
                                .background(xmPrimary(dark))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
            if (isError && onRetry != null) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Surface(
                        shape = uiShape(10.dp),
                        color = xmPrimary(dark),
                        onClick = onRetry,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.Refresh,
                                null,
                                modifier = Modifier.size(13.dp),
                                tint = xmOnPrimary(dark),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.chat_retry), style = MaterialTheme.typography.labelMedium, color = xmOnPrimary(dark))
                        }
                    }
                }
            }
        }
        }
    }
}

private val MediaImageIcon: ImageVector by lazy {
    materialIcon(name = "Filled.MediaImage") {
        materialPath {
            moveTo(21f, 19f)
            verticalLineTo(5f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            horizontalLineTo(5f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            close()
            moveTo(8.5f, 13.5f)
            lineToRelative(2.5f, 3.01f)
            lineTo(14.5f, 12f)
            lineToRelative(4.5f, 6f)
            horizontalLineTo(5f)
            lineToRelative(3.5f, -4.5f)
            close()
        }
    }
}

private val MediaVideoIcon: ImageVector by lazy {
    materialIcon(name = "Filled.MediaVideo") {
        materialPath {
            moveTo(18f, 4f)
            lineToRelative(2f, 4f)
            horizontalLineToRelative(-3f)
            lineToRelative(-2f, -4f)
            horizontalLineToRelative(-2f)
            lineToRelative(2f, 4f)
            horizontalLineToRelative(-3f)
            lineToRelative(-2f, -4f)
            horizontalLineTo(8f)
            lineToRelative(2f, 4f)
            horizontalLineTo(7f)
            lineTo(5f, 4f)
            horizontalLineTo(4f)
            curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f)
            lineTo(2f, 18f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(16f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(4f)
            horizontalLineToRelative(-4f)
            close()
        }
    }
}

@Composable
private fun MediaStatusBubble(text: String, aspect: String?) {
    val dark = isDark()
    val shell = buildBubbleShell(
        bubbleStyle = LocalBubbleStyle.current,
        isUser = false,
        isError = false,
        dark = dark,
        baseShape = uiShape(20.dp),
    )
    val ratio = remember(aspect) {
        val parts = aspect?.split(':')
        if (parts != null && parts.size == 2) {
            val w = parts[0].toFloatOrNull()
            val h = parts[1].toFloatOrNull()
            if (w != null && h != null && w > 0f && h > 0f) w / h else null
        } else null
    }
    if (ratio == null) {
        Surface(
            shape = shell.shape,
            color = shell.bg,
            contentColor = shell.fg,
            border = shell.border,
            modifier = Modifier.widthIn(max = bubbleMaxWidth()),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(text, style = MaterialTheme.typography.bodyMedium, color = shell.fg)
                ThinkingDots(shell.fg)
            }
        }
        return
    }
    val isVideo = "视频" in text
    Surface(
        shape = shell.shape,
        color = shell.bg,
        contentColor = shell.fg,
        border = shell.border,
        modifier = Modifier
            .width(bubbleMaxWidth())
            .aspectRatio(ratio),
    ) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                rememberVectorPainter(if (isVideo) MediaVideoIcon else MediaImageIcon),
                contentDescription = null,
                tint = shell.fg.copy(alpha = 0.45f),
                modifier = Modifier.size(44.dp),
            )
            Spacer(Modifier.height(10.dp))
            CircularProgressIndicator(
                color = xmPrimary(dark),
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = shell.fg.copy(alpha = 0.8f),
            )
        }
    }
}

private class StreamingParagraphState {
    private var lastText = ""
    private var cached: List<String> = emptyList()
    private val stable = mutableListOf<String>()
    private var stableEnd = 0

    fun split(text: String): List<String> {
        if (text == lastText) return cached
        if (!text.startsWith(lastText)) {
            stable.clear()
            stableEnd = 0
            cached = emptyList()
            lastText = ""
        }
        var pos = maxOf(stableEnd, lastText.length - 1)
        while (true) {
            val idx = text.indexOf("\n\n", pos)
            if (idx < 0) break
            stable.add(text.substring(stableEnd, idx))
            stableEnd = idx + 2
            pos = stableEnd
        }
        lastText = text
        cached = if (stableEnd >= text.length) {
            stable.toList()
        } else {
            val out = ArrayList<String>(stable.size + 1)
            out.addAll(stable)
            out.add(text.substring(stableEnd))
            out
        }
        return cached
    }
}

@Composable
private fun StreamingPlainText(
    text: String,
    style: TextStyle,
    color: Color,
    streaming: Boolean = false,
) {
    val state = remember { StreamingParagraphState() }
    val paragraphs = state.split(text)
    val textStyle = remember(style, color) { style.copy(color = color) }
    Column {
        paragraphs.forEachIndexed { i, para ->
            if (i > 0) Spacer(Modifier.height(style.lineHeight.value.dp))
            val spans = remember(para) { listOf(InlineSpan.Text(para)) }
            StreamingTailText(
                spans = spans,
                style = textStyle,
                modifier = Modifier.fillMaxWidth(),
                animated = streaming && i == paragraphs.lastIndex,
            )
        }
    }
}

@Composable
private fun ThinkingDots(color: Color) {
    val transition = rememberInfiniteTransition(label = "thinkingDots")
    val alphas = listOf(0, 150, 300).map { delay ->
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, delayMillis = delay),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dot$delay",
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        alphas.forEach { a ->
            Box(Modifier.size(6.dp).background(color.copy(alpha = a.value), CircleShape))
        }
    }
}

private const val TASK_PREVIEW_CHARS = 150

@Composable
private fun SubAgentCard(
    agent: SubAgentSegment,
    workspacePath: String? = null,
    fileRefRevision: Int = 0,
) {
    val dark = isDark()
    val fileRefs = rememberFileRefResolver(workspacePath, fileRefRevision)
    val running = agent.phase == SubAgentPhase.RUNNING
    val failed = agent.phase == SubAgentPhase.FAILED
    var expanded by rememberSaveable(agent.id) { mutableStateOf(running) }
    var taskExpanded by rememberSaveable(agent.id) { mutableStateOf(false) }
    LaunchedEffect(agent.phase) {
        expanded = when (agent.phase) {
            SubAgentPhase.RUNNING -> true
            SubAgentPhase.DONE -> false
            SubAgentPhase.FAILED -> true
        }
    }
    val statusText = when {
        agent.phase == SubAgentPhase.DONE -> stringResource(R.string.chat_subagent_done)
        failed -> stringResource(R.string.chat_subagent_failed)
        agent.output.isNotBlank() -> stringResource(R.string.chat_subagent_writing)
        agent.thinking.isNotBlank() -> stringResource(R.string.chat_subagent_thinking)
        else -> stringResource(R.string.chat_subagent_waiting)
    }
    val uiStyle = LocalUiStyle.current
    val shell = auxCardShell(
        fill = AppColors.surfaceSubtle(dark, uiStyle),
        borderColor = xmBorder(dark),
    )
    val cardShape = if (shell.transparent && shell.border == null) RectangleShape else uiShape(14.dp)
    val innerPadding = if (shell.shellVisible) {
        Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
    } else {
        Modifier
    }
    Surface(
        shape = cardShape,
        color = shell.fill,
        border = shell.border,
        modifier = Modifier
            .fillMaxWidth()
            .then(auxNeuInset(shell, cardShape, dark, 0.36f)),
    ) {
    Column(Modifier.fillMaxWidth().then(innerPadding)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(uiShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (running) {
                CircularProgressIndicator(
                    modifier = Modifier.size(11.dp),
                    strokeWidth = 1.5.dp,
                    color = xmPrimary(dark),
                )
            } else {
                StatusDot(if (failed) xmDanger(dark) else xmPrimary(dark))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.chat_subagent_default_name),
                style = MaterialTheme.typography.labelMedium,
                color = if (failed) xmDanger(dark) else xmPrimary(dark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                statusText,
                style = MaterialTheme.typography.labelSmall,
                color = if (failed) xmDanger(dark) else xmMuted(dark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                null,
                modifier = Modifier.size(14.dp),
                tint = xmMuted(dark),
            )
        }
        if (agent.task.isNotBlank()) {
            val longTask = agent.task.length > TASK_PREVIEW_CHARS
            Text(
                agent.task,
                style = MaterialTheme.typography.bodySmall,
                color = xmMuted(dark),
                maxLines = if (taskExpanded) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
                    .then(if (longTask) Modifier.clickable { taskExpanded = !taskExpanded } else Modifier),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(AppAnim.enterSpec()) + fadeIn(AppAnim.enterSpec()),
            exit = shrinkVertically(AppAnim.enterSpec()) + fadeOut(AppAnim.enterSpec()),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 4.dp)
                    .animateContentSize(AppAnim.enterSpec()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                agent.rounds.forEach { round ->
                    if (round.thinking.isNotBlank()) {
                        ThinkingBlock(
                            round.thinking,
                            defaultExpanded = false,
                            streaming = false,
                            durationMs = null,
                            insideBubble = true,
                        )
                    }
                    if (round.text.isNotBlank()) {
                        SelectionContainer {
                            AutoMarkdownContent(round.text, streaming = false, fileRefs = fileRefs)
                        }
                    }
                    if (round.toolCalls.isNotEmpty()) {
                        ToolGroupCard(round.toolCalls, round.toolResults, insideBubble = true)
                    } else {
                        round.tools.forEach { entry -> SubAgentToolRow(entry, dark) }
                    }
                }
                if (agent.thinking.isNotBlank()) {
                    ThinkingBlock(
                        agent.thinking,
                        defaultExpanded = false,
                        streaming = running,
                        durationMs = null,
                        insideBubble = true,
                    )
                }
                if (agent.output.isNotBlank()) {
                    SelectionContainer {
                        AutoMarkdownContent(agent.output, streaming = running, fileRefs = fileRefs)
                    }
                } else if (running) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.chat_subagent_waiting),
                            style = MaterialTheme.typography.bodySmall,
                            color = xmMuted(dark),
                        )
                        Spacer(Modifier.width(8.dp))
                        ThinkingDots(xmMuted(dark))
                    }
                }
                if (failed && !agent.error.isNullOrBlank()) {
                    Text(
                        agent.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = xmDanger(dark),
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun SubAgentToolRow(entry: String, dark: Boolean) {
    val ok = entry.startsWith("✓")
    val raw = entry.drop(2).trim()
    val kind = remember(raw) { toolActionKind(raw, null) }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            actionIcon(kind),
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = if (ok) xmPrimary(dark).copy(alpha = 0.8f) else xmDanger(dark),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            raw.ifEmpty { entry },
            style = MaterialTheme.typography.labelMedium,
            color = if (ok) xmTextSub(dark) else xmDanger(dark),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val LIVE_DETAIL_MIN_MS = 2000L

@Composable
private fun ToolActionEntry(
    call: ToolCallDisplay,
    result: ToolResultInfo?,
    live: String?,
    detailOpen: MutableMap<String, Boolean>,
    dark: Boolean,
) {
    val context = LocalContext.current
    val failed = result?.ok == false
    val changes = result?.fileChanges.orEmpty()
    val done = result != null
    val kind = remember(call.name, call.arguments) { toolActionKind(call.name, call.arguments) }
    val summary = remember(kind, call.name, call.arguments, result, done) {
        actionPhrase(
            context = context,
            kind = kind,
            args = call.arguments,
            result = result?.result,
            done = done,
            name = call.name,
            fileCount = changes.size,
        )
    }
    val command = remember(call.name, call.arguments) {
        commandTextOf(call.name, call.arguments)
    }
    val hasApk = result?.ok == true && !result.apkPath.isNullOrBlank()
    var autoOpen by remember(call.id) { mutableStateOf(failed || hasApk) }
    var autoOpenedAt by remember(call.id) { mutableStateOf(0L) }
    LaunchedEffect(call.id, failed, done, live.isNullOrEmpty(), hasApk) {
        when {
            failed || hasApk -> autoOpen = true
            !done && !live.isNullOrEmpty() -> if (!autoOpen) {
                autoOpen = true
                autoOpenedAt = android.os.SystemClock.elapsedRealtime()
            }
            done && autoOpen && autoOpenedAt > 0L -> {
                val elapsed = android.os.SystemClock.elapsedRealtime() - autoOpenedAt
                if (elapsed < LIVE_DETAIL_MIN_MS) delay(LIVE_DETAIL_MIN_MS - elapsed)
                autoOpen = false
            }
        }
    }
    val open = detailOpen[call.id] ?: autoOpen
    Column(Modifier.fillMaxWidth()) {
        ToolActionRow(
            call = call,
            result = result,
            liveOutput = live,
            expanded = open,
            onToggle = { detailOpen[call.id] = !open },
            dark = dark,
        )
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(AppAnim.enterSpec()) + fadeIn(AppAnim.enterSpec()),
            exit = shrinkVertically(AppAnim.enterSpec()) + fadeOut(AppAnim.enterSpec()),
        ) {
            ToolCallDetail(
                result = result,
                changes = changes,
                liveOutput = live?.takeIf { result == null && it.isNotEmpty() },
                dark = dark,
                summary = summary,
                command = command,
                dirListMode = isListDirCall(call),
                searchHitMode = isSearchWorkspaceCall(call),
                searchFileMode = isSearchFileCall(call),
                modifier = Modifier.padding(start = 8.dp, top = 4.dp, bottom = 2.dp),
            )
        }
    }
}

@Composable
internal fun ToolGroupCard(
    calls: List<ToolCallDisplay>,
    results: List<ToolResultInfo>,
    liveOutputs: Map<String, String> = emptyMap(),
    modifier: Modifier = Modifier,
    insideBubble: Boolean = false,
) {
    if (calls.isEmpty()) return
    val dark = isDark()
    val context = LocalContext.current
    val resultById = remember(calls, results) {
        calls.associate { call -> call.id to results.firstOrNull { it.toolCallId == call.id } }
    }
    val allDone = calls.all { resultById[it.id] != null }
    val failedCount = calls.count { resultById[it.id]?.ok == false }
    val hasFailure = failedCount > 0
    val isSingle = calls.size == 1
    val groupKey = calls.first().id
    var previewImage by remember { mutableStateOf<String?>(null) }
    val groupResults = results.filter { r -> calls.any { it.id == r.toolCallId } }
    val mediaImages = groupResults.flatMap { it.mediaImages }.distinct()
    val mediaVideos = groupResults.flatMap { it.mediaVideos }.distinct()
    val mediaAudios = groupResults.flatMap { it.mediaAudios }.distinct()
    val detailOpen = remember(groupKey) { mutableStateMapOf<String, Boolean>() }
    var expanded by remember(groupKey) { mutableStateOf(!allDone) }
    var userToggled by remember(groupKey) { mutableStateOf(false) }
    val hasApkResult = groupResults.any { it.ok && !it.apkPath.isNullOrBlank() }
    LaunchedEffect(allDone, failedCount, hasApkResult) {
        if (isSingle || userToggled) return@LaunchedEffect
        expanded = if (allDone) (hasFailure || hasApkResult) else true
    }
    val runningCall = calls.firstOrNull { resultById[it.id] == null }
    val doneCount = calls.count { resultById[it.id] != null }
    val headerText = if (runningCall != null) {
        actionPhrase(
            context = context,
            kind = toolActionKind(runningCall.name, runningCall.arguments),
            args = runningCall.arguments,
            result = null,
            done = false,
            name = runningCall.name,
            fileCount = 0,
        )
    } else {
        summarizeActionGroup(context, calls, results)
    }
    val headerTint = when {
        runningCall != null -> xmPrimary(dark)
        hasFailure -> xmDanger(dark)
        else -> xmTextSub(dark)
    }
    val uiStyle = LocalUiStyle.current
    val shell = if (insideBubble) {
        AuxShell(Color.Transparent, null, transparent = true)
    } else {
        auxCardShell(fill = AppColors.surfaceSubtle(dark, uiStyle), borderColor = xmBorder(dark))
    }
    val cardShape = if (shell.transparent && shell.border == null) RectangleShape else uiShape(14.dp)
    val cardPadding = if (shell.shellVisible) {
        Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
    } else {
        Modifier
    }
    Surface(
        shape = cardShape,
        color = shell.fill,
        border = shell.border,
        modifier = modifier
            .fillMaxWidth()
            .then(auxNeuInset(shell, cardShape, dark, 0.36f)),
    ) {
    Column(
        Modifier
            .fillMaxWidth()
            .then(cardPadding),
    ) {
        if (!isSingle) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(uiShape(6.dp))
                    .clickable {
                        userToggled = true
                        expanded = !expanded
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (runningCall != null) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(10.dp),
                        strokeWidth = 1.5.dp,
                        color = xmPrimary(dark),
                    )
                } else {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (hasFailure) xmDanger(dark)
                                else xmMuted(dark).copy(alpha = 0.65f),
                            ),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    headerText,
                    style = MaterialTheme.typography.labelMedium,
                    color = headerTint,
                    modifier = Modifier.weight(1f),
                )
                if (hasFailure) {
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = uiShape(5.dp),
                        color = xmDangerBg(dark),
                    ) {
                        Text(
                            stringResource(R.string.chat_action_failed_count, failedCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = xmDanger(dark),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                if (runningCall != null && calls.size > 1) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "$doneCount/${calls.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = xmMuted(dark),
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(4.dp))
                ToolToggleChevron(expanded, xmMuted(dark).copy(alpha = 0.8f))
            }
        }
        if (isSingle) {
            val call = calls.first()
            ToolActionEntry(
                call = call,
                result = resultById[call.id],
                live = liveOutputs[call.id],
                detailOpen = detailOpen,
                dark = dark,
            )
        } else {
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(AppAnim.enterSpec()) + fadeIn(AppAnim.enterSpec()),
                exit = shrinkVertically(AppAnim.enterSpec()) + fadeOut(AppAnim.enterSpec()),
            ) {
                Column(
                    Modifier
                        .padding(vertical = 2.dp)
                        .animateContentSize(AppAnim.enterSpec()),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    calls.forEach { call ->
                        ToolActionEntry(
                            call = call,
                            result = resultById[call.id],
                            live = liveOutputs[call.id],
                            detailOpen = detailOpen,
                            dark = dark,
                        )
                    }
                }
            }
        }
        if (mediaImages.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                mediaImages.forEach { path ->
                    val imageModifier = Modifier
                        .size(76.dp)
                        .clip(uiShape(8.dp))
                        .clickable { previewImage = path }
                    if (isGifPath(path)) {
                        GifImage(
                            path = path,
                            contentDescription = stringResource(R.string.create_result_images),
                            modifier = imageModifier,
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        AsyncImage(
                            model = File(path),
                            contentDescription = stringResource(R.string.create_result_images),
                            contentScale = ContentScale.Crop,
                            modifier = imageModifier,
                        )
                    }
                }
            }
        }
        if (mediaVideos.isNotEmpty()) {
            Column(
                Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                mediaVideos.forEach { path ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(uiShape(8.dp))
                            .background(xmSurfaceSubtle(dark))
                            .clickable { openLocalMedia(context, path, "video/mp4") }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            rememberVectorPainter(Icons.Filled.PlayArrow),
                            contentDescription = stringResource(R.string.create_open_video),
                            tint = xmPrimary(dark),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            File(path).name,
                            style = MaterialTheme.typography.labelMedium,
                            color = xmPrimary(dark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            stringResource(R.string.create_open_video),
                            style = MaterialTheme.typography.labelSmall,
                            color = xmMuted(dark),
                        )
                    }
                }
            }
        }
        if (mediaAudios.isNotEmpty()) {
            Column(
                Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                mediaAudios.forEach { path ->
                    AudioMessageCard(
                        path = path,
                        name = File(path).name,
                        mime = MediaFiles.mimeOf(path),
                        fg = xmPrimary(dark),
                        background = xmSurfaceSubtle(dark),
                        borderColor = xmPrimary(dark).copy(alpha = 0.15f),
                    )
                }
            }
        }
    }
    }
    previewImage?.let { path ->
        val sessionImages = LocalSessionImages.current
        val sessionIdx = sessionImages.indexOfFirst { it.filePath == path }
        val imgs = if (sessionIdx >= 0) sessionImages else mediaImages.map {
            ViewerImage(File(it).name, "", it, MediaFiles.mimeOf(it))
        }
        ImageViewerDialog(
            name = File(path).name,
            dataUrl = "",
            filePath = path,
            mime = MediaFiles.mimeOf(path),
            onDismiss = { previewImage = null },
            images = imgs,
            initialIndex = if (sessionIdx >= 0) sessionIdx else imgs.indexOfFirst { it.filePath == path }.coerceAtLeast(0),
        )
    }
}

@Composable
private fun StatusDot(color: Color) {
    Box(
        Modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(color),
    )
}

private fun parseAskAnswers(answer: String?, questionCount: Int): Map<Int, String> {
    if (answer.isNullOrBlank()) return emptyMap()
    if (questionCount <= 1) return mapOf(1 to answer.trim())
    val out = mutableMapOf<Int, String>()
    var last = 0
    for (raw in answer.lines()) {
        val line = raw.trim()
        if (line.isEmpty()) continue
        val m = Regex("^Q(\\d+)\\s*[:：]\\s*(.*)$").find(line)
        if (m != null) {
            val idx = m.groupValues[1].toIntOrNull()
            if (idx != null && idx >= 1) {
                last = idx
                out[idx] = m.groupValues[2].trim()
            }
        } else {
            if (last == 0) last = 1
            out[last] = (out[last].orEmpty() + "\n" + line).trim()
        }
    }
    return out
}

private fun splitAskAnswer(answer: String, options: List<String>): Pair<List<String>, List<String>> {
    val text = answer.trim()
    if (text.isEmpty()) return emptyList<String>() to emptyList()
    if (options.any { it.trim() == text }) return listOf(text) to emptyList()
    val parts = text.split(ASK_ANSWER_SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }
    val picked = parts.filter { p -> options.any { it.trim() == p } }
    val rest = parts.filter { p -> options.none { it.trim() == p } }
    return picked to rest
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AskSegmentCard(ask: ReplySegment.Ask, modifier: Modifier = Modifier) {
    val dark = isDark()
    val answered = ask.answer != null
    val questions = ask.questions
    val multi = questions.size > 1
    val answer = ask.answer
    var expanded by remember(answered) { mutableStateOf(!answered) }
    val answers = remember(answer, questions.size) { parseAskAnswers(answer, questions.size) }
    val moreLabel = stringResource(R.string.chat_ask_more, (answers.size - 1).coerceAtLeast(0))
    val firstQuestion = remember(questions) { questions.firstOrNull()?.question.orEmpty() }
    val summary = remember(answers, moreLabel, firstQuestion) {
        val first = answers.entries.minByOrNull { it.key }?.value.orEmpty()
        val answerPart = if (answers.size > 1) "$first $moreLabel" else first
        listOf(firstQuestion, answerPart).filter { it.isNotBlank() }.joinToString(" → ")
    }
    val askShape = uiShape(14.dp)
    val askNeu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    val askNeuShadow = rememberNeuShadowStyle(dark)
    val shell = auxCardShell(fill = AppColors.secondarySoft(dark, LocalUiStyle.current), borderColor = xmBorder(dark))
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = AppAnim.stateSpec(),
        label = "askChevronRotation",
    )
    val askPulse = rememberInfiniteTransition(label = "askPendingPulse")
    val pendingAlpha by askPulse.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(760), RepeatMode.Reverse),
        label = "askPendingAlpha",
    )
    Surface(
        shape = askShape,
        color = shell.fill,
        border = shell.border,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (askNeu && !shell.transparent) {
                    Modifier.neumorphicInset(askShape, askNeuShadow, intensity = 0.5f)
                } else {
                    Modifier
                }
            ),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(uiShape(10.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(uiShape(8.dp))
                        .background(xmPrimarySoft(dark)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        rememberVectorPainter(SparkleIcon),
                        null,
                        modifier = Modifier.size(14.dp),
                        tint = xmPrimary(dark),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(
                                if (answered) R.string.chat_ask_answered else R.string.chat_ask_pending,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = xmPrimary(dark),
                            maxLines = 1,
                        )
                        if (multi) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.chat_ask_count_pill, questions.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = xmPrimary(dark),
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(xmPrimarySoft(dark))
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                        if (!answered) {
                            Spacer(Modifier.width(6.dp))
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(xmPrimary(dark).copy(alpha = pendingAlpha)),
                            )
                        }
                    }
                    val subtitle = when {
                        !answered -> firstQuestion
                        !expanded -> summary
                        else -> ""
                    }
                    if (subtitle.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = xmTextSub(dark),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(xmSurface(dark)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        null,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = chevronRotation },
                        tint = xmTextSub(dark),
                    )
                }
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = AppAnim.enterSpec()) +
                    fadeIn(animationSpec = AppAnim.colorSpec()),
                exit = shrinkVertically(animationSpec = AppAnim.enterSpec()) +
                    fadeOut(animationSpec = AppAnim.colorSpec()),
            ) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = xmBorder(dark).copy(alpha = 0.5f))
                    Column(
                        Modifier
                            .heightIn(max = 300.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        expandedAskBody(
                            questions = questions,
                            multi = multi,
                            answers = answers,
                            answered = answered,
                            dark = dark,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun expandedAskBody(
    questions: List<AskQuestion>,
    multi: Boolean,
    answers: Map<Int, String>,
    answered: Boolean,
    dark: Boolean,
) {
    val otherPrefix = stringResource(R.string.chat_ask_custom_answer_prefix)
    val otherLabel = stringResource(R.string.ask_other_option)
    val yourAnswerLabel = stringResource(R.string.chat_ask_your_answer)
    val unansweredMarker = stringResource(R.string.chat_ask_skipped_answer)
    val multiHint = stringResource(R.string.chat_ask_multi_hint)
    Column(Modifier.padding(top = 2.dp)) {
        questions.forEachIndexed { qi, askQ ->
            Spacer(Modifier.height(if (qi == 0) 8.dp else 13.dp))
            val indent = if (multi) 28.dp else 0.dp
            Row(verticalAlignment = Alignment.Top) {
                if (multi) {
                    Box(
                        Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(xmPrimarySoft(dark)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${qi + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = xmPrimary(dark),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    askQ.question,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = xmText(dark),
                    modifier = Modifier.weight(1f),
                )
                if (askQ.multi) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        multiHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = xmPrimary(dark),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(xmPrimarySoft(dark))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            val own = answers[qi + 1].orEmpty().trim()
            val (picked, rest) = splitAskAnswer(own, askQ.options)
            if (askQ.options.isNotEmpty() || rest.isNotEmpty()) {
                Spacer(Modifier.height(7.dp))
                FlowRow(
                    modifier = Modifier.padding(start = indent),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    askQ.options.forEach { opt ->
                        AskOptionChip(opt, selected = picked.contains(opt.trim()))
                    }
                    if (rest.isNotEmpty()) {
                        AskOptionChip(otherLabel, selected = true)
                    }
                }
            }
            if (rest.isNotEmpty()) {
                Spacer(Modifier.height(7.dp))
                AskAnswerLine(
                    body = rest.joinToString(ASK_ANSWER_SEPARATOR) { part ->
                        if (part.startsWith(otherPrefix)) part.removePrefix(otherPrefix).trim() else part
                    },
                    label = yourAnswerLabel,
                    custom = rest.any { it.startsWith(otherPrefix) },
                    otherLabel = otherLabel,
                    modifier = Modifier.padding(start = indent),
                )
            } else if (own == unansweredMarker) {
                Spacer(Modifier.height(6.dp))
                Text(
                    own,
                    style = MaterialTheme.typography.labelSmall,
                    color = xmTextSub(dark),
                    modifier = Modifier.padding(start = indent),
                )
            }
        }
        if (!answered) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(uiShape(10.dp))
                    .background(xmSurfaceSunken(dark))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(xmPrimary(dark)),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    stringResource(R.string.chat_ask_waiting),
                    style = MaterialTheme.typography.labelSmall,
                    color = xmTextSub(dark),
                )
            }
        }
    }
}

@Composable
private fun AskOptionChip(text: String, selected: Boolean, modifier: Modifier = Modifier) {
    val dark = isDark()
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    val neuShadow = rememberNeuShadowStyle(dark)
    val chipShape = uiShape(10.dp)
    val border = when {
        selected -> BorderStroke(1.5.dp, xmPrimary(dark))
        neu -> null
        uiBorderWidth() > 0.dp -> BorderStroke(uiBorderWidth(), xmBorder(dark))
        else -> null
    }
    Surface(
        shape = chipShape,
        color = when {
            selected -> xmPrimarySoft(dark)
            neu -> xmSurface(dark)
            else -> Color.Transparent
        },
        border = border,
        modifier = if (neu) {
            modifier.then(Modifier.neumorphicRaised(chipShape, neuShadow, intensity = 0.28f))
        } else {
            modifier
        },
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                Icon(
                    rememberVectorPainter(Icons.Filled.Check),
                    null,
                    modifier = Modifier.size(12.dp),
                    tint = xmPrimary(dark),
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) xmPrimary(dark) else xmText(dark),
            )
        }
    }
}

@Composable
private fun AskAnswerLine(
    body: String,
    label: String,
    custom: Boolean,
    otherLabel: String,
    modifier: Modifier = Modifier,
) {
    val dark = isDark()
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    Row(
        modifier
            .fillMaxWidth()
            .clip(uiShape(12.dp))
            .background(xmPrimarySoft(dark))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(xmPrimary(dark)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                rememberVectorPainter(Icons.Filled.Check),
                null,
                modifier = Modifier.size(11.dp),
                tint = xmOnPrimary(dark),
            )
        }
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = xmTextSub(dark),
                )
                if (custom) {
                    Spacer(Modifier.width(5.dp))
                    Surface(
                        shape = CircleShape,
                        color = if (neu) xmSurface(dark) else Color.Transparent,
                        border = if (neu) null else BorderStroke(1.dp, xmPrimary(dark)),
                    ) {
                        Text(
                            otherLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = xmPrimary(dark),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                body,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = xmPrimary(dark),
            )
        }
    }
}

private val THINKING_MAX_HEIGHT = 260.dp

private val THINKING_ROW_MIN_HEIGHT = 28.dp

private const val THINKING_FOLLOW_TOLERANCE_PX = 64f

@Composable
internal fun ThinkingBlock(
    text: String,
    defaultExpanded: Boolean = false,
    streaming: Boolean = false,
    durationMs: Long? = null,
    insideBubble: Boolean = false,
) {
    val dark = isDark()
    val context = LocalContext.current
    var expanded by rememberSaveable(defaultExpanded) { mutableStateOf(defaultExpanded) }
    val scrollState = rememberScrollState()
    var innerFollow by remember { mutableStateOf(true) }
    LaunchedEffect(streaming) {
        if (!streaming) return@LaunchedEffect
        snapshotFlow { scrollState.maxValue }.collect { target ->
            if (!innerFollow) return@collect
            val delta = target - scrollState.value
            if (delta <= 0) return@collect
            if (delta > scrollState.viewportSize) {
                scrollState.scrollTo(target)
            } else {
                scrollState.animateScrollTo(target, tween(durationMillis = 90, easing = LinearEasing))
            }
        }
    }
    val innerConnection = remember(scrollState) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y > 0f || available.y > 0f) {
                    innerFollow = false
                } else if (scrollState.value >= scrollState.maxValue - THINKING_FOLLOW_TOLERANCE_PX) {
                    innerFollow = true
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (scrollState.value >= scrollState.maxValue - THINKING_FOLLOW_TOLERANCE_PX) {
                    innerFollow = true
                }
                return super.onPostFling(consumed, available)
            }
        }
    }
    val elapsed = if (streaming) null else formatThinkingDuration(context, durationMs)
    val uiStyle = LocalUiStyle.current
    val shell = if (insideBubble) {
        AuxShell(Color.Transparent, null, transparent = true)
    } else {
        auxCardShell(fill = AppColors.surfaceSubtle(dark, uiStyle), borderColor = xmBorder(dark))
    }
    val cardShape = if (shell.transparent && shell.border == null) RectangleShape else uiShape(14.dp)
    val innerPadding = if (shell.shellVisible) {
        Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
    } else {
        Modifier
    }
    val showGuide = !shell.transparent
    val guideColor = xmBorder(dark).copy(alpha = 0.6f)
    Surface(
        shape = cardShape,
        color = shell.fill,
        border = shell.border,
        modifier = Modifier
            .fillMaxWidth()
            .then(auxNeuInset(shell, cardShape, dark, 0.34f)),
    ) {
    Column(Modifier.fillMaxWidth().then(innerPadding)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = THINKING_ROW_MIN_HEIGHT)
                .clip(uiShape(8.dp))
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                rememberVectorPainter(SparkleIcon),
                null,
                modifier = Modifier.size(14.dp),
                tint = xmPrimary(dark),
            )
            Spacer(Modifier.width(6.dp))
            val titleText = stringResource(
                if (streaming) R.string.chat_thinking_in_progress else R.string.chat_thinking_title,
            )
            val titleColor = if (streaming) xmPrimary(dark) else xmTextSub(dark)
            if (streaming && AppAnim.mode != UiAnimMode.OFF) {
                val shimmer = rememberInfiniteTransition(label = "thinkingShimmer")
                val sweep = shimmer.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(
                            durationMillis = if (AppAnim.mode == UiAnimMode.REDUCED) 2400 else 1600,
                            easing = LinearEasing,
                        ),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "thinkingShimmerSweep",
                )
                Text(
                    titleText,
                    style = MaterialTheme.typography.labelMedium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.shimmerSweep(sweep, highlight = lerp(titleColor, Color.White, 0.62f)),
                )
            } else {
                Text(
                    titleText,
                    style = MaterialTheme.typography.labelMedium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (streaming) {
                Spacer(Modifier.width(6.dp))
                ThinkingDots(xmPrimary(dark).copy(alpha = 0.7f))
            }
            Spacer(Modifier.weight(1f))
            if (elapsed != null) {
                Text(
                    stringResource(R.string.chat_thinking_elapsed, elapsed),
                    style = MaterialTheme.typography.labelSmall,
                    color = xmMuted(dark),
                    maxLines = 1,
                )
                Spacer(Modifier.width(6.dp))
            }
            val arrowRotation by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = AppAnim.enterSpec(),
                label = "thinkingArrow",
            )
            Icon(
                Icons.Filled.KeyboardArrowDown,
                null,
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer { rotationZ = arrowRotation },
                tint = xmMuted(dark),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(AppAnim.enterSpec()) + fadeIn(AppAnim.enterSpec()),
            exit = shrinkVertically(AppAnim.enterSpec()) + fadeOut(AppAnim.enterSpec()),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .then(
                        if (showGuide) {
                            Modifier
                                .drawBehind {
                                    drawLine(
                                        color = guideColor,
                                        start = Offset(0.5.dp.toPx(), 0f),
                                        end = Offset(0.5.dp.toPx(), size.height),
                                        strokeWidth = 1.dp.toPx(),
                                    )
                                }
                                .padding(start = 12.dp)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Box(
                    Modifier
                        .heightIn(max = THINKING_MAX_HEIGHT)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .nestedScroll(innerConnection),
                ) {
                    StreamingPlainText(
                        text,
                        MaterialTheme.typography.bodySmall,
                        xmTextSub(dark),
                        streaming = streaming,
                    )
                }
            }
        }
    }
    }
}

private fun Modifier.shimmerSweep(progress: State<Float>, highlight: Color): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val band = (size.width * 0.9f).coerceAtLeast(28.dp.toPx())
        val start = -band + progress.value * (size.width + band)
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    highlight.copy(alpha = 0.85f),
                    highlight,
                    highlight.copy(alpha = 0.85f),
                    Color.Transparent,
                ),
                start = Offset(start, 0f),
                end = Offset(start + band, size.height * 0.35f),
            ),
            blendMode = BlendMode.SrcAtop,
        )
    }

private enum class TypewriterPhase { TYPING, FULL, ERASING, EMPTY }

private const val WELCOME_QUOTE = "天生我材必有用，千金散尽还复来"

@Composable
private fun TypewriterQuote(text: String, modifier: Modifier = Modifier) {
    val dark = isDark()
    var count by remember { mutableIntStateOf(0) }
    var phase by remember { mutableStateOf(TypewriterPhase.TYPING) }

    LaunchedEffect(phase, text) {
        when (phase) {
            TypewriterPhase.TYPING -> {
                while (count < text.length) {
                    delay(180)
                    count++
                }
                phase = TypewriterPhase.FULL
            }
            TypewriterPhase.FULL -> {
                delay(5000)
                phase = TypewriterPhase.ERASING
            }
            TypewriterPhase.ERASING -> {
                while (count > 0) {
                    delay(110)
                    count--
                }
                phase = TypewriterPhase.EMPTY
            }
            TypewriterPhase.EMPTY -> {
                delay(3000)
                phase = TypewriterPhase.TYPING
            }
        }
    }

    val caretTransition = rememberInfiniteTransition(label = "caret")
    val caretAlpha by caretTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 800), repeatMode = RepeatMode.Reverse),
        label = "caretAlpha",
    )
    val showCaret = phase == TypewriterPhase.TYPING || phase == TypewriterPhase.ERASING

    Row(
        modifier = modifier.heightIn(min = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text.take(count),
            style = MaterialTheme.typography.bodyMedium,
            color = xmMuted(dark),
        )
        if (showCaret) {
            Text(
                "▍",
                style = MaterialTheme.typography.bodyMedium,
                color = xmPrimary(dark),
                modifier = Modifier.graphicsLayer { alpha = caretAlpha },
            )
        }
    }
}

@Composable
private fun SessionLoadingIndicator() {
    val dark = isDark()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp),
                color = xmPrimary(dark),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.chat_loading_session),
                style = MaterialTheme.typography.labelMedium,
                color = xmMuted(dark),
            )
        }
    }
}

@Composable
private fun EmptyChat(modifier: Modifier, avatarPath: String?) {
    val dark = isDark()
    val avatarShape = uiShape(20.dp)
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SkyMark(dark = dark, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(16.dp))
        AvatarImage(
            path = avatarPath,
            size = 64.dp,
            shape = avatarShape,
        )
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(R.string.chat_welcome_greeting),
            style = MaterialTheme.typography.headlineMedium,
            color = xmText(dark),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        TypewriterQuote(WELCOME_QUOTE)
    }
}


@Composable
private fun DataUrlImage(
    dataUrl: String,
    modifier: Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    maxEdge: Int = 320,
) {
    val bmp by produceState<ImageBitmap?>(initialValue = null, dataUrl, maxEdge) {
        value = withContext(Dispatchers.Default) {
            decodeDataUrlBitmapCached(dataUrl, maxEdge)?.asImageBitmap()
        }
    }
    val b = bmp
    if (b != null) {
        Image(bitmap = b, contentDescription = null, contentScale = contentScale, modifier = modifier)
    } else {
        Box(modifier.background(xmSurfaceSubtle(isDark())))
    }
}

@Composable
private fun InputAttachmentPreview(
    att: Attachment,
    onRemove: (String) -> Unit,
) {
    val dark = isDark()
    var zoomed by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .background(xmSurface(dark), uiShape(12.dp))
            .border(uiBorderWidth(), xmBorder(dark), uiShape(12.dp))
            .padding(start = 6.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (att.kind == "image") {
            DataUrlImage(
                dataUrl = att.dataUrl,
                modifier = Modifier.size(44.dp).clip(uiShape(8.dp)).clickable { zoomed = true },
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                Modifier.size(44.dp).clip(uiShape(10.dp))
                    .background(xmPrimarySoft(dark)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(rememberVectorPainter(AttachFileIcon), null, tint = xmPrimary(dark), modifier = Modifier.size(22.dp))
            }
        }
        Column(
            Modifier.padding(horizontal = 8.dp).widthIn(max = 120.dp),
        ) {
            Text(
                att.name,
                style = MaterialTheme.typography.labelMedium,
                color = xmText(dark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                attachmentDisplaySize(att),
                style = MaterialTheme.typography.labelSmall,
                color = xmMuted(dark),
            )
        }
        IconButton(
            onClick = { onRemove(att.id) },
            modifier = Modifier.size(22.dp),
        ) {
            Icon(
                rememberVectorPainter(Icons.Filled.Close),
                stringResource(R.string.chat_remove_attachment),
                modifier = Modifier.size(14.dp),
                tint = xmMuted(dark),
            )
        }
    }
    if (zoomed) {
        ImageViewerDialog(
            name = att.name,
            dataUrl = att.dataUrl,
            filePath = att.localPath,
            mime = att.mime.ifBlank { "image/png" },
            onDismiss = { zoomed = false },
        )
    }
}

@Composable
private fun AttachmentsInBubble(
    attachments: List<Attachment>,
    fg: Color,
    modifier: Modifier = Modifier,
    fullWidth: Boolean = false,
) {
    val context = LocalContext.current
    val images = attachments.filter { it.kind == "image" }
    val videos = attachments.filter { it.kind == "video" }
    val audios = attachments.filter { it.kind == "audio" }
    val files = attachments.filter { it.kind == "file" }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (images.isNotEmpty()) {
            when {
                fullWidth && images.size == 1 -> {
                    BubbleAttachmentImage(
                        img = images.single(),
                        fg = fg,
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.FillWidth,
                    )
                }
                fullWidth -> {
                    images.take(4).chunked(2).forEach { rowImages ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            rowImages.forEach { img ->
                                BubbleAttachmentImage(
                                    img = img,
                                    fg = fg,
                                    modifier = Modifier.weight(1f).aspectRatio(1f),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                            if (rowImages.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        images.take(4).forEach { img ->
                            BubbleAttachmentImage(
                                img = img,
                                fg = fg,
                                modifier = Modifier.size(80.dp),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                }
            }
        }
        if (videos.isNotEmpty()) {
            videos.forEach { v ->
                Row(
                    Modifier
                        .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier.widthIn(max = 220.dp))
                        .background(fg.copy(alpha = 0.15f), uiShape(8.dp))
                        .border(uiBorderWidth(), fg.copy(alpha = 0.2f), uiShape(8.dp))
                        .clickable {
                            v.localPath?.takeIf { it.isNotBlank() }?.let {
                                openLocalMedia(context, it, v.mime.ifBlank { "video/mp4" })
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        rememberVectorPainter(Icons.Filled.PlayArrow),
                        contentDescription = stringResource(R.string.create_open_video),
                        modifier = Modifier.size(18.dp),
                        tint = fg,
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            v.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            attachmentDisplaySize(v),
                            style = MaterialTheme.typography.labelSmall,
                            color = fg.copy(alpha = 0.8f),
                        )
                    }
                }
            }
        }
        if (audios.isNotEmpty()) {
            audios.forEach { a ->
                val path = a.localPath?.takeIf { it.isNotBlank() }
                if (path != null) {
                    AudioMessageCard(
                        path = path,
                        name = a.name,
                        mime = a.mime.ifBlank { MediaFiles.mimeOf(path) },
                        fg = fg,
                        modifier = if (fullWidth) Modifier.fillMaxWidth() else Modifier.widthIn(max = 260.dp),
                    )
                } else {
                    Row(
                        Modifier
                            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier.widthIn(max = 220.dp))
                            .background(fg.copy(alpha = 0.15f), uiShape(8.dp))
                            .border(uiBorderWidth(), fg.copy(alpha = 0.2f), uiShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            rememberVectorPainter(Icons.Filled.PlayArrow),
                            contentDescription = stringResource(R.string.create_open_audio),
                            modifier = Modifier.size(18.dp),
                            tint = fg,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            a.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        if (files.isNotEmpty()) {
            files.forEach { f ->
                Row(
                    Modifier.background(
                        fg.copy(alpha = 0.15f),
                        uiShape(8.dp),
                    ).border(uiBorderWidth(), fg.copy(alpha = 0.2f), uiShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp).widthIn(max = 200.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        rememberVectorPainter(AttachFileIcon),
                        null,
                        modifier = Modifier.size(16.dp),
                        tint = fg,
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            f.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            attachmentDisplaySize(f),
                            style = MaterialTheme.typography.labelSmall,
                            color = fg.copy(alpha = 0.8f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleAttachmentImage(
    img: Attachment,
    fg: Color,
    modifier: Modifier,
    contentScale: ContentScale,
) {
    var zoomed by remember(img.id) { mutableStateOf(false) }
    val localPath = img.localPath
    val hasDataUrl = img.dataUrl.isNotBlank()
    if (!hasDataUrl && localPath.isNullOrBlank()) return
    val shape = uiShape(8.dp)
    val imageModifier = modifier
        .clip(shape)
        .border(uiBorderWidth(), fg.copy(alpha = 0.4f), shape)
        .clickable { zoomed = true }
    if (hasDataUrl) {
        DataUrlImage(
            dataUrl = img.dataUrl,
            modifier = imageModifier,
            contentScale = contentScale,
        )
    } else if (isGifPath(localPath, img.mime)) {
        GifImage(
            path = localPath.orEmpty(),
            contentDescription = img.name,
            modifier = imageModifier,
            contentScale = contentScale,
        )
    } else {
        AsyncImage(
            model = File(localPath.orEmpty()),
            contentDescription = img.name,
            contentScale = contentScale,
            modifier = imageModifier,
        )
    }
    if (zoomed) {
        val sessionImages = LocalSessionImages.current
        val idx = sessionImages.indexOfFirst { v ->
            (hasDataUrl && v.dataUrl == img.dataUrl) ||
                (localPath != null && v.filePath == localPath)
        }
        ImageViewerDialog(
            name = img.name,
            dataUrl = img.dataUrl,
            filePath = localPath,
            mime = img.mime.ifBlank { "image/png" },
            onDismiss = { zoomed = false },
            images = if (idx >= 0) sessionImages else emptyList(),
            initialIndex = idx.coerceAtLeast(0),
        )
    }
}

private data class AskChoice(
    val selected: Set<Int> = emptySet(),
    val custom: String = "",
    val skipped: Boolean = false,
) {
    val answered: Boolean get() = selected.isNotEmpty() || custom.isNotBlank()
}

private const val ASK_PANEL_RESERVED_DP = 156f

private const val ASK_ANSWER_SEPARATOR = "、"

@Composable
internal fun AskUserPanel(
    request: AskRequest?,
    onAnswer: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = isDark()
    AnimatedVisibility(
        visible = request != null,
        enter = CardEnter + expandVertically(animationSpec = AppAnim.enterSpec()),
        exit = fadeOut(AppAnim.enterSpec()) + shrinkVertically(animationSpec = AppAnim.enterSpec()),
        modifier = modifier,
    ) {
        if (request == null) return@AnimatedVisibility
        val questions = request.questions
        if (questions.isEmpty()) return@AnimatedVisibility
        val n = questions.size

        var index by remember(request) { mutableIntStateOf(0) }
        var states by remember(request) { mutableStateOf(List(questions.size) { AskChoice() }) }
        val q = questions[index]
        val choice = states[index]
        val multi = q.multi

        val otherPrefix = stringResource(R.string.chat_ask_custom_answer_prefix)
        val otherLabel = stringResource(R.string.ask_other_option)
        val otherInlineHint = stringResource(R.string.chat_ask_other_inline)
        val unansweredText = stringResource(R.string.chat_ask_skipped_answer)
        val allUnansweredText = stringResource(R.string.chat_ask_all_skipped)
        val focusRequester = remember(index) { FocusRequester() }

        fun optionsOf(question: AskQuestion): List<String> =
            if (question.options.any { it.contains(otherLabel) }) question.options
            else question.options + otherLabel

        fun answerOf(st: AskChoice, opts: List<String>): String {
            val otherIndex = opts.indexOfLast { it.contains(otherLabel) }
            val parts = opts.mapIndexedNotNull { i, opt ->
                if (i !in st.selected) {
                    null
                } else if (i == otherIndex) {
                    st.custom.takeIf { it.isNotBlank() }?.let { otherPrefix + it.trim() }
                } else {
                    opt
                }
            }
            return parts.joinToString(ASK_ANSWER_SEPARATOR)
        }

        val opts = optionsOf(q)
        val otherIndex = opts.indexOfLast { it.contains(otherLabel) }
        val answeredCount = states.count { it.answered }
        val canSubmit = states.any { it.answered || it.skipped }

        fun pickOption(i: Int) {
            val cur = states
            states = cur.mapIndexed { idx, st ->
                when {
                    idx != index -> st
                    multi -> st.copy(
                        selected = if (i in st.selected) st.selected - i else st.selected + i,
                        skipped = false,
                    )
                    else -> st.copy(selected = setOf(i), skipped = false)
                }
            }
        }

        fun typeCustom(text: String) {
            val cur = states
            states = cur.mapIndexed { idx, st ->
                if (idx != index) {
                    st
                } else {
                    val sel = if (multi) st.selected + otherIndex else setOf(otherIndex)
                    st.copy(custom = text, selected = sel, skipped = false)
                }
            }
        }

        fun skipCurrent() {
            val cur = states
            val updated = cur.mapIndexed { idx, st ->
                if (idx == index) st.copy(selected = emptySet(), custom = "", skipped = true) else st
            }
            states = updated
            val next = (index + 1 until n).firstOrNull { !updated[it].answered && !updated[it].skipped }
                ?: (0 until index).firstOrNull { !updated[it].answered && !updated[it].skipped }
            if (next != null) index = next
        }

        fun submit() {
            val answers = (0 until n).map { i ->
                answerOf(states[i], optionsOf(questions[i]))
            }
            val text = if (n == 1) {
                answers.first().ifBlank { allUnansweredText }
            } else {
                answers.mapIndexed { i, a -> "Q${i + 1}：" + a.ifBlank { unansweredText } }.joinToString("\n")
            }
            if (text.isNotBlank()) onAnswer(text)
        }

        val density = LocalDensity.current
        val imeDp = with(density) { WindowInsets.ime.getBottom(density).toDp().value }
        val contentMaxHeight = (LocalConfiguration.current.screenHeightDp - imeDp - ASK_PANEL_RESERVED_DP)
            .coerceIn(120f, 300f).dp

        val glass = rememberOverlayGlassMaterial(dark, uiShape(18.dp))
        val askNeu = LocalUiStyle.current == UiStyle.NEUMORPHIC
        val askNeuShadow = rememberNeuShadowStyle(dark)
        Surface(
            color = glass.fill,
            shape = uiShape(18.dp),
            border = if (askNeu) null else BorderStroke(uiBorderWidth(), xmBorder(dark)),
            shadowElevation = if (askNeu) 0.dp else 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 6.dp)
                .then(glass.modifier),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(uiShape(8.dp))
                            .background(xmPrimarySoft(dark)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            rememberVectorPainter(SparkleIcon),
                            null,
                            modifier = Modifier.size(14.dp),
                            tint = xmPrimary(dark),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.chat_ask_needs_confirm),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = xmPrimary(dark),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (n > 1) {
                        Text(
                            stringResource(R.string.chat_ask_progress, index + 1, n),
                            style = MaterialTheme.typography.labelSmall,
                            color = xmTextSub(dark),
                            maxLines = 1,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(xmSurfaceSubtle(dark))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                if (n > 1) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        states.forEachIndexed { i, st ->
                            val barColor by animateColorAsState(
                                targetValue = when {
                                    st.answered -> xmPrimary(dark)
                                    st.skipped -> xmPrimary(dark).copy(alpha = 0.22f)
                                    i == index -> xmPrimary(dark).copy(alpha = 0.45f)
                                    else -> xmBorder(dark)
                                },
                                animationSpec = AppAnim.colorSpec(),
                                label = "askPanelStep$i",
                            )
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(16.dp)
                                    .clip(CircleShape)
                                    .clickable { index = i }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(barColor),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                val scrollState = rememberScrollState()
                LaunchedEffect(index) { scrollState.scrollTo(0) }
                Column(
                    Modifier
                        .heightIn(max = contentMaxHeight)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        if (n > 1) {
                            Box(
                                Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(xmPrimarySoft(dark)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${index + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = xmPrimary(dark),
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            q.question,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = xmText(dark),
                            modifier = Modifier.weight(1f),
                        )
                        if (multi) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.chat_ask_multi_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = xmPrimary(dark),
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(xmPrimarySoft(dark))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    opts.forEachIndexed { i, option ->
                        val isSelected = i in choice.selected
                        val isOther = i == otherIndex
                        val optionShape = uiShape(12.dp)
                        val optionBorder = when {
                            isSelected -> BorderStroke(1.5.dp, xmPrimary(dark))
                            askNeu -> null
                            uiBorderWidth() > 0.dp -> BorderStroke(uiBorderWidth(), xmBorder(dark))
                            else -> null
                        }
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .then(
                                    if (askNeu && !isSelected) {
                                        Modifier.neumorphicInset(optionShape, askNeuShadow, intensity = 0.32f)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clip(optionShape)
                                .background(
                                    when {
                                        isSelected -> xmPrimarySoft(dark)
                                        askNeu -> xmSurfaceSubtle(dark)
                                        else -> Color.Transparent
                                    },
                                )
                                .then(
                                    if (optionBorder != null) Modifier.border(optionBorder, optionShape) else Modifier,
                                )
                                .clickable {
                                    if (isOther && !multi) focusRequester.requestFocus() else pickOption(i)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val markShape = if (multi) uiShape(4.dp) else CircleShape
                                Box(
                                    Modifier
                                        .size(18.dp)
                                        .clip(markShape)
                                        .background(
                                            when {
                                                isSelected -> xmPrimary(dark)
                                                askNeu -> xmSurface(dark)
                                                else -> Color.Transparent
                                            },
                                        )
                                        .border(
                                            1.5.dp,
                                            when {
                                                isSelected -> xmPrimary(dark)
                                                askNeu -> xmBorder(dark)
                                                else -> xmTextSub(dark).copy(alpha = 0.7f)
                                            },
                                            markShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            rememberVectorPainter(Icons.Filled.Check),
                                            null,
                                            modifier = Modifier.size(11.dp),
                                            tint = xmOnPrimary(dark),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    option,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                    color = if (isSelected) xmPrimary(dark) else xmText(dark),
                                    modifier = Modifier.weight(1f),
                                )
                                if (isSelected && !isOther) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        rememberVectorPainter(Icons.Filled.Check),
                                        null,
                                        modifier = Modifier.size(14.dp),
                                        tint = xmPrimary(dark),
                                    )
                                }
                            }
                            if (isOther) {
                                val fieldShape = uiShape(10.dp)
                                BasicTextField(
                                    value = choice.custom,
                                    onValueChange = { typeCustom(it) },
                                    maxLines = 4,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = xmText(dark)),
                                    cursorBrush = SolidColor(xmPrimary(dark)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester)
                                        .clip(fieldShape)
                                        .background(if (askNeu) xmSurfaceSunken(dark) else xmSurfaceSubtle(dark))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    decorationBox = { inner ->
                                        Box {
                                            if (choice.custom.isEmpty()) {
                                                Text(
                                                    otherInlineHint,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = xmMuted(dark),
                                                )
                                            }
                                            inner()
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (n > 1) {
                        Text(
                            stringResource(R.string.chat_ask_answered_count, answeredCount, n),
                            style = MaterialTheme.typography.labelSmall,
                            color = xmTextSub(dark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    val ghostBg = if (askNeu) xmSurfaceSubtle(dark) else Color.Transparent
                    Surface(
                        onClick = { skipCurrent() },
                        shape = CircleShape,
                        color = ghostBg,
                    ) {
                        Text(
                            stringResource(R.string.chat_ask_skip),
                            style = MaterialTheme.typography.labelMedium,
                            color = xmTextSub(dark),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    if (n > 1 && index > 0) {
                        Surface(
                            onClick = { index = index - 1 },
                            shape = CircleShape,
                            color = ghostBg,
                        ) {
                            Text(
                                stringResource(R.string.chat_ask_prev),
                                style = MaterialTheme.typography.labelMedium,
                                color = xmTextSub(dark),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    if (n > 1 && index < n - 1) {
                        Surface(
                            onClick = { index = index + 1 },
                            shape = CircleShape,
                            color = xmPrimarySoft(dark),
                        ) {
                            Text(
                                stringResource(R.string.chat_ask_next),
                                style = MaterialTheme.typography.labelLarge,
                                color = xmPrimary(dark),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    } else {
                        val confirmBg = if (canSubmit) xmPrimary(dark) else xmSurfaceSubtle(dark)
                        val confirmFg = if (canSubmit) xmOnPrimary(dark) else xmMuted(dark)
                        Surface(
                            onClick = { submit() },
                            enabled = canSubmit,
                            shape = CircleShape,
                            color = confirmBg,
                        ) {
                            Row(
                                Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    rememberVectorPainter(Icons.Filled.Check),
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = confirmFg,
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    stringResource(R.string.chat_ask_confirm),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = confirmFg,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val QUEUE_VISIBLE_ROWS = 3

private const val QUEUE_ROW_HEIGHT_DP = 34

private const val QUEUE_ROW_SPACING_DP = 4

@Composable
private fun QueuedMessagesBar(
    queued: List<QueuedChatMessage>,
    isStreaming: Boolean,
    onEdit: (QueuedChatMessage) -> Unit,
    onInterject: (QueuedChatMessage) -> Unit,
    onDelete: (QueuedChatMessage) -> Unit,
    onSendNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = isDark()
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    val listMaxHeight = (
        QUEUE_VISIBLE_ROWS * QUEUE_ROW_HEIGHT_DP +
            (QUEUE_VISIBLE_ROWS - 1) * QUEUE_ROW_SPACING_DP
        ).dp
    Surface(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .animateContentSize(),
        shape = uiShape(14.dp),
        color = xmSurface(dark),
        border = if (neu) null else BorderStroke(maxOf(uiBorderWidth(), 1.dp), xmBorder(dark)),
        shadowElevation = 0.dp,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.chat_queue_title, queued.size),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = xmPrimary(dark),
                )
                Spacer(Modifier.weight(1f))
                if (!isStreaming) {
                    IconButton(onClick = onSendNow, modifier = Modifier.size(26.dp)) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            stringResource(R.string.chat_queue_send),
                            modifier = Modifier.size(17.dp),
                            tint = xmPrimary(dark),
                        )
                    }
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = listMaxHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(QUEUE_ROW_SPACING_DP.dp),
            ) {
                queued.forEach { item ->
                    QueuedMessageRow(
                        item = item,
                        dark = dark,
                        onEdit = { onEdit(item) },
                        onInterject = { onInterject(item) },
                        onDelete = { onDelete(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QueuedMessageRow(
    item: QueuedChatMessage,
    dark: Boolean,
    onEdit: () -> Unit,
    onInterject: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(QUEUE_ROW_HEIGHT_DP.dp)
            .clip(uiShape(10.dp))
            .background(xmPrimarySoft(dark))
            .padding(start = 10.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            item.text.ifBlank { stringResource(R.string.chat_queue_attachment) },
            style = MaterialTheme.typography.labelMedium,
            color = xmText(dark),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        QueuedAction(
            Icons.Filled.Edit,
            stringResource(R.string.chat_queue_edit),
            xmPrimary(dark),
            onEdit,
        )
        QueuedAction(
            BoltIcon,
            stringResource(R.string.chat_queue_interject),
            xmPrimary(dark),
            onInterject,
        )
        QueuedAction(
            Icons.Filled.Delete,
            stringResource(R.string.chat_queue_delete),
            xmDanger(dark),
            onDelete,
        )
    }
}

@Composable
private fun QueuedAction(icon: ImageVector, desc: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = desc,
            modifier = Modifier.size(14.dp),
            tint = tint,
        )
    }
}

@Composable
private fun InputSkillTag(skill: InstalledSkill, onRemove: () -> Unit) {
    val dark = isDark()
    Row(
        Modifier
            .clip(uiShape(9.dp))
            .background(xmPrimarySoft(dark))
            .padding(start = 8.dp, end = 3.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            rememberVectorPainter(SkillStoreIcon),
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = xmPrimary(dark),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            skill.displayName,
            style = MaterialTheme.typography.labelMedium,
            color = xmPrimary(dark),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 150.dp),
        )
        Spacer(Modifier.width(1.dp))
        Box(
            Modifier
                .size(18.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.chat_skill_tag_remove, skill.displayName),
                modifier = Modifier.size(12.dp),
                tint = xmPrimary(dark),
            )
        }
    }
}

@Composable
private fun ApiNotConfiguredBanner(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dark = isDark()
    Row(
        modifier
            .clip(uiShape(12.dp))
            .background(xmPrimarySoft(dark))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            rememberVectorPainter(Icons.Filled.Warning),
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = xmPrimary(dark),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.chat_api_missing_banner),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = xmPrimary(dark),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.chat_api_missing_banner_action),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = xmPrimary(dark),
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            rememberVectorPainter(Icons.Filled.KeyboardArrowRight),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = xmPrimary(dark),
        )
    }
}

@Composable
private fun InputBar(
    value: String,
    onValueChange: (String) -> Unit,
    attachments: List<Attachment>,
    onAttachmentsChange: (List<Attachment>) -> Unit,
    isStreaming: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    modelLabel: String = "",
    modelMissing: Boolean = false,
    mediaCategory: String = ModelCategory.CHAT,
    skillTags: List<InstalledSkill> = emptyList(),
    onRemoveSkill: (String) -> Unit = {},
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = isDark()
    val context = androidx.compose.ui.platform.LocalContext.current
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    val neuShadow = rememberNeuShadowStyle(dark)
    val inputInteraction = remember { MutableInteractionSource() }
    val focused by inputInteraction.collectIsFocusedAsState()
    val inputShape = uiShape(20.dp)
    val inputFill = AppColors.inputBar(dark, LocalUiStyle.current)
    val borderColor by animateColorAsState(
        targetValue = if (focused) {
            xmPrimary(dark)
        } else {
            if (neu) {
                AppColors.hairline(dark, UiStyle.NEUMORPHIC)
            } else {
                AppColors.hairlineStrong(dark, UiStyle.FLAT)
            }
        },
        animationSpec = AppAnim.colorSpec(),
        label = "inputBorder",
    )
    val inputBorderWidth = if (focused) 1.5.dp else maxOf(uiBorderWidth(), 1.dp)
    val sendInteraction = remember { MutableInteractionSource() }
    val sendPressed by sendInteraction.collectIsPressedAsState()
    val sendFocused by sendInteraction.collectIsFocusedAsState()
    val menuInteraction = remember { MutableInteractionSource() }
    val menuPressed by menuInteraction.collectIsPressedAsState()
    var showVoice by remember { mutableStateOf(false) }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            showVoice = true
        } else {
            android.widget.Toast.makeText(
                context,
                context.getString(R.string.voice_permission_denied),
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }
    fun openVoiceInput() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) showVoice = true else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
    val sendScale by animateFloatAsState(if (sendPressed) 0.88f else 1f, label = "sendScale")
    val plusRotation by animateFloatAsState(
        targetValue = if (menuOpen) 45f else 0f,
        animationSpec = AppAnim.stateSpec(),
        label = "inputPlusRotation",
    )
    val hasContent = value.isNotBlank() || attachments.isNotEmpty()
    val showSend = !isStreaming || hasContent
    val enabled = if (showSend) hasContent else true
    val btnBg = when {
        !showSend -> xmDangerBg(dark)
        enabled -> xmPrimary(dark)
        else -> xmSurfaceSunken(dark)
    }
    val sendBg by animateColorAsState(
        targetValue = btnBg,
        animationSpec = AppAnim.colorSpec(),
        label = "sendButtonBg",
    )

    Column(
        modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = menuOpen,
            ) { onMenuOpenChange(false) }
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 2.dp),
    ) {
        if (modelLabel.isNotBlank()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(if (modelMissing) xmPrimarySoft(dark) else xmSurfaceSubtle(dark))
                        .padding(start = 7.dp, end = 9.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        rememberVectorPainter(ModelChipIcon),
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = xmPrimary(dark),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        modelLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (modelMissing) xmPrimary(dark) else xmTextSub(dark),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 220.dp),
                    )
                }
            }
        }
        Surface(
            color = inputFill,
            shape = inputShape,
            border = if (neu && !focused) null else BorderStroke(inputBorderWidth, borderColor),
            shadowElevation = if (neu || dark) 0.dp else 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (neu) {
                        Modifier.neumorphicInset(inputShape, neuShadow, intensity = 0.65f)
                    } else {
                        Modifier
                    },
                ),
        ) {
            Column {
                AnimatedVisibility(
                    visible = skillTags.isNotEmpty(),
                    enter = CardEnter,
                    exit = fadeOut(AppAnim.enterSpec()),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 2.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        skillTags.forEach { skill ->
                            InputSkillTag(skill, onRemove = { onRemoveSkill(skill.id) })
                        }
                    }
                }
                AnimatedVisibility(
                    visible = attachments.isNotEmpty(),
                    enter = CardEnter,
                    exit = fadeOut(AppAnim.enterSpec()),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 2.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        attachments.forEach { att ->
                            InputAttachmentPreview(att, onRemove = { id ->
                                onAttachmentsChange(attachments.filter { it.id != id })
                            })
                        }
                    }
                }
                Row(
                    Modifier.padding(start = 6.dp, end = 6.dp, top = 0.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                if (menuOpen || menuPressed) xmPrimarySoft(dark) else Color.Transparent,
                            )
                            .clickable(
                                interactionSource = menuInteraction,
                                indication = null,
                            ) { onMenuOpenChange(!menuOpen) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            rememberVectorPainter(Icons.Filled.Add),
                            contentDescription = stringResource(
                                if (menuOpen) R.string.chat_input_menu_close else R.string.chat_input_menu_open,
                            ),
                            tint = xmPrimary(dark),
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = plusRotation },
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicTextField(
                            value = value,
                            onValueChange = onValueChange,
                            interactionSource = inputInteraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 132.dp)
                                .verticalScroll(rememberScrollState()),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = xmText(dark),
                                lineHeight = 22.sp,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                            cursorBrush = SolidColor(xmPrimary(dark)),
                            decorationBox = { inner ->
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (value.isEmpty()) {
                                        Text(
                                            stringResource(
                                                when {
                                                    mediaCategory == ModelCategory.IMAGE -> R.string.chat_media_image_hint
                                                    mediaCategory == ModelCategory.VIDEO -> R.string.chat_media_video_hint
                                                    mediaCategory == ModelCategory.TTS -> R.string.chat_media_tts_hint
                                                    else -> R.string.chat_input_hint
                                                },
                                            ),
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                lineHeight = 22.sp,
                                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                            ),
                                            color = xmMuted(dark),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    inner()
                                }
                            },
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    if (value.isNotEmpty()) {
                        Spacer(Modifier.width(2.dp))
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(xmSurfaceSubtle(dark))
                                .clickable { onValueChange("") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.chat_input_clear),
                                tint = xmMuted(dark),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable { openVoiceInput() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            MicIcon,
                            contentDescription = stringResource(R.string.voice_mic),
                            tint = xmTextSub(dark),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .graphicsLayer {
                                scaleX = sendScale
                                scaleY = sendScale
                            }
                            .then(
                                if (neu && enabled && sendFocused) {
                                    Modifier.border(
                                        2.dp,
                                        AppColors.onPrimary(dark, UiStyle.NEUMORPHIC),
                                        CircleShape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clip(CircleShape)
                            .background(sendBg)
                            .drawBehind {
                                if (!neu || !enabled) return@drawBehind
                                drawRect(
                                    Brush.radialGradient(
                                        colors = listOf(Color.White.copy(alpha = 0.12f), Color.Transparent),
                                        center = Offset(size.width * 0.22f, size.height * -0.15f),
                                        radius = size.maxDimension * 1.1f,
                                    ),
                                )
                            }
                            .combinedClickable(
                                interactionSource = sendInteraction,
                                indication = null,
                                enabled = enabled,
                                onLongClick = { if (isStreaming) onStop() },
                                onClick = { if (showSend) onSend() else onStop() },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            rememberVectorPainter(if (showSend) Icons.Filled.Send else Icons.Filled.Close),
                            contentDescription = stringResource(
                                if (showSend) R.string.chat_send else R.string.chat_stop_generating,
                            ),
                            tint = if (showSend) {
                                if (enabled) xmOnPrimary(dark) else xmMuted(dark)
                            } else {
                                xmDanger(dark)
                            },
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        if (showVoice) {
            VoiceInputDialog(
                onClose = { showVoice = false },
                onResult = { text ->
                    if (text.isNotBlank()) {
                        onValueChange(if (value.isBlank()) text else "$value $text")
                    }
                    showVoice = false
                },
            )
        }
    }
}


private fun approvalLabelRes(mode: String): Int = when (ApprovalMode.normalize(mode)) {
    ApprovalMode.AUTO -> R.string.chat_approval_auto
    ApprovalMode.FULL -> R.string.chat_approval_full
    else -> R.string.chat_approval_manual
}

private fun approvalDescRes(mode: String): Int = when (ApprovalMode.normalize(mode)) {
    ApprovalMode.AUTO -> R.string.chat_approval_auto_desc
    ApprovalMode.FULL -> R.string.chat_approval_full_desc
    else -> R.string.chat_approval_manual_desc
}

private fun workspaceDirName(path: String?): String? = path
    ?.trim()
    ?.replace('\\', '/')
    ?.trimEnd('/')
    ?.substringAfterLast('/')
    ?.takeIf { it.isNotBlank() }

private fun elideMiddle(text: String, maxChars: Int): String {
    if (text.length <= maxChars) return text
    val head = (maxChars - 1) / 2
    val tail = maxChars - 1 - head
    return text.take(head) + "…" + text.takeLast(tail)
}

private fun workspaceDisplayLabel(path: String?): String? {
    val normalized = path
        ?.trim()
        ?.replace('\\', '/')
        ?.trimEnd('/')
        ?.takeIf { it.isNotEmpty() } ?: return null
    val root = AgentWorkspace.root().absolutePath.replace('\\', '/').trimEnd('/')
    val relative = when {
        normalized == root -> ""
        normalized.startsWith("$root/") -> normalized.removePrefix("$root/")
        else -> normalized.substringAfterLast('/')
    }
    val label = if (relative.isEmpty()) AgentWorkspace.ROOT_LABEL else "${AgentWorkspace.ROOT_LABEL}/$relative"
    return elideMiddle(label, 32)
}

@Composable
private fun currentModelLabel(
    customModels: List<RemoteModelEntry>,
    selectedModelId: String,
): String {
    val entry = customModels.findByModelKey(selectedModelId)
    return when {
        entry != null -> entry.name
        selectedModelId.isNotBlank() -> stringResource(R.string.chat_model_media_only)
        customModels.isEmpty() -> stringResource(R.string.chat_model_not_configured)
        else -> stringResource(R.string.chat_model_none)
    }
}

@Composable
private fun StatusInfoLine(label: String, value: String, dark: Boolean) {
    Column(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = xmMuted(dark),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            value,
            style = MaterialTheme.typography.labelMedium,
            color = xmText(dark),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ChatStatusBar(
    mode: String,
    onModeChange: (String) -> Unit,
    approvalMode: String,
    workspacePath: String?,
    workspaceEditable: Boolean,
    onPickWorkspace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = isDark()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val approval = ApprovalMode.normalize(approvalMode)
    val style = LocalUiStyle.current
    val neu = style == UiStyle.NEUMORPHIC
    val neuShadow = rememberNeuShadowStyle(dark)
    fun Modifier.statusPill(bg: Color): Modifier = this
        .then(
            if (neu) Modifier.neumorphicRaised(CircleShape, neuShadow, intensity = 0.32f) else Modifier,
        )
        .clip(CircleShape)
        .background(bg)
    val approvalIcon = when (approval) {
        ApprovalMode.AUTO -> Icons.Filled.Check
        ApprovalMode.FULL -> Icons.Filled.Warning
        else -> Icons.Filled.Lock
    }
    val approvalColor = when (approval) {
        ApprovalMode.AUTO -> xmPrimary(dark)
        ApprovalMode.FULL -> xmDanger(dark)
        else -> xmTextSub(dark)
    }
    val approvalTint by animateColorAsState(
        targetValue = approvalColor,
        animationSpec = AppAnim.colorSpec(),
        label = "statusApprovalTint",
    )
    val approvalLabel = stringResource(approvalLabelRes(approval))
    val workspaceMissing = workspacePath.isNullOrBlank()
    val workspaceLabel = if (workspaceMissing) {
        stringResource(R.string.chat_workspace_none)
    } else {
        workspaceDirName(workspacePath) ?: stringResource(R.string.chat_workspace_none)
    }
    val workspaceColor = xmTextSub(dark)
    val approvalBg = when (approval) {
        ApprovalMode.AUTO -> xmPrimarySoft(dark)
        ApprovalMode.FULL -> xmDangerBg(dark)
        else -> if (neu) xmSurface(dark) else xmSurfaceSubtle(dark)
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(38.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        var modeMenu by remember { mutableStateOf(false) }
        Box {
            Row(
                Modifier
                    .height(26.dp)
                    .statusPill(xmPrimarySoft(dark))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = LocalIndication.current,
                    ) { modeMenu = true }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    rememberVectorPainter(
                        if (mode == SessionEntity.MODE_CHAT) ChatBubbleIcon else AgentRobotIcon,
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = xmPrimary(dark),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (mode == SessionEntity.MODE_CHAT) {
                        stringResource(R.string.chat_mode_chat)
                    } else {
                        stringResource(R.string.chat_mode_agent)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = xmPrimary(dark),
                    maxLines = 1,
                )
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = xmPrimary(dark),
                )
            }
            ControlDropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                listOf(
                    SessionEntity.MODE_CHAT to stringResource(R.string.chat_mode_chat),
                    SessionEntity.MODE_AGENT to stringResource(R.string.chat_mode_agent),
                ).forEach { (value, label) ->
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    rememberVectorPainter(
                                        if (value == SessionEntity.MODE_CHAT) ChatBubbleIcon else AgentRobotIcon,
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = if (mode == value) xmPrimary(dark) else xmMuted(dark),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (mode == value) xmPrimary(dark) else xmText(dark),
                                )
                            }
                        },
                        trailingIcon = {
                            if (mode == value) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = xmPrimary(dark),
                                )
                            }
                        },
                        onClick = {
                            modeMenu = false
                            if (mode != value) onModeChange(value)
                        },
                    )
                }
            }
        }
        var approvalMenu by remember { mutableStateOf(false) }
        var confirmFull by remember { mutableStateOf(false) }
        fun applyApproval(value: String) {
            scope.launch { runCatching { SettingsStore.setApprovalMode(context, value) } }
            android.widget.Toast.makeText(
                context,
                context.getString(
                    R.string.chat_approval_switched,
                    context.getString(approvalLabelRes(value)),
                ),
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
        Box {
            Row(
                Modifier
                    .height(26.dp)
                    .statusPill(approvalBg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = LocalIndication.current,
                    ) { approvalMenu = true }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    approvalIcon,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = approvalTint,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    approvalLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = approvalTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = approvalTint,
                )
            }
            ControlDropdownMenu(expanded = approvalMenu, onDismissRequest = { approvalMenu = false }) {
                listOf(
                    ApprovalMode.MANUAL to R.string.chat_approval_manual,
                    ApprovalMode.AUTO to R.string.chat_approval_auto,
                    ApprovalMode.FULL to R.string.chat_approval_full,
                ).forEach { (value, labelRes) ->
                    val optionColor = when (value) {
                        ApprovalMode.AUTO -> xmPrimary(dark)
                        ApprovalMode.FULL -> xmDanger(dark)
                        else -> xmMuted(dark)
                    }
                    val optionIcon = when (value) {
                        ApprovalMode.AUTO -> Icons.Filled.Check
                        ApprovalMode.FULL -> Icons.Filled.Warning
                        else -> Icons.Filled.Lock
                    }
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                optionIcon,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = optionColor,
                            )
                        },
                        text = {
                            Column {
                                Text(
                                    stringResource(labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (approval == value) optionColor else xmText(dark),
                                )
                                Text(
                                    stringResource(approvalDescRes(value)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = xmMuted(dark),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        trailingIcon = {
                            if (approval == value) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = xmPrimary(dark),
                                )
                            }
                        },
                        onClick = {
                            approvalMenu = false
                            when {
                                approval == value -> Unit
                                value == ApprovalMode.FULL -> confirmFull = true
                                else -> applyApproval(value)
                            }
                        },
                    )
                }
            }
        }
        val lockedHint = stringResource(R.string.chat_workspace_locked)
        val pickLabel = stringResource(R.string.chat_workspace_pick)
        Row(
            Modifier
                .weight(1f)
                .height(26.dp)
                .statusPill(
                    when {
                        workspaceMissing && workspaceEditable -> xmPrimarySoft(dark)
                        neu -> xmSurface(dark)
                        else -> xmSurfaceSubtle(dark)
                    },
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = LocalIndication.current,
                ) {
                    if (workspaceEditable) {
                        onPickWorkspace()
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            lockedHint,
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!workspaceEditable) {
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(11.dp),
                    tint = xmTextSub(dark),
                )
                Spacer(Modifier.width(4.dp))
            }
            Icon(
                WorkspaceFolderIcon,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = if (workspaceMissing && workspaceEditable) xmPrimary(dark) else xmTextSub(dark),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                if (workspaceMissing) pickLabel else workspaceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    workspaceMissing && workspaceEditable -> xmPrimary(dark)
                    else -> workspaceColor
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        if (confirmFull) {
            AlertDialog(
                onDismissRequest = { confirmFull = false },
                containerColor = xmSurface(dark),
                title = {
                    Text(
                        stringResource(R.string.chat_approval_full_confirm_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = xmText(dark),
                    )
                },
                text = {
                    Text(
                        stringResource(R.string.chat_approval_full_confirm_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = xmTextSub(dark),
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmFull = false
                        applyApproval(ApprovalMode.FULL)
                    }) {
                        Text(
                            stringResource(R.string.chat_approval_full_confirm_action),
                            color = xmDanger(dark),
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmFull = false }) {
                        Text(stringResource(R.string.chat_cancel), color = xmMuted(dark))
                    }
                },
            )
        }
    }
}

@Composable
private fun WorkspacePickerDialog(
    currentName: String?,
    onDismiss: () -> Unit,
    onPick: (dirName: String, createNew: Boolean) -> Unit,
) {
    val dark = isDark()
    val context = LocalContext.current
    var dirs by remember { mutableStateOf<List<File>?>(null) }
    var newName by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val granted = runCatching { PermissionManager.ensureStoragePermission(context) }.getOrDefault(false)
        dirs = withContext(Dispatchers.IO) {
            if (!granted) {
                emptyList<File>()
            } else {
                AgentWorkspace.root()
                    .listFiles()
                    ?.filter { it.isDirectory }
                    ?.sortedBy { it.name.lowercase() }
                    .orEmpty()
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.chat_workspace_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                color = xmText(dark),
            )
        },
        text = {
            Column {
                Text(
                    stringResource(R.string.chat_workspace_existing),
                    style = MaterialTheme.typography.labelSmall,
                    color = xmMuted(dark),
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    val list = dirs
                    if (list == null) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = xmPrimary(dark),
                                strokeWidth = 2.dp,
                            )
                        }
                    } else if (list.isEmpty()) {
                        Text(
                            stringResource(R.string.chat_workspace_empty),
                            style = MaterialTheme.typography.labelSmall,
                            color = xmMuted(dark),
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        Column {
                            list.forEach { dir ->
                                val selected = dir.name == currentName
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .clip(uiShape(8.dp))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = LocalIndication.current,
                                        ) { onPick(dir.name, false) }
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        WorkspaceFolderIcon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (selected) xmPrimary(dark) else xmMuted(dark),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        dir.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) xmPrimary(dark) else xmText(dark),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (selected) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = xmPrimary(dark),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.chat_workspace_new_hint)) },
                    shape = uiShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
            }
        },
        confirmButton = {
            val canCreate = newName.isNotBlank()
            TextButton(
                onClick = { onPick(newName.trim(), true) },
                enabled = canCreate,
            ) {
                Text(
                    stringResource(R.string.chat_workspace_create),
                    color = if (canCreate) xmPrimary(dark) else xmMuted(dark),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.chat_cancel))
            }
        },
    )
}

private suspend fun processUriAttachments(
    context: android.content.Context,
    uris: List<Uri>,
    kind: String,
): Pair<List<Attachment>, List<String>> {
    val ok = mutableListOf<Attachment>()
    val errors = mutableListOf<String>()
    for (uri in uris) {
        try {
            ok += readAttachmentFromUri(context, uri, kind)
        } catch (e: Exception) {
            errors += e.message ?: context.getString(R.string.chat_file_process_failed)
        }
    }
    return ok to errors
}


@Composable
private fun bubbleMaxWidth(): Dp = with(LocalConfiguration.current) {
    (screenWidthDp.dp - 84.dp).coerceAtMost(640.dp)
}

private val PushPinIcon: ImageVector by lazy {
    materialIcon(name = "Filled.PushPin") {
        materialPath {
            moveTo(16f, 9f)
            verticalLineTo(4f)
            horizontalLineToRelative(1f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            reflectiveCurveToRelative(-0.45f, -1f, -1f, -1f)
            horizontalLineTo(7f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(1f)
            verticalLineToRelative(5f)
            curveToRelative(0f, 1.66f, -1.34f, 3f, -3f, 3f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(5.97f)
            verticalLineToRelative(7f)
            lineToRelative(1f, 1.02f)
            lineToRelative(1f, -1.02f)
            verticalLineToRelative(-7f)
            horizontalLineTo(19f)
            verticalLineToRelative(-2f)
            curveToRelative(-1.66f, 0f, -3f, -1.34f, -3f, -3f)
            close()
        }
    }
}

private val WorkspaceFolderIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Folder") {
        materialPath {
            moveTo(10f, 4f)
            lineTo(4f, 4f)
            curveTo(2.9f, 4f, 2.01f, 4.9f, 2.01f, 6f)
            lineTo(2f, 18f)
            curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f)
            horizontalLineToRelative(16f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
            verticalLineTo(8f)
            curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f)
            horizontalLineToRelative(-8f)
            lineToRelative(-2f, -2f)
            close()
        }
    }
}

private val BoltIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Bolt") {
        materialPath {
            moveTo(11f, 21f)
            horizontalLineToRelative(-1f)
            lineTo(11f, 14f)
            horizontalLineTo(7.5f)
            curveToRelative(-0.58f, 0f, -0.57f, -0.32f, -0.38f, -0.66f)
            curveToRelative(0.19f, -0.34f, 0.05f, -0.08f, 0.07f, -0.12f)
            curveTo(8.48f, 10.94f, 10.42f, 7.54f, 13f, 3f)
            horizontalLineToRelative(1f)
            lineTo(13f, 10f)
            horizontalLineTo(16.5f)
            curveToRelative(0.49f, 0f, 0.56f, 0.33f, 0.47f, 0.51f)
            lineToRelative(-0.07f, 0.15f)
            curveTo(12.96f, 17.55f, 11f, 21f, 11f, 21f)
            close()
        }
    }
}

private val ImageUploadIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Image") {
        materialPath {
            moveTo(21f, 19f)
            verticalLineTo(5f)
            curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
            horizontalLineTo(5f)
            curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
            verticalLineToRelative(14f)
            curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
            horizontalLineToRelative(14f)
            curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
            close()
            moveTo(8.5f, 13.5f)
            lineToRelative(2.5f, 3.01f)
            lineTo(14.5f, 12f)
            lineToRelative(4.5f, 6f)
            horizontalLineTo(5f)
            lineToRelative(3.5f, -4.5f)
            close()
        }
    }
}

private val AttachFileIcon: ImageVector by lazy {
    materialIcon(name = "Filled.AttachFile") {
        materialPath {
            moveTo(16.5f, 6f)
            verticalLineToRelative(11.5f)
            curveTo(16.5f, 19.71f, 14.71f, 21.5f, 12.5f, 21.5f)
            reflectiveCurveTo(8.5f, 19.71f, 8.5f, 17.5f)
            verticalLineTo(5f)
            curveTo(8.5f, 3.62f, 9.62f, 2.5f, 11f, 2.5f)
            reflectiveCurveTo(13.5f, 3.62f, 13.5f, 5f)
            verticalLineToRelative(10.5f)
            curveTo(13.5f, 16.05f, 13.05f, 16.5f, 12.5f, 16.5f)
            reflectiveCurveTo(11.5f, 16.05f, 11.5f, 15.5f)
            verticalLineTo(6f)
            horizontalLineTo(10f)
            verticalLineToRelative(9.5f)
            curveTo(10f, 16.88f, 11.12f, 18f, 12.5f, 18f)
            reflectiveCurveTo(15f, 16.88f, 15f, 15.5f)
            verticalLineTo(5f)
            curveTo(15f, 2.79f, 13.21f, 1f, 11f, 1f)
            reflectiveCurveTo(7f, 2.79f, 7f, 5f)
            verticalLineToRelative(12.5f)
            curveTo(7f, 20.54f, 9.46f, 23f, 12.5f, 23f)
            reflectiveCurveTo(18f, 20.54f, 18f, 17.5f)
            verticalLineTo(6f)
            horizontalLineToRelative(-1.5f)
            close()
        }
    }
}

private val SparkleIcon: ImageVector by lazy {
    materialIcon(name = "Filled.AutoAwesome") {
        materialPath {
            moveTo(19f, 9f)
            lineToRelative(1.25f, -2.75f)
            lineTo(23f, 5f)
            lineToRelative(-2.75f, -1.25f)
            lineTo(19f, 1f)
            lineToRelative(-1.25f, 2.75f)
            lineTo(15f, 5f)
            lineToRelative(2.75f, 1.25f)
            close()
            moveTo(11.5f, 9.5f)
            lineTo(9f, 4f)
            lineTo(6.5f, 9.5f)
            lineTo(1f, 12f)
            lineToRelative(5.5f, 2.5f)
            lineTo(9f, 20f)
            lineToRelative(2.5f, -5.5f)
            lineTo(17f, 12f)
            lineToRelative(-5.5f, -2.5f)
            close()
            moveTo(19f, 15f)
            lineToRelative(-1.25f, 2.75f)
            lineTo(15f, 19f)
            lineToRelative(2.75f, 1.25f)
            lineTo(19f, 23f)
            lineToRelative(1.25f, -2.75f)
            lineTo(23f, 19f)
            lineToRelative(-2.75f, -1.25f)
            close()
        }
    }
}

private val GlobeIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Public") {
        materialPath {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveTo(6.48f, 22f, 12f, 22f)
            reflectiveCurveTo(22f, 17.52f, 22f, 12f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f)
            close()
            moveTo(11f, 19.93f)
            curveTo(7.05f, 19.44f, 4f, 16.08f, 4f, 12f)
            curveTo(4f, 11.38f, 4.08f, 10.79f, 4.21f, 10.21f)
            lineTo(9f, 15f)
            verticalLineTo(16f)
            curveTo(9f, 17.1f, 9.9f, 18f, 11f, 18f)
            verticalLineTo(19.93f)
            close()
            moveTo(17.9f, 17.39f)
            curveTo(17.64f, 16.58f, 16.9f, 16f, 16f, 16f)
            horizontalLineTo(15f)
            verticalLineTo(13f)
            curveTo(15f, 12.45f, 14.55f, 12f, 14f, 12f)
            horizontalLineTo(8f)
            verticalLineTo(10f)
            horizontalLineTo(10f)
            curveTo(10.55f, 10f, 11f, 9.55f, 11f, 9f)
            verticalLineTo(7f)
            horizontalLineTo(13f)
            curveTo(14.1f, 7f, 15f, 6.1f, 15f, 5f)
            verticalLineTo(4.59f)
            curveTo(17.93f, 5.78f, 20f, 8.65f, 20f, 12f)
            curveTo(20f, 14.08f, 19.2f, 15.97f, 17.9f, 17.39f)
            close()
        }
    }
}

private val SkillStoreIcon: ImageVector by lazy {
    materialIcon(name = "Filled.SkillStore") {
        materialPath {
            moveTo(3f, 3f); lineTo(10f, 3f); lineTo(10f, 10f); lineTo(3f, 10f); close()
            moveTo(14f, 3f); lineTo(21f, 3f); lineTo(21f, 10f); lineTo(14f, 10f); close()
            moveTo(3f, 14f); lineTo(10f, 14f); lineTo(10f, 21f); lineTo(3f, 21f); close()
            moveTo(14f, 14f); lineTo(21f, 14f); lineTo(21f, 21f); lineTo(14f, 21f); close()
        }
    }
}

private val ChatBubbleIcon: ImageVector by lazy {
    materialIcon(name = "Filled.ChatBubble") {
        materialPath {
            moveTo(20f, 2f)
            horizontalLineTo(4f)
            curveTo(2.9f, 2f, 2f, 2.9f, 2f, 4f)
            verticalLineToRelative(18f)
            lineToRelative(4f, -4f)
            horizontalLineToRelative(14f)
            curveTo(21.1f, 18f, 22f, 17.1f, 22f, 16f)
            verticalLineTo(4f)
            curveTo(22f, 2.9f, 21.1f, 2f, 20f, 2f)
            close()
        }
    }
}

private val AgentRobotIcon: ImageVector by lazy {
    materialIcon(name = "Filled.AgentRobot") {
        materialPath {
            moveTo(12f, 0.8f)
            lineTo(13.2f, 2f)
            lineTo(12f, 3.2f)
            lineTo(10.8f, 2f)
            close()
            moveTo(11.25f, 2.8f)
            lineTo(12.75f, 2.8f)
            lineTo(12.75f, 5f)
            lineTo(11.25f, 5f)
            close()
            moveTo(5f, 5f)
            lineTo(19f, 5f)
            lineTo(19f, 17f)
            lineTo(5f, 17f)
            close()
            moveTo(8f, 8.5f)
            lineTo(8f, 11f)
            lineTo(10.6f, 11f)
            lineTo(10.6f, 8.5f)
            close()
            moveTo(13.4f, 8.5f)
            lineTo(13.4f, 11f)
            lineTo(16f, 11f)
            lineTo(16f, 8.5f)
            close()
            moveTo(9f, 13.2f)
            lineTo(9f, 14.4f)
            lineTo(15f, 14.4f)
            lineTo(15f, 13.2f)
            close()
            moveTo(3.2f, 9f)
            lineTo(5f, 9f)
            lineTo(5f, 13f)
            lineTo(3.2f, 13f)
            close()
            moveTo(19f, 9f)
            lineTo(20.8f, 9f)
            lineTo(20.8f, 13f)
            lineTo(19f, 13f)
            close()
        }
    }
}

private val SmartphoneIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Smartphone") {
        materialPath {
            moveTo(17f, 1f)
            horizontalLineTo(7f)
            curveTo(5.9f, 1f, 5f, 1.9f, 5f, 3f)
            verticalLineToRelative(18f)
            curveTo(5f, 22.1f, 5.9f, 23f, 7f, 23f)
            horizontalLineToRelative(10f)
            curveTo(18.1f, 23f, 19f, 22.1f, 19f, 21f)
            verticalLineTo(3f)
            curveTo(19f, 1.9f, 18.1f, 1f, 17f, 1f)
            close()
            moveTo(17f, 19f)
            horizontalLineTo(7f)
            verticalLineTo(5f)
            horizontalLineToRelative(10f)
            verticalLineTo(19f)
            close()
        }
    }
}

private val TuneIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Tune") {
        materialPath {
            moveTo(3f, 17f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(6f)
            verticalLineToRelative(-2f)
            horizontalLineTo(3f)
            close()
            moveTo(3f, 5f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(10f)
            verticalLineTo(5f)
            horizontalLineTo(3f)
            close()
            moveTo(13f, 21f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-8f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(6f)
            horizontalLineTo(13f)
            close()
            moveTo(7f, 9f)
            verticalLineToRelative(2f)
            horizontalLineTo(3f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(2f)
            verticalLineTo(9f)
            horizontalLineTo(7f)
            close()
            moveTo(21f, 13f)
            verticalLineToRelative(-2f)
            horizontalLineTo(11f)
            verticalLineToRelative(2f)
            horizontalLineTo(21f)
            close()
            moveTo(15f, 9f)
            horizontalLineToRelative(2f)
            verticalLineTo(7f)
            horizontalLineToRelative(4f)
            verticalLineTo(5f)
            horizontalLineToRelative(-4f)
            verticalLineTo(3f)
            horizontalLineToRelative(-2f)
            verticalLineTo(9f)
            close()
        }
    }
}

private val ModelChipIcon: ImageVector by lazy {
    materialIcon(name = "Filled.ModelChip") {
        materialPath {
            moveTo(7f, 7f)
            lineTo(17f, 7f)
            lineTo(17f, 17f)
            lineTo(7f, 17f)
            close()
            moveTo(9f, 9f)
            lineTo(9f, 15f)
            lineTo(15f, 15f)
            lineTo(15f, 9f)
            close()
            moveTo(9.5f, 4f)
            lineTo(11f, 4f)
            lineTo(11f, 7f)
            lineTo(9.5f, 7f)
            close()
            moveTo(13f, 4f)
            lineTo(14.5f, 4f)
            lineTo(14.5f, 7f)
            lineTo(13f, 7f)
            close()
            moveTo(9.5f, 17f)
            lineTo(11f, 17f)
            lineTo(11f, 20f)
            lineTo(9.5f, 20f)
            close()
            moveTo(13f, 17f)
            lineTo(14.5f, 17f)
            lineTo(14.5f, 20f)
            lineTo(13f, 20f)
            close()
            moveTo(4f, 9.5f)
            lineTo(7f, 9.5f)
            lineTo(7f, 11f)
            lineTo(4f, 11f)
            close()
            moveTo(4f, 13f)
            lineTo(7f, 13f)
            lineTo(7f, 14.5f)
            lineTo(4f, 14.5f)
            close()
            moveTo(17f, 9.5f)
            lineTo(20f, 9.5f)
            lineTo(20f, 11f)
            lineTo(17f, 11f)
            close()
            moveTo(17f, 13f)
            lineTo(20f, 13f)
            lineTo(20f, 14.5f)
            lineTo(17f, 14.5f)
            close()
        }
    }
}
