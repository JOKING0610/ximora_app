package com.joking.jstudio_app.agent.tools

import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

internal enum class FileKind {
    Pdf,
    Docx,
    Xlsx,
    Pptx,
    Epub,

    Odf,

    LegacyOffice,
    Rtf,
    Zip,
    Image,

    Text,
    ;

    val isExtractableDoc: Boolean
        get() = this == Docx || this == Xlsx || this == Pptx || this == Epub || this == Rtf

    val needsConversion: Boolean
        get() = this == LegacyOffice || this == Odf

    val label: String
        get() = when (this) {
            Pdf -> "PDF"
            Docx -> "Word 文档"
            Xlsx -> "Excel 表格"
            Pptx -> "PPT 演示文稿"
            Epub -> "EPUB 电子书"
            Odf -> "ODF 文档"
            LegacyOffice -> "旧版 Office 文档"
            Rtf -> "RTF 文档"
            Zip -> "ZIP 压缩包"
            Image -> "图片"
            Text -> "文本文件"
        }

    val conversionHint: String
        get() = when (this) {
            LegacyOffice -> "这是旧版 Word/Excel/PPT 97-2003 的二进制格式（OLE 复合文档），本应用暂不解析。" +
                "请让用户用 Word/WPS「另存为」导出为 .docx/.xlsx/.pptx 后重新发送。"
            Odf -> "这是 LibreOffice/OpenOffice 的 ODF 格式（.odt/.ods/.odp），本应用暂不解析。" +
                "请让用户另存为 .docx/.xlsx/.pptx 后重新发送。"
            else -> ""
        }
}

