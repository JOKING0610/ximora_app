package com.joking.jstudio_app.agent.tools

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.util.Base64
import android.webkit.MimeTypeMap
import com.joking.jstudio_app.agent.ImageCapableTool
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

object ContentTools {
    fun all(): List<Tool> = listOf(
        ArchiveTool(),
        ViewImageTool(),
        MediaProbeTool(),
        SearchWorkspaceTool(),
    )
}


class ArchiveTool : Tool {

    override val name: String = "archive"

    override val description: String =
        "工作区压缩包操作。action=zip/unzip/list（默认 list）。source 为工作区内的文件或目录；" +
            "zip 时 target 默认同名 .zip，可用 paths 指定要打包的相对子路径（相对 source，为空=全部），" +
            "overwrite 控制是否覆盖已存在的目标；unzip 时 target 默认解压到压缩包同名目录，" +
            "每个条目都会校验路径必须落在目标目录内（拒绝 Zip Slip），overwrite=false 时跳过已存在文件；" +
            "list 列出条目名/大小/压缩大小/时间。上限 5000 条目、500MB。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                putJsonArray("enum") {
                    add(JsonPrimitive("zip"))
                    add(JsonPrimitive("unzip"))
                    add(JsonPrimitive("list"))
                }
                put("description", "操作类型，默认 list")
            }
            putJsonObject("source") {
                put("type", "string")
                put("description", "源文件或目录：工作区内相对路径，或 ximora/workspace 下绝对路径")
            }
            putJsonObject("target") {
                put("type", "string")
                put("description", "目标路径（zip 为输出压缩包；unzip 为解压目录）；省略时按源文件自动命名")
            }
            putJsonObject("paths") {
                put("type", "array")
                putJsonObject("items") { put("type", "string") }
                put("description", "zip 可选：要打包的相对子路径列表（相对 source）；为空表示打包整个 source")
            }
            putJsonObject("overwrite") {
                put("type", "boolean")
                put("description", "是否覆盖已存在内容，默认 false")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("source")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String =
        withContext(Dispatchers.IO) {
            val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
                ?: return@withContext AgentWorkspace.MISSING_HINT
            val action = argAction(args, "zip", "unzip", "list", default = "list")
            val rawSource = AgentWorkspace.pickArg(args, listOf("source", "path", "file", "filename"))
                ?: return@withContext "缺少 source：请提供工作区内的文件或目录路径。"
            val source = AgentWorkspace.resolveToolPath(ws, rawSource)
                ?: return@withContext "source 不合法：只接受工作区内相对路径或 ximora/workspace 下绝对路径。"
            when (action) {
                "zip" -> zip(ctx, ws, source, args)
                "unzip" -> unzip(ctx, ws, source, args)
                else -> listArchive(ws, source)
            }
        }

    private fun zip(ctx: ToolContext, ws: File, source: File, args: Map<String, Any?>): String {
        if (!source.exists()) return "source 不存在：${displayPath(source, ws)}"
        val overwrite = args["overwrite"] as? Boolean ?: false
        val rawTarget = (args["target"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val target = if (rawTarget != null) {
            AgentWorkspace.resolveToolPath(ws, rawTarget)
                ?: return "target 不合法：只接受工作区内路径，或 ximora/workspace 下绝对路径。"
        } else {
            defaultZipTarget(source)
        }
        if (!insideWorkspaceRoot(target)) return "target 必须位于 ximora/workspace 内。"
        val sourceCanonical = runCatching { source.canonicalPath }.getOrNull()
        val targetCanonical = runCatching { target.canonicalPath }.getOrNull()
        if (sourceCanonical != null && sourceCanonical == targetCanonical) {
            return "target 与 source 相同：请指定不同的输出路径。"
        }
        if (target.exists()) {
            if (!overwrite) {
                return "目标已存在：${displayPath(target, ws)}。如需覆盖请传 overwrite=true。"
            }
            if (target.isDirectory) return "target 是目录，无法作为压缩包输出：${displayPath(target, ws)}"
            if (!target.delete()) return "无法覆盖已存在的目标文件：${displayPath(target, ws)}"
        }

        val filters = argStringList(args, "paths")
        val files = ArrayList<File>()
        if (source.isFile) {
            files.add(source)
        } else if (filters.isEmpty()) {
            val iterator = source.walkTopDown().filter { it.isFile }.iterator()
            while (iterator.hasNext()) {
                files.add(iterator.next())
                if (files.size > MAX_ENTRIES) break
            }
        } else {
            filters.forEach { rel ->
                val item = AgentWorkspace.resolveIn(source, rel) ?: return@forEach
                if (item.isFile) {
                    files.add(item)
                } else if (item.isDirectory) {
                    item.walkTopDown().filter { it.isFile }.forEach { files.add(it) }
                }
            }
        }

        val targetPath = targetCanonical
        val selected = files
            .filter { f -> targetPath == null || runCatching { f.canonicalPath != targetPath }.getOrDefault(true) }
            .distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
        if (selected.isEmpty()) return "没有可打包的文件（source 为空或 paths 未命中）。"
        if (selected.size > MAX_ENTRIES) {
            return "压缩中止：文件数 ${selected.size} 超过上限 $MAX_ENTRIES。"
        }
        val totalBytes = selected.sumOf { it.length().coerceAtLeast(0L) }
        if (totalBytes > MAX_BYTES) {
            return "压缩中止：原始大小 ${formatSize(totalBytes)} 超过上限 ${formatSize(MAX_BYTES)}。"
        }
        target.parentFile?.mkdirs()

        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(target))).use { zos ->
                selected.forEachIndexed { index, file ->
                    ctx.checkCancelled()
                    if (index % 50 == 0) {
                        ctx.emitProgress("正在压缩 ${index + 1}/${selected.size}", (index * 90 / selected.size))
                    }
                    val entryName = if (source.isFile) {
                        source.name
                    } else {
                        runCatching {
                            file.relativeTo(source).path.replace('\\', '/')
                        }.getOrElse { file.name }
                    }
                    val entry = ZipEntry(entryName)
                    if (file.lastModified() > 0) entry.time = file.lastModified()
                    zos.putNextEntry(entry)
                    FileInputStream(file).use { input -> copyTo(input, zos) }
                    zos.closeEntry()
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            runCatching { target.delete() }
            throw e
        } catch (e: Exception) {
            runCatching { target.delete() }
            return "压缩失败：${e.message ?: e.javaClass.simpleName}"
        }
        ctx.emitProgress("压缩完成", 100)
        return "已创建 ZIP：${displayPath(target, ws)}（${selected.size} 个文件，原始 ${formatSize(totalBytes)}，" +
            "压缩包 ${formatSize(target.length())}）"
    }

    private fun unzip(ctx: ToolContext, ws: File, source: File, args: Map<String, Any?>): String {
        if (!source.isFile) return "unzip 需要一个 ZIP 文件：${displayPath(source, ws)}"
        val overwrite = args["overwrite"] as? Boolean ?: false
        val rawTarget = (args["target"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val target = if (rawTarget != null) {
            AgentWorkspace.resolveToolPath(ws, rawTarget)
                ?: return "target 不合法：只接受工作区内路径，或 ximora/workspace 下绝对路径。"
        } else {
            defaultUnzipTarget(source)
        }
        if (!insideWorkspaceRoot(target)) return "target 必须位于 ximora/workspace 内。"
        if (target.exists() && !target.isDirectory) {
            return "target 已存在且不是目录：${displayPath(target, ws)}"
        }
        if (!target.isDirectory && !target.mkdirs()) {
            return "无法创建解压目录：${displayPath(target, ws)}"
        }
        val targetCanonical = runCatching { target.canonicalPath }.getOrNull()
            ?: return "无法解析解压目录路径。"

        var entries = 0
        var extracted = 0
        var skipped = 0
        var rejected = 0
        var totalBytes = 0L
        try {
            ZipInputStream(BufferedInputStream(FileInputStream(source))).use { zin ->
                while (true) {
                    ctx.checkCancelled()
                    val entry = zin.nextEntry ?: break
                    entries++
                    if (entries > MAX_ENTRIES) {
                        throw LimitExceeded("解压中止：条目数超过上限 $MAX_ENTRIES")
                    }
                    val safeName = entry.name.replace('\\', '/')
                    if (safeName.isBlank()) {
                        zin.closeEntry()
                        continue
                    }
                    val dest = runCatching { File(target, safeName).canonicalFile }.getOrNull()
                    if (dest == null || (dest.path != targetCanonical &&
                            !dest.path.startsWith(targetCanonical + File.separator))
                    ) {
                        rejected++
                        zin.closeEntry()
                        continue
                    }
                    if (entry.isDirectory) {
                        dest.mkdirs()
                        zin.closeEntry()
                        continue
                    }
                    dest.parentFile?.mkdirs()
                    if (dest.isDirectory || (dest.exists() && !overwrite)) {
                        skipped++
                        zin.closeEntry()
                        continue
                    }
                    BufferedOutputStream(FileOutputStream(dest)).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = zin.read(buffer)
                            if (read < 0) break
                            totalBytes += read
                            if (totalBytes > MAX_BYTES) {
                                throw LimitExceeded("解压中止：解压后大小超过上限 ${formatSize(MAX_BYTES)}")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                    zin.closeEntry()
                    extracted++
                }
            }
        } catch (e: LimitExceeded) {
            return "${e.message}（已解压 $extracted 个文件，可能不完整）。"
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            return "解压失败：${e.message ?: e.javaClass.simpleName}（已解压 $extracted 个文件，可能不完整）"
        }
        return "解压完成：$extracted 个文件 → ${displayPath(target, ws)}" +
            "（跳过 $skipped 个已存在文件，拒绝 $rejected 个越界条目，共 ${formatSize(totalBytes)}）。"
    }

    private fun listArchive(ws: File, source: File): String {
        if (!source.isFile) return "list 需要一个 ZIP 文件：${displayPath(source, ws)}"
        return try {
            ZipFile(source).use { zip ->
                val entries = zip.entries()
                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                val lines = StringBuilder()
                var count = 0
                var totalSize = 0L
                var totalCompressed = 0L
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    count++
                    totalSize += entry.size.coerceAtLeast(0L)
                    totalCompressed += entry.compressedSize.coerceAtLeast(0L)
                    if (count <= MAX_LIST_LINES) {
                        val time = if (entry.time > 0) fmt.format(Date(entry.time)) else "未知时间"
                        lines.append(count).append(") ").append(entry.name)
                            .append("（").append(formatSize(entry.size.coerceAtLeast(0L)))
                            .append(" / 压缩后 ").append(formatSize(entry.compressedSize.coerceAtLeast(0L)))
                            .append("，").append(time).append("）\n")
                    }
                }
                buildString {
                    append("ZIP 条目：${displayPath(source, ws)}，共 $count 项，")
                    append("原始 ${formatSize(totalSize)}，压缩后 ${formatSize(totalCompressed)}\n")
                    append(lines)
                    if (count == 0) append("（空压缩包）")
                    else if (count > MAX_LIST_LINES) append("（条目过多，仅显示前 $MAX_LIST_LINES 项）")
                }.trimEnd()
            }
        } catch (e: Exception) {
            "读取 ZIP 失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun defaultZipTarget(source: File): File {
        if (source.isDirectory) return File(source.parentFile, "${source.name}.zip")
        val base = source.nameWithoutExtension.ifBlank { source.name }
        var target = File(source.parentFile, "$base.zip")
        if (runCatching { target.canonicalPath == source.canonicalPath }.getOrDefault(false)) {
            target = File(source.parentFile, "${base}_copy.zip")
        }
        return target
    }

    private fun defaultUnzipTarget(source: File): File {
        val base = source.nameWithoutExtension.ifBlank { source.name }
        return if (base == source.name) File(source.parentFile, "${source.name}_unzipped")
        else File(source.parentFile, base)
    }

    private fun insideWorkspaceRoot(file: File): Boolean = runCatching {
        val root = AgentWorkspace.root().canonicalPath
        val target = file.canonicalPath
        target.startsWith(root + File.separator)
    }.getOrDefault(false)

    private class LimitExceeded(message: String) : Exception(message)

    private companion object {
        const val MAX_ENTRIES = 5000
        const val MAX_BYTES = 500L * 1024 * 1024
        const val MAX_LIST_LINES = 500
    }
}


class ViewImageTool : ImageCapableTool {

    override val name: String = "view_image"

    override val description: String =
        "查看并理解工作区或应用内的图片。path 为工作区内相对/绝对路径，也可传应用内附件或生成图片的绝对路径；" +
            "max_side 为输出最长边（默认 1536，范围 256-4096），quality 为 JPEG 质量（默认 85，范围 1-100）。" +
            "图片会先按 EXIF 校正方向再等比缩放压缩后随结果返回，供你直接识别内容。" +
            "文件必须存在且是可解码的图片。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("path") {
                put("type", "string")
                put("description", "图片路径：工作区内相对/绝对路径，或应用内附件/生成图片绝对路径")
            }
            putJsonObject("max_side") {
                put("type", "integer")
                put("description", "输出图片最长边像素，默认 1536，范围 256-4096")
            }
            putJsonObject("quality") {
                put("type", "integer")
                put("description", "JPEG 压缩质量，默认 85，范围 1-100")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("path")) }
    }

    override suspend fun executeWithImages(
        args: Map<String, Any?>,
        ctx: ToolContext,
    ): Pair<String, List<String>> = withContext(Dispatchers.IO) {
        val raw = AgentWorkspace.pickFileArg(args)
            ?: return@withContext "缺少 path：请提供图片路径。" to emptyList<String>()
        val lookup = lookupReadableFile(ctx, raw)
        if (lookup is ReadLookup.Err) return@withContext lookup.message to emptyList<String>()
        val file = (lookup as ReadLookup.Ok).file
        if (!file.isFile) return@withContext "文件不存在：${file.absolutePath}" to emptyList<String>()

        val maxSide = argInt(args, "max_side", 1536).coerceIn(256, 4096)
        val quality = argInt(args, "quality", 85).coerceIn(1, 100)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return@withContext "「${file.name}」不是可识别的图片或解码失败。" to emptyList<String>()
        }
        var sample = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / (sample * 2) >= maxSide) sample *= 2
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return@withContext "「${file.name}」解码失败（可能已损坏或格式不受支持）。" to emptyList<String>()

        ctx.checkCancelled()
        val orientation = runCatching {
            readExif(file)?.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val oriented = applyOrientation(decoded, orientation)
        val scaled = if (maxOf(oriented.width, oriented.height) > maxSide) {
            val ratio = maxSide.toFloat() / maxOf(oriented.width, oriented.height)
            Bitmap.createScaledBitmap(
                oriented,
                (oriented.width * ratio).toInt().coerceAtLeast(1),
                (oriented.height * ratio).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            oriented
        }

        val flattened = if (scaled.hasAlpha()) {
            Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(scaled, 0f, 0f, null)
            }
        } else {
            scaled
        }
        val out = ByteArrayOutputStream()
        if (!flattened.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
            return@withContext "「${file.name}」JPEG 编码失败。" to emptyList<String>()
        }
        val jpeg = out.toByteArray()
        val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(jpeg, Base64.NO_WRAP)

        val text = buildString {
            append("已查看图片「${file.name}」：")
            append("原图 ${bounds.outWidth}x${bounds.outHeight}（${formatSize(file.length())}），")
            append("输出 ${flattened.width}x${flattened.height} JPEG（质量 $quality，约 ${formatSize(jpeg.size.toLong())}）")
            if (orientation != ExifInterface.ORIENTATION_NORMAL) append("，已按 EXIF 方向校正")
            append("。")
        }
        text to listOf(dataUrl)
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }
}


