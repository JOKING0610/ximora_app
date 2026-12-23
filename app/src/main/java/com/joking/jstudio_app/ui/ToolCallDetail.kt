package com.joking.jstudio_app.ui

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import java.util.TreeSet
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joking.jstudio_app.R
import com.joking.jstudio_app.agent.FileChangeInfo
import com.joking.jstudio_app.agent.ToolResultInfo
import com.joking.jstudio_app.builder.install.ApkInstaller
import com.joking.jstudio_app.builder.install.InstallResult
import com.joking.jstudio_app.builder.project.ProjectStore
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.BubbleStyle
import com.joking.jstudio_app.ui.theme.LocalBubbleStyle
import com.joking.jstudio_app.ui.theme.LocalUiStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


private val DiffBg = Color(0xFF0E1626)
private val DiffBorderColor = Color(0xFF23304C)
private val DiffHeaderBg = Color(0xFF16203A)
private val DiffAddBg = Color(0xFF15351F)
private val DiffAddText = Color(0xFF9BE9A8)
private val DiffRemoveBg = Color(0xFF3A1B1D)
private val DiffRemoveText = Color(0xFFF3A8A8)
private val DiffHunkText = Color(0xFF7CB3FF)
private val DiffContextText = Color(0xFFCBD5E1)
private val DiffMuted = Color(0xFF94A3B8)

internal fun diffAddColor(dark: Boolean): Color =
    if (dark) Color(0xFF6BDE8F) else Color(0xFF15803D)

internal fun diffRemoveColor(dark: Boolean): Color =
    if (dark) Color(0xFFF08A8A) else Color(0xFFC0392B)

@Composable
private fun tcText(dark: Boolean) = AppColors.text(dark, LocalUiStyle.current)

@Composable
private fun tcMuted(dark: Boolean) = AppColors.muted(dark, LocalUiStyle.current)

@Composable
private fun tcSurface(dark: Boolean) = AppColors.surfaceSunken(dark, LocalUiStyle.current)

@Composable
private fun tcBorder(dark: Boolean) = AppColors.hairline(dark, LocalUiStyle.current)

internal fun fileChangeSummary(change: FileChangeInfo): String = buildString {
    append(change.path)
    if (change.addedLines > 0) append(" +").append(change.addedLines)
    if (change.deletedLines > 0) append(" −").append(change.deletedLines)
}

@Composable
internal fun ToolCallDetail(
    result: ToolResultInfo?,
    changes: List<FileChangeInfo>,
    liveOutput: String?,
    dark: Boolean,
    summary: String? = null,
    command: String? = null,
    dirListMode: Boolean = false,
    searchHitMode: Boolean = false,
    searchFileMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val guideColor = tcBorder(dark).copy(alpha = 0.7f)
    val plain = LocalBubbleStyle.current == BubbleStyle.OFF
    val context = LocalContext.current
    val apkPath = result?.apkPath?.takeIf { result.ok && it.isNotBlank() }
    val searchEntries = remember(result?.result, searchHitMode, searchFileMode) {
        when {
            searchHitMode -> searchHitEntries(result?.result.orEmpty())
            searchFileMode -> searchFileHitEntries(result?.result.orEmpty())
            else -> emptyList()
        }
    }
    val metaText = remember(result?.durationMs, result?.result, dark) {
        if (result == null) "" else buildActionMetaText(context, result)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (plain) {
                    Modifier
                } else {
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
                },
            ),
    ) {
        if (!summary.isNullOrBlank()) {
            Text(
                summary,
                style = MaterialTheme.typography.labelMedium,
                color = tcText(dark),
            )
            Spacer(Modifier.height(6.dp))
        }
        changes.forEachIndexed { index, change ->
            if (index > 0) Spacer(Modifier.height(8.dp))
            ToolFileDiffView(change, dark)
        }
        if (apkPath != null) {
            if (changes.isNotEmpty()) Spacer(Modifier.height(8.dp))
            ApkArtifactCard(apkPath, dark)
        }
        val gap = changes.isNotEmpty() || apkPath != null
        when {
            command != null -> {
                if (gap) Spacer(Modifier.height(8.dp))
                TerminalCallView(command, result, liveOutput, dark)
            }
            result == null -> {
                if (gap) Spacer(Modifier.height(8.dp))
                if (liveOutput.isNullOrBlank()) {
                    Text(
                        stringResource(R.string.chat_tool_running),
                        style = MaterialTheme.typography.labelSmall,
                        color = tcMuted(dark),
                    )
                } else {
                    ToolOutputView(liveOutput, dark, live = true)
                }
            }
            !result.ok -> {
                if (gap) Spacer(Modifier.height(8.dp))
                ToolFailureBlock(result, dark)
            }
            dirListMode -> {
                if (gap) Spacer(Modifier.height(8.dp))
                WorkspaceDirListView(result.result, dark)
            }
            searchHitMode || searchFileMode -> {
                if (gap) Spacer(Modifier.height(8.dp))
                SearchHitListView(searchEntries, result.result, dark)
            }
            result.userOutput == null && result.result.isBlank() -> {
                if (gap) Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.chat_tool_no_output),
                    style = MaterialTheme.typography.labelSmall,
                    color = tcMuted(dark),
                )
            }
            else -> {
                if (gap) Spacer(Modifier.height(8.dp))
                ToolResultView(result, dark, hasDiff = changes.isNotEmpty())
            }
        }
        if (metaText.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                metaText,
                style = MaterialTheme.typography.labelSmall,
                color = tcMuted(dark),
            )
        }
    }
}

