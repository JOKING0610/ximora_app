package com.joking.jstudio_app.agent.tools

import android.content.Context
import android.util.Base64
import com.joking.jstudio_app.agent.ImageCapableTool
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.data.SessionRepository
import com.joking.jstudio_app.ui.attachmentFileDir
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.nio.charset.Charset


const val READ_FILE_BATCH_CHARS = 6000

const val MIN_READ_CHARS = 500
const val MAX_READ_CHARS = 100_000

private const val SEARCH_BUDGET_CHARS = 8000

private const val SEARCH_LINE_CHARS = 200


internal sealed interface FileTargetResult {
    data class Found(val att: StoredAttachmentView, val file: File, val kind: FileKind) : FileTargetResult
    data class Failed(val message: String) : FileTargetResult
}

internal suspend fun locateFileTarget(
    appContext: Context,
    sessionId: String?,
    name: String,
    index: Int,
): FileTargetResult {
    if (sessionId == null) return FileTargetResult.Failed("当前环境不支持访问文件。")
    val attachments = SessionRepository.getInstance(appContext)
        .loadMessages(sessionId)
        .filter { it.role == "user" }
        .flatMap { decodeStoredAttachments(it.attachments) }
        .asReversed()
    if (attachments.isEmpty()) return FileTargetResult.Failed("当前会话里没有找到用户发送过的文件。")
    val picked = if (name.isNotEmpty()) {
        attachments.firstOrNull { it.name.contains(name, ignoreCase = true) }
            ?: return FileTargetResult.Failed("没有找到与「$name」匹配的附件。" + describeAttachmentList(attachments))
    } else {
        attachments.getOrNull(index.coerceAtLeast(1) - 1)
            ?: return FileTargetResult.Failed("附件序号超出范围。" + describeAttachmentList(attachments))
    }
    val path = picked.localPath?.takeIf { it.isNotBlank() }
        ?: return FileTargetResult.Failed("「${picked.name}」没有可读取的文件副本（可能发送于旧版本）。")
    val file = File(path)
    if (!file.isFile || file.parentFile != attachmentFileDir(appContext)) {
        return FileTargetResult.Failed("「${picked.name}」的文件副本已不存在，无法读取。")
    }
    return FileTargetResult.Found(picked, file, FileKindProbe.of(file))
}

internal fun locateFileTargetByPath(appContext: Context, rawPath: String): FileTargetResult {
    val raw = rawPath.trim()
    if (raw.isEmpty()) return FileTargetResult.Failed("缺少文件路径（path）。")
    val file = File(raw)
    if (!file.isFile) return FileTargetResult.Failed("路径不存在或不是文件：$raw")
    val dirCanonical = runCatching { attachmentFileDir(appContext).canonicalFile }.getOrNull()
        ?: return FileTargetResult.Failed("附件目录不可用，无法读取文件。")
    val canonical = runCatching { file.canonicalFile }.getOrNull()
        ?: return FileTargetResult.Failed("无法解析文件路径：$raw")
    if (canonical.parentFile != dirCanonical) {
        return FileTargetResult.Failed(
            "只能读取用户上传文件的路径（该路径不在会话附件目录内，不可访问）。" +
                "需要导入其他位置的文件时，先用 copy_file 征得用户批准复制到工作区，" +
                "再用 read_workspace_file 读取。",
        )
    }
    val att = StoredAttachmentView(
        kind = "file",
        name = canonical.name,
        mime = "",
        localPath = canonical.absolutePath,
        size = canonical.length(),
    )
    return FileTargetResult.Found(att, canonical, FileKindProbe.of(canonical))
}

internal fun describeAttachmentList(list: List<StoredAttachmentView>): String =
    buildString {
        append("\n当前会话的附件（最近优先）：")
        list.take(MAX_LISTED_ATTACHMENTS).forEachIndexed { i, a ->
            append("\n${i + 1}) ").append(a.name).append(if (a.localPath.isNullOrBlank()) "（无可读副本）" else "")
        }
        if (list.size > MAX_LISTED_ATTACHMENTS) append("\n…共 ${list.size} 个附件")
    }

internal data class FileTarget(val att: StoredAttachmentView, val file: File, val kind: FileKind)

internal fun toFileTarget(appContext: Context, att: StoredAttachmentView): FileTarget? {
    val path = att.localPath?.takeIf { it.isNotBlank() } ?: return null
    val file = File(path)
    if (!file.isFile || file.parentFile != attachmentFileDir(appContext)) return null
    return FileTarget(att, file, FileKindProbe.of(file))
}

internal suspend fun sessionAttachments(appContext: Context, sessionId: String?): List<StoredAttachmentView> {
    if (sessionId == null) return emptyList()
    return SessionRepository.getInstance(appContext)
        .loadMessages(sessionId)
        .filter { it.role == "user" }
        .flatMap { decodeStoredAttachments(it.attachments) }
        .asReversed()
}

internal fun attachmentKindLabel(att: StoredAttachmentView, kind: FileKind?): String = when {
    att.kind == "image" -> "图片"
    kind == null -> if (att.localPath.isNullOrBlank()) "无副本" else "副本缺失"
    kind == FileKind.Text && isCodeFile(att.name) -> "代码"
    kind == FileKind.Text && fileExtension(att.name) in setOf("csv", "tsv") -> "CSV/TSV"
    else -> kind.label
}

internal suspend fun attachmentCatalog(appContext: Context, sessionId: String?): String {
    val attachments = sessionAttachments(appContext, sessionId)
    if (attachments.isEmpty()) return "当前会话里用户还没有发送过任何文件。"
    return buildString {
        appendLine("【会话附件清单（最近优先，共 ${attachments.size} 个）】")
        attachments.take(MAX_LISTED_ATTACHMENTS).forEachIndexed { i, a ->
            val t = toFileTarget(appContext, a)
            val sizeKb = ((t?.file?.length() ?: a.size).let { if (it <= 0) 0 else it / 1024 })
            appendLine("${i + 1}) ${a.name} — ${attachmentKindLabel(a, t?.kind)}，约 ${sizeKb}KB")
        }
        if (attachments.size > MAX_LISTED_ATTACHMENTS) appendLine("…另有 ${attachments.size - MAX_LISTED_ATTACHMENTS} 个更早的附件")
        append("下一步：用 file_info / search_file / read_file 的 name（文件名关键词）或 index=序号 定位单个文件再深入；")
        append("要跨全部文件找某个词，用 search_file 且省略 name/index。")
    }
}


