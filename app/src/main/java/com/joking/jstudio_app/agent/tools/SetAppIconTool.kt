package com.joking.jstudio_app.agent.tools

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.min

class SetAppIconTool : Tool {

    override val name: String = "set_app_icon"

    override val description: String =
        "把用户上传的图片设为当前应用工程的桌面图标（APK 启动器图标）。" +
            "当用户说「用这张图当图标」「把刚才那张图设成应用图标」或上传图片并要求作为应用图标时调用本工具；" +
            "调用后直接用 build_app 重新构建即可生效，不需要手动改 AndroidManifest 或图标资源。" +
            "参数：name（可选，图片文件名或用户提到的关键词，模糊匹配）；" +
            "index（可选，第几张图片，1 = 最近一次上传的，默认 1；省略 name 时按它取）。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("name") {
                put("type", "string")
                put("description", "图片文件名或用户提到的关键词（模糊匹配），省略则按 index 取最近一张")
            }
            putJsonObject("index") {
                put("type", "integer")
                put("description", "取第几张图片：1 = 最近一次上传的，2 = 倒数第二张，默认 1")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
            ?: return AgentWorkspace.MISSING_HINT
        if (!File(ws, "AndroidManifest.xml").isFile) {
            return "当前工作区还没有应用工程，请先用 create_app 创建工程，再设置应用图标。"
        }

        val images = sessionAttachments(ctx.appContext, ctx.sessionId)
            .filter { it.kind == "image" || it.mime.startsWith("image/") || isImageName(it.name) }
        if (images.isEmpty()) {
            return "当前会话里没有找到用户上传的图片。请让用户先上传一张图片（建议正方形 PNG/JPG），再设置应用图标。"
        }
        val keyword = (args["name"] as? String)?.trim().orEmpty()
        val index = (args["index"] as? Number)?.toInt() ?: 1
        val picked = if (keyword.isNotEmpty()) {
            images.firstOrNull { it.name.contains(keyword, ignoreCase = true) }
                ?: return "没有找到与「$keyword」匹配的图片。" + imageList(images)
        } else {
            images.getOrNull(index.coerceAtLeast(1) - 1)
                ?: return "图片序号超出范围。" + imageList(images)
        }
        ctx.checkCancelled()

        ctx.emitProgress("正在读取用户上传的图片…", 25)
        val bytes = readImageBytes(picked)
            ?: return "未能读取图片「${picked.name}」的数据（原件副本缺失），请让用户重新发送这张图片。"
        ctx.emitProgress("正在生成应用图标…", 60)
        val png = withContext(Dispatchers.Default) { toSquarePng(bytes) }
            ?: return "图片「${picked.name}」无法解码为位图（可能格式不支持或文件损坏），请让用户换一张常规图片（PNG/JPG）后重试。"

        val relPath = AppIconWriter.write(ws, png)
            ?: return "写入应用图标失败：工程目录不可写或 AndroidManifest.xml 异常。"
        ctx.emitProgress("应用图标已更新", 100)
        return buildString {
            append("已把「${picked.name}」设为当前应用工程的桌面图标（res/$relPath）。")
            append("\n图标已按正方形居中裁剪并缩放到启动器尺寸，AndroidManifest 的 icon/roundIcon 已指向它。")
            append("\n请随后调用 build_app 重新构建 APK，新图标会随安装包一起生效；无需再修改图标资源。")
        }
    }

    private fun readImageBytes(a: StoredAttachmentView): ByteArray? {
        val file = a.localPath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.isFile }
        if (file != null) {
            val bytes = runCatching { file.readBytes() }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) return bytes
        }
        val dataUrl = a.dataUrl
        if (!dataUrl.startsWith("data:")) return null
        val base64 = dataUrl.substringAfter("base64,", "")
        if (base64.isEmpty()) return null
        return runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull()
    }

    private fun toSquarePng(bytes: ByteArray): ByteArray? {
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val side = min(decoded.width, decoded.height).coerceAtLeast(1)
        val square = if (decoded.width == decoded.height) {
            decoded
        } else {
            Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
        }
        val scaled = if (square.width == ICON_SIZE && square.height == ICON_SIZE) {
            square
        } else {
            Bitmap.createScaledBitmap(square, ICON_SIZE, ICON_SIZE, true)
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray().takeIf { it.isNotEmpty() }
    }

    private fun imageList(list: List<StoredAttachmentView>): String = buildString {
        append("\n当前会话的图片（最近优先）：")
        list.take(MAX_LISTED).forEachIndexed { i, a ->
            append("\n${i + 1}) ").append(a.name)
        }
        if (list.size > MAX_LISTED) append("\n…共 ${list.size} 张图片")
    }

    private fun isImageName(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS

    private companion object {
        const val ICON_SIZE = 512

        const val MAX_LISTED = 12

        val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
    }
}
