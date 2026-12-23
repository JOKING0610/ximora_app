package com.joking.jstudio_app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.joking.jstudio_app.R
import com.joking.jstudio_app.agent.tools.DocTextCache
import com.joking.jstudio_app.agent.tools.FileKind
import com.joking.jstudio_app.agent.tools.FileKindProbe
import com.joking.jstudio_app.network.INLINE_TEXT_CAP
import com.joking.jstudio_app.network.MAX_PDF_PAGES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.charset.Charset
import java.util.UUID
import kotlin.math.max


data class Attachment(
    val id: String,
    val kind: String,
    val name: String,
    val mime: String,
    val dataUrl: String,
    val size: Long,
    val originalSize: Long? = null,
    val textPreview: String? = null,
    val textTruncated: Boolean = false,
    val pages: List<String> = emptyList(),
    val pdfTotalPages: Int = 0,
    val localPath: String? = null,
)

@Serializable
data class StoredAttachment(
    val id: String,
    val kind: String,
    val name: String,
    val mime: String,
    val dataUrl: String,
    val size: Long,
    val originalSize: Long? = null,
    val textPreview: String? = null,
    val textTruncated: Boolean = false,
    val pages: List<String> = emptyList(),
    val pdfTotalPages: Int = 0,
    val localPath: String? = null,
) {
    fun toAttachment() = Attachment(
        id = id, kind = kind, name = name, mime = mime, dataUrl = dataUrl, size = size,
        originalSize = originalSize, textPreview = textPreview, textTruncated = textTruncated,
        pages = pages, pdfTotalPages = pdfTotalPages, localPath = localPath,
    )
}

fun Attachment.toStored() = StoredAttachment(
    id = id, kind = kind, name = name, mime = mime, dataUrl = dataUrl, size = size,
    originalSize = originalSize, textPreview = textPreview, textTruncated = textTruncated,
    pages = pages, pdfTotalPages = pdfTotalPages, localPath = localPath,
)

private val attachmentJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun encodeAttachments(list: List<Attachment>): String? =
    if (list.isEmpty()) null else attachmentJson.encodeToString(list.map { it.toStored() })

fun decodeAttachments(raw: String?): List<Attachment> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        attachmentJson.decodeFromString<List<StoredAttachment>>(raw).map { it.toAttachment() }
    } catch (e: Exception) {
        emptyList()
    }
}


private const val MAX_FILE_BYTES = 50 * 1024 * 1024

private const val MAX_IMAGE_DIM = 2048

private const val JPEG_QUALITY = 85

private val COMPRESSIBLE_MIME = setOf("image/png", "image/gif", "image/webp", "image/bmp")

private val KEEP_MIME = setOf("image/svg+xml", "image/x-icon", "image/vnd.microsoft.icon")


private val TEXT_EXTENSIONS = setOf(
    "txt", "md", "markdown", "csv", "tsv", "json", "xml", "yaml", "yml", "log",
    "ini", "conf", "cfg", "properties", "toml", "env", "gitignore", "gradle",
    "py", "js", "mjs", "cjs", "ts", "jsx", "tsx", "java", "kt", "kts", "c", "h",
    "cpp", "hpp", "cc", "go", "rs", "rb", "php", "sql", "html", "htm", "css",
    "scss", "sh", "bash", "bat", "ps1", "swift", "vue", "dart", "kotlin",
)

private fun isTextLikeFile(mime: String, name: String): Boolean {
    if (mime.startsWith("text/")) return true
    val ext = name.substringAfterLast('.', "").lowercase()
    return ext in TEXT_EXTENSIONS
}

internal fun decodeUtf8Strict(bytes: ByteArray): String? = try {
    java.nio.charset.StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
        .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
} catch (e: Exception) {
    null
}

internal fun detectTextCharset(head: ByteArray, truncated: Boolean): Charset {
    if (decodeUtf8Strict(head) != null) return Charsets.UTF_8
    if (truncated) {
        for (drop in 1..3) {
            if (head.size <= drop) break
            if (decodeUtf8Strict(head.copyOf(head.size - drop)) != null) return Charsets.UTF_8
        }
    }
    return Charset.forName("GBK")
}