class MediaProbeTool : Tool {

    override val name: String = "media_probe"

    override val description: String =
        "只读探测媒体文件元数据。path 为工作区/应用内文件路径；sections 可选 general/audio/video/image/exif，" +
            "默认全部。音视频用 MediaMetadataRetriever 返回时长、码率、MIME、宽高、旋转、标题、艺术家、专辑、日期；" +
            "图片用 ExifInterface 返回拍摄时间、方向、尺寸等。不修改文件。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("path") {
                put("type", "string")
                put("description", "媒体文件路径：工作区内相对/绝对路径，或应用内文件绝对路径")
            }
            putJsonObject("sections") {
                put("type", "array")
                putJsonObject("items") { put("type", "string") }
                put("description", "要返回的段落：general/audio/video/image/exif，默认全部")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("path")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String =
        withContext(Dispatchers.IO) {
            val raw = AgentWorkspace.pickFileArg(args)
                ?: return@withContext "缺少 path：请提供媒体文件路径。"
            val lookup = lookupReadableFile(ctx, raw)
            if (lookup is ReadLookup.Err) return@withContext lookup.message
            val file = (lookup as ReadLookup.Ok).file
            if (!file.isFile) return@withContext "文件不存在：${file.absolutePath}"

            val requested = argStringList(args, "sections")
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .ifEmpty { DEFAULT_SECTIONS }
            val sections = requested.toSet()

            val metaValues = HashMap<Int, String?>()
            var retrieverError: String? = null
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                META_KEYS.forEach { key ->
                    metaValues[key] = runCatching { retriever.extractMetadata(key) }.getOrNull()
                }
            } catch (e: Exception) {
                retrieverError = e.message ?: e.javaClass.simpleName
            } finally {
                runCatching { retriever.release() }
            }
            val meta: (Int) -> String? = { key -> metaValues[key] }

            val retrieverMime = meta(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
            val extMime = MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(file.extension.lowercase(Locale.ROOT))
            val mime = retrieverMime ?: extMime ?: "application/octet-stream"
            val isImage = FileKindProbe.of(file) == FileKind.Image || mime.startsWith("image/")
            val hasVideo = meta(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val hasAudio = meta(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"

            buildString {
                appendLine("媒体探测：${file.name}")
                if (retrieverError != null) {
                    appendLine("（MediaMetadataRetriever 读取失败：$retrieverError）")
                }
                if ("general" in sections) {
                    val typeLabel = when {
                        hasVideo -> "视频"
                        hasAudio -> "音频"
                        isImage -> "图片"
                        else -> "未知/其他"
                    }
                    appendLine("[general]")
                    appendLine("类型：$typeLabel")
                    appendLine("大小：${formatSize(file.length())}")
                    appendLine("MIME：$mime")
                }
                if ("audio" in sections) {
                    val lines = buildList {
                        meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let {
                            add("时长：${formatMediaDuration(it)}")
                        }
                        meta(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let {
                            add("码率：$it bps")
                        }
                        meta(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }?.let { add("标题：$it") }
                        meta(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }?.let { add("艺术家：$it") }
                        meta(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }?.let { add("专辑：$it") }
                        meta(MediaMetadataRetriever.METADATA_KEY_DATE)?.takeIf { it.isNotBlank() }?.let { add("日期：$it") }
                    }
                    appendLine("[audio]")
                    if (lines.isEmpty()) appendLine("（未检测到音频元数据）") else lines.forEach { appendLine(it) }
                }
                if ("video" in sections) {
                    val lines = buildList {
                        val w = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                        val h = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                        if (w != null && h != null && w > 0 && h > 0) add("尺寸：${w}x$h")
                        meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()?.let {
                            add("旋转：$it°")
                        }
                        meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let {
                            add("时长：${formatMediaDuration(it)}")
                        }
                        meta(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let {
                            add("码率：$it bps")
                        }
                    }
                    appendLine("[video]")
                    if (lines.isEmpty()) appendLine("（未检测到视频流）") else lines.forEach { appendLine(it) }
                }
                if ("image" in sections) {
                    appendLine("[image]")
                    if (!isImage) {
                        appendLine("（不是图片文件）")
                    } else {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(file.absolutePath, bounds)
                        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                            appendLine("尺寸：${bounds.outWidth}x${bounds.outHeight}")
                        } else {
                            appendLine("尺寸：解码失败")
                        }
                        appendLine("MIME：$mime")
                    }
                }
                if ("exif" in sections) {
                    appendLine("[exif]")
                    if (!isImage) {
                        appendLine("（非图片文件，无 EXIF）")
                    } else {
                        val exif = readExif(file)
                        if (exif == null) {
                            appendLine("（无法读取 EXIF）")
                        } else {
                            val taken = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                            appendLine("拍摄时间：${taken?.takeIf { it.isNotBlank() } ?: "未知"}")
                            val orientation = runCatching {
                                exif.getAttributeInt(
                                    ExifInterface.TAG_ORIENTATION,
                                    ExifInterface.ORIENTATION_NORMAL,
                                )
                            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                            appendLine("方向：${orientationLabel(orientation)}（$orientation）")
                            exif.getAttribute(ExifInterface.TAG_MAKE)?.takeIf { it.isNotBlank() }?.let {
                                appendLine("厂商：$it")
                            }
                            exif.getAttribute(ExifInterface.TAG_MODEL)?.takeIf { it.isNotBlank() }?.let {
                                appendLine("型号：$it")
                            }
                        }
                    }
                }
            }.trimEnd()
        }

    private companion object {
        val DEFAULT_SECTIONS = listOf("general", "audio", "video", "image", "exif")

        val META_KEYS = intArrayOf(
            MediaMetadataRetriever.METADATA_KEY_DURATION,
            MediaMetadataRetriever.METADATA_KEY_BITRATE,
            MediaMetadataRetriever.METADATA_KEY_MIMETYPE,
            MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH,
            MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT,
            MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION,
            MediaMetadataRetriever.METADATA_KEY_TITLE,
            MediaMetadataRetriever.METADATA_KEY_ARTIST,
            MediaMetadataRetriever.METADATA_KEY_ALBUM,
            MediaMetadataRetriever.METADATA_KEY_DATE,
            MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO,
            MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO,
        )
    }
}


class SearchWorkspaceTool : Tool {

    override val name: String = "search_workspace"

    override val description: String =
        "递归搜索工作区内的文本内容。query 必填，逗号分隔多个关键词（任一命中即算）；path 限定搜索目录/文件；" +
            "glob 过滤文件名/相对路径（如 *.kt、src/**/*.md）；regex=true 时按正则匹配；" +
            "case_sensitive 默认 false；context_lines 为上下文行数（0-5，默认 2）；max_results 为命中行上限" +
            "（1-500，默认 100）；max_files 为最多扫描文件数（1-500，默认 200）。" +
            "自动跳过 .git、二进制文件与大于 2MB 的文件；结果按文件分组，格式 path:line: text，并标注总数与截断情况。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("query") {
                put("type", "string")
                put("description", "搜索关键词，逗号分隔可多个（任一命中即算），必填")
            }
            putJsonObject("path") {
                put("type", "string")
                put("description", "搜索目录或文件（工作区内相对路径；省略=当前工作区根）")
            }
            putJsonObject("glob") {
                put("type", "string")
                put("description", "文件名/相对路径通配符过滤，如 *.kt 或 src/**/*.md")
            }
            putJsonObject("regex") {
                put("type", "boolean")
                put("description", "true 时按正则表达式匹配，默认 false")
            }
            putJsonObject("case_sensitive") {
                put("type", "boolean")
                put("description", "是否区分大小写，默认 false")
            }
            putJsonObject("context_lines") {
                put("type", "integer")
                put("description", "每条命中前后展示的上下文行数，默认 2，范围 0-5")
            }
            putJsonObject("max_results") {
                put("type", "integer")
                put("description", "命中行上限，默认 100，范围 1-500")
            }
            putJsonObject("max_files") {
                put("type", "integer")
                put("description", "最多扫描文件数，默认 200，范围 1-500")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("query")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String =
        withContext(Dispatchers.IO) {
            val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
                ?: return@withContext AgentWorkspace.MISSING_HINT
            val rawQuery = (args["query"] as? String)?.trim().orEmpty()
            if (rawQuery.isEmpty()) return@withContext "缺少 query：请提供要搜索的关键词（逗号分隔可多个）。"
            val keywords = rawQuery.split(',', '，').map { it.trim() }.filter { it.isNotEmpty() }
            if (keywords.isEmpty()) return@withContext "query 中没有有效关键词。"

            val caseSensitive = args["case_sensitive"] as? Boolean ?: false
            val useRegex = args["regex"] as? Boolean ?: false
            val contextLines = argInt(args, "context_lines", 2).coerceIn(0, 5)
            val maxResults = argInt(args, "max_results", 100).coerceIn(1, 500)
            val maxFiles = argInt(args, "max_files", 200).coerceIn(1, 500)
            val glob = (args["glob"] as? String)?.trim()?.takeIf { it.isNotEmpty() }

            val patterns: List<Regex>? = if (useRegex) {
                try {
                    keywords.map {
                        Regex(it, if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
                    }
                } catch (e: Exception) {
                    return@withContext "正则表达式无效：${e.message ?: e.javaClass.simpleName}"
                }
            } else null
            val globRegex = glob?.let { compileGlob(it, caseSensitive) }

            val rawPath = (args["path"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            val root = if (rawPath == null) {
                ws
            } else {
                AgentWorkspace.resolveToolPath(ws, rawPath)
                    ?: AgentWorkspace.resolveIn(AgentWorkspace.root(), rawPath)
                    ?: return@withContext "path 不合法：请使用工作区内相对路径或跨工作区路径。"
            }
            if (!root.exists()) return@withContext "path 不存在：${displayPath(root, ws)}"

            val files = ArrayList<File>()
            var filesTruncated = false
            if (root.isFile) {
                files.add(root)
            } else {
                val iterator = root.walkTopDown()
                    .onEnter { dir -> dir.name != ".git" }
                    .filter { it.isFile && it.name != ".nomedia" }
                    .iterator()
                while (iterator.hasNext()) {
                    ctx.checkCancelled()
                    if (files.size >= maxFiles) {
                        filesTruncated = true
                        break
                    }
                    files.add(iterator.next())
                }
            }

            fun lineMatches(line: String): Boolean {
                if (patterns != null) return patterns.any { it.containsMatchIn(line) }
                return keywords.any { line.contains(it, ignoreCase = !caseSensitive) }
            }

            val grouped = StringBuilder()
            var matchCount = 0
            var truncated = false
            var skippedBinary = 0
            var skippedLarge = 0
            var scanned = 0

            fileLoop@ for (file in files) {
                ctx.checkCancelled()
                val nameMatchesGlob = globRegex == null || globRegex.matches(file.name)
                val rel = if (root.isFile) {
                    file.name
                } else {
                    runCatching { file.relativeTo(root).path.replace('\\', '/') }
                        .getOrElse { file.name }
                }
                val globOk = globRegex == null || globRegex.matches(rel) ||
                    (!(glob?.contains('/') ?: true) && nameMatchesGlob)
                if (!globOk) continue
                if (file.length() > MAX_FILE_BYTES) {
                    skippedLarge++
                    continue
                }
                if (looksBinary(file)) {
                    skippedBinary++
                    continue
                }
                val bytes = runCatching { file.readBytes() }.getOrNull() ?: continue
                if (bytes.isEmpty()) continue
                scanned++
                val text = decodeText(bytes)
                if (text.isEmpty()) continue
                val lines = text.split('\n')
                var printedUntil = -1
                var headerWritten = false
                for (index in lines.indices) {
                    val line = lines[index].removeSuffix("\r")
                    if (!lineMatches(line)) continue
                    if (matchCount >= maxResults) {
                        truncated = true
                        break@fileLoop
                    }
                    matchCount++
                    val relPath = rel
                    if (!headerWritten) {
                        if (grouped.isNotEmpty()) grouped.append('\n')
                        grouped.append("## ").append(relPath).append('\n')
                        headerWritten = true
                    }
                    val from = (index - contextLines).coerceAtLeast(0)
                    val to = (index + contextLines).coerceAtMost(lines.lastIndex)
                    for (j in from..to) {
                        if (j != index && j <= printedUntil) continue
                        val contextLine = lines[j].removeSuffix("\r").take(MAX_LINE_CHARS)
                        if (j == index) {
                            grouped.append(relPath).append(':').append(j + 1).append(": ")
                                .append(contextLine).append('\n')
                        } else {
                            grouped.append(relPath).append(':').append(j + 1).append("- ")
                                .append(contextLine).append('\n')
                        }
                    }
                    if (to > printedUntil) printedUntil = to
                }
            }

            buildString {
                append("搜索「").append(keywords.joinToString("、")).append("」")
                if (useRegex) append("（正则）")
                append(" 于 ").append(displayPath(root, ws)).append('\n')
                append("扫描 $scanned 个文本文件")
                if (filesTruncated) append("（已达 max_files=$maxFiles 上限，可能还有未扫描文件）")
                append("；命中 $matchCount 行")
                if (truncated) append("（已达 max_results=$maxResults 上限，结果被截断）")
                append('\n')
                if (skippedBinary > 0 || skippedLarge > 0) {
                    append("已跳过：二进制 $skippedBinary 个、过大(>2MB) $skippedLarge 个\n")
                }
                if (grouped.isEmpty()) {
                    append("没有找到匹配内容。")
                } else {
                    append('\n').append(grouped)
                    if (truncated) append("\n（结果已截断，请缩小范围或提高 max_results）")
                }
            }.trimEnd()
        }

    private fun looksBinary(file: File): Boolean = runCatching {
        file.inputStream().use { input ->
            val buffer = ByteArray(8000)
            var read = 0
            while (read < buffer.size) {
                val n = input.read(buffer, read, buffer.size - read)
                if (n < 0) break
                read += n
            }
            var hasZero = false
            for (i in 0 until read) {
                if (buffer[i] == 0.toByte()) {
                    hasZero = true
                    break
                }
            }
            hasZero
        }
    }.getOrDefault(true)

    private fun compileGlob(glob: String, caseSensitive: Boolean): Regex {
        val sb = StringBuilder("^")
        var i = 0
        while (i < glob.length) {
            val c = glob[i]
            when {
                c == '*' && i + 1 < glob.length && glob[i + 1] == '*' -> {
                    sb.append(".*")
                    i += 2
                    continue
                }
                c == '*' -> sb.append("[^/]*")
                c == '?' -> sb.append("[^/]")
                else -> sb.append(Regex.escape(c.toString()))
            }
            i++
        }
        sb.append('$')
        return Regex(sb.toString(), if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
    }

    private fun decodeText(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
    } catch (e: Exception) {
        try {
            String(bytes, Charset.forName("GBK"))
        } catch (e2: Exception) {
            String(bytes, Charsets.ISO_8859_1)
        }
    }

    private companion object {
        const val MAX_FILE_BYTES = 2L * 1024 * 1024
        const val MAX_LINE_CHARS = 300
    }
}


private sealed interface ReadLookup {
    data class Ok(val file: File) : ReadLookup
    data class Err(val message: String) : ReadLookup
}

private suspend fun lookupReadableFile(ctx: ToolContext, raw: String): ReadLookup {
    var value = raw.trim().replace('\\', '/')
    if (value.startsWith("file://")) value = value.removePrefix("file://")
    if (value.startsWith("/")) {
        val file = File(value)
        if (!isAppReadable(ctx, file)) {
            return ReadLookup.Err("只允许访问工作区或应用内部目录中的文件：$raw")
        }
        return ReadLookup.Ok(file)
    }
    val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
        ?: return ReadLookup.Err(AgentWorkspace.MISSING_HINT)
    AgentWorkspace.resolveToolPath(ws, raw)?.let { return ReadLookup.Ok(it) }
    return ReadLookup.Err("路径不合法：「$raw」。请使用工作区内相对路径或绝对路径。")
}

private fun readExif(file: File): ExifInterface? = runCatching {
    file.inputStream().use { ExifInterface(it) }
}.getOrNull()

private fun isAppReadable(ctx: ToolContext, file: File): Boolean = runCatching {
    val target = file.canonicalPath
    val roots = listOf(
        AgentWorkspace.root().canonicalPath,
        ctx.appContext.filesDir.canonicalPath,
        ctx.appContext.cacheDir.canonicalPath,
    )
    roots.any { target == it || target.startsWith(it + File.separator) }
}.getOrDefault(false)

private fun argInt(args: Map<String, Any?>, key: String, default: Int): Int = when (val v = args[key]) {
    is Number -> v.toInt()
    is String -> v.trim().toIntOrNull() ?: default
    else -> default
}

private fun argStringList(args: Map<String, Any?>, key: String): List<String> = when (val v = args[key]) {
    is List<*> -> v.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
    is String -> v.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    else -> emptyList()
}

private fun copyTo(input: InputStream, output: OutputStream): Long {
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        output.write(buffer, 0, read)
        total += read
    }
    return total
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    bytes >= 1024 -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

private fun formatMediaDuration(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000
    val hours = totalSeconds / 3600
    val minutes = totalSeconds % 3600 / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

private fun orientationLabel(orientation: Int): String = when (orientation) {
    ExifInterface.ORIENTATION_NORMAL -> "正常"
    ExifInterface.ORIENTATION_ROTATE_90 -> "顺时针 90°"
    ExifInterface.ORIENTATION_ROTATE_180 -> "180°"
    ExifInterface.ORIENTATION_ROTATE_270 -> "顺时针 270°"
    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> "水平翻转"
    ExifInterface.ORIENTATION_FLIP_VERTICAL -> "垂直翻转"
    ExifInterface.ORIENTATION_TRANSPOSE -> "转置"
    ExifInterface.ORIENTATION_TRANSVERSE -> "反转置"
    else -> "未知"
}
