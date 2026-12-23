package com.joking.jstudio_app.overlay

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.MotionEvent
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joking.jstudio_app.R
import com.joking.jstudio_app.data.SessionEntity
import com.joking.jstudio_app.ui.AskSegmentCard
import com.joking.jstudio_app.ui.AskUserPanel
import com.joking.jstudio_app.ui.AutoMarkdownContent
import com.joking.jstudio_app.ui.ChatItem
import com.joking.jstudio_app.ui.ChatViewModel
import com.joking.jstudio_app.ui.ERROR_CONTENT_PREFIX
import com.joking.jstudio_app.ui.MicIcon
import com.joking.jstudio_app.ui.rememberFileRefResolver
import com.joking.jstudio_app.ui.ReplySegment
import com.joking.jstudio_app.ui.VoiceInputPanel
import com.joking.jstudio_app.ui.ThinkingBlock
import com.joking.jstudio_app.ui.ToolGroupCard
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.BubbleColorsState
import com.joking.jstudio_app.ui.theme.BubbleStyle
import com.joking.jstudio_app.ui.theme.LocalBubbleStyle
import com.joking.jstudio_app.ui.theme.LocalUiStyle
import com.joking.jstudio_app.ui.theme.UiStyle
import com.joking.jstudio_app.ui.theme.neumorphicInset
import com.joking.jstudio_app.ui.theme.neumorphicRaised
import com.joking.jstudio_app.ui.theme.rememberNeuShadowStyle
import com.joking.jstudio_app.speech.SpeechRecognizerCache
import com.joking.jstudio_app.ui.theme.transparent
import com.joking.jstudio_app.ui.uiBorderWidth
import com.joking.jstudio_app.ui.uiShape
import com.joking.jstudio_app.util.ToolPermissionBridge
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.vector.rememberVectorPainter

private const val SCROLL_TO_BOTTOM_OFFSET = Int.MAX_VALUE / 2

