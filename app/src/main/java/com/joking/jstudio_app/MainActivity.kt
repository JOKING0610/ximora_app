package com.joking.jstudio_app

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.LocaleList
import android.os.PowerManager
import android.widget.Toast
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.joking.jstudio_app.bridge.NodeWebBridge
import com.joking.jstudio_app.builder.BuilderViewModel
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.SettingsStore
import com.joking.jstudio_app.overlay.FloatingBallController
import com.joking.jstudio_app.overlay.FloatingChatWindow
import com.joking.jstudio_app.ui.BrowserNav
import com.joking.jstudio_app.ui.BrowserScreen
import com.joking.jstudio_app.service.NotifyHelper
import com.joking.jstudio_app.service.PendingNav
import com.joking.jstudio_app.service.StatusService
import com.joking.jstudio_app.service.TaskDispatchWorker
import com.joking.jstudio_app.service.TaskRunDispatcher
import com.joking.jstudio_app.service.TaskScheduler
import com.joking.jstudio_app.ui.AppAnim
import com.joking.jstudio_app.ui.AppBackground
import com.joking.jstudio_app.ui.ChatScreen
import com.joking.jstudio_app.ui.ChatViewModel
import com.joking.jstudio_app.ui.LogViewerScreen
import com.joking.jstudio_app.ui.OnboardingScreen
import com.joking.jstudio_app.ui.SettingsScreen
import com.joking.jstudio_app.ui.SkillScreen
import com.joking.jstudio_app.ui.BallFaceMark
import com.joking.jstudio_app.ui.TaskScreen
import com.joking.jstudio_app.ui.TaskViewModel
import com.joking.jstudio_app.ui.rememberDynamicSeed
import com.joking.jstudio_app.ui.theme.JStudioAppTheme
import com.joking.jstudio_app.ui.theme.StartupSurfaceTheme
import com.joking.jstudio_app.ui.theme.BubbleStyle
import com.joking.jstudio_app.ui.theme.UiAnimMode
import com.joking.jstudio_app.ui.theme.UiStyle
import com.joking.jstudio_app.ui.RichTextSegmentsContent
import com.joking.jstudio_app.ui.splitRichTextSegments
import com.joking.jstudio_app.util.FileLogger
import com.joking.jstudio_app.util.LocaleHelper
import com.joking.jstudio_app.util.PermissionManager
import com.joking.jstudio_app.util.StartupCleaner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.ref.WeakReference
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val applied = LocaleHelper.currentLanguage(newBase)
        val language = if (applied == "system") {
            LocaleHelper.cachedLanguage(newBase) ?: applied
        } else {
            applied
        }
        val localeList = when (language) {
            "zh" -> LocaleList.forLanguageTags("zh")
            "en" -> LocaleList.forLanguageTags("en")
            else -> LocaleList.getEmptyLocaleList()
        }
        val config = newBase.resources.configuration
        config.setLocales(localeList)
        val context = newBase.createConfigurationContext(config)
        super.attachBaseContext(context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        FileLogger.init(this)
        val prevCrashHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            FileLogger.logCritical(
                "crash",
                "未捕获异常（线程 ${thread.name}）：${e.javaClass.simpleName}: ${e.message}",
                e,
            )
            prevCrashHandler?.uncaughtException(thread, e)
        }
        runCatching {
            val pi = packageManager.getPackageInfo(packageName, 0)
            FileLogger.log("app", "应用启动 version=${pi.versionName}")
        }.onFailure { FileLogger.log("app", "应用启动") }

        AppPreload.start(application)
        com.joking.jstudio_app.speech.SpeechPreload.start(application)

        handleNotificationIntent(intent)
        PermissionManager.register(this)
        lifecycleScope.launch(Dispatchers.IO) {
            FileLogger.cleanupExpired()
            StatusService.start(this@MainActivity)
            TaskScheduler.onAppStart(applicationContext)
            WorkManager.getInstance(this@MainActivity).enqueueUniquePeriodicWork(
                TaskDispatchWorker.UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<TaskDispatchWorker>(15, TimeUnit.MINUTES).build(),
            )
        }
        setContent { Root() }
    }

    private fun handleNotificationIntent(src: Intent?) {
        val sessionId = src?.getStringExtra(NotifyHelper.EXTRA_SESSION_ID)
        val taskId = src?.getStringExtra(NotifyHelper.EXTRA_TASK_ID)
        if (sessionId != null) PendingNav.sessionId = sessionId
        if (taskId != null) PendingNav.taskId = taskId
        src?.removeExtra(NotifyHelper.EXTRA_SESSION_ID)
        src?.removeExtra(NotifyHelper.EXTRA_TASK_ID)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        PermissionManager.onRequestPermissionsResult(requestCode, grantResults)
    }

    override fun onStart() {
        super.onStart()
        current = WeakReference(this)
        FloatingChatWindow.dismiss(animate = false)
        FloatingBallController.onAppForeground(applicationContext)
    }

    override fun onResume() {
        super.onResume()
        NotifyHelper.uiResumed = true
        TaskRunDispatcher.dispatchPending(this)
    }

    override fun onPause() {
        super.onPause()
        NotifyHelper.uiResumed = false
    }

    override fun onStop() {
        super.onStop()
        if (current?.get() === this) current = null
        if (isFinishing) {
            FloatingBallController.onAppDestroyed(applicationContext)
        } else {
            FloatingBallController.onAppBackground(applicationContext)
        }
    }

    override fun onDestroy() {
        FileLogger.log("app", "MainActivity onDestroy（finishing=$isFinishing）")
        FloatingBallController.onAppDestroyed(applicationContext)
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var current: WeakReference<MainActivity>? = null

        fun captureSelfBitmap(): android.graphics.Bitmap? {
            val activity = current?.get() ?: return null
            return runCatching {
                val decor = activity.window.decorView
                if (!decor.isShown || decor.width == 0 || decor.height == 0) return null
                val bmp = android.graphics.Bitmap.createBitmap(
                    decor.width, decor.height, android.graphics.Bitmap.Config.ARGB_8888,
                )
                decor.draw(android.graphics.Canvas(bmp))
                bmp
            }.getOrNull()
        }
    }
}

