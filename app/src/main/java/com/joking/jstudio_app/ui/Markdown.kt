package com.joking.jstudio_app.ui

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.compose.ui.unit.sp
import com.joking.jstudio_app.R
import com.joking.jstudio_app.ui.theme.UiAnimMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import java.io.File


sealed class MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock()
    data class Paragraph(val spans: List<InlineSpan>) : MarkdownBlock()
    data class CodeBlock(val code: String, val lang: String?) : MarkdownBlock()
    data class ListBlock(val ordered: Boolean, val items: List<String>) : MarkdownBlock()
    data class Quote(val text: String) : MarkdownBlock()
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock()

    data class Formula(val raw: String) : MarkdownBlock()
}


sealed class InlineSpan {
    data class Text(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val code: Boolean = false,
    ) : InlineSpan()

    data class Link(val text: String, val url: String) : InlineSpan()

    data class File(val path: String, val display: String = path) : InlineSpan()
}


private val ORDERED_LIST_LINE = Regex("""^\d+[.)]\s+""")
private val ORDERED_LIST_ITEM = Regex("""^\d+[.)]\s+(.*)$""")

private val TABLE_SEPARATOR_CELL = Regex("""^:?-+:?$""")

private fun isTableLine(line: String): Boolean = line.startsWith("|") && line.length > 1

private fun splitTableCells(line: String): List<String> =
    line.removePrefix("|").removeSuffix("|").split("|").map { it.trim() }

private fun isSeparatorRow(cells: List<String>): Boolean =
    cells.isNotEmpty() && cells.all { TABLE_SEPARATOR_CELL.matches(it) }

private const val PARSE_CACHE_BUDGET_CHARS = 2_000_000

private val parseCache = object : android.util.LruCache<String, List<MarkdownBlock>>(PARSE_CACHE_BUDGET_CHARS) {
    override fun sizeOf(key: String, value: List<MarkdownBlock>): Int = key.length.coerceAtLeast(1)
}

internal fun parseMarkdownCached(text: String, preserveLineBreaks: Boolean = false): List<MarkdownBlock> = synchronized(parseCache) {
    val key = (if (preserveLineBreaks) "b\n" else "s\n") + text
    parseCache.get(key) ?: parseMarkdown(text, preserveLineBreaks).also { parseCache.put(key, it) }
}

internal fun trimParseCache(level: Int) {
    synchronized(parseCache) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ->
                parseCache.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ->
                parseCache.trimToSize(parseCache.size() / 2)
        }
    }
}

fun parseMarkdown(text: String, preserveLineBreaks: Boolean = false): List<MarkdownBlock> {
    val lines = text.replace("\r\n", "\n").split("\n")
    val blocks = mutableListOf<MarkdownBlock>()
    var i = 0
    while (i < lines.size) {
        val consumedFrom = i
        val trimmed = lines[i].trim()
        when {
            trimmed.startsWith("```") -> {
                val lang = trimmed.removePrefix("```").trim()
                val code = StringBuilder()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    code.appendLine(lines[i])
                    i++
                }
                i++
                blocks.add(MarkdownBlock.CodeBlock(code.toString().trimEnd('\n'), lang.ifEmpty { null }))
            }
            trimmed.startsWith("$$") -> {
                val content = StringBuilder()
                var closed = false
                val rest = trimmed.substring(2)
                if (rest.endsWith("$$")) {
                    val inner = rest.removeSuffix("$$").trim()
                    if (inner.isNotEmpty()) content.append(inner)
                    closed = true
                    i++
                } else {
                    if (rest.isNotBlank()) content.append(rest.trim())
                    i++
                    while (i < lines.size) {
                        val t = lines[i].trim()
                        if (t.endsWith("$$")) {
                            val inner = t.removeSuffix("$$").trim()
                            if (content.isNotEmpty() && inner.isNotEmpty()) content.append('\n')
                            content.append(inner)
                            closed = true
                            i++
                            break
                        }
                        if (content.isNotEmpty() && t.isNotEmpty()) content.append('\n')
                        content.append(t)
                        i++
                    }
                }
                if (closed && content.isNotBlank()) {
                    blocks.add(MarkdownBlock.Formula(content.toString().trim()))
                } else if (!closed) {
                    blocks.add(MarkdownBlock.Paragraph(parseInline(("$$" + content).trim())))
                }
            }
            trimmed.startsWith("#") -> {
                val level = trimmed.takeWhile { it == '#' }.length
                blocks.add(MarkdownBlock.Heading(level, trimmed.drop(level).trim()))
                i++
            }
            isTableLine(trimmed) -> {
                val rows = mutableListOf<List<String>>()
                while (i < lines.size) {
                    val t = lines[i].trim()
                    if (isTableLine(t)) {
                        rows.add(splitTableCells(t))
                        i++
                    } else break
                }
                val header = rows.firstOrNull() ?: emptyList()
                val dataRows = if (rows.size > 1 && isSeparatorRow(rows[1])) rows.drop(2) else rows.drop(1)
                blocks.add(MarkdownBlock.Table(header, dataRows))
            }
            trimmed.startsWith(">") -> {
                blocks.add(MarkdownBlock.Quote(trimmed.removePrefix(">").trim()))
                i++
            }
            trimmed.startsWith("- ") || trimmed.startsWith("+ ") || trimmed.startsWith("* ") -> {
                val items = mutableListOf<String>()
                while (i < lines.size) {
                    val t = lines[i].trim()
                    if (t.startsWith("- ") || t.startsWith("+ ") || t.startsWith("* ")) {
                        items.add(t.drop(2).trim())
                        i++
                    } else break
                }
                blocks.add(MarkdownBlock.ListBlock(false, items))
            }
            ORDERED_LIST_LINE.containsMatchIn(trimmed) -> {
                val items = mutableListOf<String>()
                while (i < lines.size) {
                    val m = ORDERED_LIST_ITEM.find(lines[i].trim())
                    if (m != null) {
                        items.add(m.groupValues[1].trim())
                        i++
                    } else break
                }
                blocks.add(MarkdownBlock.ListBlock(true, items))
            }
            trimmed.isEmpty() -> i++
            else -> {
                val para = StringBuilder()
                while (i < lines.size) {
                    val t = lines[i].trim()
                    val blockStart = t.isEmpty() || t.startsWith("```") || t.startsWith("$$") || t.startsWith("#") ||
                        t.startsWith(">") || isTableLine(t) || t.startsWith("- ") ||
                        t.startsWith("+ ") || t.startsWith("* ") ||
                        ORDERED_LIST_LINE.containsMatchIn(t)
                    if (blockStart) break
                    if (para.isNotEmpty()) para.append(if (preserveLineBreaks) '\n' else ' ')
                    para.append(t)
                    i++
                }
                blocks.add(MarkdownBlock.Paragraph(parseInline(para.toString())))
            }
        }
        if (i == consumedFrom) i++
    }
    return blocks
}

