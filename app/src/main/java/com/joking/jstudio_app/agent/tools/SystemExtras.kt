package com.joking.jstudio_app.agent.tools

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.util.ToolFilePickerBridge
import java.io.File
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request

object SystemExtras {
    fun all(): List<Tool> = listOf(
        UsageStatsTool(),
        NetworkDiagTool(),
        MediaLibraryTool(),
        PickFileTool(),
        OpenFileTool(),
    )
}


class UsageStatsTool : Tool {

    override val name: String = "usage_stats"

    override val description: String =
        "查询各应用的前台使用时长。period=today/yesterday/week/month/custom（默认 today），" +
            "custom 需 start/end（毫秒时间戳）；可选 app 按包名过滤；limit 为返回的 Top 应用数（默认 20）。" +
            "返回统计区间内的总前台时长与按前台时长排序的应用列表（包名、应用名、前台时长、最后使用时间）。" +
            "需要「使用情况访问」权限，未授权时按提示引导用户授权。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("period") {
                put("type", "string")
                putJsonArray("enum") {
                    add(JsonPrimitive("today"))
                    add(JsonPrimitive("yesterday"))
                    add(JsonPrimitive("week"))
                    add(JsonPrimitive("month"))
                    add(JsonPrimitive("custom"))
                }
                put("description", "统计范围：today/yesterday/week/month/custom，默认 today；custom 需 start+end")
            }
            putJsonObject("start") {
                put("type", "integer")
                put("description", "自定义起始时间（毫秒时间戳），period=custom 时必填")
            }
            putJsonObject("end") {
                put("type", "integer")
                put("description", "自定义结束时间（毫秒时间戳），period=custom 时必填")
            }
            putJsonObject("limit") {
                put("type", "integer")
                put("description", "返回的 Top 应用数量，默认 20，范围 1-100")
            }
            putJsonObject("app") {
                put("type", "string")
                put("description", "可选：只看指定包名（如 com.tencent.mm）")
            }
        }
        putJsonArray("required") { }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String =
        withContext(Dispatchers.IO) {
            try {
                if (!hasUsageAccess(ctx)) {
                    return@withContext "没有「使用情况访问」权限：请在 设置-使用情况访问 中允许本应用，然后重试。"
                }
                val period = ((args["period"] as? String)?.trim()?.lowercase()).orEmpty()
                    .ifEmpty { "today" }
                val limit = argInt(args, "limit", 20).coerceIn(1, 100)
                val appFilter = (args["app"] as? String)?.trim()?.takeIf { it.isNotEmpty() }

                val now = System.currentTimeMillis()
                val todayStart = startOfToday()
                val begin: Long
                val end: Long
                when (period) {
                    "yesterday" -> {
                        begin = todayStart - DAY_MS
                        end = todayStart
                    }
                    "week" -> {
                        begin = todayStart - 6 * DAY_MS
                        end = now
                    }
                    "month" -> {
                        begin = todayStart - 29 * DAY_MS
                        end = now
                    }
                    "custom" -> {
                        val s = argLong(args, "start")
                        val e = argLong(args, "end")
                        if (s == null || e == null || s >= e) {
                            return@withContext "period=custom 需要有效的 start 与 end（毫秒时间戳，且 start < end）。"
                        }
                        begin = s
                        end = e
                    }
                    else -> {
                        begin = todayStart
                        end = now
                    }
                }

                val manager = ctx.appContext.getSystemService(Context.USAGE_STATS_SERVICE)
                    as? UsageStatsManager
                    ?: return@withContext "当前系统不支持 UsageStatsManager。"
                val interval = when (period) {
                    "week" -> UsageStatsManager.INTERVAL_WEEKLY
                    "month" -> UsageStatsManager.INTERVAL_MONTHLY
                    else -> UsageStatsManager.INTERVAL_DAILY
                }
                val stats = manager.queryUsageStats(interval, begin, end).orEmpty()
                    .filter { appFilter == null || it.packageName == appFilter }

                val byPackage = LinkedHashMap<String, UsageAgg>()
                for (s in stats) {
                    val agg = byPackage.getOrPut(s.packageName) { UsageAgg(s.packageName) }
                    agg.foreground += s.totalTimeInForeground.coerceAtLeast(0L)
                    if (s.lastTimeUsed > agg.lastUsed) agg.lastUsed = s.lastTimeUsed
                }
                val total = byPackage.values.sumOf { it.foreground }
                val top = byPackage.values
                    .filter { it.foreground > 0L || it.lastUsed > 0L }
                    .sortedByDescending { it.foreground }
                    .take(limit)

                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                buildString {
                    appendLine(
                        "使用情况统计（$period）：${fmt.format(Date(begin))} ~ ${fmt.format(Date(end))}",
                    )
                    appendLine("总前台时长：${formatDuration(total)}")
                    if (top.isEmpty()) {
                        append("没有可用的使用记录（可能该时间段没有数据，或应用过滤条件未命中）。")
                    } else {
                        appendLine("Top 应用（按前台时长，最多 $limit 个）：")
                        top.forEachIndexed { index, agg ->
                            val label = runCatching {
                                val pm = ctx.appContext.packageManager
                                pm.getApplicationLabel(pm.getApplicationInfo(agg.pkg, 0)).toString()
                            }.getOrNull()
                            append(index + 1).append(") ").append(agg.pkg)
                            if (!label.isNullOrBlank() && label != agg.pkg) append("（$label）")
                            append("：").append(formatDuration(agg.foreground))
                            if (agg.lastUsed > 0L) {
                                append("，最后使用 ").append(fmt.format(Date(agg.lastUsed)))
                            }
                            appendLine()
                        }
                    }
                }.trimEnd()
            } catch (e: Exception) {
                "读取使用情况失败：${e.message ?: e.javaClass.simpleName}"
            }
        }

    private fun hasUsageAccess(ctx: ToolContext): Boolean = try {
        val appOps = ctx.appContext.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                ctx.appContext.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                ctx.appContext.packageName,
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) {
        false
    }

    private fun startOfToday(): Long = Calendar.getInstance().apply {
        timeInMillis = System.currentTimeMillis()
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}


