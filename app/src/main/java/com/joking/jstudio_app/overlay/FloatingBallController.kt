package com.joking.jstudio_app.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.joking.jstudio_app.AppPreload
import com.joking.jstudio_app.R
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.SettingsStore
import com.joking.jstudio_app.ui.ChatItem
import com.joking.jstudio_app.ui.ReplySegment
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

object FloatingBallController {

    private const val TAG = "floating"

    private const val POSITION_PREFS = "floating_ball_position"
    private const val POSITION_X = "x_dp"
    private const val POSITION_Y = "y_dp"

    private const val SHOW_DELAY_MS = 500L

    private const val TAP_MAX_MS = 300L

    private const val LONG_PRESS_MS = 500L

    private const val MENU_GAP_DP = 6f

    private const val OPEN_DELAY_MS = 200L

    private const val SNAP_MS = 250L

    private const val FLING_VELOCITY_MIN = 1000f

    private const val FLING_SNAP_MIN_MS = 120
    private const val FLING_SNAP_MAX_MS = 420

    private const val DEFAULT_MOVE_MS = 300L

    private const val SLEEP_AFTER_MS = 60_000L

    private const val ERROR_SUPPRESS_MS = 2_000L

    private const val EDGE_MARGIN_DP = 8f

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var ballShowing = false

    private var appForeground = true

    private var panelVisible = false

    private var appReady = false

    private var windowManager: WindowManager? = null
    private var ballView: EmotionBallView? = null
    private var windowParams: WindowManager.LayoutParams? = null

    private var ballDecorative = false
    private var ballSizeDp = 0f

    private var ballSizePx = 0

    private var menuView: View? = null

    @Volatile
    private var menuClosed = false

    private var ballX = 0
    private var ballY = 0
    private var positionInitialized = false

    private var currentState = EmotionBallState.IDLE
    private var streamingNow = false
    private var unreadShowing = false
    private var lastErrorOneShotAt = 0L

    private var showJob: Job? = null
    private var observationJob: Job? = null
    private var sleepJob: Job? = null
    private var snapAnimator: ValueAnimator? = null
    private var tapOpenRunnable: Runnable? = null
    private var settingsWatchStarted = false

    @Volatile
    private var settingsSnapshot: AppSettings? = null


    fun onAppForeground(context: Context) = runOnMain {
        ensureContext(context)
        appForeground = true
        cancelScheduledShow()
        if (ballShowing) {
            val ballEnabled = settingsSnapshot?.floatingBallEnabled ?: false
            if (ballEnabled) {
                if (!ballDecorative) applyBallMode(appContext ?: context, interactive = false)
            } else {
                hideBall()
            }
            return@runOnMain
        }
        scheduleShow(0L)
    }

    fun onAppBackground(context: Context) = runOnMain {
        ensureContext(context)
        appForeground = false
        if (ballShowing) {
            val backgroundEnabled = settingsSnapshot?.let { it.floatingBallEnabled && !menuClosed } ?: false
            if (backgroundEnabled) {
                if (ballDecorative) applyBallMode(appContext ?: context, interactive = true)
            } else {
                hideBall()
            }
            return@runOnMain
        }
        if (!panelVisible) scheduleShow(SHOW_DELAY_MS)
    }

    fun onAppDestroyed(context: Context) = runOnMain {
        ensureContext(context)
        appForeground = false
        panelVisible = false
        appReady = false
        cancelScheduledShow()
        hideBall()
    }

    fun onPanelOpened(context: Context) = runOnMain {
        ensureContext(context)
        panelVisible = true
        cancelScheduledShow()
        hideBall()
    }

    fun onPanelClosed(context: Context) = runOnMain {
        ensureContext(context)
        panelVisible = false
        scheduleShow(0L)
    }

    fun hideNow(context: Context) = runOnMain {
        ensureContext(context)
        cancelScheduledShow()
        hideBall()
    }

    fun onAppUiReady(context: Context) = runOnMain {
        ensureContext(context)
        appReady = true
        if (appForeground && !panelVisible) scheduleShow(0L)
    }

    fun isBallShowing(): Boolean = ballShowing

    internal fun lastBallCenterPx(): IntArray? {
        if (ballSizePx <= 0) return null
        return intArrayOf(ballX + ballSizePx / 2, ballY + ballSizePx / 2)
    }


    private fun ensureContext(context: Context): Context {
        val existing = appContext
        if (existing != null) return existing
        val app = context.applicationContext ?: context
        appContext = app
        startSettingsWatch(app)
        return app
    }