private fun extractTextPreview(bytes: ByteArray): Pair<String?, Boolean> {
    if (bytes.isEmpty()) return "" to false
    var truncated = bytes.size > INLINE_TEXT_CAP * 3
    val headBytes = if (truncated) bytes.copyOf(INLINE_TEXT_CAP * 3) else bytes
    val charset = detectTextCharset(headBytes, truncated)
    var text = if (charset == Charsets.UTF_8) {
        decodeUtf8Strict(headBytes)
    } else {
        try {
            String(headBytes, charset)
        } catch (e: Exception) {
            null
        }
    } ?: return null to false
    if (text.isNotEmpty()) {
        var nonPrintable = 0
        for (c in text) {
            if (c.code < 0x20 && c != '\t' && c != '\n' && c != '\r') nonPrintable++
        }
        if (nonPrintable * 100 / text.length > 3) return null to false
    }
    if (text.length > INLINE_TEXT_CAP) {
        text = text.substring(0, INLINE_TEXT_CAP)
        truncated = true
    }
    return text to truncated
}

private fun docTextPreview(file: File, kind: FileKind): Pair<String?, Boolean> {
    val text = DocTextCache.get(file, kind) ?: return null to false
    return if (text.length > INLINE_TEXT_CAP) text.take(INLINE_TEXT_CAP) to true else text to false
}

private fun unsupportedFormatNote(name: String, kind: FileKind): String =
    "（无法读取「$name」的内容：${kind.conversionHint}）"

private const val MAX_PDF_EDGE = 1024
private const val PDF_JPEG_QUALITY = 80

private fun renderPdfPages(context: Context, uri: Uri, copyFile: File?): Pair<List<String>, Int> {
    if (android.os.Build.VERSION.SDK_INT < 21) return emptyList<String>() to 0
    return try {
        val pfd = copyFile?.let { f ->
            runCatching {
                android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
            }.getOrNull()
        } ?: context.contentResolver.openFileDescriptor(uri, "r") ?: return emptyList<String>() to 0
        pfd.use { fd ->
            val renderer = android.graphics.pdf.PdfRenderer(fd)
            try {
                val total = renderer.pageCount
                val count = minOf(total, MAX_PDF_PAGES)
                val pages = (0 until count).mapNotNull { i ->
                    val page = renderer.openPage(i)
                    try {
                        val scale = minOf(1f, MAX_PDF_EDGE.toFloat() / max(page.width, page.height))
                        val w = (page.width * scale).toInt().coerceAtLeast(1)
                        val h = (page.height * scale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(0xFFFFFFFF.toInt())
                        page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val out = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.JPEG, PDF_JPEG_QUALITY, out)
                        "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    } finally {
                        page.close()
                    }
                }
                pages to total
            } finally {
                renderer.close()
            }
        }
    } catch (e: Exception) {
        emptyList<String>() to 0
    }
}


private fun queryName(context: Context, uri: Uri): String? = try {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) ?: null else null
    }
} catch (e: Exception) {
    null
}

private fun querySize(context: Context, uri: Uri): Long? = try {
    val fromQuery = context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
    }
    fromQuery ?: context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
} catch (e: Exception) {
    null
}

private fun readAllBytes(context: Context, uri: Uri): ByteArray =
    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: throw IOException("无法读取文件")

private fun toDataUrl(mime: String, bytes: ByteArray): String =
    "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)


private fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    val longest = max(bounds.outWidth, bounds.outHeight)
    while (longest / sample > maxDim * 2) sample *= 2
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
    if (decoded.width <= 0 || decoded.height <= 0) return decoded
    if (max(decoded.width, decoded.height) <= maxDim) return decoded
    val scale = maxDim.toFloat() / max(decoded.width, decoded.height)
    val nw = (decoded.width * scale).toInt().coerceAtLeast(1)
    val nh = (decoded.height * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(decoded, nw, nh, true)
}