private fun buildActionMetaText(context: Context, result: ToolResultInfo): String {
    val parts = ArrayList<String>(2)
    if (result.durationMs > 0) {
        parts += context.getString(R.string.chat_tool_meta_duration, formatActionDuration(result.durationMs))
    }
    if (result.result.isNotBlank()) {
        val lines = result.result.lineSequence().count()
        if (lines > 0) parts += context.getString(R.string.chat_tool_meta_output_lines, lines)
    }
    return parts.joinToString(" · ")
}

internal fun dirListEntries(resultText: String): List<String> =
    resultText.lineSequence()
        .map { it.trim() }
        .filter { it.startsWith("- ") }
        .map { it.removePrefix("- ").substringBeforeLast("（").trim() }
        .filter { it.isNotEmpty() }
        .toList()

internal data class SearchHitEntry(val path: String, val lines: List<Int>)

internal fun searchHitEntries(resultText: String): List<SearchHitEntry> {
    val byPath = LinkedHashMap<String, TreeSet<Int>>()
    var current: String? = null
    for (raw in resultText.lineSequence()) {
        val t = raw.trim()
        if (t.startsWith("## ")) {
            current = t.removePrefix("## ").trim().takeIf { it.isNotEmpty() }
            continue
        }
        val path = current ?: continue
        val rest = t.removePrefix("$path:")
        if (rest == t) continue
        val no = rest.takeWhile { it.isDigit() }.toIntOrNull() ?: continue
        val afterNo = rest.drop(no.toString().length)
        if (afterNo.startsWith(": ")) byPath.getOrPut(path) { TreeSet() }.add(no)
    }
    return byPath.map { (path, lines) -> SearchHitEntry(path, lines.toList()) }
}

internal fun searchFileHitEntries(resultText: String): List<SearchHitEntry> {
    val byFile = LinkedHashMap<String, TreeSet<Int>>()
    var current: String? = null
    for (raw in resultText.lineSequence()) {
        val t = raw.trim()
        if (t.startsWith("【文件搜索：")) {
            val name = t.removePrefix("【文件搜索：")
                .substringBefore("】")
                .substringBefore(" 关键词")
                .trim()
            current = name.takeIf { it.isNotEmpty() }
            if (current != null) byFile.getOrPut(current) { TreeSet() }
            continue
        }
        val file = current ?: continue
        if (!t.startsWith("▶")) continue
        val line = HIT_LINE_NO_RE.find(t)?.groupValues?.get(1)?.toIntOrNull() ?: continue
        byFile.getOrPut(file) { TreeSet() }.add(line)
    }
    return byFile.mapNotNull { (path, lines) ->
        if (lines.isEmpty()) null else SearchHitEntry(path, lines.toList())
    }
}

private val HIT_LINE_NO_RE = Regex("""第\s*(\d+)\s*行""")

@Composable
private fun WorkspaceDirListView(resultText: String, dark: Boolean) {
    val entries = remember(resultText) { dirListEntries(resultText) }
    if (entries.isEmpty()) {
        Text(
            resultText,
            style = MaterialTheme.typography.bodySmall,
            color = tcText(dark),
        )
        return
    }
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.chat_tool_dir_summary, entries.size),
            style = MaterialTheme.typography.labelSmall,
            color = tcMuted(dark),
        )
        Spacer(Modifier.height(4.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 240.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            entries.forEach { entry ->
                Text(
                    entry,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = tcText(dark),
                )
            }
        }
    }
}

@Composable
private fun SearchHitListView(entries: List<SearchHitEntry>, resultText: String, dark: Boolean) {
    if (entries.isEmpty()) {
        Text(
            resultText,
            style = MaterialTheme.typography.bodySmall,
            color = tcText(dark),
        )
        return
    }
    val context = LocalContext.current
    val totalHits = entries.sumOf { it.lines.size }
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.chat_tool_search_summary, entries.size, totalHits),
            style = MaterialTheme.typography.labelSmall,
            color = tcMuted(dark),
        )
        Spacer(Modifier.height(4.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            entries.forEach { entry ->
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        entry.path,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = tcText(dark),
                    )
                    Text(
                        context.getString(R.string.chat_search_hit_lines, entry.lines.joinToString(", ")),
                        style = MaterialTheme.typography.labelSmall,
                        color = tcMuted(dark),
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolResultView(result: ToolResultInfo, dark: Boolean, hasDiff: Boolean) {
    val user = result.userOutput
    if (user == null) {
        ToolOutputView(result.result, dark)
        return
    }
    Column(Modifier.fillMaxWidth()) {
        if (!hasDiff) {
            Text(
                stringResource(R.string.chat_tool_result),
                style = MaterialTheme.typography.labelSmall,
                color = tcMuted(dark),
            )
        }
        SelectionContainer {
            Text(
                user,
                style = MaterialTheme.typography.bodySmall,
                color = if (hasDiff) tcMuted(dark) else tcText(dark),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val raw = result.result.trim()
        if (raw.isNotEmpty() && raw != user.trim()) {
            Spacer(Modifier.height(8.dp))
            ToolOutputView(result.result, dark)
        }
    }
}

@Composable
private fun ToolFileDiffView(change: FileChangeInfo, dark: Boolean) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                change.path,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = tcText(dark),
                modifier = Modifier.weight(1f),
            )
            if (change.addedLines > 0) {
                Spacer(Modifier.width(6.dp))
                Text(
                    "+${change.addedLines}",
                    style = MaterialTheme.typography.labelSmall,
                    color = diffAddColor(dark),
                )
            }
            if (change.deletedLines > 0) {
                Spacer(Modifier.width(4.dp))
                Text(
                    "−${change.deletedLines}",
                    style = MaterialTheme.typography.labelSmall,
                    color = diffRemoveColor(dark),
                )
            }
        }
        if (change.diff.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            DiffBlock(change.diff)
        }
        if (change.truncated) {
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.chat_tool_diff_truncated),
                style = MaterialTheme.typography.labelSmall,
                color = tcMuted(dark),
            )
        }
    }
}