@Composable
internal fun FloatingChatPanel(
    viewModel: ChatViewModel,
    darkTheme: Boolean,
    showThinking: Boolean,
    onClose: () -> Unit,
    onOpenApp: () -> Unit,
    onWindowMove: (dxPx: Float, dyPx: Float) -> Unit,
    onWindowMoveEnd: () -> Unit,
    onWindowResize: (corner: ResizeCorner, dxPx: Float, dyPx: Float) -> Unit,
    onWindowResizeEnd: () -> Unit,
    onToggleMaximize: () -> Unit,
) {
    val context = LocalContext.current
    val style = LocalUiStyle.current
    val dark = darkTheme
    val pageBg = AppColors.pageBg(dark, style)
    val cardBg = AppColors.frost(dark, style).compositeOver(pageBg)
    val assistantBg = AppColors.assistantBubble(dark, style).compositeOver(cardBg)
    val userBubbleSrc = AppColors.userBubble(dark, style)
    val userBg = userBubbleSrc.compositeOver(cardBg)
    val errorBg = AppColors.errorBubble(dark, style).compositeOver(cardBg)
    val inputBg = (AppColors.inputBarOverride() ?: AppColors.surfaceSunken(dark, style))
        .compositeOver(cardBg)

    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val loaded by viewModel.currentSessionLoaded.collectAsStateWithLifecycle()
    val sessionId by viewModel.currentSessionId.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val streamingSessions by viewModel.streamingSessions.collectAsStateWithLifecycle()
    val unreadSessions by viewModel.unreadSessions.collectAsStateWithLifecycle()
    val isStreamingCurrent by viewModel.isStreamingCurrent.collectAsStateWithLifecycle()
    val askRequests by viewModel.askRequests.collectAsStateWithLifecycle()

    val listState = rememberLazyListState()
    var showPicker by remember { mutableStateOf(false) }
    var autoFollow by remember { mutableStateOf(true) }
    var lastFollowIndex by remember { mutableIntStateOf(0) }
    var lastFollowOffset by remember { mutableIntStateOf(0) }

    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            val atBottom = info.totalItemsCount > 0 && last != null &&
                last.index >= info.totalItemsCount - 1 &&
                last.offset + last.size <= info.viewportEndOffset + 8
            Triple(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, atBottom)
        }.collect { (index, offset, atBottom) ->
            if (atBottom) {
                autoFollow = true
            } else if (index < lastFollowIndex ||
                (index == lastFollowIndex && offset < lastFollowOffset)
            ) {
                autoFollow = false
            }
            lastFollowIndex = index
            lastFollowOffset = offset
        }
    }

    LaunchedEffect(sessionId) {
        autoFollow = true
        lastFollowIndex = 0
        lastFollowOffset = 0
        listState.requestScrollToItem(0, 0)
    }

    val lastItem = messages.lastOrNull()
    val followKey = messages.size to (lastItem?.let { displayText(it).length } ?: 0)
    val segmentsSignature = lastItem?.segments?.joinToString("|") { seg ->
        when (seg) {
            is ReplySegment.Thinking -> "t${seg.content.length}"
            is ReplySegment.Text -> "x${seg.content.length}"
            is ReplySegment.ToolGroup -> "g${seg.calls.size}:${seg.calls.joinToString(",") { it.id }}"
            is ReplySegment.Media -> "m${seg.paths.size}:${seg.paths.hashCode()}"
            is ReplySegment.Ask -> "a${seg.questions.size}:${seg.answer.orEmpty().length}"
            is ReplySegment.SubAgent -> "s${seg.agent.id}:${seg.agent.output.length}:${seg.agent.thinking.length}:" +
                seg.agent.rounds.sumOf { it.text.length + it.thinking.length + it.tools.size }
        }
    }.orEmpty()
    val toolResultsSignature = lastItem?.toolResults
        ?.joinToString("|") { "${it.toolCallId}:${it.ok}" }
        .orEmpty()
    val legacySignature = "${lastItem?.thinking?.length ?: 0}:${lastItem?.toolCalls?.size ?: 0}"
    LaunchedEffect(
        followKey,
        segmentsSignature,
        toolResultsSignature,
        legacySignature,
        sessionId,
        showPicker,
    ) {
        if (!showPicker && autoFollow && messages.isNotEmpty()) {
            listState.requestScrollToItem(messages.lastIndex, SCROLL_TO_BOTTOM_OFFSET)
        }
    }

    val cardShape = RoundedCornerShape(if (style == UiStyle.NEUMORPHIC) 20.dp else 12.dp)
    Box(Modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(cardShape)
                .background(cardBg)
                .then(
                    if (style == UiStyle.NEUMORPHIC) {
                        Modifier
                    } else {
                        Modifier.border(BorderStroke(uiBorderWidth(), AppColors.hairline(dark, style)), cardShape)
                    },
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
                    val title = if (showPicker) {
                        stringResource(R.string.floating_chat_sessions)
                    } else {
                        sessions.firstOrNull { it.id == sessionId }?.title
                            ?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.floating_chat_title)
                    }
                    Header(
                        title = title,
                        showPicker = showPicker,
                        dark = dark,
                        onBack = { showPicker = false },
                        onTogglePicker = { showPicker = !showPicker },
                        onOpenApp = {
                            FloatingBallController.onAppForeground(context.applicationContext)
                            onOpenApp()
                        },
                        onClose = onClose,
                        onMove = onWindowMove,
                        onMoveEnd = onWindowMoveEnd,
                        onToggleMaximize = onToggleMaximize,
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(uiBorderWidth())
                            .background(AppColors.hairline(dark, style)),
                    )

                    Box(Modifier.weight(1f)) {
                        if (showPicker) {
                            SessionPicker(
                                sessions = sessions,
                                currentSessionId = sessionId,
                                streamingSessions = streamingSessions,
                                unreadSessions = unreadSessions,
                                dark = dark,
                                style = style,
                                onNewSession = {
                                    viewModel.openOrCreateEmptySession()
                                    showPicker = false
                                },
                                onSelect = { id ->
                                    viewModel.selectSession(id)
                                    showPicker = false
                                },
                            )
                        } else {
                            MessagesArea(
                                messages = messages,
                                loaded = loaded,
                                listState = listState,
                                dark = dark,
                                style = style,
                                showThinking = showThinking,
                                workspacePath = sessions.firstOrNull { it.id == sessionId }?.workspacePath,
                                assistantBg = assistantBg,
                                userBg = userBg,
                                errorBg = errorBg,
                            )
                        }
                    }

                    if (!showPicker) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            AskUserPanel(
                                request = sessionId?.let { askRequests[it] },
                                onAnswer = { answer ->
                                    sessionId?.let { viewModel.answerAsk(it, answer) }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Composer(
                            viewModel = viewModel,
                            sessionId = sessionId,
                            streaming = isStreamingCurrent,
                            dark = dark,
                            style = style,
                            inputBg = inputBg,
                            cardBg = cardBg,
                        )
                    }
                }

                ResizeHandle(
                    corner = ResizeCorner.BR,
                    dark = dark,
                    modifier = Modifier.align(Alignment.BottomEnd),
                    onDrag = { dx, dy -> onWindowResize(ResizeCorner.BR, dx, dy) },
                    onDragEnd = onWindowResizeEnd,
                )
    }
}
internal enum class ResizeCorner { TL, TR, BL, BR }