class NetworkDiagTool : Tool {

    override val name: String = "network_diag"

    override val description: String =
        "网络诊断。action=ping/dns/port/http_head/public_ip（默认 ping）。" +
            "host 为域名或 IP（http_head 可带 http(s)://）；dns 返回解析地址列表；" +
            "port 需 port 参数并测试 TCP 连接；http_head 发起 HEAD 请求返回状态码与少量响应头；" +
            "public_ip 查询本机公网 IP。count 为 ping 次数（默认 4），timeout_ms 为单次超时（默认 5000）。" +
            "仅做诊断，不执行系统命令。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                putJsonArray("enum") {
                    add(JsonPrimitive("ping"))
                    add(JsonPrimitive("dns"))
                    add(JsonPrimitive("port"))
                    add(JsonPrimitive("http_head"))
                    add(JsonPrimitive("public_ip"))
                }
                put("description", "诊断类型，默认 ping")
            }
            putJsonObject("host") {
                put("type", "string")
                put("description", "域名或 IP；http_head 可带协议前缀（如 https://example.com）")
            }
            putJsonObject("port") {
                put("type", "integer")
                put("description", "TCP 端口（action=port 时必填），如 443")
            }
            putJsonObject("count") {
                put("type", "integer")
                put("description", "ping 次数，默认 4，范围 1-20")
            }
            putJsonObject("timeout_ms") {
                put("type", "integer")
                put("description", "单次超时毫秒，默认 5000，范围 500-30000")
            }
        }
        putJsonArray("required") { }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String =
        withContext(Dispatchers.IO) {
            val action = ((args["action"] as? String)?.trim()?.lowercase()).orEmpty()
                .ifEmpty { "ping" }
            val host = (args["host"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            val timeoutMs = argInt(args, "timeout_ms", 5000).coerceIn(500, 30_000)
            val count = argInt(args, "count", 4).coerceIn(1, 20)
            try {
                if (action != "public_ip" && host == null) {
                    return@withContext "缺少 host：请提供域名或 IP。"
                }
                val targetHost = host.orEmpty()
                when (action) {
                    "dns" -> {
                        val addresses = InetAddress.getAllByName(targetHost)
                        buildString {
                            appendLine("DNS 解析 $targetHost：共 ${addresses.size} 个地址")
                            addresses.forEach { appendLine("- ${it.hostAddress}") }
                        }.trimEnd()
                    }
                    "port" -> {
                        val port = argInt(args, "port", -1)
                        if (port !in 1..65535) {
                            return@withContext "缺少或非法的 port：请提供 1-65535 的端口号。"
                        }
                        val started = System.nanoTime()
                        Socket().use { socket ->
                            socket.connect(InetSocketAddress(targetHost, port), timeoutMs)
                        }
                        val cost = (System.nanoTime() - started) / 1_000_000
                        "TCP 连接 $targetHost:$port 成功，耗时 $cost ms。"
                    }
                    "http_head" -> httpHead(targetHost, timeoutMs)
                    "public_ip" -> publicIp(timeoutMs)
                    else -> ping(targetHost, count, timeoutMs, ctx)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                "网络诊断失败（$action）：${e.message ?: e.javaClass.simpleName}"
            }
        }

    private fun ping(host: String, count: Int, timeoutMs: Int, ctx: ToolContext): String {
        val address = InetAddress.getByName(host)
        var success = 0
        var totalMs = 0L
        val costs = ArrayList<Long>(count)
        repeat(count) {
            if (ctx.isCancelled()) throw kotlinx.coroutines.CancellationException("工具执行已取消")
            val started = System.nanoTime()
            val reachable = address.isReachable(timeoutMs)
            val cost = (System.nanoTime() - started) / 1_000_000
            costs.add(cost)
            if (reachable) {
                success++
                totalMs += cost
            }
        }
        return buildString {
            appendLine("Ping $host（${address.hostAddress}）：$success/$count 次可达，超时 $timeoutMs ms")
            if (success > 0) appendLine("平均耗时：${totalMs / success} ms")
            append("各次耗时：").append(costs.joinToString("、") { "$it ms" })
        }
    }

    private fun httpHead(host: String, timeoutMs: Int): String {
        val url = if (host.startsWith("http://", true) || host.startsWith("https://", true)) {
            host
        } else {
            "https://$host"
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .callTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .build()
        val request = Request.Builder().url(url).head().build()
        client.newCall(request).execute().use { response ->
            return buildString {
                appendLine("HTTP HEAD $url")
                appendLine("状态码：${response.code} ${response.message}")
                response.header("Content-Type")?.let { appendLine("Content-Type: $it") }
                response.header("Content-Length")?.let { appendLine("Content-Length: $it") }
                response.header("Server")?.let { appendLine("Server: $it") }
                response.header("Date")?.let { appendLine("Date: $it") }
            }.trimEnd()
        }
    }

    private fun publicIp(timeoutMs: Int): String {
        val client = OkHttpClient.Builder()
            .connectTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .callTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .build()
        val request = Request.Builder().url("https://api.ipify.org").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return "查询公网 IP 失败：HTTP ${response.code}"
            val ip = response.body?.string()?.trim().orEmpty()
            return if (ip.isEmpty()) "查询公网 IP 失败：响应为空" else "公网 IP：$ip"
        }
    }
}


class MediaLibraryTool : Tool {

    override val name: String = "media_library"

    override val description: String =
        "只读浏览系统媒体库（MediaStore）。action=images/videos/audio/documents/recent（默认 recent）；" +
            "limit 默认 20（1-100），offset 分页；album 按相册/专辑过滤；query 按文件名模糊匹配；" +
            "since 只返回该毫秒时间戳之后新增的文件；mime 按 MIME 类型过滤。" +
            "每项返回名称、路径或 content URI、大小、添加时间、MIME，媒体类型另有宽高或时长。" +
            "不会修改或删除任何文件。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                putJsonArray("enum") {
                    add(JsonPrimitive("images"))
                    add(JsonPrimitive("videos"))
                    add(JsonPrimitive("audio"))
                    add(JsonPrimitive("documents"))
                    add(JsonPrimitive("recent"))
                }
                put("description", "媒体类型，默认 recent（按添加时间倒序）")
            }
            putJsonObject("limit") {
                put("type", "integer")
                put("description", "返回条数，默认 20，范围 1-100")
            }
            putJsonObject("offset") {
                put("type", "integer")
                put("description", "分页偏移，默认 0")
            }
            putJsonObject("album") {
                put("type", "string")
                put("description", "相册/专辑名（images/videos 用相册，audio 用专辑）")
            }
            putJsonObject("query") {
                put("type", "string")
                put("description", "按显示文件名模糊匹配")
            }
            putJsonObject("since") {
                put("type", "integer")
                put("description", "只返回添加时间不早于该毫秒时间戳的文件")
            }
            putJsonObject("mime") {
                put("type", "string")
                put("description", "MIME 过滤，如 image/jpeg；只给前缀（如 video）时按前缀匹配")
            }
        }
        putJsonArray("required") { }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String =
        withContext(Dispatchers.IO) {
            val action = ((args["action"] as? String)?.trim()?.lowercase()).orEmpty()
                .ifEmpty { "recent" }
            val limit = argInt(args, "limit", 20).coerceIn(1, 100)
            val offset = argInt(args, "offset", 0).coerceAtLeast(0)
            val album = (args["album"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            val query = (args["query"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            val since = argLong(args, "since")
            val mime = (args["mime"] as? String)?.trim()?.takeIf { it.isNotEmpty() }

            val collection = when (action) {
                "images" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                "videos" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                else -> MediaStore.Files.getContentUri("external")
            }
            val supportsAlbum = action == "images" || action == "videos" || action == "audio"
            val supportsSize = action == "images" || action == "videos" || action == "audio"

            val selection = StringBuilder()
            val selectionArgs = ArrayList<String>()
            fun and(part: String) {
                if (selection.isNotEmpty()) selection.append(" AND ")
                selection.append(part)
            }
            if (action == "documents") and("media_type = 0")
            if (album != null && supportsAlbum) {
                and((if (action == "audio") "album" else "bucket_display_name") + " = ?")
                selectionArgs.add(album)
            }
            if (query != null) {
                and("display_name LIKE ?")
                selectionArgs.add("%$query%")
            }
            if (since != null && since > 0) {
                and("date_added >= ?")
                selectionArgs.add((since / 1000L).toString())
            }
            if (mime != null) {
                if (mime.contains('/')) {
                    and("mime_type = ?")
                    selectionArgs.add(mime)
                } else {
                    and("mime_type LIKE ?")
                    selectionArgs.add("$mime/%")
                }
            }

            val projection = when (action) {
                "images" -> BASE_COLUMNS + arrayOf("width", "height", "bucket_display_name")
                "videos" -> BASE_COLUMNS + arrayOf("width", "height", "duration", "bucket_display_name")
                "audio" -> BASE_COLUMNS + arrayOf("duration", "album")
                else -> BASE_COLUMNS
            }
            val order = "date_added DESC LIMIT $limit OFFSET $offset"
            val resolver = ctx.appContext.contentResolver
            val selectionClause = selection.toString().ifEmpty { null }
            val selectionValues = if (selectionArgs.isEmpty()) null else selectionArgs.toTypedArray()
            try {
                var cursor: Cursor? = null
                try {
                    cursor = resolver.query(
                        collection,
                        projection,
                        selectionClause,
                        selectionValues,
                        order,
                    )
                } catch (e: IllegalArgumentException) {
                    cursor = resolver.query(
                        collection,
                        BASE_COLUMNS,
                        selectionClause,
                        selectionValues,
                        order,
                    )
                }
                cursor.use { c ->
                    if (c == null) return@withContext "查询媒体库失败：系统未返回数据。"
                    val rows = ArrayList<String>()
                    val idIdx = c.getColumnIndex("_id")
                    val nameIdx = c.getColumnIndex("display_name")
                    val dataIdx = c.getColumnIndex("_data")
                    val sizeIdx = c.getColumnIndex("size")
                    val dateIdx = c.getColumnIndex("date_added")
                    val mimeIdx = c.getColumnIndex("mime_type")
                    val widthIdx = c.getColumnIndex("width")
                    val heightIdx = c.getColumnIndex("height")
                    val durationIdx = c.getColumnIndex("duration")
                    while (c.moveToNext()) {
                        ctx.checkCancelled()
                        val id = if (idIdx >= 0) c.getLong(idIdx) else 0L
                        val itemName = if (nameIdx >= 0) c.getString(nameIdx) else null
                        val path = if (dataIdx >= 0) c.getString(dataIdx) else null
                        val uri = if (id > 0) {
                            ContentUris.withAppendedId(collection, id).toString()
                        } else {
                            collection.toString()
                        }
                        val size = if (sizeIdx >= 0) c.getLong(sizeIdx) else 0L
                        val addedAt = if (dateIdx >= 0) c.getLong(dateIdx) * 1000L else 0L
                        val itemMime = if (mimeIdx >= 0) c.getString(mimeIdx) else null
                        val width = if (widthIdx >= 0 && supportsSize) c.getInt(widthIdx) else 0
                        val height = if (heightIdx >= 0 && supportsSize) c.getInt(heightIdx) else 0
                        val duration = if (durationIdx >= 0) c.getLong(durationIdx) else 0L

                        val detail = mutableListOf<String>()
                        if (size > 0) detail.add(formatSize(size))
                        if (addedAt > 0) detail.add(formatTime(addedAt))
                        if (!itemMime.isNullOrBlank()) detail.add(itemMime)
                        if (width > 0 && height > 0 && action != "audio") detail.add("${width}x$height")
                        if (duration > 0 && (action == "videos" || action == "audio")) {
                            detail.add("时长 " + formatMediaDuration(duration))
                        }
                        rows.add(
                            "${rows.size + 1 + offset}) ${itemName ?: "(未命名)"}\n" +
                                "   ${path?.takeIf { it.isNotBlank() } ?: uri}\n" +
                                (if (detail.isEmpty()) "" else "   " + detail.joinToString(" · ")),
                        )
                    }
                    if (rows.isEmpty()) {
                        return@withContext "媒体库中没有找到匹配的 $action 文件" +
                            "（可能没有相应文件，或缺少存储读取权限）。"
                    }
                    buildString {
                        appendLine("媒体库 $action：返回 ${rows.size} 项（limit=$limit，offset=$offset）")
                        rows.forEach { appendLine(it) }
                    }.trimEnd()
                }
            } catch (e: SecurityException) {
                "读取媒体库权限不足：请授予存储/所有文件访问权限后重试。"
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                "读取媒体库失败：${e.message ?: e.javaClass.simpleName}"
            }
        }

    private companion object {
        val BASE_COLUMNS = arrayOf(
            "_id", "display_name", "_data", "size", "date_added", "mime_type",
        )
    }
}


class PickFileTool : Tool {

    override val name: String = "pick_file"

    override val description: String =
        "打开系统文件选择器，把用户选中的文件复制到本会话工作区 imports/ 并返回路径。" +
            "kind=file/image/directory（默认 file），multiple 表示允许多选；directory 只返回目录 URI。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("kind") {
                put("type", "string")
                putJsonArray("enum") {
                    add(JsonPrimitive("file"))
                    add(JsonPrimitive("image"))
                    add(JsonPrimitive("directory"))
                }
                put("description", "选择类型：file=任意文件（默认），image=图片，directory=目录")
            }
            putJsonObject("multiple") {
                put("type", "boolean")
                put("description", "是否允许多选，默认 false（directory 不支持多选）")
            }
        }
        putJsonArray("required") { }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val kind = ((args["kind"] as? String)?.trim()?.lowercase()).orEmpty().ifEmpty { "file" }
        val multiple = args["multiple"] as? Boolean ?: false
        val uris = ToolFilePickerBridge.pick(ctx.appContext, kind, multiple)
        if (uris.isEmpty()) return "未选择文件，或选择器被取消。"
        if (kind == "directory") return "已选择目录：${uris.first()}"
        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
            ?: return "当前会话没有工作区，无法导入文件。"
        val dir = File(ws, "imports").apply { mkdirs() }
        val saved = mutableListOf<String>()
        val failed = mutableListOf<String>()
        uris.forEach { uri ->
            val target = copyPickedFile(ctx, uri, dir)
            if (target != null) saved += target.absolutePath else failed += uri.toString()
        }
        return buildString {
            if (saved.isNotEmpty()) {
                appendLine("已导入 ${saved.size} 个文件到工作区：")
                saved.forEach { appendLine("- $it") }
            }
            if (failed.isNotEmpty()) {
                appendLine("${failed.size} 个文件导入失败：")
                failed.forEach { appendLine("- $it") }
            }
        }.trim()
    }

    private fun copyPickedFile(ctx: ToolContext, uri: Uri, dir: File): File? {
        val name = displayName(ctx, uri) ?: "picked_${System.currentTimeMillis()}"
        val safe = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").take(120).ifBlank { "picked_file" }
        var target = File(dir, safe)
        var index = 2
        while (target.exists()) {
            val dot = safe.lastIndexOf('.')
            val base = if (dot > 0) safe.substring(0, dot) else safe
            val ext = if (dot > 0) safe.substring(dot) else ""
            target = File(dir, "$base ($index)$ext")
            index++
        }
        return runCatching {
            ctx.appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            } ?: return null
            target.takeIf { it.length() > 0 }
        }.getOrNull()
    }

    private fun displayName(ctx: ToolContext, uri: Uri): String? {
        if (uri.scheme == "content") {
            ctx.appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) return c.getString(0) }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}