private val INLINE_REGEX = Regex(
    """(\*\*([^*]+)\*\*|\*([^*]+)\*|`([^`]+)`|\[([^\]]+)\]\(([^)]+)\)|((?:https?://|www\.)[^\s\u3000<>"'“”]+))""",
)

private const val URL_TRAILING_CHARS = ".,;:!?)]}>\"'、，。；：！？）】》」”“’"

fun parseInline(text: String): List<InlineSpan> {
    val spans = mutableListOf<InlineSpan>()
    var last = 0
    for (m in INLINE_REGEX.findAll(text)) {
        if (m.range.first > last) {
            spans.add(InlineSpan.Text(text.substring(last, m.range.first)))
        }
        var consumedEnd = m.range.last + 1
        when {
            m.groupValues[2].isNotEmpty() -> spans.add(InlineSpan.Text(m.groupValues[2], bold = true))
            m.groupValues[3].isNotEmpty() -> spans.add(InlineSpan.Text(m.groupValues[3], italic = true))
            m.groupValues[4].isNotEmpty() -> spans.add(InlineSpan.Text(m.groupValues[4], code = true))
            m.groupValues[5].isNotEmpty() -> spans.add(InlineSpan.Link(m.groupValues[5], m.groupValues[6]))
            else -> {
                val url = m.value.trimEnd { it in URL_TRAILING_CHARS }
                if (url.isEmpty()) {
                    spans.add(InlineSpan.Text(m.value))
                } else {
                    spans.add(InlineSpan.Link(url, url))
                    consumedEnd = m.range.first + url.length
                }
            }
        }
        last = consumedEnd
    }
    if (last < text.length) spans.add(InlineSpan.Text(text.substring(last)))
    return spans
}


private val SUPERSCRIPT = mapOf(
    '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
    '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹', '+' to '⁺', '-' to '⁻', 'n' to 'ⁿ',
)

private val SUBSCRIPT = mapOf(
    '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
    '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉', '+' to '₊', '-' to '₋', 'n' to 'ₙ',
)

private fun toScriptChars(text: String, map: Map<Char, Char>): String? {
    val sb = StringBuilder(text.length)
    for (c in text) {
        sb.append(map[c] ?: return null)
    }
    return sb.toString()
}

private fun replaceLatexFrac(text: String): String {
    val out = StringBuilder()
    var i = 0
    while (true) {
        val at = text.indexOf("\\frac", i)
        if (at < 0) {
            out.append(text.substring(i))
            return out.toString()
        }
        out.append(text, i, at)
        var p = at + 5
        fun readArg(): String? {
            if (p >= text.length) return null
            if (text[p] != '{') {
                return text[p].toString().also { p++ }
            }
            val start = ++p
            var depth = 0
            while (p < text.length) {
                when (text[p]) {
                    '{' -> depth++
                    '}' -> {
                        if (depth == 0) return text.substring(start, p)
                        depth--
                    }
                }
                p++
            }
            return null
        }
        val a = readArg()
        val b = if (a != null) readArg() else null
        if (a == null || b == null) {
            out.append("\\frac")
            i = at + 5
            continue
        }
        fun wrap(x: String) = if (x.length > 1 && !x.all { it.isLetterOrDigit() || it == '.' }) "($x)" else x
        out.append(wrap(a)).append('/').append(wrap(b))
        i = p
    }
}

