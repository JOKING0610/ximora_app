package com.joking.jstudio_app.ui

import android.os.Environment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.joking.jstudio_app.util.DownloadCenter
import java.io.File

internal data class FileCandidate(val start: Int, val end: Int, val raw: String)

private const val FILE_EXTS =
    "markdown|properties|dockerfile|gitignore|gradle|svelte|woff2|sqlite|jsonl|scss|sass|less|" +
        "tsx|jsx|mjs|cjs|heic|opus|woff|flac|webp|jpeg|m4a|tgz|bz2|" +
        "kts|kt|java|json|xml|html|htm|css|js|ts|vue|py|pyc|rb|go|rs|cc|cpp|cxx|h|hpp|cs|swift|dart|" +
        "lua|php|sh|bash|zsh|bat|cmd|ps1|apk|aab|jar|aar|dex|pdf|doc|docx|xls|xlsx|ppt|pptx|csv|tsv|" +
        "png|jpg|gif|bmp|svg|ico|mp3|wav|ogg|aac|mp4|mov|mkv|avi|webm|zip|rar|7z|tar|gz|yaml|yml|" +
        "toml|ini|conf|cfg|txt|text|log|md|sql|db|epub|ttf|otf|proto|lock|env|c"

private const val PATH_SEG = """[\p{L}\p{N}_.@+\-~]+"""

private val ABS_FILE_RE = Regex(
    """(?<![A-Za-z0-9_.@/\\-])(?:file://)?/(?:storage|sdcard|mnt|data|system|vendor|proc|etc|root|opt|var|tmp|home|Users)(?:/$PATH_SEG)+/?""",
)

private val REL_FILE_RE = Regex(
    """(?<![A-Za-z0-9_.@/\\-])(?:\./)?$PATH_SEG(?:/$PATH_SEG)+\.[A-Za-z][A-Za-z0-9]{0,7}(?![\p{L}\p{N}_])""",
)

private val BARE_FILE_RE = Regex(
    """(?<![A-Za-z0-9_.@/\\-])$PATH_SEG(?:\.[\p{L}\p{N}_@\-~]+)*\.(?:$FILE_EXTS)(?![\p{L}\p{N}_])""",
    RegexOption.IGNORE_CASE,
)

private val DOMAIN_LIKE = Regex("""^[A-Za-z0-9-]+(\.[A-Za-z]{2,})+$""")

private const val TRAILING_TRIM = ".,;:!?)]}\"'\u3002\uff0c\u3001\uff1b\uff1a\uff01\uff1f\u3001\u300d\u300f\u201d\u2019"

private fun trimCandidateEnd(text: String, end: Int): Int {
    var e = end
    while (e > 0 && text[e - 1] in TRAILING_TRIM) e--
    return e
}

internal fun scanFileCandidates(text: String): List<FileCandidate> {
    if (text.isEmpty()) return emptyList()
    val out = ArrayList<FileCandidate>()

    fun overlaps(start: Int, end: Int) = out.any { start < it.end && end > it.start }

    fun collect(re: Regex, skipDomain: Boolean = false) {
        for (m in re.findAll(text)) {
            val start = m.range.first
            val end = trimCandidateEnd(text, m.range.last + 1)
            if (end <= start) continue
            if (skipDomain) {
                val firstSeg = text.substring(start, end).removePrefix("./").substringBefore('/')
                if (DOMAIN_LIKE.matches(firstSeg)) continue
            }
            if (overlaps(start, end)) continue
            out.add(FileCandidate(start, end, text.substring(start, end)))
        }
    }

    collect(ABS_FILE_RE)
    collect(REL_FILE_RE, skipDomain = true)
    collect(BARE_FILE_RE)
    out.sortBy { it.start }
    return out
}

@Suppress("DEPRECATION")
internal fun defaultDeviceRoot(): String = Environment.getExternalStorageDirectory().absolutePath

internal fun expandDevicePath(raw: String, deviceRoot: String): String {
    var p = raw.trim().replace('\\', '/')
    if (p.startsWith("file://")) p = p.removePrefix("file://")
    val root = deviceRoot.trimEnd('/')
    return when {
        p == "/sdcard" || p == "/mnt/sdcard" || p == "/storage/self/primary" -> root
        p.startsWith("/sdcard/") -> root + p.removePrefix("/sdcard")
        p.startsWith("/mnt/sdcard/") -> root + p.removePrefix("/mnt/sdcard")
        p.startsWith("/storage/self/primary/") -> root + p.removePrefix("/storage/self/primary")
        else -> p
    }
}

class FileRefResolver internal constructor(
    private val searchRoots: List<File>,
    private val deviceRoot: String,
) {
    private val positive = HashMap<String, File>()

    fun resolve(raw: String): File? {
        if (raw.isBlank()) return null
        val expanded = expandDevicePath(raw, deviceRoot)
        if (expanded.isEmpty()) return null
        val direct = File(expanded)
        if (direct.isAbsolute) return direct.takeIf { it.isFile }
        positive[raw]?.let { if (it.isFile) return it }
        val rel = expanded.removePrefix("./")
        if (rel.isEmpty() || rel == ".." || rel.startsWith("../") || rel.split('/').any { it == ".." }) return null
        for (root in searchRoots) {
            val f = File(root, rel)
            if (f.isFile) {
                positive[raw] = f
                return f
            }
        }
        return null
    }
}

