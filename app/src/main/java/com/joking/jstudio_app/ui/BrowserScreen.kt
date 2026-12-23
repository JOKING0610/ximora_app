package com.joking.jstudio_app.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.joking.jstudio_app.browser.BrowserDownloadProgress
import com.joking.jstudio_app.browser.BrowserDownloads
import com.joking.jstudio_app.util.DownloadCenter
import com.joking.jstudio_app.browser.BrowserEngine
import com.joking.jstudio_app.browser.BrowserHistory
import com.joking.jstudio_app.browser.BrowserTabsStore
import com.joking.jstudio_app.browser.BrowserUa
import com.joking.jstudio_app.browser.PageDialog
import com.joking.jstudio_app.browser.TabInfo
import com.joking.jstudio_app.browser.WebFileChooser
import com.joking.jstudio_app.browser.WebTab
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.LocalUiStyle
import com.joking.jstudio_app.util.MediaFiles
import java.util.Locale
import kotlin.math.roundToInt
import java.net.URLEncoder

object BrowserNav {
    var pendingUrl: String? by mutableStateOf(null)
}

object UserBrowser {
    const val SESSION = BrowserEngine.USER_BROWSER_SESSION

    var revision: Int by mutableIntStateOf(0)
        private set

    fun bump() {
        revision++
    }

    private fun pool(context: Context) = BrowserEngine.of(context).pool

    fun openUrl(context: Context, url: String) {
        val p = pool(context)
        val active = p.current(SESSION)
        if (active == null) {
            BrowserEngine.openUserTab(context, url)
        } else {
            active.loadNow(url)
        }
        bump()
    }

    fun openInNewTab(context: Context, url: String) {
        BrowserEngine.openUserTab(context, url)
        bump()
    }

    fun newBlankTab(context: Context) {
        BrowserEngine.openUserTab(context, null)
        bump()
    }

    fun blankTabId(context: Context): String? {
        val p = pool(context)
        return p.list(SESSION).firstOrNull { info ->
            val tab = p.tabById(info.id)
            tab != null && !tab.loading && tab.error == null &&
                (tab.view.url.isNullOrBlank() || tab.view.url == "about:blank") &&
                tab.pendingUrl.isNullOrBlank()
        }?.id
    }

    fun restoreLazy(context: Context, url: String, title: String = "") {
        BrowserEngine.restoreUserTabLazy(context, url, title)
        bump()
    }

    fun close(context: Context, id: String) {
        pool(context).close(SESSION, id)
        bump()
    }

    fun switchTo(context: Context, id: String) {
        pool(context).switchTo(SESSION, id)
        bump()
    }

    fun active(context: Context): WebTab? = pool(context).current(SESSION)

    fun activeId(context: Context): String? = pool(context).currentTabId(SESSION)

    fun list(context: Context): List<TabInfo> = pool(context).list(SESSION)

    fun setDisplayed(context: Context, id: String) {
        pool(context).setDisplayed(id)
    }

    fun clearDisplayed(context: Context, id: String) {
        pool(context).clearDisplayed(id)
    }

    fun ensureHosted(context: Context) {
        pool(context).ensureHosted(SESSION)
    }

    fun setUiVisible(context: Context, visible: Boolean) {
        pool(context).setUiVisible(SESSION, visible)
    }

    fun answerDialog(context: Context, accepted: Boolean, text: String?) {
        active(context)?.dialogs?.answer(accepted, text)
        bump()
    }
}

internal fun resolveBrowserInput(raw: String): String {
    val t = raw.trim()
    if (t.isEmpty()) return ""
    if (t.startsWith("http://") || t.startsWith("https://") || t.startsWith("file://")) return t
    if (t.startsWith("/")) return "file://$t"
    val looksLikeUrl = !t.contains(' ') && t.contains('.') &&
        t.all { it.code < 128 && (it.isLetterOrDigit() || ".-_:/?#[]@!$&'()*+,;=%~".contains(it)) }
    if (looksLikeUrl) return "https://$t"
    if (t == "localhost" || t.matches(Regex("\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?"))) return "http://$t"
    return "https://www.bing.com/search?q=" + URLEncoder.encode(t, "UTF-8")
}

private fun saveTabSnapshot(context: Context, tabs: List<TabInfo>, activeId: String?) {
    val activeIdx = tabs.indexOfFirst { it.id == activeId }
    val urls = ArrayList<String>(tabs.size)
    val titles = ArrayList<String>(tabs.size)
    var cleanActive = 0
    tabs.forEachIndexed { i, t ->
        val u = t.url
        if (u.startsWith("http://") || u.startsWith("https://") || u.startsWith("file://")) {
            if (i == activeIdx) cleanActive = urls.size
            urls += u
            titles += t.title
        }
    }
    if (urls.isNotEmpty()) BrowserTabsStore.save(context, urls, cleanActive, titles)
}

private fun openInSystemBrowser(context: Context, url: String) {
    val u = url.trim()
    if (!u.startsWith("http://") && !u.startsWith("https://")) return
    val ok = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(u))
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.isSuccess
    if (!ok) Toast.makeText(context, "没有可用的系统浏览器", Toast.LENGTH_SHORT).show()
}


@Composable
private fun isDark(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
private fun xmSurface(dark: Boolean) = AppColors.surface(dark, LocalUiStyle.current)

@Composable
private fun xmSurfaceSubtle(dark: Boolean) = AppColors.surfaceSubtle(dark, LocalUiStyle.current)

@Composable
private fun xmFrost(dark: Boolean) = AppColors.frost(dark, LocalUiStyle.current)

@Composable
private fun xmFrostSubtle(dark: Boolean) = AppColors.frostSubtle(dark, LocalUiStyle.current)

@Composable
private fun xmBorder(dark: Boolean) = AppColors.hairline(dark, LocalUiStyle.current)

@Composable
private fun xmPrimary(dark: Boolean) = AppColors.primary(dark, LocalUiStyle.current)

@Composable
private fun xmPrimarySoft(dark: Boolean) = AppColors.primarySoft(dark, LocalUiStyle.current)

@Composable
private fun xmOnPrimary(dark: Boolean) = AppColors.onPrimary(dark, LocalUiStyle.current)

@Composable
private fun xmText(dark: Boolean) = AppColors.text(dark, LocalUiStyle.current)

@Composable
private fun xmTextSub(dark: Boolean) = AppColors.textSub(dark, LocalUiStyle.current)

@Composable
private fun xmMuted(dark: Boolean) = AppColors.muted(dark, LocalUiStyle.current)

@Composable
private fun xmDanger(dark: Boolean) = AppColors.danger(dark, LocalUiStyle.current)

@Composable
private fun xmDangerSoft(dark: Boolean) = AppColors.dangerSoft(dark, LocalUiStyle.current)

@Composable
private fun BrowserGhostButton(
    icon: ImageVector,
    desc: String,
    enabled: Boolean = true,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val dark = isDark()
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (active) xmPrimarySoft(dark) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = desc,
            modifier = Modifier.size(20.dp),
            tint = when {
                !enabled -> xmMuted(dark).copy(alpha = 0.38f)
                active -> xmPrimary(dark)
                else -> xmTextSub(dark)
            },
        )
    }
}

@Composable
private fun BrowserTabCounter(count: Int, active: Boolean, dark: Boolean, onClick: () -> Unit) {
    val boxShape = uiShape(6.dp)
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (active) xmPrimarySoft(dark) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(boxShape)
                .border(1.5.dp, if (active) xmPrimary(dark) else xmTextSub(dark), boxShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "$count",
                style = MaterialTheme.typography.labelSmall,
                color = if (active) xmPrimary(dark) else xmTextSub(dark),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BrowserMenuItem(
    label: String,
    icon: ImageVector,
    dark: Boolean,
    enabled: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) xmText(dark) else xmMuted(dark).copy(alpha = 0.7f),
            )
        },
        leadingIcon = {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (enabled) xmTextSub(dark) else xmMuted(dark).copy(alpha = 0.45f),
            )
        },
        trailingIcon = trailing,
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
private fun CollapsedSlot(
    visible: Boolean,
    expandedWidth: Dp = 34.dp,
    content: @Composable () -> Unit,
) {
    val width by animateDpAsState(
        targetValue = if (visible) expandedWidth else 0.dp,
        animationSpec = AppAnim.stateSpec(),
        label = "toolbarSlot",
    )
    Box(
        Modifier
            .width(width)
            .clipToBounds(),
    ) {
        if (visible) content()
    }
}