@Composable
private fun Root() {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val ready by AppPreload.ready.collectAsStateWithLifecycle()

    val settings by SettingsStore.settingsFlow(context).collectAsStateWithLifecycle(AppSettings())
    var settingsCategory by rememberSaveable { mutableStateOf("HOME") }
    var route by rememberSaveable { mutableStateOf(ScreenRoute.CHAT) }
    val rootScope = rememberCoroutineScope()

    val darkTheme = when (settings.theme) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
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
    ) {
        AppBackground(settings) {
            var onboardingDone by remember { mutableStateOf(true) }
            LaunchedEffect(Unit) {
                onboardingDone = runCatching { SettingsStore.getOnboardingDone(context) }.getOrDefault(true)
            }
            var activityResumed by remember { mutableStateOf(false) }
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    activityResumed = event == Lifecycle.Event.ON_RESUME
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            val startupGate = !ready || !onboardingDone
            LaunchedEffect(ready, startupGate, activityResumed) {
                if (ready && !startupGate && activityResumed) {
                    FloatingBallController.onAppUiReady(context.applicationContext)
                }
            }
            if (!ready) {
                SplashScreen()
            } else {
                val chatVm = remember(app) { AppPreload.chat() ?: ChatViewModel(app) }
                val taskVm = remember(app) { AppPreload.task() ?: TaskViewModel(app) }
                val builderVm = remember(app) { AppPreload.builder() ?: BuilderViewModel(app) }
                LaunchedEffect(chatVm) { NodeWebBridge.attachViewModels(app, chatVm, taskVm, builderVm) }
                LaunchedEffect(chatVm, taskVm) {
                    while (true) {
                        PendingNav.takeSession()?.let { id ->
                            chatVm.selectSession(id)
                            route = ScreenRoute.CHAT
                        }
                        PendingNav.takeTask()?.let { id ->
                            taskVm.openDetail(id)
                            route = ScreenRoute.TASKS
                        }
                        delay(500)
                    }
                }
                var showExitConfirm by remember { mutableStateOf(false) }
                BackHandler { showExitConfirm = true }
                if (showExitConfirm) {
                    AlertDialog(
                        onDismissRequest = { showExitConfirm = false },
                        title = { Text(stringResource(R.string.app_exit_title)) },
                        text = {
                            Text(stringResource(R.string.app_exit_message, stringResource(R.string.app_name)))
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showExitConfirm = false
                                (context as? Activity)?.finishAffinity()
                            }) { Text(stringResource(R.string.app_exit_confirm)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showExitConfirm = false }) {
                                Text(stringResource(R.string.chat_cancel))
                            }
                        },
                    )
                }
                AnimatedContent(
                    targetState = route,
                    transitionSpec = {
                        val dir = if (targetState.depth() >= initialState.depth()) 1 else -1
                        val slideSpec = tween<IntOffset>(AppAnim.EnterMs, easing = AppAnim.Easing)
                        (fadeIn(tween(AppAnim.EnterMs, easing = AppAnim.Easing)) +
                            slideInHorizontally(slideSpec) { dir * it / 12 })
                            .togetherWith(
                                fadeOut(tween(AppAnim.EnterMs, easing = AppAnim.Easing)) +
                                    slideOutHorizontally(slideSpec) { -dir * it / 12 },
                            )
                    },
                    label = "routeContent",
                ) { currentRoute ->
                    when (currentRoute) {
                        ScreenRoute.CHAT -> ChatScreen(
                            viewModel = chatVm,
                            onOpenSettings = { route = ScreenRoute.SETTINGS },
                            onOpenTasks = { route = ScreenRoute.TASKS },
                            onOpenBrowser = { route = ScreenRoute.BROWSER },
                            onOpenSkills = { route = ScreenRoute.SKILLS },
                        )
                        ScreenRoute.TASKS -> TaskScreen(
                            viewModel = taskVm,
                            onBack = { route = ScreenRoute.CHAT },
                            onOpenSession = { id ->
                                chatVm.selectSession(id)
                                route = ScreenRoute.CHAT
                            },
                        )
                        ScreenRoute.LOGS -> LogViewerScreen(onBack = { route = ScreenRoute.SETTINGS })
                        ScreenRoute.SETTINGS -> SettingsScreen(
                            settings = settings,
                            onBack = { route = ScreenRoute.CHAT },
                            categoryKey = settingsCategory,
                            onCategoryChange = { settingsCategory = it },
                            onOpenLogs = { route = ScreenRoute.LOGS },
                            builderVm = builderVm,
                        )
                        ScreenRoute.BROWSER -> BrowserScreen(initialUrl = null, onBack = { route = ScreenRoute.CHAT })
                        ScreenRoute.SKILLS -> SkillScreen(onBack = { route = ScreenRoute.CHAT })
                    }
                }
                val browserRequest = BrowserNav.pendingUrl
                if (browserRequest != null) {
                    BrowserScreen(
                        initialUrl = browserRequest,
                        onBack = { BrowserNav.pendingUrl = null },
                    )
                }
            }
            if (ready && startupGate) {
                StartupBackdrop()
            }
            if (ready && !onboardingDone) {
                OnboardingScreen(
                    onComplete = {
                        rootScope.launch {
                            runCatching { SettingsStore.setOnboardingDone(context.applicationContext, true) }
                                .onFailure { FileLogger.logError("onboarding", "引导完成标记写入失败：${it.message}", it) }
                            onboardingDone = true
                        }
                    },
                )
            }
        }
    }
}
private enum class ScreenRoute { CHAT, TASKS, LOGS, SETTINGS, BROWSER, SKILLS }

