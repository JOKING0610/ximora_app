package com.joking.jstudio_app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import com.joking.jstudio_app.agent.DefaultToolRegistry
import com.joking.jstudio_app.agent.tools.ToolAuditStore
import com.joking.jstudio_app.agent.tools.ToolAvailabilityGate
import com.joking.jstudio_app.agent.tools.ToolPackage
import com.joking.jstudio_app.agent.tools.ToolPackageCatalog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.joking.jstudio_app.R
import com.joking.jstudio_app.bridge.NodeRuntimeManager
import com.joking.jstudio_app.bridge.NodeRuntimeState
import com.joking.jstudio_app.bridge.NodeRuntimeStatus
import com.joking.jstudio_app.bridge.PythonRuntimeManager
import com.joking.jstudio_app.bridge.PythonRuntimeState
import com.joking.jstudio_app.bridge.PythonRuntimeStatus
import com.joking.jstudio_app.offline.OfflineModelStatus
import com.joking.jstudio_app.offline.SpeechModelManager
import com.joking.jstudio_app.offline.SpeechModelTier
import com.joking.jstudio_app.speech.SpeechRecognizerCache
import com.joking.jstudio_app.data.AppDatabase
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.SessionEntity
import com.joking.jstudio_app.data.CustomModels
import com.joking.jstudio_app.data.CustomProvider
import com.joking.jstudio_app.data.CustomProviders
import com.joking.jstudio_app.data.MemoryRepository
import com.joking.jstudio_app.data.ModelCategory
import com.joking.jstudio_app.data.ModelEndpointPolicy
import com.joking.jstudio_app.data.ProviderModel
import com.joking.jstudio_app.data.ProviderModelCapabilities
import com.joking.jstudio_app.data.ProviderModelImport
import com.joking.jstudio_app.data.ProviderPreset
import com.joking.jstudio_app.data.ProviderPresets
import com.joking.jstudio_app.data.RemoteModelEntry
import com.joking.jstudio_app.data.modelKey
import com.joking.jstudio_app.data.RemoteRelease
import com.joking.jstudio_app.data.ScreenSkillRepository
import com.joking.jstudio_app.data.SettingsStore
import com.joking.jstudio_app.data.ThinkingLevels
import com.joking.jstudio_app.data.TraceEntity
import com.joking.jstudio_app.data.TraceEvent
import com.joking.jstudio_app.network.ProviderModelsClient
import com.joking.jstudio_app.service.StarAccessibilityService
import com.joking.jstudio_app.service.StarNotificationListenerService
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.FontColorSource
import com.joking.jstudio_app.ui.theme.LocalFontColor
import com.joking.jstudio_app.ui.theme.LocalUiStyle
import com.joking.jstudio_app.ui.theme.BubbleStyle
import com.joking.jstudio_app.ui.theme.UiAnimMode
import com.joking.jstudio_app.ui.theme.UiStyle
import com.joking.jstudio_app.ui.theme.neumorphicInset
import com.joking.jstudio_app.ui.theme.neumorphicRaised
import com.joking.jstudio_app.ui.theme.rememberNeuShadowStyle
import com.joking.jstudio_app.util.AppPermission
import com.joking.jstudio_app.util.DownloadCenter
import com.joking.jstudio_app.util.DownloadSaver
import com.joking.jstudio_app.util.LocaleHelper
import com.joking.jstudio_app.util.PermissionState
import com.joking.jstudio_app.util.TraceRecorder
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.vector.rememberVectorPainter

private object SettingsScrollMemory {
    private val positions = mutableMapOf<String, Pair<Int, Int>>()

    fun get(key: String): Pair<Int, Int>? = positions[key]

    fun put(key: String, index: Int, offset: Int) {
        positions[key] = index to offset
    }
}

internal object SettingsNav {
    var pendingPage: String? by mutableStateOf(null)
}

internal enum class SettingsPage(val key: String) {
    HOME("HOME"),
    APPEARANCE("APPEARANCE"),
    COLORS("COLORS"),
    PERSONALIZATION("PERSONALIZATION"),
    CHAT("CHAT"),
    CUSTOM_API("CUSTOM_API"),
    PHONE("PHONE"),
    MEMORY("MEMORY"),
    EXTENSIONS("EXTENSIONS"),
    TOOLS("TOOLS"),
    GENERAL("GENERAL"),
    ABOUT("ABOUT"),
    ;

    companion object {
        fun fromKey(key: String?): SettingsPage = when (key) {
            APPEARANCE.key -> APPEARANCE
            COLORS.key -> COLORS
            PERSONALIZATION.key -> PERSONALIZATION
            CHAT.key, "MODEL" -> CHAT
            CUSTOM_API.key -> CUSTOM_API
            PHONE.key, "PERMISSION" -> PHONE
            MEMORY.key -> MEMORY
            EXTENSIONS.key -> EXTENSIONS
            TOOLS.key -> TOOLS
            GENERAL.key, "DOWNLOAD" -> GENERAL
            ABOUT.key, "ADVANCED", "MORE", "DEVELOPER", "BUILDER" -> ABOUT
            else -> HOME
        }
    }
}

private fun SettingsPage.titleRes(): Int? = when (this) {
    SettingsPage.HOME -> null
    SettingsPage.APPEARANCE -> R.string.settings_category_appearance
    SettingsPage.COLORS -> R.string.settings_appearance_colors
    SettingsPage.PERSONALIZATION -> R.string.settings_appearance_personalization
    SettingsPage.CHAT -> R.string.settings_category_chat
    SettingsPage.CUSTOM_API -> R.string.settings_category_custom_api
    SettingsPage.PHONE -> R.string.settings_page_phone
    SettingsPage.MEMORY -> R.string.settings_category_memory
    SettingsPage.EXTENSIONS -> R.string.settings_category_extensions
    SettingsPage.TOOLS -> R.string.settings_category_tools
    SettingsPage.GENERAL -> R.string.settings_page_general
    SettingsPage.ABOUT -> R.string.settings_category_about
}

private data class SettingsSearchEntry(
    val titleRes: Int,
    val page: SettingsPage?,
    val keywords: String,
)

private val SETTINGS_SEARCH_ENTRIES = listOf(
    SettingsSearchEntry(R.string.settings_category_appearance, SettingsPage.APPEARANCE, "外观 界面 风格 主题 字体 语言 appearance style theme font language"),
    SettingsSearchEntry(R.string.settings_appearance_style, SettingsPage.APPEARANCE, "界面风格 风格 style"),
    SettingsSearchEntry(R.string.settings_section_theme, SettingsPage.APPEARANCE, "主题 深色 浅色 跟随系统 theme dark light"),
    SettingsSearchEntry(R.string.settings_section_anim, SettingsPage.APPEARANCE, "界面动效 动画 motion animation"),
    SettingsSearchEntry(R.string.settings_appearance_font, SettingsPage.APPEARANCE, "字体 字号 行距 font size line height"),
    SettingsSearchEntry(R.string.settings_appearance_language, SettingsPage.APPEARANCE, "语言 language"),
    SettingsSearchEntry(R.string.settings_appearance_colors, SettingsPage.COLORS, "颜色 形状 主题色 气泡 圆角 描边 color shape"),
    SettingsSearchEntry(R.string.settings_section_colors, SettingsPage.COLORS, "主题色 动态取色 文字颜色 聊天气泡 color accent dynamic"),
    SettingsSearchEntry(R.string.settings_customize_theme_color, SettingsPage.COLORS, "主题色 主色 颜色 accent color"),
    SettingsSearchEntry(R.string.settings_customize_dynamic_color, SettingsPage.COLORS, "动态取色 壁纸 背景取色 dynamic color"),
    SettingsSearchEntry(R.string.customize_font_color, SettingsPage.COLORS, "文字颜色 字体颜色 font text color"),
    SettingsSearchEntry(R.string.customize_bubble_colors, SettingsPage.COLORS, "气泡颜色 气泡底色 用户气泡 助手气泡 bubble color"),
    SettingsSearchEntry(R.string.settings_section_ui_colors, SettingsPage.COLORS, "界面元素配色 细分 页面底色 卡片 输入区 顶栏 次要文字 描边 element colors"),
    SettingsSearchEntry(R.string.ui_color_page_bg, SettingsPage.COLORS, "页面底色 背景色 page background"),
    SettingsSearchEntry(R.string.ui_color_surface, SettingsPage.COLORS, "卡片 面板 底色 surface panel card"),
    SettingsSearchEntry(R.string.ui_color_input_bar, SettingsPage.COLORS, "输入框 输入区 底色 input bar"),
    SettingsSearchEntry(R.string.ui_color_top_bar, SettingsPage.COLORS, "顶栏 工具栏 底色 top bar toolbar"),
    SettingsSearchEntry(R.string.ui_color_sub_text, SettingsPage.COLORS, "次要文字 说明文字 副标题 subtext secondary text"),
    SettingsSearchEntry(R.string.ui_color_border, SettingsPage.COLORS, "描边 分割线 边框 border divider outline"),
    SettingsSearchEntry(R.string.settings_section_bubble_style, SettingsPage.COLORS, "气泡样式 气泡 关闭气泡 纯文字 bubble style"),
    SettingsSearchEntry(R.string.settings_section_shape, SettingsPage.COLORS, "圆角 描边 corner radius border"),
    SettingsSearchEntry(R.string.settings_customize_corner_radius, SettingsPage.COLORS, "圆角 圆角大小 corner radius"),
    SettingsSearchEntry(R.string.settings_customize_border_width, SettingsPage.COLORS, "描边 描边粗细 border width"),
    SettingsSearchEntry(R.string.settings_appearance_personalization, SettingsPage.PERSONALIZATION, "个性化 头像 欢迎语 背景 悬浮球 avatar background ball"),
    SettingsSearchEntry(R.string.settings_section_avatar, SettingsPage.PERSONALIZATION, "头像 avatar"),
    SettingsSearchEntry(R.string.settings_section_welcome, SettingsPage.PERSONALIZATION, "欢迎语 空态 greeting welcome"),
    SettingsSearchEntry(R.string.settings_background, SettingsPage.PERSONALIZATION, "应用背景 图片 视频 动图 background"),
    SettingsSearchEntry(R.string.settings_section_floating_ball, SettingsPage.PERSONALIZATION, "悬浮球 悬浮窗 floating ball overlay"),
    SettingsSearchEntry(R.string.settings_category_chat, SettingsPage.CHAT, "对话 聊天 chat"),
    SettingsSearchEntry(R.string.settings_category_custom_api, SettingsPage.CUSTOM_API, "自定义 API 供应商 模型 api provider custom openai deepseek"),
    SettingsSearchEntry(R.string.settings_section_prompt, SettingsPage.CHAT, "提示词 prompt"),
    SettingsSearchEntry(R.string.settings_browser_enabled, SettingsPage.CHAT, "内置浏览器 浏览器 browser"),
    SettingsSearchEntry(R.string.settings_show_thinking, SettingsPage.CHAT, "显示思考过程 thinking"),
    SettingsSearchEntry(R.string.settings_show_tools, SettingsPage.CHAT, "显示工具调用 tools"),
    SettingsSearchEntry(R.string.settings_redact_enabled, SettingsPage.CHAT, "发送前脱敏 隐私 redact"),
    SettingsSearchEntry(R.string.settings_reply_notify_enabled, SettingsPage.CHAT, "回复完成通知 notify"),
    SettingsSearchEntry(R.string.settings_show_scroll_bottom, SettingsPage.CHAT, "回到底部 scroll bottom"),
    SettingsSearchEntry(R.string.settings_section_compression, SettingsPage.CHAT, "上下文压缩 compression"),
    SettingsSearchEntry(R.string.settings_compression_threshold, SettingsPage.CHAT, "压缩阈值 compression threshold"),
    SettingsSearchEntry(R.string.settings_open_last_session, SettingsPage.CHAT, "启动 上次会话 startup session"),
    SettingsSearchEntry(R.string.settings_nav_jump_enabled, SettingsPage.CHAT, "对话跳转按钮 navigation"),
    SettingsSearchEntry(R.string.settings_overlay_transparent, SettingsPage.CHAT, "会话顶部 底部 透明 transparent"),
    SettingsSearchEntry(R.string.settings_category_memory, SettingsPage.MEMORY, "记忆 memory"),
    SettingsSearchEntry(R.string.settings_memory_enabled, SettingsPage.MEMORY, "长期记忆 memory"),
    SettingsSearchEntry(R.string.settings_memory_max_chars, SettingsPage.MEMORY, "记忆字数上限 memory limit"),
    SettingsSearchEntry(R.string.memory_skill_section, SettingsPage.MEMORY, "屏幕操作经验 操作经验 screen skill"),
    SettingsSearchEntry(R.string.settings_page_phone, SettingsPage.PHONE, "手机 权限 phone permission"),
    SettingsSearchEntry(R.string.settings_section_access_mode, SettingsPage.PHONE, "操作模式 只读 控制 access mode"),
    SettingsSearchEntry(R.string.settings_always_allow_screen, SettingsPage.PHONE, "始终允许 屏幕确认 allow screen"),
    SettingsSearchEntry(R.string.settings_section_permissions, SettingsPage.PHONE, "权限状态 permission"),
    SettingsSearchEntry(R.string.settings_section_permission_center, SettingsPage.PHONE, "权限中心 permission center"),
    SettingsSearchEntry(R.string.settings_page_general, SettingsPage.GENERAL, "下载 下载路径 下载记录 浏览器 小说 download novel"),
    SettingsSearchEntry(R.string.settings_download_path, SettingsPage.GENERAL, "下载路径 保存目录 文件夹 download path folder"),
    SettingsSearchEntry(R.string.settings_download_history, SettingsPage.GENERAL, "下载记录 下载历史 download history"),
    SettingsSearchEntry(R.string.settings_log_entry, null, "运行日志 日志 log"),
    SettingsSearchEntry(R.string.settings_category_extensions, SettingsPage.EXTENSIONS, "拓展 开发 Node extensions builder node"),
    SettingsSearchEntry(R.string.builder_toolchain_title, SettingsPage.EXTENSIONS, "开发包 构建工具链 拓展包 builder toolchain"),
    SettingsSearchEntry(R.string.settings_node_runtime_title, SettingsPage.EXTENSIONS, "Node.js 运行包 node runtime"),
    SettingsSearchEntry(R.string.settings_python_runtime_title, SettingsPage.EXTENSIONS, "Python 运行包 python runtime"),
    SettingsSearchEntry(R.string.settings_speech_model_title, SettingsPage.EXTENSIONS, "离线语音 语音模型 语音输入 speech voice"),
    SettingsSearchEntry(R.string.settings_category_tools, SettingsPage.TOOLS, "工具 工具管理 能力包 adb 通信 采集 安全 tools capability adb"),
    SettingsSearchEntry(R.string.settings_tools_section_packages, SettingsPage.TOOLS, "能力包 能力包开关 tools package"),
    SettingsSearchEntry(R.string.settings_tools_section_status, SettingsPage.TOOLS, "运行状态 可用工具 tools status"),
    SettingsSearchEntry(R.string.settings_tools_section_audit, SettingsPage.TOOLS, "安全审计 审计 记录 audit"),
    SettingsSearchEntry(R.string.settings_category_about, SettingsPage.ABOUT, "关于 版本 开发者 about version developer"),
    SettingsSearchEntry(R.string.settings_about_developer, SettingsPage.ABOUT, "开发者 作者 developer"),
)