internal fun sliceTextBatch(
    text: String,
    offset: Int,
    batchChars: Int = READ_FILE_BATCH_CHARS,
): ReadChars? {
    val size = batchChars.coerceAtLeast(1)
    val start = (offset - 1).toLong() * size
    if (start >= text.length) return null
    val end = minOf(start + size, text.length.toLong()).toInt()
    return ReadChars(text.substring(start.toInt(), end), end < text.length)
}

internal fun textLineRange(text: String, charStart: Long, batchText: String): Pair<Long, Long>? {
    if (batchText.isEmpty() || charStart >= text.length) return null
    val startLine = 1L + countLineTerminators(text.substring(0, charStart.toInt()))
    val terminators = countLineTerminators(batchText)
    val endLine = if (batchText.endsWith("\n") || batchText.endsWith("\r")) {
        startLine + terminators - 1
    } else {
        startLine + terminators
    }
    return startLine to endLine.coerceAtLeast(startLine)
}

internal data class FileStats(val chars: Long, val lines: Long, val charset: Charset, val binary: Boolean)

internal fun lineFlowFor(
    ctx: ToolContext,
    name: String,
    file: File,
    kind: FileKind,
    mime: String = "",
): Pair<Flow<LineAt>, String?> {
    if (kind == FileKind.Pdf) {
        val text = PdfTextCache.get(ctx.appContext, file).text
        if (text.isNullOrBlank()) return emptyFlow<LineAt>() to pdfNoTextMessage(name)
        return lineFlowOfText(text) to null
    }
    if (kind.isExtractableDoc) {
        val text = DocTextCache.get(file, kind)
        if (text.isNullOrBlank()) {
            return emptyFlow<LineAt>() to "「$name」（${kind.label}）无法提取文本内容（文档可能已损坏或为加密文档）。"
        }
        return lineFlowOfText(text) to null
    }
    if (kind.needsConversion) return emptyFlow<LineAt>() to "「$name」：${kind.conversionHint}"
    if (kind == FileKind.Image) return emptyFlow<LineAt>() to "「$name」是图片，请用 view_attachment 查看图片内容。"
    if (kind == FileKind.Zip) return emptyFlow<LineAt>() to "「$name」是 ZIP 压缩包，本应用暂不支持读取包内文件内容。"
    val reader = LargeFileReader.of(file)
    if (reader.stats.binary) return emptyFlow<LineAt>() to "「$name」是二进制文件，无法按文本搜索。"
    return reader.lineFlow() to null
}



internal fun totalBatches(chars: Long, batchChars: Int = READ_FILE_BATCH_CHARS): Long {
    val size = batchChars.coerceAtLeast(1).toLong()
    return ((chars + size - 1) / size).coerceAtLeast(1)
}

internal fun batchOfCharPos(charPos: Long): Int = (charPos / READ_FILE_BATCH_CHARS + 1).toInt()

internal fun looksLikeBinaryText(text: String): Boolean {
    if (text.isEmpty()) return false
    var nonPrintable = 0
    for (c in text) {
        if (c.code < 0x20 && c != '\t' && c != '\n' && c != '\r') nonPrintable++
    }
    return nonPrintable * 100 / text.length > 3
}


internal data class PdfDoc(val text: String?, val pages: Int)

internal object PdfTextCache {
    private var path: String? = null
    private var modified: Long = 0
    private var doc: PdfDoc? = null

    @Volatile
    private var pdfboxInitialized = false

    private fun ensureInit(context: Context) {
        if (pdfboxInitialized) return
        synchronized(this) {
            if (!pdfboxInitialized) {
                PDFBoxResourceLoader.init(context.applicationContext)
                pdfboxInitialized = true
            }
        }
    }

    @Synchronized
    fun get(context: Context, file: File): PdfDoc {
        doc?.let { d ->
            if (path == file.absolutePath && modified == file.lastModified()) return d
        }
        val extracted = try {
            ensureInit(context)
            PDDocument.load(file).use { d ->
                val stripper = PDFTextStripper()
                stripper.startPage = 1
                stripper.endPage = d.numberOfPages
                PdfDoc(text = stripper.getText(d), pages = d.numberOfPages)
            }
        } catch (e: Exception) {
            PdfDoc(text = null, pages = 0)
        }
        path = file.absolutePath
        modified = file.lastModified()
        doc = extracted
        return extracted
    }
}

internal fun pdfNoTextMessage(name: String): String =
    "「$name」没有可提取的文字内容（可能是扫描版图片型 PDF）。" +
        "该 PDF 的页面已按图片发送，可用 view_attachment 工具按页查看图片内容。"


internal object DocTextCache {
    private var path: String? = null
    private var modified: Long = 0
    private var text: String? = null

    @Synchronized
    fun get(file: File, kind: FileKind): String? {
        text?.let { t -> if (path == file.absolutePath && modified == file.lastModified()) return t }
        val extracted = try {
            when (kind) {
                FileKind.Docx -> extractDocx(file)
                FileKind.Xlsx -> extractXlsx(file)
                FileKind.Pptx -> extractPptx(file)
                FileKind.Epub -> extractEpub(file)
                FileKind.Rtf -> extractRtf(file)
                else -> null
            }
        } catch (e: Exception) {
            null
        }
        path = file.absolutePath
        modified = file.lastModified()
        text = extracted
        return extracted
    }
}

private fun xmlParser(input: java.io.InputStream): XmlPullParser {
    val bytes = input.readBytes()
    val factory = org.xmlpull.v1.XmlPullParserFactory.newInstance()
    factory.setNamespaceAware(false)
    val parser = factory.newPullParser()
    parser.setInput(java.io.ByteArrayInputStream(bytes), detectXmlEncoding(bytes) ?: "UTF-8")
    return parser
}

