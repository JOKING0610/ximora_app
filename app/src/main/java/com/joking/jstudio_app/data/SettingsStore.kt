package com.joking.jstudio_app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.joking.jstudio_app.util.LocaleHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

data class AppSettings(
    val theme: String = "system",
    val uiStyle: String = "flat",
    val language: String = "system",
    val customThemeColor: String = "",
    val cornerRadius: Int = 16,
    val borderWidth: Int = 1,
    val uiAnimations: String = "full",
    val dynamicColorEnabled: Boolean = false,
    val userBubbleColor: String = "",
    val assistantBubbleColor: String = "",
    val errorBubbleColor: String = "",
    val bubbleStyle: String = "filled",
    val fontColor: String = "",
    val dynamicFontColor: Boolean = true,
    val pageBgColor: String = "",
    val surfaceColor: String = "",
    val inputBarColor: String = "",
    val topBarColor: String = "",
    val subTextColor: String = "",
    val borderColor: String = "",
    val thinking: Boolean = true,
    val thinkingStrength: String = "medium",
    val approvalMode: String = "manual",
    val temperature: Float = 0.7f,
    val maxSteps: Int = Int.MAX_VALUE,
    val memoryEnabled: Boolean = true,
    val summaryMaxChars: Int = MemoryRepository.DEFAULT_MAX_SUMMARY_CHARS,
    val openLastSession: Boolean = true,
    val browserEnabled: Boolean = true,
    val showThinking: Boolean = true,
    val showTools: Boolean = true,
    val avatarPath: String = "",
    val welcomeEnabled: Boolean = false,
    val navJumpEnabled: Boolean = true,
    val navJumpPosition: String = "bottom",
    val overlayTransparent: Boolean = true,
    val floatingBallEnabled: Boolean = true,
    val floatingBallSize: Int = SettingsStore.FLOATING_BALL_SIZE_DEFAULT,
    val showScrollBottom: Boolean = true,
    val backgroundEnabled: Boolean = false,
    val backgroundPath: String = "",
    val backgroundOpacity: Float = 1f,
    val backgroundBlur: Int = 0,
    val backgroundDim: Float = 0f,
    val backgroundOffsetX: Float = 0f,
    val backgroundOffsetY: Float = 0f,
    val backgroundScale: Float = 1f,
    val backgroundBrightness: Float = 1f,
    val backgroundVolume: Float = 0f,
    val backgroundRotation: Int = 0,
    val backgroundMirrorH: Boolean = false,
    val backgroundMirrorV: Boolean = false,
    val chatFontScale: Float = 1f,
    val chatFont: String = "system",
    val chatLineHeight: Float = 1f,
    val downloadPath: String = "",
    val openWithPackage: String = "",
    val openWithLabel: String = "",
    val useOpenWith: Boolean = false,
    val customPrompt: String = "",
    val compressThresholdPercent: Int = SettingsStore.COMPRESSION_THRESHOLD_DEFAULT,
    val redactEnabled: Boolean = false,
    val replyNotifyEnabled: Boolean = true,
    val accessMode: String = "off",
    val chatMode: String = SessionEntity.MODE_AGENT,
    val projectionEnabled: Boolean = false,
    val alwaysAllowScreenActions: Boolean = false,
    val builderLanguage: String = "kotlin",
    val toolchainUrl: String = "",
    val nodeRuntimeUrl: String = "",
    val pythonRuntimeUrl: String = "",
    val builderAutoFixLimit: Int = Int.MAX_VALUE,
    val installMode: String = "standard",
    val apkExportPath: String = "",
    val selectedModelId: String = "",
    val toolPackageOverrides: String = "",
)

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "app_settings")

object SettingsStore {

    const val COMPRESSION_THRESHOLD_MIN = 30

    const val COMPRESSION_THRESHOLD_MAX = 90

    const val COMPRESSION_THRESHOLD_DEFAULT = 60

    const val FLOATING_BALL_SIZE_MIN = 40

    const val FLOATING_BALL_SIZE_MAX = 80

    const val FLOATING_BALL_SIZE_DEFAULT = 56

    const val BUILDER_AUTOFIX_MIN = 0