internal fun prettifyLatex(raw: String): String {
    var s = raw.trim()
    s = s.replace(Regex("\\\\left|\\\\right|\\\\,|\\\\;|\\\\!|\\\\quad|\\\\qquad"), "")
    s = replaceLatexFrac(s)
    s = s.replace(Regex("\\\\sqrt\\{([^{}]*)\\}")) { m -> "√(${m.groupValues[1]})" }
    s = s.replace(Regex("\\^\\{?([-+0-9a-zA-Z]+)\\}?")) { m -> toScriptChars(m.groupValues[1], SUPERSCRIPT) ?: m.value }
    s = s.replace(Regex("_\\{?([-+0-9a-zA-Z]+)\\}?")) { m -> toScriptChars(m.groupValues[1], SUBSCRIPT) ?: m.value }
    listOf(
        "\\times" to "×", "\\cdot" to "·", "\\div" to "÷", "\\pm" to "±",
        "\\approx" to "≈", "\\equiv" to "≡", "\\propto" to "∝",
        "\\neq" to "≠", "\\leq" to "≤", "\\geq" to "≥", "\\le" to "≤", "\\ge" to "≥",
        "\\infty" to "∞", "\\sum" to "Σ", "\\prod" to "Π", "\\int" to "∫",
        "\\Delta" to "Δ", "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ", "\\delta" to "δ",
        "\\epsilon" to "ε", "\\theta" to "θ", "\\lambda" to "λ", "\\mu" to "μ", "\\pi" to "π",
        "\\rho" to "ρ", "\\sigma" to "σ", "\\phi" to "φ", "\\omega" to "ω", "\\circ" to "°",
        "\\%" to "%",
    ).forEach { (cmd, symbol) -> s = s.replace(cmd, symbol) }
    s = s.replace(Regex("\\\\(?:text|mathrm|mathbf|mathit)\\{([^{}]*)\\}")) { it.groupValues[1] }
    s = s.replace(Regex("\\\\[a-zA-Z]+"), " ")
    s = s.replace("{", "").replace("}", "")
    return s.replace(Regex("[ \\t]+"), " ").trim()
}


val LocalLinkColor = androidx.compose.runtime.staticCompositionLocalOf { Color.Unspecified }

sealed class TapTarget {
    data class Url(val url: String) : TapTarget()
    data class File(val path: String) : TapTarget()
}

data class LinkRange(val start: Int, val end: Int, val target: TapTarget)

fun linkRanges(spans: List<InlineSpan>): List<LinkRange> {
    val links = mutableListOf<LinkRange>()
    var offset = 0
    for (s in spans) {
        when (s) {
            is InlineSpan.Text -> offset += s.text.length
            is InlineSpan.Link -> {
                links.add(LinkRange(offset, offset + s.text.length, TapTarget.Url(s.url)))
                offset += s.text.length
            }
            is InlineSpan.File -> {
                val len = s.display.length + 2
                links.add(LinkRange(offset, offset + len, TapTarget.File(s.path)))
                offset += len
            }
        }
    }
    return links
}

