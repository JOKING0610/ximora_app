package com.joking.jstudio_app.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Application
import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.joking.jstudio_app.AppPreload
import com.joking.jstudio_app.MainActivity
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.SettingsStore
import com.joking.jstudio_app.service.NotifyHelper
import com.joking.jstudio_app.ui.ChatViewModel
import com.joking.jstudio_app.ui.rememberDynamicSeed
import com.joking.jstudio_app.ui.theme.JStudioAppTheme
import com.joking.jstudio_app.ui.theme.BubbleStyle
import com.joking.jstudio_app.ui.theme.UiAnimMode
import com.joking.jstudio_app.ui.theme.UiStyle
import com.joking.jstudio_app.util.FileLogger
import kotlin.math.min
import kotlin.math.roundToInt

object FloatingChatWindow {

    private const val TAG = "floating-chat"

    private const val EDGE_DP = 8f

    private const val MIN_WIDTH_DP = 300f
    private const val MIN_HEIGHT_DP = 380f

    private const val DEFAULT_MAX_WIDTH_DP = 420f
    private const val DEFAULT_MAX_HEIGHT_DP = 640f
    private const val DEFAULT_HEIGHT_FRACTION = 0.72f

    private const val OPEN_ANIM_MS = 240L
    private const val OPEN_START_SCALE = 0.86f

    private const val DISMISS_ANIM_MS = 180L

    private const val TOGGLE_ANIM_MS = 260L

    private val mainHandler = Handler(Looper.getMainLooper())

    private var windowManager: WindowManager? = null
    private var rootView: PanelRoot? = null
    private var composeView: ComposeView? = null
    private var windowParams: WindowManager.LayoutParams? = null
    private var panelOwner: PanelOwner? = null
    private var appContext: Context? = null

    private var frame: FloatingWindowPrefs.Frame? = null

    private var density = 1f
    private var availableWidthDp = 1f
    private var availableHeightDp = 1f

    private var insetTopPx = 0f

    private var showing = false

    private var dismissAnimating = false

    private var savedNormalFrame: FloatingWindowPrefs.Frame? = null

    private var maximized = false

    private var showAnimator: ValueAnimator? = null
    private var dismissAnimator: ValueAnimator? = null
    private var frameAnimator: ValueAnimator? = null

    private val configCallback = object : ComponentCallbacks {
        override fun onConfigurationChanged(newConfig: Configuration) {
            if (!showing) return
            val ctx = appContext ?: return
            val wm = windowManager ?: return
            cancelFrameAnimator()
            refreshMetrics(ctx, wm)
            frame = frame?.let { clampFrame(it) }
            savedNormalFrame = savedNormalFrame?.let { clampFrame(it) }
            applyFrame()
        }

        override fun onLowMemory() {}
    }

    fun isShowing(): Boolean = showing