private fun ScreenRoute.depth(): Int = when (this) {
    ScreenRoute.CHAT -> 0
    ScreenRoute.SETTINGS -> 1
    ScreenRoute.LOGS -> 3
    ScreenRoute.TASKS -> 4
    ScreenRoute.BROWSER -> 1
    ScreenRoute.SKILLS -> 1
}

private fun String.toComposeColorOrNull(): Color? = runCatching {
    if (isBlank()) null else Color(android.graphics.Color.parseColor(this))
}.getOrNull()

object AppPreload {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _ready = MutableStateFlow(false)

    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    @Volatile
    private var chat: ChatViewModel? = null

    @Volatile
    private var task: TaskViewModel? = null

    @Volatile
    private var builder: BuilderViewModel? = null

    @Volatile
    private var started = false

    private const val PRELOAD_TIMEOUT_MS = 20_000L

    @Synchronized
    fun start(app: Application) {
        if (started) return
        started = true
        scope.launch {
            try {
                withTimeoutOrNull(PRELOAD_TIMEOUT_MS) {
                    withContext(Dispatchers.IO) { StartupCleaner.clean(app) }
                    val c = ChatViewModel(app)
                    val t = TaskViewModel(app)
                    val b = BuilderViewModel(app)
                    chat = c
                    task = t
                    builder = b
                    withTimeoutOrNull(1_500) {
                        delay(100)
                        c.currentSessionLoaded.first { it }
                    }
                }
            } catch (e: Exception) {
                FileLogger.logError("preload", "界面预加载失败：${e.message}", e)
            } finally {
                _ready.value = true
            }
        }
    }

    fun chat(): ChatViewModel? = chat

    fun task(): TaskViewModel? = task

    fun builder(): BuilderViewModel? = builder
}

@Composable
private fun SplashScreen(statusText: String? = null) {
    StartupSurfaceTheme {
        SplashContent(statusText)
    }
}

@Composable
private fun SplashContent(statusText: String? = null) {
    val colors = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "splashBreath")
    val breath by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "splashBreathValue",
    )
    val dotPulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 720, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "splashDotPulse",
    )
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BallFaceMark(
            modifier = Modifier
                .size(76.dp)
                .graphicsLayer {
                    scaleX = breath
                    scaleY = breath
                },
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onSurface,
        )
        Spacer(Modifier.height(16.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(0, 1, 2).forEach { phase ->
                val base = 0.35f + 0.65f * ((dotPulse + phase * 0.33f) % 1f)
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .graphicsLayer(alpha = base)
                        .background(colors.primary, CircleShape),
                )
            }
        }
        AnimatedVisibility(
            visible = statusText != null,
            enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                expandVertically(tween(200, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                shrinkVertically(tween(160, easing = FastOutSlowInEasing)),
        ) {
            Text(
                text = statusText.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 14.dp),
            )
        }
    }
}

@Composable
private fun StartupBackdrop() {
    StartupSurfaceTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
        ) {
            SplashContent()
        }
    }
}