class OpenFileTool : Tool {

    override val name: String = "open_file"

    override val description: String =
        "用系统应用打开工作区或应用内的文件（如文档、图片、视频）。path 为工作区相对/绝对路径，" +
            "或应用内部附件/生成媒体的绝对路径；with_package 可指定目标应用包名，省略则弹出应用选择器。" +
            "MIME 按扩展名推断。仅暴露应用工作区与内部目录内的文件，无可用应用时返回说明。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("path") {
                put("type", "string")
                put("description", "文件路径：工作区内相对路径、ximora/workspace 下绝对路径，或应用内附件绝对路径")
            }
            putJsonObject("with_package") {
                put("type", "string")
                put("description", "可选：指定打开文件的应用包名；省略时由系统弹出选择器")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("path")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val raw = AgentWorkspace.pickFileArg(args)
            ?: return "缺少 path：请提供要打开的文件路径。"
        val direct = raw.trim().replace('\\', '/').let {
            if (it.startsWith("file://")) it.removePrefix("file://") else it
        }
        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
        val file = when {
            direct.startsWith("/") -> File(direct)
            ws != null -> AgentWorkspace.resolveToolPath(ws, raw)
            else -> null
        } ?: return "路径不合法：「$raw」。请使用工作区内相对路径或工作区/应用内绝对路径。"

        if (!file.isFile) return "文件不存在或不是文件：「${file.absolutePath}」。"
        if (!isShareable(ctx.appContext, file)) {
            return "只支持打开工作区（ximora/workspace）或应用内部目录内的文件；" +
                "请先把文件复制到工作区后重试。"
        }

        val mime = mimeFor(file)
        val authority = "${ctx.appContext.packageName}.fileprovider"
        var sharedCopy = false
        val uri: Uri = try {
            FileProvider.getUriForFile(ctx.appContext, authority, file)
        } catch (e: IllegalArgumentException) {
            val copy = copyToCacheForShare(ctx.appContext, file)
                ?: return "无法共享该文件：文件位置不在 FileProvider 可暴露范围内，且复制失败。"
            sharedCopy = true
            try {
                FileProvider.getUriForFile(ctx.appContext, authority, copy)
            } catch (e2: Exception) {
                return "无法生成文件共享链接：${e2.message ?: e2.javaClass.simpleName}"
            }
        }

        val packageName = (args["with_package"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            if (packageName != null) setPackage(packageName)
        }
        val pm = ctx.appContext.packageManager
        if (intent.resolveActivity(pm) == null) {
            return "没有可用于打开「${file.name}」（$mime）的应用" +
                (if (packageName != null) "：未找到包 $packageName。" else "，请安装相应应用或指定 with_package。")
        }
        return try {
            if (packageName == null) {
                ctx.appContext.startActivity(Intent.createChooser(intent, file.name).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } else {
                ctx.appContext.startActivity(intent)
            }
            buildString {
                append("已请求系统应用打开「${file.name}」（$mime）。")
                if (sharedCopy) append("该文件不在 FileProvider 已配置目录内，已复制一份到应用缓存用于共享。")
            }
        } catch (e: Exception) {
            "打开文件失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun isShareable(context: Context, file: File): Boolean = runCatching {
        val target = file.canonicalPath
        val roots = listOf(
            AgentWorkspace.root().canonicalPath,
            context.filesDir.canonicalPath,
            context.cacheDir.canonicalPath,
        )
        roots.any { target == it || target.startsWith(it + File.separator) }
    }.getOrDefault(false)

    private fun copyToCacheForShare(context: Context, file: File): File? = runCatching {
        if (file.length() > MAX_SHARE_BYTES) return@runCatching null
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val dest = File(dir, "${System.currentTimeMillis()}_${file.name}")
        file.inputStream().use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
        dest
    }.getOrNull()

    private fun mimeFor(file: File): String {
        val ext = file.extension.lowercase(Locale.ROOT)
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        return when (ext) {
            "md" -> "text/markdown"
            "json" -> "application/json"
            "txt", "log" -> "text/plain"
            "epub" -> "application/epub+zip"
            "apk" -> "application/vnd.android.package-archive"
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "webp" -> "image/webp"
            "heic", "heif" -> "image/heic"
            else -> "application/octet-stream"
        }
    }

    private companion object {
        const val MAX_SHARE_BYTES = 200L * 1024 * 1024
    }
}


private class UsageAgg(val pkg: String) {
    var foreground: Long = 0L
    var lastUsed: Long = 0L
}

private fun argInt(args: Map<String, Any?>, key: String, default: Int): Int = when (val v = args[key]) {
    is Number -> v.toInt()
    is String -> v.trim().toIntOrNull() ?: default
    else -> default
}

private fun argLong(args: Map<String, Any?>, key: String): Long? = when (val v = args[key]) {
    is Number -> v.toLong()
    is String -> v.trim().toLongOrNull()
    else -> null
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000
    val hours = totalSeconds / 3600
    val minutes = totalSeconds % 3600 / 60
    val seconds = totalSeconds % 60
    return buildString {
        if (hours > 0) append("${hours}小时")
        if (minutes > 0 || hours > 0) append("${minutes}分")
        append("${seconds}秒")
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    bytes >= 1024 -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

private fun formatTime(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))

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