    private fun startSettingsWatch(ctx: Context) {
        if (settingsWatchStarted) return
        settingsWatchStarted = true
        scope.launch {
            runCatching {
                var lastBallSwitchOn = true
                SettingsStore.settingsFlow(ctx).collect { settings ->
                    settingsSnapshot = settings
                    if (settings.floatingBallEnabled && !lastBallSwitchOn) menuClosed = false
                    lastBallSwitchOn = settings.floatingBallEnabled

                    val desiredInteractive: Boolean? = when {
                        panelVisible -> null
                        appForeground && !appReady -> null
                        appForeground -> if (settings.floatingBallEnabled) false else null
                        else -> if (settings.floatingBallEnabled && !menuClosed) true else null
                    }
                    val size = settings.floatingBallSize.toFloat()
                    val matches = ballShowing && desiredInteractive != null &&
                        ballDecorative == !desiredInteractive && ballSizeDp == size
                    if (matches) return@collect
                    if (desiredInteractive == null) {
                        if (ballShowing) {
                            FileLogger.log(TAG, "悬浮球显示条件变化，立即隐藏")
                            hideBall()
                        }
                    } else if (canDrawOverlays(ctx)) {
                        showBall(ctx, size, desiredInteractive)
                    } else if (ballShowing) {
                        hideBall()
                    }
                }
            }.onFailure { e ->
                FileLogger.logError(TAG, "监听悬浮球开关失败：${e.message}", e)
            }
        }
    }


    private fun scheduleShow(delayMs: Long) {
        val ctx = appContext ?: return
        cancelScheduledShow()
        showJob = scope.launch {
            if (delayMs > 0) delay(delayMs)
            if (panelVisible) return@launch
            val settings = runCatching {
                SettingsStore.getSettings(ctx)
            }.getOrNull() ?: return@launch
            if (!canDrawOverlays(ctx)) return@launch
            val interactive = !appForeground
            if (interactive) {
                if (!settings.floatingBallEnabled || menuClosed) return@launch
            } else {
                if (!appReady || !settings.floatingBallEnabled) return@launch
            }
            showBall(ctx, settings.floatingBallSize.toFloat(), interactive)
        }
    }

    private fun cancelScheduledShow() {
        showJob?.cancel()
        showJob = null
    }