internal val LocalFileRefResolver = staticCompositionLocalOf<FileRefResolver?> { null }

@Composable
internal fun rememberFileRefResolver(workspacePath: String?, revision: Any? = null): FileRefResolver {
    val context = LocalContext.current
    return remember(context, workspacePath, revision) {
        val root = defaultDeviceRoot()
        val roots = buildList {
            workspacePath?.takeIf { it.isNotBlank() }?.let { add(File(it)) }
            runCatching { add(DownloadCenter.defaultDir()) }
            add(File(root))
            context.getExternalFilesDir(null)?.let { add(it) }
        }.distinct()
        FileRefResolver(roots, root)
    }
}


private data class ResolvedHit(val start: Int, val end: Int, val display: String, val path: String)

internal fun resolveFileSpans(spans: List<InlineSpan>, resolver: FileRefResolver?): List<InlineSpan> {
    if (resolver == null) return spans
    var changed = false
    val out = ArrayList<InlineSpan>(spans.size)
    for (s in spans) {
        when (s) {
            is InlineSpan.File -> out.add(s)
            is InlineSpan.Link -> {
                val path = if (isExternalUrl(s.url)) null else resolveWholePath(s.url, resolver)
                if (path != null) {
                    changed = true
                    out.add(InlineSpan.File(path, s.text.ifBlank { s.url }))
                } else {
                    out.add(s)
                }
            }
            is InlineSpan.Text -> {
                if (s.code) {
                    val path = resolveWholePath(s.text, resolver)
                    if (path != null) {
                        changed = true
                        out.add(InlineSpan.File(path, s.text))
                    } else {
                        out.add(s)
                    }
                } else {
                    val parts = splitTextSpan(s, resolver)
                    if (parts == null) {
                        out.add(s)
                    } else {
                        changed = true
                        out.addAll(parts)
                    }
                }
            }
        }
    }
    return if (changed) out else spans
}

private fun isExternalUrl(url: String): Boolean {
    val u = url.trim().lowercase()
    return u.startsWith("http://") || u.startsWith("https://") || u.startsWith("www.") ||
        u.startsWith("mailto:") || u.startsWith("tel:") || u.startsWith("intent:") ||
        u.startsWith("javascript:") || u.startsWith("#") || u.startsWith("//")
}

private fun resolveWholePath(raw: String, resolver: FileRefResolver): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
    val c = scanFileCandidates(trimmed).singleOrNull() ?: return null
    if (c.start != 0 || c.end != trimmed.length) return null
    return resolver.resolve(c.raw)?.absolutePath
}

private fun splitTextSpan(span: InlineSpan.Text, resolver: FileRefResolver): List<InlineSpan>? {
    val text = span.text
    val cands = scanFileCandidates(text)
    if (cands.isEmpty()) return null
    var out: MutableList<InlineSpan>? = null
    var last = 0
    for (c in cands) {
        val hit = resolveDisplayedCandidate(text, c, resolver) ?: continue
        if (hit.start < last) continue
        if (out == null) out = ArrayList()
        if (hit.start > last) {
            out.add(InlineSpan.Text(text.substring(last, hit.start), bold = span.bold, italic = span.italic))
        }
        out.add(InlineSpan.File(hit.path, hit.display))
        last = hit.end
    }
    if (out == null) return null
    if (last < text.length) {
        out.add(InlineSpan.Text(text.substring(last), bold = span.bold, italic = span.italic))
    }
    return out
}

private fun resolveDisplayedCandidate(text: String, c: FileCandidate, resolver: FileRefResolver): ResolvedHit? {
    val direct = text.substring(c.start, c.end)
    resolver.resolve(direct)?.let { return ResolvedHit(c.start, c.end, direct, it.absolutePath) }
    var trimmedEnd = c.end
    while (trimmedEnd > c.start && text[trimmedEnd - 1].code > 127 && !text[trimmedEnd - 1].isWhitespace()) {
        trimmedEnd--
        if (trimmedEnd <= c.start) break
        val sub = text.substring(c.start, trimmedEnd)
        resolver.resolve(sub)?.let { return ResolvedHit(c.start, trimmedEnd, sub, it.absolutePath) }
    }
    var i = c.start
    while (i < c.end) {
        val ch = text[i]
        if (ch.code < 128 && (ch.isLetterOrDigit() || ch == '_' || ch == '/')) {
            if (i > c.start && text[i - 1].code > 127) {
                val sub = text.substring(i, c.end)
                resolver.resolve(sub)?.let { return ResolvedHit(i, c.end, sub, it.absolutePath) }
            }
            break
        }
        i++
    }
    return null
}