internal object FileKindProbe {
    private const val MAX_CACHED = 16
    private val cache = object : LinkedHashMap<String, FileKind>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FileKind>): Boolean =
            size > MAX_CACHED
    }

    @Synchronized
    fun of(file: File): FileKind {
        val key = file.absolutePath + '@' + file.lastModified() + '#' + file.length()
        cache[key]?.let { return it }
        val kind = sniff(file)
        cache[key] = kind
        return kind
    }

    fun sniffHead(head: ByteArray): FileKind? {
        if (startsWith(head, PDF_MAGIC)) return FileKind.Pdf
        if (startsWith(head, OLE_MAGIC)) return FileKind.LegacyOffice
        if (startsWith(head, RTF_MAGIC)) return FileKind.Rtf
        if (isImageMagic(head)) return FileKind.Image
        return null
    }

    fun ofBytes(bytes: ByteArray): FileKind {
        sniffHead(bytes)?.let { return it }
        if (startsWith(bytes, ZIP_LOCAL)) return zipKindOfBytes(bytes)
        return FileKind.Text
    }

    private fun zipKindOfBytes(bytes: ByteArray): FileKind = runCatching {
        java.util.zip.ZipInputStream(bytes.inputStream()).use { zin ->
            var mimetypeType: String? = null
            var docx = false; var xlsx = false; var pptx = false
            while (true) {
                val entry = zin.nextEntry ?: break
                val n = entry.name
                when {
                    n == "mimetype" -> mimetypeType = readUpTo(zin, 64).decodeToString()
                    n == "word/document.xml" || n.startsWith("word/") -> docx = true
                    n == "xl/workbook.xml" || n.startsWith("xl/worksheets/") -> xlsx = true
                    n == "ppt/presentation.xml" || n.startsWith("ppt/slides/") -> pptx = true
                }
                zin.closeEntry()
                if (docx || xlsx || pptx) break
            }
            val type = mimetypeType
            when {
                type != null && type.contains("application/epub") -> FileKind.Epub
                type != null && type.contains("opendocument") -> FileKind.Odf
                docx -> FileKind.Docx
                xlsx -> FileKind.Xlsx
                pptx -> FileKind.Pptx
                else -> FileKind.Zip
            }
        }
    }.getOrDefault(FileKind.Zip)

    private fun sniff(file: File): FileKind {
        val head = try {
            readHead(file, 64)
        } catch (e: Exception) {
            return FileKind.Text
        }
        sniffHead(head)?.let { return it }
        if (startsWith(head, ZIP_LOCAL)) return zipKind(file)
        return FileKind.Text
    }

    private fun zipKind(file: File): FileKind = runCatching {
        ZipFile(file).use { zip ->
            val mimetype = zip.getEntry("mimetype")
            if (mimetype != null) {
                val type = zip.getInputStream(mimetype).use { readUpTo(it, 64) }.decodeToString()
                when {
                    type.contains("application/epub") -> return@use FileKind.Epub
                    type.contains("opendocument") -> return@use FileKind.Odf
                }
            }
            var docx = false; var xlsx = false; var pptx = false
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val n = entries.nextElement().name
                if (!docx && (n == "word/document.xml" || n.startsWith("word/"))) docx = true
                if (!xlsx && (n == "xl/workbook.xml" || n.startsWith("xl/worksheets/"))) xlsx = true
                if (!pptx && (n == "ppt/presentation.xml" || n.startsWith("ppt/slides/"))) pptx = true
                if (docx || xlsx || pptx) break
            }
            when {
                docx -> FileKind.Docx
                xlsx -> FileKind.Xlsx
                pptx -> FileKind.Pptx
                else -> FileKind.Zip
            }
        }
    }.getOrDefault(FileKind.Zip)

    private fun readHead(file: File, n: Int): ByteArray {
        val total = minOf(file.length(), n.toLong()).toInt()
        return file.inputStream().use { input ->
            val buf = ByteArray(total)
            var read = 0
            while (read < total) {
                val c = input.read(buf, read, total - read)
                if (c < 0) break
                read += c
            }
            buf.copyOf(read)
        }
    }

    private fun startsWith(bytes: ByteArray, magic: ByteArray): Boolean {
        if (bytes.size < magic.size) return false
        for (i in magic.indices) if (bytes[i] != magic[i]) return false
        return true
    }

    private fun isImageMagic(head: ByteArray): Boolean = when {
        head.size >= 8 && head[0] == 0x89.toByte() && head[1] == 'P'.code.toByte() -> true
        head.size >= 3 && head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() -> true
        head.size >= 6 && head[0] == 'G'.code.toByte() && head[1] == 'I'.code.toByte() -> true
        head.size >= 2 && head[0] == 'B'.code.toByte() && head[1] == 'M'.code.toByte() -> true
        head.size >= 12 && head[0] == 'R'.code.toByte() && head[3] == 'F'.code.toByte() &&
            head[8] == 'W'.code.toByte() && head[9] == 'E'.code.toByte() && head[10] == 'B'.code.toByte() -> true
        head.size >= 4 && head[0] == 0x00.toByte() && head[1] == 0x00.toByte() &&
            head[2] == 0x01.toByte() && head[3] == 0x00.toByte() -> true
        else -> false
    }

    private val PDF_MAGIC = "%PDF".toByteArray()
    private val OLE_MAGIC = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte())
    private val RTF_MAGIC = "{\\rtf".toByteArray()
    private val ZIP_LOCAL = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
}

private fun readUpTo(input: java.io.InputStream, n: Int): ByteArray {
    val buf = ByteArray(n)
    var read = 0
    while (read < n) {
        val c = input.read(buf, read, n - read)
        if (c < 0) break
        read += c
    }
    return buf.copyOf(read)
}