private fun attachTabView(frame: FrameLayout, tab: WebTab?) {
    val target = tab?.view
    if (frame.childCount == 1 && target != null && frame.getChildAt(0) === target) return
    frame.removeAllViews()
    target?.let {
        (it.parent as? android.view.ViewGroup)?.removeView(it)
        frame.addView(
            it,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
        )
        it.post {
            it.requestLayout()
            it.invalidate()
        }
    }
}

private object BrowserSurfaces {
    private class Entry(val owner: Any, val priority: Int) {
        var frame: FrameLayout? = null
        var uiVisible = false
    }

    private val entries = ArrayList<Entry>()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun register(context: Context, owner: Any, priority: Int = 0) {
        val e = entries.firstOrNull { it.owner === owner }
        if (e == null) {
            entries.add(Entry(owner, priority).also { it.uiVisible = true })
            UserBrowser.setUiVisible(context, true)
        } else {
            if (!e.uiVisible) {
                e.uiVisible = true
                UserBrowser.setUiVisible(context, true)
            }
            entries.remove(e)
            entries.add(e)
        }
        refresh(context)
    }

    fun unregister(context: Context, owner: Any) {
        val removed = entries.filter { it.owner === owner }
        if (removed.isEmpty()) return
        entries.removeAll(removed)
        if (removed.any { it.uiVisible }) UserBrowser.setUiVisible(context, false)
        mainHandler.post { refresh(context) }
    }

    fun bind(context: Context, owner: Any, frame: FrameLayout) {
        val e = entries.firstOrNull { it.owner === owner }
        if (e == null) {
            entries.add(Entry(owner, 0).also { it.frame = frame })
        } else {
            if (e.frame === frame) return
            e.frame = frame
        }
        refresh(context)
    }

    fun refresh(context: Context) {
        var topEntry: Entry? = null
        for (e in entries) {
            if (e.frame == null) continue
            if (topEntry == null || e.priority >= topEntry.priority) topEntry = e
        }
        val top = topEntry?.frame
        if (top == null) {
            entries.forEach { it.frame?.removeAllViews() }
            UserBrowser.ensureHosted(context)
            return
        }
        entries.forEach { e -> e.frame?.takeIf { it !== top }?.removeAllViews() }
        attachTabView(top, UserBrowser.active(context))
    }
}

@Composable
private fun DisplayRegistration(currentId: String?) {
    val context = LocalContext.current
    var displayedId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(currentId) {
        displayedId?.let { UserBrowser.clearDisplayed(context, it) }
        currentId?.let { UserBrowser.setDisplayed(context, it) }
        displayedId = currentId
        BrowserSurfaces.refresh(context)
    }
    DisposableEffect(Unit) {
        onDispose {
            displayedId?.let { UserBrowser.clearDisplayed(context, it) }
        }
    }
}