    private fun showBall(ctx: Context, ballDp: Float, interactive: Boolean) {
        if (ballShowing) {
            if (ballSizeDp != ballDp) {
                hideBall()
            } else {
                if (ballDecorative == !interactive) return
                applyBallMode(ctx, interactive)
                return
            }
        }
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (wm == null) {
            FileLogger.log(TAG, "无法获取 WindowManager，悬浮球不显示")
            return
        }
        val dm = ctx.resources.displayMetrics
        val size = dp(ctx, BallStyle.windowSizeDp(ballDp))
        if (!positionInitialized) {
            if (!restoreBallPosition(ctx)) {
                ballX = clampX(dm.widthPixels - size - dp(ctx, EDGE_MARGIN_DP), size, dm)
                ballY = clampY((dm.heightPixels * 0.55f).roundToInt() - size / 2, size, ctx, dm)
            }
            positionInitialized = true
        }
        ballX = clampX(ballX, size, dm)
        ballY = clampY(ballY, size, ctx, dm)

        val view = EmotionBallView(ctx, ballDp)
        val params = WindowManager.LayoutParams(
            size,
            size,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ballX
            y = ballY
        }

        if (interactive) {
            view.isClickable = true
            view.contentDescription = runCatching {
                ctx.getString(R.string.floating_ball_content_desc)
            }.getOrDefault("")
            view.setOnClickListener { openPanel() }
        } else {
            view.isClickable = false
            view.contentDescription = null
            view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        view.setOnTouchListener(createTouchListener(ctx, interactive))

        val added = runCatching { wm.addView(view, params) }
        if (added.isFailure) {
            FileLogger.logError(TAG, "悬浮球添加失败：${added.exceptionOrNull()?.message}", added.exceptionOrNull())
            runCatching { view.release() }
            return
        }

        windowManager = wm
        ballView = view
        windowParams = params
        ballShowing = true
        ballDecorative = !interactive
        ballSizeDp = ballDp
        ballX = params.x
        ballY = params.y
        ballSizePx = size
        view.playOneShot(EmotionBallOneShot.WAKE)
        startObservation(view)
    }

    private fun applyBallMode(ctx: Context, interactive: Boolean) {
        val view = ballView ?: return
        ballDecorative = !interactive
        if (!interactive) dismissBallMenu()
        if (interactive) {
            view.isClickable = true
            view.contentDescription = runCatching {
                ctx.getString(R.string.floating_ball_content_desc)
            }.getOrDefault("")
            view.setOnClickListener { openPanel() }
            view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        } else {
            view.isClickable = false
            view.contentDescription = null
            view.setOnClickListener(null)
            view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        view.setOnTouchListener(createTouchListener(ctx, interactive))
    }

    private fun hideBall() {
        appContext?.let { saveBallPosition(it) }
        cancelTapOpen()
        dismissBallMenu()
        observationJob?.cancel()
        observationJob = null
        sleepJob?.cancel()
        sleepJob = null
        snapAnimator?.cancel()
        snapAnimator = null
        streamingNow = false
        unreadShowing = false

        val view = ballView
        val wm = windowManager
        ballView = null
        windowManager = null
        windowParams = null
        ballShowing = false
        ballDecorative = false
        ballSizeDp = 0f

        if (view == null) return
        runCatching { view.release() }
        if (wm == null) return
        val removed = runCatching { wm.removeView(view) }
        if (removed.isFailure) {
            FileLogger.logError(TAG, "悬浮球移除失败：${removed.exceptionOrNull()?.message}", removed.exceptionOrNull())
        }
    }


    private fun createTouchListener(ctx: Context, interactive: Boolean): View.OnTouchListener {
        val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var downParamsX = 0
        var downParamsY = 0
        var downAtMs = 0L
        var dragging = false
        var lastMoveRawX = 0f
        var lastMoveAtMs = 0L
        var flingVelocityX = 0f
        var longPressRunnable: Runnable? = null
        var longPressFired = false

        fun cancelLongPress() {
            longPressRunnable?.let { mainHandler.removeCallbacks(it) }
            longPressRunnable = null
        }

        return View.OnTouchListener { v, event ->
            val view = v as? EmotionBallView ?: return@OnTouchListener false
            val params = windowParams ?: return@OnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    cancelLongPress()
                    longPressFired = false
                    dismissBallMenu()
                    snapAnimator?.cancel()
                    snapAnimator = null
                    downRawX = event.rawX
                    downRawY = event.rawY
                    downParamsX = params.x
                    downParamsY = params.y
                    downAtMs = SystemClock.elapsedRealtime()
                    dragging = false
                    lastMoveRawX = event.rawX
                    lastMoveAtMs = event.eventTime
                    flingVelocityX = 0f
                    onBallInteraction()
                    val runnable = Runnable {
                        longPressRunnable = null
                        if (!dragging && ballShowing &&
                            ballView === view && windowParams === params
                        ) {
                            longPressFired = true
                            onBallInteraction()
                            showBallMenu(ctx, params)
                        }
                    }
                    longPressRunnable = runnable
                    mainHandler.postDelayed(runnable, LONG_PRESS_MS)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (longPressFired) return@OnTouchListener true
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && hypot(dx, dy) > slop) {
                        dragging = true
                        cancelLongPress()
                    }
                    if (dragging) {
                        val dtMs = event.eventTime - lastMoveAtMs
                        if (dtMs > 0) {
                            val instant = (event.rawX - lastMoveRawX) / dtMs * 1000f
                            flingVelocityX = if (flingVelocityX == 0f) {
                                instant
                            } else {
                                flingVelocityX * 0.65f + instant * 0.35f
                            }
                        }
                        lastMoveRawX = event.rawX
                        lastMoveAtMs = event.eventTime
                        val dm = ctx.resources.displayMetrics
                        params.x = clampX(downParamsX + dx.toInt(), params.width, dm)
                        params.y = clampY(downParamsY + dy.toInt(), params.height, ctx, dm)
                        ballX = params.x
                        ballY = params.y
                        runCatching { windowManager?.updateViewLayout(view, params) }
                        view.setDragging(true, dx / params.width, dy / params.height)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    cancelLongPress()
                    if (longPressFired) {
                        longPressFired = false
                        dragging = false
                        view.setDragging(false, 0f, 0f)
                        return@OnTouchListener true
                    }
                    val elapsed = SystemClock.elapsedRealtime() - downAtMs
                    val moved = hypot(event.rawX - downRawX, event.rawY - downRawY)
                    if (!dragging && moved <= slop && elapsed < TAP_MAX_MS) {
                        if (interactive) {
                            view.playOneShot(EmotionBallOneShot.CLICK)
                            onBallInteraction()
                            scheduleOpenPanel()
                        }
                    } else {
                        finishDrag(view, flingVelocityX)
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    cancelLongPress()
                    if (longPressFired) {
                        longPressFired = false
                        dragging = false
                        view.setDragging(false, 0f, 0f)
                    } else {
                        finishDrag(view)
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun finishDrag(view: EmotionBallView, flingVelocityX: Float = 0f) {
        view.setDragging(false, 0f, 0f)
        onBallInteraction()
        snapToNearestEdge(view, flingVelocityX)
    }

    private fun showBallMenu(ctx: Context, params: WindowManager.LayoutParams) {
        if (!ballShowing) return
        dismissBallMenu()
        val density = ctx.resources.displayMetrics.density
        val menu = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = menuBackground(density)
            clipToOutline = true
            elevation = 8f * density
        }
        fun addItem(labelRes: Int, action: () -> Unit) {
            val item = TextView(ctx).apply {
                text = ctx.getString(labelRes)
                setTextColor(BallStyle.EYE_COLOR.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                gravity = Gravity.CENTER
                val hPad = dp(ctx, 18f)
                val vPad = dp(ctx, 10f)
                setPadding(hPad, vPad, hPad, vPad)
                isClickable = true
                background = menuItemBackground(density)
                setOnClickListener {
                    dismissBallMenu()
                    action()
                }
            }
            menu.addView(
                item,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        fun addDivider() {
            menu.addView(
                View(ctx).apply { setBackgroundColor(0x1F1A1A1A) },
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(ctx, 1f),
                ),
            )
        }
        addItem(R.string.floating_ball_menu_open_panel) {
            ballView?.playOneShot(EmotionBallOneShot.CLICK)
            onBallInteraction()
            scheduleOpenPanel()
        }
        addDivider()
        addItem(R.string.floating_ball_menu_reset_position) {
            animateBallToDefault()
        }
        addDivider()
        addItem(R.string.floating_ball_menu_close) {
            closeFloatingBall(ctx)
        }
        menu.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                dismissBallMenu()
                true
            } else {
                false
            }
        }

        val spec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        menu.measure(spec, spec)
        val menuW = menu.measuredWidth
        val menuH = menu.measuredHeight
        if (menuW <= 0 || menuH <= 0) return

        val dm = ctx.resources.displayMetrics
        val gap = dp(ctx, MENU_GAP_DP)
        val mx = if (params.x + params.width / 2 < dm.widthPixels / 2) {
            params.x
        } else {
            params.x + params.width - menuW
        }.coerceIn(
            dp(ctx, EDGE_MARGIN_DP),
            maxOf(dp(ctx, EDGE_MARGIN_DP), dm.widthPixels - menuW - dp(ctx, EDGE_MARGIN_DP)),
        )
        val aboveY = params.y - menuH - gap
        val my = if (aboveY >= 0) aboveY else params.y + params.height + gap
        val menuParams = WindowManager.LayoutParams(
            menuW,
            menuH,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = mx
            y = my
        }
        val added = runCatching { windowManager?.addView(menu, menuParams) }
        if (added.isFailure || added.getOrNull() == null) {
            FileLogger.logError(
                TAG,
                "悬浮球菜单显示失败：${added.exceptionOrNull()?.message}",
                added.exceptionOrNull(),
            )
            return
        }
        menuView = menu
    }

    private fun dismissBallMenu() {
        val view = menuView ?: return
        menuView = null
        val wm = windowManager
        if (wm != null) {
            val removed = runCatching { wm.removeView(view) }
            if (removed.isFailure) {
                FileLogger.logError(
                    TAG,
                    "悬浮球菜单移除失败：${removed.exceptionOrNull()?.message}",
                    removed.exceptionOrNull(),
                )
            }
        }
    }

    private fun menuBackground(density: Float): StateListDrawable {
        val normal = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 12f * density
            setColor(BallStyle.BODY_COLOR.toInt())
            setStroke((1f * density).roundToInt(), 0x331A1A1A)
        }
        val pressed = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 12f * density
            setColor(0xFFEAF1FF.toInt())
            setStroke((1f * density).roundToInt(), 0x551A1A1A)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
    }

    private fun menuItemBackground(density: Float): StateListDrawable {
        val pressed = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(0x1F22231F)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), GradientDrawable())
        }
    }

    private fun animateBallToDefault() {
        val ctx = appContext ?: return
        val view = ballView ?: return
        val params = windowParams ?: return
        val dm = ctx.resources.displayMetrics
        val size = params.width
        val targetX = clampX(dm.widthPixels - size - dp(ctx, EDGE_MARGIN_DP), size, dm)
        val targetY = clampY((dm.heightPixels * 0.55f).roundToInt() - size / 2, size, ctx, dm)
        val startX = params.x
        val startY = params.y
        if (startX == targetX && startY == targetY) return
        snapAnimator?.cancel()
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = DEFAULT_MOVE_MS
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                params.x = (startX + (targetX - startX) * f).roundToInt()
                params.y = (startY + (targetY - startY) * f).roundToInt()
                ballX = params.x
                ballY = params.y
                runCatching { windowManager?.updateViewLayout(view, params) }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    appContext?.let { saveBallPosition(it) }
                }
            })
        }
        snapAnimator = animator
        animator.start()
    }

    private fun closeFloatingBall(ctx: Context) {
        menuClosed = true
        cancelTapOpen()
        hideBall()
        scope.launch {
            runCatching { SettingsStore.setFloatingBallEnabled(ctx, false) }
                .onFailure { e ->
                    FileLogger.logError(TAG, "关闭悬浮球开关失败：${e.message}", e)
                }
        }
        Toast.makeText(ctx, R.string.floating_ball_closed_toast, Toast.LENGTH_SHORT).show()
    }

    private fun snapToNearestEdge(view: EmotionBallView, flingVelocityX: Float = 0f) {
        val ctx = appContext ?: return
        val params = windowParams ?: return
        val dm = ctx.resources.displayMetrics
        val margin = dp(ctx, EDGE_MARGIN_DP)
        val maxX = maxOf(margin, dm.widthPixels - params.width - margin)
        val velocity = abs(flingVelocityX)
        val useFling = velocity > FLING_VELOCITY_MIN
        val targetX = when {
            useFling -> if (flingVelocityX > 0f) maxX else margin
            else ->
                if (params.x + params.width / 2 <= dm.widthPixels / 2) margin else maxX
        }
        params.y = clampY(params.y, params.height, ctx, dm)
        ballY = params.y

        val duration = if (useFling) {
            (abs(targetX - params.x) / velocity * 1000f).roundToInt()
                .coerceIn(FLING_SNAP_MIN_MS, FLING_SNAP_MAX_MS).toLong()
        } else {
            SNAP_MS
        }

        snapAnimator?.cancel()
        val animator = ValueAnimator.ofInt(params.x, targetX).apply {
            this.duration = duration
            interpolator = if (useFling) {
                DecelerateInterpolator(1.6f)
            } else {
                AccelerateDecelerateInterpolator()
            }
            addUpdateListener { anim ->
                val x = anim.animatedValue as Int
                params.x = x
                ballX = x
                runCatching { windowManager?.updateViewLayout(view, params) }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    appContext?.let { saveBallPosition(it) }
                }
            })
        }
        snapAnimator = animator
        animator.start()
    }


    private fun scheduleOpenPanel() {
        cancelTapOpen()
        val runnable = Runnable {
            tapOpenRunnable = null
            openPanel()
        }
        tapOpenRunnable = runnable
        mainHandler.postDelayed(runnable, OPEN_DELAY_MS)
    }

    private fun cancelTapOpen() {
        tapOpenRunnable?.let { mainHandler.removeCallbacks(it) }
        tapOpenRunnable = null
    }

    private fun openPanel() {
        val ctx = appContext ?: return
        cancelTapOpen()
        val center = lastBallCenterPx()
        hideBall()
        panelVisible = true
        FloatingChatWindow.show(
            ctx,
            center?.getOrNull(0),
            center?.getOrNull(1),
        )
    }


    private fun startObservation(view: EmotionBallView) {
        observationJob?.cancel()
        val vm = AppPreload.chat()
        if (vm == null) {
            currentState = EmotionBallState.IDLE
            view.setBaseState(EmotionBallState.IDLE)
            resetSleepTimer()
            return
        }

        observationJob = scope.launch {
            launch {
                combine(vm.streamingSessions, vm.messages) { streaming, messages ->
                    streaming.isNotEmpty() to baseStateFor(streaming, messages)
                }
                    .distinctUntilChanged()
                    .collect { (streaming, state) ->
                        streamingNow = streaming
                        applyBaseState(view, state)
                    }
            }
            launch {
                vm.unreadSessions.collect { ids ->
                    unreadShowing = ids.isNotEmpty()
                    view.setUnread(unreadShowing)
                    resetSleepTimer()
                }
            }
            launch {
                vm.errorMessage.drop(1).collect { message ->
                    if (message != null && ballShowing) {
                        lastErrorOneShotAt = SystemClock.elapsedRealtime()
                        view.playOneShot(EmotionBallOneShot.ERROR)
                    }
                }
            }
            launch {
                var previous: Set<String> = emptySet()
                vm.streamingSessions.collect { sessions ->
                    val now = SystemClock.elapsedRealtime()
                    if (previous.isNotEmpty() && sessions.isEmpty() && ballShowing &&
                        now - lastErrorOneShotAt > ERROR_SUPPRESS_MS
                    ) {
                        view.playOneShot(EmotionBallOneShot.DONE)
                    }
                    previous = sessions
                }
            }
        }
    }

    private fun baseStateFor(streaming: Set<String>, messages: List<ChatItem>): EmotionBallState {
        if (streaming.isEmpty()) return EmotionBallState.IDLE
        val last = messages.lastOrNull { it.role == "assistant" && it.isStreaming }
        val toolLike = last?.segments?.lastOrNull() is ReplySegment.ToolGroup
        return when {
            toolLike -> EmotionBallState.SEARCHING
            last?.content?.isNotBlank() == true -> EmotionBallState.REPLYING
            else -> EmotionBallState.THINKING
        }
    }

    private fun applyBaseState(view: EmotionBallView, state: EmotionBallState) {
        if (currentState == state) return
        currentState = state
        view.setBaseState(state)
        resetSleepTimer()
    }

    private fun resetSleepTimer() {
        sleepJob?.cancel()
        if (!ballShowing) return
        sleepJob = scope.launch {
            delay(SLEEP_AFTER_MS)
            if (!ballShowing || streamingNow || unreadShowing) return@launch
            val view = ballView ?: return@launch
            currentState = EmotionBallState.SLEEPING
            view.setBaseState(EmotionBallState.SLEEPING)
        }
    }

    private fun onBallInteraction() {
        if (currentState == EmotionBallState.SLEEPING) {
            currentState = EmotionBallState.IDLE
            ballView?.setBaseState(EmotionBallState.IDLE)
        }
        resetSleepTimer()
    }


    @Suppress("DEPRECATION")
    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun canDrawOverlays(ctx: Context): Boolean =
        runCatching { Settings.canDrawOverlays(ctx) }.getOrDefault(false)

    private fun dp(ctx: Context, value: Float): Int =
        (value * ctx.resources.displayMetrics.density).roundToInt()

    private fun restoreBallPosition(ctx: Context): Boolean {
        val prefs = ctx.getSharedPreferences(POSITION_PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(POSITION_X) || !prefs.contains(POSITION_Y)) return false
        val density = ctx.resources.displayMetrics.density
        if (density <= 0f) return false
        ballX = (prefs.getFloat(POSITION_X, 0f) * density).roundToInt()
        ballY = (prefs.getFloat(POSITION_Y, 0f) * density).roundToInt()
        return true
    }

    private fun saveBallPosition(ctx: Context) {
        val density = ctx.resources.displayMetrics.density
        if (density <= 0f) return
        ctx.getSharedPreferences(POSITION_PREFS, Context.MODE_PRIVATE).edit()
            .putFloat(POSITION_X, ballX / density)
            .putFloat(POSITION_Y, ballY / density)
            .apply()
    }

    private fun clampX(x: Int, size: Int, dm: DisplayMetrics): Int {
        val margin = (EDGE_MARGIN_DP * dm.density).roundToInt()
        val maxX = maxOf(margin, dm.widthPixels - size - margin)
        return x.coerceIn(margin, maxX)
    }

    private fun clampY(y: Int, size: Int, ctx: Context, dm: DisplayMetrics): Int {
        val margin = (EDGE_MARGIN_DP * dm.density).roundToInt()
        val top = margin + systemBarHeight(ctx, "status_bar_height", dp(ctx, 24f))
        val bottomInset = systemBarHeight(ctx, "navigation_bar_height", 0)
        val maxY = maxOf(top, dm.heightPixels - size - bottomInset - margin)
        return y.coerceIn(top, maxY)
    }

    private fun systemBarHeight(ctx: Context, dimenName: String, fallback: Int): Int =
        runCatching {
            val res = ctx.resources
            val id = res.getIdentifier(dimenName, "dimen", "android")
            if (id > 0) res.getDimensionPixelSize(id) else fallback
        }.getOrDefault(fallback)


    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