internal fun extractRtf(file: File): String? {
    val bytes = try {
        file.readBytes()
    } catch (e: IOException) {
        return null
    }
    if (bytes.isEmpty()) return null
    val out = StringBuilder()
    val groupSkip = ArrayList<Boolean>()
    var skip = false
    var i = 0
    while (i < bytes.size) {
        when (val b = bytes[i].toInt() and 0xFF) {
            '{'.code -> {
                groupSkip.add(skip)
                i++
            }
            '}'.code -> {
                skip = if (groupSkip.isNotEmpty()) groupSkip.removeAt(groupSkip.size - 1) else false
                i++
            }
            '\r'.code, '\n'.code -> i++
            '\\'.code -> {
                val next = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else -1
                when {
                    next == '\\'.code || next == '{'.code || next == '}'.code -> {
                        if (!skip) out.append(next.toChar())
                        i += 2
                    }
                    next == '\''.code && i + 3 < bytes.size -> {
                        val hex = String(bytes, i + 2, 2).toIntOrNull(16)
                        if (hex != null && !skip) out.append(hex.toChar())
                        i += 4
                    }
                    next == '*'.code -> {
                        skip = true
                        i += 2
                    }
                    next == '~'.code -> {
                        if (!skip) out.append(' ')
                        i += 2
                    }
                    next in 'a'.code..'z'.code || next in 'A'.code..'Z'.code -> {
                        var j = i + 1
                        while (j < bytes.size &&
                            (bytes[j].toInt() and 0xFF).let { c -> c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code }
                        ) j++
                        val word = String(bytes, i + 1, j - i - 1)
                        var k = j
                        if (k < bytes.size && (bytes[k].toInt() and 0xFF) == '-'.code) k++
                        while (k < bytes.size && (bytes[k].toInt() and 0xFF) in '0'.code..'9'.code) k++
                        val arg = String(bytes, j, k - j).toIntOrNull()
                        if (k < bytes.size && (bytes[k].toInt() and 0xFF) == ' '.code) k++
                        i = k
                        when {
                            word in IGNORED_DESTINATIONS -> skip = true
                            skip -> Unit
                            word == "u" && arg != null -> {
                                val c = if (arg < 0) arg + 65536 else arg
                                if (c in 1..0xFFFF) out.append(c.toChar())
                                if (i + 3 < bytes.size && bytes[i].toInt() and 0xFF == '\\'.code &&
                                    bytes[i + 1].toInt() and 0xFF == '\''.code
                                ) i += 4
                            }
                            word == "par" || word == "line" || word == "sect" || word == "page" -> out.append('\n')
                            word == "tab" -> out.append('\t')
                            word == "cell" || word == "row" -> out.append('\t')
                            else -> Unit
                        }
                    }
                    else -> i += 2
                }
            }
            else -> {
                if (!skip) out.append(b.toChar())
                i++
            }
        }
    }
    val text = out.toString()
        .replace(Regex("[ \t]+\n"), "\n")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
    return if (text.isEmpty()) null else text
}

internal fun expectedKindFromName(name: String, mime: String = ""): FileKind? {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "pdf" -> FileKind.Pdf
        "docx" -> FileKind.Docx
        "xlsx" -> FileKind.Xlsx
        "pptx" -> FileKind.Pptx
        "epub" -> FileKind.Epub
        "rtf" -> FileKind.Rtf
        "doc", "dot", "xls", "ppt" -> FileKind.LegacyOffice
        "odt", "ods", "odp" -> FileKind.Odf
        "zip" -> FileKind.Zip
        "png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "heic", "heif", "svg" -> FileKind.Image
        else -> when (mime) {
            "application/pdf" -> FileKind.Pdf
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> FileKind.Docx
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> FileKind.Xlsx
            "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> FileKind.Pptx
            "application/epub+zip" -> FileKind.Epub
            "application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint" -> FileKind.LegacyOffice
            "application/rtf" -> FileKind.Rtf
            else -> null
        }
    }
}

internal fun kindMismatchNote(name: String, mime: String, kind: FileKind): String? {
    val expected = expectedKindFromName(name, mime) ?: return null
    if (expected == kind) return null
    val ext = name.substringAfterLast('.', "").lowercase()
    return "（注意：文件后缀是 .$ext，但内容实际是${kind.label}。）"
}

private val IGNORED_DESTINATIONS = setOf(
    "stylesheet", "fonttbl", "colortbl", "info", "header", "footer", "pict",
    "themedata", "generator", "listtable", "listoverridetable", "latentstyles",
    "rsidtbl", "colorschememapping", "dataobject", "object", "xmlnstbl",
    "nonshppict", "bkmkstart", "bkmkend", "field", "fldinst", "fldrslt",
)