@Composable
private fun SurfaceResumeRefresh(context: Context) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) BrowserSurfaces.refresh(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

@Composable
fun BrowserScreen(initialUrl: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val dark = isDark()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var addressInput by remember { mutableStateOf(TextFieldValue(initialUrl.orEmpty())) }
    var addressEditing by remember { mutableStateOf(false) }
    var syncedUrl by remember { mutableStateOf(initialUrl.orEmpty()) }
    var showTabSwitcher by remember { mutableStateOf(false) }
    var pendingNewTab by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showDownloads by remember { mutableStateOf(false) }
    var historyTick by remember { mutableIntStateOf(0) }
    val historyRevision = BrowserHistory.revision
    var promptInput by remember { mutableStateOf("") }
    var findOpen by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findCurrent by remember { mutableIntStateOf(0) }
    var findTotal by remember { mutableIntStateOf(0) }
    val findFocus = remember { FocusRequester() }
    val downloadTasks by BrowserDownloads.progress.collectAsStateWithLifecycle()
    var downloadPanelOpen by remember { mutableStateOf(false) }

    val surfaceOwner = remember { Any() }
    DisposableEffect(surfaceOwner) {
        BrowserSurfaces.register(context, surfaceOwner, priority = 1)
        onDispose { BrowserSurfaces.unregister(context, surfaceOwner) }
    }
    val fileChooserLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        val uris: Array<Uri>? = when {
            result.resultCode != Activity.RESULT_OK || data == null -> null
            data.clipData != null -> {
                val clip = data.clipData!!
                Array(clip.itemCount) { i -> clip.getItemAt(i).uri }
            }
            data.data != null -> arrayOf(data.data!!)
            else -> null
        }
        WebFileChooser.deliver(uris)
    }
    DisposableEffect(Unit) {
        WebFileChooser.register { intent -> runCatching { fileChooserLauncher.launch(intent) } }
        onDispose { WebFileChooser.register(null) }
    }
    LaunchedEffect(Unit) {
        BrowserEngine.of(context).pool.events.collect { UserBrowser.bump() }
    }
    LaunchedEffect(initialUrl) {
        val url = initialUrl?.trim().orEmpty()
        if (url.isNotEmpty()) UserBrowser.openUrl(context, url)
    }
    LaunchedEffect(Unit) {
        if (!initialUrl.isNullOrBlank()) return@LaunchedEffect
        val blankId = UserBrowser.blankTabId(context)
        if (blankId != null) {
            UserBrowser.switchTo(context, blankId)
            return@LaunchedEffect
        }
        if (UserBrowser.list(context).isEmpty()) {
            val snapshot = withContext(Dispatchers.IO) { BrowserTabsStore.load(context) }
            snapshot.urls.forEachIndexed { i, u ->
                UserBrowser.restoreLazy(context, u, snapshot.titles.getOrNull(i).orEmpty())
            }
        }
        UserBrowser.newBlankTab(context)
    }
    val revision = UserBrowser.revision
    val tabs = remember(revision) { UserBrowser.list(context) }
    val activeId = UserBrowser.activeId(context)
    val snapshotKey = remember(revision, activeId) {
        buildString {
            tabs.forEach { append(it.id).append('\u0002').append(it.url).append('\u0002').append(it.title).append('\u0001') }
            append(activeId.orEmpty())
        }
    }
    LaunchedEffect(snapshotKey) {
        delay(200)
        saveTabSnapshot(context, tabs, activeId)
    }
    val active = UserBrowser.active(context)
    LaunchedEffect(activeId) {
        val tab = active ?: return@LaunchedEffect
        val url = tab.pendingUrl?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        tab.pendingUrl = null
        tab.view.loadUrl(url)
    }
    LaunchedEffect(activeId, active?.view?.url) {
        val u = active?.view?.url.orEmpty().takeIf { it != "about:blank" }.orEmpty()
        if (u == syncedUrl) return@LaunchedEffect
        if (addressEditing && addressInput.text != syncedUrl) return@LaunchedEffect
        if (u.isEmpty() && active?.loading == true && addressInput.text.isNotEmpty()) return@LaunchedEffect
        addressInput = TextFieldValue(u)
        syncedUrl = u
    }
    LaunchedEffect(addressEditing) {
        if (!addressEditing) return@LaunchedEffect
        val len = addressInput.text.length
        if (len > 0 && addressInput.selection != TextRange(0, len)) {
            addressInput = addressInput.copy(selection = TextRange(0, len))
        }
    }
    DisposableEffect(active?.view) {
        val view = active?.view
        view?.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN && addressEditing) {
                addressEditing = false
                focusManager.clearFocus()
                keyboard?.hide()
            }
            false
        }
        onDispose { view?.setOnTouchListener(null) }
    }
    DisposableEffect(active?.view) {
        val view = active?.view
        view?.setFindListener { current, total, _ ->
            findCurrent = current
            findTotal = total
        }
        onDispose {
            runCatching { view?.clearMatches() }
            runCatching { view?.setFindListener(null) }
        }
    }
    LaunchedEffect(findOpen, findQuery, activeId) {
        val view = active?.view ?: return@LaunchedEffect
        if (!findOpen) return@LaunchedEffect
        if (findQuery.isBlank()) {
            view.clearMatches()
            findCurrent = 0
            findTotal = 0
        } else {
            delay(180)
            view.findAllAsync(findQuery)
        }
    }
    LaunchedEffect(findOpen) {
        if (findOpen) {
            findFocus.requestFocus()
        } else {
            findQuery = ""
            findCurrent = 0
            findTotal = 0
            active?.view?.clearMatches()
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }
    DisplayRegistration(currentId = activeId)
    BackHandler {
        when {
            findOpen -> findOpen = false
            showHistory -> showHistory = false
            showDownloads -> showDownloads = false
            showTabSwitcher -> showTabSwitcher = false
            pendingNewTab -> pendingNewTab = false
            active?.canGoBack() == true -> active.goBack()
            else -> onBack()
        }
    }
    LaunchedEffect(activeId, active?.view?.url) {
        val u = active?.view?.url
        if (!u.isNullOrBlank() && u != "about:blank") pendingNewTab = false
    }
    SurfaceResumeRefresh(context)

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(xmSurface(dark))
                .statusBarsPadding(),
        ) {
            AndroidView(
                factory = { ctx -> FrameLayout(ctx) },
                modifier = Modifier.fillMaxSize(),
                update = { frame -> BrowserSurfaces.bind(context, surfaceOwner, frame) },
            )
            BrowserProgressBar(
                progress = active?.progress ?: 0,
                loading = active?.loading == true,
                color = xmPrimary(dark),
                modifier = Modifier.align(Alignment.TopCenter),
            )
            val activeUrl = active?.view?.url.orEmpty()
            val showNewTabPage = pendingNewTab || active == null ||
                (activeUrl.isBlank() && active.error == null && !active.loading)
            if (showNewTabPage) {
                NewTabPage(
                    dark = dark,
                    tabs = tabs,
                    activeId = activeId,
                    history = remember(historyTick, historyRevision) { BrowserHistory.recent(context, 8) },
                    onSearch = { addressEditing = true },
                    onViewHistory = {
                        historyTick++
                        showHistory = true
                    },
                    onOpenUrl = {
                        if (pendingNewTab) {
                            pendingNewTab = false
                            UserBrowser.openInNewTab(context, it)
                        } else {
                            UserBrowser.openUrl(context, it)
                        }
                    },
                    onSwitchTab = {
                        pendingNewTab = false
                        UserBrowser.switchTo(context, it)
                    },
                )
            }
            val tabError = active?.error
            if (tabError != null && active?.loading == false) {
                BrowserErrorPage(
                    dark = dark,
                    error = tabError,
                    onRetry = { active?.reload() },
                    onClose = { activeId?.let { UserBrowser.close(context, it) } },
                )
            }
            this@Column.AnimatedVisibility(
                visible = findOpen,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
                enter = fadeIn(tween(160)) + slideInVertically(initialOffsetY = { -it / 3 }),
                exit = fadeOut(tween(140)) + slideOutVertically(targetOffsetY = { -it / 3 }),
            ) {
                FindBar(
                    dark = dark,
                    query = findQuery,
                    onQueryChange = { findQuery = it },
                    current = findCurrent,
                    total = findTotal,
                    focusRequester = findFocus,
                    onPrevious = { active?.view?.findNext(true) },
                    onNext = { active?.view?.findNext(false) },
                    onClose = { findOpen = false },
                )
            }
            this@Column.AnimatedVisibility(
                visible = showTabSwitcher,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(170)),
                exit = fadeOut(tween(140)),
            ) {
                TabSwitcherPanel(
                    dark = dark,
                    tabs = tabs,
                    activeId = activeId,
                    onSelect = {
                        UserBrowser.switchTo(context, it)
                        showTabSwitcher = false
                    },
                    onClose = { UserBrowser.close(context, it) },
                    onNewTab = {
                        pendingNewTab = true
                        showTabSwitcher = false
                    },
                    onDismiss = { showTabSwitcher = false },
                )
            }
            this@Column.AnimatedVisibility(
                visible = showHistory,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(170)),
                exit = fadeOut(tween(140)),
            ) {
                HistoryPanel(
                    dark = dark,
                    entries = remember(historyTick, historyRevision) { BrowserHistory.recent(context, 200) },
                    onOpen = {
                        showHistory = false
                        if (pendingNewTab) {
                            pendingNewTab = false
                            UserBrowser.openInNewTab(context, it)
                        } else {
                            UserBrowser.openUrl(context, it)
                        }
                    },
                    onRemove = {
                        BrowserHistory.remove(context, it)
                        historyTick++
                    },
                    onClear = {
                        BrowserHistory.clear(context)
                        historyTick++
                    },
                    onDismiss = { showHistory = false },
                )
            }
            this@Column.AnimatedVisibility(
                visible = showDownloads,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(170)),
                exit = fadeOut(tween(140)),
            ) {
                DownloadHistoryPanel(
                    dark = dark,
                    entries = remember(historyTick, showDownloads) {
                        BrowserDownloads.history(context)
                    },
                    onOpen = { entry ->
                        showDownloads = false
                        openLocalMedia(context, entry.path, MediaFiles.mimeOf(entry.path))
                    },
                    onClear = {
                        BrowserDownloads.clearHistory(context)
                        historyTick++
                    },
                    onDismiss = { showDownloads = false },
                )
            }
            if (downloadTasks.isNotEmpty()) {
                DownloadProgressOverlay(
                    items = downloadTasks,
                    dark = dark,
                    expanded = downloadPanelOpen,
                    onToggleExpanded = { downloadPanelOpen = !downloadPanelOpen },
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
        }

        BrowserToolbar(
            dark = dark,
            address = addressInput,
            onAddressChange = { addressInput = it },
            addressFocused = addressEditing,
            onAddressFocusChange = { focused -> if (!focused) addressEditing = false },
            onStartEditing = { addressEditing = true },
            onSubmit = {
                resolveBrowserInput(addressInput.text).takeIf { it.isNotEmpty() }?.let {
                    if (pendingNewTab) {
                        pendingNewTab = false
                        UserBrowser.openInNewTab(context, it)
                    } else {
                        UserBrowser.openUrl(context, it)
                    }
                }
                addressEditing = false
                focusManager.clearFocus()
                keyboard?.hide()
            },
            canGoBack = active?.canGoBack() == true,
            canGoForward = active?.canGoForward() == true,
            loading = active?.loading == true,
            tabCount = tabs.size,
            switcherOpen = showTabSwitcher,
            canAct = active != null,
            uaMobile = BrowserUa.isMobile(),
            onClose = onBack,
            onUaMode = { mode ->
                if (BrowserUa.set(context, mode)) {
                    BrowserEngine.of(context).devtools.applyUaMode()
                    active?.reload()
                }
            },
            onGoBack = { active?.goBack() },
            onGoForward = { active?.goForward() },
            onReloadOrStop = { active?.let { if (it.loading) it.stop() else it.reload() } },
            onToggleSwitcher = { showTabSwitcher = !showTabSwitcher },
            onHistory = {
                historyTick++
                showHistory = true
            },
            onDownloads = {
                historyTick++
                showDownloads = true
            },
            onCancelEdit = {
                addressEditing = false
                focusManager.clearFocus()
                keyboard?.hide()
            },
            onFind = { findOpen = true },
            onCopyLink = { copyUrl(context, active?.view?.url.orEmpty()) },
            onShareLink = { shareUrl(context, active?.view?.url.orEmpty()) },
            onOpenExternal = { openInSystemBrowser(context, active?.view?.url.orEmpty()) },
        )
    }

    val pendingPageDialog = active?.dialogs?.current
    if (pendingPageDialog != null) {
        AlertDialog(
            onDismissRequest = { UserBrowser.answerDialog(context, false, null) },
            title = {
                Text(
                    when (pendingPageDialog.kind) {
                        PageDialog.PROMPT -> "网页输入"
                        PageDialog.CONFIRM -> "网页确认"
                        PageDialog.ALERT -> "网页提示"
                        else -> "网页"
                    },
                )
            },
            text = {
                Column {
                    Text(pendingPageDialog.message)
                    if (pendingPageDialog.kind == PageDialog.PROMPT) {
                        BasicTextField(
                            value = promptInput,
                            onValueChange = { promptInput = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                                color = xmText(dark),
                            ),
                            cursorBrush = SolidColor(xmPrimary(dark)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .clip(uiShape(10.dp))
                                .background(xmSurfaceSubtle(dark))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    UserBrowser.answerDialog(context, true, if (pendingPageDialog.kind == PageDialog.PROMPT) promptInput else null)
                    promptInput = ""
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = {
                    UserBrowser.answerDialog(context, false, null)
                    promptInput = ""
                }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun BrowserToolbar(
    dark: Boolean,
    address: TextFieldValue,
    onAddressChange: (TextFieldValue) -> Unit,
    addressFocused: Boolean,
    onAddressFocusChange: (Boolean) -> Unit,
    onStartEditing: () -> Unit,
    onSubmit: () -> Unit,
    canGoBack: Boolean,
    canGoForward: Boolean,
    loading: Boolean,
    tabCount: Int,
    switcherOpen: Boolean,
    canAct: Boolean,
    uaMobile: Boolean,
    onClose: () -> Unit,
    onUaMode: (String) -> Unit,
    onGoBack: () -> Unit,
    onGoForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onToggleSwitcher: () -> Unit,
    onHistory: () -> Unit,
    onDownloads: () -> Unit = {},
    onCancelEdit: () -> Unit,
    onFind: () -> Unit,
    onCopyLink: () -> Unit,
    onShareLink: () -> Unit,
    onOpenExternal: () -> Unit = {},
) {
    val capsule = RoundedCornerShape(percent = 50)
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(addressFocused) {
        if (addressFocused) runCatching { focusRequester.requestFocus() }
    }
    var menuOpen by remember { mutableStateOf(false) }
    val ringColor by animateColorAsState(
        targetValue = if (addressFocused) xmPrimary(dark) else xmBorder(dark),
        animationSpec = AppAnim.colorSpec(),
        label = "omniboxRing",
    )
    Column(
        Modifier
            .fillMaxWidth()
            .background(
                AppColors.topBarOverride()?.let { AppColors.topBar(dark, LocalUiStyle.current) }
                    ?: xmFrost(dark),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(uiBorderWidth())
                .background(xmBorder(dark)),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            CollapsedSlot(!addressFocused) {
                BrowserGhostButton(Icons.Filled.Close, "关闭浏览器", onClick = onClose)
            }
            CollapsedSlot(!addressFocused) {
                BrowserGhostButton(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    "网页后退",
                    enabled = canGoBack,
                    onClick = onGoBack,
                )
            }
            CollapsedSlot(!addressFocused) {
                BrowserGhostButton(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    "网页前进",
                    enabled = canGoForward,
                    onClick = onGoForward,
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(capsule)
                    .background(if (addressFocused) xmSurface(dark) else xmSurfaceSubtle(dark))
                    .border(
                        width = if (addressFocused) 1.5.dp else uiBorderWidth(),
                        color = ringColor,
                        shape = capsule,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onStartEditing() },
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val secure = address.text.trim().startsWith("https://")
                    val leading = when {
                        address.text.isBlank() -> Icons.Filled.Search
                        secure -> Icons.Filled.Lock
                        else -> GlobeIcon
                    }
                    Icon(
                        leading,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = when {
                            address.text.isBlank() -> xmMuted(dark)
                            secure -> xmPrimary(dark).copy(alpha = 0.85f)
                            else -> xmMuted(dark)
                        },
                    )
                    if (addressFocused) {
                        var gainedFocus by remember { mutableStateOf(false) }
                        BasicTextField(
                            value = address,
                            onValueChange = onAddressChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                                color = xmText(dark),
                            ),
                            cursorBrush = SolidColor(xmPrimary(dark)),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { onSubmit() }),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                                .focusRequester(focusRequester)
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        gainedFocus = true
                                    } else if (gainedFocus) {
                                        onAddressFocusChange(false)
                                    }
                                },
                            decorationBox = { inner -> inner() },
                        )
                    } else {
                        Text(
                            address.text.ifBlank { "搜索或输入网址" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (address.text.isEmpty()) {
                                xmMuted(dark).copy(alpha = 0.75f)
                            } else {
                                xmText(dark)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                        )
                    }
                    if (addressFocused && address.text.isNotEmpty()) {
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable { onAddressChange(TextFieldValue("")) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "清空地址栏",
                                modifier = Modifier.size(14.dp),
                                tint = xmMuted(dark),
                            )
                        }
                    }
                    if (!addressFocused) {
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable(enabled = canAct, onClick = onReloadOrStop),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (loading) Icons.Filled.Close else Icons.Filled.Refresh,
                                contentDescription = if (loading) "停止" else "刷新",
                                modifier = Modifier.size(17.dp),
                                tint = if (canAct) xmTextSub(dark) else xmMuted(dark).copy(alpha = 0.4f),
                            )
                        }
                    }
                }
            }
            CollapsedSlot(addressFocused, expandedWidth = 44.dp) {
                Text(
                    "取消",
                    style = MaterialTheme.typography.labelLarge,
                    color = xmPrimary(dark),
                    modifier = Modifier
                        .clip(uiShape(8.dp))
                        .clickable(onClick = onCancelEdit)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
            CollapsedSlot(!addressFocused) {
                Box {
                    BrowserGhostButton(
                        Icons.Filled.MoreVert,
                        "更多",
                        active = menuOpen,
                        onClick = { menuOpen = true },
                    )
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        BrowserMenuItem("历史记录", HistoryIcon, dark) {
                            menuOpen = false
                            onHistory()
                        }
                        BrowserMenuItem("下载记录", DownloadIcon, dark) {
                            menuOpen = false
                            onDownloads()
                        }
                        HorizontalDivider(color = xmBorder(dark))
                        BrowserMenuItem(
                            label = "手机模式",
                            icon = PhoneIcon,
                            dark = dark,
                            trailing = {
                                if (uaMobile) Icon(
                                    Icons.Filled.Check,
                                    contentDescription = "当前使用手机 UA",
                                    modifier = Modifier.size(16.dp),
                                    tint = xmPrimary(dark),
                                )
                            },
                        ) {
                            menuOpen = false
                            onUaMode(BrowserUa.MOBILE)
                        }
                        BrowserMenuItem(
                            label = "桌面模式",
                            icon = DesktopIcon,
                            dark = dark,
                            trailing = {
                                if (!uaMobile) Icon(
                                    Icons.Filled.Check,
                                    contentDescription = "当前使用桌面 UA",
                                    modifier = Modifier.size(16.dp),
                                    tint = xmPrimary(dark),
                                )
                            },
                        ) {
                            menuOpen = false
                            onUaMode(BrowserUa.DESKTOP)
                        }
                        HorizontalDivider(color = xmBorder(dark))
                        BrowserMenuItem("页面内查找", Icons.Filled.Search, dark, enabled = canAct) {
                            menuOpen = false
                            onFind()
                        }
                        BrowserMenuItem("复制链接", CopyIcon, dark, enabled = canAct) {
                            menuOpen = false
                            onCopyLink()
                        }
                        BrowserMenuItem("分享链接", ShareIcon, dark, enabled = canAct) {
                            menuOpen = false
                            onShareLink()
                        }
                        BrowserMenuItem("在系统浏览器打开", OpenInBrowserIcon, dark, enabled = canAct) {
                            menuOpen = false
                            onOpenExternal()
                        }
                    }
                }
            }
            CollapsedSlot(!addressFocused) {
                BrowserTabCounter(
                    count = tabCount,
                    active = switcherOpen,
                    dark = dark,
                    onClick = onToggleSwitcher,
                )
            }
        }
    }
}

@Composable
private fun BrowserProgressBar(progress: Int, loading: Boolean, color: Color, modifier: Modifier = Modifier) {
    val target = ((progress.coerceIn(0, 100)).coerceAtLeast(5)) / 100f
    val fraction by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "browserProgress",
    )
    AnimatedVisibility(
        visible = loading,
        modifier = modifier.fillMaxWidth(),
        enter = fadeIn(tween(0)),
        exit = fadeOut(tween(220)),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(2.dp)
                    .background(color),
            )
        }
    }
}