private val DIFF_MAX_HEIGHT = 280.dp

internal data class DiffLineDisplay(
    val kind: Char,
    val text: String,
    val oldNo: Int?,
    val newNo: Int?,
)

private val HUNK_HEADER_RE = Regex("""^@@\s*-(\d+)(?:,\d+)?\s+\+(\d+)(?:,\d+)?\s*@@""")

internal fun parseDiffLines(diff: String): List<DiffLineDisplay> {
    if (diff.isBlank()) return emptyList()
    val out = ArrayList<DiffLineDisplay>()
    var oldNo: Int? = null
    var newNo: Int? = null
    for (rawLine in diff.lineSequence()) {
        val raw = rawLine.trimEnd('\r')
        if (raw.startsWith("@@")) {
            val match = HUNK_HEADER_RE.find(raw)
            oldNo = match?.groupValues?.getOrNull(1)?.toIntOrNull()
            newNo = match?.groupValues?.getOrNull(2)?.toIntOrNull()
            out += DiffLineDisplay('@', raw, null, null)
            continue
        }
        when (raw.firstOrNull() ?: ' ') {
            '+' -> {
                out += DiffLineDisplay('+', raw.drop(1), null, newNo)
                newNo = newNo?.plus(1)
            }
            '-' -> {
                out += DiffLineDisplay('-', raw.drop(1), oldNo, null)
                oldNo = oldNo?.plus(1)
            }
            ' ' -> {
                out += DiffLineDisplay(' ', raw.drop(1), oldNo, newNo)
                oldNo = oldNo?.plus(1)
                newNo = newNo?.plus(1)
            }
            else -> out += DiffLineDisplay(' ', raw, null, null)
        }
    }
    return out
}