private fun compressImageBytes(mime: String, bytes: ByteArray): Pair<String, ByteArray> {
    if (!mime.startsWith("image/") || mime in KEEP_MIME) return mime to bytes
    val bitmap = decodeSampledBitmap(bytes, MAX_IMAGE_DIM)
        ?: return mime to bytes
    val targetMime = if (mime in COMPRESSIBLE_MIME) "image/jpeg" else mime
    val toCompress = if (targetMime == "image/jpeg" && bitmap.hasAlpha()) {
        Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFFFFFFFF.toInt())
            android.graphics.Canvas(this).drawBitmap(bitmap, 0f, 0f, null)
        }
    } else bitmap
    val out = ByteArrayOutputStream()
    toCompress.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
    val compressed = out.toByteArray()
    if (mime == "image/jpeg" && compressed.size >= bytes.size) return mime to bytes
    return targetMime to compressed
}

suspend fun readAttachmentFromUri(context: Context, uri: Uri, kind: String): Attachment =
    withContext(Dispatchers.IO) {
        val name = queryName(context, uri)?.takeIf { it.isNotBlank() }
            ?: if (kind == "image") {
                context.getString(R.string.att_default_image_name)
            } else {
                context.getString(R.string.att_default_file_name)
            }
        val mime = context.contentResolver.getType(uri)?.takeIf { it.isNotBlank() }
            ?: guessMimeByName(name)
        if (isVideoFile(mime, name)) {
            throw IOException("不支持上传视频文件：$name")
        }
        if (kind == "file") {
            val declaredSize = querySize(context, uri)
            if (declaredSize != null && declaredSize > MAX_FILE_BYTES) {
                throw IOException(
                    "文件过大：$name（${formatSize(declaredSize)}，上限 50 MB）",
                )
            }
        }
        val bytes = readAllBytes(context, uri)
        if (isImageFile(mime, name)) {
            return@withContext buildImageAttachment(context, name, mime, bytes)
        }
        if (kind == "file") {
            if (bytes.size > MAX_FILE_BYTES) {
                throw IOException(
                    "文件过大：$name（${formatSize(bytes.size.toLong())}，上限 50 MB）",
                )
            }
            val localPath = copyToAttachmentDir(context, name, bytes)
            val copyFile = localPath?.let { File(it) }?.takeIf { it.isFile }
            val fileKind = copyFile?.let { FileKindProbe.of(it) } ?: FileKindProbe.ofBytes(bytes)
            val isPdf = fileKind == FileKind.Pdf
            val (textPreview, textTruncated) = when {
                fileKind.isExtractableDoc && copyFile != null -> docTextPreview(copyFile, fileKind)
                fileKind.needsConversion -> unsupportedFormatNote(name, fileKind) to false
                isPdf -> null to false
                isTextLikeFile(mime, name) -> extractTextPreview(bytes)
                else -> null to false
            }
            val (pages, pdfTotalPages) = if (isPdf) renderPdfPages(context, uri, copyFile) else emptyList<String>() to 0
            return@withContext Attachment(
                id = UUID.randomUUID().toString(),
                kind = "file",
                name = name,
                mime = mime,
                dataUrl = "",
                size = bytes.size.toLong(),
                textPreview = textPreview,
                textTruncated = textTruncated,
                pages = pages,
                pdfTotalPages = pdfTotalPages,
                localPath = localPath,
            )
        }
        buildImageAttachment(context, name, mime, bytes)
    }

private fun buildImageAttachment(context: Context, name: String, mime: String, bytes: ByteArray): Attachment {
    val originalSize = bytes.size.toLong()
    val (targetMime, outBytes) = compressImageBytes(mime, bytes)
    return Attachment(
        id = UUID.randomUUID().toString(),
        kind = "image",
        name = name,
        mime = targetMime,
        dataUrl = toDataUrl(targetMime, outBytes),
        size = outBytes.size.toLong(),
        originalSize = if (outBytes.size != bytes.size) originalSize else null,
        localPath = copyToAttachmentDir(context, name, bytes, imageExtFor(targetMime)),
    )
}