internal fun clampFloatingFrame(
    frame: FloatingWindowPrefs.Frame,
    minW: Float,
    minH: Float,
    maxWidth: Float,
    maxHeight: Float,
    edge: Float,
): FloatingWindowPrefs.Frame {
    val limitW = (maxWidth - edge * 2f).coerceAtLeast(0f)
    val limitH = (maxHeight - edge * 2f).coerceAtLeast(0f)
    val w = frame.widthDp.coerceIn(minW, limitW)
    val h = frame.heightDp.coerceIn(minH, limitH)
    val x = frame.xDp.coerceIn(edge, (maxWidth - w - edge).coerceAtLeast(edge))
    val y = frame.yDp.coerceIn(edge, (maxHeight - h - edge).coerceAtLeast(edge))
    return FloatingWindowPrefs.Frame(widthDp = w, heightDp = h, xDp = x, yDp = y)
}

internal fun resizeFloatingFrame(
    frame: FloatingWindowPrefs.Frame,
    corner: ResizeCorner,
    dxDp: Float,
    dyDp: Float,
    minW: Float,
    minH: Float,
    maxWidth: Float,
    maxHeight: Float,
    edge: Float,
): FloatingWindowPrefs.Frame {
    val oldX = frame.xDp
    val oldY = frame.yDp
    val oldRight = oldX + frame.widthDp
    val oldBottom = oldY + frame.heightDp

    val proposedW = when (corner) {
        ResizeCorner.TL, ResizeCorner.BL -> frame.widthDp - dxDp
        ResizeCorner.TR, ResizeCorner.BR -> frame.widthDp + dxDp
    }
    val proposedH = when (corner) {
        ResizeCorner.TL, ResizeCorner.TR -> frame.heightDp - dyDp
        ResizeCorner.BL, ResizeCorner.BR -> frame.heightDp + dyDp
    }

    val limitW = (maxWidth - edge * 2f).coerceAtLeast(0f)
    val limitH = (maxHeight - edge * 2f).coerceAtLeast(0f)
    val w = proposedW.coerceIn(minW, limitW)
    val h = proposedH.coerceIn(minH, limitH)

    val x = when (corner) {
        ResizeCorner.TL, ResizeCorner.BL -> oldRight - w
        ResizeCorner.TR, ResizeCorner.BR -> oldX
    }
    val y = when (corner) {
        ResizeCorner.TL, ResizeCorner.TR -> oldBottom - h
        ResizeCorner.BL, ResizeCorner.BR -> oldY
    }

    return FloatingWindowPrefs.Frame(
        widthDp = w,
        heightDp = h,
        xDp = x.coerceIn(edge, (maxWidth - w - edge).coerceAtLeast(edge)),
        yDp = y.coerceIn(edge, (maxHeight - h - edge).coerceAtLeast(edge)),
    )
}

internal fun moveFloatingFrame(
    frame: FloatingWindowPrefs.Frame,
    dxDp: Float,
    dyDp: Float,
    maxWidth: Float,
    maxHeight: Float,
    edge: Float,
): FloatingWindowPrefs.Frame {
    val limitX = (maxWidth - frame.widthDp - edge).coerceAtLeast(edge)
    val limitY = (maxHeight - frame.heightDp - edge).coerceAtLeast(edge)
    return frame.copy(
        xDp = (frame.xDp + dxDp).coerceIn(edge, limitX),
        yDp = (frame.yDp + dyDp).coerceIn(edge, limitY),
    )
}