private const val NODE_RUNTIME_FEATURE_ENABLED = true


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    categoryKey: String,
    onCategoryChange: (String) -> Unit,
    onOpenLogs: () -> Unit = {},
    builderVm: com.joking.jstudio_app.builder.BuilderViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val page = remember(categoryKey) { SettingsPage.fromKey(categoryKey) }
    LaunchedEffect(categoryKey) {
        SettingsNav.pendingPage?.let { target ->
            SettingsNav.pendingPage = null
            if (target != categoryKey) onCategoryChange(target)
        }
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var permissionRefresh by remember { mutableStateOf(0) }
    val permissionLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(permissionLifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionRefresh++
        }
        permissionLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { permissionLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val phonePermissionMissing = remember(permissionRefresh, settings.accessMode) {
        settings.accessMode != "off" && (
            StarAccessibilityService.instance == null ||
                !StarNotificationListenerService.permissionGranted(context)
            )
    }
    val homeChatSummary = stringResource(
        if (settings.customPrompt.isBlank()) R.string.settings_home_prompt_default
        else R.string.settings_home_prompt_custom,
    )
    val homePhoneSummary = stringResource(
        R.string.settings_home_summary_pair,
        stringResource(
            when (settings.accessMode) {
                "observe" -> R.string.settings_access_mode_observe
                "control" -> R.string.settings_access_mode_control
                else -> R.string.settings_access_mode_off
            },
        ),
        stringResource(
            if (phonePermissionMissing) R.string.settings_a11y_not_granted
            else R.string.settings_a11y_granted,
        ),
    )
    val searchResults = remember(searchQuery, context) {
        val keyword = searchQuery.trim()
        if (keyword.isEmpty()) {
            emptyList()
        } else {
            SETTINGS_SEARCH_ENTRIES.filter { entry ->
                settingsSearchMatches(context.getString(entry.titleRes), entry.keywords, keyword)
            }
        }
    }
    val apiProviders by CustomProviders.providers.collectAsState()
    val customApiModels by CustomModels.models.collectAsState()
    val customApiSummary = if (apiProviders.isEmpty()) {
        stringResource(R.string.settings_custom_api_no_provider)
    } else {
        stringResource(
            R.string.settings_custom_api_summary,
            apiProviders.size,
            customApiModels.count { it.providerId.isNotBlank() },
        )
    }
    BackHandler {
        if (page != SettingsPage.HOME) onCategoryChange(SettingsPage.HOME.key) else onBack()
    }
    var topScrolled by remember { mutableStateOf(false) }
    val pageListStates = remember { mutableMapOf<SettingsPage, LazyListState>() }
    val scrimColor = AppColors.frost(
        MaterialTheme.colorScheme.surface.luminance() < 0.5f,
        LocalUiStyle.current,
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = if (topScrolled) 1f else 0f,
        animationSpec = AppAnim.colorSpec(),
        label = "settingsTopScrim",
    )
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            Column(Modifier.background(scrimColor.copy(alpha = 0.92f * scrimAlpha))) {
                TopAppBar(
                    title = {
                        val titleRes = page.titleRes()
                        if (titleRes != null) {
                            Text(
                                text = stringResource(titleRes),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        } else if (scrimAlpha > 0.2f) {
                            Text(
                                text = stringResource(R.string.settings_title),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            if (page != SettingsPage.HOME) onCategoryChange(SettingsPage.HOME.key) else onBack()
                        }) {
                            Icon(Icons.Filled.ArrowBack, stringResource(R.string.settings_back))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = settingsTextColor(),
                        navigationIconContentColor = settingsTextColor(),
                    ),
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f * scrimAlpha),
                )
            }
        },
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val dir = if (targetState == SettingsPage.HOME) -1 else 1
                    (fadeIn(AppAnim.colorSpec()) +
                        slideInHorizontally(AppAnim.stateSpec()) { dir * it / 20 })
                        .togetherWith(
                            fadeOut(AppAnim.colorSpec()) +
                                slideOutHorizontally(AppAnim.stateSpec()) { -dir * it / 20 },
                        )
                },
                modifier = Modifier.fillMaxSize(),
                label = "settingsContent",
            ) { targetPage ->
                val listState = pageListStates.getOrPut(targetPage) { LazyListState() }
                LaunchedEffect(listState, targetPage) {
                    val saved = SettingsScrollMemory.get(targetPage.key)
                    if (saved != null &&
                        listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                    ) {
                        listState.scrollToItem(saved.first, saved.second)
                    }
                    snapshotFlow {
                        listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                    }.collect { (index, offset) -> SettingsScrollMemory.put(targetPage.key, index, offset) }
                }
                LaunchedEffect(listState, targetPage) {
                    snapshotFlow {
                        listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8
                    }.collect { scrolled -> if (page == targetPage) topScrolled = scrolled }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 40.dp),
                ) {
                    when (targetPage) {
                        SettingsPage.HOME -> {
                            item { SettingsHomeHero() }
                            item {
                                SettingsSearchField(
                                    query = searchQuery,
                                    onQueryChange = { searchQuery = it },
                                    helpTitle = stringResource(R.string.settings_search_hint),
                                    help = stringResource(R.string.settings_help_home_search),
                                )
                            }
                            if (searchQuery.isBlank()) {
                                item { SectionHeader(stringResource(R.string.settings_home_section_look)) }
                                item {
                                    SettingsCard(modifier = Modifier.settingsCardEnter(0)) {
                                        SettingsEntryRow(
                                            title = stringResource(R.string.settings_category_appearance),
                                            summary = appearanceStyleSummary(settings),
                                            leading = { AppearanceStyleBadge(settings) },
                                            onClick = { onCategoryChange(SettingsPage.APPEARANCE.key) },
                                        )
                                        SettingsDivider()
                                        SettingsEntryRow(
                                            title = stringResource(R.string.settings_appearance_colors),
                                            summary = appearanceColorsSummary(settings),
                                            leading = { AppearanceColorBadge() },
                                            onClick = { onCategoryChange(SettingsPage.COLORS.key) },
                                        )
                                        SettingsDivider()
                                        SettingsEntryRow(
                                            title = stringResource(R.string.settings_appearance_personalization),
                                            summary = stringResource(R.string.settings_appearance_personalization_summary),
                                            leading = { AppearanceAvatarBadge(settings.avatarPath) },
                                            onClick = { onCategoryChange(SettingsPage.PERSONALIZATION.key) },
                                        )
                                    }
                                }
                                item { SectionHeader(stringResource(R.string.settings_category_chat)) }
                                item {
                                    SettingsCard(modifier = Modifier.settingsCardEnter(1)) {
                                        SettingsEntryRow(
                                            title = stringResource(R.string.settings_category_chat),
                                            summary = homeChatSummary,
                                            leading = { IconEntryBadge(R.drawable.ic_settings_chat) },
                                            onClick = { onCategoryChange(SettingsPage.CHAT.key) },
                                        )
                                        SettingsDivider()
                                        SettingsEntryRow(
                                            title = stringResource(R.string.settings_category_custom_api),
                                            summary = customApiSummary,
                                            leading = { IconEntryBadge(R.drawable.ic_settings_api) },
                                            onClick = { onCategoryChange(SettingsPage.CUSTOM_API.key) },
                                        )
                                    }
                                }
                                item { SectionHeader(stringResource(R.string.settings_category_memory)) }
                                item {
                                    SettingsCard(modifier = Modifier.settingsCardEnter(2)) {
                                        SettingsEntryRow(
                                            title = stringResource(R.string.settings_category_memory),
                                            leading = { IconEntryBadge(R.drawable.ic_settings_memory) },
                                            onClick = { onCategoryChange(SettingsPage.MEMORY.key) },
                                        )
                                    }
                                }
                                item { SectionHeader(stringResource(R.string.settings_home_section_system)) }
                                item {
                                    SettingsCard(modifier = Modifier.settingsCardEnter(3)) {
                                        SettingsEntryRow(
                                            title = stringResource(R.string.settings_category_tools),
                                            summary = stringResource(R.string.settings_tools_desc),
                                            leading = { IconEntryBadge(R.drawable.ic_settings_chat) },
                                            onClick = { onCategoryChange(SettingsPage.TOOLS.key) },
                                        )
                                        SettingsDivider()
                                        SettingsEntryRow(
                                            title = stringResource(R.string.settings_page_phone),
                                            summary = homePhoneSummary,
                                            leading = { IconEntryBadge(R.drawable.ic_settings_phone) },
                                            warning = phonePermissionMissing,
                                            onClick = { onCategoryChange(SettingsPage.PHONE.key) },
                                        )
                                        SettingsDivider()
                                        SettingsEntryRow(
                                            title = stringResource(R.string.settings_page_general),
                                            summary = downloadHistorySummary(),
                                            leading = { IconEntryBadge(R.drawable.ic_settings_folder) },
                                            onClick = { onCategoryChange(SettingsPage.GENERAL.key) },
                                        )
                                        SettingsDivider()
                                        SettingsEntryRow(
                                            title = stringResource(R.string.settings_log_entry),
                                            summary = stringResource(R.string.settings_home_logs_summary),
                                            leading = { IconEntryBadge(R.drawable.ic_settings_logs) },
                                            onClick = onOpenLogs,
                                        )
                                    }
                                }
                                item { SectionHeader(stringResource(R.string.settings_category_extensions)) }
                                item {
                                    SettingsCard(modifier = Modifier.settingsCardEnter(4)) {
                                        SettingsEntryRow(
                                            title = stringResource(R.string.settings_category_extensions),
                                            summary = stringResource(R.string.settings_home_extensions_summary),
                                            leading = { IconEntryBadge(R.drawable.ic_settings_extensions) },
                                            onClick = { onCategoryChange(SettingsPage.EXTENSIONS.key) },
                                        )
                                    }
                                }
                                item { SectionHeader(stringResource(R.string.settings_category_about)) }
                                item {
                                    SettingsCard(modifier = Modifier.settingsCardEnter(5)) {
                                        SettingsEntryRow(
                                            title = stringResource(R.string.settings_category_about),
                                            leading = { IconEntryBadge(R.drawable.ic_settings_info) },
                                            onClick = { onCategoryChange(SettingsPage.ABOUT.key) },
                                        )
                                    }
                                }
                            } else {
                                item {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(start = 20.dp, end = 12.dp, top = 20.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            Modifier
                                                .size(6.dp)
                                                .background(MaterialTheme.colorScheme.primary, uiShape(1.dp)),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                stringResource(R.string.settings_search_results),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                stringResource(
                                                    R.string.settings_search_count,
                                                    searchResults.size,
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = settingsSubTextColor(),
                                            )
                                        }
                                        if (searchResults.isNotEmpty()) {
                                            TextButton(onClick = { searchQuery = "" }) {
                                                Text(
                                                    stringResource(R.string.settings_search_clear),
                                                    style = MaterialTheme.typography.labelMedium,
                                                )
                                            }
                                        }
                                    }
                                }
                                if (searchResults.isEmpty()) {
                                    item {
                                        SettingsCard(modifier = Modifier.settingsCardEnter(0)) {
                                            Text(
                                                stringResource(R.string.settings_search_empty),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = settingsSubTextColor(),
                                                modifier = Modifier.padding(vertical = 8.dp),
                                            )
                                        }
                                    }
                                } else {
                                    item {
                                        SettingsCard(modifier = Modifier.settingsCardEnter(0)) {
                                            searchResults.forEachIndexed { index, entry ->
                                                if (index > 0) SettingsDivider()
                                                SettingsEntryRow(
                                                    title = stringResource(entry.titleRes),
                                                    summary = entry.locationSummary(),
                                                    leading = {
                                                        SettingsPageBadge(entry.page, settings)
                                                    },
                                                    onClick = {
                                                        searchQuery = ""
                                                        val target = entry.page
                                                        when {
                                                            target == null -> onOpenLogs()
                                                            else -> onCategoryChange(target.key)
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsPage.APPEARANCE -> {
                            item { SectionHeader(stringResource(R.string.settings_appearance_style), help = stringResource(R.string.settings_help_appearance)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(0)) { UiStyleRow(settings.uiStyle) } }
                            item { SectionHeader(stringResource(R.string.settings_section_theme_anim)) }
                            item {
                                SettingsCard(modifier = Modifier.settingsCardEnter(1)) {
                                    ThemeRow(settings.theme)
                                    SettingsDivider()
                                    AnimModeRow(settings.uiAnimations)
                                }
                            }
                            item { SectionHeader(stringResource(R.string.settings_appearance_font), help = stringResource(R.string.settings_help_font)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(3)) { FontCard(settings) } }
                            item { SectionHeader(stringResource(R.string.settings_appearance_language), help = stringResource(R.string.settings_help_language)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(4)) { LanguageRow(settings.language) } }
                        }

                        SettingsPage.COLORS -> {
                            item { SettingsPageDescription(stringResource(R.string.settings_page_colors_desc)) }
                            item { SectionHeader(stringResource(R.string.settings_section_colors), help = stringResource(R.string.settings_help_colors)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(0)) { CustomizeColorCard(settings) } }
                            item { SectionHeader(stringResource(R.string.settings_section_ui_colors), help = stringResource(R.string.settings_help_ui_colors)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(1)) { UiElementColorCard(settings) } }
                            item { SectionHeader(stringResource(R.string.settings_section_bubble_style), help = stringResource(R.string.settings_help_bubble_style)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(2)) { BubbleStyleCard(settings) } }
                            item { SectionHeader(stringResource(R.string.settings_section_shape), help = stringResource(R.string.settings_help_shape)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(3)) { CustomizeShapeCard(settings) } }
                        }

                        SettingsPage.PERSONALIZATION -> {
                            item { SettingsPageDescription(stringResource(R.string.settings_page_personalization_desc)) }
                            item { SectionHeader(stringResource(R.string.settings_section_avatar), help = stringResource(R.string.settings_help_avatar)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(0)) { AvatarRow(settings.avatarPath) } }
                            item { SectionHeader(stringResource(R.string.settings_background), help = stringResource(R.string.settings_help_background)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(1)) { BackgroundCard(settings) } }
                            item { SectionHeader(stringResource(R.string.settings_section_floating_ball), help = stringResource(R.string.settings_help_floating_ball)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(2)) { FloatingBallCard(settings) } }
                            item { SectionHeader(stringResource(R.string.settings_section_welcome), help = stringResource(R.string.settings_help_welcome)) }
                            item {
                                SettingsCard(modifier = Modifier.settingsCardEnter(3)) {
                                    FeatureToggleRow(
                                        label = stringResource(R.string.settings_welcome),
                                        subLabel = stringResource(R.string.settings_welcome_sub),
                                        checked = settings.welcomeEnabled,
                                        onCheckedChange = { scope.launch { SettingsStore.setWelcomeEnabled(context, it) } },
                                    )
                                }
                            }
                        }


                        SettingsPage.CHAT -> {
                            item { SettingsPageDescription(stringResource(R.string.settings_page_chat_desc)) }
                            item { SectionHeader(stringResource(R.string.settings_section_prompt), help = stringResource(R.string.settings_help_prompt)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(0)) { PromptCard(settings) } }
                            item { SectionHeader(stringResource(R.string.settings_section_capabilities), help = stringResource(R.string.settings_help_capabilities)) }
                            item {
                                SettingsCard(modifier = Modifier.settingsCardEnter(1)) {
                                    FeatureToggleRow(
                                        label = stringResource(R.string.settings_browser_enabled),
                                        help = stringResource(R.string.settings_browser_enabled_sub),
                                        checked = settings.browserEnabled,
                                        onCheckedChange = { scope.launch { SettingsStore.setBrowserEnabled(context, it) } },
                                    )
                                    SettingsDivider()
                                    FeatureToggleRow(
                                        label = stringResource(R.string.settings_show_thinking),
                                        help = stringResource(R.string.settings_show_thinking_sub),
                                        checked = settings.showThinking,
                                        onCheckedChange = { scope.launch { SettingsStore.setShowThinking(context, it) } },
                                    )
                                    SettingsDivider()
                                    FeatureToggleRow(
                                        label = stringResource(R.string.settings_show_tools),
                                        help = stringResource(R.string.settings_show_tools_sub),
                                        checked = settings.showTools,
                                        onCheckedChange = { scope.launch { SettingsStore.setShowTools(context, it) } },
                                    )
                                    SettingsDivider()
                                    FeatureToggleRow(
                                        label = stringResource(R.string.settings_redact_enabled),
                                        help = stringResource(R.string.settings_redact_enabled_sub),
                                        checked = settings.redactEnabled,
                                        onCheckedChange = { scope.launch { SettingsStore.setRedactEnabled(context, it) } },
                                    )
                                    SettingsDivider()
                                    FeatureToggleRow(
                                        label = stringResource(R.string.settings_reply_notify_enabled),
                                        help = stringResource(R.string.settings_reply_notify_enabled_sub),
                                        checked = settings.replyNotifyEnabled,
                                        onCheckedChange = { scope.launch { SettingsStore.setReplyNotifyEnabled(context, it) } },
                                    )
                                    SettingsDivider()
                                    FeatureToggleRow(
                                        label = stringResource(R.string.settings_show_scroll_bottom),
                                        help = stringResource(R.string.settings_show_scroll_bottom_sub),
                                        checked = settings.showScrollBottom,
                                        onCheckedChange = { scope.launch { SettingsStore.setShowScrollBottom(context, it) } },
                                    )
                                }
                            }
                            item { SectionHeader(stringResource(R.string.settings_section_compression), help = stringResource(R.string.settings_help_compression)) }
                            item {
                                SettingsCard(modifier = Modifier.settingsCardEnter(3)) {
                                    SliderRow(
                                        label = stringResource(R.string.settings_compression_threshold),
                                        display = { stringResource(R.string.settings_percent_value, it.roundToInt()) },
                                        value = settings.compressThresholdPercent.toFloat(),
                                        range = SettingsStore.COMPRESSION_THRESHOLD_MIN.toFloat()..
                                            SettingsStore.COMPRESSION_THRESHOLD_MAX.toFloat(),
                                        step = 5f,
                                    ) { v ->
                                        scope.launch { SettingsStore.setCompressThresholdPercent(context, v.roundToInt()) }
                                    }
                                }
                            }
                            item { SectionHeader(stringResource(R.string.settings_section_startup_navigation), help = stringResource(R.string.settings_help_startup_nav)) }
                            item {
                                SettingsCard(modifier = Modifier.settingsCardEnter(4)) {
                                    FeatureToggleRow(
                                        label = stringResource(R.string.settings_open_last_session),
                                        help = stringResource(R.string.settings_open_last_session_sub),
                                        checked = settings.openLastSession,
                                        onCheckedChange = { scope.launch { SettingsStore.setOpenLastSession(context, it) } },
                                    )
                                    SettingsDivider()
                                    FeatureToggleRow(
                                        label = stringResource(R.string.settings_nav_jump_enabled),
                                        help = stringResource(R.string.settings_nav_jump_enabled_sub) + "\n" +
                                            stringResource(R.string.settings_nav_jump_position_sub),
                                        checked = settings.navJumpEnabled,
                                        onCheckedChange = { scope.launch { SettingsStore.setNavJumpEnabled(context, it) } },
                                    )
                                    if (settings.navJumpEnabled) {
                                        SettingsDivider()
                                        Spacer(Modifier.height(10.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(
                                                "bottom" to R.string.settings_nav_position_bottom,
                                                "left" to R.string.settings_nav_position_left,
                                                "right" to R.string.settings_nav_position_right,
                                            ).forEach { (key, labelRes) ->
                                                FilterChip(
                                                    selected = settings.navJumpPosition == key,
                                                    onClick = { scope.launch { SettingsStore.setNavJumpPosition(context, key) } },
                                                    label = { Text(stringResource(labelRes), style = MaterialTheme.typography.labelMedium) },
                                                )
                                            }
                                        }
                                    }
                                    SettingsDivider()
                                    FeatureToggleRow(
                                        label = stringResource(R.string.settings_overlay_transparent),
                                        help = stringResource(R.string.settings_overlay_transparent_sub),
                                        checked = settings.overlayTransparent,
                                        onCheckedChange = { scope.launch { SettingsStore.setOverlayTransparent(context, it) } },
                                    )
                                }
                            }
                        }

                        SettingsPage.CUSTOM_API -> {
                            item { SettingsPageDescription(stringResource(R.string.settings_page_custom_api_desc)) }
                            item { CustomApiPage() }
                        }

                        SettingsPage.PHONE -> {
                            item { SectionHeader(stringResource(R.string.settings_section_screen_control), help = stringResource(R.string.settings_help_screen_control)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(0)) { ScreenControlCard(settings) } }
                            item { SectionHeader(stringResource(R.string.settings_section_permission_center), help = stringResource(R.string.settings_help_permissions)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(1)) { PermissionCard() } }
                        }

                        SettingsPage.MEMORY -> {
                            item { SectionHeader(stringResource(R.string.settings_section_long_term_memory), help = stringResource(R.string.settings_help_memory)) }
                            item {
                                SettingsCard(modifier = Modifier.animateItem().settingsCardEnter(0)) {
                                    FeatureToggleRow(
                                        label = stringResource(R.string.settings_memory_enabled),
                                        help = stringResource(R.string.settings_memory_enabled_sub),
                                        checked = settings.memoryEnabled,
                                        onCheckedChange = { scope.launch { SettingsStore.setMemoryEnabled(context, it) } },
                                    )
                                    AnimatedVisibility(
                                        visible = settings.memoryEnabled,
                                        enter = expandVertically(AppAnim.stateSpec()) + fadeIn(AppAnim.colorSpec()),
                                        exit = shrinkVertically(AppAnim.stateSpec()) + fadeOut(AppAnim.colorSpec()),
                                    ) {
                                        SliderRow(
                                            label = stringResource(R.string.settings_memory_max_chars),
                                            display = { stringResource(R.string.settings_memory_max_chars_value, it.roundToInt()) },
                                            value = settings.summaryMaxChars.toFloat(),
                                            range = MemoryRepository.MIN_SUMMARY_CHARS.toFloat()..MemoryRepository.MAX_SUMMARY_CHARS_LIMIT.toFloat(),
                                            step = MemoryRepository.SUMMARY_CHARS_STEP.toFloat(),
                                        ) { v ->
                                            scope.launch { SettingsStore.setSummaryMaxChars(context, v.roundToInt()) }
                                        }
                                    }
                                }
                            }
                            item { MemoryManagerContent() }
                        }

                        SettingsPage.EXTENSIONS -> {
                            item { SectionHeader(stringResource(R.string.builder_toolchain_title), help = stringResource(R.string.settings_help_extensions)) }
                            item { BuilderWorkshopContent(viewModel = builderVm) }
                            if (NODE_RUNTIME_FEATURE_ENABLED) {
                                item { SectionHeader(stringResource(R.string.settings_section_node_runtime), help = stringResource(R.string.settings_help_node_runtime)) }
                                item { SettingsCard { NodeRuntimeCard() } }
                                item { SectionHeader(stringResource(R.string.settings_section_python_runtime), help = stringResource(R.string.settings_help_python_runtime)) }
                                item { SettingsCard { PythonRuntimeCard() } }
                            }
                            item { SectionHeader(stringResource(R.string.settings_section_offline_models), help = stringResource(R.string.settings_help_speech_model)) }
                            item { SettingsCard { SpeechModelCard() } }
                        }

                        SettingsPage.TOOLS -> {
                            item { SettingsPageDescription(stringResource(R.string.settings_tools_desc)) }
                            item { SectionHeader(stringResource(R.string.settings_tools_section_packages), help = stringResource(R.string.settings_help_tools_packages)) }
                            item { ToolPackagesCard(settings) }
                            item { SectionHeader(stringResource(R.string.settings_tools_section_status), help = stringResource(R.string.settings_help_tools_status)) }
                            item { ToolAvailabilityCard(settings) }
                            item { SectionHeader(stringResource(R.string.settings_tools_section_audit), help = stringResource(R.string.settings_help_tools_audit)) }
                            item { ToolAuditCard() }
                        }

                        SettingsPage.GENERAL -> {
                            item { SettingsPageDescription(stringResource(R.string.settings_page_general_desc)) }
                            item { SectionHeader(stringResource(R.string.settings_section_download), help = stringResource(R.string.settings_help_download_path)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(0)) { DownloadPathCard(settings) } }
                            item { SectionHeader(stringResource(R.string.settings_section_download_history), help = stringResource(R.string.settings_help_download_history)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(1)) { DownloadHistoryCard(settings) } }
                        }

                        SettingsPage.ABOUT -> {
                            item { SettingsPageDescription(stringResource(R.string.settings_page_about_desc)) }
                            item { SettingsCard(modifier = Modifier.settingsCardEnter(0)) { DeveloperCard() } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun downloadHistorySummary(): String {
    val context = LocalContext.current
    val count = remember { DownloadCenter.history(context).size }
    return stringResource(R.string.settings_home_download_summary, count)
}

@Composable
private fun appearanceStyleSummary(settings: AppSettings): String {
    val style = stringResource(UiStyle.fromKey(settings.uiStyle).labelRes)
    val theme = stringResource(
        when (settings.theme) {
            "light" -> R.string.settings_theme_light
            "dark" -> R.string.settings_theme_dark
            else -> R.string.settings_theme_system
        },
    )
    return stringResource(R.string.settings_home_summary_pair, style, theme)
}

@Composable
private fun appearanceColorsSummary(settings: AppSettings): String {
    val color = colorDisplayLabel(settings.customThemeColor)
        .ifBlank { stringResource(R.string.customize_bubble_follow_theme) }
    return stringResource(R.string.settings_home_colors_summary, color, settings.cornerRadius)
}

@Composable
private fun SettingsSearchEntry.locationSummary(): String? = when {
    page != null -> page.titleRes()?.let { stringResource(it) }
    else -> stringResource(R.string.settings_log_entry)
}

@Composable
private fun SettingsHomeHero() {
    val context = LocalContext.current
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        }.getOrDefault("")
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 14.dp, top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = settingsTextColor(),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.settings_home_greeting_sub, versionName),
                style = MaterialTheme.typography.bodySmall,
                color = settingsSubTextColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SettingsHelpButton(
            title = stringResource(R.string.settings_title),
            help = stringResource(R.string.settings_help_home),
        )
    }
}

@Composable
private fun SettingsEntryRow(
    title: String,
    leading: @Composable () -> Unit,
    summary: String? = null,
    warning: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = AppAnim.pressSpec(),
        label = "settingsEntryPress",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (summary != null) 72.dp else 64.dp)
            .scale(pressScale)
            .clip(uiShape(12.dp))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            leading()
            if (warning) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error)
                        .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = keySettingColor(),
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!summary.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = settingsSubTextColor(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.Filled.KeyboardArrowRight,
            stringResource(R.string.settings_enter),
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    helpTitle: String = "",
    help: String? = null,
) {
    val dark = isDark()
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    val shape = uiShape(14.dp)
    val shadow = rememberNeuShadowStyle(dark)
    Surface(
        shape = shape,
        color = if (neu) AppColors.surfaceSunken(dark, UiStyle.NEUMORPHIC) else MaterialTheme.colorScheme.surface,
        border = if (neu) null else BorderStroke(uiBorderWidth(), MaterialTheme.colorScheme.outline),
        shadowElevation = if (neu || dark) 0.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 2.dp)
            .then(
                if (neu) Modifier.neumorphicInset(shape, shadow, intensity = 0.55f) else Modifier,
            ),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Search,
                contentDescription = null,
                modifier = Modifier.size(19.dp),
                tint = settingsSubTextColor(),
            )
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = settingsTextColor()),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                stringResource(R.string.settings_search_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = settingsSubTextColor(),
                            )
                        }
                        inner()
                    },
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Filled.Clear,
                        stringResource(R.string.settings_search_clear),
                        modifier = Modifier.size(18.dp),
                        tint = settingsSubTextColor(),
                    )
                }
            }
            if (!help.isNullOrBlank()) {
                Spacer(Modifier.width(2.dp))
                SettingsHelpButton(title = helpTitle, help = help)
            }
        }
    }
}