private fun imageExtFor(mime: String): String = when (mime) {
    "image/jpeg" -> "jpg"
    "image/png" -> "png"
    "image/gif" -> "gif"
    "image/webp" -> "webp"
    "image/bmp" -> "bmp"
    "image/heic" -> "heic"
    "image/heif" -> "heif"
    "image/svg+xml" -> "svg"
    else -> "png"
}

internal fun attachmentFileDir(context: Context): File =
    File(context.filesDir, "attachments").apply { mkdirs() }

private fun copyToAttachmentDir(
    context: Context,
    name: String,
    bytes: ByteArray,
    fallbackExt: String = "txt",
): String? = try {
    val ext = name.substringAfterLast('.', "").lowercase().ifBlank { fallbackExt }
    val target = File(attachmentFileDir(context), "${UUID.randomUUID()}.$ext")
    target.writeBytes(bytes)
    target.absolutePath
} catch (e: Exception) {
    null
}

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "svg", "ico")

private fun isImageFile(mime: String, name: String): Boolean {
    if (mime.startsWith("image/")) return true
    return name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS
}

private val VIDEO_EXTENSIONS = setOf(
    "mp4", "avi", "mkv", "mov", "wmv", "flv", "webm", "m4v", "3gp", "3g2",
    "mpg", "mpeg", "m2ts", "mts", "ts", "vob", "ogv", "rm", "rmvb",
)

private fun isVideoFile(mime: String, name: String): Boolean {
    if (mime.startsWith("video/")) return true
    return name.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS
}

private fun guessMimeByName(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "bmp" -> "image/bmp"
    "heic" -> "image/heic"
    "heif" -> "image/heif"
    "svg" -> "image/svg+xml"
    "ico" -> "image/x-icon"
    "pdf" -> "application/pdf"
    "txt", "text", "log", "md", "markdown", "csv", "tsv", "json", "xml", "yaml", "yml",
    "ini", "conf", "cfg", "properties", "toml", "env", "html", "htm", "css", "scss",
    "js", "mjs", "cjs", "ts", "jsx", "tsx", "py", "java", "kt", "kts", "c", "h",
    "cpp", "hpp", "cc", "go", "rs", "rb", "php", "sql", "sh", "bash", "bat", "ps1",
    "swift", "vue", "dart", "gradle",
    -> "text/plain"
    else -> "application/octet-stream"
}

fun attachmentDisplaySize(att: Attachment): String {
    val bytes = if (att.kind == "image") (att.originalSize ?: att.size) else att.size
    return formatSize(bytes)
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${(bytes * 10 / 1024) / 10.0} KB"
    else -> "${(bytes * 10 / (1024 * 1024)) / 10.0} MB"
}

private val thumbBitmapCache = object : android.util.LruCache<String, Bitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

fun decodeDataUrlBitmapCached(dataUrl: String, maxEdge: Int): Bitmap? {
    if (maxEdge <= 0 || maxEdge > 512) return decodeDataUrlBitmap(dataUrl, maxEdge)
    val key = "$maxEdge:${dataUrl.length}:${dataUrl.hashCode()}"
    thumbBitmapCache.get(key)?.let { return it }
    val bmp = decodeDataUrlBitmap(dataUrl, maxEdge) ?: return null
    thumbBitmapCache.put(key, bmp)
    return bmp
}

fun decodeDataUrlBitmap(dataUrl: String, maxEdge: Int = 0): Bitmap? {
    val comma = dataUrl.indexOf(',')
    if (comma < 0) return null
    val b64 = dataUrl.substring(comma + 1)
    val bytes = try {
        Base64.decode(b64, Base64.DEFAULT)
    } catch (e: Exception) {
        return null
    }
    return try {
        if (maxEdge <= 0) {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
            var sample = 1
            while (bounds.outWidth / sample > maxEdge || bounds.outHeight / sample > maxEdge) sample *= 2
            BitmapFactory.decodeByteArray(
                bytes, 0, bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample },
            )
        }
    } catch (e: Exception) {
        null
    }
}