@Composable
private fun ResizeHandle(
    corner: ResizeCorner,
    dark: Boolean,
    onDrag: (dxPx: Float, dyPx: Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = LocalUiStyle.current
    val description = stringResource(R.string.floating_chat_resize_handle)
    var pressed by remember { mutableStateOf(false) }
    var lastRaw by remember { mutableStateOf(Offset.Zero) }
    val latestDrag by rememberUpdatedState(onDrag)
    val latestDragEnd by rememberUpdatedState(onDragEnd)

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
                        val current = Offset(event.rawX, event.rawY)
                        val dx = current.x - lastRaw.x
                        val dy = current.y - lastRaw.y
                        lastRaw = current
                        if (dx != 0f || dy != 0f) latestDrag(dx, dy)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (pressed) latestDragEnd()
                        pressed = false
                        true
                    }
                    else -> true
                }
            }
            .semantics { contentDescription = description },
    ) {
        val color = AppColors.textSub(dark, style).copy(alpha = if (pressed) 0.85f else 0.45f)
        val stroke = 1.5.dp.toPx()
        val arm = 10.dp.toPx()
        val inset = 6.dp.toPx()
        val left = inset
        val top = inset
        val right = size.width - inset
        val bottom = size.height - inset
        when (corner) {
            ResizeCorner.TL -> {
                drawLine(color, Offset(left, top + arm), Offset(left, top), stroke)
                drawLine(color, Offset(left, top), Offset(left + arm, top), stroke)
            }
            ResizeCorner.TR -> {
                drawLine(color, Offset(right, top + arm), Offset(right, top), stroke)
                drawLine(color, Offset(right, top), Offset(right - arm, top), stroke)
            }
            ResizeCorner.BL -> {
                drawLine(color, Offset(left, bottom - arm), Offset(left, bottom), stroke)
                drawLine(color, Offset(left, bottom), Offset(left + arm, bottom), stroke)
            }
            ResizeCorner.BR -> {
                drawLine(color, Offset(right, bottom - arm), Offset(right, bottom), stroke)
                drawLine(color, Offset(right, bottom), Offset(right - arm, bottom), stroke)
            }
        }
    }
}

@Composable
private fun MoveGrip(color: Color) {
    Canvas(Modifier.size(10.dp, 16.dp)) {
        val radius = 1.3.dp.toPx()
        val ys = floatArrayOf(size.height * 0.25f, size.height * 0.5f, size.height * 0.75f)
        for (x in floatArrayOf(size.width * 0.3f, size.width * 0.7f)) {
            for (y in ys) drawCircle(color, radius, Offset(x, y))
        }
    }
}

private const val DOUBLE_TAP_WINDOW_MS = 300L

@Composable
private fun Header(
    title: String,
    showPicker: Boolean,
    dark: Boolean,
    onBack: () -> Unit,
    onTogglePicker: () -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
    onMove: (dxPx: Float, dyPx: Float) -> Unit,
    onMoveEnd: () -> Unit,
    onToggleMaximize: () -> Unit,
) {
    val style = LocalUiStyle.current
    val moveDescription = stringResource(R.string.floating_chat_move_handle)
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val latestMove by rememberUpdatedState(onMove)
    val latestMoveEnd by rememberUpdatedState(onMoveEnd)
    val latestToggleMaximize by rememberUpdatedState(onToggleMaximize)
    var moving by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var downRaw by remember { mutableStateOf(Offset.Zero) }
    var lastRaw by remember { mutableStateOf(Offset.Zero) }
    var lastTapUpMs by remember { mutableStateOf(0L) }
    var lastTapX by remember { mutableStateOf(0f) }
    var lastTapY by remember { mutableStateOf(0f) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .height(36.dp)
                .pointerInteropFilter { event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            downRaw = Offset(event.rawX, event.rawY)
                            lastRaw = downRaw
                            dragging = false
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val current = Offset(event.rawX, event.rawY)
                            if (!dragging) {
                                if ((current - downRaw).getDistance() <= touchSlop) {
                                    return@pointerInteropFilter true
                                }
                                dragging = true
                                moving = true
                                lastRaw = downRaw
                            }
                            val dx = current.x - lastRaw.x
                            val dy = current.y - lastRaw.y
                            lastRaw = current
                            if (dx != 0f || dy != 0f) latestMove(dx, dy)
                            true
                        }
                        MotionEvent.ACTION_UP -> {
                            val wasDragging = dragging
                            if (dragging) latestMoveEnd()
                            dragging = false
                            moving = false
                            if (!wasDragging) {
                                val now = SystemClock.uptimeMillis()
                                val dist = hypot(event.rawX - lastTapX, event.rawY - lastTapY)
                                if (now - lastTapUpMs <= DOUBLE_TAP_WINDOW_MS &&
                                    dist <= touchSlop * 2f
                                ) {
                                    lastTapUpMs = 0L
                                    latestToggleMaximize()
                                } else {
                                    lastTapUpMs = now
                                    lastTapX = event.rawX
                                    lastTapY = event.rawY
                                }
                            }
                            true
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            if (dragging) latestMoveEnd()
                            dragging = false
                            moving = false
                            true
                        }
                        else -> true
                    }
                }
                .semantics { contentDescription = moveDescription },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniBallAvatar()
            Spacer(Modifier.width(8.dp))
            MoveGrip(
                color = AppColors.textSub(dark, style).copy(alpha = if (moving) 0.9f else 0.45f),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                color = AppColors.text(dark, style),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showPicker) {
            IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Filled.ArrowBack,
                    stringResource(R.string.floating_chat_sessions),
                    Modifier.size(18.dp),
                    tint = AppColors.textSub(dark, style),
                )
            }
        } else {
            IconButton(onClick = onTogglePicker, modifier = Modifier.size(34.dp)) {
                Icon(
                    rememberVectorPainter(Icons.Filled.List),
                    stringResource(R.string.floating_chat_sessions),
                    Modifier.size(18.dp),
                    tint = AppColors.textSub(dark, style),
                )
            }
        }
        IconButton(onClick = onOpenApp, modifier = Modifier.size(34.dp)) {
            Icon(
                rememberVectorPainter(Icons.Filled.Home),
                stringResource(R.string.floating_chat_open_app),
                Modifier.size(18.dp),
                tint = AppColors.textSub(dark, style),
            )
        }
        IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
            Icon(
                rememberVectorPainter(Icons.Filled.Close),
                stringResource(R.string.floating_chat_close),
                Modifier.size(18.dp),
                tint = AppColors.textSub(dark, style),
            )
        }
    }
}