    fun show(
        context: Context,
        originX: Int? = null,
        originY: Int? = null,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context, originX, originY) }
            return
        }
        if (showing) return
        if (dismissAnimating) {
            dismissAnimator?.cancel()
            if (dismissAnimating) finishDismiss()
        }
        val ctx = context.applicationContext ?: context
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (wm == null) {
            FileLogger.log(TAG, "无法获取 WindowManager，悬浮对话面板不显示")
            FloatingBallController.onPanelClosed(ctx)
            return
        }
        refreshMetrics(ctx, wm)
        val initial = buildInitialFrame(ctx)
        frame = initial

        val viewModel = AppPreload.chat()
            ?: (ctx as? Application)?.let { ChatViewModel(it) }
        if (viewModel == null) {
            FileLogger.log(TAG, "聊天 ViewModel 不可用，悬浮对话面板不显示")
            FloatingBallController.onPanelClosed(ctx)
            return
        }
        val owner = PanelOwner().apply { attach() }
        val root = PanelRoot(ctx) { dismiss() }
        root.setViewTreeLifecycleOwner(owner)
        root.setViewTreeViewModelStoreOwner(owner)
        root.setViewTreeSavedStateRegistryOwner(owner)

        val compose = ComposeView(ctx).apply {
            setContent {
                val settings by SettingsStore.settingsFlow(ctx)
                    .collectAsStateWithLifecycle(initialValue = AppSettings())
                val darkTheme = when (settings.theme) {
                    "light" -> false
                    "dark" -> true
                    else -> isSystemInDarkTheme()
                }
                FloatingTheme(darkTheme, settings) {
                    FloatingChatPanel(
                        viewModel = viewModel,
                        darkTheme = darkTheme,
                        showThinking = settings.showThinking,
                        onClose = { dismiss() },
                        onOpenApp = { openMainApp() },
                        onWindowMove = { dx, dy -> moveWindow(dx, dy) },
                        onWindowMoveEnd = { saveFrame() },
                        onWindowResize = { corner, dx, dy -> resizeWindow(corner, dx, dy) },
                        onWindowResizeEnd = { saveFrame() },
                        onToggleMaximize = { toggleMaximize() },
                    )
                }
            }
        }
        root.addView(
            compose,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        val params = WindowManager.LayoutParams(
            px(initial.widthDp).coerceAtLeast(1),
            px(initial.heightDp).coerceAtLeast(1),
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = px(initial.xDp)
            y = (insetTopPx + initial.yDp * density).roundToInt()
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }

        val added = runCatching { wm.addView(root, params) }
        if (added.isFailure) {
            FileLogger.logError(
                TAG,
                "悬浮对话面板添加失败：${added.exceptionOrNull()?.message}",
                added.exceptionOrNull(),
            )
            root.removeView(compose)
            owner.destroy()
            FloatingBallController.onPanelClosed(ctx)
            return
        }

        windowManager = wm
        rootView = root
        composeView = compose
        windowParams = params
        panelOwner = owner
        appContext = ctx
        showing = true
        ctx.registerComponentCallbacks(configCallback)
        FloatingBallController.onPanelOpened(ctx)
        NotifyHelper.uiResumed = true

        playOpenAnimation(root, params, originX, originY)
    }

    private fun playOpenAnimation(
        root: PanelRoot,
        params: WindowManager.LayoutParams,
        originX: Int?,
        originY: Int?,
    ) {
        if (originX != null && originY != null) {
            root.pivotX = (originX - params.x).toFloat().coerceIn(0f, params.width.toFloat())
            root.pivotY = (originY - params.y).toFloat().coerceIn(0f, params.height.toFloat())
        }
        root.scaleX = OPEN_START_SCALE
        root.scaleY = OPEN_START_SCALE
        root.alpha = 0f
        showAnimator?.cancel()
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = OPEN_ANIM_MS
            interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                root.scaleX = OPEN_START_SCALE + (1f - OPEN_START_SCALE) * f
                root.scaleY = OPEN_START_SCALE + (1f - OPEN_START_SCALE) * f
                root.alpha = f
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (showAnimator === animation) showAnimator = null
                }
            })
        }
        showAnimator = animator
        animator.start()
    }

    fun dismiss(animate: Boolean = true) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss(animate) }
            return
        }
        if (!showing || dismissAnimating) return
        showing = false
        saveFrame()
        maximized = false
        savedNormalFrame = null
        cancelFrameAnimator()
        showAnimator?.cancel()
        showAnimator = null

        val root = rootView
        if (!animate || root == null) {
            finishDismiss()
            return
        }
        dismissAnimating = true
        val params = windowParams
        if (params != null) {
            FloatingBallController.lastBallCenterPx()?.let { center ->
                root.pivotX = (center[0] - params.x).toFloat().coerceIn(0f, params.width.toFloat())
                root.pivotY = (center[1] - params.y).toFloat().coerceIn(0f, params.height.toFloat())
            }
        }
        dismissAnimator?.cancel()
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = DISMISS_ANIM_MS
            interpolator = AccelerateInterpolator(1.5f)
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                root.scaleX = 1f - (1f - OPEN_START_SCALE) * f
                root.scaleY = 1f - (1f - OPEN_START_SCALE) * f
                root.alpha = 1f - f
            }
            addListener(object : AnimatorListenerAdapter() {
                private var canceled = false

                override fun onAnimationCancel(animation: Animator) {
                    canceled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (dismissAnimator === animation) dismissAnimator = null
                    if (!canceled) finishDismiss()
                }
            })
        }
        dismissAnimator = animator
        animator.start()
    }

    private fun finishDismiss() {
        dismissAnimating = false
        val ctx = appContext
        val root = rootView
        val compose = composeView
        val wm = windowManager
        val owner = panelOwner
        rootView = null
        composeView = null
        windowParams = null
        panelOwner = null
        windowManager = null
        appContext = null

        if (root == null) return
        ctx?.let { runCatching { it.unregisterComponentCallbacks(configCallback) } }
        if (compose != null) root.removeView(compose)
        val removed = runCatching { wm?.removeView(root) }
        if (removed.isFailure) {
            FileLogger.logError(
                TAG,
                "悬浮对话面板移除失败：${removed.exceptionOrNull()?.message}",
                removed.exceptionOrNull(),
            )
        }
        owner?.destroy()
        NotifyHelper.uiResumed = false
        if (ctx != null) FloatingBallController.onPanelClosed(ctx)
    }

    private fun openMainApp() {
        val ctx = appContext ?: return
        FloatingBallController.onAppForeground(ctx)
        runCatching {
            ctx.startActivity(
                Intent(ctx, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ),
            )
        }.onFailure { e ->
            FileLogger.logError(TAG, "打开主界面失败：${e.message}", e)
        }
        dismiss()
    }


    fun toggleMaximize() {
        if (!showing) return
        val current = frame ?: return
        val target: FloatingWindowPrefs.Frame
        if (maximized) {
            target = clampFrame(savedNormalFrame ?: current)
            maximized = false
        } else {
            savedNormalFrame = current
            maximized = true
            target = FloatingWindowPrefs.Frame(
                widthDp = (availableWidthDp - EDGE_DP * 2).coerceAtLeast(minFrameWidth()),
                heightDp = (availableHeightDp - EDGE_DP * 2).coerceAtLeast(minFrameHeight()),
                xDp = EDGE_DP,
                yDp = EDGE_DP,
            )
        }
        animateFrameTo(target)
    }

    private fun animateFrameTo(target: FloatingWindowPrefs.Frame) {
        val current = frame ?: return
        cancelFrameAnimator()
        val startW = current.widthDp
        val startH = current.heightDp
        val startX = current.xDp
        val startY = current.yDp
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = TOGGLE_ANIM_MS
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                frame = FloatingWindowPrefs.Frame(
                    widthDp = startW + (target.widthDp - startW) * f,
                    heightDp = startH + (target.heightDp - startH) * f,
                    xDp = startX + (target.xDp - startX) * f,
                    yDp = startY + (target.yDp - startY) * f,
                )
                applyFrame()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var canceled = false

                override fun onAnimationCancel(animation: Animator) {
                    canceled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (frameAnimator === animation) frameAnimator = null
                    if (!canceled) {
                        frame = target
                        applyFrame()
                        saveFrame()
                    }
                }
            })
        }
        frameAnimator = animator
        animator.start()
    }

    private fun cancelFrameAnimator() {
        frameAnimator?.cancel()
        frameAnimator = null
    }

    private fun moveWindow(dxPx: Float, dyPx: Float) {
        val current = frame ?: return
        val params = windowParams ?: return
        cancelFrameAnimator()
        val next = moveFloatingFrame(
            current,
            dxPx / density,
            dyPx / density,
            availableWidthDp,
            availableHeightDp,
            EDGE_DP,
        )
        frame = next
        params.x = px(next.xDp)
        params.y = (insetTopPx + next.yDp * density).roundToInt()
        updateLayout(params)
    }

    private fun resizeWindow(corner: ResizeCorner, dxPx: Float, dyPx: Float) {
        val current = frame ?: return
        cancelFrameAnimator()
        frame = resizeFloatingFrame(
            frame = current,
            corner = corner,
            dxDp = dxPx / density,
            dyDp = dyPx / density,
            minW = minFrameWidth(),
            minH = minFrameHeight(),
            maxWidth = availableWidthDp,
            maxHeight = availableHeightDp,
            edge = EDGE_DP,
        )
        applyFrame()
    }

    private fun applyFrame() {
        val f = frame ?: return
        val params = windowParams ?: return
        params.width = px(f.widthDp).coerceAtLeast(1)
        params.height = px(f.heightDp).coerceAtLeast(1)
        params.x = px(f.xDp)
        params.y = (insetTopPx + f.yDp * density).roundToInt()
        updateLayout(params)
    }

    private fun updateLayout(params: WindowManager.LayoutParams) {
        val root = rootView ?: return
        val wm = windowManager ?: return
        val updated = runCatching { wm.updateViewLayout(root, params) }
        if (updated.isFailure) {
            FileLogger.logError(
                TAG,
                "悬浮对话面板布局更新失败：${updated.exceptionOrNull()?.message}",
                updated.exceptionOrNull(),
            )
        }
    }

    private fun saveFrame() {
        val f = frame ?: return
        val ctx = appContext ?: return
        FloatingWindowPrefs.save(ctx, f)
    }


    private fun refreshMetrics(ctx: Context, wm: WindowManager) {
        val real = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(real)
        density = if (real.density > 0f) real.density else 1f
        val portrait = real.heightPixels >= real.widthPixels
        val statusBarPx = dimen(ctx, "status_bar_height")
        val navBarPx = dimen(ctx, if (portrait) "navigation_bar_height" else "navigation_bar_width")
        insetTopPx = statusBarPx.toFloat()
        val usableWidthPx = real.widthPixels - if (portrait) 0 else navBarPx
        val usableHeightPx = real.heightPixels - statusBarPx - if (portrait) navBarPx else 0
        availableWidthDp = (usableWidthPx / density).coerceAtLeast(1f)
        availableHeightDp = (usableHeightPx / density).coerceAtLeast(1f)
    }

    private fun dimen(ctx: Context, name: String): Int {
        val id = ctx.resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) ctx.resources.getDimensionPixelSize(id) else 0
    }

    private fun buildInitialFrame(ctx: Context): FloatingWindowPrefs.Frame {
        val edge = EDGE_DP
        val limitW = (availableWidthDp - edge * 2).coerceAtLeast(1f)
        val limitH = (availableHeightDp - edge * 2).coerceAtLeast(1f)
        val defaultW = minOf(availableWidthDp * 0.92f, DEFAULT_MAX_WIDTH_DP, limitW)
        val defaultH = minOf(availableHeightDp * DEFAULT_HEIGHT_FRACTION, DEFAULT_MAX_HEIGHT_DP, limitH)
        val defaultFrame = FloatingWindowPrefs.Frame(
            widthDp = defaultW,
            heightDp = defaultH,
            xDp = (availableWidthDp - defaultW) / 2f,
            yDp = (availableHeightDp - defaultH) / 2f,
        )
        return clampFrame(FloatingWindowPrefs.load(ctx) ?: defaultFrame)
    }

    private fun minFrameWidth(): Float =
        min(MIN_WIDTH_DP, (availableWidthDp - EDGE_DP * 2).coerceAtLeast(1f))

    private fun minFrameHeight(): Float =
        min(MIN_HEIGHT_DP, (availableHeightDp - EDGE_DP * 2).coerceAtLeast(1f))

    private fun clampFrame(
        stored: FloatingWindowPrefs.Frame,
        maxW: Float = availableWidthDp,
        maxH: Float = availableHeightDp,
    ): FloatingWindowPrefs.Frame = clampFloatingFrame(
        stored, minFrameWidth(), minFrameHeight(), maxW, maxH, EDGE_DP,
    )

    private fun px(valueDp: Float): Int = (valueDp * density).roundToInt()

    @Suppress("DEPRECATION")
    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private class PanelRoot(context: Context, private val onBack: () -> Unit) : FrameLayout(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) onBack()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    private class PanelOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val savedStateController = SavedStateRegistryController.create(this)
        private val store = ViewModelStore()

        override val lifecycle: Lifecycle get() = registry
        override val viewModelStore: ViewModelStore get() = store
        override val savedStateRegistry: SavedStateRegistry
            get() = savedStateController.savedStateRegistry

        fun attach() {
            savedStateController.performAttach()
            savedStateController.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun destroy() {
            registry.currentState = Lifecycle.State.DESTROYED
            store.clear()
        }
    }
}

