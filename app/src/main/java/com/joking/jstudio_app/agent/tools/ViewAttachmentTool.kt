package com.joking.jstudio_app.agent.tools

import android.util.Base64
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.data.SessionRepository
import com.joking.jstudio_app.network.INLINE_TEXT_CAP
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.nio.ByteBuffer

class ViewAttachmentTool : Tool {

    override val name: String = "view_attachment"

    override val description: String =
        "查看用户在此前对话中发送过的图片或文件。" +
            "用户上传的图片默认按文件保存，不会直接显示在上下文里（只给文件名提示）；" +
            "需要了解图片内容时必须调用本工具读取，不要凭文件名猜测。" +
            "文件内容也可能已被截断或因对话变长而不再可见。" +
            "当用户提到「刚才那张图」「前面发过的文件」或需要看清图片细节、重新读取文件内容时调用本工具。" +
            "参数：name（可选，文件名或用户提到的关键词，模糊匹配）；" +
            "index（可选，第几个附件，1 = 最近一次发送的，默认 1；省略 name 时按它取）。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("name") {
                put("type", "string")
                put("description", "文件名或用户提到的关键词（模糊匹配），省略则按 index 取最近的附件")
            }
            putJsonObject("index") {
                put("type", "integer")
                put("description", "取第几个附件：1 = 最近一次发送的，2 = 倒数第二个，默认 1")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val sessionId = ctx.sessionId ?: return "当前环境不支持查看历史附件。"
        val model = ctx.model ?: return "当前环境不支持识别图片（未获得模型配置）。"
        val keyword = (args["name"] as? String)?.trim().orEmpty()
        val index = (args["index"] as? Number)?.toInt() ?: 1
        ctx.emitProgress("正在查找此前的图片/文件…", 20)
        val attachments = SessionRepository.getInstance(ctx.appContext)
            .loadMessages(sessionId)
            .filter { it.role == "user" }
            .flatMap { decodeStoredAttachments(it.attachments) }
            .asReversed()
        if (attachments.isEmpty()) return "当前会话里没有找到用户发送过的图片或文件。"
        val picked = if (keyword.isNotEmpty()) {
            attachments.firstOrNull { it.name.contains(keyword, ignoreCase = true) }
                ?: return "没有找到与「$keyword」匹配的附件。" + describeList(attachments)
        } else {
            attachments.getOrNull(index.coerceAtLeast(1) - 1)
                ?: return "附件序号超出范围。" + describeList(attachments)
        }
        ctx.checkCancelled()

        val builder = StringBuilder("【重新查看附件】${picked.name}（${kindLabel(picked)}）")
        var hasBody = false
        val copyFile = picked.localPath?.takeIf { it.isNotBlank() }?.let { java.io.File(it) }
            ?.takeIf { it.isFile }
        val kind = copyFile?.let { FileKindProbe.of(it) }
        if (kind != null && kind.needsConversion) {
            return builder.append("\n\n").append(kind.conversionHint).toString()
        }
        if (!picked.textPreview.isNullOrBlank() || (kind?.isExtractableDoc == true)) {
            val docText = if (kind != null && copyFile != null && kind.isExtractableDoc) {
                DocTextCache.get(copyFile, kind)
            } else null
            val text = docText
                ?: decodeTextBody(picked.dataUrl)
                ?: picked.textPreview
            if (!text.isNullOrBlank()) {
                val clipped = if (text.length > INLINE_TEXT_CAP) {
                    text.take(INLINE_TEXT_CAP) + "\n\n（内容过长，仅展示前 $INLINE_TEXT_CAP 字）"
                } else {
                    text
                }
                hasBody = true
                builder.append("\n\n").append(clipped)
            }
        }
        val imageUrls = when {
            picked.pages.isNotEmpty() -> picked.pages.take(MAX_PDF_REVIEW_PAGES)
            picked.kind == "image" -> listOfNotNull(imageDataUrl(picked))
            else -> emptyList()
        }
        if (imageUrls.isNotEmpty()) {
            hasBody = true
            if (!model.imageInput) {
                builder.append("\n\n").append(
                    "（当前模型不支持图片识别，无法转述图片内容。图片已作为文件保存在会话附件中，" +
                        "可换用支持视觉的模型查看，或请用户直接描述图片里的内容。）",
                )
            } else {
                ctx.emitProgress("正在重新识别附件内容…", 60)
                val described = try {
                    VisionHelper.describe(
                        model = model,
                        systemPrompt = VISION_SYSTEM_PROMPT,
                        userText = if (imageUrls.size > 1) {
                            "这是用户此前发送的「${picked.name}」重新查看的第 1-${imageUrls.size} 页，请逐页转述内容。"
                        } else {
                            "这是用户此前发送的「${picked.name}」的重新查看结果，请转述其中内容。"
                        },
                        imageUrls = imageUrls,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                builder.append("\n\n").append(described ?: "（未能识别出内容：当前模型可能不支持图片识别，或图片已损坏）")
                if (picked.pages.size > imageUrls.size) {
                    builder.append("\n\n（该 PDF 共 ${picked.pages.size} 页，本次重新查看了前 ${imageUrls.size} 页）")
                }
            }
        }
        if (!hasBody) {
            builder.append("\n\n").append(
                when {
                    kind == FileKind.Zip -> "这是 ZIP 压缩包，本应用暂不支持读取包内文件内容。"
                    kind == FileKind.Pdf -> "这份 PDF 没有可提取的文字层，也没有已渲染的页面图片可供识别。"
                    kind != null && kind != FileKind.Text -> "（${kind.label}暂不支持提取内容）"
                    else -> "（该附件是二进制文件，无法直接查看内容）"
                },
            )
        }
        return builder.toString()
    }

    private fun describeList(list: List<StoredAttachmentView>): String =
        buildString {
            append("\n当前会话的附件（最近优先）：")
            list.take(MAX_LISTED).forEachIndexed { i, a ->
                append("\n${i + 1}) ").append(a.name).append("（").append(kindLabel(a)).append("）")
            }
            if (list.size > MAX_LISTED) append("\n…共 ${list.size} 个附件")
        }

    private fun kindLabel(a: StoredAttachmentView): String {
        if (a.pages.isNotEmpty()) return "PDF，${a.pages.size} 页"
        val f = a.localPath?.takeIf { it.isNotBlank() }?.let { java.io.File(it) }
        val kind = if (f != null && f.isFile) FileKindProbe.of(f) else null
        return attachmentKindLabel(a, kind)
    }

    private fun decodeTextBody(dataUrl: String): String? {
        if (!dataUrl.startsWith("data:")) return null
        val base64 = dataUrl.substringAfter("base64,", "")
        if (base64.isEmpty()) return null
        val bytes = try {
            Base64.decode(base64, Base64.DEFAULT)
        } catch (e: Exception) {
            return null
        }
        if (bytes.isEmpty()) return null
        val text = try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: Exception) {
            try {
                String(bytes, Charset.forName("GBK"))
            } catch (e2: Exception) {
                return null
            }
        }
        if (text.isNotEmpty()) {
            var nonPrintable = 0
            for (c in text) {
                if (c.code < 0x20 && c != '\t' && c != '\n' && c != '\r') nonPrintable++
            }
            if (nonPrintable * 100 / text.length > 3) return null
        }
        return text.ifBlank { null }
    }

    private fun imageDataUrl(a: StoredAttachmentView): String? {
        val file = a.localPath?.takeIf { it.isNotBlank() }?.let { java.io.File(it) }?.takeIf { it.isFile }
        val bytes = try {
            file?.readBytes()
        } catch (e: Exception) {
            null
        }
        if (bytes != null && bytes.isNotEmpty()) {
            val mime = a.mime.takeIf { it.startsWith("image/") } ?: "image/jpeg"
            return "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }
        return a.dataUrl.takeIf { it.startsWith("data:image") }
    }

    private companion object {
        const val MAX_PDF_REVIEW_PAGES = 5

        const val MAX_LISTED = 12

        const val VISION_SYSTEM_PROMPT = """你是一个图片内容转述助手。用户会给你用户本人此前发送过的图片（可能是多页），请把其中可见的信息尽量完整、忠实地转述为纯文本，供另一个 AI 继续处理。

要求：
- 逐字转述图中的关键文字（标题、正文、数据、标注、按钮/选项等），不要漏掉细节
- 覆盖结构与数据（表格、列表、图表数值、界面元素、布局关系）
- 不要加入图里没有的内容，也不要臆测；看不清的地方如实说明
- 不要评论图片本身、不要寒暄、不要输出 Markdown 代码块
- 若图片确实没有可读内容（纯装饰图/空白图），直接输出「图片无可读内容」"""
    }
}