@Composable
private fun SettingsPageBadge(page: SettingsPage?, settings: AppSettings) {
    when (page) {
        SettingsPage.APPEARANCE -> AppearanceStyleBadge(settings)
        SettingsPage.COLORS -> AppearanceColorBadge()
        SettingsPage.PERSONALIZATION -> AppearanceAvatarBadge(settings.avatarPath)
        SettingsPage.CHAT -> IconEntryBadge(R.drawable.ic_settings_chat)
        SettingsPage.CUSTOM_API -> IconEntryBadge(R.drawable.ic_settings_api)
        SettingsPage.PHONE -> IconEntryBadge(R.drawable.ic_settings_phone)
        SettingsPage.MEMORY -> IconEntryBadge(R.drawable.ic_settings_memory)
        SettingsPage.EXTENSIONS -> IconEntryBadge(R.drawable.ic_settings_extensions)
    SettingsPage.TOOLS -> IconEntryBadge(R.drawable.ic_settings_chat)
        SettingsPage.GENERAL -> IconEntryBadge(R.drawable.ic_settings_folder)
        SettingsPage.ABOUT -> IconEntryBadge(R.drawable.ic_settings_info)
        else -> IconEntryBadge(R.drawable.ic_settings_logs)
    }
}

@Composable
private fun SettingsPageDescription(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 0.dp)
            .clip(uiShape(12.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(16.dp)
                .clip(uiShape(2.dp))
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = settingsSubTextColor(),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        Modifier.padding(vertical = 8.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}


@Composable
private fun EntryBadge(content: @Composable () -> Unit) {
    val dark = isDark()
    val neu = LocalUiStyle.current == UiStyle.NEUMORPHIC
    val shape = uiShape(11.dp)
    val shadow = rememberNeuShadowStyle(dark)
    Box(
        Modifier
            .size(40.dp)
            .then(
                if (neu) Modifier.neumorphicRaised(shape, shadow, intensity = 0.35f) else Modifier,
            )
            .clip(shape)
            .background(
                if (neu) AppColors.surface(dark, UiStyle.NEUMORPHIC)
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
            )
            .then(
                if (neu) Modifier
                else Modifier.border(
                    uiBorderWidth(),
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    shape,
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun AppearanceStyleBadge(settings: AppSettings) {
    val style = UiStyle.fromKey(settings.uiStyle)
    val dark = isDark()
    val accent = AppColors.primary(dark, style)
    val panel = AppColors.frost(dark, style)
    val cells = when (style) {
        UiStyle.NEUMORPHIC -> listOf(panel, accent, MaterialTheme.colorScheme.tertiary, panel)
        UiStyle.FLAT -> listOf(accent, accent.copy(alpha = 0.75f), accent.copy(alpha = 0.75f), accent)
    }
    val cellShape = uiShape(4.dp)
    EntryBadge {
        Column(Modifier.size(20.dp)) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                Box(Modifier.weight(1f).fillMaxSize().clip(cellShape).background(cells[0]))
                Box(Modifier.fillMaxSize().weight(1f).clip(cellShape).background(cells[1]))
            }
            Row(Modifier.fillMaxWidth().weight(1f)) {
                Box(Modifier.fillMaxWidth().weight(1f).fillMaxSize().clip(cellShape).background(cells[2]))
                Box(Modifier.fillMaxSize().weight(1f).clip(cellShape).background(cells[3]))
            }
        }
    }
}

@Composable
private fun AppearanceFontBadge() {
    EntryBadge {
        Text(
            "Aa",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun AppearanceColorBadge() {
    EntryBadge {
        Box(
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .border(uiBorderWidth(), MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
    }
}

@Composable
private fun AppearanceAvatarBadge(avatarPath: String?) {
    EntryBadge {
        AvatarImage(path = avatarPath, size = 32.dp, shape = CircleShape)
    }
}

@Composable
private fun AppearanceLanguageBadge(language: String) {
    val mark = when (language) {
        "zh" -> "中"
        "en" -> "EN"
        else -> stringResource(R.string.settings_language_system_badge)
    }
    EntryBadge {
        Text(
            mark,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}


@Composable
private fun IconEntryBadge(iconRes: Int) {
    EntryBadge {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun FontCard(settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showFontPicker by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(uiShape(8.dp))
                .clickable { showFontPicker = true }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                SettingLabel(stringResource(R.string.settings_font_app))
                SettingSubLabel(chatFontDisplayName(settings.chatFont, context))
            }
            Icon(
                Icons.Filled.KeyboardArrowRight,
                stringResource(R.string.settings_font_select),
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SettingsDivider()
        SliderRow(
            label = stringResource(R.string.settings_font_size),
            display = { stringResource(R.string.settings_percent_value, (it * 100).toInt()) },
            value = settings.chatFontScale,
            range = 0.5f..1.4f,
            step = 0.05f,
        ) { v ->
            scope.launch { SettingsStore.setChatFontScale(context, v) }
        }
        SettingsDivider()
        SliderRow(
            label = stringResource(R.string.settings_font_line_height),
            display = { stringResource(R.string.settings_percent_value, (it * 100).toInt()) },
            value = settings.chatLineHeight,
            range = 1f..2f,
            step = 0.05f,
        ) { v ->
            scope.launch { SettingsStore.setChatLineHeight(context, v) }
        }
    }
    if (showFontPicker) {
        FontPickerDialog(
            selected = settings.chatFont,
            onSelect = { scope.launch { SettingsStore.setChatFont(context, it) } },
            onDismiss = { showFontPicker = false },
        )
    }
}

@Composable
private fun FloatingBallCard(settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    FeatureToggleRow(
        label = stringResource(R.string.settings_floating_ball_enabled),
        subLabel = stringResource(R.string.settings_floating_ball_enabled_sub),
        checked = settings.floatingBallEnabled,
        onCheckedChange = { on -> scope.launch { SettingsStore.setFloatingBallEnabled(context, on) } },
    )
    var floatingBallPermRefresh by remember { mutableStateOf(0) }
    val floatingBallLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(floatingBallLifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) floatingBallPermRefresh++
        }
        floatingBallLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { floatingBallLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val overlayGranted = remember(floatingBallPermRefresh) { Settings.canDrawOverlays(context) }
    if (settings.floatingBallEnabled && !overlayGranted) {
        TextButton(onClick = {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }) {
            Text(
                stringResource(R.string.settings_floating_ball_grant),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
    if (settings.floatingBallEnabled) {
        SettingsDivider()
        SliderRow(
            label = stringResource(R.string.settings_floating_ball_size),
            display = {
                stringResource(
                    R.string.settings_floating_ball_size_value,
                    it.roundToInt(),
                )
            },
            value = settings.floatingBallSize.toFloat(),
            range = SettingsStore.FLOATING_BALL_SIZE_MIN.toFloat()..
                SettingsStore.FLOATING_BALL_SIZE_MAX.toFloat(),
            step = 4f,
        ) { v ->
            scope.launch {
                SettingsStore.setFloatingBallSize(context, v.roundToInt())
            }
        }
    }
}

private const val SETTINGS_CARD_ENTER_MAX = 6

@Composable
private fun Modifier.settingsCardEnter(index: Int): Modifier {
    if (index >= SETTINGS_CARD_ENTER_MAX) return this
    val delayMs = index * 40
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
fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = isDark()
    val style = LocalUiStyle.current
    val neu = style == UiStyle.NEUMORPHIC
    val shape = uiShape(16.dp)
    val softShadow = if (neu) {
        Modifier.neumorphicRaised(shape, rememberNeuShadowStyle(dark), intensity = 0.55f)
    } else {
        Modifier
    }
    Surface(
        shape = shape,
        color = if (neu) AppColors.surface(dark, style) else MaterialTheme.colorScheme.surface,
        border = if (neu) null else BorderStroke(uiBorderWidth(), MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = if (neu) 8.dp else 5.dp)
            .then(softShadow),
    ) {
        Column(Modifier.padding(if (neu) 18.dp else 16.dp), content = content)
    }
}

@Composable
fun FeatureToggleRow(
    label: String,
    subLabel: String? = null,
    help: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .pressScale(interaction, pressedScale = 0.98f)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            SettingLabel(label, keySettingColor(), help = help)
            if (!subLabel.isNullOrEmpty()) SettingSubLabel(subLabel)
        }
        Switch(checked = checked, onCheckedChange = null, colors = appSwitchColors())
    }
}

@Composable
private fun appProgressTrackColor(): Color =
    if (LocalUiStyle.current == UiStyle.NEUMORPHIC) {
        AppColors.surfaceSunken(isDark(), UiStyle.NEUMORPHIC)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }

@Composable
private fun appSwitchColors(): SwitchColors {
    val style = LocalUiStyle.current
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    if (style == UiStyle.NEUMORPHIC) {
        return SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = if (dark) Color(0xFFB9C2D0) else Color.White,
            uncheckedTrackColor = AppColors.surfaceSunken(dark, style),
            uncheckedBorderColor = AppColors.hairline(dark, style),
        )
    }
    return SwitchDefaults.colors()
}


@Composable
private fun PromptCard(settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(settings.customPrompt) }
    Column(Modifier.fillMaxWidth()) {
        SettingLabel(stringResource(R.string.settings_custom_prompt))
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.settings_custom_prompt_label)) },
            minLines = 4,
            maxLines = 8,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        )
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { text = "" }) { Text(stringResource(R.string.settings_custom_prompt_reset)) }
            SkyPrimaryButton(onClick = {
                scope.launch {
                    SettingsStore.setCustomPrompt(context, text)
                    Toast.makeText(context, context.getString(R.string.settings_saved), Toast.LENGTH_SHORT).show()
                }
            }) {
                Text(stringResource(R.string.settings_save))
            }
        }
    }
}


private val THINKING_LEVEL_PRESETS = ThinkingLevels.KNOWN

private fun csvHas(value: String, item: String): Boolean =
    value.split(",", "，").any { it.trim().equals(item, ignoreCase = true) }

private fun toggleCsv(value: String, item: String): String {
    val items = value.split(",", "，")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toMutableList()
    if (items.any { it.equals(item, ignoreCase = true) }) {
        items.removeAll { it.equals(item, ignoreCase = true) }
    } else {
        items.add(item)
    }
    return items.distinctBy { it.lowercase() }.joinToString(",")
}

@Composable
private fun thinkingLevelLabel(level: String): String = when (level) {
    "default" -> stringResource(R.string.chat_thinking_default)
    "none" -> stringResource(R.string.chat_thinking_none)
    "low" -> stringResource(R.string.chat_thinking_low)
    "medium" -> stringResource(R.string.chat_thinking_medium)
    "high" -> stringResource(R.string.chat_thinking_high)
    "xhigh" -> stringResource(R.string.chat_thinking_xhigh)
    "adaptive" -> stringResource(R.string.chat_thinking_adaptive)
    "extended" -> stringResource(R.string.chat_thinking_extended)
    "max" -> stringResource(R.string.chat_thinking_max)
    else -> level
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThinkingLevelsEditor(
    levels: String,
    onLevelsChange: (String) -> Unit,
    enabled: Boolean = true,
    hintRes: Int = R.string.settings_model_thinking_levels_hint,
) {
    OutlinedTextField(
        value = levels,
        onValueChange = onLevelsChange,
        label = { Text(stringResource(R.string.settings_model_thinking_levels)) },
        supportingText = { Text(stringResource(hintRes)) },
        singleLine = true,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    )
    Spacer(Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        THINKING_LEVEL_PRESETS.forEach { level ->
            FilterChip(
                selected = csvHas(levels, level),
                onClick = { onLevelsChange(toggleCsv(levels, level)) },
                enabled = enabled,
                label = {
                    Text(
                        thinkingLevelLabel(level),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
            )
        }
    }
}

@Composable
private fun SettingsDropdown(
    label: String,
    displayText: String,
    options: List<Pair<String, String>>,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    menuMaxHeight: Dp? = null,
    supportingText: (@Composable () -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
                shape = uiShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        displayText,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = if (menuMaxHeight != null) Modifier.heightIn(max = menuMaxHeight) else Modifier,
            ) {
                options.forEach { (value, text) ->
                    DropdownMenuItem(
                        text = { Text(text) },
                        onClick = {
                            expanded = false
                            onValueChange(value)
                        },
                    )
                }
            }
        }
        supportingText?.let {
            Spacer(Modifier.height(4.dp))
            it()
        }
    }
}

private fun providerFetchErrorText(
    context: Context,
    failure: ProviderModelsClient.Result.Failure,
): String = when (failure.kind) {
    ProviderModelsClient.Result.Kind.INVALID_URL ->
        context.getString(R.string.settings_custom_api_error_url)
    ProviderModelsClient.Result.Kind.INVALID_KEY ->
        context.getString(R.string.settings_custom_api_error_key)
    ProviderModelsClient.Result.Kind.EMPTY_KEY ->
        context.getString(R.string.settings_custom_api_error_empty_key)
    ProviderModelsClient.Result.Kind.TIMEOUT ->
        context.getString(R.string.settings_custom_api_error_timeout)
    ProviderModelsClient.Result.Kind.DNS ->
        context.getString(R.string.settings_custom_api_error_dns)
    ProviderModelsClient.Result.Kind.CONNECTION ->
        context.getString(R.string.settings_custom_api_error_connection)
    ProviderModelsClient.Result.Kind.TLS ->
        context.getString(R.string.settings_custom_api_error_tls)
    ProviderModelsClient.Result.Kind.NETWORK ->
        context.getString(R.string.settings_custom_api_error_network)
    ProviderModelsClient.Result.Kind.AUTH ->
        context.getString(R.string.settings_custom_api_error_auth, failure.status)
    ProviderModelsClient.Result.Kind.NOT_FOUND ->
        context.getString(R.string.settings_custom_api_error_not_found)
    ProviderModelsClient.Result.Kind.RATE_LIMIT ->
        context.getString(R.string.settings_custom_api_error_rate_limit)
    ProviderModelsClient.Result.Kind.SERVER ->
        context.getString(R.string.settings_custom_api_error_server, failure.status)
    ProviderModelsClient.Result.Kind.HTTP -> context.getString(
        R.string.settings_custom_api_error_http,
        failure.status,
        failure.detail.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty(),
    )
    ProviderModelsClient.Result.Kind.INVALID_RESPONSE ->
        context.getString(R.string.settings_custom_api_error_invalid)
    ProviderModelsClient.Result.Kind.EMPTY ->
        context.getString(R.string.settings_custom_api_error_empty)
}

private data class ProviderImportTarget(
    val provider: CustomProvider,
    val models: List<ProviderModel>,
)

private data class ConnectionFeedback(val ok: Boolean, val message: String)

private fun categoryRank(category: String?): Int = when (category) {
    ModelCategory.CHAT -> 0
    ModelCategory.IMAGE -> 1
    ModelCategory.VIDEO -> 2
    ModelCategory.TTS -> 3
    ModelCategory.SMART -> 4
    else -> 9
}

@Composable
private fun CustomApiPage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val providers by CustomProviders.providers.collectAsState()
    val allModels by CustomModels.models.collectAsState()
    val settingsFlow = remember(context) { SettingsStore.settingsFlow(context) }
    val settings by settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
    val selectedModel = remember(allModels, settings.selectedModelId) {
        allModels.firstOrNull { it.modelKey == settings.selectedModelId }
    }
    var formOpen by remember { mutableStateOf(false) }
    var formInitial by remember { mutableStateOf<CustomProvider?>(null) }
    var formPreset by remember { mutableStateOf<ProviderPreset?>(null) }
    var detailId by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<CustomProvider?>(null) }
    var importing by remember { mutableStateOf<ProviderImportTarget?>(null) }
    var fetchingIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    fun openAdd(preset: ProviderPreset? = null) {
        formInitial = null
        formPreset = preset
        formOpen = true
    }

    fun setDefault(entry: RemoteModelEntry) {
        scope.launch {
            SettingsStore.setSelectedModelId(context, entry.modelKey)
            toast(context.getString(R.string.settings_custom_api_default_set))
        }
    }

    fun fetchAndPick(provider: CustomProvider) {
        if (provider.id in fetchingIds) return
        fetchingIds = fetchingIds + provider.id
        scope.launch {
            when (val result = ProviderModelsClient.fetch(provider)) {
                is ProviderModelsClient.Result.Success -> {
                    fetchingIds = fetchingIds - provider.id
                    detailId = null
                    importing = ProviderImportTarget(provider = provider, models = result.models)
                }
                is ProviderModelsClient.Result.Failure -> {
                    fetchingIds = fetchingIds - provider.id
                    toast(
                        context.getString(
                            R.string.settings_custom_api_fetch_failed_detail,
                            providerFetchErrorText(context, result),
                        )
                    )
                }
            }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        SettingsCard(modifier = Modifier.settingsCardEnter(0)) {
            CustomApiHeroCard(
                providersCount = providers.size,
                modelsCount = allModels.size,
                selectedModel = selectedModel,
                onAdd = { openAdd() },
                onPickPreset = { openAdd(it) },
            )
        }
        if (providers.isNotEmpty()) {
            SectionHeader(stringResource(R.string.settings_custom_api_section_providers))
            SettingsCard(modifier = Modifier.settingsCardEnter(1)) {
                providers.forEach { provider ->
                    ProviderListRow(
                        provider = provider,
                        modelCount = allModels.count { it.providerId == provider.id },
                        fetching = provider.id in fetchingIds,
                        onClick = { detailId = provider.id },
                        onFetch = { fetchAndPick(provider) },
                    )
                    SettingsDivider()
                }
                Spacer(Modifier.height(2.dp))
                SkyPrimaryButton(onClick = { openAdd() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.settings_custom_api_add))
                }
            }
        }
        SectionHeader(stringResource(R.string.settings_custom_api_section_manual))
        SettingsCard(modifier = Modifier.settingsCardEnter(if (providers.isEmpty()) 1 else 2)) {
            CustomModelsCard(
                selectedModelId = settings.selectedModelId,
                onSetDefault = { setDefault(it) },
            )
        }
    }

    if (formOpen) {
        ProviderFormDialog(
            initial = formInitial,
            initialPreset = formPreset,
            onDismiss = {
                formOpen = false
                formInitial = null
                formPreset = null
            },
            onSavedNeedsImport = { provider, models ->
                formOpen = false
                formInitial = null
                formPreset = null
                importing = ProviderImportTarget(provider = provider, models = models)
            },
        )
    }
    detailId?.let { id ->
        val provider = providers.firstOrNull { it.id == id }
        if (provider != null) {
            ProviderDetailDialog(
                provider = provider,
                models = allModels.filter { it.providerId == provider.id },
                selectedModelId = settings.selectedModelId,
                fetching = provider.id in fetchingIds,
                onFetch = { fetchAndPick(provider) },
                onEdit = {
                    detailId = null
                    formInitial = provider
                    formPreset = null
                    formOpen = true
                },
                onRequestDelete = {
                    detailId = null
                    deleting = provider
                },
                onSetDefault = { setDefault(it) },
                onDismiss = { detailId = null },
            )
        }
    }
    importing?.let { target ->
        ModelImportDialog(
            target = target,
            existingModels = allModels.filter { it.providerId == target.provider.id },
            onDismiss = { importing = null },
            onImport = { selectedIds ->
                val built = ProviderModelImport.build(
                    provider = target.provider,
                    models = target.models,
                    existing = CustomModels.models.value,
                    selectedIds = selectedIds,
                )
                if (built.entries.isEmpty()) {
                    toast(context.getString(R.string.settings_custom_api_no_usable))
                    false
                } else if (CustomModels.replaceProviderModels(target.provider.id, built.entries)) {
                    toast(
                        if (built.skipped > 0) {
                            context.getString(
                                R.string.settings_custom_api_import_done_skipped,
                                built.entries.size,
                                built.skipped,
                            )
                        } else {
                            context.getString(R.string.settings_custom_api_import_done, built.entries.size)
                        }
                    )
                    importing = null
                    true
                } else {
                    toast(context.getString(R.string.settings_model_save_failed))
                    false
                }
            },
        )
    }
    deleting?.let { target ->
        val count = allModels.count { it.providerId == target.id }
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.settings_custom_api_delete_title, target.name)) },
            text = { Text(stringResource(R.string.settings_custom_api_delete_confirm, count)) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val modelsRemoved = CustomModels.removeByProvider(target.id)
                        val providerRemoved = modelsRemoved && CustomProviders.remove(target.id)
                        if (!providerRemoved) {
                            toast(context.getString(R.string.settings_model_save_failed))
                        }
                        deleting = null
                    }
                }) {
                    Text(
                        stringResource(R.string.settings_custom_api_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }
}

@Composable
private fun CustomApiHeroCard(
    providersCount: Int,
    modelsCount: Int,
    selectedModel: RemoteModelEntry?,
    onAdd: () -> Unit,
    onPickPreset: (ProviderPreset) -> Unit,
) {
    val configured = providersCount > 0
    val quickIds = listOf("deepseek", "openai", "siliconflow", "openrouter", "qwen", "anthropic", "gemini", "ollama")
    val quickPresets = remember { quickIds.mapNotNull { ProviderPresets.find(it) } }
    val selectedCategory = selectedModel?.let { ModelCategoryLabel(it.category) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(uiShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "API",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(
                            if (configured) R.string.settings_custom_api_hero_title_ready
                            else R.string.settings_custom_api_hero_title_empty
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = settingsTextColor(),
                    )
                    Spacer(Modifier.width(8.dp))
                    ProviderPill(
                        text = stringResource(
                            if (configured) R.string.settings_custom_api_hero_status_ready
                            else R.string.settings_custom_api_hero_status_empty
                        ),
                        ok = configured,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(
                        if (configured) R.string.settings_custom_api_hero_desc_ready
                        else R.string.settings_custom_api_hero_desc_empty
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        if (configured) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeroStatTile(
                    modifier = Modifier.weight(1f),
                    value = providersCount.toString(),
                    label = stringResource(R.string.settings_custom_api_stat_providers),
                )
                HeroStatTile(
                    modifier = Modifier.weight(1f),
                    value = modelsCount.toString(),
                    label = stringResource(R.string.settings_custom_api_stat_models),
                )
            }
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = uiShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        text = if (selectedModel != null) {
                            stringResource(R.string.settings_custom_api_hero_current, selectedModel.name)
                        } else {
                            stringResource(R.string.settings_custom_api_hero_current_none)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (selectedModel != null) {
                            settingsTextColor()
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (selectedModel != null) {
                        Text(
                            buildString {
                                if (selectedModel.provider.isNotBlank()) {
                                    append(selectedModel.provider).append(" · ")
                                }
                                append(selectedCategory.orEmpty())
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            Text(
                stringResource(R.string.settings_custom_api_hero_quick),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickPresets.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = { onPickPreset(preset) },
                        label = {
                            Text(preset.label, style = MaterialTheme.typography.labelMedium)
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        SkyPrimaryButton(
            onClick = onAdd,
            modifier = Modifier.fillMaxWidth(),
            leadingMark = false,
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.settings_custom_api_add))
        }
    }
}

@Composable
private fun HeroStatTile(modifier: Modifier, value: String, label: String) {
    Column(
        modifier
            .clip(uiShape(12.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProviderBadge(name: String) {
    val letter = name.trim().take(1).uppercase().ifBlank { "A" }
    Box(
        Modifier
            .size(38.dp)
            .clip(uiShape(12.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            letter,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun ProviderPill(text: String, ok: Boolean) {
    val color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(shape = uiShape(6.dp), color = color.copy(alpha = 0.10f)) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun FeedbackBanner(ok: Boolean, text: String, modifier: Modifier = Modifier) {
    val tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    Row(
        modifier
            .fillMaxWidth()
            .clip(uiShape(10.dp))
            .background(tint.copy(alpha = 0.09f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            if (ok) Icons.Filled.Check else Icons.Filled.Warning,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = tint)
    }
}

@Composable
private fun ProviderListRow(
    provider: CustomProvider,
    modelCount: Int,
    fetching: Boolean,
    onClick: () -> Unit,
    onFetch: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(uiShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProviderBadge(provider.name)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    provider.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                ProviderPill(
                    text = stringResource(
                        if (provider.key.isNotBlank()) R.string.settings_custom_api_key_set
                        else R.string.settings_custom_api_key_unset
                    ),
                    ok = provider.key.isNotBlank(),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                provider.baseUrl,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    fetching -> stringResource(R.string.settings_custom_api_fetching)
                    modelCount > 0 -> stringResource(R.string.settings_custom_api_models_label, modelCount)
                    else -> stringResource(R.string.settings_custom_api_models_none)
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (modelCount > 0 || fetching) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
            )
        }
        IconButton(onClick = onFetch, enabled = !fetching) {
            Icon(
                Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.settings_custom_api_fetch_models),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ProviderFormDialog(
    initial: CustomProvider?,
    initialPreset: ProviderPreset?,
    onDismiss: () -> Unit,
    onSavedNeedsImport: (CustomProvider, List<ProviderModel>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val startPreset = remember(initial?.id) {
        initialPreset ?: initial?.let { ProviderPresets.findByBaseUrl(it.baseUrl) }
    }
    val providerId = remember(initial?.id) { initial?.id ?: CustomProviders.newId() }
    var selectedPresetId by remember(initial?.id) { mutableStateOf(startPreset?.id) }
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: startPreset?.label.orEmpty()) }
    var baseUrl by remember(initial?.id) { mutableStateOf(initial?.baseUrl ?: startPreset?.baseUrl.orEmpty()) }
    var key by remember(initial?.id) { mutableStateOf(initial?.key.orEmpty()) }
    var apiType by remember(initial?.id) {
        mutableStateOf(initial?.apiType?.ifBlank { "openai" } ?: startPreset?.apiType ?: "openai")
    }
    var keyVisible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testFeedback by remember(initial?.id) { mutableStateOf<ConnectionFeedback?>(null) }
    var saveFailed by remember { mutableStateOf(false) }
    var fetchError by remember { mutableStateOf<String?>(null) }

    val urlResult = ModelEndpointPolicy.checkBaseUrl(baseUrl, ModelEndpointPolicy.Source.CUSTOM)
    val urlInvalidReason = (urlResult as? ModelEndpointPolicy.UrlResult.Invalid)?.reason
    val keyInvalid = ModelEndpointPolicy.sanitizeKey(key, ModelEndpointPolicy.Source.CUSTOM) == null
    val valid = name.isNotBlank() && urlResult is ModelEndpointPolicy.UrlResult.Valid && !keyInvalid
    val canTest = urlResult is ModelEndpointPolicy.UrlResult.Valid && !keyInvalid && !busy && !testing
    val customOption = stringResource(R.string.settings_custom_option)
    val apiTypeKnown = setOf("openai", "anthropic", "gemini")
    val apiTypeOptions = listOf(
        "openai" to stringResource(R.string.settings_model_api_type_openai),
        "anthropic" to stringResource(R.string.settings_model_api_type_anthropic),
        "gemini" to stringResource(R.string.settings_model_api_type_gemini),
        "" to customOption,
    )
    val apiTypeDisplay = apiTypeOptions.firstOrNull {
        it.first == apiType.lowercase()
    }?.second ?: customOption
    val currentPreset = selectedPresetId?.let { ProviderPresets.find(it) }

    fun applyPreset(preset: ProviderPreset?) {
        selectedPresetId = preset?.id
        if (preset != null) {
            name = preset.label
            baseUrl = preset.baseUrl
            apiType = preset.apiType
        }
        testFeedback = null
        fetchError = null
        saveFailed = false
    }

    fun buildProvider(): CustomProvider {
        val normalized = (urlResult as ModelEndpointPolicy.UrlResult.Valid).normalized
        return CustomProvider(
            id = providerId,
            name = name.trim(),
            baseUrl = normalized,
            key = key.trim(),
            apiType = apiType.trim().lowercase().ifBlank { "openai" },
            contextLength = 0,
            outputLength = 0,
            thinkingLevels = emptyList(),
            reasoningMode = "auto",
        )
    }

    fun runTest() {
        if (!canTest) return
        val temp = buildProvider().copy(name = name.trim().ifBlank { "test" })
        scope.launch {
            testing = true
            testFeedback = null
            when (val result = ProviderModelsClient.test(temp)) {
                is ProviderModelsClient.Result.Success -> {
                    testFeedback = ConnectionFeedback(
                        ok = true,
                        message = context.getString(R.string.settings_custom_api_test_ok, result.models.size),
                    )
                }
                is ProviderModelsClient.Result.Failure -> {
                    testFeedback = ConnectionFeedback(
                        ok = false,
                        message = context.getString(
                            R.string.settings_custom_api_test_failed,
                            providerFetchErrorText(context, result),
                        ),
                    )
                }
            }
            testing = false
        }
    }

    fun commit() {
        if (!valid || busy) return
        val provider = buildProvider()
        scope.launch {
            busy = true
            saveFailed = false
            fetchError = null
            testFeedback = null
            val saved = CustomProviders.save(provider)
            if (!saved) {
                saveFailed = true
                busy = false
                return@launch
            }
            if (initial != null) {
                val updated = CustomModels.models.value
                    .filter { it.providerId == provider.id }
                    .map {
                        it.copy(
                            provider = provider.name,
                            baseUrl = provider.baseUrl,
                            key = provider.key,
                            apiType = provider.apiType,
                            tags = emptyList(),
                            dailyMinutes = 0,
                            weeklyMinutes = 0,
                            monthlyMinutes = 0,
                            usageResetAt = "",
                        )
                    }
                if (updated.isNotEmpty() && !CustomModels.saveAll(updated)) {
                    saveFailed = true
                    busy = false
                    return@launch
                }
            }
            when (val result = ProviderModelsClient.fetch(provider)) {
                is ProviderModelsClient.Result.Success -> {
                    busy = false
                    onSavedNeedsImport(provider, result.models)
                }
                is ProviderModelsClient.Result.Failure -> {
                    busy = false
                    fetchError = context.getString(
                        R.string.settings_custom_api_saved_fetch_failed,
                        providerFetchErrorText(context, result),
                    )
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(
                stringResource(
                    if (initial == null) R.string.settings_custom_api_add_title
                    else R.string.settings_custom_api_edit_title
                )
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.settings_custom_api_preset),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedPresetId == null,
                        onClick = { applyPreset(null) },
                        enabled = !busy && !testing,
                        label = {
                            Text(customOption, style = MaterialTheme.typography.labelMedium)
                        },
                    )
                    ProviderPresets.all.forEach { preset ->
                        FilterChip(
                            selected = selectedPresetId == preset.id,
                            onClick = { applyPreset(preset) },
                            enabled = !busy && !testing,
                            label = {
                                Text(preset.label, style = MaterialTheme.typography.labelMedium)
                            },
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.settings_custom_api_preset_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        selectedPresetId = null
                        saveFailed = false
                        testFeedback = null
                    },
                    label = { Text(stringResource(R.string.settings_custom_api_name)) },
                    supportingText = { Text(stringResource(R.string.settings_custom_api_name_hint)) },
                    singleLine = true,
                    enabled = !busy && !testing,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        selectedPresetId = null
                        saveFailed = false
                        fetchError = null
                        testFeedback = null
                    },
                    label = { Text(stringResource(R.string.settings_model_base_url)) },
                    isError = baseUrl.isNotBlank() && urlInvalidReason != null,
                    supportingText = {
                        val reason = urlInvalidReason
                        if (baseUrl.isNotBlank() && reason != null) {
                            Text(modelUrlErrorText(reason), color = MaterialTheme.colorScheme.error)
                        } else {
                            Text(stringResource(R.string.settings_model_base_url_hint))
                        }
                    },
                    singleLine = true,
                    enabled = !busy && !testing,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                Spacer(Modifier.height(8.dp))
                SettingsDropdown(
                    label = stringResource(R.string.settings_model_api_type),
                    displayText = apiTypeDisplay,
                    options = apiTypeOptions,
                    enabled = !busy && !testing,
                    onValueChange = {
                        apiType = it
                        selectedPresetId = null
                        testFeedback = null
                    },
                )
                if (apiType.lowercase() !in apiTypeKnown) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = apiType,
                        onValueChange = { apiType = it; testFeedback = null },
                        label = { Text(stringResource(R.string.settings_model_api_type_custom)) },
                        supportingText = {
                            Text(stringResource(R.string.settings_model_api_type_custom_hint))
                        },
                        singleLine = true,
                        enabled = !busy && !testing,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it; saveFailed = false; fetchError = null; testFeedback = null },
                    label = { Text(stringResource(R.string.settings_model_key)) },
                    isError = keyInvalid,
                    supportingText = {
                        when {
                            keyInvalid -> Text(
                                stringResource(R.string.settings_model_key_invalid),
                                color = MaterialTheme.colorScheme.error,
                            )
                            currentPreset?.local == true && key.isBlank() -> Text(
                                stringResource(R.string.settings_custom_api_local_key_hint)
                            )
                            else -> Text(stringResource(R.string.settings_custom_api_key_hint))
                        }
                    },
                    singleLine = true,
                    enabled = !busy && !testing,
                    visualTransformation = if (keyVisible) VisualTransformation.None
                    else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { keyVisible = !keyVisible }) {
                            Text(
                                stringResource(
                                    if (keyVisible) R.string.settings_custom_api_key_hide
                                    else R.string.settings_custom_api_key_show
                                )
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.settings_custom_api_connection_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { runTest() },
                    enabled = canTest,
                    modifier = Modifier.fillMaxWidth(),
                    shape = uiShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    if (testing) {
                        Text(stringResource(R.string.settings_custom_api_testing))
                    } else {
                        Text(stringResource(R.string.settings_custom_api_test_connection))
                    }
                }
                testFeedback?.let { feedback ->
                    Spacer(Modifier.height(8.dp))
                    FeedbackBanner(ok = feedback.ok, text = feedback.message)
                }
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        Modifier.fillMaxWidth(),
                        trackColor = appProgressTrackColor(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.settings_custom_api_fetching),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                fetchError?.let { errorText ->
                    Spacer(Modifier.height(10.dp))
                    FeedbackBanner(ok = false, text = errorText)
                }
                if (saveFailed) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.settings_custom_api_save_failed),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid && !busy && !testing,
                onClick = { commit() },
            ) {
                Text(
                    when {
                        busy -> stringResource(R.string.settings_custom_api_fetching)
                        fetchError != null -> stringResource(R.string.settings_custom_api_fetch_retry)
                        else -> stringResource(R.string.settings_save)
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(
                    stringResource(
                        if (fetchError != null) R.string.settings_custom_api_done
                        else R.string.settings_cancel
                    )
                )
            }
        },
    )
}

@Composable
private fun ModelImportDialog(
    target: ProviderImportTarget,
    existingModels: List<RemoteModelEntry>,
    onDismiss: () -> Unit,
    onImport: suspend (Set<String>) -> Boolean,
) {
    val scope = rememberCoroutineScope()
    var importing by remember(target) { mutableStateOf(false) }
    val provider = target.provider
    val models = remember(target) {
        target.models.sortedWith(
            compareBy<ProviderModel>(
                { categoryRank(ProviderModelCapabilities.category(it.id)) },
                { it.id.lowercase() },
            )
        )
    }
    val existingIds = remember(existingModels) { existingModels.map { it.upstreamModelId }.toSet() }
    val supportedIds = remember(models) {
        models.filter { ProviderModelCapabilities.category(it.id) != null }.map { it.id }.toSet()
    }
    val chatIds = remember(models) {
        models.filter { ProviderModelCapabilities.category(it.id) == ModelCategory.CHAT }.map { it.id }.toSet()
    }
    var query by remember(target) { mutableStateOf("") }
    var selected by remember(target) {
        mutableStateOf(
            if (existingModels.isNotEmpty()) existingIds.intersect(supportedIds) else supportedIds
        )
    }
    val filtered = remember(models, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            models
        } else {
            models.filter {
                it.id.contains(q, ignoreCase = true) || it.displayName.contains(q, ignoreCase = true)
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(R.string.settings_custom_api_import_title))
                Spacer(Modifier.height(2.dp))
                Text(
                    provider.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.settings_custom_api_import_desc, models.size, selected.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            stringResource(R.string.settings_custom_api_import_search),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    singleLine = true,
                    shape = uiShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    TextButton(
                        onClick = { selected = selected + supportedIds },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            stringResource(R.string.settings_custom_api_import_select_all),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    TextButton(
                        onClick = { selected = chatIds },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            stringResource(R.string.settings_custom_api_import_select_chat),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    TextButton(
                        onClick = { selected = emptySet() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            stringResource(R.string.settings_custom_api_import_clear),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                if (filtered.isEmpty()) {
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 120.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(R.string.settings_custom_api_import_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                        items(filtered, key = { it.id }) { model ->
                            val category = ProviderModelCapabilities.category(model.id)
                            val supported = category != null
                            val checked = supported && model.id in selected
                            val categoryLabel = if (supported) {
                                ModelCategoryLabel(category.orEmpty())
                            } else {
                                stringResource(R.string.settings_custom_api_import_unsupported)
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(uiShape(10.dp))
                                    .clickable(enabled = supported) {
                                        selected = if (model.id in selected) {
                                            selected - model.id
                                        } else {
                                            selected + model.id
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { on ->
                                        if (supported) {
                                            selected = if (on) selected + model.id else selected - model.id
                                        }
                                    },
                                    enabled = supported,
                                )
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            model.displayName.ifBlank { model.id },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (model.id in existingIds) {
                                            Spacer(Modifier.width(6.dp))
                                            ProviderPill(
                                                stringResource(R.string.settings_custom_api_import_existing),
                                                ok = true,
                                            )
                                        }
                                    }
                                    Text(
                                        text = "$categoryLabel · ${model.id}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (supported) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            SettingsDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (importing) return@TextButton
                    importing = true
                    scope.launch {
                        val ok = onImport(selected)
                        if (!ok) importing = false
                    }
                },
                enabled = selected.isNotEmpty() && !importing,
            ) {
                Text(
                    if (importing) {
                        stringResource(R.string.settings_custom_api_fetching)
                    } else {
                        stringResource(R.string.settings_custom_api_import_confirm, selected.size)
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !importing) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
private fun ProviderDetailDialog(
    provider: CustomProvider,
    models: List<RemoteModelEntry>,
    selectedModelId: String,
    fetching: Boolean,
    onFetch: () -> Unit,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit,
    onSetDefault: (RemoteModelEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var editingModel by remember(provider.id) { mutableStateOf<RemoteModelEntry?>(null) }
    var removing by remember(provider.id) { mutableStateOf<RemoteModelEntry?>(null) }
    val protocolLabel = apiTypeLabel(provider.apiType)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                provider.name,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column {
                Surface(
                    shape = uiShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                provider.baseUrl,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(6.dp))
                            ProviderPill(
                                text = stringResource(
                                    if (provider.key.isNotBlank()) R.string.settings_custom_api_key_set
                                    else R.string.settings_custom_api_key_unset
                                ),
                                ok = provider.key.isNotBlank(),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ProviderPill(text = protocolLabel, ok = false)
                            ProviderPill(
                                text = stringResource(R.string.settings_custom_api_models_label, models.size),
                                ok = models.isNotEmpty(),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    OutlinedButton(
                        onClick = onFetch,
                        enabled = !fetching,
                        modifier = Modifier.weight(1f),
                        shape = uiShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.settings_custom_api_fetch_models))
                    }
                    IconButton(onClick = onEdit, enabled = !fetching) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = stringResource(R.string.settings_custom_api_edit_connection),
                        )
                    }
                    IconButton(onClick = onRequestDelete, enabled = !fetching) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.settings_custom_api_delete),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (fetching) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        Modifier.fillMaxWidth(),
                        trackColor = appProgressTrackColor(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.settings_custom_api_fetching),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.settings_custom_api_detail_models, models.size),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                if (models.isEmpty()) {
                    if (!fetching) {
                        Text(
                            stringResource(R.string.settings_custom_api_no_models_empty_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                        items(models, key = { it.id }) { model ->
                            ProviderModelRow(
                                model = model,
                                isCurrent = model.modelKey == selectedModelId,
                                onClick = { editingModel = model },
                                onSetDefault = { onSetDefault(model) },
                                onRemove = { removing = model },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_custom_api_done))
            }
        },
    )
    editingModel?.let { entry ->
        ModelFormDialog(
            initial = entry,
            onDismiss = { editingModel = null },
            onSave = { CustomModels.save(it) },
        )
    }
    removing?.let { entry ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = {
                Text(stringResource(R.string.settings_custom_api_model_remove_title, entry.name))
            },
            text = { Text(stringResource(R.string.settings_custom_api_model_remove_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { CustomModels.remove(entry.id) }
                    removing = null
                }) {
                    Text(
                        stringResource(R.string.settings_custom_api_model_remove),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { removing = null }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }
}

@Composable
private fun apiTypeLabel(type: String): String = when (type.trim().lowercase()) {
    "openai" -> stringResource(R.string.settings_model_api_type_openai)
    "anthropic" -> stringResource(R.string.settings_model_api_type_anthropic)
    "gemini" -> stringResource(R.string.settings_model_api_type_gemini)
    else -> type.trim().ifBlank { stringResource(R.string.settings_custom_option) }
}

@Composable
private fun ProviderModelRow(
    model: RemoteModelEntry,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onSetDefault: () -> Unit,
    onRemove: () -> Unit,
) {
    val categoryLabel = ModelCategoryLabel(model.category)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(uiShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    model.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isCurrent) {
                    Spacer(Modifier.width(6.dp))
                    ProviderPill(
                        text = stringResource(R.string.settings_custom_api_default_badge),
                        ok = true,
                    )
                }
            }
            Text(
                buildString {
                    append(categoryLabel)
                    append(" · ").append(model.upstreamModelId)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onSetDefault, enabled = !isCurrent) {
            Icon(
                Icons.Filled.Check,
                contentDescription = stringResource(R.string.settings_custom_api_set_default),
                modifier = Modifier.size(18.dp),
                tint = if (isCurrent) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                },
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = stringResource(R.string.settings_custom_api_model_remove),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
    SettingsDivider()
}

@Composable
private fun CustomModelsCard(
    selectedModelId: String,
    onSetDefault: (RemoteModelEntry) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val allModels by CustomModels.models.collectAsState()
    val models = remember(allModels) { allModels.filter { it.providerId.isBlank() } }
    var formAdd by remember { mutableStateOf(false) }
    var formEdit by remember { mutableStateOf<RemoteModelEntry?>(null) }
    var deleting by remember { mutableStateOf<RemoteModelEntry?>(null) }
    Column(Modifier.fillMaxWidth()) {
        SettingLabel(stringResource(R.string.settings_custom_models))
        SettingSubLabel(stringResource(R.string.settings_custom_models_desc))
        Spacer(Modifier.height(10.dp))
        if (models.isEmpty()) {
            Surface(
                shape = uiShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.05f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                    Text(
                        stringResource(R.string.settings_custom_models_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = settingsTextColor(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.settings_custom_api_manual_empty_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        } else {
            models.forEach { m ->
                ProviderModelRow(
                    model = m,
                    isCurrent = m.modelKey == selectedModelId,
                    onClick = { formEdit = m },
                    onSetDefault = { onSetDefault(m) },
                    onRemove = { deleting = m },
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        SkyPrimaryButton(
            onClick = { formAdd = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.settings_model_add))
        }
    }
    if (formAdd || formEdit != null) {
        ModelFormDialog(
            initial = if (formAdd) null else formEdit,
            onDismiss = { formAdd = false; formEdit = null },
            onSave = { entry -> CustomModels.save(entry) },
        )
    }
    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.settings_model_delete_title, target.name)) },
            text = { Text(stringResource(R.string.settings_model_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { CustomModels.remove(target.id) }
                    deleting = null
                }) {
                    Text(
                        stringResource(R.string.settings_model_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }
}

@Composable
private fun ModelFormDialog(
    initial: RemoteModelEntry?,
    onDismiss: () -> Unit,
    onSave: suspend (RemoteModelEntry) -> Boolean,
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: "") }
    var model by remember { mutableStateOf(initial?.upstreamModelId ?: "") }
    var key by remember { mutableStateOf(initial?.key ?: "") }
    var apiType by remember { mutableStateOf(initial?.apiType?.ifBlank { "openai" } ?: "openai") }
    var context by remember { mutableStateOf(initial?.contextLength?.takeIf { it > 0 }?.toString() ?: "") }
    var output by remember { mutableStateOf(initial?.outputLength?.takeIf { it > 0 }?.toString() ?: "") }
    var levels by remember { mutableStateOf(initial?.thinkingLevels?.joinToString(",") ?: "") }
    var reasoningMode by remember {
        mutableStateOf(initial?.reasoningMode?.ifBlank { "auto" } ?: "auto")
    }
    var imageInput by remember { mutableStateOf(initial?.imageInput ?: false) }
    var tools by remember { mutableStateOf(initial?.tools ?: true) }
    var keyVisible by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    val urlResult = ModelEndpointPolicy.checkBaseUrl(baseUrl, ModelEndpointPolicy.Source.CUSTOM)
    val urlInvalidReason = (urlResult as? ModelEndpointPolicy.UrlResult.Invalid)?.reason
    val keyInvalid = ModelEndpointPolicy.sanitizeKey(key, ModelEndpointPolicy.Source.CUSTOM) == null
    val valid = name.isNotBlank() && model.isNotBlank() &&
        urlResult is ModelEndpointPolicy.UrlResult.Valid && !keyInvalid
    val customOption = stringResource(R.string.settings_custom_option)
    val apiTypeKnown = setOf("openai", "anthropic", "gemini")
    val apiTypeOptions = listOf(
        "openai" to stringResource(R.string.settings_model_api_type_openai),
        "anthropic" to stringResource(R.string.settings_model_api_type_anthropic),
        "gemini" to stringResource(R.string.settings_model_api_type_gemini),
        "" to customOption,
    )
    val apiTypeDisplay = apiTypeOptions.firstOrNull {
        it.first == apiType.lowercase()
    }?.second ?: customOption
    val reasoningKnown = setOf("auto", "effort", "thinking")
    val reasoningOptions = listOf(
        "auto" to stringResource(R.string.settings_model_reasoning_auto),
        "effort" to stringResource(R.string.settings_model_reasoning_effort),
        "thinking" to stringResource(R.string.settings_model_reasoning_thinking),
        "" to customOption,
    )
    val reasoningDisplay = reasoningOptions.firstOrNull {
        it.first == reasoningMode.lowercase()
    }?.second ?: customOption
    val autoText = stringResource(R.string.settings_model_value_auto)
    val contextPresets = listOf(
        autoText to "0",
        "32K" to "32768",
        "128K" to "128000",
        "200K" to "200000",
        "256K" to "256000",
        "1M" to "1048576",
    )
    val outputPresets = listOf(
        autoText to "0",
        "4K" to "4096",
        "8K" to "8192",
        "16K" to "16384",
        "32K" to "32768",
        "64K" to "65536",
        "128K" to "131072",
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initial == null) R.string.settings_model_add_title
                    else R.string.settings_model_edit_title
                )
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ModelFormSectionTitle(stringResource(R.string.settings_model_section_basic))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.settings_model_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it; saveFailed = false },
                    label = { Text(stringResource(R.string.settings_model_base_url)) },
                    isError = baseUrl.isNotBlank() && urlInvalidReason != null,
                    supportingText = {
                        val reason = urlInvalidReason
                        if (baseUrl.isNotBlank() && reason != null) {
                            Text(modelUrlErrorText(reason), color = MaterialTheme.colorScheme.error)
                        } else {
                            Text(stringResource(R.string.settings_model_base_url_hint))
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text(stringResource(R.string.settings_model_slug)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it; saveFailed = false },
                    label = { Text(stringResource(R.string.settings_model_key)) },
                    isError = keyInvalid,
                    supportingText = if (keyInvalid) {
                        {
                            Text(
                                stringResource(R.string.settings_model_key_invalid),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    visualTransformation = if (keyVisible) VisualTransformation.None
                    else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { keyVisible = !keyVisible }) {
                            Text(
                                stringResource(
                                    if (keyVisible) R.string.settings_model_key_hide
                                    else R.string.settings_model_key_show
                                )
                            )
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
                SettingsDropdown(
                    label = stringResource(R.string.settings_model_api_type),
                    displayText = apiTypeDisplay,
                    options = apiTypeOptions,
                    onValueChange = { apiType = it },
                )
                if (apiType.lowercase() !in apiTypeKnown) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = apiType,
                        onValueChange = { apiType = it },
                        label = { Text(stringResource(R.string.settings_model_api_type_custom)) },
                        supportingText = {
                            Text(stringResource(R.string.settings_model_api_type_custom_hint))
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                ModelFormSectionTitle(stringResource(R.string.settings_model_section_params))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = context,
                        onValueChange = { context = it },
                        label = { Text(stringResource(R.string.settings_model_context)) },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    )
                    OutlinedTextField(
                        value = output,
                        onValueChange = { output = it },
                        label = { Text(stringResource(R.string.settings_model_output)) },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.settings_model_context_presets),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    contextPresets.forEach { (label, value) ->
                        FilterChip(
                            selected = if (value == "0") {
                                context.isBlank() || context.trim() == "0"
                            } else {
                                context.trim() == value
                            },
                            onClick = { context = if (value == "0") "" else value },
                            label = { Text(label) },
                        )
                    }
                }
                Text(
                    stringResource(R.string.settings_model_output_presets),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    outputPresets.forEach { (label, value) ->
                        FilterChip(
                            selected = if (value == "0") {
                                output.isBlank() || output.trim() == "0"
                            } else {
                                output.trim() == value
                            },
                            onClick = { output = if (value == "0") "" else value },
                            label = { Text(label) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                ThinkingLevelsEditor(
                    levels = levels,
                    onLevelsChange = { levels = it },
                )
                Spacer(Modifier.height(8.dp))
                SettingsDropdown(
                    label = stringResource(R.string.settings_model_reasoning_mode),
                    displayText = reasoningDisplay,
                    options = reasoningOptions,
                    supportingText = {
                        Text(stringResource(R.string.settings_model_reasoning_mode_hint))
                    },
                    onValueChange = { reasoningMode = it },
                )
                if (reasoningMode.lowercase() !in reasoningKnown) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = reasoningMode,
                        onValueChange = { reasoningMode = it },
                        label = { Text(stringResource(R.string.settings_model_reasoning_custom)) },
                        supportingText = {
                            Text(stringResource(R.string.settings_model_reasoning_custom_hint))
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                ModelFormSectionTitle(stringResource(R.string.settings_model_section_capabilities))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = imageInput, onCheckedChange = { imageInput = it })
                    Text(
                        stringResource(R.string.settings_model_image_input),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    )
                    Checkbox(checked = tools, onCheckedChange = { tools = it })
                    Text(
                        stringResource(R.string.settings_model_tools),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (saveFailed) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.settings_model_save_failed),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid && !saving,
                onClick = {
                    val entry = RemoteModelEntry(
                        id = initial?.id ?: CustomModels.newId(),
                        name = name.trim(),
                        baseUrl = (urlResult as ModelEndpointPolicy.UrlResult.Valid).normalized,
                        apiType = apiType.trim().ifBlank { "openai" },
                        category = ModelCategory.normalize(initial?.category),
                        upstreamModelId = model.trim(),
                        contextLength = context.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0,
                        outputLength = output.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0,
                        key = key.trim(),
                        tags = emptyList(),
                        thinkingLevels = ThinkingLevels.sanitize(levels.split(",", "，")),
                        provider = initial?.provider.orEmpty(),
                        providerId = initial?.providerId.orEmpty(),
                        dailyMinutes = 0,
                        weeklyMinutes = 0,
                        monthlyMinutes = 0,
                        usageResetAt = "",
                        imageInput = imageInput,
                        tools = tools,
                        systemPrompt = initial?.systemPrompt ?: "",
                        reasoningMode = reasoningMode.trim().lowercase().ifBlank { "auto" },
                    )
                    scope.launch {
                        saving = true
                        saveFailed = !onSave(entry)
                        saving = false
                        if (!saveFailed) onDismiss()
                    }
                },
            ) { Text(stringResource(R.string.settings_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}

@Composable
private fun ModelFormSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
private fun modelUrlErrorText(reason: ModelEndpointPolicy.Reason): String = stringResource(
    when (reason) {
        ModelEndpointPolicy.Reason.EMPTY,
        ModelEndpointPolicy.Reason.MALFORMED,
        ModelEndpointPolicy.Reason.MISSING_HOST -> R.string.settings_model_url_invalid
        ModelEndpointPolicy.Reason.TOO_LONG -> R.string.settings_model_url_too_long
        ModelEndpointPolicy.Reason.CONTROL_CHARS -> R.string.settings_model_url_chars
        ModelEndpointPolicy.Reason.UNSUPPORTED_SCHEME -> R.string.settings_model_url_scheme
        ModelEndpointPolicy.Reason.USER_INFO -> R.string.settings_model_url_credentials
        ModelEndpointPolicy.Reason.QUERY_OR_FRAGMENT -> R.string.settings_model_url_query
        ModelEndpointPolicy.Reason.CLEARTEXT_NOT_ALLOWED -> R.string.settings_model_url_cleartext
        ModelEndpointPolicy.Reason.PRIVATE_HOST -> R.string.settings_model_url_private
    }
)


private val HelpGlyphSize = 11.sp

@Composable
private fun SettingsHelpButton(
    title: String,
    help: String,
    modifier: Modifier = Modifier,
) {
    if (help.isBlank()) return
    var open by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                onClickLabel = stringResource(R.string.settings_help_open),
            ) { open = true },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(17.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "?",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = HelpGlyphSize,
                    lineHeight = HelpGlyphSize,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    if (open) {
        SettingsHelpDialog(title = title, help = help, onDismiss = { open = false })
    }
}

@Composable
private fun SettingsHelpDialog(title: String, help: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "?",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        title = {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = settingsTextColor(),
            )
        },
        text = {
            Text(
                help,
                style = MaterialTheme.typography.bodyMedium,
                color = settingsSubTextColor(),
                modifier = Modifier
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_help_got_it))
            }
        },
    )
}

internal fun settingsSearchMatches(title: String, keywords: String, query: String): Boolean {
    val keyword = query.trim()
    if (keyword.isEmpty()) return false
    return title.contains(keyword, ignoreCase = true) || keywords.contains(keyword, ignoreCase = true)
}

@Composable
fun SectionHeader(text: String, help: String? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 24.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .background(MaterialTheme.colorScheme.primary, uiShape(1.dp)),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        if (!help.isNullOrBlank()) {
            Spacer(Modifier.width(2.dp))
            SettingsHelpButton(title = text, help = help)
        }
        if (LocalUiStyle.current != UiStyle.NEUMORPHIC) {
            Spacer(Modifier.width(if (help.isNullOrBlank()) 12.dp else 8.dp))
            Box(
                Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
        }
    }
}

@Composable
fun SettingLabel(text: String, color: Color = settingsTextColor(), help: String? = null) {
    if (help.isNullOrBlank()) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = color, fontWeight = FontWeight.Medium)
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                color = color,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(2.dp))
            SettingsHelpButton(title = text, help = help)
        }
    }
}

@Composable
private fun keySettingColor(): Color = settingsTextColor()

@Composable
fun SettingSubLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = settingsSubTextColor(),
    )
}

@Composable
private fun settingsTextColor(): Color {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return AppColors.text(dark, LocalUiStyle.current)
}

@Composable
private fun settingsSubTextColor(): Color {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return AppColors.textSub(dark, LocalUiStyle.current)
}


@Composable
private fun LanguageRow(language: String) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()) {
        SettingLabel(
            stringResource(R.string.settings_language),
            keySettingColor(),
            help = stringResource(R.string.settings_help_language),
        )
        SettingSubLabel(stringResource(R.string.settings_language_sub))
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("system", "zh", "en").forEach { k ->
                val label = when (k) {
                    "system" -> stringResource(R.string.settings_language_system)
                    "zh" -> stringResource(R.string.settings_language_zh)
                    else -> stringResource(R.string.settings_language_en)
                }
                FilterChip(
                    selected = language == k,
                    onClick = {
                        scope.launch {
                            SettingsStore.setLanguage(context, k)
                            LocaleHelper.setAppLocale(k, activity)
                        }
                    },
                    label = { Text(label) },
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun UiStyleRow(uiStyle: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = UiStyle.fromKey(uiStyle)
    Column(Modifier.fillMaxWidth()) {
        SettingLabel(
            stringResource(R.string.settings_ui_style),
            keySettingColor(),
            help = stringResource(R.string.settings_help_style),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            listOf(UiStyle.FLAT, UiStyle.NEUMORPHIC).forEach { style ->
                StyleChoiceTile(
                    style = style,
                    selected = current == style,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = { scope.launch { SettingsStore.setUiStyle(context, style.key) } },
                )
            }
        }
    }
}

@Composable
private fun StyleChoiceTile(
    style: UiStyle,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val dark = isDark()
    val shape = uiShape(14.dp)
    val previewShape = uiShape(10.dp)
    Column(
        modifier
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                else MaterialTheme.colorScheme.surface,
            )
            .border(
                if (selected) 2.dp else uiBorderWidth(),
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape,
            )
            .clickable(onClick = onClick)
            .padding(9.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(76.dp)
                .clip(previewShape),
        ) {
            if (style == UiStyle.NEUMORPHIC) {
                SkyStylePreview(dark, Modifier.matchParentSize())
            } else {
                FlatStylePreview(dark, Modifier.matchParentSize())
            }
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(style.labelRes),
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else settingsTextColor(),
            fontWeight = FontWeight.SemiBold,
        )
    }
}
@Composable
private fun ThemeRow(theme: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()) {
        SettingLabel(
            stringResource(R.string.settings_theme),
            keySettingColor(),
            help = stringResource(R.string.settings_help_theme),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("system", "light", "dark").forEach { k ->
                val label = when (k) {
                    "system" -> stringResource(R.string.settings_theme_system)
                    "light" -> stringResource(R.string.settings_theme_light)
                    else -> stringResource(R.string.settings_theme_dark)
                }
                FilterChip(
                    selected = theme == k,
                    onClick = { scope.launch { SettingsStore.setTheme(context, k) } },
                    label = { Text(label) },
                )
            }
        }
    }
}

@Composable
private fun AnimModeRow(animations: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()) {
        SettingLabel(
            stringResource(R.string.settings_ui_animations),
            keySettingColor(),
            help = stringResource(R.string.settings_help_anim),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            UiAnimMode.entries.forEach { mode ->
                FilterChip(
                    selected = UiAnimMode.fromKey(animations) == mode,
                    onClick = { scope.launch { SettingsStore.setUiAnimations(context, mode.key) } },
                    label = { Text(stringResource(mode.labelRes)) },
                )
            }
        }
    }
}

@Composable
private fun CustomizeColorCard(settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasBackground = settings.backgroundEnabled && settings.backgroundPath.isNotBlank()
    val dynamicAccentActive = settings.dynamicColorEnabled &&
        (hasBackground || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
    var showColorPicker by remember { mutableStateOf(false) }
    var showFontColorPicker by remember { mutableStateOf(false) }
    var bubbleTarget by remember { mutableStateOf<BubbleSlot?>(null) }
    Column(Modifier.fillMaxWidth()) {
        if (dynamicAccentActive) {
            DynamicThemeColorRow()
            SettingsDivider()
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(uiShape(8.dp))
                    .clickable { showColorPicker = true }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    SettingLabel(
                        stringResource(R.string.settings_customize_theme_color),
                        keySettingColor(),
                        help = stringResource(R.string.settings_help_theme_color),
                    )
                }
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Spacer(Modifier.width(8.dp))
                ColorNameText(hex = settings.customThemeColor)
            }
            SettingsDivider()
        }
        FeatureToggleRow(
            label = stringResource(R.string.settings_customize_dynamic_color),
            help = stringResource(R.string.settings_help_dynamic_color),
            checked = settings.dynamicColorEnabled,
            onCheckedChange = { scope.launch { SettingsStore.setDynamicColorEnabled(context, it) } },
        )
        SettingsDivider()
        if (settings.dynamicColorEnabled) {
            FeatureToggleRow(
                label = stringResource(R.string.customize_dynamic_font_color),
                checked = settings.dynamicFontColor,
                onCheckedChange = { scope.launch { SettingsStore.setDynamicFontColor(context, it) } },
            )
            SettingsDivider()
            if (settings.dynamicFontColor) {
                DynamicFontPreviewRow()
                SettingsDivider()
            }
        }
        FontColorRow(
            label = stringResource(R.string.customize_font_color),
            colorHex = settings.fontColor,
            source = AppColors.activeTextSource(),
            onClick = { showFontColorPicker = true },
        )
        SettingsDivider()
        SettingLabel(
            stringResource(R.string.customize_bubble_colors),
            keySettingColor(),
            help = stringResource(R.string.settings_help_bubble_color),
        )
        Spacer(Modifier.height(8.dp))
        BubbleColorRow(
            label = stringResource(R.string.customize_bubble_user),
            subLabel = stringResource(R.string.customize_bubble_user_sub),
            colorHex = settings.userBubbleColor,
            fallback = AppColors.userBubble(isDark(), LocalUiStyle.current),
            onClick = { bubbleTarget = BubbleSlot.USER },
        )
        SettingsDivider()
        BubbleColorRow(
            label = stringResource(R.string.customize_bubble_assistant),
            subLabel = stringResource(R.string.customize_bubble_assistant_sub),
            colorHex = settings.assistantBubbleColor,
            fallback = MaterialTheme.colorScheme.surface,
            onClick = { bubbleTarget = BubbleSlot.ASSISTANT },
        )
        SettingsDivider()
        BubbleColorRow(
            label = stringResource(R.string.customize_bubble_error),
            subLabel = stringResource(R.string.customize_bubble_error_sub),
            colorHex = settings.errorBubbleColor,
            fallback = AppColors.errorBubble(isDark(), LocalUiStyle.current),
            onClick = { bubbleTarget = BubbleSlot.ERROR },
        )
    }
    if (showColorPicker) {
        ColorPaletteDialog(
            title = stringResource(R.string.customize_pick_theme_color),
            currentColor = settings.customThemeColor,
            restoreLabel = stringResource(R.string.customize_color_restore_default),
            onSelect = { color ->
                scope.launch { SettingsStore.setCustomThemeColor(context, color) }
                showColorPicker = false
            },
            onDismiss = { showColorPicker = false },
        )
    }
    if (showFontColorPicker) {
        ColorPaletteDialog(
            title = stringResource(R.string.customize_pick_font_color),
            currentColor = settings.fontColor,
            restoreLabel = stringResource(R.string.customize_bubble_follow_theme),
            onSelect = { color ->
                scope.launch { SettingsStore.setFontColor(context, color) }
                showFontColorPicker = false
            },
            onDismiss = { showFontColorPicker = false },
        )
    }
    bubbleTarget?.let { slot ->
        val currentHex = when (slot) {
            BubbleSlot.USER -> settings.userBubbleColor
            BubbleSlot.ASSISTANT -> settings.assistantBubbleColor
            BubbleSlot.ERROR -> settings.errorBubbleColor
        }
        ColorPaletteDialog(
            title = stringResource(R.string.customize_pick_bubble_color),
            currentColor = currentHex,
            restoreLabel = stringResource(R.string.customize_bubble_clear),
            onSelect = { color ->
                scope.launch {
                    when (slot) {
                        BubbleSlot.USER -> SettingsStore.setUserBubbleColor(context, color)
                        BubbleSlot.ASSISTANT -> SettingsStore.setAssistantBubbleColor(context, color)
                        BubbleSlot.ERROR -> SettingsStore.setErrorBubbleColor(context, color)
                    }
                }
                bubbleTarget = null
            },
            onDismiss = { bubbleTarget = null },
        )
    }
}

private enum class UiColorSlot { PAGE_BG, SURFACE, INPUT_BAR, TOP_BAR, SUB_TEXT, BORDER }

@Composable
private fun UiElementColorCard(settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = isDark()
    val style = LocalUiStyle.current
    var target by remember { mutableStateOf<UiColorSlot?>(null) }
    Column(Modifier.fillMaxWidth()) {
        SettingSubLabel(stringResource(R.string.ui_colors_sub))
        if (settings.dynamicColorEnabled) {
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.ui_colors_dynamic_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(8.dp))
        UiColorGroupLabel(stringResource(R.string.ui_colors_group_surface))
        UiColorSlotRow(
            label = stringResource(R.string.ui_color_page_bg),
            subLabel = stringResource(R.string.ui_color_page_bg_sub),
            hex = settings.pageBgColor,
            fallback = AppColors.pageBg(dark, style),
            onClick = { target = UiColorSlot.PAGE_BG },
        )
        SettingsDivider()
        UiColorSlotRow(
            label = stringResource(R.string.ui_color_surface),
            subLabel = stringResource(R.string.ui_color_surface_sub),
            hex = settings.surfaceColor,
            fallback = AppColors.surface(dark, style),
            onClick = { target = UiColorSlot.SURFACE },
        )
        SettingsDivider()
        UiColorSlotRow(
            label = stringResource(R.string.ui_color_input_bar),
            subLabel = stringResource(R.string.ui_color_input_bar_sub),
            hex = settings.inputBarColor,
            fallback = AppColors.inputBar(dark, style),
            onClick = { target = UiColorSlot.INPUT_BAR },
        )
        SettingsDivider()
        UiColorSlotRow(
            label = stringResource(R.string.ui_color_top_bar),
            subLabel = stringResource(R.string.ui_color_top_bar_sub),
            hex = settings.topBarColor,
            fallback = AppColors.topBar(dark, style),
            onClick = { target = UiColorSlot.TOP_BAR },
        )
        SettingsDivider()
        UiColorGroupLabel(stringResource(R.string.ui_colors_group_text_border))
        UiColorSlotRow(
            label = stringResource(R.string.ui_color_sub_text),
            subLabel = stringResource(R.string.ui_color_sub_text_sub),
            hex = settings.subTextColor,
            fallback = AppColors.textSub(dark, style),
            onClick = { target = UiColorSlot.SUB_TEXT },
        )
        SettingsDivider()
        UiColorSlotRow(
            label = stringResource(R.string.ui_color_border),
            subLabel = stringResource(R.string.ui_color_border_sub),
            hex = settings.borderColor,
            fallback = AppColors.hairlineStrong(dark, style),
            onClick = { target = UiColorSlot.BORDER },
        )
    }
    target?.let { slot ->
        val (labelRes, currentHex) = when (slot) {
            UiColorSlot.PAGE_BG -> R.string.ui_color_page_bg to settings.pageBgColor
            UiColorSlot.SURFACE -> R.string.ui_color_surface to settings.surfaceColor
            UiColorSlot.INPUT_BAR -> R.string.ui_color_input_bar to settings.inputBarColor
            UiColorSlot.TOP_BAR -> R.string.ui_color_top_bar to settings.topBarColor
            UiColorSlot.SUB_TEXT -> R.string.ui_color_sub_text to settings.subTextColor
            UiColorSlot.BORDER -> R.string.ui_color_border to settings.borderColor
        }
        ColorPaletteDialog(
            title = stringResource(R.string.customize_pick_ui_color, stringResource(labelRes)),
            currentColor = currentHex,
            restoreLabel = stringResource(R.string.customize_bubble_clear),
            onSelect = { color ->
                scope.launch {
                    when (slot) {
                        UiColorSlot.PAGE_BG -> SettingsStore.setPageBgColor(context, color)
                        UiColorSlot.SURFACE -> SettingsStore.setSurfaceColor(context, color)
                        UiColorSlot.INPUT_BAR -> SettingsStore.setInputBarColor(context, color)
                        UiColorSlot.TOP_BAR -> SettingsStore.setTopBarColor(context, color)
                        UiColorSlot.SUB_TEXT -> SettingsStore.setSubTextColor(context, color)
                        UiColorSlot.BORDER -> SettingsStore.setBorderColor(context, color)
                    }
                }
                target = null
            },
            onDismiss = { target = null },
        )
    }
}

@Composable
private fun UiColorGroupLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
    )
}

@Composable
private fun UiColorSlotRow(
    label: String,
    subLabel: String,
    hex: String,
    fallback: Color,
    onClick: () -> Unit,
) {
    val swatch = remember(hex) {
        runCatching {
            if (hex.isNotEmpty()) Color(android.graphics.Color.parseColor(hex)) else null
        }.getOrNull()
    } ?: fallback
    Row(
        Modifier
            .fillMaxWidth()
            .clip(uiShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            SettingLabel(label, keySettingColor())
            SettingSubLabel(subLabel)
        }
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(swatch)
                .border(uiBorderWidth(), MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        if (hex.isNotEmpty()) {
            ColorNameText(hex = hex)
        } else {
            Text(
                stringResource(R.string.customize_bubble_follow_theme),
                style = MaterialTheme.typography.labelSmall,
                color = settingsSubTextColor(),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BubbleStyleCard(settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = BubbleStyle.fromKey(settings.bubbleStyle)
    Column(Modifier.fillMaxWidth()) {
        SettingLabel(
            stringResource(R.string.bubble_style_title),
            keySettingColor(),
            help = stringResource(R.string.settings_help_bubble_style),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BubbleStyle.entries.forEach { style ->
                BubbleStyleTile(
                    style = style,
                    selected = current == style,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = { scope.launch { SettingsStore.setBubbleStyle(context, style.key) } },
                )
            }
        }
    }
}

@Composable
private fun BubbleStyleTile(
    style: BubbleStyle,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val shape = uiShape(12.dp)
    val previewShape = uiShape(10.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (selected) primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface)
            .border(
                if (selected) 2.dp else uiBorderWidth(),
                if (selected) primary else MaterialTheme.colorScheme.outlineVariant,
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(26.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (style) {
                BubbleStyle.FILLED -> Box(
                    Modifier
                        .width(46.dp)
                        .height(18.dp)
                        .clip(previewShape)
                        .background(primary.copy(alpha = 0.82f)),
                )
                BubbleStyle.OUTLINE -> Box(
                    Modifier
                        .width(46.dp)
                        .height(18.dp)
                        .clip(previewShape)
                        .border(1.dp, primary.copy(alpha = 0.7f), previewShape),
                )
                BubbleStyle.OFF -> Column(
                    Modifier.width(46.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(uiShape(2.dp))
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
                    )
                    Box(
                        Modifier
                            .width(30.dp)
                            .height(3.dp)
                            .clip(uiShape(2.dp))
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = primary,
                )
                Spacer(Modifier.width(2.dp))
            }
            Text(
                stringResource(style.labelRes),
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) primary else settingsTextColor(),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CustomizeShapeCard(settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()) {
        SliderRow(
            label = stringResource(R.string.settings_customize_corner_radius),
            display = { stringResource(R.string.settings_corner_radius_value, it.roundToInt()) },
            value = settings.cornerRadius.toFloat(),
            range = 8f..24f,
            step = 1f,
        ) { v ->
            scope.launch { SettingsStore.setCornerRadius(context, v.roundToInt()) }
        }
        SettingsDivider()
        SliderRow(
            label = stringResource(R.string.settings_customize_border_width),
            display = { stringResource(R.string.settings_border_width_value, it.roundToInt()) },
            value = settings.borderWidth.toFloat(),
            range = 0f..3f,
            step = 1f,
        ) { v ->
            scope.launch { SettingsStore.setBorderWidth(context, v.roundToInt()) }
        }
    }
}


private enum class BubbleSlot { USER, ASSISTANT, ERROR }

@Composable
private fun BubbleColorRow(
    label: String,
    subLabel: String? = null,
    colorHex: String,
    fallback: Color,
    onClick: () -> Unit,
) {
    val swatch = remember(colorHex) {
        runCatching {
            if (colorHex.isNotEmpty()) Color(android.graphics.Color.parseColor(colorHex)) else null
        }.getOrNull()
    } ?: fallback
    Row(
        Modifier
            .fillMaxWidth()
            .clip(uiShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            SettingLabel(label, keySettingColor())
            if (subLabel != null) SettingSubLabel(subLabel)
        }
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(swatch)
                .border(uiBorderWidth(), MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        if (colorHex.isNotEmpty()) {
            ColorNameText(hex = colorHex)
        } else {
            Text(
                stringResource(R.string.customize_bubble_follow_theme),
                style = MaterialTheme.typography.labelSmall,
                color = settingsSubTextColor(),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FontColorRow(
    label: String,
    colorHex: String,
    source: FontColorSource,
    onClick: () -> Unit,
) {
    val swatch = remember(colorHex) {
        runCatching {
            if (colorHex.isNotEmpty()) Color(android.graphics.Color.parseColor(colorHex)) else null
        }.getOrNull()
    } ?: settingsTextColor()
    val sourceLabel = when (source) {
        FontColorSource.MANUAL -> stringResource(R.string.font_color_source_manual)
        FontColorSource.DYNAMIC -> stringResource(R.string.font_color_source_dynamic)
        FontColorSource.THEME -> stringResource(R.string.font_color_source_theme)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(uiShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            SettingLabel(label, keySettingColor(), help = stringResource(R.string.settings_help_font_color))
        }
        val sourceBg = when (source) {
            FontColorSource.MANUAL -> MaterialTheme.colorScheme.primary
            FontColorSource.DYNAMIC -> Color(0xFF396655)
            FontColorSource.THEME -> settingsSubTextColor()
        }
        Box(
            Modifier
                .clip(uiShape(4.dp))
                .background(sourceBg.copy(alpha = 0.15f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                sourceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = sourceBg,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(swatch)
                .border(uiBorderWidth(), MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        if (colorHex.isNotEmpty()) {
            ColorNameText(hex = colorHex)
        } else {
            Text(
                stringResource(R.string.customize_bubble_follow_theme),
                style = MaterialTheme.typography.labelSmall,
                color = settingsSubTextColor(),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DynamicFontPreviewRow() {
    val fontState = LocalFontColor.current
    val derived = fontState.derived
    val previewColor = derived ?: settingsTextColor()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            SettingLabel(stringResource(R.string.font_color_source_dynamic), keySettingColor())
        }
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(previewColor)
                .border(uiBorderWidth(), MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        if (derived != null) {
            Text(
                stringResource(R.string.font_color_source_dynamic),
                style = MaterialTheme.typography.labelSmall,
                color = settingsSubTextColor(),
                maxLines = 1,
            )
        } else {
            Text(
                stringResource(R.string.font_color_source_theme),
                style = MaterialTheme.typography.labelSmall,
                color = settingsSubTextColor(),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun colorDisplayLabel(hex: String): String {
    if (hex.isEmpty()) return ""
    val preset = remember(hex) {
        PRESET_COLORS.find { it.hex.equals(hex, ignoreCase = true) }
    }
    return if (preset != null) stringResource(preset.nameRes) else hex.uppercase()
}

@Composable
private fun ColorNameText(hex: String) {
    Text(
        text = if (hex.isEmpty()) {
            stringResource(R.string.customize_bubble_follow_theme)
        } else {
            colorDisplayLabel(hex)
        },
        style = MaterialTheme.typography.labelSmall,
        color = settingsSubTextColor(),
        maxLines = 1,
    )
}

@Composable
private fun DynamicThemeColorRow() {
    val scheme = MaterialTheme.colorScheme
    val accents = listOf(scheme.primary, scheme.secondary, scheme.tertiary)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            SettingLabel(stringResource(R.string.dynamic_color_preview), keySettingColor())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            accents.forEach { color ->
                Box(
                    Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(uiBorderWidth(), scheme.outlineVariant, CircleShape),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .clip(uiShape(4.dp))
                .background(Color(0xFF396655).copy(alpha = 0.15f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                stringResource(R.string.dynamic_color_active),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF396655),
                maxLines = 1,
            )
        }
    }
}



@Composable
private fun AvatarRow(avatarPath: String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val path = copyImageToInternal(context, uri, "avatars")
            if (path != null) scope.launch { SettingsStore.setAvatarPath(context, path) }
        }
    }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarImage(avatarPath, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            SettingLabel(stringResource(R.string.settings_avatar), keySettingColor())
            SettingSubLabel(stringResource(R.string.settings_avatar_sub))
        }
        if (!avatarPath.isNullOrBlank()) {
            TextButton(onClick = { scope.launch { SettingsStore.setAvatarPath(context, "") } }) {
                Text(stringResource(R.string.settings_clear))
            }
        }
        SkyPrimaryButton(onClick = { launcher.launch("image/*") }) { Text(stringResource(R.string.settings_avatar_choose)) }
    }
}

@Composable
private fun BackgroundCard(settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val path = withContext(Dispatchers.IO) { copyImageToInternal(context, uri, "backgrounds") }
                if (path != null) {
                    SettingsStore.setBackgroundPath(context, path)
                    SettingsStore.setBackgroundCrop(context, 1f, 0f, 0f)
                }
            }
        }
    }
    val isDynamic = settings.backgroundPath.isNotBlank() && isDynamicBackground(settings.backgroundPath)
    val isVideo = settings.backgroundPath.isNotBlank() && isVideoFile(settings.backgroundPath)
    var showEditor by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SettingLabel(stringResource(R.string.settings_background))
                SettingSubLabel(stringResource(R.string.settings_background_sub))
            }
            Switch(
                checked = settings.backgroundEnabled,
                onCheckedChange = { scope.launch { SettingsStore.setBackgroundEnabled(context, it) } },
                colors = appSwitchColors(),
            )
        }
        if (settings.backgroundEnabled) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                if (settings.backgroundPath.isNotBlank()) {
                    if (isVideo) {
                        val thumbPath = remember(settings.backgroundPath) {
                            try {
                                extractVideoThumbnail(context, settings.backgroundPath)
                            } catch (e: Exception) { null }
                        }
                        if (thumbPath != null) {
                            AsyncImage(
                                model = File(thumbPath),
                                contentDescription = stringResource(R.string.settings_background_preview),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(uiShape(8.dp)),
                            )
                        } else {
                            Box(
                                Modifier
                                    .size(56.dp)
                                    .clip(uiShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("▶", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    } else {
                        AsyncImage(
                            model = File(settings.backgroundPath),
                            contentDescription = stringResource(R.string.settings_background_preview),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(uiShape(8.dp)),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    TextButton(onClick = { showEditor = true }) { Text(stringResource(R.string.settings_background_adjust)) }
                    TextButton(onClick = {
                        scope.launch {
                            SettingsStore.setBackgroundPath(context, "")
                            SettingsStore.setBackgroundCrop(context, 1f, 0f, 0f)
                        }
                    }) {
                        Text(stringResource(R.string.settings_clear))
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                SkyPrimaryButton(onClick = {
                    launcher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                    )
                }) {
                    Text(stringResource(R.string.settings_background_choose))
                }
            }
            if (isDynamic) {
                SliderRow(
                    label = stringResource(R.string.settings_background_opacity),
                    display = { stringResource(R.string.settings_percent_value, (it * 100).toInt()) },
                    value = settings.backgroundOpacity,
                    range = 0.1f..1f,
                ) { v -> scope.launch { SettingsStore.setBackgroundOpacity(context, v) } }
                SliderRow(
                    label = stringResource(R.string.settings_background_dim),
                    display = { stringResource(R.string.settings_percent_value, (it * 100).toInt()) },
                    value = settings.backgroundDim,
                    range = 0f..1f,
                ) { v -> scope.launch { SettingsStore.setBackgroundDim(context, v) } }
                if (isVideo) {
                    SliderRow(
                        label = stringResource(R.string.settings_background_volume),
                        display = { stringResource(R.string.settings_percent_value, (it * 100).toInt()) },
                        value = settings.backgroundVolume,
                        range = 0f..1f,
                        step = 0.05f,
                    ) { v -> scope.launch { SettingsStore.setBackgroundVolume(context, v) } }
                }
            } else {
                SliderRow(
                    label = stringResource(R.string.settings_background_opacity),
                    display = { stringResource(R.string.settings_percent_value, (it * 100).toInt()) },
                    value = settings.backgroundOpacity,
                    range = 0.1f..1f,
                ) { v -> scope.launch { SettingsStore.setBackgroundOpacity(context, v) } }
                SliderRow(
                    label = stringResource(R.string.settings_background_blur),
                    display = { stringResource(R.string.settings_blur_value, it.toInt()) },
                    value = settings.backgroundBlur.toFloat(),
                    range = 0f..30f,
                ) { v -> scope.launch { SettingsStore.setBackgroundBlur(context, v.toInt()) } }
                SliderRow(
                    label = stringResource(R.string.settings_background_dim),
                    display = { stringResource(R.string.settings_percent_value, (it * 100).toInt()) },
                    value = settings.backgroundDim,
                    range = 0f..1f,
                ) { v -> scope.launch { SettingsStore.setBackgroundDim(context, v) } }
            }
        }
    }
    if (showEditor && settings.backgroundPath.isNotBlank()) {
        BackgroundEditDialog(
            settings = settings,
            onDismiss = { showEditor = false },
            onSave = { scale, offsetX, offsetY, rotation, mirrorH, mirrorV ->
                scope.launch {
                    SettingsStore.setBackgroundCrop(
                        context, scale, offsetX, offsetY,
                        rotation = rotation, mirrorH = mirrorH, mirrorV = mirrorV,
                    )
                }
                showEditor = false
            },
        )
    }
}

@Composable
internal fun SliderRow(
    label: String,
    display: @Composable (Float) -> String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float = 0f,
    help: String? = null,
    onValueChange: (Float) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var local by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (!dragging) local = value
    }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f, fill = false),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = settingsTextColor())
                if (!help.isNullOrBlank()) {
                    Spacer(Modifier.width(2.dp))
                    SettingsHelpButton(title = label, help = help)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                display(local),
                style = MaterialTheme.typography.bodySmall,
                color = settingsSubTextColor(),
            )
        }
        AppSlider(
            value = local,
            valueRange = range,
            step = step,
            active = dragging,
            onChange = {
                dragging = true
                local = it
            },
            onFinished = {
                dragging = false
                onValueChange(local)
            },
        )
    }
}

@Composable
private fun AppSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    step: Float = 0f,
    active: Boolean = false,
) {
    val primary = MaterialTheme.colorScheme.primary
    val sliderStyle = LocalUiStyle.current
    val trackColor = if (sliderStyle == UiStyle.NEUMORPHIC) {
        AppColors.surfaceSunken(isDark(), sliderStyle)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val thumbRing = MaterialTheme.colorScheme.surface
    val neuThumbShadow = rememberNeuShadowStyle(isDark())
    val density = LocalDensity.current
    val thumbSize = 18.dp
    val thumbPx = with(density) { thumbSize.toPx() }
    var widthPx by remember { mutableFloatStateOf(0f) }
    val latestOnChange by rememberUpdatedState(onChange)
    val latestOnFinished by rememberUpdatedState(onFinished)
    val thumbScale by animateFloatAsState(
        targetValue = if (active) 1.25f else 1f,
        animationSpec = AppAnim.PressSpring,
        label = "sliderThumbScale",
    )

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val travel = (widthPx - thumbPx).coerceAtLeast(1f)

    fun valueAt(x: Float): Float {
        val raw = valueRange.start + ((x - thumbPx / 2f) / travel).coerceIn(0f, 1f) * span
        if (step <= 0f) return raw
        val ticks = ((raw - valueRange.start) / step).roundToInt()
        return (valueRange.start + ticks * step).coerceIn(valueRange.start, valueRange.endInclusive)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(thumbSize + 14.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(valueRange, travel, step) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    latestOnChange(valueAt(down.position.x))
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        if (change.positionChanged()) {
                            latestOnChange(valueAt(change.position.x))
                            change.consume()
                        }
                    }
                    latestOnFinished()
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(uiShape(3.dp))
                .background(trackColor)
                .then(
                    if (sliderStyle == UiStyle.NEUMORPHIC) {
                        Modifier.neumorphicInset(uiShape(3.dp), neuThumbShadow, intensity = 0.4f)
                    } else {
                        Modifier
                    },
                ),
        )
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .height(5.dp)
                .clip(uiShape(3.dp))
                .background(primary),
        )
        Box(
            Modifier
                .offset { IntOffset((fraction * travel).roundToInt(), 0) }
                .graphicsLayer {
                    scaleX = thumbScale
                    scaleY = thumbScale
                }
                .size(thumbSize)
                .then(
                    when (sliderStyle) {
                        UiStyle.FLAT -> Modifier
                        UiStyle.NEUMORPHIC -> Modifier.neumorphicRaised(CircleShape, neuThumbShadow, intensity = 0.3f)
                        else -> Modifier
                    },
                )
                .clip(uiShape(thumbSize / 2))
                .background(thumbRing)
                .padding(3.dp)
                .clip(uiShape((thumbSize - 6.dp) / 2))
                .background(primary),
        )
    }
}

@Composable
private fun SpeechModelCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var standardStatus by remember {
        mutableStateOf(SpeechModelManager.status(context, SpeechModelTier.STANDARD))
    }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(-1) }
    var showVoice by remember { mutableStateOf(false) }
    var lastText by remember { mutableStateOf("") }
    var remote by remember { mutableStateOf<RemoteRelease.ReleaseInfo?>(null) }

    LaunchedEffect(Unit) {
        remote = runCatching { RemoteRelease.fetchSpeechModel() }.getOrNull()
    }

    fun refresh() {
        standardStatus = SpeechModelManager.status(context, SpeechModelTier.STANDARD)
    }

    fun remove(tier: SpeechModelTier) {
        SpeechModelManager.delete(context, tier)
        refresh()
    }

    fun fail(e: Throwable) {
        Toast.makeText(
            context,
            context.getString(
                R.string.settings_model_import_failed,
                e.message ?: e.javaClass.simpleName,
            ),
            Toast.LENGTH_LONG,
        ).show()
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        busy = true
        progress = -1
        scope.launch {
            val result = SpeechModelManager.installFromUri(context, uri, SpeechModelTier.STANDARD)
            result.onFailure { fail(it) }
            busy = false
            refresh()
        }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            showVoice = true
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.voice_permission_denied),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun download(tier: SpeechModelTier) {
        if (busy) return
        busy = true
        progress = 0
        scope.launch {
            val url = remote?.url ?: tier.defaultUrl
            val result = SpeechModelManager.installFromUrl(context, url, tier) { p ->
                scope.launch { progress = p }
            }
            result.onFailure { fail(it) }
            busy = false
            progress = -1
            refresh()
        }
    }

    fun testVoice() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) showVoice = true else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val modelReady = standardStatus.ready

    Column(Modifier.fillMaxWidth()) {
        SettingLabel(stringResource(R.string.settings_speech_model_title), keySettingColor())
        SettingSubLabel(stringResource(R.string.settings_speech_model_desc))
        Spacer(Modifier.height(8.dp))
        remote?.let { info ->
            Text(
                stringResource(R.string.settings_speech_model_remote, info.version),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (busy) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth(), trackColor = appProgressTrackColor())
            Spacer(Modifier.height(4.dp))
            Text(
                if (progress >= 0) {
                    stringResource(R.string.settings_model_downloading, progress)
                } else {
                    stringResource(R.string.settings_model_importing)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        SpeechModelTierRow(
            title = stringResource(R.string.settings_speech_model_standard),
            summary = stringResource(R.string.settings_speech_model_standard_summary),
            status = standardStatus,
            active = standardStatus.ready,
            busy = busy,
            onDownload = { download(SpeechModelTier.STANDARD) },
            onImport = { importer.launch("*/*") },
            onDelete = { remove(SpeechModelTier.STANDARD) },
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = { testVoice() },
            enabled = modelReady && !busy,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Icon(MicIcon, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(stringResource(R.string.settings_voice_test), style = MaterialTheme.typography.labelMedium)
        }
        if (lastText.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_voice_test_hint, lastText),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showVoice) {
        VoiceInputDialog(
            onClose = { showVoice = false },
            onResult = { text ->
                lastText = text
                showVoice = false
            },
        )
    }
}

@Composable
private fun SpeechModelTierRow(
    title: String,
    summary: String,
    status: OfflineModelStatus,
    active: Boolean,
    busy: Boolean,
    onDownload: () -> Unit,
    onImport: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (active) {
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.settings_speech_model_active_tag),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Text(
            summary,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            if (status.ready) {
                stringResource(R.string.settings_speech_model_ready, status.detail)
            } else {
                stringResource(R.string.settings_speech_model_missing)
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (status.ready) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TextButton(
                onClick = onDownload,
                enabled = !busy,
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Text(
                    stringResource(R.string.settings_model_download),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            TextButton(
                onClick = onImport,
                enabled = !busy,
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Text(
                    stringResource(R.string.settings_model_import),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            if (status.ready) {
                TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text(
                        stringResource(R.string.settings_model_delete),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NodeRuntimeCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(NodeRuntimeManager.status(context)) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(-1) }
    var confirmDelete by remember { mutableStateOf(false) }
    var remoteRelease by remember { mutableStateOf<RemoteRelease.ReleaseInfo?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }

    fun failWith(prefixRes: Int, e: Throwable) {
        status = NodeRuntimeStatus(
            state = NodeRuntimeState.INCOMPLETE,
            message = context.getString(prefixRes, e.message ?: e.javaClass.simpleName),
        )
    }

    fun doInstall() {
        if (busy) return
        busy = true
        progress = 0
        scope.launch {
            val remote = runCatching { RemoteRelease.fetchNodeRuntime() }.getOrNull()
            if (remote == null) {
                busy = false
                progress = -1
                Toast.makeText(context, R.string.settings_node_runtime_update_failed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            if (status.state == NodeRuntimeState.READY && remote.version == NodeRuntimeManager.currentVersion(context)) {
                busy = false
                progress = -1
                remoteRelease = remote
                Toast.makeText(
                    context,
                    context.getString(R.string.settings_node_runtime_update_latest, remote.version),
                    Toast.LENGTH_SHORT,
                ).show()
                return@launch
            }
            status = runCatching {
                NodeRuntimeManager.installFromUrl(context, remote.url, remote.sha256.ifBlank { null }) { p -> progress = p }
            }.onFailure { failWith(R.string.settings_node_runtime_install_failed, it) }
                .getOrDefault(status)
            busy = false
            progress = -1
            if (status.state == NodeRuntimeState.READY) remoteRelease = null
            Toast.makeText(context, status.message, Toast.LENGTH_SHORT).show()
        }
    }

    fun doCheckUpdate() {
        checkingUpdate = true
        scope.launch {
            val fetched = runCatching { RemoteRelease.fetchNodeRuntime() }.getOrNull()
            remoteRelease = fetched
            checkingUpdate = false
            if (fetched == null) {
                Toast.makeText(context, R.string.settings_node_runtime_update_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        SettingLabel(stringResource(R.string.settings_node_runtime_title), keySettingColor())
        Spacer(Modifier.height(10.dp))
        val statusText = buildString {
            append(status.message)
            if (status.state == NodeRuntimeState.READY) {
                append(" · v").append(status.version)
            }
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = when (status.state) {
                NodeRuntimeState.READY -> MaterialTheme.colorScheme.primary
                NodeRuntimeState.NOT_INSTALLED -> MaterialTheme.colorScheme.onSurfaceVariant
                NodeRuntimeState.INCOMPLETE -> MaterialTheme.colorScheme.error
            },
        )
        Spacer(Modifier.height(10.dp))
        if (busy && progress >= 0) {
            LinearProgressIndicator(
                progress = { (progress.coerceIn(0, 100)) / 100f },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                trackColor = appProgressTrackColor(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.settings_node_runtime_progress, progress),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        if (status.state != NodeRuntimeState.READY) {
            Text(
                stringResource(R.string.settings_node_runtime_not_ready_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        val hasUpdate = remoteRelease != null && remoteRelease!!.version != NodeRuntimeManager.currentVersion(context)
        val primaryLabel = when {
            status.state == NodeRuntimeState.INCOMPLETE -> R.string.settings_node_runtime_redownload
            hasUpdate -> R.string.settings_node_runtime_install_update
            status.state == NodeRuntimeState.NOT_INSTALLED -> R.string.settings_node_runtime_install
            else -> R.string.settings_node_runtime_check_update
        }
        val primaryIsInstall = primaryLabel != R.string.settings_node_runtime_check_update
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SkyPrimaryButton(
                onClick = { if (primaryIsInstall) doInstall() else doCheckUpdate() },
                enabled = !busy && (primaryIsInstall || !checkingUpdate),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) { Text(stringResource(primaryLabel), style = MaterialTheme.typography.labelMedium) }
            if (status.state != NodeRuntimeState.NOT_INSTALLED) {
                TextButton(enabled = !busy, onClick = { confirmDelete = true }) {
                    Text(stringResource(R.string.settings_node_runtime_delete), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (checkingUpdate) {
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_node_runtime_update_checking),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (remoteRelease != null) {
            val remote = remoteRelease!!
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(
                    if (hasUpdate) R.string.settings_node_runtime_update_found else R.string.settings_node_runtime_update_latest,
                    remote.version,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (hasUpdate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (remote.notes.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(remote.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.settings_node_runtime_delete)) },
            text = { Text(stringResource(R.string.settings_node_runtime_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    NodeRuntimeManager.delete(context)
                    status = NodeRuntimeManager.status(context)
                    Toast.makeText(context, context.getString(R.string.settings_node_runtime_deleted), Toast.LENGTH_SHORT).show()
                }) { Text(stringResource(R.string.settings_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.settings_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PythonRuntimeCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(PythonRuntimeManager.status(context)) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(-1) }
    var confirmDelete by remember { mutableStateOf(false) }
    var remoteRelease by remember { mutableStateOf<RemoteRelease.ReleaseInfo?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }

    fun failWith(prefixRes: Int, e: Throwable) {
        status = PythonRuntimeStatus(
            state = PythonRuntimeState.INCOMPLETE,
            message = context.getString(prefixRes, e.message ?: e.javaClass.simpleName),
        )
    }

    fun doInstall() {
        if (busy) return
        busy = true
        progress = 0
        scope.launch {
            val remote = runCatching { RemoteRelease.fetchPythonRuntime() }.getOrNull()
            if (remote == null) {
                busy = false
                progress = -1
                Toast.makeText(context, R.string.settings_python_runtime_update_failed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            if (status.state == PythonRuntimeState.READY && remote.version == PythonRuntimeManager.currentVersion(context)) {
                busy = false
                progress = -1
                remoteRelease = remote
                Toast.makeText(
                    context,
                    context.getString(R.string.settings_python_runtime_update_latest, remote.version),
                    Toast.LENGTH_SHORT,
                ).show()
                return@launch
            }
            status = runCatching {
                PythonRuntimeManager.installFromUrl(context, remote.url, remote.sha256.ifBlank { null }) { p -> progress = p }
            }.onFailure { failWith(R.string.settings_python_runtime_install_failed, it) }
                .getOrDefault(status)
            busy = false
            progress = -1
            if (status.state == PythonRuntimeState.READY) remoteRelease = null
            Toast.makeText(context, status.message, Toast.LENGTH_SHORT).show()
        }
    }

    fun doCheckUpdate() {
        checkingUpdate = true
        scope.launch {
            val fetched = runCatching { RemoteRelease.fetchPythonRuntime() }.getOrNull()
            remoteRelease = fetched
            checkingUpdate = false
            if (fetched == null) {
                Toast.makeText(context, R.string.settings_python_runtime_update_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        SettingLabel(stringResource(R.string.settings_python_runtime_title), keySettingColor())
        Spacer(Modifier.height(10.dp))
        val statusText = buildString {
            append(status.message)
            if (status.state == PythonRuntimeState.READY) {
                append(" · v").append(status.version)
            }
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = when (status.state) {
                PythonRuntimeState.READY -> MaterialTheme.colorScheme.primary
                PythonRuntimeState.NOT_INSTALLED -> MaterialTheme.colorScheme.onSurfaceVariant
                PythonRuntimeState.INCOMPLETE -> MaterialTheme.colorScheme.error
            },
        )
        Spacer(Modifier.height(10.dp))
        if (busy && progress >= 0) {
            LinearProgressIndicator(
                progress = { (progress.coerceIn(0, 100)) / 100f },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                trackColor = appProgressTrackColor(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.settings_python_runtime_progress, progress),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        if (status.state != PythonRuntimeState.READY) {
            Text(
                stringResource(R.string.settings_python_runtime_not_ready_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        val hasUpdate = remoteRelease != null && remoteRelease!!.version != PythonRuntimeManager.currentVersion(context)
        val primaryLabel = when {
            status.state == PythonRuntimeState.INCOMPLETE -> R.string.settings_python_runtime_redownload
            hasUpdate -> R.string.settings_python_runtime_install_update
            status.state == PythonRuntimeState.NOT_INSTALLED -> R.string.settings_python_runtime_install
            else -> R.string.settings_python_runtime_check_update
        }
        val primaryIsInstall = primaryLabel != R.string.settings_python_runtime_check_update
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SkyPrimaryButton(
                onClick = { if (primaryIsInstall) doInstall() else doCheckUpdate() },
                enabled = !busy && (primaryIsInstall || !checkingUpdate),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) { Text(stringResource(primaryLabel), style = MaterialTheme.typography.labelMedium) }
            if (status.state != PythonRuntimeState.NOT_INSTALLED) {
                TextButton(enabled = !busy, onClick = { confirmDelete = true }) {
                    Text(stringResource(R.string.settings_python_runtime_delete), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (checkingUpdate) {
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_python_runtime_update_checking),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (remoteRelease != null) {
            val remote = remoteRelease!!
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(
                    if (hasUpdate) R.string.settings_python_runtime_update_found else R.string.settings_python_runtime_update_latest,
                    remote.version,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (hasUpdate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (remote.notes.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(remote.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.settings_python_runtime_delete)) },
            text = { Text(stringResource(R.string.settings_python_runtime_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    PythonRuntimeManager.delete(context)
                    status = PythonRuntimeManager.status(context)
                    Toast.makeText(context, context.getString(R.string.settings_python_runtime_deleted), Toast.LENGTH_SHORT).show()
                }) { Text(stringResource(R.string.settings_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.settings_cancel)) }
            },
        )
    }
}

@Composable
private fun DeveloperCard() {
    val developerName = stringResource(R.string.settings_about_developer_name)
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.developer),
            contentDescription = developerName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .padding(top = 4.dp)
                .size(120.dp)
                .clip(CircleShape),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            developerName,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = keySettingColor(),
        )
        Spacer(Modifier.height(4.dp))
    }
}


@Composable
private fun DownloadPathCard(settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dirLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            } catch (_: Exception) {
            }
            scope.launch { SettingsStore.setDownloadPath(context, uri.toString()) }
        }
    }
    val display = when {
        settings.downloadPath.isBlank() -> stringResource(R.string.settings_download_path_default)
        settings.downloadPath.startsWith("content://") -> stringResource(R.string.settings_download_path_custom)
        else -> settings.downloadPath
    }
    Column(Modifier.fillMaxWidth()) {
        SettingLabel(stringResource(R.string.settings_download_path))
        SettingSubLabel(stringResource(R.string.settings_download_path_sub))
        Spacer(Modifier.height(10.dp))
        Surface(
            shape = uiShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                display,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SkyPrimaryButton(onClick = { dirLauncher.launch(null) }) {
                Text(stringResource(R.string.settings_download_change))
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = { scope.launch { SettingsStore.setDownloadPath(context, "") } }) {
                Text(stringResource(R.string.settings_download_reset))
            }
        }
    }
}


@Composable
private fun DownloadHistoryCard(settings: AppSettings) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val entries = remember(tick) { DownloadCenter.history(context) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val onOpen: (DownloadCenter.Entry) -> Unit = { entry ->
        val file = File(entry.path)
        if (!file.isFile) {
            Toast.makeText(context, R.string.settings_download_file_missing, Toast.LENGTH_SHORT).show()
        } else {
            openDownloadedFile(
                context,
                OpenFileInfo(fileName = entry.name, uri = null, path = entry.path),
                settings.useOpenWith,
                settings.openWithPackage,
            )
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SettingLabel(stringResource(R.string.settings_download_history), keySettingColor())
                SettingSubLabel(stringResource(R.string.settings_download_history_sub))
            }
            if (entries.isNotEmpty()) {
                Box(
                    Modifier
                        .clip(uiShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        stringResource(R.string.settings_download_history_count, entries.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (entries.isEmpty()) {
            Text(
                stringResource(R.string.settings_download_history_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 18.dp),
            )
        } else {
            LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(entries.size) { i ->
                    DownloadHistoryRow(entries[i], onOpen)
                    if (i < entries.lastIndex) SettingsDivider()
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = { showClearConfirm = true }) {
                    Text(
                        stringResource(R.string.settings_download_history_clear),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.settings_download_clear_title)) },
            text = { Text(stringResource(R.string.settings_download_clear_message, entries.size)) },
            confirmButton = {
                TextButton(onClick = {
                    DownloadCenter.clear(context)
                    tick++
                    showClearConfirm = false
                }) {
                    Text(
                        stringResource(R.string.settings_download_clear_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }
}

@Composable
private fun DownloadHistoryRow(entry: DownloadCenter.Entry, onOpen: (DownloadCenter.Entry) -> Unit) {
    val exists = remember(entry.path) { entry.path.startsWith("content://") || File(entry.path).isFile }
    val sourceLabel = stringResource(
        when (entry.source) {
            DownloadCenter.SOURCE_NOVEL -> R.string.download_source_novel
            else -> R.string.download_source_browser
        },
    )
    val timeLabel = remember(entry.at) {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(entry.at))
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(uiShape(8.dp))
            .clickable(enabled = exists) { onOpen(entry) }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                entry.name,
                style = MaterialTheme.typography.bodyMedium,
                color = if (exists) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    append(DownloadCenter.formattedSize(entry.size))
                    append(" · ")
                    append(sourceLabel)
                    append(" · ")
                    append(timeLabel)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (exists) {
            Text(
                stringResource(R.string.settings_download_open),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}


private data class ToolMetric(val name: String, val count: Int, val avgMs: Long, val fails: Int)

private suspend fun computeToolMetrics(context: Context): List<ToolMetric> {
    val traces = withContext(Dispatchers.IO) {
        AppDatabase.getInstance(context).traceDao().getRecent(TraceRecorder.MAX_TRACES)
    }
    val agg = HashMap<String, LongArray>()
    for (t in traces) {
        for (e in TraceRecorder.decodeEvents(t.eventsJson)) {
            if (e.type != "tool_result" || e.name.isEmpty()) continue
            val a = agg.getOrPut(e.name) { LongArray(3) }
            a[0] += 1
            a[1] += e.durMs
            if (!e.ok) a[2] += 1
        }
    }
    return agg.entries
        .sortedByDescending { it.value[0] }
        .map {
            ToolMetric(
                name = it.key,
                count = it.value[0].toInt(),
                avgMs = if (it.value[0] > 0) it.value[1] / it.value[0] else 0,
                fails = it.value[2].toInt(),
            )
        }
}

@Composable
private fun ToolMetricsCard() {
    val context = LocalContext.current
    val dark = isDark()
    var metrics by remember { mutableStateOf<List<ToolMetric>>(emptyList()) }
    LaunchedEffect(Unit) { metrics = computeToolMetrics(context) }
    SettingLabel(stringResource(R.string.settings_tool_metrics), keySettingColor())
    SettingSubLabel(stringResource(R.string.settings_tool_metrics_sub))
    Spacer(Modifier.height(8.dp))
    if (metrics.isEmpty()) {
        Text(stringResource(R.string.settings_tool_metrics_empty), style = MaterialTheme.typography.labelSmall, color = xmMuted(dark))
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            metrics.forEach { m ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(m.name, style = MaterialTheme.typography.labelMedium, color = xmText(dark))
                    Spacer(Modifier.width(8.dp))
                    Text("x${m.count}", style = MaterialTheme.typography.labelSmall, color = xmMuted(dark))
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.settings_tool_metrics_avg, m.avgMs), style = MaterialTheme.typography.labelSmall, color = xmMuted(dark))
                    if (m.fails > 0) {
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_tool_metrics_fails, m.fails), style = MaterialTheme.typography.labelSmall, color = xmDanger(dark))
                    }
                }
            }
        }
    }
}

@Composable
private fun TraceListCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = isDark()
    var traces by remember { mutableStateOf<List<TraceEntity>>(emptyList()) }
    var openTrace by remember { mutableStateOf<TraceEntity?>(null) }
    LaunchedEffect(Unit) {
        traces = withContext(Dispatchers.IO) {
            AppDatabase.getInstance(context).traceDao().getRecent(20)
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            SettingLabel(stringResource(R.string.settings_traces, TraceRecorder.MAX_TRACES), keySettingColor())
            SettingSubLabel(stringResource(R.string.settings_traces_sub))
        }
        if (traces.isNotEmpty()) {
            TextButton(onClick = {
                scope.launch {
                    withContext(Dispatchers.IO) { AppDatabase.getInstance(context).traceDao().deleteAll() }
                    traces = emptyList()
                }
            }) {
                Text(stringResource(R.string.settings_traces_clear), style = MaterialTheme.typography.labelSmall, color = xmDanger(dark))
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    if (traces.isEmpty()) {
        Text(stringResource(R.string.settings_traces_empty), style = MaterialTheme.typography.labelSmall, color = xmMuted(dark))
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            traces.forEach { t ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(uiShape(8.dp))
                        .clickable { openTrace = t }
                        .padding(vertical = 6.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(t.startedAt)),
                        style = MaterialTheme.typography.labelMedium,
                        color = xmText(dark),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(
                            when (t.status) {
                                "done" -> R.string.settings_trace_status_done
                                "error" -> R.string.settings_trace_status_error
                                "stopped" -> R.string.settings_trace_status_stopped
                                else -> R.string.settings_trace_status_running
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (t.status == "error") xmDanger(dark) else xmMuted(dark),
                    )
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.settings_trace_steps, t.steps), style = MaterialTheme.typography.labelSmall, color = xmMuted(dark))
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Filled.KeyboardArrowRight,
                        null,
                        modifier = Modifier.size(14.dp),
                        tint = xmMuted(dark),
                    )
                }
            }
        }
    }
    openTrace?.let { t -> TraceDetailDialog(t, onDismiss = { openTrace = null }) }
}

@Composable
private fun LogEntryCard(onOpenLogs: () -> Unit) {
    val viewLabel = stringResource(R.string.settings_log_view)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(uiShape(8.dp))
            .clickable(onClick = onOpenLogs)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            SettingLabel(stringResource(R.string.settings_log_entry), keySettingColor())
            SettingSubLabel(stringResource(R.string.settings_log_entry_sub))
        }
        Icon(
            Icons.Filled.KeyboardArrowRight,
            viewLabel,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TraceDetailDialog(trace: TraceEntity, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = isDark()
    val events = remember(trace.traceId) { TraceRecorder.decodeEvents(trace.eventsJson) }
    val summary = stringResource(
        R.string.settings_trace_detail_summary,
        SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(trace.startedAt)),
        trace.status,
        events.size,
    )
    val eventLines = events.map { e -> traceEventLine(e, stringResource(R.string.settings_trace_chars, e.chars)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_trace_detail_title)) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = xmMuted(dark),
                )
                HorizontalDivider(
                    Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                events.forEachIndexed { index, e ->
                    Text(
                        eventLines[index],
                        style = MaterialTheme.typography.labelSmall,
                        color = if (e.ok) xmText(dark) else xmDanger(dark),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    val name = "trace_" + trace.traceId.take(8) + ".json"
                    val saved = withContext(Dispatchers.IO) {
                        DownloadSaver.save(
                            context, name,
                            TraceRecorder.exportJson(trace).toByteArray(Charsets.UTF_8),
                            mime = "application/json",
                        )
                    }
                    val exportOk = context.getString(R.string.settings_trace_export_success, saved)
                    val exportFail = context.getString(R.string.settings_trace_export_failed)
                    Toast.makeText(
                        context,
                        if (saved != null) exportOk else exportFail,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }) { Text(stringResource(R.string.settings_export), color = keySettingColor()) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_close)) } },
    )
}

private fun traceEventLine(e: com.joking.jstudio_app.data.TraceEvent, charsLabel: String): String = buildString {
    append(e.t).append("ms  ").append(e.type)
    if (e.name.isNotEmpty()) append("  ").append(e.name)
    if (e.durMs > 0) append("  ").append(e.durMs).append("ms")
    if (e.chars > 0) append("  ").append(charsLabel)
    if (!e.ok) append("  ✗")
    if (e.detail.isNotEmpty()) append("  ").append(e.detail)
}

private fun toolPackageOverride(current: String, pkg: ToolPackage, enabled: Boolean): String {
    val map = linkedMapOf<String, Boolean>()
    current.split(',', ';').map { it.trim() }.filter { '=' in it }.forEach { token ->
        val key = token.substringBefore('=').trim()
        val value = token.substringAfter('=').trim().lowercase()
        if (key.isNotEmpty()) map[key] = value in setOf("1", "true", "on", "yes")
    }
    map[pkg.id] = enabled
    return map.entries.joinToString(",") { (k, v) -> "$k=${if (v) 1 else 0}" }
}

@Composable
private fun ToolPackagesCard(settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingRisk by remember { mutableStateOf<ToolPackage?>(null) }
    val overrides = settings.toolPackageOverrides

    SettingsCard(modifier = Modifier.settingsCardEnter(0)) {
        ToolPackage.values()
            .filter { it != ToolPackage.CORE }
            .forEachIndexed { index, pkg ->
                if (index > 0) SettingsDivider()
                FeatureToggleRow(
                    label = if (pkg.highRisk) {
                        "${pkg.id} · ${stringResource(R.string.settings_tools_high_risk_warning)}"
                    } else {
                        pkg.id
                    },
                    checked = ToolPackageCatalog.isEnabled(pkg, overrides),
                    onCheckedChange = { enabled ->
                        if (enabled && pkg.highRisk) {
                            pendingRisk = pkg
                        } else {
                            scope.launch {
                                SettingsStore.setToolPackageOverrides(
                                    context,
                                    toolPackageOverride(overrides, pkg, enabled),
                                )
                            }
                        }
                    },
                )
            }
    }

    pendingRisk?.let { pkg ->
        AlertDialog(
            onDismissRequest = { pendingRisk = null },
            title = { Text(stringResource(R.string.settings_tools_risk_title, pkg.id)) },
            text = { Text(stringResource(R.string.settings_tools_risk_message)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingRisk = null
                    scope.launch {
                        SettingsStore.setToolPackageOverrides(
                            context,
                            toolPackageOverride(settings.toolPackageOverrides, pkg, true),
                        )
                    }
                }) {
                    Text(stringResource(R.string.settings_tools_risk_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRisk = null }) {
                    Text(stringResource(R.string.settings_tools_risk_cancel))
                }
            },
        )
    }
}

@Composable
private fun ToolAvailabilityCard(settings: AppSettings) {
    val context = LocalContext.current
    val hidden by ToolAvailabilityGate.hidden.collectAsStateWithLifecycle()
    var enabledCount by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(settings) {
        enabledCount = withContext(Dispatchers.IO) {
            runCatching {
                DefaultToolRegistry(context.applicationContext)
                    .getTools(settings.copy(chatMode = SessionEntity.MODE_AGENT))
                    .size
            }.getOrNull()
        }
    }
    SettingsCard {
        Text(
            stringResource(R.string.settings_tools_enabled_count, enabledCount ?: 0),
            style = MaterialTheme.typography.bodyMedium,
            color = xmText(isSystemInDarkTheme()),
        )
        if (hidden.isEmpty()) {
            SettingSubLabel(stringResource(R.string.settings_tools_all_available))
        } else {
            Spacer(Modifier.height(6.dp))
            SettingSubLabel(stringResource(R.string.settings_tools_hidden_title))
            hidden.forEach { item ->
                Text(
                    stringResource(R.string.settings_tools_hidden_item, item.name, item.reason),
                    style = MaterialTheme.typography.bodySmall,
                    color = xmMuted(isSystemInDarkTheme()),
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ToolAuditCard() {
    val events by ToolAuditStore.events.collectAsStateWithLifecycle()
    val dark = isDark()
    SettingsCard {
        Row(
            Modifier.fillMaxWidth().padding(bottom = if (events.isEmpty()) 0.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (events.isEmpty()) {
                    Text(
                        stringResource(R.string.settings_tools_audit_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = xmMuted(dark),
                    )
                } else {
                    Text(
                        stringResource(R.string.settings_tools_audit_count, events.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = xmText(dark),
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        stringResource(R.string.settings_tools_audit_recent_hint, minOf(20, events.size)),
                        style = MaterialTheme.typography.labelSmall,
                        color = xmMuted(dark),
                    )
                }
            }
            if (events.isNotEmpty()) {
                TextButton(
                    onClick = { ToolAuditStore.clear() },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                ) {
                    Icon(Icons.Filled.Delete, null, Modifier.size(15.dp), tint = xmDanger(dark))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.settings_tools_audit_clear),
                        style = MaterialTheme.typography.labelMedium,
                        color = xmDanger(dark),
                    )
                }
            }
        }
        if (events.isNotEmpty()) {
            events.takeLast(20).reversed().forEachIndexed { index, e ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${e.tool} · ${e.sideEffect} · ${e.decision}",
                            style = MaterialTheme.typography.labelMedium,
                            color = xmText(dark),
                        )
                        Text(
                            SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(e.at)) +
                                "  ${e.durationMs}ms" + if (e.resultChars > 0) "  ${e.resultChars} chars" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = xmMuted(dark),
                        )
                    }
                }
            }
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScreenControlCard(settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = isDark()
    var permRefresh by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permRefresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val phonePerms = listOf(
        AppPermission.ACCESSIBILITY,
        AppPermission.NOTIFICATION_LISTENER,
        AppPermission.OVERLAY,
    )
    val rows = remember(permRefresh) { phonePerms.map { it to it.state(context) } }
    val missing = rows.filter { it.second != PermissionState.GRANTED }.map { it.first }
    val onGo: (AppPermission) -> Unit = { perm ->
        val intent = perm.jumpIntent(context)
        if (intent != null) {
            val opened = runCatching { context.startActivity(intent) }.isSuccess
            if (!opened) {
                Toast.makeText(context, R.string.permission_cannot_open, Toast.LENGTH_SHORT).show()
            }
        }
    }
    var showPermRequired by remember { mutableStateOf(false) }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf(
            "off" to R.string.settings_access_mode_off,
            "observe" to R.string.settings_access_mode_observe,
            "control" to R.string.settings_access_mode_control,
        ).forEach { (key, labelRes) ->
            FilterChip(
                selected = settings.accessMode == key,
                onClick = {
                    if (key != "off" && missing.isNotEmpty()) {
                        showPermRequired = true
                    } else {
                        scope.launch { SettingsStore.setAccessMode(context, key) }
                    }
                },
                label = { Text(stringResource(labelRes), style = MaterialTheme.typography.labelMedium) },
            )
        }
    }
    Spacer(Modifier.height(6.dp))
    Text(
        stringResource(
            when (settings.accessMode) {
                "observe" -> R.string.settings_access_mode_observe_desc
                "control" -> R.string.settings_access_mode_control_desc
                else -> R.string.settings_access_mode_off_desc
            },
        ),
        style = MaterialTheme.typography.bodySmall,
        color = xmMuted(dark),
    )
    Spacer(Modifier.height(10.dp))
    val grantedCount = rows.count { it.second == PermissionState.GRANTED }
    Text(
        stringResource(R.string.settings_perm_summary, grantedCount, rows.size),
        style = MaterialTheme.typography.labelMedium,
        color = if (grantedCount == rows.size) xmPrimary(dark) else xmDanger(dark),
    )
    Spacer(Modifier.height(4.dp))
    rows.forEachIndexed { index, (perm, state) ->
        if (index > 0) SettingsDivider()
        PermissionRow(perm = perm, state = state, dark = dark, onGo = onGo)
    }
    if (settings.accessMode != "off") {
        SettingsDivider()
        FeatureToggleRow(
            label = stringResource(R.string.settings_always_allow_screen),
            checked = settings.alwaysAllowScreenActions,
            onCheckedChange = { on ->
                if (!on) com.joking.jstudio_app.agent.AlwaysAllowScreenActions.revoke()
                scope.launch { SettingsStore.setAlwaysAllowScreenActions(context, on) }
            },
        )
    }

    if (showPermRequired) {
        AlertDialog(
            onDismissRequest = { showPermRequired = false },
            title = { Text(stringResource(R.string.screen_control_perm_required_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.screen_control_perm_required_message))
                    missing.forEach { perm ->
                        Text(
                            "· " + stringResource(perm.nameRes),
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showPermRequired = false
                    missing.firstOrNull()?.let(onGo)
                }) { Text(stringResource(R.string.screen_control_perm_go)) }
            },
            dismissButton = {
                TextButton(onClick = { showPermRequired = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }
}

@Composable
private fun PermissionCard() {
    val context = LocalContext.current
    val dark = isDark()
    var refreshKey by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val items = remember(refreshKey) {
        AppPermission.visible().map { it to it.state(context) }
    }
    val onGo: (AppPermission) -> Unit = { perm ->
        val intent = perm.jumpIntent(context)
        if (intent != null) {
            val opened = runCatching { context.startActivity(intent) }.isSuccess
            if (!opened) {
                Toast.makeText(context, R.string.permission_cannot_open, Toast.LENGTH_SHORT).show()
            }
        }
    }
    items.forEachIndexed { index, (perm, state) ->
        if (index > 0) {
            SettingsDivider()
        }
        PermissionRow(perm = perm, state = state, dark = dark, onGo = onGo)
    }
}

@Composable
private fun PermissionRow(
    perm: AppPermission,
    state: PermissionState,
    dark: Boolean,
    onGo: (AppPermission) -> Unit,
) {
    val context = LocalContext.current
    val stateText = when (state) {
        PermissionState.GRANTED -> stringResource(R.string.permission_granted)
        PermissionState.NOT_GRANTED -> stringResource(R.string.permission_not_granted)
        PermissionState.NOT_INSTALLED -> stringResource(R.string.permission_not_installed)
        PermissionState.RUNTIME -> stringResource(R.string.permission_runtime)
        PermissionState.NOT_AVAILABLE -> stringResource(R.string.permission_not_available)
    }
    val stateColor = when (state) {
        PermissionState.GRANTED -> MaterialTheme.colorScheme.primary
        PermissionState.NOT_GRANTED -> xmDanger(dark)
        PermissionState.NOT_INSTALLED,
        PermissionState.RUNTIME,
        PermissionState.NOT_AVAILABLE,
        -> xmMuted(dark)
    }
    val jumpable = perm.jumpIntent(context) != null
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            SettingLabel(stringResource(perm.nameRes), keySettingColor())
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier
                    .clip(uiShape(6.dp))
                    .background(stateColor.copy(alpha = 0.12f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    stateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = stateColor,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        if (jumpable) {
            TextButton(onClick = { onGo(perm) }) {
                Text(
                    stringResource(
                        if (state == PermissionState.GRANTED) R.string.permission_go
                        else R.string.permission_go_enable,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun isDark(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
private fun xmText(dark: Boolean): Color = AppColors.text(dark, LocalUiStyle.current)

@Composable
private fun xmPrimary(dark: Boolean): Color = AppColors.primary(dark, LocalUiStyle.current)

@Composable
private fun xmMuted(dark: Boolean): Color = AppColors.muted(dark, LocalUiStyle.current)

@Composable
private fun xmDanger(dark: Boolean): Color = AppColors.danger(dark, LocalUiStyle.current)