@Composable
private fun MiniBallAvatar(size: Dp = 24.dp) {
    val transition = rememberInfiniteTransition(label = "miniBall")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "gazeY",
    )
    Canvas(Modifier.size(size)) {
        val d = this.size.minDimension
        val r = d / 2f
        drawCircle(
            color = Color(BallStyle.BODY_COLOR),
            radius = r,
            center = Offset(r, r),
        )
        val eyeRadius = d * BallStyle.EYE_DIAMETER_RATIO / 2f
        val halfGap = d * BallStyle.EYE_CENTER_GAP_RATIO / 2f
        val eyeY = d * BallStyle.EYE_CENTER_Y_RATIO + sin(phase * 2f * PI.toFloat()) * d * 0.02f
        val eyeColor = Color(BallStyle.EYE_COLOR)
        drawCircle(eyeColor, eyeRadius, Offset(r - halfGap, eyeY))
        drawCircle(eyeColor, eyeRadius, Offset(r + halfGap, eyeY))
    }
}

@Composable
private fun MessagesArea(
    messages: List<ChatItem>,
    loaded: Boolean,
    listState: LazyListState,
    dark: Boolean,
    style: UiStyle,
    showThinking: Boolean,
    workspacePath: String? = null,
    assistantBg: Color,
    userBg: Color,
    errorBg: Color,
) {
    when {
        messages.isEmpty() && !loaded -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = AppColors.primary(dark, style),
                )
            }
        }

        messages.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(R.string.floating_chat_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = AppColors.text(dark, style),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.floating_chat_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.textSub(dark, style),
                    )
                }
            }
        }

        else -> {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(messages, key = { it.id }) { item ->
                    FloatingMessage(item, dark, style, showThinking, assistantBg, userBg, errorBg, workspacePath)
                }
            }
        }
    }
}