private fun detectXmlEncoding(bytes: ByteArray): String? = when {
    bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() -> "UTF-8"
    bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> "UTF-16LE"
    bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> "UTF-16BE"
    else -> {
        val head = bytes.decodeToString(0, minOf(bytes.size, 200))
        Regex("""encoding\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(head)?.groupValues?.getOrNull(1)
    }
}

private fun localName(parser: org.xmlpull.v1.XmlPullParser): String = parser.name.substringAfterLast(':')

private fun squeezeBlank(text: String): String? =
    text.replace(Regex("[ \t]+\n"), "\n").replace(Regex("\n{3,}"), "\n\n").trim().ifBlank { null }

private fun extractDocx(file: File): String? = java.util.zip.ZipFile(file).use { zip ->
    val main = zip.getEntry("word/document.xml") ?: return null
    val parts = ArrayList<Pair<String?, String>>()
    parts.add(null to readWordPart(zip, main))
    val others = zip.entries().asSequence()
        .map { it.name }
        .filter { WORD_OTHER_PART.matches(it) }
        .sorted()
        .mapNotNull { name ->
            val entry = zip.getEntry(name) ?: return@mapNotNull null
            val label = when {
                name.contains("header") -> "页眉"
                name.contains("footer") -> "页脚"
                name.contains("footnotes") -> "脚注"
                name.contains("endnotes") -> "尾注"
                else -> "批注"
            }
            label to readWordPart(zip, entry)
        }
    parts.addAll(others)
    squeezeBlank(
        parts.joinToString("\n\n") { (label, text) -> if (label == null) text else "【$label】\n$text" },
    )
}

private val WORD_OTHER_PART = Regex("""^word/(header|footer|footnotes|endnotes|comments)\d*\.xml$""")

private fun readWordPart(zip: java.util.zip.ZipFile, entry: java.util.zip.ZipEntry): String =
    zip.getInputStream(entry).use { input ->
        val parser = xmlParser(input)
        val sb = StringBuilder()
        var inText = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                org.xmlpull.v1.XmlPullParser.START_TAG -> when (localName(parser)) {
                    "p" -> sb.append('\n')
                    "tab" -> sb.append('\t')
                    "br" -> sb.append('\n')
                    "t" -> inText = true
                }
                org.xmlpull.v1.XmlPullParser.TEXT -> if (inText) sb.append(parser.text)
                org.xmlpull.v1.XmlPullParser.END_TAG -> if (localName(parser) == "t") inText = false
            }
            event = parser.next()
        }
        sb.toString()
    }

private fun extractXlsx(file: File): String? = java.util.zip.ZipFile(file).use { zip ->
    val shared = ArrayList<String>()
    zip.getEntry("xl/sharedStrings.xml")?.let { entry ->
        zip.getInputStream(entry).use { input ->
            val parser = xmlParser(input)
            var inItem = false
            var inText = false
            val item = StringBuilder()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    org.xmlpull.v1.XmlPullParser.START_TAG -> when (localName(parser)) {
                        "si" -> inItem = true
                        "t" -> if (inItem) inText = true
                    }
                    org.xmlpull.v1.XmlPullParser.TEXT -> if (inText) item.append(parser.text)
                    org.xmlpull.v1.XmlPullParser.END_TAG -> when (localName(parser)) {
                        "t" -> inText = false
                        "si" -> { inItem = false; shared.add(item.toString()); item.clear() }
                    }
                }
                event = parser.next()
            }
        }
    }
    val sheets = zip.entries().toList()
        .map { it.name }
        .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
        .sortedBy { it.substringAfterLast("sheet").substringBefore('.').toIntOrNull() ?: 0 }
    if (sheets.isEmpty()) return null
    val out = StringBuilder()
    for (sheet in sheets) {
        val entry = zip.getEntry(sheet) ?: continue
        zip.getInputStream(entry).use { input ->
            val parser = xmlParser(input)
            var inCell = false
            var cellType = ""
            var inValue = false
            val cellValue = StringBuilder()
            val rowCells = ArrayList<String>()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    org.xmlpull.v1.XmlPullParser.START_TAG -> when (localName(parser)) {
                        "row" -> rowCells.clear()
                        "c" -> { inCell = true; cellType = parser.getAttributeValue(null, "t").orEmpty(); cellValue.clear() }
                        "v" -> if (inCell) inValue = true
                        "t" -> if (inCell && cellType == "inlineStr") inValue = true
                    }
                    org.xmlpull.v1.XmlPullParser.TEXT -> if (inValue) cellValue.append(parser.text)
                    org.xmlpull.v1.XmlPullParser.END_TAG -> when (localName(parser)) {
                        "v", "t" -> inValue = false
                        "c" -> {
                            inCell = false
                            val raw = cellValue.toString()
                            rowCells.add(
                                if (cellType == "s") shared.getOrNull(raw.toIntOrNull() ?: -1).orEmpty() else raw
                            )
                        }
                        "row" -> if (rowCells.isNotEmpty()) out.append(rowCells.joinToString("\t")).append('\n')
                    }
                }
                event = parser.next()
            }
        }
        out.append('\n')
    }
    squeezeBlank(out.toString())
}

private fun extractPptx(file: File): String? = java.util.zip.ZipFile(file).use { zip ->
    val slides = zip.entries().toList()
        .map { it.name }
        .filter { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
        .sortedBy { it.substringAfterLast("slide").substringBefore('.').toIntOrNull() ?: 0 }
    if (slides.isEmpty()) return null
    val out = StringBuilder()
    for (name in slides) {
        val entry = zip.getEntry(name) ?: continue
        zip.getInputStream(entry).use { input ->
            val parser = xmlParser(input)
            var inText = false
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    org.xmlpull.v1.XmlPullParser.START_TAG -> when (localName(parser)) {
                        "p" -> out.append('\n')
                        "t" -> inText = true
                    }
                    org.xmlpull.v1.XmlPullParser.TEXT -> if (inText) out.append(parser.text)
                    org.xmlpull.v1.XmlPullParser.END_TAG -> if (localName(parser) == "t") inText = false
                }
                event = parser.next()
            }
        }
    }
    squeezeBlank(out.toString())
}

private fun extractEpub(file: File): String? = java.util.zip.ZipFile(file).use { zip ->
    val docs = zip.entries().toList()
        .map { it.name }
        .filter {
            val n = it.lowercase()
            (n.endsWith(".xhtml") || n.endsWith(".html") || n.endsWith(".htm")) && !n.startsWith("__macosx")
        }
        .sorted()
    if (docs.isEmpty()) return null
    val out = StringBuilder()
    val blockTags = setOf("p", "div", "li", "h1", "h2", "h3", "h4", "h5", "h6", "tr", "blockquote", "section", "article")
    for (name in docs) {
        val entry = zip.getEntry(name) ?: continue
        zip.getInputStream(entry).use { input ->
            val parser = xmlParser(input)
            var skipDepth = 0
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    org.xmlpull.v1.XmlPullParser.START_TAG -> when {
                        localName(parser) in setOf("script", "style") -> skipDepth++
                        localName(parser) in blockTags -> out.append('\n')
                    }
                    org.xmlpull.v1.XmlPullParser.TEXT -> if (skipDepth == 0) out.append(parser.text)
                    org.xmlpull.v1.XmlPullParser.END_TAG -> when {
                        localName(parser) in setOf("script", "style") -> skipDepth = (skipDepth - 1).coerceAtLeast(0)
                        localName(parser) in blockTags -> out.append('\n')
                    }
                }
                event = parser.next()
            }
        }
    }
    squeezeBlank(out.toString())
}


internal const val MAX_LISTED_ATTACHMENTS = 12

@Serializable
internal data class StoredAttachmentView(
    val kind: String = "",
    val name: String = "",
    val mime: String = "",
    val dataUrl: String = "",
    val size: Long = 0,
    val textPreview: String? = null,
    val textTruncated: Boolean = false,
    val pages: List<String> = emptyList(),
    val pdfTotalPages: Int = 0,
    val localPath: String? = null,
)

private val attachmentJson = Json { ignoreUnknownKeys = true }

internal fun decodeStoredAttachments(raw: String?): List<StoredAttachmentView> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        attachmentJson.decodeFromString<List<StoredAttachmentView>>(raw)
    } catch (e: Exception) {
        emptyList()
    }
}


class FileInfoTool : Tool {

    override val name: String = "file_info"

    override val description: String =
        "获取用户在此前对话中发送过的文件的元数据与结构概览（不返回正文内容）。" +
            "在阅读大文件前先调用本工具了解全貌：类型（文本/PDF/Word/Excel/PPT/EPUB/RTF 文档/图片/压缩包/二进制）、" +
            "编码、大小、总行数、按批读取的总批数（每批约 $READ_FILE_BATCH_CHARS 字）。" +
            "类型按**文件内容**识别（不看扩展名与 MIME），文件后缀与实际内容不符时会如实指出。" +
            "旧版 Word/Excel/PPT（.doc/.xls/.ppt）与 ODF（.odt/.ods）暂不支持解析，结果会给出「另存为 docx/xlsx/pptx」的转换建议——" +
            "此时不要反复重试其它工具，直接把转换建议告知用户。" +
            "还会用确定性代码提取结构概览：代码文件给出类型/函数/导入/TODO 清单（带行号），" +
            "JSON 给出键型骨架，CSV 给出表头与数据行数，日志给出 ERROR/WARN 计数与样例行——" +
            "「有哪些函数/字段/列、日志里有多少错误」这类结构性问题看本工具结果即可，无需逐批读原文。" +
            "之后用 search_file 定位关键词、或用 read_file 的 offset 从第几批开始精读。" +
            "多附件场景：省略 name 与 index 时返回会话的「全附件清单」（每个文件的名字、类型、大小），先看目录再定位单个文件。" +
            "参数：name（可选，文件名或用户提到的关键词，模糊匹配）；" +
            "index（可选，第几个附件，1 = 最近一次发送的；省略 name 时按它取；name 与 index 都省略则返回全清单）。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("name") {
                put("type", "string")
                put("description", "文件名或用户提到的关键词（模糊匹配），省略则按 index 取最近的附件")
            }
            putJsonObject("index") {
                put("type", "integer")
                put("description", "第几个附件：1 = 最近一次发送的，2 = 倒数第二个，默认 1")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val keyword = (args["name"] as? String)?.trim().orEmpty()
        val explicitIndex = (args["index"] as? Number)?.toInt()
        if (keyword.isEmpty() && explicitIndex == null) {
            ctx.emitProgress("正在汇总会话附件清单…", 30)
            return attachmentCatalog(ctx.appContext, ctx.sessionId)
        }
        val index = explicitIndex ?: 1
        ctx.emitProgress("正在获取文件概览…", 30)
        val target = locateFileTarget(ctx.appContext, ctx.sessionId, keyword, index)
        val (att, file, kind) = when (target) {
            is FileTargetResult.Failed -> return target.message
            is FileTargetResult.Found -> Triple(target.att, target.file, target.kind)
        }
        ctx.checkCancelled()
        return buildString {
            append("【文件概览：${att.name}】\n")
            append("- 大小：${file.length() / 1024} KB\n")
            kindMismatchNote(att.name, att.mime, kind)?.let { append("- $it\n") }
            when {
                kind == FileKind.Pdf -> {
                    val pdf = PdfTextCache.get(ctx.appContext, file)
                    append("- 类型：PDF，共 ${pdf.pages} 页\n")
                    val text = pdf.text
                    if (text.isNullOrBlank()) {
                        append("- 文字层：无可提取文字（可能为扫描版图片型 PDF），请用 view_attachment 按页查看图片内容\n")
                    } else {
                        append("- 可提取文字：约 ${text.length} 字，共 ${totalBatches(text.length.toLong())} 批；" +
                            "可用 search_file 搜索或用 read_file 按批读取\n")
                    }
                    return@buildString
                }
                kind.isExtractableDoc -> {
                    val text = DocTextCache.get(file, kind)
                    if (text.isNullOrBlank()) {
                        append("- 类型：${kind.label}，无法提取文本内容（可能已损坏或为加密文档）\n")
                    } else {
                        append("- 类型：${kind.label}，可提取文字约 ${text.length} 字、" +
                            "${text.count { it == '\n' } + 1} 行，共 ${totalBatches(text.length.toLong())} 批\n")
                        append("- 建议：用 search_file 定位关键词，再用 read_file 的 offset 精读\n")
                    }
                    return@buildString
                }
                kind.needsConversion -> {
                    append("- 类型：${kind.label}\n- ${kind.conversionHint}\n")
                    return@buildString
                }
                kind == FileKind.Image -> {
                    append("- 类型：图片，请用 view_attachment 查看图片内容\n")
                    return@buildString
                }
                kind == FileKind.Zip -> {
                    append("- 类型：ZIP 压缩包，本应用暂不支持读取包内文件内容\n")
                    return@buildString
                }
            }
            val reader = LargeFileReader.of(file)
            val stats = reader.stats
            if (stats.binary) {
                append("- 类型：二进制数据（无法按文本读取）\n")
                return@buildString
            }
            append("- 类型：文本文件（${stats.charset.name()}），共 ${stats.lines} 行、约 ${stats.chars} 字，" +
                "按每批 $READ_FILE_BATCH_CHARS 字共 ${totalBatches(stats.chars)} 批\n")
            val structKey = ToolResultCache.key(file, "struct")
            val structure = ToolResultCache.get(structKey) ?: run {
                val ext = fileExtension(att.name)
                val s = when {
                    isCodeFile(att.name) -> CodeStructureExtractor.summarize(reader.lineFlow())
                    ext == "json" -> JsonSchemaExtractor.summarize(file, stats.charset)
                    ext == "csv" || ext == "tsv" ->
                        CsvStructureExtractor.summarize(reader.lineFlow(), if (ext == "tsv") '\t' else ',')
                    ext == "log" || stats.lines > 500 -> LogStructureExtractor.summarize(reader.lineFlow())
                    else -> null
                }
                if (s != null) ToolResultCache.put(structKey, s)
                s
            }
            if (structure != null) {
                append("- 结构概览（确定性提取，结构性问题无需再逐批阅读）:\n").append(structure).append('\n')
            }
            append("- 建议：大文件先用 search_file 定位关键词，再用 read_file 的 offset 精读对应批次；" +
                "tail=true 可读最后一批（如日志结尾）\n")
        }
    }
}


private const val READ_AGAIN_NOTE =
    "（此批次此前已完整读取过，以下内容与之前完全相同——重复读取没有新信息；" +
        "需要更多内容请用 offset 换批次，或用 search_file 定位）\n"

class ReadFileTool : ImageCapableTool {

    override val name: String = "read_file"

    override val description: String =
            "分批读取用户在此前对话中发送过的文件内容。" +
            "用户发送文件时上下文里只有文件名/大小与原件路径，**文件内容不在上下文中**；需要阅读具体内容时调用本工具。" +
            "可以用 path（上下文里给出的原件路径）直接读取，也可以用 name/index 定位会话附件。" +
            "支持文本/代码/日志/CSV，也支持 Word(.docx)/Excel(.xlsx)/PPT(.pptx)/EPUB/RTF——" +
            "文档类会先由确定性代码提取纯文本再按批返回（本工具看到的始终是文本内容）。" +
            "**支持图片**：目标是图片时图片原件会直接随结果附上（请直接分析图片内容），不再需要转用 view_attachment。" +
            "文本批次的结果头标注该批对应的行区间（第 X-Y 行），引用原文时给用户报行号。" +
            "建议先用 file_info 了解文件体量与结构、用 search_file 定位关键词所在批次，再用本工具精读。" +

            "多附件时先用 file_info（省略 name）看全附件清单，再用 name/index 指定要读的文件（本工具每次只读一个文件）。" +
            "参数：path（可选，用户上传文件的原件绝对路径；只接受会话附件目录内的路径，其他路径会被拒绝）；" +
            "name（可选，文件名或用户提到的关键词，模糊匹配）；" +
            "index（可选，第几个附件，1 = 最近一次发送的，默认 1；省略 name 时按它取）；" +
            "offset（可选，第几批，1 = 从文件开头读，默认 1）；" +
            "chars（可选，本批读取多少字符，由你决定：默认 $READ_FILE_BATCH_CHARS，范围 $MIN_READ_CHARS-$MAX_READ_CHARS；" +
            "批次数按文件总字数与 chars 自动换算，想看全貌就调大，想细腻阅读就调小）；" +
            "tail（可选，true = 读取最后一批，适合看日志结尾等场景，省略为 false）。" +
            "结果头会注明按当前 chars 的总批数与是否还有后续批次，需要时用 offset 逐批继续。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("path") {
                put("type", "string")
                put("description", "用户上传文件的原件绝对路径（上下文里给出的路径）；只接受会话附件目录内的路径")
            }
            putJsonObject("name") {
                put("type", "string")
                put("description", "文件名或用户提到的关键词（模糊匹配），省略则按 index 取最近的附件")
            }
            putJsonObject("index") {
                put("type", "integer")
                put("description", "第几个附件：1 = 最近一次发送的，2 = 倒数第二个，默认 1")
            }
            putJsonObject("offset") {
                put("type", "integer")
                put("description", "第几批内容：1 = 从文件开头读，2 = 第二批，默认 1")
            }
            putJsonObject("chars") {
                put("type", "integer")
                put("description", "本批读取的字符数（默认 $READ_FILE_BATCH_CHARS，范围 $MIN_READ_CHARS-$MAX_READ_CHARS）；" +
                    "总批数按文件字数与它换算，由你决定读多细")
            }
            putJsonObject("tail") {
                put("type", "boolean")
                put("description", "true = 读取文件最后一批（忽略 offset），适合查看日志结尾；省略为 false")
            }
        }
    }

    override suspend fun executeWithImages(args: Map<String, Any?>, ctx: ToolContext): Pair<String, List<String>> {
        val path = (args["path"] as? String)?.trim().orEmpty()
        val keyword = (args["name"] as? String)?.trim().orEmpty()
        val index = (args["index"] as? Number)?.toInt() ?: 1
        val offset = ((args["offset"] as? Number)?.toInt() ?: 1).coerceAtLeast(1)
        val chars = ((args["chars"] as? Number)?.toInt() ?: READ_FILE_BATCH_CHARS)
            .coerceIn(MIN_READ_CHARS, MAX_READ_CHARS)
        val tail = args["tail"] as? Boolean ?: false
        ctx.emitProgress("正在读取文件…", 30)
        val target = if (path.isNotEmpty()) {
            locateFileTargetByPath(ctx.appContext, path)
        } else {
            locateFileTarget(ctx.appContext, ctx.sessionId, keyword, index)
        }
        val (att, file, kind) = when (target) {
            is FileTargetResult.Failed -> return target.message to emptyList()
            is FileTargetResult.Found -> Triple(target.att, target.file, target.kind)
        }
        ctx.checkCancelled()
        if (kind == FileKind.Image) {
            ctx.emitProgress("正在读取图片…", 60)
            val dataUrl = imageOriginalDataUrl(file, att.mime)
            return if (dataUrl != null) {
                "【图片内容：${att.name}】\n" +
                    "（图片原件已随本结果附上，请直接分析图片内容；文件元数据可用 file_info 查看。）" to listOf(dataUrl)
            } else {
                "「${att.name}」是图片，但读取原件失败（副本可能已被清理或损坏）。" to emptyList()
            }
        }
        ctx.emitProgress("正在读取文件第 $offset 批…", 60)
        return try {
            val cacheKey = ToolResultCache.key(file, "r|$offset|$tail|$chars")
            ToolResultCache.get(cacheKey)?.let { return (READ_AGAIN_NOTE + it) to emptyList() }
            val out = when {
                kind == FileKind.Pdf -> readPdfBatch(ctx.appContext, file, att.name, offset, tail, chars)
                kind.isExtractableDoc -> readDocBatch(file, att.name, kind, offset, tail, chars)
                kind.needsConversion -> "「${att.name}」：${kind.conversionHint}"
                kind == FileKind.Zip -> "「${att.name}」是 ZIP 压缩包，本应用暂不支持读取包内文件内容。"
                else -> readPlainBatch(file, att.name, offset, tail, chars)
            }
            if (out.startsWith("【文件内容")) ToolResultCache.put(cacheKey, out)
            out to emptyList()
        } catch (e: Exception) {
            "读取文件失败：${e.message ?: "未知错误"}" to emptyList()
        }
    }

    private fun imageOriginalDataUrl(file: File, mime: String): String? = try {
        val bytes = file.readBytes()
        if (bytes.isEmpty()) {
            null
        } else {
            val resolved = mime.takeIf { it.startsWith("image/") } ?: "image/jpeg"
            "data:$resolved;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }
    } catch (e: Exception) {
        null
    }

    private fun readPdfBatch(
        context: Context,
        file: File,
        name: String,
        offset: Int,
        tail: Boolean,
        chars: Int,
    ): String {
        val pdf = PdfTextCache.get(context, file)
        val text = pdf.text ?: return pdfNoTextMessage(name)
        if (text.isBlank()) return pdfNoTextMessage(name)
        val batches = totalBatches(text.length.toLong(), chars).toInt()
        val requested = if (tail) batches else offset
        val batch = sliceTextBatch(text, requested, chars)
            ?: return "已超出文件末尾：该 PDF 的文字共 $batches 批（按每批 $chars 字，第 $requested 批不存在）。"
        val range = textLineRange(text, (requested - 1).toLong() * chars, batch.text)
        return batchHeader(name, requested, batch.hasMore, "（全文件共 $batches 批，每批约 $chars 字）", range) + batch.text
    }

    private fun readDocBatch(
        file: File,
        name: String,
        kind: FileKind,
        offset: Int,
        tail: Boolean,
        chars: Int,
    ): String {
        val text = DocTextCache.get(file, kind)
            ?: return "「$name」（${kind.label}）无法提取文本内容（文档可能已损坏或为加密文档）。"
        if (text.isBlank()) return "「$name」（${kind.label}）没有可提取的文本内容。"
        val batches = totalBatches(text.length.toLong(), chars).toInt()
        val requested = if (tail) batches else offset
        val batch = sliceTextBatch(text, requested, chars)
            ?: return "已超出文件末尾：该文档文字共 $batches 批（按每批 $chars 字，第 $requested 批不存在）。"
        val range = textLineRange(text, (requested - 1).toLong() * chars, batch.text)
        return batchHeader(
            name, requested, batch.hasMore,
            "（${kind.label}，文字已提取，全文件共 $batches 批，每批约 $chars 字）",
            range,
        ) + batch.text
    }

    private suspend fun readPlainBatch(file: File, name: String, offset: Int, tail: Boolean, chars: Int): String {
        val reader = LargeFileReader.of(file)
        val stats = reader.stats
        if (stats.binary) {
            return "「$name」是二进制数据，无法按文本读取。"
        }
        if (stats.chars == 0L) return "文件为空。"
        val batches = totalBatches(stats.chars, chars).toInt()
        var requested = if (tail) batches else offset
        var batch = reader.readChars((requested - 1).toLong() * chars, chars)
        if (tail) {
            while (batch.text.isEmpty() && requested > 1) {
                requested--
                batch = reader.readChars((requested - 1).toLong() * chars, chars)
            }
        }
        if (batch.text.isEmpty()) {
            return "已超出文件末尾：该文件约 $batches 批（按每批 $chars 字，第 $requested 批不存在）。" +
                "可先用 file_info 查看总字数，或调大 chars 一次多读一些。"
        }
        if (looksLikeBinaryText(batch.text)) {
            return "【文件内容：$name 第 $requested 批】\n" +
                "（该批内容是二进制数据，无法按文本读取。可告知用户暂不支持读取此类文件的内容。）"
        }
        val range = reader.lineRangeAt((requested - 1).toLong() * chars, batch.text)
        return batchHeader(name, requested, batch.hasMore, null, range) + batch.text
    }

    private fun batchHeader(
        name: String,
        offset: Int,
        hasMore: Boolean,
        extra: String?,
        lineRange: Pair<Long, Long>? = null,
    ): String =
        buildString {
            append("【文件内容：$name 第 $offset 批")
            if (lineRange != null) append("，第 ${lineRange.first}-${lineRange.second} 行")
            if (extra != null) append(extra)
            append(if (hasMore) "（还有后续内容，需要时用 offset=${offset + 1} 继续读取）" else "（已到文件末尾）")
            append("】\n")
        }
}


class SearchFileTool : Tool {

    override val name: String = "search_file"

    override val description: String =
        "在用户在此前对话中发送过的文件里搜索关键词，返回全部匹配行及其行号、所在批次与上下文行。" +
            "大文件里查找错误日志、函数定义、表格内容、某个数字/名字等具体信息时，先调用本工具定位，" +
            "再用 read_file 的 offset 精读对应批次（不要用 read_file 逐批翻找）。" +
            "支持任意文本内容文件（扩展名不限，自动识别编码；二进制文件会如实告知）、" +
            "PDF（搜索提取出的文字）与 Word/Excel/PPT/EPUB/RTF 文档（搜索提取出的纯文本）。" +
            "支持批量查询：query 用逗号分隔多个关键词（如「login, timeout, ERROR」），一次返回全部并按行去重合并。" +
            "支持多附件：省略 name 与 index 时一次跨会话内全部附件搜索（各文件命中分别标注），" +
            "无需为每个文件单独调用；给出 name 或 index 则只搜该文件。" +
            "参数：name（可选，文件名或用户提到的关键词，模糊匹配）；" +
            "index（可选，第几个附件，1 = 最近一次发送的；省略 name 时按它取；name 与 index 都省略则跨全部附件搜）；" +
            "query（必填，搜索关键词，不区分大小写；可用逗号分隔批量查询多个词）；" +
            "context_lines（可选，每个匹配前后附带的上下文行数，最多 5；省略时对代码文件自动附带 2 行上下文）；" +
            "column（可选，仅单个 CSV/TSV：按列名或 0 起列号精确匹配 query 于该列，跨附件模式下忽略）。" +
            "匹配总数完整统计；相同查询结果会缓存复用；匹配内容极多时按展示体量截断并提示缩小关键词。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("name") {
                put("type", "string")
                put("description", "文件名或用户提到的关键词（模糊匹配），省略则按 index 取最近的附件")
            }
            putJsonObject("index") {
                put("type", "integer")
                put("description", "第几个附件：1 = 最近一次发送的；省略 name 时按它取；name 与 index 都省略则跨全部附件搜")
            }
            putJsonObject("query") {
                put("type", "string")
                put("description", "搜索关键词（不区分大小写）；可用逗号分隔一次批量查询多个词，结果按行去重合并")
            }
            putJsonObject("context_lines") {
                put("type", "integer")
                put("description", "每个匹配前后附带的上下文行数（0-5）；省略时对代码文件自动附带 2 行")
            }
            putJsonObject("column") {
                put("type", "string")
                put("description", "仅单个 CSV/TSV：按列名（或 0 起列号）在该列精确匹配 query；跨附件模式下忽略")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val keyword = (args["name"] as? String)?.trim().orEmpty()
        val explicitIndex = (args["index"] as? Number)?.toInt()
        val query = (args["query"] as? String)?.trim().orEmpty()
        val queries = query.split(',', '，').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (queries.isEmpty()) return "缺少搜索关键词（query 参数）。"
        val contextLines = (args["context_lines"] as? Number)?.toInt()?.coerceIn(0, 5) ?: -1
        val column = (args["column"] as? String)?.trim().orEmpty()
        ctx.emitProgress("正在搜索文件内容…", 40)
        if (keyword.isEmpty() && explicitIndex == null) {
            return searchAcrossFiles(ctx, queries, contextLines)
        }
        val index = explicitIndex ?: 1
        val target = locateFileTarget(ctx.appContext, ctx.sessionId, keyword, index)
        val (att, file, kind) = when (target) {
            is FileTargetResult.Failed -> return target.message
            is FileTargetResult.Found -> Triple(target.att, target.file, target.kind)
        }
        ctx.checkCancelled()
        val effectiveContext = if (contextLines >= 0) contextLines else if (isCodeFile(att.name)) 2 else 0
        val cacheKey = ToolResultCache.key(file, "s|${queries.joinToString("|")}|$effectiveContext|$column")
        ToolResultCache.get(cacheKey)?.let { return it }
        ctx.emitProgress("正在搜索 ${queries.joinToString("、").take(60)}…", 60)
        val result = try {
            formatFileSearch(ctx, att.name, file, kind, queries, effectiveContext, column, SEARCH_BUDGET_CHARS)
        } catch (e: Exception) {
            "搜索文件失败：${e.message ?: "未知错误"}"
        }
        if (!result.startsWith("搜索文件失败") && !result.startsWith("列查询失败") && !result.startsWith("缺少")) {
            ToolResultCache.put(cacheKey, result)
        }
        return result
    }

    private suspend fun searchAcrossFiles(ctx: ToolContext, queries: List<String>, contextLines: Int): String {
        val attachments = sessionAttachments(ctx.appContext, ctx.sessionId)
        if (attachments.isEmpty()) return "当前会话里用户还没有发送过任何文件。"
        val targets = attachments.mapNotNull { toFileTarget(ctx.appContext, it) }
        if (targets.isEmpty()) return "当前会话的附件都没有可读取的副本（可能都发送于旧版本）。"
        val cacheKey = "ALL|" + targets.joinToString(";") { ToolResultCache.key(it.file, "q") } +
            "|${queries.joinToString("|")}|$contextLines"
        ToolResultCache.get(cacheKey)?.let { return it }
        val capped = targets.take(MAX_LISTED_ATTACHMENTS)
        ctx.emitProgress("正在跨 ${capped.size} 个附件搜索 ${queries.joinToString("、").take(40)}…", 60)
        val perFileBudget = (SEARCH_BUDGET_CHARS / capped.size).coerceAtLeast(1200)
        val sections = ArrayList<String>()
        val noHit = ArrayList<String>()
        var skipped = 0
        for (t in capped) {
            ctx.checkCancelled()
            val effectiveContext = if (contextLines >= 0) contextLines else if (isCodeFile(t.att.name)) 2 else 0
            val section = try {
                formatFileSearch(ctx, t.att.name, t.file, t.kind, queries, effectiveContext, "", perFileBudget)
            } catch (e: Exception) {
                "「${t.att.name}」搜索失败：${e.message ?: "未知错误"}"
            }
            when {
                section.contains("未找到匹配内容") -> noHit.add(t.att.name)
                section.startsWith("「") -> skipped++
                else -> sections.add(section)
            }
        }
        val result = buildString {
            appendLine("【跨 ${capped.size} 个附件搜索：${queries.joinToString("、").take(80)}】")
            if (sections.isEmpty()) {
                append("在 ${capped.size} 个附件中均未找到匹配内容。")
            } else {
                appendLine(sections.joinToString("\n\n"))
                if (noHit.isNotEmpty()) appendLine()
                    .append("（无匹配的文件：${noHit.joinToString("、").take(200)}）")
                if (skipped > 0) appendLine("（另有 $skipped 个文件为二进制/无法提取，已跳过；未列入的更早附件可用 name 指定后单独搜）")
            }
        }
        if (!result.contains("均未找到") || noHit.isNotEmpty()) {
            if (sections.isNotEmpty()) ToolResultCache.put(cacheKey, result)
        }
        return result
    }

    private suspend fun formatFileSearch(
        ctx: ToolContext,
        name: String,
        file: File,
        kind: FileKind,
        queries: List<String>,
        contextLines: Int,
        column: String,
        budget: Int,
    ): String {
        if (column.isNotEmpty() && kind == FileKind.Text) {
            val ext = fileExtension(name)
            if (ext == "csv" || ext == "tsv") {
                val reader = LargeFileReader.of(file)
                if (reader.stats.binary) return "「$name」是二进制文件，无法按列查询。"
                return CsvStructureExtractor.queryColumn(
                    reader.lineFlow(), if (ext == "tsv") '\t' else ',', column, queries.first(),
                ) ?: "列查询失败：列「$column」不存在或文件不是合法 CSV/TSV（可先 file_info 看表头）。"
            }
        }
        val (lines, unavailable) = lineFlowFor(ctx, name, file, kind)
        if (unavailable != null) return unavailable
        if (kind == FileKind.Text && LargeFileReader.of(file).stats.chars == 0L) {
            return "文件为空，没有匹配内容。"
        }
        val perQuery = queries.map { q -> q to collectHits(q, contextLines, lines) }
        return mergeHits(name, queries, contextLines, perQuery, budget)
    }

    private data class SearchHit(
        val lineNo: Long,
        val batch: Int,
        val text: String,
        val before: List<Pair<Long, String>>,
        val after: List<Pair<Long, String>>,
    )

    private suspend fun collectHits(
        query: String,
        contextLines: Int,
        lines: Flow<LineAt>,
    ): List<SearchHit> {
        val hits = ArrayList<SearchHit>()
        val prefix = ArrayDeque<Pair<Long, String>>()
        var pending: SearchHit? = null
        var trailing = 0
        lines.collect { (lineNo, charPos, raw) ->
            val trimmed = raw.trim().take(SEARCH_LINE_CHARS)
            val isHit = raw.contains(query, ignoreCase = true)
            val beforeSnapshot = if (isHit) prefix.toList() else emptyList()
            val awaiting = pending
            if (awaiting != null) {
                val pa = awaiting.after.toMutableList()
                pa.add(lineNo to trimmed)
                trailing--
                val updated = awaiting.copy(after = pa)
                pending = if (trailing <= 0) {
                    hits.add(updated)
                    null
                } else updated
            }
            if (isHit) {
                pending?.let { hits.add(it) }
                val newHit = SearchHit(lineNo, batchOfCharPos(charPos), trimmed, beforeSnapshot, emptyList())
                if (contextLines <= 0) {
                    hits.add(newHit)
                    pending = null
                } else {
                    pending = newHit
                    trailing = contextLines
                }
            }
            if (contextLines > 0) {
                prefix.addLast(lineNo to trimmed)
                if (prefix.size > contextLines) prefix.removeFirst()
            }
        }
        pending?.let { hits.add(it) }
        return hits
    }

    private fun mergeHits(
        name: String,
        queries: List<String>,
        contextLines: Int,
        perQuery: List<Pair<String, List<SearchHit>>>,
        budget: Int,
    ): String {
        val header = StringBuilder("【文件搜索：$name")
        if (queries.size == 1) header.append(" 关键词「${queries[0]}」")
        else header.append(" 关键词 ").append(queries.joinToString("、") { "「$it」" })
        val anyHit = perQuery.any { it.second.isNotEmpty() }
        if (!anyHit) return header.append("】\n未找到匹配内容。").toString()
        header.append("】\n").append(perQuery.joinToString("；") { "${it.first}：${it.second.size} 处" }).append('\n')
        val merged = LinkedHashMap<Long, SearchHit>()
        for ((_, hits) in perQuery) {
            for (h in hits) merged.putIfAbsent(h.lineNo, h)
        }
        var shownChars = 0
        var truncated = false
        val out = StringBuilder()
        fun emit(marker: Char, no: Long, batch: Int, text: String): Boolean {
            val line = "$marker 第 $no 行" + (if (batch > 0) "（第 $batch 批）" else "") + "：$text"
            val cost = line.length + 16
            if (shownChars + cost > budget) return false
            shownChars += cost
            out.appendLine(line)
            return true
        }
        for (h in merged.values.sortedBy { it.lineNo }) {
            var over = false
            for ((no, t) in h.before) if (!emit('┆', no, 0, t)) { over = true; break }
            if (over || !emit('▶', h.lineNo, h.batch, h.text)) { truncated = true; break }
            over = false
            for ((no, t) in h.after) if (!emit('┆', no, 0, t)) { over = true; break }
            if (over) { truncated = true; break }
            if (contextLines > 0) out.appendLine("……")
        }
        if (truncated) {
            header.append("（匹配过多，已展示约前 $shownChars 字；可缩小关键词，或按行号所在批次用 read_file 精读）\n")
        }
        header.append("（▶=匹配行，┆=上下文行；行号后的批次=该行所在批次，用 read_file 的 offset=该批次 精读）\n")
        return header.append(out).toString()
    }
}