@Composable
fun inlineStyled(spans: List<InlineSpan>): AnnotatedString {
    val linkColor = LocalLinkColor.current.takeIf { it != Color.Unspecified }
        ?: LocalContentColor.current
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    return remember(spans, linkColor, codeBg) {
        buildAnnotatedString {
            for (s in spans) {
                when (s) {
                    is InlineSpan.Text -> {
                        val style = SpanStyle(
                            fontWeight = if (s.bold) FontWeight.Bold else FontWeight.Normal,
                            fontStyle = if (s.italic) FontStyle.Italic else FontStyle.Normal,
                            background = if (s.code) codeBg else Color.Unspecified,
                        )
                        withStyle(style) { append(s.text) }
                    }
                    is InlineSpan.Link -> {
                        withStyle(
                            SpanStyle(
                                color = linkColor,
                                fontWeight = FontWeight.Medium,
                                textDecoration = TextDecoration.Underline,
                            ),
                        ) {
                            append(s.text)
                        }
                    }
                    is InlineSpan.File -> {
                        withStyle(
                            SpanStyle(
                                color = linkColor,
                                fontWeight = FontWeight.Medium,
                                background = linkColor.copy(alpha = 0.13f),
                            ),
                        ) {
                            append('「')
                            append(s.display)
                            append('」')
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LinkAwareText(
    text: AnnotatedString,
    links: List<LinkRange>,
    style: TextStyle,
    modifier: Modifier = Modifier,
    onLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    val context = LocalContext.current
    Text(
        text = text,
        style = style,
        modifier = modifier.pointerInput(links) {
            detectTapGestures { offset ->
                val res = layoutResult ?: return@detectTapGestures
                val idx = res.getOffsetForPosition(offset)
                when (val target = links.firstOrNull { idx >= it.start && idx < it.end }?.target) {
                    is TapTarget.Url -> openLink(context, target.url)
                    is TapTarget.File -> openFileFromBubble(context, target.path)
                    null -> Unit
                }
            }
        },
        onTextLayout = {
            layoutResult = it
            onLayout?.invoke(it)
        },
    )
}

private fun openLink(context: Context, url: String) {
    val target = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
    val host = runCatching { Uri.parse(target).host }.getOrNull().orEmpty()
    if (host == "127.0.0.1" || host == "localhost") {
        BrowserNav.pendingUrl = target
        return
    }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
    } catch (e: Exception) {
    }
}

private fun openFileFromBubble(context: Context, path: String) {
    val name = File(path).name
    when (openFileWithExternalApp(context, path)) {
        FileOpenResult.OPENED -> Unit
        FileOpenResult.NOT_FOUND -> Toast.makeText(
            context,
            context.getString(R.string.chat_file_ref_not_found, name),
            Toast.LENGTH_SHORT,
        ).show()
        FileOpenResult.NO_APP -> Toast.makeText(
            context,
            R.string.chat_file_ref_no_app,
            Toast.LENGTH_SHORT,
        ).show()
        FileOpenResult.FAILED -> Toast.makeText(
            context,
            context.getString(R.string.chat_file_ref_open_failed, name),
            Toast.LENGTH_SHORT,
        ).show()
    }
}

@Composable
fun MarkdownContent(
    text: String,
    modifier: Modifier = Modifier,
    preserveLineBreaks: Boolean = false,
) {
    val blocks = remember(text, preserveLineBreaks) { parseMarkdownCached(text, preserveLineBreaks) }
    MarkdownBlocks(blocks, modifier)
}

internal sealed class RichTextSegment {
    data class Text(val text: String) : RichTextSegment()
    data class Image(val url: String) : RichTextSegment()
}

private val RICH_TEXT_IMAGE_LINE = Regex("""^\s*!\[[^\]]*\]\((\S+)\)\s*$""")

internal fun splitRichTextSegments(text: String): List<RichTextSegment> {
    val segments = mutableListOf<RichTextSegment>()
    val textBuffer = StringBuilder()
    for (line in text.lines()) {
        val url = RICH_TEXT_IMAGE_LINE.find(line)?.groupValues?.get(1).orEmpty()
        if (url.startsWith("http://") || url.startsWith("https://")) {
            if (textBuffer.isNotBlank()) {
                segments.add(RichTextSegment.Text(textBuffer.toString().trim()))
                textBuffer.setLength(0)
            }
            segments.add(RichTextSegment.Image(url))
        } else {
            textBuffer.appendLine(line)
        }
    }
    if (textBuffer.isNotBlank()) {
        segments.add(RichTextSegment.Text(textBuffer.toString().trim()))
    }
    return segments
}

@Composable
internal fun RichTextSegmentsContent(
    segments: List<RichTextSegment>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        segments.forEach { segment ->
            when (segment) {
                is RichTextSegment.Text ->
                    MarkdownContent(segment.text, preserveLineBreaks = true)
                is RichTextSegment.Image -> AsyncImage(
                    model = segment.url,
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.FillWidth,
                )
            }
        }
    }
}

@Composable
fun AutoMarkdownContent(
    text: String,
    streaming: Boolean,
    modifier: Modifier = Modifier,
    fileRefs: FileRefResolver? = null,
) {
    val state = remember { StreamingParseState() }
    val blocks = if (streaming) state.blocks(text) else parseMarkdownCached(text)
    if (fileRefs != null) {
        CompositionLocalProvider(LocalFileRefResolver provides fileRefs) {
            MarkdownBlocks(blocks, modifier, streaming = streaming)
        }
    } else {
        MarkdownBlocks(blocks, modifier, streaming = streaming)
    }
}

private class StreamingParseState {
    private var lastText = ""
    private var cached: List<MarkdownBlock> = emptyList()
    private var scanPos = 0
    private var inFence = false
    private var inFormula = false
    private var lastBlank = -1
    private var stableEnd = 0
    private val stableBlocks = mutableListOf<MarkdownBlock>()

    fun blocks(text: String): List<MarkdownBlock> {
        if (text == lastText) return cached
        if (!text.startsWith(lastText)) reset()
        lastText = text
        scan(text)
        if (lastBlank > stableEnd) {
            stableBlocks.addAll(parseMarkdown(text.substring(stableEnd, lastBlank)))
            stableEnd = lastBlank
        }
        cached = if (stableEnd >= text.length) stableBlocks.toList()
        else stableBlocks + parseMarkdown(text.substring(stableEnd))
        return cached
    }

    private fun reset() {
        scanPos = 0
        inFence = false
        inFormula = false
        lastBlank = -1
        stableEnd = 0
        stableBlocks.clear()
        lastText = ""
        cached = emptyList()
    }

    private fun scan(text: String) {
        var pos = scanPos
        val n = text.length
        while (pos < n) {
            val eol = text.indexOf('\n', pos)
            val lineEnd = if (eol < 0) n else eol
            val line = text.substring(pos, lineEnd).trim()
            when {
                line.startsWith("```") -> inFence = !inFence
                inFence -> {}
                line.startsWith("$$") -> {
                    if (!(line.length >= 4 && line.endsWith("$$"))) inFormula = !inFormula
                }
                inFormula && line.endsWith("$$") -> inFormula = false
                inFormula -> {}
                line.isEmpty() -> lastBlank = pos
            }
            pos = if (eol < 0) n else eol + 1
        }
        scanPos = n
    }
}


private const val TAIL_ANIM_MAX_CHARS = 96
private const val TAIL_CHAR_DUR_NS = 340_000_000L
private const val TAIL_CHAR_BREATH_NS = 520_000_000L
private const val TAIL_STAGGER_MIN_NS = 8_000_000L
private const val TAIL_STAGGER_MAX_NS = 36_000_000L
private const val TAIL_STAGGER_DEFAULT_NS = 16_000_000L

private val TAIL_BREATH_CHARS = "，。、；：！？…,.!?;:"

private fun tailDurNs(ch: Char): Long = if (ch in TAIL_BREATH_CHARS) TAIL_CHAR_BREATH_NS else TAIL_CHAR_DUR_NS

private class TailTextAnim {
    var active = mutableStateOf(false)
    private var prevPlain = ""
    private var windowStart = 0
    private var arrivals = LongArray(0)
    private var lastFlushNs = 0L

    fun update(plain: String, allowNew: Boolean) {
        if (plain == prevPlain) return
        if (!allowNew) {
            if (active.value) {
                prevPlain = plain
            } else {
                prevPlain = plain
                windowStart = plain.length
                arrivals = LongArray(0)
                active.value = false
            }
            return
        }
        val now = System.nanoTime()
        val prev = prevPlain
        when {
            plain.startsWith(prev) -> {
                val fresh = plain.length - prev.length
                prevPlain = plain
                if (fresh > 0) {
                    val interval = if (lastFlushNs == 0L) TAIL_STAGGER_DEFAULT_NS else now - lastFlushNs
                    lastFlushNs = now
                    trimSettled(now, plain)
                    val capStart = plain.length - TAIL_ANIM_MAX_CHARS
                    if (capStart > windowStart) trimTo(capStart)
                    val expected = (prev.length - windowStart).coerceAtLeast(0)
                    if (arrivals.size != expected) {
                        settle()
                    } else {
                        val from = maxOf(prev.length, windowStart)
                        val batch = plain.length - from
                        if (batch > 0) {
                            val stagger = (interval / batch).coerceIn(TAIL_STAGGER_MIN_NS, TAIL_STAGGER_MAX_NS)
                            var i = from
                            while (i < plain.length) {
                                arrivals += now + (i - from) * stagger
                                i++
                            }
                            if (arrivals.isNotEmpty()) active.value = true
                        }
                    }
                }
            }
            prev.startsWith(plain) -> {
                prevPlain = plain
                if (windowStart >= plain.length) {
                    windowStart = plain.length
                    arrivals = LongArray(0)
                } else if (arrivals.size > plain.length - windowStart) {
                    arrivals = arrivals.copyOf(plain.length - windowStart)
                }
            }
            else -> {
                prevPlain = plain
                settle()
            }
        }
    }

    fun pendingAt(now: Long, plain: String): Boolean {
        var k = 0
        while (k < arrivals.size) {
            val i = windowStart + k
            if (i >= plain.length) break
            if (now < arrivals[k] + tailDurNs(plain[i])) return true
            k++
        }
        return false
    }

    fun animatingSpan(t: Long, plain: String): IntRange? {
        var first = -1
        var last = -1
        var k = 0
        while (k < arrivals.size) {
            val i = windowStart + k
            if (i >= plain.length) break
            val ch = plain[i]
            val len = when {
                ch.isHighSurrogate() && i + 1 < plain.length && plain[i + 1].isLowSurrogate() -> 2
                ch.isLowSurrogate() -> 0
                else -> 1
            }
            if (len > 0 && alphaAt(k, ch, t) < 1f) {
                if (first < 0) first = i
                last = i + len - 1
            }
            k += maxOf(len, 1)
        }
        return if (first < 0) null else first..last
    }

    fun alphaAtChar(index: Int, t: Long, plain: String): Float {
        val k = index - windowStart
        if (k !in arrivals.indices) return 1f
        return alphaAt(k, plain[index], t)
    }

    private fun alphaAt(k: Int, ch: Char, t: Long): Float {
        if (k !in arrivals.indices) return 1f
        val f = (t - arrivals[k]).toDouble() / tailDurNs(ch)
        if (f <= 0.0) return 0f
        if (f >= 1.0) return 1f
        return (1.0 - (1.0 - f) * (1.0 - f)).toFloat()
    }

    private fun trimSettled(now: Long, plain: String) {
        var drop = 0
        val size = arrivals.size
        while (drop < size) {
            val idx = windowStart + drop
            if (idx >= plain.length) break
            if (now < arrivals[drop] + tailDurNs(plain[idx])) break
            drop++
        }
        if (drop > 0) trimTo(windowStart + drop)
    }

    private fun trimTo(ws: Int) {
        val drop = (ws - windowStart).coerceIn(0, arrivals.size)
        arrivals = arrivals.copyOfRange(drop, arrivals.size)
        windowStart = ws
    }

    private fun settle() {
        windowStart = prevPlain.length
        arrivals = LongArray(0)
        active.value = false
    }
}

private const val CURSOR_FADE_NS = 160_000_000L

private fun DrawScope.drawTailFadeMask(
    layout: TextLayoutResult,
    holder: TailTextAnim,
    plain: String,
    t: Long,
) {
    val span = holder.animatingSpan(t, plain) ?: return
    var line = layout.getLineForOffset(span.first)
    var stops = ArrayList<Pair<Float, Color>>(32)
    fun flush() {
        if (stops.size < 2) return
        val startX = stops.first().first
        val endX = stops.last().first
        if (endX - startX < 0.5f) return
        drawRect(
            brush = Brush.horizontalGradient(
                *stops.map { ((it.first - startX) / (endX - startX)) to it.second }.toTypedArray(),
                startX = startX,
                endX = endX,
            ),
            topLeft = Offset(startX, layout.getLineTop(line)),
            size = Size(endX - startX, layout.getLineBottom(line) - layout.getLineTop(line)),
            blendMode = BlendMode.DstIn,
        )
    }
    var i = span.first
    while (i <= span.last) {
        val ch = plain[i]
        if (ch.isLowSurrogate()) {
            i++
            continue
        }
        val len = if (ch.isHighSurrogate() && i + 1 < plain.length && plain[i + 1].isLowSurrogate()) 2 else 1
        val l = layout.getLineForOffset(i)
        if (l != line) {
            flush()
            stops = ArrayList(32)
            line = l
        }
        val box = layout.getBoundingBox(i)
        val c = Color.Black.copy(alpha = holder.alphaAtChar(i, t, plain))
        stops.add(box.left to c)
        stops.add(box.right to c)
        i += len
    }
    flush()
}

private fun DrawScope.drawStreamCursor(
    layout: TextLayoutResult,
    textLength: Int,
    color: Color,
    alpha: Float,
) {
    if (alpha <= 0.01f || layout.lineCount == 0) return
    val line = layout.lineCount - 1
    val end = layout.getLineEnd(line).coerceAtMost(textLength)
    val lineTop = layout.getLineTop(line)
    val lineH = layout.getLineBottom(line) - lineTop
    if (lineH <= 0f) return
    val w = 2.dp.toPx()
    val cursorH = lineH * 0.72f
    drawRoundRect(
        color = color.copy(alpha = alpha),
        topLeft = Offset(layout.getHorizontalPosition(end, usePrimaryDirection = true) + 1.5.dp.toPx(), lineTop + (lineH - cursorH) / 2f),
        size = Size(w, cursorH),
        cornerRadius = CornerRadius(w / 2f),
    )
}

@Composable
internal fun StreamingTailText(
    spans: List<InlineSpan>,
    style: TextStyle,
    modifier: Modifier = Modifier,
    cursor: Boolean = false,
    animated: Boolean = true,
) {
    val holder = remember { TailTextAnim() }
    val fileRefs = LocalFileRefResolver.current
    val resolvedSpans = remember(spans, fileRefs) { resolveFileSpans(spans, fileRefs) }
    val styled = inlineStyled(resolvedSpans)
    val plain = styled.text
    val animMode = AppAnim.mode
    holder.update(plain, animated && animMode != UiAnimMode.OFF)
    val frameNanos = remember { mutableLongStateOf(System.nanoTime()) }
    LaunchedEffect(plain) {
        if (!holder.active.value) return@LaunchedEffect
        while (true) {
            var pending = false
            withFrameNanos { nanos ->
                frameNanos.longValue = nanos
                pending = holder.pendingAt(nanos, plain)
            }
            if (!pending) {
                holder.active.value = false
                break
            }
        }
    }
    var cursorOn by remember { mutableStateOf(true) }
    val cursorPhaseAt = remember { mutableLongStateOf(System.nanoTime() - CURSOR_FADE_NS) }
    val blinkCursor = cursor && animMode != UiAnimMode.OFF
    if (blinkCursor) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(560)
                cursorOn = !cursorOn
                cursorPhaseAt.longValue = System.nanoTime()
            }
        }
    }
    val cursorColor = MaterialTheme.colorScheme.primary
    val layoutState = remember { mutableStateOf<TextLayoutResult?>(null) }
    LinkAwareText(
        styled,
        remember(resolvedSpans) { linkRanges(resolvedSpans) },
        style,
        modifier
            .graphicsLayer {
                compositingStrategy = if (holder.active.value) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
            }
            .drawWithContent {
                drawContent()
                val layout = layoutState.value ?: return@drawWithContent
                if (layout.layoutInput.text.length != plain.length) return@drawWithContent
                if (holder.active.value) drawTailFadeMask(layout, holder, plain, frameNanos.longValue)
                if (cursor) {
                    if (!blinkCursor) {
                        drawStreamCursor(layout, plain.length, cursorColor, 1f)
                    } else {
                        val target = if (cursorOn) 1f else 0f
                        val f = ((System.nanoTime() - cursorPhaseAt.longValue).toDouble() / CURSOR_FADE_NS)
                            .coerceIn(0.0, 1.0)
                        val eased = (1.0 - (1.0 - f) * (1.0 - f)).toFloat()
                        val from = 1f - target
                        drawStreamCursor(layout, plain.length, cursorColor, from + (target - from) * eased)
                    }
                }
            },
        onLayout = { layoutState.value = it },
    )
}

@Composable
private fun MarkdownBlocks(
    blocks: List<MarkdownBlock>,
    modifier: Modifier = Modifier,
    streaming: Boolean = false,
) {
    val lastIndex = blocks.lastIndex
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEachIndexed { index, block ->
            val isTail = streaming && index == lastIndex
            when (block) {
                is MarkdownBlock.Heading -> MarkdownHeading(block, streaming, isTail)
                is MarkdownBlock.Paragraph -> {
                    val spans = remember(block) { block.spans }
                    StreamingTailText(
                        spans,
                        MaterialTheme.typography.bodyLarge,
                        cursor = isTail,
                        animated = streaming,
                    )
                }
                is MarkdownBlock.CodeBlock -> MarkdownCodeBlock(
                    b = block,
                    skipHighlight = streaming && isTail,
                )
                is MarkdownBlock.ListBlock -> MarkdownList(block, streaming, isTail)
                is MarkdownBlock.Quote -> MarkdownQuote(block.text, streaming, isTail)
                is MarkdownBlock.Table -> MarkdownTable(block)
                is MarkdownBlock.Formula -> MarkdownFormula(block)
            }
        }
    }
}

@Composable
private fun MarkdownFormula(b: MarkdownBlock.Formula) {
    val pretty = remember(b.raw) { prettifyLatex(b.raw) }
    val shapeOf = LocalShapeOf.current
    val hairline = LocalHairlineOf.current()
    Surface(
        shape = shapeOf(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(hairline, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            pretty,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun MarkdownHeading(
    h: MarkdownBlock.Heading,
    streaming: Boolean = false,
    cursor: Boolean = false,
) {
    val style = when (h.level) {
        1 -> MaterialTheme.typography.titleLarge
        2 -> MaterialTheme.typography.titleMedium
        else -> MaterialTheme.typography.titleSmall
    }
    val spans = remember(h) { parseInline(h.text) }
    val bodyStyle = style.copy(fontWeight = FontWeight.Bold)
    Column {
        if (h.level > 1) Spacer(Modifier.height(2.dp))
        StreamingTailText(spans, bodyStyle, cursor = cursor, animated = streaming)
    }
}


private val CodeBlockBg = Color(0xFF0E1626)
private val CodeBlockHeader = Color(0xFF16203A)
private val CodeBlockBorder = Color(0xFF23304C)
private val CodeBlockAccent = Color(0xFF7CB3FF)
private val CodeBlockMuted = Color(0xFF94A3B8)
private val CodeBlockText = Color(0xFFDCE6F5)

private const val CODE_AUTO_FOLD_LINES = 40

@Composable
private fun MarkdownCodeBlock(
    b: MarkdownBlock.CodeBlock,
    skipHighlight: Boolean = false,
) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    val lineCount = remember(b.code) { b.code.count { it == '\n' } + 1 }
    var folded by remember(b.code) { mutableStateOf(lineCount > CODE_AUTO_FOLD_LINES) }
    val langLabel = b.lang?.takeIf { it.isNotBlank() }?.trim() ?: "plain"
    val lineNumbers = remember(lineCount) { (1..lineCount).joinToString("\n") }
    val lineNumberStyle = MaterialTheme.typography.bodySmall.copy(
        fontFamily = FontFamily.Monospace,
        color = CodeBlockMuted.copy(alpha = 0.75f),
        lineHeight = 20.sp,
    )
    val codeTextStyle = MaterialTheme.typography.bodySmall.copy(
        fontFamily = FontFamily.Monospace,
        color = CodeBlockText,
        lineHeight = 20.sp,
        fontSize = 13.sp,
    )
    val shapeOf = LocalShapeOf.current
    val hairline = LocalHairlineOf.current()

    Surface(
        shape = shapeOf(14.dp),
        color = CodeBlockBg,
        border = BorderStroke(hairline, CodeBlockBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(CodeBlockHeader)
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    langLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = CodeBlockAccent,
                    modifier = Modifier
                        .background(CodeBlockAccent.copy(alpha = 0.14f), shapeOf(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
                Spacer(Modifier.weight(1f))
                if (lineCount > 1) {
                    Text(
                        stringResource(R.string.md_code_lines, lineCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = CodeBlockMuted,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(b.code))
                        copied = true
                        scope.launch {
                            delay(1500)
                            copied = false
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    if (copied) {
                        Icon(
                            rememberVectorPainter(Icons.Filled.Check),
                            null,
                            modifier = Modifier.size(14.dp),
                            tint = CodeBlockAccent,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        if (copied) stringResource(R.string.chat_copied) else stringResource(R.string.chat_copy),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (copied) CodeBlockAccent else CodeBlockMuted,
                    )
                }
                if (lineCount > 3) {
                    IconButton(
                        onClick = { folded = !folded },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            if (folded) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                            if (folded) {
                                stringResource(R.string.md_code_expand_block)
                            } else {
                                stringResource(R.string.md_code_collapse_block)
                            },
                            modifier = Modifier.size(18.dp),
                            tint = CodeBlockMuted,
                        )
                    }
                }
            }
            HorizontalDivider(color = CodeBlockBorder)
            if (folded) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { folded = false }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.md_code_expand_hint, lineCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = CodeBlockMuted,
                    )
                }
            } else {
                val highlighted = remember(b.code, b.lang, folded, skipHighlight) {
                    if (folded || skipHighlight) null else CodeHighlighter.highlight(b.code, b.lang)
                }
                Box(Modifier.horizontalScroll(rememberScrollState())) {
                    Row {
                        Text(
                            text = lineNumbers,
                            style = lineNumberStyle,
                            softWrap = false,
                            modifier = Modifier.padding(top = 12.dp, bottom = 12.dp, start = 12.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = highlighted ?: AnnotatedString(b.code),
                            style = codeTextStyle,
                            softWrap = false,
                            modifier = Modifier.padding(end = 14.dp, top = 12.dp, bottom = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownList(
    b: MarkdownBlock.ListBlock,
    streaming: Boolean = false,
    cursor: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        b.items.forEachIndexed { index, item ->
            Row(Modifier.fillMaxWidth()) {
                Text(
                    if (b.ordered) "${index + 1}." else "•",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.widthIn(min = 18.dp),
                )
                Spacer(Modifier.width(6.dp))
                val spans = remember(item) { parseInline(item) }
                StreamingTailText(
                    spans,
                    MaterialTheme.typography.bodyLarge,
                    cursor = cursor && index == b.items.lastIndex,
                    animated = streaming,
                )
            }
        }
    }
}

@Composable
private fun MarkdownQuote(
    text: String,
    streaming: Boolean = false,
    cursor: Boolean = false,
) {
    val shapeOf = LocalShapeOf.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, shapeOf(10.dp))
            .padding(vertical = 8.dp, horizontal = 10.dp),
    ) {
        Spacer(Modifier.width(10.dp))
        val spans = remember(text) { parseInline(text) }
        val bodyStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val barModifier = Modifier.drawQuoteBar(MaterialTheme.colorScheme.primary)
        StreamingTailText(spans, bodyStyle, barModifier, cursor = cursor, animated = streaming)
    }
}

private fun Modifier.drawQuoteBar(barColor: Color): Modifier = drawBehind {
    drawRoundRect(
        color = barColor,
        topLeft = Offset(-13.dp.toPx(), 0f),
        size = Size(3.dp.toPx(), size.height),
        cornerRadius = CornerRadius(2.dp.toPx()),
    )
}

@Composable
private fun MarkdownInlineText(
    spans: List<InlineSpan>,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val fileRefs = LocalFileRefResolver.current
    val resolved = remember(spans, fileRefs) { resolveFileSpans(spans, fileRefs) }
    LinkAwareText(
        text = inlineStyled(resolved),
        links = remember(resolved) { linkRanges(resolved) },
        style = style,
        modifier = modifier,
    )
}

private const val TABLE_MAX_ROWS = 30

@Composable
private fun MarkdownTable(t: MarkdownBlock.Table) {
    var expanded by remember(t) { mutableStateOf(t.rows.size <= TABLE_MAX_ROWS) }
    val shownRows = if (expanded) t.rows else t.rows.take(12)
    val shapeOf = LocalShapeOf.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, shapeOf(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row {
            t.headers.forEach { h ->
                val spans = remember(h) { parseInline(h) }
                MarkdownInlineText(
                    spans,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
        shownRows.forEachIndexed { index, row ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
            Row(Modifier.padding(vertical = 5.dp)) {
                row.forEach { cell ->
                    val spans = remember(cell) { parseInline(cell) }
                    MarkdownInlineText(
                        spans,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp),
                    )
                }
            }
        }
        if (t.rows.size > TABLE_MAX_ROWS) {
            TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
                Text(
                    if (expanded) {
                        stringResource(R.string.md_table_collapse)
                    } else {
                        stringResource(R.string.md_table_expand_all, t.rows.size)
                    },
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