@Composable
private fun FloatingMessage(
    item: ChatItem,
    dark: Boolean,
    style: UiStyle,
    showThinking: Boolean,
    assistantBg: Color,
    userBg: Color,
    errorBg: Color,
    workspacePath: String? = null,
) {
    val text = displayText(item)
    val isUser = item.role == "user"
    val fileRefRevision = item.toolResults.size * 31 + item.toolCalls.size + item.segments.size
    val fileRefs = rememberFileRefResolver(workspacePath, fileRefRevision)
    val hasTimeline = !isUser && item.segments.isNotEmpty()
    val hasLegacyThinking = !isUser && !item.thinking.isNullOrBlank()
    val hasLegacyTools = !isUser && item.toolCalls.isNotEmpty()
    if (text.isBlank() && !item.isStreaming && !hasTimeline && !hasLegacyThinking && !hasLegacyTools) return
    val isError = !isUser && !item.isStreaming && text.startsWith(ERROR_CONTENT_PREFIX)
    val neu = style == UiStyle.NEUMORPHIC
    val neuShadowStyle = rememberNeuShadowStyle(dark)
    val bubbleStyle = LocalBubbleStyle.current
    val bubbleTransparent = bubbleStyle.transparent
    val bubbleShape = when (bubbleStyle) {
        BubbleStyle.OFF -> RectangleShape
        else -> uiShape(14.dp)
    }
    fun bubbleWidth(max: Dp) = if (neu && !bubbleTransparent) {
        Modifier.widthIn(max = max).neumorphicRaised(bubbleShape, neuShadowStyle, intensity = 0.4f)
    } else {
        Modifier.widthIn(max = max)
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        when {
            isUser -> {
                val fg = if (bubbleTransparent) {
                    AppColors.text(dark, style)
                } else {
                    readableBubbleForeground(userBg, dark)
                }
                Surface(
                    shape = bubbleShape,
                    color = if (bubbleTransparent) Color.Transparent else userBg,
                    contentColor = fg,
                    border = when {
                        bubbleStyle == BubbleStyle.OFF -> null
                        bubbleStyle == BubbleStyle.OUTLINE -> BorderStroke(
                            maxOf(uiBorderWidth(), 1.dp),
                            AppColors.primary(dark, style).copy(alpha = 0.55f),
                        )
                        else -> null
                    },
                    modifier = bubbleWidth(300.dp),
                ) {
                    Text(
                        text,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = fg,
                    )
                }
            }

            isError -> {
                val fg = if (bubbleTransparent) {
                    AppColors.danger(dark, style)
                } else if (BubbleColorsState.error != null) {
                    readableBubbleForeground(errorBg, dark)
                } else {
                    AppColors.danger(dark, style)
                }
                Surface(
                    shape = bubbleShape,
                    color = if (bubbleTransparent) Color.Transparent else errorBg,
                    contentColor = fg,
                    border = when {
                        bubbleStyle == BubbleStyle.OFF -> null
                        bubbleStyle == BubbleStyle.OUTLINE -> BorderStroke(
                            maxOf(uiBorderWidth(), 1.dp),
                            AppColors.danger(dark, style).copy(alpha = 0.35f),
                        )
                        else -> BorderStroke(
                            uiBorderWidth(),
                            AppColors.danger(dark, style).copy(alpha = 0.35f),
                        )
                    },
                    modifier = bubbleWidth(320.dp),
                ) {
                    Text(
                        text,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = fg,
                    )
                }
            }

            else -> {
                val fg = if (bubbleTransparent) {
                    AppColors.text(dark, style)
                } else if (BubbleColorsState.assistant != null) {
                    readableBubbleForeground(assistantBg, dark)
                } else {
                    AppColors.text(dark, style)
                }
                Surface(
                    shape = bubbleShape,
                    color = if (bubbleTransparent) Color.Transparent else assistantBg,
                    contentColor = fg,
                    border = when {
                        bubbleStyle == BubbleStyle.OFF -> null
                        bubbleStyle == BubbleStyle.OUTLINE -> BorderStroke(
                            maxOf(uiBorderWidth(), 1.dp),
                            AppColors.hairline(dark, style),
                        )
                        style == UiStyle.NEUMORPHIC -> null
                        else -> BorderStroke(uiBorderWidth(), AppColors.hairline(dark, style))
                    },
                    modifier = bubbleWidth(320.dp),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        if (hasTimeline) {
                            val lastIndex = item.segments.lastIndex
                            val hasText = item.segments.any { it is ReplySegment.Text }
                            item.segments.forEachIndexed { idx, seg ->
                                when (seg) {
                                    is ReplySegment.Thinking -> if (showThinking && seg.content.isNotBlank()) {
                                        val active = item.isStreaming && idx == lastIndex
                                        ThinkingBlock(
                                            text = seg.content,
                                            defaultExpanded = active,
                                            streaming = active,
                                            insideBubble = true,
                                        )
                                    }
                                    is ReplySegment.Text -> if (seg.content.isNotBlank()) {
                                        AutoMarkdownContent(
                                            text = seg.content,
                                            streaming = item.isStreaming && idx == lastIndex,
                                            fileRefs = fileRefs,
                                        )
                                    } else if (item.isStreaming && idx == lastIndex) {
                                        ThinkingDots(fg)
                                    }
                                    is ReplySegment.ToolGroup -> ToolGroupCard(
                                        seg.calls,
                                        item.toolResults,
                                        item.toolLiveOutputs,
                                        insideBubble = true,
                                    )
                                    is ReplySegment.Media -> Unit
                                    is ReplySegment.Ask -> AskSegmentCard(seg)
                                    is ReplySegment.SubAgent -> {
                                        val agent = seg.agent
                                        if (agent.output.isNotBlank()) {
                                            AutoMarkdownContent(text = agent.output, streaming = false, fileRefs = fileRefs)
                                        } else {
                                            Text(
                                                stringResource(R.string.chat_subagent_default_name),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = fg.copy(alpha = 0.75f),
                                            )
                                        }
                                    }
                                }
                                if (idx != lastIndex) Spacer(Modifier.height(6.dp))
                            }
                            if (item.isStreaming && !hasText) {
                                Spacer(Modifier.height(6.dp))
                                ThinkingDots(fg)
                            }
                        } else {
                            if (showThinking && hasLegacyThinking) {
                                ThinkingBlock(
                                    text = item.thinking.orEmpty(),
                                    defaultExpanded = item.isStreaming,
                                    streaming = item.isStreaming,
                                    insideBubble = true,
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                            if (hasLegacyTools) {
                                ToolGroupCard(
                                    item.toolCalls,
                                    item.toolResults,
                                    item.toolLiveOutputs,
                                    insideBubble = true,
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                            if (text.isNotBlank()) {
                                AutoMarkdownContent(text = text, streaming = item.isStreaming, fileRefs = fileRefs)
                            } else if (item.isStreaming) {
                                val toolName = toolNameOf(item)
                                val status = toolName?.let { stringResource(R.string.floating_chat_tool_running, it) }
                                val sub = fg.copy(alpha = 0.75f)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ThinkingDots(fg)
                                    Spacer(Modifier.width(6.dp))
                                    Column {
                                        Text(
                                            stringResource(R.string.floating_chat_thinking),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = fg,
                                        )
                                        if (status != null) {
                                            Text(
                                                status,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = sub,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinkingDots(color: Color) {
    val transition = rememberInfiniteTransition(label = "thinkingDots")
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(3) { i ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600, delayMillis = i * 200, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "dot$i",
            )
            Box(
                Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = alpha)),
            )
        }
    }
}

@Composable
private fun SessionPicker(
    sessions: List<SessionEntity>,
    currentSessionId: String?,
    streamingSessions: Set<String>,
    unreadSessions: Set<String>,
    dark: Boolean,
    style: UiStyle,
    onNewSession: () -> Unit,
    onSelect: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onNewSession)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                rememberVectorPainter(Icons.Filled.Add),
                null,
                Modifier.size(18.dp),
                tint = AppColors.primary(dark, style),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.floating_chat_new_session),
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.primary(dark, style),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(uiBorderWidth())
                .background(AppColors.hairline(dark, style)),
        )
        LazyColumn(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(sessions, key = { it.id }) { session ->
                val current = session.id == currentSessionId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(uiShape(10.dp))
                        .background(
                            if (current) AppColors.primary(dark, style).copy(alpha = 0.12f)
                            else Color.Transparent,
                        )
                        .clickable { onSelect(session.id) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        session.title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (current) {
                            AppColors.primary(dark, style)
                        } else {
                            AppColors.text(dark, style)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (session.id in streamingSessions) {
                        Spacer(Modifier.width(8.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                            color = AppColors.primary(dark, style),
                        )
                    }
                    if (session.id in unreadSessions) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(AppColors.primary(dark, style)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Composer(
    viewModel: ChatViewModel,
    sessionId: String?,
    streaming: Boolean,
    dark: Boolean,
    style: UiStyle,
    inputBg: Color,
    cardBg: Color,
) {
    val primary = AppColors.primary(dark, style)
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val neu = style == UiStyle.NEUMORPHIC
    val neuShadowStyle = rememberNeuShadowStyle(dark)
    val inputShape = uiShape(12.dp)
    var input by remember { mutableStateOf("") }
    var showVoice by remember { mutableStateOf(false) }
    val inputInteraction = remember { MutableInteractionSource() }
    val inputFocused by inputInteraction.collectIsFocusedAsState()


    fun openVoiceInput() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            showVoice = true
        } else {
            scope.launch {
                val ok = ToolPermissionBridge.ensure(context, ToolPermissionBridge.MICROPHONE)
                if (ok) {
                    showVoice = true
                } else {
                    android.widget.Toast.makeText(
                        context,
                        context.getString(R.string.voice_permission_denied),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    LaunchedEffect(sessionId) {
        input = sessionId?.let { viewModel.inputDrafts.value[it] }.orEmpty()
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || streaming) return
        viewModel.send(text)
        input = ""
        sessionId?.let { viewModel.setInputDraft(it, "") }
    }

    Column(Modifier.fillMaxWidth()) {
        if (showVoice) {
            VoiceInputPanel(
                onClose = { showVoice = false },
                onResult = { text ->
                    if (text.isNotBlank()) {
                        input = if (input.isBlank()) text else "$input $text"
                        sessionId?.let { id -> viewModel.setInputDraft(id, input) }
                    }
                    showVoice = false
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 8.dp, end = 28.dp),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, end = 28.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
        Box(
            Modifier
                .weight(1f)
                .clip(inputShape)
                .background(inputBg)
                .then(
                    if (neu) Modifier.neumorphicInset(inputShape, neuShadowStyle, intensity = 0.6f) else Modifier,
                )
                .then(
                    if (style == UiStyle.NEUMORPHIC) {
                        if (inputFocused) {
                            Modifier.border(1.5.dp, AppColors.primary(dark, style), inputShape)
                        } else {
                            Modifier
                        }
                    } else {
                        Modifier.border(uiBorderWidth(), AppColors.hairline(dark, style), inputShape)
                    },
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            BasicTextField(
                value = input,
                onValueChange = { text ->
                    input = text
                    sessionId?.let { id -> viewModel.setInputDraft(id, text) }
                },
                modifier = Modifier.fillMaxWidth(),
                interactionSource = inputInteraction,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = AppColors.text(dark, style),
                ),
                cursorBrush = SolidColor(primary),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth()) {
                        if (input.isEmpty()) {
                            Text(
                                stringResource(R.string.floating_chat_input_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppColors.textSub(dark, style),
                            )
                        }
                        inner()
                    }
                },
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable { openVoiceInput() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                MicIcon,
                contentDescription = stringResource(R.string.voice_mic),
                modifier = Modifier.size(17.dp),
                tint = AppColors.textSub(dark, style),
            )
        }
        Spacer(Modifier.width(8.dp))
        val enabled = streaming || input.isNotBlank()
        val actionBg = if (streaming) AppColors.danger(dark, style) else primary
        val drawnBg = if (enabled) {
            actionBg.compositeOver(cardBg)
        } else {
            actionBg.copy(alpha = 0.35f).compositeOver(cardBg)
        }
        val sendInteraction = remember { MutableInteractionSource() }
        val sendPressed by sendInteraction.collectIsPressedAsState()
        val sendFocused by sendInteraction.collectIsFocusedAsState()
        Box(
            Modifier
                .size(40.dp)
                .then(
                    if (neu && enabled && sendFocused) {
                        Modifier.border(
                            2.dp,
                            AppColors.onPrimaryFor(drawnBg, dark, style),
                            inputShape,
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(inputShape)
                .background(drawnBg)
                .clickable(
                    enabled = enabled,
                    interactionSource = sendInteraction,
                    indication = null,
                ) {
                    if (streaming) viewModel.stop() else send()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                rememberVectorPainter(if (streaming) Icons.Filled.Close else Icons.Filled.Send),
                contentDescription = stringResource(
                    if (streaming) R.string.floating_chat_stop else R.string.floating_chat_send,
                ),
                modifier = Modifier.size(18.dp),
                tint = AppColors.onPrimaryFor(drawnBg, dark, style),
            )
        }
        }
    }
}

private fun displayText(item: ChatItem): String =
    item.content.takeIf { it.isNotBlank() }
        ?: item.segments.filterIsInstance<ReplySegment.Text>()
            .joinToString("\n\n") { it.content }

private fun toolNameOf(item: ChatItem): String? =
    (item.segments.lastOrNull() as? ReplySegment.ToolGroup)
        ?.calls?.lastOrNull()?.name

private fun readableBubbleForeground(bg: Color, dark: Boolean): Color {
    val preferred = AppColors.onBubble(bg, dark)
    if (contrastRatio(preferred, bg) >= 4.5f) return preferred
    val white = contrastRatio(Color.White, bg)
    val black = contrastRatio(Color.Black, bg)
    return if (white >= black) Color.White else Color.Black
}

private fun contrastRatio(fg: Color, bg: Color): Float {
    val a = fg.luminance()
    val b = bg.luminance()
    return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
}