@Composable
private fun FloatingTheme(
    darkTheme: Boolean,
    settings: AppSettings,
    content: @Composable () -> Unit,
) {
    val dynamicSeed = rememberDynamicSeed(settings, darkTheme)
    JStudioAppTheme(
        darkTheme = darkTheme,
        dynamicColor = settings.dynamicColorEnabled,
        uiStyle = UiStyle.fromKey(settings.uiStyle),
        customThemeColor = settings.customThemeColor.toComposeColorOrNull(),
        cornerRadius = settings.cornerRadius,
        borderWidth = settings.borderWidth,
        animMode = UiAnimMode.fromKey(settings.uiAnimations),
        userBubbleColor = settings.userBubbleColor.toComposeColorOrNull(),
        assistantBubbleColor = settings.assistantBubbleColor.toComposeColorOrNull(),
        errorBubbleColor = settings.errorBubbleColor.toComposeColorOrNull(),
        pageBgColor = settings.pageBgColor.toComposeColorOrNull(),
        surfaceColor = settings.surfaceColor.toComposeColorOrNull(),
        inputBarColor = settings.inputBarColor.toComposeColorOrNull(),
        topBarColor = settings.topBarColor.toComposeColorOrNull(),
        subTextColor = settings.subTextColor.toComposeColorOrNull(),
        borderColor = settings.borderColor.toComposeColorOrNull(),
        bubbleStyle = BubbleStyle.fromKey(settings.bubbleStyle),
        fontColor = settings.fontColor.toComposeColorOrNull(),
        dynamicFontColor = settings.dynamicFontColor,
        dynamicSeed = dynamicSeed,
        chatFont = settings.chatFont,
        chatFontScale = settings.chatFontScale,
        chatLineHeight = settings.chatLineHeight,
        content = content,
    )
}

private fun String.toComposeColorOrNull(): Color? = runCatching {
    if (isBlank()) null else Color(android.graphics.Color.parseColor(this))
}.getOrNull()