@Composable
private fun DiffBlock(diff: String) {
    val rows = remember(diff) { parseDiffLines(diff) }
    if (rows.isEmpty()) return
    val vertical = rememberScrollState()
    val horizontal = rememberScrollState()
    val shape = uiShape(8.dp)
    val mono = MaterialTheme.typography.bodySmall.copy(
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        lineHeight = 18.sp,
    )
    val gutterMono = mono.copy(fontSize = 11.sp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val minRowWidth = maxWidth
        Surface(
            shape = shape,
            color = DiffBg,
            border = BorderStroke(uiBorderWidth(), DiffBorderColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .heightIn(max = DIFF_MAX_HEIGHT)
                        .verticalScroll(vertical)
                        .horizontalScroll(horizontal)
                        .padding(vertical = 4.dp),
                ) {
                    rows.forEach { row ->
                        if (row.kind == '@') {
                            Row(
                                Modifier
                                    .widthIn(min = minRowWidth)
                                    .background(DiffHeaderBg)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = row.text,
                                    style = gutterMono,
                                    color = DiffHunkText,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        } else {
                            val rowBg = when (row.kind) {
                                '+' -> DiffAddBg
                                '-' -> DiffRemoveBg
                                else -> Color.Transparent
                            }
                            val foreground = when (row.kind) {
                                '+' -> DiffAddText
                                '-' -> DiffRemoveText
                                else -> DiffContextText
                            }
                            Row(
                                Modifier
                                    .widthIn(min = minRowWidth)
                                    .background(rowBg),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = row.oldNo?.takeIf { it > 0 }?.toString().orEmpty(),
                                    style = gutterMono,
                                    color = DiffMuted.copy(alpha = 0.75f),
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.width(30.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = row.newNo?.takeIf { it > 0 }?.toString().orEmpty(),
                                    style = gutterMono,
                                    color = DiffMuted.copy(alpha = 0.75f),
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.width(30.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (row.kind == ' ') "" else row.kind.toString(),
                                    style = mono,
                                    color = foreground,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.width(14.dp),
                                )
                                Text(
                                    text = row.text.ifEmpty { " " },
                                    style = mono,
                                    color = foreground,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(end = 10.dp),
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
private fun ToolOutputView(
    text: String,
    dark: Boolean,
    live: Boolean = false,
) {
    val cleaned = remember(text) { cleanOutput(text) }
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val outputScroll = rememberScrollState()
    var stickToBottom by remember { mutableStateOf(true) }
    var userDragging by remember { mutableStateOf(false) }
    LaunchedEffect(outputScroll) {
        outputScroll.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> userDragging = true
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    userDragging = false
                    stickToBottom = outputScroll.value >= outputScroll.maxValue - 64
                }
            }
        }
    }
    LaunchedEffect(text, live) {
        if (live && stickToBottom && !userDragging && outputScroll.maxValue > 0) {
            outputScroll.scrollTo(outputScroll.maxValue)
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (live) R.string.chat_tool_live_output else R.string.chat_tool_output),
                style = MaterialTheme.typography.labelSmall,
                color = tcMuted(dark),
            )
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = {
                    clipboard.setText(AnnotatedString(cleaned))
                    copied = true
                    scope.launch {
                        delay(1500)
                        copied = false
                    }
                },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                if (copied) {
                    Icon(
                        Icons.Filled.Check,
                        null,
                        modifier = Modifier.size(13.dp),
                        tint = diffAddColor(dark),
                    )
                    Spacer(Modifier.width(3.dp))
                }
                Text(
                    stringResource(if (copied) R.string.chat_copied else R.string.chat_copy),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (copied) diffAddColor(dark) else tcMuted(dark),
                )
            }
        }
        SelectionContainer {
            Text(
                text = cleaned,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                ),
                color = tcText(dark),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(outputScroll),
            )
        }
    }
}


private val TERMINAL_OUTPUT_MAX_HEIGHT = 280.dp

@Composable
private fun TerminalCallView(
    command: String,
    result: ToolResultInfo?,
    liveOutput: String?,
    dark: Boolean,
) {
    val live = result == null
    val raw = remember(result?.result, liveOutput, live) {
        if (live) {
            liveOutput.orEmpty()
        } else {
            result?.result.orEmpty().lineSequence()
                .filterNot { it.trimStart().startsWith("APK_PATH=") }
                .joinToString("\n")
        }
    }
    val cleaned = remember(raw) { cleanOutput(raw) }
    val mono = MaterialTheme.typography.bodySmall.copy(
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        lineHeight = 18.sp,
    )
    val outputScroll = rememberScrollState()
    var stickToBottom by remember { mutableStateOf(true) }
    var userDragging by remember { mutableStateOf(false) }
    LaunchedEffect(outputScroll) {
        outputScroll.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> userDragging = true
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    userDragging = false
                    stickToBottom = outputScroll.value >= outputScroll.maxValue - 64
                }
            }
        }
    }
    LaunchedEffect(cleaned, live) {
        if (live && stickToBottom && !userDragging && outputScroll.maxValue > 0) {
            outputScroll.scrollTo(outputScroll.maxValue)
        }
    }
    var copied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    Surface(
        shape = uiShape(8.dp),
        color = DiffBg,
        border = BorderStroke(uiBorderWidth(), DiffBorderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text("$", style = mono, color = DiffHunkText)
                Spacer(Modifier.width(6.dp))
                SelectionContainer(Modifier.weight(1f)) {
                    Text(
                        text = command,
                        style = mono,
                        color = DiffContextText,
                    )
                }
                Spacer(Modifier.width(4.dp))
                CopyIconButton(
                    text = command,
                    tint = DiffMuted,
                    copiedTint = DiffAddText,
                    contentDescription = stringResource(R.string.chat_tool_copy_command),
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(DiffBorderColor),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 4.dp, top = 3.dp, bottom = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(if (live) R.string.chat_tool_live_output else R.string.chat_tool_output),
                    style = MaterialTheme.typography.labelSmall,
                    color = DiffMuted,
                )
                if (result != null && !result.ok) {
                    Spacer(Modifier.width(6.dp))
                    Surface(shape = RoundedCornerShape(50), color = DiffRemoveBg) {
                        Text(
                            stringResource(R.string.chat_tool_exec_failed),
                            style = MaterialTheme.typography.labelSmall,
                            color = DiffRemoveText,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (cleaned.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(cleaned))
                            copied = true
                            scope.launch {
                                delay(1500)
                                copied = false
                            }
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 8.dp,
                            vertical = 0.dp,
                        ),
                    ) {
                        if (copied) {
                            Icon(
                                Icons.Filled.Check,
                                null,
                                modifier = Modifier.size(13.dp),
                                tint = DiffAddText,
                            )
                            Spacer(Modifier.width(3.dp))
                        }
                        Text(
                            stringResource(if (copied) R.string.chat_copied else R.string.chat_copy),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (copied) DiffAddText else DiffMuted,
                        )
                    }
                }
            }
            if (cleaned.isEmpty()) {
                Text(
                    stringResource(if (live) R.string.chat_tool_running else R.string.chat_tool_no_output),
                    style = MaterialTheme.typography.labelSmall,
                    color = DiffMuted,
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 10.dp),
                )
            } else {
                SelectionContainer {
                    Text(
                        text = cleaned,
                        style = mono,
                        color = DiffContextText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = TERMINAL_OUTPUT_MAX_HEIGHT)
                            .verticalScroll(outputScroll)
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun ToolFailureBlock(result: ToolResultInfo, dark: Boolean) {
    val context = LocalContext.current
    val danger = AppColors.danger(dark, LocalUiStyle.current)
    val text = remember(result.userOutput, result.result) {
        cleanOutput((result.userOutput ?: result.result).trim())
    }
    val shown = text.ifEmpty { context.getString(R.string.chat_tool_exec_failed) }
    Surface(
        shape = uiShape(8.dp),
        color = AppColors.dangerSoft(dark, LocalUiStyle.current),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            SelectionContainer(Modifier.weight(1f)) {
                Text(
                    text = shown,
                    style = MaterialTheme.typography.bodySmall,
                    color = danger,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            CopyIconButton(
                text = shown,
                tint = danger.copy(alpha = 0.7f),
                copiedTint = danger,
                contentDescription = stringResource(R.string.chat_copy),
            )
        }
    }
}

@Composable
private fun CopyIconButton(
    text: String,
    tint: Color,
    copiedTint: Color,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    var copied by remember(text) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    Box(
        modifier
            .size(26.dp)
            .clip(uiShape(6.dp))
            .clickable {
                clipboard.setText(AnnotatedString(text))
                copied = true
                scope.launch {
                    delay(1500)
                    copied = false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (copied) Icons.Filled.Check else ActionCopyIcon,
            contentDescription = contentDescription,
            modifier = Modifier.size(13.dp),
            tint = if (copied) copiedTint else tint,
        )
    }
}

@Composable
internal fun ToolToggleChevron(expanded: Boolean, tint: Color) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = AppAnim.stateSpec(),
        label = "toolToggleChevron",
    )
    Icon(
        Icons.Filled.KeyboardArrowDown,
        contentDescription = stringResource(
            if (expanded) R.string.chat_action_collapse else R.string.chat_action_expand,
        ),
        modifier = Modifier
            .size(13.dp)
            .graphicsLayer { rotationZ = rotation },
        tint = tint,
    )
}

@Composable
private fun LiveElapsedText(startKey: Any?, muted: Color) {
    val elapsed by produceState(initialValue = 0L, startKey) {
        val startedAt = android.os.SystemClock.elapsedRealtime()
        while (true) {
            value = android.os.SystemClock.elapsedRealtime() - startedAt
            delay(100L)
        }
    }
    Text(
        text = formatActionDuration(elapsed),
        style = MaterialTheme.typography.labelSmall,
        color = muted,
        maxLines = 1,
    )
}

private val ActionCopyIcon: ImageVector by lazy {
    materialIcon(name = "Action.Copy") {
        materialPath {
            moveTo(16f, 1f); horizontalLineTo(4f)
            curveTo(2.9f, 1f, 2f, 1.9f, 2f, 3f)
            verticalLineTo(17f); horizontalLineTo(4f); verticalLineTo(3f)
            horizontalLineTo(16f); close()
            moveTo(19f, 5f); horizontalLineTo(8f)
            curveTo(6.9f, 5f, 6f, 5.9f, 6f, 7f)
            verticalLineTo(21f)
            curveTo(6f, 22.1f, 6.9f, 23f, 8f, 23f)
            horizontalLineTo(19f)
            curveTo(20.1f, 23f, 21f, 22.1f, 21f, 21f)
            verticalLineTo(7f)
            curveTo(21f, 5.9f, 20.1f, 5f, 19f, 5f)
            close()
            moveTo(19f, 21f); horizontalLineTo(8f); verticalLineTo(7f); horizontalLineTo(19f); close()
        }
    }
}

private val apkInstallScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

@Composable
private fun ApkArtifactCard(apkPath: String, dark: Boolean) {
    val context = LocalContext.current
    val file = remember(apkPath) { java.io.File(apkPath) }
    val exists = remember(apkPath) { runCatching { file.isFile }.getOrDefault(false) }
    if (!exists) return
    var fileStamp by remember(apkPath) { mutableStateOf(runCatching { file.lastModified() }.getOrDefault(0L)) }
    LaunchedEffect(apkPath) {
        while (true) {
            delay(1500)
            val stamp = runCatching {
                file.lastModified() * 31 + (file.parentFile?.resolve("project.json")?.lastModified() ?: 0L)
            }.getOrDefault(fileStamp)
            if (stamp != fileStamp) fileStamp = stamp
        }
    }
    val sizeText = remember(apkPath, fileStamp) {
        formatApkSize(runCatching { file.length() }.getOrDefault(0L))
    }
    var appName by remember(apkPath) { mutableStateOf(file.nameWithoutExtension) }
    var appIcon by remember(apkPath) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(apkPath, fileStamp) {
        val loaded = withContext(Dispatchers.IO) {
            val projectName = runCatching { file.parentFile?.let { ProjectStore.loadFromDir(it)?.name } }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
            val apkLabel = runCatching {
                context.packageManager.getPackageArchiveInfo(apkPath, 0)?.applicationInfo?.let { info ->
                    info.sourceDir = apkPath
                    context.packageManager.getApplicationLabel(info).toString()
                }
            }.getOrNull()?.takeIf { it.isNotBlank() }
            val icon = listOf(
                "res/drawable/ic_launcher.png",
                "res/mipmap/ic_launcher.png",
                "res/mipmap-hdpi/ic_launcher.png",
                "res/mipmap-xhdpi/ic_launcher.png",
                "res/mipmap-xxhdpi/ic_launcher.png",
            ).asSequence()
                .map { java.io.File(file.parentFile, it) }
                .firstOrNull { it.isFile }
                ?.let { runCatching { android.graphics.BitmapFactory.decodeFile(it.absolutePath) }.getOrNull() }
            (projectName ?: apkLabel ?: file.nameWithoutExtension) to icon
        }
        appName = loaded.first
        appIcon = loaded.second
    }
    val primary = AppColors.primary(dark, LocalUiStyle.current)
    val onPrimary = AppColors.onPrimary(dark, LocalUiStyle.current)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            rememberVectorPainter(Icons.Filled.Build),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = primary,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(R.string.chat_apk_generated),
            style = MaterialTheme.typography.labelMedium,
            color = tcText(dark),
            maxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier
                .widthIn(max = 140.dp)
                .clip(uiShape(6.dp))
                .background(tcBorder(dark).copy(alpha = 0.3f))
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val icon = appIcon
            if (icon != null) {
                Image(
                    bitmap = icon.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(11.dp)
                        .clip(RoundedCornerShape(2.dp)),
                )
            } else {
                Icon(
                    ActionFileIcon,
                    contentDescription = null,
                    modifier = Modifier.size(11.dp),
                    tint = tcMuted(dark),
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                appName,
                style = MaterialTheme.typography.labelSmall,
                color = AppColors.textSub(dark, LocalUiStyle.current),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            sizeText,
            style = MaterialTheme.typography.labelSmall,
            color = tcMuted(dark),
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        Surface(
            onClick = {
                apkInstallScope.launch {
                    runCatching { ApkInstaller.install(context, file) }
                        .getOrElse { error ->
                            InstallResult.Failure(error.message ?: error.javaClass.simpleName)
                        }
                        .let { result ->
                            when (result) {
                                is InstallResult.NeedsPermission -> {
                                    android.widget.Toast.makeText(context, result.message, android.widget.Toast.LENGTH_SHORT).show()
                                    ApkInstaller.openInstallPermissionSettings(context)
                                }
                                is InstallResult.Success ->
                                    android.widget.Toast.makeText(context, result.message, android.widget.Toast.LENGTH_SHORT).show()
                                is InstallResult.Failure ->
                                    android.widget.Toast.makeText(context, result.message, android.widget.Toast.LENGTH_SHORT).show()
                                is InstallResult.Unsupported -> Unit
                            }
                        }
                }
            },
            shape = CircleShape,
            color = primary,
        ) {
            Text(
                stringResource(R.string.chat_apk_install),
                style = MaterialTheme.typography.labelSmall,
                color = onPrimary,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

private fun formatApkSize(bytes: Long): String =
    if (bytes >= 1_048_576L) String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)
    else "${(bytes / 1024L).coerceAtLeast(1)} KB"


private val ACTION_ROW_MIN_HEIGHT = 32.dp

@Composable
internal fun ToolActionRow(
    call: ToolCallDisplay,
    result: ToolResultInfo?,
    liveOutput: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val style = LocalUiStyle.current
    val kind = remember(call.name, call.arguments) { toolActionKind(call.name, call.arguments) }
    val done = result != null
    val failed = result?.ok == false
    val accent = AppColors.primary(dark, style)
    val danger = AppColors.danger(dark, style)
    val muted = tcMuted(dark)
    val rowTint = when {
        failed -> danger
        !done -> accent
        else -> AppColors.textSub(dark, style)
    }
    val changes = result?.fileChanges.orEmpty()
    val phrase = remember(kind, call.name, call.arguments, result?.result, done, changes.size) {
        actionPhrase(context, kind, call.arguments, result?.result, done, call.name, changes.size)
    }
    val targets = remember(kind, call.name, call.arguments, result?.result, result?.fileChanges) {
        actionTargets(context, call, result)
    }
    val failureReason = remember(result?.result, dark) {
        if (failed) toolFailureReason(result?.result.orEmpty(), dark) else ""
    }
    val failureFallback = stringResource(R.string.chat_tool_exec_failed)
    val title = remember(phrase, targets, kind, failed, failureReason, failureFallback, muted, done, changes.size) {
        buildAnnotatedString {
            append(phrase)
            if (failed) {
                append(" · ")
                append(
                    if (failureReason == failureFallback) {
                        failureReason
                    } else {
                        context.getString(R.string.chat_tool_failed_reason, failureReason)
                    },
                )
            } else {
                val suffixAllowed = !(kind == ToolActionKind.Edit && changes.size > 1)
                val suffix = targets.target?.takeIf {
                    suffixAllowed && it.isNotEmpty() && !phrase.contains(it)
                }
                if (suffix != null) {
                    append("  ")
                    withStyle(
                        SpanStyle(
                            color = muted,
                            fontFamily = if (kind == ToolActionKind.Command) FontFamily.Monospace else null,
                        ),
                    ) { append(suffix) }
                }
            }
        }
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = ACTION_ROW_MIN_HEIGHT)
            .clip(uiShape(8.dp))
            .clickable(
                onClickLabel = stringResource(
                    if (expanded) R.string.chat_action_collapse else R.string.chat_action_expand,
                ),
                role = Role.Button,
                onClick = onToggle,
            )
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
            if (!done) {
                CircularProgressIndicator(
                    modifier = Modifier.size(11.dp),
                    strokeWidth = 1.5.dp,
                    color = accent,
                )
            } else {
                Icon(
                    actionIcon(kind),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = if (failed) danger else accent.copy(alpha = 0.8f),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = rowTint,
            modifier = Modifier.weight(1f),
        )
        if (done && !failed) {
            if (kind == ToolActionKind.Edit && (targets.addedTotal > 0 || targets.deletedTotal > 0)) {
                Spacer(Modifier.width(6.dp))
                if (targets.addedTotal > 0) {
                    Text(
                        "+${targets.addedTotal}",
                        style = MaterialTheme.typography.labelSmall,
                        color = diffAddColor(dark),
                        maxLines = 1,
                    )
                }
                if (targets.addedTotal > 0 && targets.deletedTotal > 0) Spacer(Modifier.width(3.dp))
                if (targets.deletedTotal > 0) {
                    Text(
                        "−${targets.deletedTotal}",
                        style = MaterialTheme.typography.labelSmall,
                        color = diffRemoveColor(dark),
                        maxLines = 1,
                    )
                }
            }
            val hits = targets.foundLines
            if (kind == ToolActionKind.Search && hits != null && hits > 0) {
                Spacer(Modifier.width(6.dp))
                Text(
                    context.getString(R.string.chat_action_found_lines, hits),
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    maxLines = 1,
                )
            }
        }
        if (!done && !liveOutput.isNullOrBlank()) {
            Spacer(Modifier.width(6.dp))
            Text(
                liveOutput.lineSequence().lastOrNull { it.isNotBlank() }.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 132.dp),
            )
        }
        val duration = result?.durationMs ?: 0L
        if (done && duration > 0) {
            Spacer(Modifier.width(6.dp))
            Text(
                formatActionDuration(duration),
                style = MaterialTheme.typography.labelSmall,
                color = muted,
                maxLines = 1,
            )
        } else if (!done) {
            Spacer(Modifier.width(6.dp))
            LiveElapsedText(call.id, muted)
        }
        Spacer(Modifier.width(4.dp))
        ToolToggleChevron(expanded, muted.copy(alpha = 0.8f))
    }
}

@Composable
internal fun FileChangeChip(
    name: String?,
    added: Int,
    deleted: Int,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(uiShape(6.dp))
            .background(tcBorder(dark).copy(alpha = 0.3f))
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!name.isNullOrBlank()) {
            Icon(
                ActionFileIcon,
                contentDescription = null,
                modifier = Modifier.size(10.dp),
                tint = tcMuted(dark),
            )
            Spacer(Modifier.width(3.dp))
            Text(
                name,
                style = MaterialTheme.typography.labelSmall,
                color = tcMuted(dark),
            )
        }
        if (added > 0) {
            if (!name.isNullOrBlank()) Spacer(Modifier.width(4.dp))
            Text(
                "+$added",
                style = MaterialTheme.typography.labelSmall,
                color = diffAddColor(dark),
            )
        }
        if (deleted > 0) {
            Spacer(Modifier.width(3.dp))
            Text(
                "−$deleted",
                style = MaterialTheme.typography.labelSmall,
                color = diffRemoveColor(dark),
            )
        }
    }
}

@Composable
internal fun actionIcon(kind: ToolActionKind): ImageVector = when (kind) {
    ToolActionKind.Read -> ActionFileIcon
    ToolActionKind.Query -> ActionFileIcon
    ToolActionKind.Search -> Icons.Filled.Search
    ToolActionKind.Edit -> ActionEditIcon
    ToolActionKind.Command -> ActionTerminalIcon
    ToolActionKind.System -> ActionToolIcon
    ToolActionKind.Todo -> Icons.Filled.Check
    ToolActionKind.Browser -> ActionGlobeIcon
    ToolActionKind.Screen -> ActionScreenIcon
    ToolActionKind.Media -> ActionMediaIcon
    ToolActionKind.Other -> ActionToolIcon
}

internal fun toolFailureReason(result: String, dark: Boolean): String {
    Regex("\"message\"\\s*:\\s*\"([^\"]+)\"").find(result)?.groupValues?.getOrNull(1)
        ?.let { return it }
    val head = result.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim()
    return head.ifBlank {
        if (java.util.Locale.getDefault().language.startsWith("zh", ignoreCase = true)) {
            "执行失败"
        } else {
            "Execution failed"
        }
    }
}

internal fun formatActionDuration(ms: Long): String =
    if (ms < 1000) "${ms}ms" else "${(ms / 100) / 10.0}s"

private val ActionFileIcon: ImageVector by lazy {
    materialIcon(name = "Action.File") {
        materialPath {
            moveTo(14f, 2f); horizontalLineTo(6f)
            curveTo(4.9f, 2f, 4.01f, 2.9f, 4.01f, 4f)
            lineTo(4f, 20f)
            curveTo(4f, 21.1f, 4.89f, 22f, 5.99f, 22f)
            horizontalLineTo(18f)
            curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
            verticalLineTo(8f)
            lineTo(14f, 2f)
            close()
            moveTo(16f, 18f); horizontalLineTo(8f); verticalLineTo(16f); horizontalLineTo(16f); close()
            moveTo(16f, 14f); horizontalLineTo(8f); verticalLineTo(12f); horizontalLineTo(16f); close()
            moveTo(13f, 9f); verticalLineTo(3.5f); lineTo(18.5f, 9f); close()
        }
    }
}

private val ActionEditIcon: ImageVector by lazy {
    materialIcon(name = "Action.Edit") {
        materialPath {
            moveTo(3f, 17.25f); verticalLineTo(21f); horizontalLineTo(6.75f)
            lineTo(17.81f, 9.94f); lineTo(14.06f, 6.19f); close()
            moveTo(20.71f, 7.04f)
            curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f)
            lineTo(18.37f, 3.29f)
            curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f)
            lineTo(15.13f, 5.12f)
            lineTo(18.88f, 8.87f)
            close()
        }
    }
}

private val ActionTerminalIcon: ImageVector by lazy {
    materialIcon(name = "Action.Terminal") {
        materialPath {
            moveTo(20f, 4f); horizontalLineTo(4f)
            curveTo(2.9f, 4f, 2f, 4.9f, 2f, 6f)
            verticalLineTo(18f)
            curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f)
            horizontalLineTo(20f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
            verticalLineTo(6f)
            curveTo(22f, 4.9f, 21.1f, 4f, 20f, 4f)
            close()
            moveTo(20f, 18f); horizontalLineTo(4f); verticalLineTo(8f); horizontalLineTo(20f); close()
            moveTo(7.5f, 15.5f); lineTo(4.5f, 12.5f); lineTo(7.5f, 9.5f); lineTo(8.9f, 10.9f)
            lineTo(7.3f, 12.5f); lineTo(8.9f, 14.1f); close()
            moveTo(13f, 15.5f); horizontalLineTo(9f); verticalLineTo(13.5f); horizontalLineTo(13f); close()
        }
    }
}

private val ActionGlobeIcon: ImageVector by lazy {
    materialIcon(name = "Action.Globe") {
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
            lineTo(9f, 15f); verticalLineTo(16f)
            curveTo(9f, 17.1f, 9.9f, 18f, 11f, 18f); verticalLineTo(19.93f); close()
            moveTo(17.9f, 17.39f)
            curveTo(17.64f, 16.58f, 16.9f, 16f, 16f, 16f)
            horizontalLineTo(15f); verticalLineTo(13f)
            curveTo(15f, 12.45f, 14.55f, 12f, 14f, 12f)
            horizontalLineTo(8f); verticalLineTo(10f)
            horizontalLineTo(10f)
            curveTo(10.55f, 10f, 11f, 9.55f, 11f, 9f)
            verticalLineTo(7f); horizontalLineTo(13f)
            curveTo(14.1f, 7f, 15f, 6.1f, 15f, 5f)
            verticalLineTo(4.59f)
            curveTo(17.93f, 5.78f, 20f, 8.65f, 20f, 12f)
            curveTo(20f, 14.08f, 19.2f, 15.97f, 17.9f, 17.39f)
            close()
        }
    }
}

private val ActionScreenIcon: ImageVector by lazy {
    materialIcon(name = "Action.Screen") {
        materialPath {
            moveTo(17f, 1.01f); lineTo(7f, 1f)
            curveTo(5.9f, 1f, 5f, 1.9f, 5f, 3f)
            verticalLineTo(21f)
            curveTo(5f, 22.1f, 5.9f, 23f, 7f, 23f)
            horizontalLineTo(17f)
            curveTo(18.1f, 23f, 19f, 22.1f, 19f, 21f)
            verticalLineTo(3f)
            curveTo(19f, 1.9f, 18.1f, 1.01f, 17f, 1.01f)
            close()
            moveTo(17f, 19f); horizontalLineTo(7f); verticalLineTo(5f); horizontalLineTo(17f); close()
        }
    }
}

private val ActionMediaIcon: ImageVector by lazy {
    materialIcon(name = "Action.Media") {
        materialPath {
            moveTo(21f, 19f); verticalLineTo(5f)
            curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
            horizontalLineTo(5f)
            curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
            verticalLineTo(19f)
            curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
            horizontalLineTo(19f)
            curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
            close()
            moveTo(8.5f, 13.5f); lineTo(11f, 16.51f); lineTo(14.5f, 12f)
            lineTo(19f, 18f); horizontalLineTo(5f); close()
        }
    }
}

private val ActionToolIcon: ImageVector by lazy {
    materialIcon(name = "Action.Tool") {
        materialPath {
            moveTo(22.7f, 19f); lineTo(13.6f, 9.9f)
            curveTo(14.5f, 8.1f, 14.2f, 5.8f, 12.5f, 4.1f)
            curveTo(10.7f, 2.3f, 8f, 2f, 5.9f, 3.1f)
            lineTo(9.6f, 6.8f); lineTo(6.8f, 9.6f); lineTo(3.1f, 5.9f)
            curveTo(2f, 8f, 2.3f, 10.7f, 4.1f, 12.5f)
            curveTo(5.8f, 14.2f, 8.1f, 14.5f, 9.9f, 13.6f)
            lineTo(19f, 22.7f)
            curveTo(19.4f, 23.1f, 20f, 23.1f, 20.4f, 22.7f)
            lineTo(22.7f, 20.4f)
            curveTo(23.1f, 20f, 23.1f, 19.4f, 22.7f, 19f)
            close()
        }
    }
}

private fun cleanOutput(text: String): String {
    if (text.isBlank()) return ""
    val normalized = text.replace(AnsiPattern, "")
        .lineSequence()
        .map { it.trimEnd() }
        .toList()
    val result = ArrayList<String>(normalized.size)
    var blankRun = 0
    for (line in normalized) {
        if (line.isEmpty()) {
            blankRun++
            if (blankRun > 1) continue
        } else {
            blankRun = 0
        }
        result.add(line)
    }
    return result.dropWhile { it.isEmpty() }.dropLastWhile { it.isEmpty() }.joinToString("\n")
}

private val AnsiPattern = Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]")