    const val BUILDER_AUTOFIX_MAX = Int.MAX_VALUE

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val UI_STYLE = stringPreferencesKey("ui_style")
        val LANGUAGE = stringPreferencesKey("app_language")
        val CUSTOM_THEME_COLOR = stringPreferencesKey("custom_theme_color")
        val CORNER_RADIUS = intPreferencesKey("corner_radius")
        val BORDER_WIDTH = intPreferencesKey("border_width")
        val UI_ANIMATIONS = stringPreferencesKey("ui_animations")
        val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        val USER_BUBBLE_COLOR = stringPreferencesKey("user_bubble_color")
        val ASSISTANT_BUBBLE_COLOR = stringPreferencesKey("assistant_bubble_color")
        val ERROR_BUBBLE_COLOR = stringPreferencesKey("error_bubble_color")
        val BUBBLE_STYLE = stringPreferencesKey("bubble_style")
        val FONT_COLOR = stringPreferencesKey("font_color")
        val DYNAMIC_FONT_COLOR = booleanPreferencesKey("dynamic_font_color")
        val PAGE_BG_COLOR = stringPreferencesKey("page_bg_color")
        val SURFACE_COLOR = stringPreferencesKey("surface_color")
        val INPUT_BAR_COLOR = stringPreferencesKey("input_bar_color")
        val TOP_BAR_COLOR = stringPreferencesKey("top_bar_color")
        val SUB_TEXT_COLOR = stringPreferencesKey("sub_text_color")
        val BORDER_COLOR = stringPreferencesKey("border_color")
        val THINKING = booleanPreferencesKey("thinking")
        val THINKING_STRENGTH = stringPreferencesKey("thinking_strength")
        val APPROVAL_MODE = stringPreferencesKey("approval_mode")
        val TEMPERATURE = floatPreferencesKey("temperature")
        val MAX_STEPS = intPreferencesKey("max_steps")
        val TOOLCHAIN_RELEASE_TIME = longPreferencesKey("toolchain_release_time")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val SUMMARY_MAX_CHARS = intPreferencesKey("summary_max_chars")
        val OPEN_LAST_SESSION = booleanPreferencesKey("open_last_session")
        val BROWSER_ENABLED = booleanPreferencesKey("browser_enabled")
        val SHOW_THINKING = booleanPreferencesKey("show_thinking")
        val SHOW_TOOLS = booleanPreferencesKey("show_tools")
        val AVATAR_PATH = stringPreferencesKey("avatar_path")
        val WELCOME_ENABLED = booleanPreferencesKey("welcome_enabled")
        val NAV_JUMP_ENABLED = booleanPreferencesKey("nav_jump_enabled")
        val NAV_JUMP_POSITION = stringPreferencesKey("nav_jump_position")
        val SHOW_SCROLL_BOTTOM = booleanPreferencesKey("show_scroll_bottom")
        val OVERLAY_TRANSPARENT = booleanPreferencesKey("overlay_transparent")
        val FLOATING_BALL_ENABLED = booleanPreferencesKey("floating_ball_enabled")
        val FLOATING_BALL_SIZE = intPreferencesKey("floating_ball_size")
        val BACKGROUND_ENABLED = booleanPreferencesKey("background_enabled")
        val BACKGROUND_PATH = stringPreferencesKey("background_path")
        val BACKGROUND_OPACITY = floatPreferencesKey("background_opacity")
        val BACKGROUND_BLUR = intPreferencesKey("background_blur")
        val BACKGROUND_DIM = floatPreferencesKey("background_dim")
        val BACKGROUND_OFFSET_X = floatPreferencesKey("background_offset_x")
        val BACKGROUND_OFFSET_Y = floatPreferencesKey("background_offset_y")
        val BACKGROUND_SCALE = floatPreferencesKey("background_scale")
        val BACKGROUND_BRIGHTNESS = floatPreferencesKey("background_brightness")
        val BACKGROUND_VOLUME = floatPreferencesKey("background_volume")
        val BACKGROUND_ROTATION = intPreferencesKey("background_rotation")
        val BACKGROUND_MIRROR_H = booleanPreferencesKey("background_mirror_h")
        val BACKGROUND_MIRROR_V = booleanPreferencesKey("background_mirror_v")
        val CHAT_FONT_SCALE = floatPreferencesKey("chat_font_scale")
        val CHAT_FONT = stringPreferencesKey("chat_font")
        val CHAT_LINE_HEIGHT = floatPreferencesKey("chat_line_height")
        val DOWNLOAD_PATH = stringPreferencesKey("download_path")
        val OPEN_WITH_PACKAGE = stringPreferencesKey("open_with_package")
        val OPEN_WITH_LABEL = stringPreferencesKey("open_with_label")
        val USE_OPEN_WITH = booleanPreferencesKey("use_open_with")
        val CUSTOM_PROMPT = stringPreferencesKey("custom_prompt")
        val COMPRESSION_THRESHOLD = intPreferencesKey("compress_threshold_percent")
        val REDACT_ENABLED = booleanPreferencesKey("redact_enabled")
        val REPLY_NOTIFY_ENABLED = booleanPreferencesKey("reply_notify_enabled")
        val ACCESS_MODE = stringPreferencesKey("access_mode")
        val CHAT_MODE = stringPreferencesKey("chat_mode")
        val PROJECTION_ENABLED = booleanPreferencesKey("projection_enabled")
        val ALWAYS_ALLOW_SCREEN_ACTIONS = booleanPreferencesKey("always_allow_screen_actions")
        val BUILDER_LANGUAGE = stringPreferencesKey("builder_language")
        val TOOLCHAIN_URL = stringPreferencesKey("toolchain_url")
        val NODE_RUNTIME_URL = stringPreferencesKey("node_runtime_url")
        val PYTHON_RUNTIME_URL = stringPreferencesKey("python_runtime_url")
        val BUILDER_AUTOFIX_LIMIT = intPreferencesKey("builder_autofix_limit")
        val INSTALL_MODE = stringPreferencesKey("install_mode")
        val APK_EXPORT_PATH = stringPreferencesKey("apk_export_path")
        val SELECTED_MODEL_ID = stringPreferencesKey("selected_model_id")
        val TOOL_PACKAGE_OVERRIDES = stringPreferencesKey("tool_package_overrides")
    }

    fun settingsFlow(context: Context): Flow<AppSettings> =
        context.settingsDataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .map { it.toAppSettings() }

    suspend fun getSettings(context: Context): AppSettings =
        context.settingsDataStore.data.first().toAppSettings()


    suspend fun setTheme(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.THEME] = value }

    suspend fun setUiStyle(context: Context, value: String) =
        context.settingsDataStore.edit {
            it[Keys.UI_STYLE] = if (value in UI_STYLE_KEYS) value else "flat"
        }

    private val UI_STYLE_KEYS = setOf("flat", "neumorphic")

    suspend fun setLanguage(context: Context, value: String) {
        val normalized = if (value == "system" || value == "zh" || value == "en") value else "system"
        LocaleHelper.cacheLanguage(context, normalized)
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = normalized }
    }

    suspend fun setCustomThemeColor(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.CUSTOM_THEME_COLOR] = value }

    suspend fun setCornerRadius(context: Context, value: Int) =
        context.settingsDataStore.edit { it[Keys.CORNER_RADIUS] = value.coerceIn(8, 24) }

    suspend fun setBorderWidth(context: Context, value: Int) =
        context.settingsDataStore.edit { it[Keys.BORDER_WIDTH] = value.coerceIn(0, 3) }

    suspend fun setUiAnimations(context: Context, value: String) =
        context.settingsDataStore.edit {
            it[Keys.UI_ANIMATIONS] = if (value == "reduced" || value == "off") value else "full"
        }

    suspend fun setDynamicColorEnabled(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.DYNAMIC_COLOR_ENABLED] = value }

    private fun normalizeColor(value: String): String =
        if (value.matches(Regex("^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$"))) value else ""

    suspend fun setUserBubbleColor(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.USER_BUBBLE_COLOR] = normalizeColor(value) }

    suspend fun setAssistantBubbleColor(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.ASSISTANT_BUBBLE_COLOR] = normalizeColor(value) }

    suspend fun setErrorBubbleColor(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.ERROR_BUBBLE_COLOR] = normalizeColor(value) }

    suspend fun setBubbleStyle(context: Context, value: String) =
        context.settingsDataStore.edit {
            it[Keys.BUBBLE_STYLE] = if (value in BUBBLE_STYLE_KEYS) value else "filled"
        }

    private val BUBBLE_STYLE_KEYS = setOf("filled", "outline", "off")

    suspend fun setFontColor(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.FONT_COLOR] = normalizeColor(value) }

    suspend fun setDynamicFontColor(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.DYNAMIC_FONT_COLOR] = value }

    suspend fun setPageBgColor(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.PAGE_BG_COLOR] = normalizeColor(value) }

    suspend fun setSurfaceColor(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.SURFACE_COLOR] = normalizeColor(value) }

    suspend fun setInputBarColor(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.INPUT_BAR_COLOR] = normalizeColor(value) }

    suspend fun setTopBarColor(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.TOP_BAR_COLOR] = normalizeColor(value) }

    suspend fun setSubTextColor(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.SUB_TEXT_COLOR] = normalizeColor(value) }

    suspend fun setBorderColor(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.BORDER_COLOR] = normalizeColor(value) }

    suspend fun setThinking(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.THINKING] = value }

    suspend fun setThinkingStrength(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.THINKING_STRENGTH] = value }

    suspend fun setApprovalMode(context: Context, value: String) =
        context.settingsDataStore.edit {
            it[Keys.APPROVAL_MODE] = if (value in APPROVAL_MODE_KEYS) value else "manual"
        }

    private val APPROVAL_MODE_KEYS = setOf("manual", "auto", "full")

    suspend fun setTemperature(context: Context, value: Float) =
        context.settingsDataStore.edit { it[Keys.TEMPERATURE] = value }

    suspend fun setMaxSteps(context: Context, value: Int) =
        context.settingsDataStore.edit { it[Keys.MAX_STEPS] = value }

    suspend fun setToolchainReleaseTime(context: Context, value: Long) =
        context.settingsDataStore.edit { it[Keys.TOOLCHAIN_RELEASE_TIME] = value }

    suspend fun getToolchainReleaseTime(context: Context): Long =
        context.settingsDataStore.data.first()[Keys.TOOLCHAIN_RELEASE_TIME] ?: 0L

    suspend fun setOnboardingDone(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.ONBOARDING_DONE] = value }

    suspend fun getOnboardingDone(context: Context): Boolean =
        context.settingsDataStore.data.first()[Keys.ONBOARDING_DONE] ?: false

    suspend fun setMemoryEnabled(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.MEMORY_ENABLED] = value }

    suspend fun setSummaryMaxChars(context: Context, value: Int) =
        context.settingsDataStore.edit { it[Keys.SUMMARY_MAX_CHARS] = MemoryRepository.clampSummaryChars(value) }

    suspend fun setOpenLastSession(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.OPEN_LAST_SESSION] = value }

    suspend fun setBrowserEnabled(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.BROWSER_ENABLED] = value }

    suspend fun setToolPackageOverrides(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.TOOL_PACKAGE_OVERRIDES] = value.trim() }

    suspend fun setShowThinking(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.SHOW_THINKING] = value }

    suspend fun setShowTools(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.SHOW_TOOLS] = value }

    suspend fun setAvatarPath(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.AVATAR_PATH] = value }

    suspend fun setWelcomeEnabled(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.WELCOME_ENABLED] = value }

    suspend fun setNavJumpEnabled(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.NAV_JUMP_ENABLED] = value }

    suspend fun setNavJumpPosition(context: Context, value: String) =
        context.settingsDataStore.edit {
            it[Keys.NAV_JUMP_POSITION] = if (value in setOf("bottom", "left", "right")) value else "bottom"
        }

    suspend fun setShowScrollBottom(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.SHOW_SCROLL_BOTTOM] = value }

    suspend fun setOverlayTransparent(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.OVERLAY_TRANSPARENT] = value }

    suspend fun setFloatingBallEnabled(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.FLOATING_BALL_ENABLED] = value }

    suspend fun setFloatingBallSize(context: Context, value: Int) =
        context.settingsDataStore.edit {
            it[Keys.FLOATING_BALL_SIZE] = value.coerceIn(FLOATING_BALL_SIZE_MIN, FLOATING_BALL_SIZE_MAX)
        }

    suspend fun setBackgroundEnabled(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.BACKGROUND_ENABLED] = value }

    suspend fun setBackgroundPath(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.BACKGROUND_PATH] = value }

    suspend fun setBackgroundOpacity(context: Context, value: Float) =
        context.settingsDataStore.edit { it[Keys.BACKGROUND_OPACITY] = value }

    suspend fun setBackgroundBlur(context: Context, value: Int) =
        context.settingsDataStore.edit { it[Keys.BACKGROUND_BLUR] = value }

    suspend fun setBackgroundDim(context: Context, value: Float) =
        context.settingsDataStore.edit { it[Keys.BACKGROUND_DIM] = value }

    suspend fun setBackgroundCrop(
        context: Context,
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        rotation: Int = 0,
        mirrorH: Boolean = false,
        mirrorV: Boolean = false,
    ) = context.settingsDataStore.edit { p ->
        p[Keys.BACKGROUND_SCALE] = scale.coerceIn(0.1f, 4f)
        p[Keys.BACKGROUND_OFFSET_X] = offsetX.coerceIn(-1f, 1f)
        p[Keys.BACKGROUND_OFFSET_Y] = offsetY.coerceIn(-1f, 1f)
        p[Keys.BACKGROUND_ROTATION] = rotation % 360
        p[Keys.BACKGROUND_MIRROR_H] = mirrorH
        p[Keys.BACKGROUND_MIRROR_V] = mirrorV
    }

    suspend fun setBackgroundBrightness(context: Context, value: Float) =
        context.settingsDataStore.edit { it[Keys.BACKGROUND_BRIGHTNESS] = value.coerceIn(0.3f, 1.5f) }

    suspend fun setBackgroundVolume(context: Context, value: Float) =
        context.settingsDataStore.edit { it[Keys.BACKGROUND_VOLUME] = value.coerceIn(0f, 1f) }

    suspend fun setBackgroundRotation(context: Context, value: Int) =
        context.settingsDataStore.edit { it[Keys.BACKGROUND_ROTATION] = value % 360 }

    suspend fun setBackgroundMirrorH(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.BACKGROUND_MIRROR_H] = value }

    suspend fun setBackgroundMirrorV(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.BACKGROUND_MIRROR_V] = value }

    suspend fun setChatFontScale(context: Context, value: Float) =
        context.settingsDataStore.edit { it[Keys.CHAT_FONT_SCALE] = value.coerceIn(0.5f, 1.4f) }

    suspend fun setChatFont(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.CHAT_FONT] = value }

    suspend fun setChatLineHeight(context: Context, value: Float) =
        context.settingsDataStore.edit { it[Keys.CHAT_LINE_HEIGHT] = value.coerceIn(1f, 2f) }

    suspend fun setDownloadPath(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.DOWNLOAD_PATH] = value.trim() }

    suspend fun setOpenWith(context: Context, packageName: String, label: String) =
        context.settingsDataStore.edit {
            it[Keys.OPEN_WITH_PACKAGE] = packageName
            it[Keys.OPEN_WITH_LABEL] = label
        }

    suspend fun setUseOpenWith(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.USE_OPEN_WITH] = value }

    suspend fun setCustomPrompt(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.CUSTOM_PROMPT] = value }

    suspend fun setCompressThresholdPercent(context: Context, value: Int) =
        context.settingsDataStore.edit {
            it[Keys.COMPRESSION_THRESHOLD] = value.coerceIn(COMPRESSION_THRESHOLD_MIN, COMPRESSION_THRESHOLD_MAX)
        }

    suspend fun setRedactEnabled(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.REDACT_ENABLED] = value }

    suspend fun setReplyNotifyEnabled(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.REPLY_NOTIFY_ENABLED] = value }

    suspend fun setAccessMode(context: Context, value: String) =
        context.settingsDataStore.edit {
            it[Keys.ACCESS_MODE] = if (value == "observe" || value == "control") value else "off"
        }

    fun chatModeFlow(context: Context): Flow<String> =
        context.settingsDataStore.data.map { it[Keys.CHAT_MODE] ?: SessionEntity.MODE_AGENT }

    suspend fun setChatMode(context: Context, value: String) =
        context.settingsDataStore.edit {
            it[Keys.CHAT_MODE] = if (value == SessionEntity.MODE_CHAT) SessionEntity.MODE_CHAT else SessionEntity.MODE_AGENT
        }

    suspend fun setProjectionEnabled(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.PROJECTION_ENABLED] = value }

    suspend fun setAlwaysAllowScreenActions(context: Context, value: Boolean) =
        context.settingsDataStore.edit { it[Keys.ALWAYS_ALLOW_SCREEN_ACTIONS] = value }

    suspend fun setBuilderLanguage(context: Context, value: String) =
        context.settingsDataStore.edit {
            it[Keys.BUILDER_LANGUAGE] = if (value == "kotlin") "kotlin" else "java"
        }

    suspend fun setToolchainUrl(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.TOOLCHAIN_URL] = value.trim() }

    suspend fun setNodeRuntimeUrl(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.NODE_RUNTIME_URL] = value.trim() }

    suspend fun setPythonRuntimeUrl(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.PYTHON_RUNTIME_URL] = value.trim() }

    suspend fun setBuilderAutoFixLimit(context: Context, value: Int) =
        context.settingsDataStore.edit {
            it[Keys.BUILDER_AUTOFIX_LIMIT] = value.coerceIn(BUILDER_AUTOFIX_MIN, BUILDER_AUTOFIX_MAX)
        }

    suspend fun setInstallMode(context: Context, value: String) =
        context.settingsDataStore.edit {
            it[Keys.INSTALL_MODE] = if (value == "silent") "silent" else "standard"
        }

    suspend fun setApkExportPath(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.APK_EXPORT_PATH] = value.trim() }

    suspend fun setSelectedModelId(context: Context, value: String) =
        context.settingsDataStore.edit { it[Keys.SELECTED_MODEL_ID] = value.trim() }


    private fun Preferences.toAppSettings(): AppSettings = AppSettings(
        theme = this[Keys.THEME] ?: "system",
        uiStyle = (this[Keys.UI_STYLE] ?: "flat").let { if (it in UI_STYLE_KEYS) it else "flat" },
        language = (this[Keys.LANGUAGE] ?: "system").let { if (it == "system" || it == "zh" || it == "en") it else "system" },
        customThemeColor = this[Keys.CUSTOM_THEME_COLOR] ?: "",
        cornerRadius = (this[Keys.CORNER_RADIUS] ?: 16).coerceIn(8, 24),
        borderWidth = (this[Keys.BORDER_WIDTH] ?: 1).coerceIn(0, 3),
        uiAnimations = (this[Keys.UI_ANIMATIONS] ?: "full")
            .let { if (it == "reduced" || it == "off") it else "full" },
        dynamicColorEnabled = this[Keys.DYNAMIC_COLOR_ENABLED] ?: false,
        userBubbleColor = (this[Keys.USER_BUBBLE_COLOR] ?: "").let { s ->
            if (s.matches(Regex("^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$"))) s else ""
        },
        assistantBubbleColor = (this[Keys.ASSISTANT_BUBBLE_COLOR] ?: "").let { s ->
            if (s.matches(Regex("^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$"))) s else ""
        },
        errorBubbleColor = (this[Keys.ERROR_BUBBLE_COLOR] ?: "").let { s ->
            if (s.matches(Regex("^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$"))) s else ""
        },
        bubbleStyle = (this[Keys.BUBBLE_STYLE] ?: "filled").let { if (it in BUBBLE_STYLE_KEYS) it else "filled" },
        fontColor = normalizeColor(this[Keys.FONT_COLOR] ?: ""),
        dynamicFontColor = this[Keys.DYNAMIC_FONT_COLOR] ?: true,
        pageBgColor = normalizeColor(this[Keys.PAGE_BG_COLOR] ?: ""),
        surfaceColor = normalizeColor(this[Keys.SURFACE_COLOR] ?: ""),
        inputBarColor = normalizeColor(this[Keys.INPUT_BAR_COLOR] ?: ""),
        topBarColor = normalizeColor(this[Keys.TOP_BAR_COLOR] ?: ""),
        subTextColor = normalizeColor(this[Keys.SUB_TEXT_COLOR] ?: ""),
        borderColor = normalizeColor(this[Keys.BORDER_COLOR] ?: ""),
        thinking = this[Keys.THINKING] ?: true,
        thinkingStrength = this[Keys.THINKING_STRENGTH] ?: "medium",
        approvalMode = (this[Keys.APPROVAL_MODE] ?: "manual")
            .let { if (it in APPROVAL_MODE_KEYS) it else "manual" },
        temperature = 0.7f,
        maxSteps = Int.MAX_VALUE,
        memoryEnabled = this[Keys.MEMORY_ENABLED] ?: true,
        summaryMaxChars = MemoryRepository.clampSummaryChars(
            this[Keys.SUMMARY_MAX_CHARS] ?: MemoryRepository.DEFAULT_MAX_SUMMARY_CHARS,
        ),
        openLastSession = this[Keys.OPEN_LAST_SESSION] ?: true,
        browserEnabled = this[Keys.BROWSER_ENABLED] ?: true,
        showThinking = this[Keys.SHOW_THINKING] ?: true,
        showTools = this[Keys.SHOW_TOOLS] ?: true,
        avatarPath = this[Keys.AVATAR_PATH] ?: "",
        welcomeEnabled = this[Keys.WELCOME_ENABLED] ?: false,
        navJumpEnabled = this[Keys.NAV_JUMP_ENABLED] ?: true,
        navJumpPosition = this[Keys.NAV_JUMP_POSITION]?.takeIf { it in setOf("bottom", "left", "right") }
            ?: "bottom",
        showScrollBottom = this[Keys.SHOW_SCROLL_BOTTOM] ?: true,
        overlayTransparent = this[Keys.OVERLAY_TRANSPARENT] ?: true,
        floatingBallEnabled = this[Keys.FLOATING_BALL_ENABLED] ?: true,
        floatingBallSize = (this[Keys.FLOATING_BALL_SIZE] ?: FLOATING_BALL_SIZE_DEFAULT)
            .coerceIn(FLOATING_BALL_SIZE_MIN, FLOATING_BALL_SIZE_MAX),
        backgroundEnabled = this[Keys.BACKGROUND_ENABLED] ?: false,
        backgroundPath = this[Keys.BACKGROUND_PATH] ?: "",
        backgroundOpacity = this[Keys.BACKGROUND_OPACITY] ?: 1f,
        backgroundBlur = this[Keys.BACKGROUND_BLUR] ?: 0,
        backgroundDim = this[Keys.BACKGROUND_DIM] ?: 0f,
        backgroundOffsetX = this[Keys.BACKGROUND_OFFSET_X] ?: 0f,
        backgroundOffsetY = this[Keys.BACKGROUND_OFFSET_Y] ?: 0f,
        backgroundScale = this[Keys.BACKGROUND_SCALE] ?: 1f,
        backgroundBrightness = 1f,
        backgroundVolume = this[Keys.BACKGROUND_VOLUME] ?: 0f,
        backgroundRotation = this[Keys.BACKGROUND_ROTATION] ?: 0,
        backgroundMirrorH = this[Keys.BACKGROUND_MIRROR_H] ?: false,
        backgroundMirrorV = this[Keys.BACKGROUND_MIRROR_V] ?: false,
        chatFontScale = (this[Keys.CHAT_FONT_SCALE] ?: 1f).coerceIn(0.5f, 1.4f),
        chatFont = this[Keys.CHAT_FONT] ?: "system",
        chatLineHeight = this[Keys.CHAT_LINE_HEIGHT] ?: 1f,
        downloadPath = this[Keys.DOWNLOAD_PATH] ?: "",
        openWithPackage = this[Keys.OPEN_WITH_PACKAGE] ?: "",
        openWithLabel = this[Keys.OPEN_WITH_LABEL] ?: "",
        useOpenWith = this[Keys.USE_OPEN_WITH] ?: false,
        customPrompt = this[Keys.CUSTOM_PROMPT] ?: "",
        compressThresholdPercent = (this[Keys.COMPRESSION_THRESHOLD] ?: COMPRESSION_THRESHOLD_DEFAULT)
            .coerceIn(COMPRESSION_THRESHOLD_MIN, COMPRESSION_THRESHOLD_MAX),
        redactEnabled = this[Keys.REDACT_ENABLED] ?: false,
        replyNotifyEnabled = this[Keys.REPLY_NOTIFY_ENABLED] ?: true,
        accessMode = (this[Keys.ACCESS_MODE] ?: "off").let { if (it == "observe" || it == "control") it else "off" },
        projectionEnabled = this[Keys.PROJECTION_ENABLED] ?: false,
        alwaysAllowScreenActions = this[Keys.ALWAYS_ALLOW_SCREEN_ACTIONS] ?: false,
        builderLanguage = (this[Keys.BUILDER_LANGUAGE] ?: "kotlin").let { if (it == "java") "java" else "kotlin" },
        toolchainUrl = this[Keys.TOOLCHAIN_URL] ?: "",
        nodeRuntimeUrl = this[Keys.NODE_RUNTIME_URL] ?: "",
        pythonRuntimeUrl = this[Keys.PYTHON_RUNTIME_URL] ?: "",
        builderAutoFixLimit = Int.MAX_VALUE,
        installMode = (this[Keys.INSTALL_MODE] ?: "standard").let { if (it == "silent") "silent" else "standard" },
        apkExportPath = this[Keys.APK_EXPORT_PATH] ?: "",
        selectedModelId = this[Keys.SELECTED_MODEL_ID] ?: "",
        toolPackageOverrides = this[Keys.TOOL_PACKAGE_OVERRIDES] ?: "",
    )
}