@Composable
private fun NewTabPage(
    dark: Boolean,
    tabs: List<TabInfo>,
    activeId: String?,
    history: List<BrowserHistory.Entry>,
    onSearch: () -> Unit,
    onViewHistory: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onSwitchTab: (String) -> Unit,
) {
    val capsule = RoundedCornerShape(percent = 50)
    Box(
        Modifier
            .fillMaxSize()
            .background(xmFrost(dark))
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = 26.dp, bottom = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(uiShape(9.dp))
                        .background(xmPrimarySoft(dark)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        GlobeIcon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = xmPrimary(dark),
                    )
                }
                Text(
                    "星梦浏览器",
                    style = MaterialTheme.typography.titleSmall,
                    color = xmText(dark),
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 9.dp),
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .height(44.dp)
                    .clip(capsule)
                    .background(xmSurfaceSubtle(dark))
                    .border(uiBorderWidth(), xmBorder(dark), capsule)
                    .clickable(onClick = onSearch)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = xmMuted(dark),
                )
                Text(
                    "搜索或输入网址",
                    style = MaterialTheme.typography.bodyMedium,
                    color = xmMuted(dark).copy(alpha = 0.85f),
                    maxLines = 1,
                    modifier = Modifier.padding(start = 9.dp),
                )
            }
            if (history.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 22.dp, start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "历史记录",
                        style = MaterialTheme.typography.labelSmall,
                        color = xmMuted(dark),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "查看全部",
                        style = MaterialTheme.typography.labelSmall,
                        color = xmPrimary(dark),
                        modifier = Modifier
                            .clip(uiShape(6.dp))
                            .clickable(onClick = onViewHistory)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clip(uiShape(12.dp))
                        .background(xmSurfaceSubtle(dark))
                        .border(uiBorderWidth(), xmBorder(dark), uiShape(12.dp)),
                ) {
                    history.take(8).forEachIndexed { i, entry ->
                        if (i > 0) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(uiBorderWidth())
                                    .background(xmBorder(dark)),
                            )
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpenUrl(entry.url) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(26.dp)
                                    .clip(uiShape(8.dp))
                                    .background(xmPrimarySoft(dark)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    siteInitial(entry.url),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = xmPrimary(dark),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Column(
                                Modifier
                                    .weight(1f)
                                    .padding(start = 9.dp),
                            ) {
                                Text(
                                    entry.title.ifBlank { displayHost(entry.url) },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = xmText(dark),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    displayHost(entry.url),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = xmMuted(dark),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                historyTime(entry.at),
                                style = MaterialTheme.typography.labelSmall,
                                color = xmMuted(dark),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            }
            val others = tabs.filter { it.id != activeId && it.url.isNotBlank() }
            if (others.isNotEmpty()) {
                Text(
                    "继续浏览",
                    style = MaterialTheme.typography.labelSmall,
                    color = xmMuted(dark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 22.dp, start = 4.dp),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    others.take(6).forEach { tab ->
                        Row(
                            Modifier
                                .clip(capsule)
                                .background(xmSurfaceSubtle(dark))
                                .border(uiBorderWidth(), xmBorder(dark), capsule)
                                .clickable { onSwitchTab(tab.id) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(xmPrimary(dark)),
                            )
                            Text(
                                tabLabel(tab).take(18),
                                style = MaterialTheme.typography.labelSmall,
                                color = xmTextSub(dark),
                                maxLines = 1,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun siteInitial(url: String): String {
    val host = displayHost(url).trim()
    val ch = host.firstOrNull { it.isLetterOrDigit() } ?: return "#"
    return ch.uppercaseChar().toString()
}


@Composable
private fun TabSwitcherPanel(
    dark: Boolean,
    tabs: List<TabInfo>,
    activeId: String?,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onNewTab: () -> Unit,
    onDismiss: () -> Unit,
) {
    val capsule = RoundedCornerShape(percent = 50)
    Column(
        Modifier
            .fillMaxSize()
            .background(xmFrost(dark))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "标签页",
                style = MaterialTheme.typography.titleMedium,
                color = xmText(dark),
                fontWeight = FontWeight.SemiBold,
            )
            Box(
                Modifier
                    .padding(start = 8.dp)
                    .clip(capsule)
                    .background(xmPrimarySoft(dark))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    "${tabs.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = xmPrimary(dark),
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier
                    .padding(end = 4.dp)
                    .clip(capsule)
                    .background(xmPrimary(dark))
                    .clickable(onClick = onNewTab)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = xmOnPrimary(dark),
                )
                Text(
                    "新建",
                    style = MaterialTheme.typography.labelMedium,
                    color = xmOnPrimary(dark),
                    modifier = Modifier.padding(start = 3.dp),
                )
            }
            BrowserTextAction("完成", xmTextSub(dark), onDismiss)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(tabs, key = { it.id }) { tab ->
                TabCard(
                    dark = dark,
                    tab = tab,
                    active = tab.id == activeId,
                    onSelect = { onSelect(tab.id) },
                    onClose = { onClose(tab.id) },
                )
            }
            item(key = "__new_tab__") {
                NewTabCard(dark, onNewTab)
            }
        }
    }
}

@Composable
private fun TabCard(
    dark: Boolean,
    tab: TabInfo,
    active: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
) {
    val shape = uiShape(14.dp)
    Box(
        Modifier
            .height(134.dp)
            .clip(shape)
            .background(if (active) xmPrimarySoft(dark) else xmSurfaceSubtle(dark))
            .border(
                width = if (active) 1.5.dp else uiBorderWidth(),
                color = if (active) xmPrimary(dark) else xmBorder(dark),
                shape = shape,
            )
            .clickable(onClick = onSelect),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(11.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(uiShape(7.dp))
                        .background(xmFrost(dark)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        siteMark(tab),
                        style = MaterialTheme.typography.labelSmall,
                        color = xmPrimary(dark),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(uiShape(7.dp))
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "关闭标签",
                        modifier = Modifier.size(14.dp),
                        tint = xmMuted(dark),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                tabLabel(tab),
                style = MaterialTheme.typography.bodySmall,
                color = if (active) xmText(dark) else xmTextSub(dark),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                displayHost(tab.url).ifBlank { "空白页" },
                style = MaterialTheme.typography.labelSmall,
                color = xmMuted(dark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        if (tab.loading) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(xmPrimary(dark).copy(alpha = 0.16f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth((tab.progress.coerceIn(2, 100)) / 100f)
                        .height(2.dp)
                        .background(xmPrimary(dark)),
                )
            }
        }
    }
}

@Composable
private fun NewTabCard(dark: Boolean, onClick: () -> Unit) {
    val shape = uiShape(14.dp)
    val borderColor = xmBorder(dark)
    val radius = uiRadius(14.dp)
    Box(
        Modifier
            .height(134.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .drawBehind {
                val stroke = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
                )
                drawRoundRect(
                    color = borderColor,
                    cornerRadius = CornerRadius(radius.toPx()),
                    style = stroke,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = xmPrimary(dark),
            )
            Text(
                "新建标签页",
                style = MaterialTheme.typography.labelSmall,
                color = xmTextSub(dark),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun BrowserTextAction(label: String, color: Color, onClick: () -> Unit, enabled: Boolean = true) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = if (enabled) color else color.copy(alpha = 0.45f),
        modifier = Modifier
            .clip(uiShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}


@Composable
private fun BrowserErrorPage(
    dark: Boolean,
    error: String,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(xmFrost(dark))
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(xmDangerSoft(dark)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Warning,
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                tint = xmDanger(dark),
            )
        }
        Text(
            "网页打开失败",
            style = MaterialTheme.typography.titleSmall,
            color = xmText(dark),
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            friendlyNetworkError(error),
            style = MaterialTheme.typography.bodySmall,
            color = xmTextSub(dark),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            error,
            style = MaterialTheme.typography.labelSmall,
            color = xmMuted(dark),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(top = 10.dp)
                .clip(uiShape(8.dp))
                .background(xmSurfaceSubtle(dark))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
        Row(
            Modifier.padding(top = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ActionPill("重新加载", dark, primary = true, onClick = onRetry)
            ActionPill("关闭标签", dark, primary = false, onClick = onClose)
        }
    }
}

@Composable
private fun ActionPill(label: String, dark: Boolean, primary: Boolean, onClick: () -> Unit) {
    val capsule = RoundedCornerShape(percent = 50)
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = if (primary) xmOnPrimary(dark) else xmTextSub(dark),
        modifier = Modifier
            .clip(capsule)
            .background(if (primary) xmPrimary(dark) else xmSurfaceSubtle(dark))
            .border(if (primary) 0.dp else uiBorderWidth(), if (primary) Color.Transparent else xmBorder(dark), capsule)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

@Composable
private fun FindBar(
    dark: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    current: Int,
    total: Int,
    focusRequester: FocusRequester,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    val capsule = RoundedCornerShape(percent = 50)
    Row(
        Modifier
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clip(capsule)
            .background(xmSurface(dark))
            .border(uiBorderWidth(), xmBorder(dark), capsule)
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = xmMuted(dark),
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                color = xmText(dark),
            ),
            cursorBrush = SolidColor(xmPrimary(dark)),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onNext() }),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .focusRequester(focusRequester),
            decorationBox = { inner ->
                Box {
                    if (query.isEmpty()) {
                        Text(
                            "在页面中查找",
                            style = MaterialTheme.typography.bodySmall,
                            color = xmMuted(dark).copy(alpha = 0.75f),
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            },
        )
        val hasHit = total > 0
        Text(
            if (hasHit) "$current/$total" else "0/0",
            style = MaterialTheme.typography.labelSmall,
            color = if (hasHit) xmPrimary(dark) else xmMuted(dark),
            maxLines = 1,
            modifier = Modifier
                .clip(capsule)
                .background(if (hasHit) xmPrimarySoft(dark) else xmSurfaceSubtle(dark))
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
        FindBarAction(Icons.Filled.KeyboardArrowUp, "上一个", onPrevious)
        FindBarAction(Icons.Filled.KeyboardArrowDown, "下一个", onNext)
        FindBarAction(Icons.Filled.Close, "关闭查找", onClose)
    }
}

@Composable
private fun FindBarAction(icon: ImageVector, desc: String, onClick: () -> Unit) {
    val dark = isDark()
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = desc,
            modifier = Modifier.size(16.dp),
            tint = xmTextSub(dark),
        )
    }
}

@Composable
fun BrowserPreviewPanel(
    modifier: Modifier = Modifier,
    onMove: (dxDp: Float, dyDp: Float) -> Unit = { _, _ -> },
    onResize: (dxDp: Float, dyDp: Float) -> Unit = { _, _ -> },
    onFullscreen: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val dark = isDark()
    val surfaceOwner = remember { Any() }
    DisposableEffect(surfaceOwner) {
        BrowserSurfaces.register(context, surfaceOwner)
        onDispose { BrowserSurfaces.unregister(context, surfaceOwner) }
    }
    LaunchedEffect(Unit) {
        BrowserEngine.of(context).pool.events.collect { UserBrowser.bump() }
    }
    val revision = UserBrowser.revision
    val activeId = remember(revision) { UserBrowser.activeId(context) }
    val active = UserBrowser.active(context)
    DisplayRegistration(currentId = activeId)
    SurfaceResumeRefresh(context)
    val density = LocalDensity.current
    var lastTitleDrag by remember { mutableStateOf(Offset.Zero) }
    val latestMove by rememberUpdatedState(onMove)
    val panelShape = uiShape(14.dp)
    Box(
        modifier
            .background(xmSurface(dark), panelShape)
            .border(uiBorderWidth(), xmBorder(dark), panelShape)
            .clip(panelShape),
    ) {
        Column(Modifier.fillMaxSize()) {
            Box {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(xmFrostSubtle(dark))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (active?.loading == true) {
                        LoadingPulse(dark, Modifier.padding(end = 6.dp))
                    } else {
                        Icon(
                            GlobeIcon,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 5.dp)
                                .size(13.dp),
                            tint = xmPrimary(dark).copy(alpha = 0.8f),
                        )
                    }
                    Text(
                        active?.view?.title?.takeIf { it.isNotBlank() }
                            ?: displayHost(active?.view?.url.orEmpty()).ifBlank { "浏览器预览" },
                        style = MaterialTheme.typography.labelMedium,
                        color = xmText(dark),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .pointerInteropFilter { event ->
                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN -> {
                                        lastTitleDrag = Offset(event.rawX, event.rawY)
                                        true
                                    }
                                    MotionEvent.ACTION_MOVE -> {
                                        val cur = Offset(event.rawX, event.rawY)
                                        val dx = with(density) { (cur.x - lastTitleDrag.x).toDp().value }
                                        val dy = with(density) { (cur.y - lastTitleDrag.y).toDp().value }
                                        lastTitleDrag = cur
                                        if (dx != 0f || dy != 0f) latestMove(dx, dy)
                                        true
                                    }
                                    else -> true
                                }
                            },
                    )
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(uiShape(8.dp))
                            .clickable(onClick = onFullscreen),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            FullscreenIcon,
                            contentDescription = "全屏",
                            modifier = Modifier.size(16.dp),
                            tint = xmPrimary(dark),
                        )
                    }
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(uiShape(8.dp))
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "收起预览",
                            modifier = Modifier.size(15.dp),
                            tint = xmTextSub(dark),
                        )
                    }
                }
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(width = 44.dp, height = 16.dp)
                        .background(xmFrostSubtle(dark), uiShape(8.dp))
                        .pointerInteropFilter { event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    lastTitleDrag = Offset(event.rawX, event.rawY)
                                    true
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    val cur = Offset(event.rawX, event.rawY)
                                    val dx = with(density) { (cur.x - lastTitleDrag.x).toDp().value }
                                    val dy = with(density) { (cur.y - lastTitleDrag.y).toDp().value }
                                    lastTitleDrag = cur
                                    if (dx != 0f || dy != 0f) latestMove(dx, dy)
                                    true
                                }
                                else -> true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(width = 32.dp, height = 4.dp)
                            .clip(uiShape(2.dp))
                            .background(xmMuted(dark).copy(alpha = 0.55f)),
                    )
                }
                BrowserProgressBar(
                    progress = active?.progress ?: 0,
                    loading = active?.loading == true,
                    color = xmPrimary(dark),
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            Box(Modifier.weight(1f)) {
                AndroidView(
                    factory = { ctx -> FrameLayout(ctx) },
                    modifier = Modifier.fillMaxSize(),
                    update = { frame -> BrowserSurfaces.bind(context, surfaceOwner, frame) },
                )
                val activeUrl = active?.view?.url.orEmpty()
                val showBlank = active == null ||
                    (activeUrl.isBlank() && active.error == null && !active.loading)
                if (showBlank) {
                    Column(
                        Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            GlobeIcon,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = xmMuted(dark),
                        )
                        Text(
                            "点右上角全屏图标开始浏览",
                            style = MaterialTheme.typography.bodySmall,
                            color = xmMuted(dark),
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
        PreviewResizeHandle(
            color = xmPrimary(dark),
            modifier = Modifier.align(Alignment.BottomEnd),
            onResize = onResize,
        )
    }
}

@Composable
private fun LoadingPulse(dark: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "pageLoading")
    val alpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pageLoadingAlpha",
    )
    Box(
        modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(xmPrimary(dark).copy(alpha = alpha)),
    )
}

@Composable
private fun PreviewResizeHandle(
    color: Color,
    modifier: Modifier = Modifier,
    onResize: (dxDp: Float, dyDp: Float) -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    var lastRaw by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val latestResize by rememberUpdatedState(onResize)
    Canvas(
        modifier
            .size(28.dp)
            .pointerInteropFilter { event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        pressed = true
                        lastRaw = Offset(event.rawX, event.rawY)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val cur = Offset(event.rawX, event.rawY)
                        val dx = with(density) { (cur.x - lastRaw.x).toDp().value }
                        val dy = with(density) { (cur.y - lastRaw.y).toDp().value }
                        lastRaw = cur
                        if (dx != 0f || dy != 0f) latestResize(dx, dy)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        pressed = false
                        true
                    }
                    else -> true
                }
            }
            .semantics { contentDescription = "拖动调节预览大小" },
    ) {
        val handle = color.copy(alpha = if (pressed) 0.9f else 0.5f)
        val stroke = 1.5.dp.toPx()
        val arm = 10.dp.toPx()
        val inset = 6.dp.toPx()
        drawLine(
            handle,
            Offset(size.width - inset, size.height - inset - arm),
            Offset(size.width - inset, size.height - inset),
            stroke,
        )
        drawLine(
            handle,
            Offset(size.width - inset - arm, size.height - inset),
            Offset(size.width - inset, size.height - inset),
            stroke,
        )
    }
}


private fun siteMark(tab: TabInfo): String {
    val host = runCatching { Uri.parse(tab.url).host.orEmpty() }.getOrDefault("")
    return host.removePrefix("www.").take(1).uppercase().ifBlank { "·" }
}

private fun tabLabel(tab: TabInfo): String =
    tab.title.takeIf { it.isNotBlank() && !it.startsWith("about:") }
        ?: displayHost(tab.url).ifBlank { "新标签页" }

private fun displayHost(url: String): String {
    if (url.isBlank()) return ""
    if (url.startsWith("file://")) return url.substringAfterLast('/').ifBlank { "本地文件" }
    val host = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
    return host.ifBlank { url.take(48) }
}

private fun historyTime(at: Long): String {
    val cal = java.util.Calendar.getInstance()
    val now = System.currentTimeMillis()
    cal.timeInMillis = at
    return if (now - at < 24 * 60 * 60_000L &&
        cal.get(java.util.Calendar.DAY_OF_YEAR) == java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR)
    ) {
        String.format("%02d:%02d", cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE))
    } else {
        String.format("%02d-%02d", cal.get(java.util.Calendar.MONTH) + 1, cal.get(java.util.Calendar.DAY_OF_MONTH))
    }
}

@Composable
private fun HistoryPanel(
    dark: Boolean,
    entries: List<BrowserHistory.Entry>,
    onOpen: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(xmFrost(dark))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "历史记录",
                style = MaterialTheme.typography.titleSmall,
                color = xmText(dark),
            )
            Text(
                "${entries.size}",
                style = MaterialTheme.typography.labelMedium,
                color = xmMuted(dark),
                modifier = Modifier.padding(start = 6.dp),
            )
            Spacer(Modifier.weight(1f))
            BrowserTextAction("清空", xmDanger(dark), onClear, enabled = entries.isNotEmpty())
            BrowserTextAction("完成", xmTextSub(dark), onDismiss)
        }
        if (entries.isEmpty()) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    "还没有浏览记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = xmMuted(dark),
                )
            }
        } else {
            LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                lazyItems(entries, key = { it.id }) { entry ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(uiShape(10.dp))
                            .clickable { onOpen(entry.url) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                entry.title.ifBlank { displayHost(entry.url) },
                                style = MaterialTheme.typography.bodyMedium,
                                color = xmText(dark),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                displayHost(entry.url),
                                style = MaterialTheme.typography.labelSmall,
                                color = xmMuted(dark),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            historyTime(entry.at),
                            style = MaterialTheme.typography.labelSmall,
                            color = xmMuted(dark),
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(uiShape(8.dp))
                                .clickable { onRemove(entry.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "删除这条记录",
                                modifier = Modifier.size(14.dp),
                                tint = xmMuted(dark),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadHistoryPanel(
    dark: Boolean,
    entries: List<DownloadCenter.Entry>,
    onOpen: (DownloadCenter.Entry) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(xmFrost(dark))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "下载记录",
                style = MaterialTheme.typography.titleSmall,
                color = xmText(dark),
            )
            Text(
                "${entries.size}",
                style = MaterialTheme.typography.labelMedium,
                color = xmMuted(dark),
                modifier = Modifier.padding(start = 6.dp),
            )
            Spacer(Modifier.weight(1f))
            BrowserTextAction("清空", xmDanger(dark), onClear, enabled = entries.isNotEmpty())
            BrowserTextAction("完成", xmTextSub(dark), onDismiss)
        }
        if (entries.isEmpty()) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    "还没有下载记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = xmMuted(dark),
                )
            }
        } else {
            LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                lazyItems(entries, key = { it.path + it.at }) { entry ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(uiShape(10.dp))
                            .clickable { onOpen(entry) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                entry.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = xmText(dark),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                buildString {
                                    append(formatDownloadSize(entry.size))
                                    if (entry.url.isNotBlank() && !entry.url.startsWith("blob:") &&
                                        !entry.url.startsWith("data:")
                                    ) {
                                        append(" · ")
                                        append(displayHost(entry.url))
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = xmMuted(dark),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            historyTime(entry.at),
                            style = MaterialTheme.typography.labelSmall,
                            color = xmMuted(dark),
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatDownloadSize(bytes: Long): String {
    val kb = bytes / 1024.0
    return when {
        kb < 1024 -> String.format(java.util.Locale.US, "%.1fKB", kb)
        kb < 1024 * 1024 -> String.format(java.util.Locale.US, "%.1fMB", kb / 1024)
        else -> String.format(java.util.Locale.US, "%.2fGB", kb / 1024 / 1024)
    }
}

private fun friendlyNetworkError(error: String): String = when {
    error.contains("NAME_NOT_RESOLVED") || error.contains("NAME_RESOLUTION") ->
        "找不到这个网站,请检查地址是否拼写正确,或网络是否可用。"
    error.contains("INTERNET_DISCONNECTED") || error.contains("NETWORK_CHANGED") ->
        "网络已断开,请检查网络连接后重试。"
    error.contains("TIMED_OUT") || error.contains("TIMEOUT") ->
        "连接超时,网站暂时没有响应。"
    error.contains("CONNECTION_REFUSED") ->
        "网站拒绝了连接,服务可能没有启动。"
    error.contains("certificate", ignoreCase = true) || error.contains("SSL") ->
        "网站的安全证书有问题,无法安全打开。"
    error.contains("UNKNOWN_URL_SCHEME") || error.contains("UNSUPPORTED_SCHEME") ->
        "这个地址无法在浏览器中打开。"
    else -> "页面没能加载出来,可以稍后重试。"
}

private fun copyUrl(context: Context, url: String) {
    if (url.isBlank()) return
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("url", url))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, "链接已复制", Toast.LENGTH_SHORT).show()
    }
}

private fun shareUrl(context: Context, url: String) {
    if (url.isBlank()) return
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    runCatching { context.startActivity(Intent.createChooser(send, "分享链接")) }
}


private val FullscreenIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Fullscreen") {
        materialPath {
            moveTo(7f, 14f)
            horizontalLineTo(5f)
            verticalLineToRelative(5f)
            horizontalLineToRelative(5f)
            verticalLineToRelative(-2f)
            horizontalLineTo(7f)
            verticalLineToRelative(-3f)
            close()
            moveTo(5f, 10f)
            horizontalLineToRelative(2f)
            verticalLineTo(7f)
            horizontalLineToRelative(3f)
            verticalLineTo(5f)
            horizontalLineTo(5f)
            verticalLineToRelative(5f)
            close()
            moveTo(17f, 17f)
            horizontalLineToRelative(-3f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(5f)
            verticalLineToRelative(-5f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(3f)
            close()
            moveTo(14f, 5f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(3f)
            verticalLineToRelative(3f)
            horizontalLineToRelative(2f)
            verticalLineTo(5f)
            horizontalLineToRelative(-5f)
            close()
        }
    }
}

private val GlobeIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Public") {
        materialPath {
            moveTo(12f, 2f)
            curveToRelative(-5.52f, 0f, -10f, 4.48f, -10f, 10f)
            reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f)
            close()
            moveTo(11f, 19.93f)
            curveToRelative(-3.95f, -0.49f, -7f, -3.85f, -7f, -7.93f)
            curveToRelative(0f, -0.62f, 0.08f, -1.21f, 0.21f, -1.79f)
            lineTo(9f, 15f)
            verticalLineToRelative(1f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            verticalLineToRelative(1.93f)
            close()
            moveTo(17.9f, 17.39f)
            curveToRelative(-0.26f, -0.81f, -1f, -1.39f, -1.9f, -1.39f)
            horizontalLineToRelative(-1f)
            verticalLineToRelative(-3f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            horizontalLineTo(8f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(2f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            verticalLineTo(7f)
            horizontalLineToRelative(2f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineToRelative(-0.41f)
            curveToRelative(2.93f, 1.19f, 5f, 4.06f, 5f, 7.41f)
            curveToRelative(0f, 2.08f, -0.8f, 3.97f, -2.1f, 5.39f)
            close()
        }
    }
}

private val HistoryIcon: ImageVector by lazy {
    materialIcon(name = "Filled.History") {
        materialPath {
            moveTo(13f, 3f)
            curveToRelative(-4.97f, 0f, -9f, 4.03f, -9f, 9f)
            horizontalLineTo(1f)
            lineToRelative(3.89f, 3.89f)
            lineToRelative(0.07f, 0.14f)
            lineTo(9f, 12f)
            horizontalLineTo(6f)
            curveToRelative(0f, -3.87f, 3.13f, -7f, 7f, -7f)
            curveToRelative(3.87f, 0f, 7f, 3.13f, 7f, 7f)
            curveToRelative(0f, 3.87f, -3.13f, 7f, -7f, 7f)
            curveToRelative(-1.93f, 0f, -3.68f, -0.79f, -4.94f, -2.06f)
            lineToRelative(-1.42f, 1.42f)
            curveTo(8.27f, 19.99f, 10.51f, 21f, 13f, 21f)
            curveToRelative(4.97f, 0f, 9f, -4.03f, 9f, -9f)
            curveToRelative(0f, -4.97f, -4.03f, -9f, -9f, -9f)
            close()
            moveTo(12f, 8f)
            verticalLineToRelative(5f)
            lineToRelative(4.28f, 2.54f)
            lineToRelative(0.72f, -1.21f)
            lineToRelative(-3.5f, -2.08f)
            verticalLineTo(8f)
            horizontalLineTo(12f)
            close()
        }
    }
}

private val DownloadIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Download") {
        materialPath {
            moveTo(19f, 9f)
            horizontalLineToRelative(-4f)
            verticalLineTo(3f)
            horizontalLineTo(9f)
            verticalLineToRelative(6f)
            horizontalLineTo(5f)
            lineToRelative(7f, 7f)
            lineToRelative(7f, -7f)
            close()
            moveTo(5f, 18f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(14f)
            verticalLineToRelative(-2f)
            horizontalLineTo(5f)
            close()
        }
    }
}

private val PhoneIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Smartphone") {
        materialPath {
            moveTo(16f, 1f)
            horizontalLineTo(8f)
            curveTo(6.34f, 1f, 5f, 2.34f, 5f, 4f)
            verticalLineToRelative(16f)
            curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f)
            horizontalLineToRelative(8f)
            curveToRelative(1.66f, 0f, 3f, -1.34f, 3f, -3f)
            verticalLineTo(4f)
            curveToRelative(0f, -1.66f, -1.34f, -3f, -3f, -3f)
            close()
            moveTo(14f, 21f)
            horizontalLineToRelative(-4f)
            verticalLineToRelative(-1f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(1f)
            close()
            moveTo(17f, 18f)
            horizontalLineTo(7f)
            verticalLineTo(4f)
            horizontalLineToRelative(10f)
            verticalLineToRelative(14f)
            close()
        }
    }
}

private val DesktopIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Computer") {
        materialPath {
            moveTo(20f, 18f)
            curveToRelative(1.1f, 0f, 1.99f, -0.9f, 1.99f, -2f)
            lineTo(22f, 6f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            horizontalLineTo(4f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(10f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineTo(0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(24f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-4f)
            close()
            moveTo(4f, 6f)
            horizontalLineToRelative(16f)
            verticalLineToRelative(10f)
            horizontalLineTo(4f)
            close()
        }
    }
}

private val CopyIcon: ImageVector by lazy {
    materialIcon(name = "Filled.ContentCopy") {
        materialPath {
            moveTo(16f, 1f)
            horizontalLineTo(4f)
            curveTo(2.9f, 1f, 2f, 1.9f, 2f, 3f)
            verticalLineTo(17f)
            horizontalLineTo(4f)
            verticalLineTo(3f)
            horizontalLineTo(16f)
            close()
            moveTo(19f, 5f)
            horizontalLineTo(8f)
            curveTo(6.9f, 5f, 6f, 5.9f, 6f, 6f)
            verticalLineTo(21f)
            curveTo(6f, 22.1f, 6.9f, 23f, 8f, 23f)
            horizontalLineTo(19f)
            curveTo(20.1f, 23f, 21f, 22.1f, 21f, 21f)
            verticalLineTo(7f)
            curveTo(21f, 5.9f, 20.1f, 5f, 19f, 5f)
            close()
            moveTo(19f, 21f)
            horizontalLineTo(8f)
            verticalLineTo(7f)
            horizontalLineTo(19f)
            close()
        }
    }
}

private val ShareIcon: ImageVector by lazy {
    materialIcon(name = "Filled.Share") {
        materialPath {
            moveTo(18f, 16.08f)
            curveToRelative(-0.76f, 0f, -1.44f, 0.3f, -1.96f, 0.77f)
            lineTo(8.91f, 12.7f)
            curveToRelative(0.05f, -0.23f, 0.09f, -0.46f, 0.09f, -0.7f)
            curveToRelative(0f, -0.24f, -0.04f, -0.47f, -0.09f, -0.7f)
            lineToRelative(7.05f, -4.11f)
            curveToRelative(0.54f, 0.5f, 1.25f, 0.81f, 2.04f, 0.81f)
            curveToRelative(1.66f, 0f, 3f, -1.34f, 3f, -3f)
            curveToRelative(0f, -1.66f, -1.34f, -3f, -3f, -3f)
            curveToRelative(-1.66f, 0f, -3f, 1.34f, -3f, 3f)
            curveToRelative(0f, 0.24f, 0.04f, 0.47f, 0.09f, 0.7f)
            lineTo(8.04f, 9.81f)
            curveTo(7.5f, 9.31f, 6.79f, 9f, 6f, 9f)
            curveToRelative(-1.66f, 0f, -3f, 1.34f, -3f, 3f)
            curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f)
            curveToRelative(0.79f, 0f, 1.5f, -0.31f, 2.04f, -0.81f)
            lineToRelative(7.12f, 4.16f)
            curveToRelative(-0.05f, 0.21f, -0.08f, 0.43f, -0.08f, 0.65f)
            curveToRelative(0f, 1.61f, 1.31f, 2.92f, 2.92f, 2.92f)
            curveToRelative(1.61f, 0f, 2.92f, -1.31f, 2.92f, -2.92f)
            curveToRelative(0f, -1.61f, -1.31f, -2.92f, -2.92f, -2.92f)
            close()
        }
    }
}

private val OpenInBrowserIcon: ImageVector by lazy {
    materialIcon(name = "Filled.OpenInBrowser") {
        materialPath {
            moveTo(19f, 4f)
            horizontalLineTo(5f)
            curveToRelative(-1.11f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(12f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 2f, 2f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(-2f)
            horizontalLineTo(5f)
            verticalLineTo(8f)
            horizontalLineToRelative(14f)
            verticalLineToRelative(10f)
            horizontalLineToRelative(-4f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(4f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(6f)
            curveToRelative(0f, -1.1f, -0.89f, -2f, -2f, -2f)
            close()
            moveTo(12f, 10f)
            lineToRelative(-4f, 4f)
            horizontalLineToRelative(3f)
            verticalLineToRelative(6f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-6f)
            horizontalLineToRelative(3f)
            lineToRelative(-4f, -4f)
            close()
        }
    }
}



@Composable
private fun DownloadProgressOverlay(
    items: List<BrowserDownloadProgress>,
    dark: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.padding(12.dp),
        horizontalAlignment = Alignment.End,
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(150)) + slideInVertically(initialOffsetY = { it / 4 }),
            exit = fadeOut(tween(130)),
        ) {
            DownloadProgressCard(items = items, dark = dark)
        }
        Spacer(Modifier.height(10.dp))
        DownloadProgressBall(
            items = items,
            dark = dark,
            expanded = expanded,
            onClick = onToggleExpanded,
        )
    }
}

@Composable
private fun DownloadProgressBall(
    items: List<BrowserDownloadProgress>,
    dark: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val totalBytes = items.sumOf { it.total }
    val doneBytes = items.sumOf { it.downloaded }
    val anyFailed = items.any { it.failed }
    val allDone = items.all { it.finished }
    val indeterminate = totalBytes <= 0
    val fraction = if (totalBytes > 0) (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    val spin by rememberInfiniteTransition(label = "dlBallSpin").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "dlBallSpinAngle",
    )
    val ringColor = if (anyFailed) MaterialTheme.colorScheme.error else xmPrimary(dark)
    val trackColor = xmBorder(dark)
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(xmSurface(dark).copy(alpha = 0.96f))
            .border(uiBorderWidth(), xmBorder(dark), CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
            ) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(52.dp)) {
            val stroke = 4.dp.toPx()
            val diameter = size.minDimension - stroke
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)
            if (indeterminate) {
                drawArc(
                    color = ringColor.copy(alpha = 0.25f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = ringColor,
                    startAngle = spin,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            } else {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
                if (fraction > 0f) {
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * fraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
        }
        val centerTint = if (anyFailed) MaterialTheme.colorScheme.error else xmPrimary(dark)
        when {
            anyFailed -> Icon(
                Icons.Filled.Warning,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = centerTint,
            )
            allDone -> Icon(
                Icons.Filled.Check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = centerTint,
            )
            indeterminate -> Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = centerTint,
            )
            else -> Text(
                "${(fraction * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = xmText(dark),
            )
        }
        if (expanded) {
            Box(
                Modifier
                    .size(52.dp)
                    .border(2.dp, ringColor.copy(alpha = 0.55f), CircleShape),
            )
        }
    }
}

@Composable
private fun DownloadProgressCard(items: List<BrowserDownloadProgress>, dark: Boolean) {
    Column(
        Modifier
            .width(240.dp)
            .clip(uiShape(12.dp))
            .background(xmSurface(dark).copy(alpha = 0.97f))
            .border(uiBorderWidth(), xmBorder(dark), uiShape(12.dp))
            .padding(vertical = 4.dp),
    ) {
        Text(
            "下载",
            style = MaterialTheme.typography.labelSmall,
            color = xmMuted(dark),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
        items.take(4).forEach { item ->
            Column(Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = xmText(dark),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            item.failed -> "失败"
                            !item.finished && item.total <= 0 -> "下载中…"
                            item.finished -> formatDlBytes(item.downloaded)
                            else -> "${formatDlBytes(item.downloaded)} / ${formatDlBytes(item.total)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.failed) {
                            MaterialTheme.colorScheme.error
                        } else {
                            xmMuted(dark)
                        },
                    )
                }
                Spacer(Modifier.height(4.dp))
                if (!item.failed && item.finished && item.total > 0) {
                    DlBar(dark, 1f, xmPrimary(dark))
                } else if (!item.failed && !item.finished && item.total > 0) {
                    DlBar(dark, (item.downloaded.toFloat() / item.total).coerceIn(0f, 1f), xmPrimary(dark))
                }
            }
        }
        if (items.size > 4) {
            Text(
                "等 ${items.size} 个任务",
                style = MaterialTheme.typography.labelSmall,
                color = xmMuted(dark),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun DlBar(dark: Boolean, fraction: Float, fill: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(xmBorder(dark)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(fill),
        )
    }
}

private fun formatDlBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(Locale.US, "%.2fGB", bytes / 1024.0 / 1024 / 1024)
    bytes >= 1L shl 20 -> String.format(Locale.US, "%.1fMB", bytes / 1024.0 / 1024)
    bytes >= 1L shl 10 -> String.format(Locale.US, "%.0fKB", bytes / 1024.0)
    else -> "${bytes}B"
}
