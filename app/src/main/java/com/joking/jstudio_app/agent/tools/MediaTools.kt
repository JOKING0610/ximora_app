package com.joking.jstudio_app.agent.tools

import android.content.Context
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.data.CustomModels
import com.joking.jstudio_app.data.MediaOptions
import com.joking.jstudio_app.data.ModelCategory
import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.data.RemoteModelEntry
import com.joking.jstudio_app.data.SessionRepository
import com.joking.jstudio_app.data.SmartCapability
import com.joking.jstudio_app.data.SmartRole
import com.joking.jstudio_app.data.candidates
import com.joking.jstudio_app.data.modelKey
import com.joking.jstudio_app.data.requestModel
import com.joking.jstudio_app.data.toModelConfig
import com.joking.jstudio_app.network.MediaClient
import com.joking.jstudio_app.network.MediaVideoTask
import com.joking.jstudio_app.util.FileLogger
import com.joking.jstudio_app.util.MediaFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File


private enum class MediaKind(val role: SmartRole) {
    IMAGE(SmartRole.IMAGE),
    VIDEO(SmartRole.VIDEO),
    TTS(SmartRole.TTS),
}

private sealed class MediaResolve {
    data class Ready(val models: List<ModelConfig>) : MediaResolve()
    data class Failed(val message: String) : MediaResolve()
}

private fun allModels(): List<RemoteModelEntry> =
    CustomModels.models.value

private fun resolveMedia(
    ctx: ToolContext,
    kind: MediaKind,
    capability: String,
    requested: String? = null,
): MediaResolve {
    val models = allModels()
    val currentModel = ctx.model
    if (currentModel != null &&
        ModelCategory.normalize(currentModel.category) == ModelCategory.SMART
    ) {
        val subs = currentModel.compose.subModels(kind.role)
        val requestedName = requested?.trim()?.takeIf { it.isNotEmpty() }
        if (requestedName != null) {
            val matched = subs.firstOrNull {
                it.displayName(kind.role).equals(requestedName, ignoreCase = true)
            }
            if (matched == null) {
                val names = subs.filter { it.active }.map { it.displayName(kind.role) }
                return MediaResolve.Failed(
                    "没有名为「$requestedName」的${kind.role.label}能力配置。" +
                        (if (names.isEmpty()) {
                            "该能力当前不可用。"
                        } else {
                            "可用：${names.joinToString("、")}；也可省略 model 参数自动选择。"
                        }),
                )
            }
            if (!matched.active || capability !in matched.capabilities) {
                return MediaResolve.Failed(
                    "「${matched.displayName(kind.role)}」未启用" +
                        "${capabilityLabel(kind, capability)}能力或配置不完整，" +
                        "请换用其他配置或省略 model 参数自动选择。",
                )
            }
            return MediaResolve.Ready(listOf(matched.toModelConfig(kind.role)))
        }
        val candidates = currentModel.compose.candidates(kind.role, capability)
        if (candidates.isEmpty()) {
            val allIncomplete = subs.isNotEmpty() &&
                subs.all { it.baseUrl.isBlank() || it.model.isBlank() }
            return MediaResolve.Failed(
                when {
                    subs.isEmpty() -> "当前智能模型未启用${capabilityLabel(kind, capability)}能力。"
                    allIncomplete -> "当前${kind.role.label}能力配置均不完整，请联系管理员检查配置。"
                    else -> "当前智能模型未启用${capabilityLabel(kind, capability)}能力。"
                },
            )
        }
        return MediaResolve.Ready(candidates)
    }

    if (!requested.isNullOrBlank()) {
        val match = models.firstOrNull { it.name.equals(requested, ignoreCase = true) }
            ?: models.firstOrNull { it.modelKey.equals(requested, ignoreCase = true) }
            ?: models.firstOrNull { it.id.equals(requested, ignoreCase = true) }
            ?: return MediaResolve.Failed("找不到模型「$requested」。${availableMediaModels(kind)}")
        if (match.baseUrl.isBlank() || match.requestModel.isBlank()) {
            return MediaResolve.Failed("模型「${match.name}」配置不完整。${availableMediaModels(kind)}")
        }
        return MediaResolve.Ready(listOf(match.toModelConfig()))
    }

    val dedicated = models.firstOrNull {
        ModelCategory.normalize(it.category) == kind.role.category &&
            it.baseUrl.isNotBlank() && it.requestModel.isNotBlank()
    }
    if (dedicated != null) return MediaResolve.Ready(listOf(dedicated.toModelConfig()))
    if (kind == MediaKind.TTS) {
        return MediaResolve.Failed(
            "未配置语音模型，请先在模型列表中添加 tts 类别模型，或使用已绑定语音能力的智能模型。",
        )
    }
    val current = ctx.model?.takeIf { it.baseUrl.isNotBlank() && it.requestModel.isNotBlank() }
        ?: return MediaResolve.Failed("当前没有可用的模型配置，请先在设置中选择一个模型。")
    return MediaResolve.Ready(listOf(current))
}

private fun capabilityLabel(kind: MediaKind, capability: String): String = when {
    kind == MediaKind.IMAGE && capability == SmartCapability.GENERATE -> "图片生成"
    kind == MediaKind.IMAGE && capability == SmartCapability.EDIT -> "图片编辑"
    kind == MediaKind.VIDEO -> "视频生成"
    kind == MediaKind.TTS -> "语音合成"
    else -> capability
}

private fun availableMediaModels(kind: MediaKind): String {
    val names = allModels()
        .filter { ModelCategory.normalize(it.category) == kind.role.category }
        .map { it.name }
        .distinct()
    return if (names.isEmpty()) {
        "未配置${kind.role.label}类别模型"
    } else {
        "可用${kind.role.label}模型：" + names.joinToString("、")
    }
}

private fun mediaHintTail(ctx: ToolContext, kind: MediaKind, candidateCount: Int = 1): String =
    if (isSmartStrict(ctx) || candidateCount > 1) "" else "\n${availableMediaModels(kind)}"

private fun isSmartStrict(ctx: ToolContext): Boolean =
    ctx.model != null && ModelCategory.normalize(ctx.model.category) == ModelCategory.SMART

private fun argText(args: Map<String, Any?>, key: String): String? =
    (args[key] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        ?: (args[key] as? Number)?.toString()

internal fun unwrapMediaPrompt(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    var s = trimmed
    if (s.startsWith("```")) {
        s = s.removePrefix("```")
        val nl = s.indexOf('\n')
        if (nl >= 0) s = s.substring(nl + 1)
        s = s.trimEnd()
        if (s.endsWith("```")) s = s.removeSuffix("```")
        s = s.trim()
    }
    val labels = listOf(
        "用户原始提示词", "用户提示词", "原始提示词", "生成提示词", "画面描述", "视频描述",
        "图片描述", "编辑要求", "提示词", "prompt",
    )
    var changed = true
    while (changed) {
        changed = false
        for (label in labels) {
            if (s.startsWith(label, ignoreCase = true)) {
                val rest = s.substring(label.length).trimStart()
                if (rest.startsWith("：") || rest.startsWith(":")) {
                    s = rest.substring(1).trimStart()
                    changed = true
                }
            }
        }
        val unwrapped = unwrapOuterQuotes(s)
        if (unwrapped != s) {
            s = unwrapped
            changed = true
        }
    }
    return s.ifEmpty { trimmed }
}

private fun unwrapOuterQuotes(s: String): String {
    if (s.length < 2) return s
    val paired = when (s.first()) {
        '"' -> s.last() == '"'
        '\'' -> s.last() == '\''
        '“' -> s.last() == '”'
        '「' -> s.last() == '」'
        '『' -> s.last() == '』'
        else -> false
    }
    return if (paired) s.substring(1, s.length - 1).trim() else s
}

private fun pickOption(
    requested: String?,
    options: List<String>,
    default: String,
    fallback: List<String>,
): String {
    val effective = options.ifEmpty { fallback }
    val wanted = requested?.takeIf { it.isNotBlank() }
    if (wanted != null && wanted in effective) return wanted
    return default.takeIf { it.isNotBlank() && (effective.isEmpty() || it in effective) }
        ?: effective.firstOrNull().orEmpty()
}

private fun configuredOption(
    requested: String?,
    options: MediaOptions?,
    select: (MediaOptions) -> Pair<List<String>, String>,
): String? {
    if (options == null) return requested
    val (list, default) = select(options)
    val wanted = requested?.takeIf { it.isNotBlank() }
    if (list.isEmpty()) return default.ifBlank { wanted }
    if (wanted != null && wanted in list) return wanted
    return default.ifBlank { list.firstOrNull() ?: wanted }
}

private fun videoSecondsChoice(requested: String?, options: MediaOptions?): String {
    val wanted = requested?.trim()?.toIntOrNull()
    if (options != null && options.secondsMin > 0 && options.secondsMax >= options.secondsMin) {
        val mid = (options.secondsMin + options.secondsMax) / 2
        return (wanted ?: mid).coerceIn(options.secondsMin, options.secondsMax).toString()
    }
    return configuredOption(requested, options) { it.seconds to it.secondsDefault } ?: "8"
}

internal suspend fun resolveImage(
    ctx: ToolContext,
    raw: String,
): Pair<ByteArray, String>? {
    val value = raw.trim()
    if (value.isEmpty()) return null

    if (value.startsWith("/")) {
        val file = File(value)
        if (file.isFile && isAllowedPath(ctx, file)) {
            val bytes = runCatching { file.readBytes() }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) return bytes to file.name
        }
    }

    val generatedRef = value.removePrefix("G").removePrefix("g").removePrefix("生成").trim()
    if ((value.startsWith("G") || value.startsWith("g") || value.startsWith("生成")) &&
        generatedRef.toIntOrNull() != null
    ) {
        val generated = sessionGeneratedImages(ctx.appContext, ctx.sessionId)
        val picked = generated.getOrNull(generatedRef.toInt().coerceAtLeast(1) - 1)
        if (picked != null) {
            val bytes = runCatching { File(picked).readBytes() }.getOrNull()?.takeIf { it.isNotEmpty() }
            if (bytes != null) return bytes to File(picked).name
        }
        return null
    }

    val images = sessionAttachments(ctx.appContext, ctx.sessionId)
        .filter { it.kind == "image" || it.mime.startsWith("image/") || isImageName(it.name) }

    val index = value.toIntOrNull()
    val picked = if (index != null) {
        images.getOrNull(index.coerceAtLeast(1) - 1)
    } else {
        images.firstOrNull { it.name.contains(value, ignoreCase = true) }
            ?: sessionGeneratedImages(ctx.appContext, ctx.sessionId)
                .firstOrNull { File(it).name.contains(value, ignoreCase = true) }
                ?.let { path ->
                    val bytes = runCatching { File(path).readBytes() }.getOrNull()?.takeIf { it.isNotEmpty() }
                    bytes?.let { return it to File(path).name }
                    null
                }
    } ?: return null

    val bytes = picked.localPath?.takeIf { it.isNotBlank() }?.let { File(it) }
        ?.takeIf { it.isFile && it.parentFile == com.joking.jstudio_app.ui.attachmentFileDir(ctx.appContext) }
        ?.let { runCatching { it.readBytes() }.getOrNull() }
        ?.takeIf { it.isNotEmpty() }
        ?: decodeDataUrl(picked.dataUrl)
        ?: return null
    return bytes to picked.name
}

private suspend fun sessionGeneratedImages(appContext: Context, sessionId: String?): List<String> {
    if (sessionId == null) return emptyList()
    return SessionRepository.getInstance(appContext)
        .loadMessages(sessionId)
        .filter { it.role == "assistant" && !it.toolCalls.isNullOrBlank() }
        .flatMap { msg ->
            runCatching { generatedJson.decodeFromString<List<GeneratedMediaView>>(msg.toolCalls!!) }
                .getOrNull().orEmpty()
        }
        .flatMap { it.mediaImages }
        .asReversed()
        .distinct()
        .filter { it.isNotBlank() && File(it).isFile && isImageName(File(it).name) }
}

@kotlinx.serialization.Serializable
private data class GeneratedMediaView(
    val name: String = "",
    val mediaImages: List<String> = emptyList(),
)

private val generatedJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

private fun isAllowedPath(ctx: ToolContext, file: File): Boolean = runCatching {
    val target = file.canonicalPath
    val roots = listOfNotNull(
        ctx.appContext.filesDir.canonicalPath,
        ctx.appContext.cacheDir.canonicalPath,
        AgentWorkspace.root().canonicalPath,
    )
    roots.any { target == it || target.startsWith(it + File.separator) }
}.getOrDefault(false)

private fun decodeDataUrl(dataUrl: String): ByteArray? {
    if (!dataUrl.startsWith("data:")) return null
    val base64 = dataUrl.substringAfter("base64,", "")
    if (base64.isEmpty()) return null
    return runCatching { android.util.Base64.decode(base64, android.util.Base64.DEFAULT) }.getOrNull()
}

private fun isImageName(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")

private fun isAudioName(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in
        setOf("mp3", "wav", "m4a", "aac", "ogg", "flac", "opus", "pcm", "pcm16", "amr")

private fun isAutoChoice(value: String?): Boolean =
    value.isNullOrBlank() || value.equals("auto", ignoreCase = true) || value.trim() == "自动"

private fun argBool(args: Map<String, Any?>, key: String): Boolean = when (val value = args[key]) {
    is Boolean -> value
    is String -> value.trim().equals("true", ignoreCase = true) || value.trim() == "是"
    is Number -> value.toInt() != 0
    else -> false
}

private suspend fun saveMediaToWorkspace(ctx: ToolContext, file: File): String? {
    val ws = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId) ?: return null
    return runCatching {
        val dir = File(ws, "media").apply { if (!isDirectory && !mkdirs()) return null }
        val target = File(dir, file.name)
        target.writeBytes(file.readBytes())
        target.absolutePath
    }.getOrNull()
}

internal suspend fun resolveCloneSample(ctx: ToolContext, raw: String): Pair<ByteArray, String>? {
    val value = raw.trim()
    if (value.isEmpty()) return null
    if (value.startsWith("/")) {
        val file = File(value)
        if (file.isFile && isAllowedPath(ctx, file)) {
            val bytes = runCatching { file.readBytes() }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) return bytes to file.name
        }
    }
    val audios = sessionAttachments(ctx.appContext, ctx.sessionId)
        .filter {
            it.kind == "audio" || it.mime.startsWith("audio/") || isAudioName(it.name)
        }
    val index = value.toIntOrNull()
    val picked = if (index != null) {
        audios.getOrNull(index.coerceAtLeast(1) - 1)
    } else {
        audios.firstOrNull { it.name.contains(value, ignoreCase = true) }
    } ?: return null
    picked.localPath?.takeIf { it.isNotBlank() }?.let { path ->
        val file = File(path)
        if (file.isFile) {
            val bytes = runCatching { file.readBytes() }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) return bytes to picked.name
        }
    }
    decodeDataUrl(picked.dataUrl)?.let { return it to picked.name }
    return null
}

private suspend fun imageList(ctx: ToolContext, images: List<StoredAttachmentView>): String {
    if (images.isEmpty() && sessionGeneratedImages(ctx.appContext, ctx.sessionId).isEmpty()) {
        return "当前会话没有可用的图片（用户上传与本会话生成的图片均无）。"
    }
    return buildString {
        if (images.isNotEmpty()) {
            appendLine("用户上传（序号 1=最近）：")
            images.take(10).forEach { appendLine("- ${it.name}") }
        }
        val generated = sessionGeneratedImages(ctx.appContext, ctx.sessionId)
        if (generated.isNotEmpty()) {
            appendLine("本会话生成（编号 G1=最近生成，也可直接传绝对路径）：")
            generated.take(10).forEachIndexed { i, path -> appendLine("- G${i + 1}) ${File(path).name}") }
        }
    }.trim()
}

class GenerateImageTool : Tool {

    override val name: String = "generate_image"

    override val description: String =
        "使用当前模型生成图片。用户说「画一张」「生成图片」「出图」「做个海报」等时调用。" +
            "智能模型下这些能力即你自身具备的能力：可按「媒体能力说明」在 model 参数填写合适的能力配置显示名（多套时按「适用」描述选择），" +
            "省略则自动选择；其他模型自动优先使用已配置的图片类别模型。" +
            "参数 prompt 为画面描述，size 为尺寸（如 1024x1024），n 为数量（1-4），" +
            "quality 质量、background 背景、output_format 输出格式（png/jpeg/webp/gif）、style 风格、moderation 审核可选；" +
            "resolution 清晰度（如 512/1K/2K/4K/8K）、aspect_ratio 画幅（如 16:9/9:16/1:1）可选；" +
            "output_format=gif 时还可传 frame_count（2-16 帧）与 frame_duration_ms（每帧毫秒，≥20）生成动态 GIF；" +
            "save_to_workspace=true 时另存一份到当前会话工作区 media/ 目录（用户要求保存到工作区/项目时使用）；" +
            "prompt 默认直接使用用户的提示词：原样使用用户的提示词，直接填写用户给出的画面描述原话（仅去掉「帮我画」「生成一张」等指令词），" +
            "不要解释用户意图、改写、扩写、润色或翻译，不要添加用户未提及的元素与修饰词（如「高清、电影感、唯美、大片感、杰作、8K」等），" +
            "也不要在 prompt 里写「用户想要…」「请生成…」之类的说明句；" +
            "仅在用户明确要求优化/润色/扩写提示词时，才先按用户要求优化提示词，再用优化后的提示词填入 prompt；" +
            "画幅、清晰度、尺寸、GIF 等要求用对应参数表达，用户未提出时不要擅自指定；" +
            "参数取值超出模型配置范围时自动回落到该模型的默认值。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("prompt") {
                put("type", "string")
                put(
                    "description",
                    "用户原始提示词（画面描述）：默认直接逐字沿用用户原话，只去掉「帮我生成一张…」等指令外壳；" +
                        "不要解释、改写、扩写或添加用户未提及的元素与修饰词；" +
                        "仅当用户明确要求优化/润色提示词时，才填入按用户要求优化后的提示词",
                )
            }
            putJsonObject("model") {
                put("type", "string")
                put("description", "可选：指定能力配置的显示名称（多套配置时按媒体能力说明中的名称选择；省略自动选择）")
            }
            putJsonObject("size") {
                put("type", "string")
                put("description", "图片尺寸，如 1024x1024、1024x1536、1536x1024，默认 1024x1024")
            }
            putJsonObject("n") {
                put("type", "integer")
                put("description", "生成数量 1-4，默认 1")
            }
            putJsonObject("quality") {
                put("type", "string")
                put("description", "可选质量档位，如 auto、high、medium、low（省略用模型默认）")
            }
            putJsonObject("background") {
                put("type", "string")
                put("description", "可选背景处理，如 auto、opaque、transparent（透明背景，省略用模型默认）")
            }
            putJsonObject("output_format") {
                put("type", "string")
                put("description", "可选输出格式：png、jpeg、webp、gif（gif 为动态图，可配合 frame_count / frame_duration_ms；省略用模型默认）")
            }
            putJsonObject("resolution") {
                put("type", "string")
                put("description", "可选清晰度档位，如 512、1K、2K、4K、8K、auto（以媒体能力说明中的清晰度为准）")
            }
            putJsonObject("aspect_ratio") {
                put("type", "string")
                put("description", "可选画幅比例，如 1:1、16:9、9:16、4:3、auto（以媒体能力说明中的画幅为准）")
            }
            putJsonObject("frame_count") {
                put("type", "integer")
                put("description", "可选 GIF 帧数（2-16）；仅 output_format=gif 时生效")
            }
            putJsonObject("frame_duration_ms") {
                put("type", "integer")
                put("description", "可选 GIF 每帧时长（毫秒，≥20）；仅 output_format=gif 时生效")
            }
            putJsonObject("style") {
                put("type", "string")
                put("description", "可选风格，如 vivid、natural（省略用模型默认）")
            }
            putJsonObject("moderation") {
                put("type", "string")
                put("description", "可选审核强度，如 auto、low（省略用模型默认）")
            }
            putJsonObject("save_to_workspace") {
                put("type", "boolean")
                put("description", "是否另存一份到当前会话工作区的 media/ 目录（默认 false；用户要求保存到工作区时传 true）")
            }
        }
        putJsonArray("required") { add(kotlinx.serialization.json.JsonPrimitive("prompt")) }
    }

    override val timeoutMs: Long = 9_999_000L

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val requested = argText(args, "model")
        val candidates = when (
            val resolved = resolveMedia(ctx, MediaKind.IMAGE, SmartCapability.GENERATE, requested)
        ) {
            is MediaResolve.Ready -> resolved.models
            is MediaResolve.Failed -> return resolved.message
        }
        val prompt = unwrapMediaPrompt((args["prompt"] as? String).orEmpty())
        if (prompt.isEmpty()) return "缺少 prompt：请描述要生成的图片内容。"
        val n = ((args["n"] as? Number)?.toInt() ?: 1).coerceIn(1, 4)
        var lastError: Exception? = null
        for (model in candidates) {
            val options = model.mediaOptions
            val size = configuredOption(argText(args, "size"), options) { it.sizes to it.size }
                ?: "1024x1024"
            val quality = configuredOption(argText(args, "quality"), options) { it.qualities to it.quality }.orEmpty()
            val background = configuredOption(argText(args, "background"), options) { it.backgrounds to it.background }.orEmpty()
            val outputFormat = configuredOption(argText(args, "output_format"), options) { it.outputFormats to it.outputFormat }.orEmpty()
            val style = configuredOption(argText(args, "style"), options) { it.styles to it.style }.orEmpty()
            val moderation = configuredOption(argText(args, "moderation"), options) { it.moderations to it.moderation }.orEmpty()
            val resolution = configuredOption(argText(args, "resolution"), options) { it.resolutions to it.resolution }
                .orEmpty().takeUnless { isAutoChoice(it) }.orEmpty()
            val aspect = configuredOption(
                argText(args, "aspect_ratio"), options,
            ) { it.aspectRatios to it.aspectRatio }.orEmpty().takeUnless { isAutoChoice(it) }
            val isGif = outputFormat.equals("gif", ignoreCase = true)
            val frameCount = if (isGif) {
                configuredOption(argText(args, "frame_count"), options) { it.frameCounts to it.frameCount }
                    ?.toIntOrNull()?.coerceIn(2, 16) ?: 0
            } else 0
            val frameDuration = if (isGif) {
                configuredOption(
                    argText(args, "frame_duration_ms"), options,
                ) { it.frameDurations to it.frameDurationMs }?.toIntOrNull()?.coerceAtLeast(20) ?: 0
            } else 0
            val client = MediaClient(model.baseUrl, model.apiKey, model.requestModel)

            ctx.emitProgress("正在生成图片…", 10)
            val batch = try {
                client.generateImage(
                    prompt, size, n, quality, background, outputFormat, style, moderation,
                    aspectRatio = aspect, resolution = resolution,
                    frameCount = frameCount, frameDurationMs = frameDuration,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FileLogger.log("media", "图片生成失败，尝试下一套配置")
                lastError = e
                continue
            }
            ctx.checkCancelled()
            ctx.emitProgress("正在保存图片…", 85)

            val saved = batch.images.map { MediaFiles.saveImage(ctx.appContext, it.bytes) }
            val workspacePaths = if (argBool(args, "save_to_workspace")) {
                saved.mapNotNull { saveMediaToWorkspace(ctx, it) }
            } else emptyList()
            ctx.emitProgress("图片已生成", 100)
            return buildString {
                val gifNote = if (isGif) {
                    "，GIF" + (if (frameCount > 0) " ${frameCount} 帧" else "") +
                        (if (frameDuration > 0) " 每帧 ${frameDuration}ms" else "")
                } else ""
                appendLine("已生成 ${saved.size} 张图片（$size$gifNote）。")
                batch.images.firstOrNull()?.revisedPrompt?.takeIf { it.isNotBlank() }?.let {
                    appendLine("上游改写后的提示词：$it")
                }
                appendLine("图片仅保存在应用内，需要留存时在查看器里点「保存」写入相册。")
                saved.forEach { appendLine("MEDIA_IMAGES=${it.absolutePath}") }
                if (argBool(args, "save_to_workspace")) {
                    if (workspacePaths.isEmpty()) {
                        appendLine("未能保存到工作区：当前会话未绑定工作区或写入失败，可先创建/选择工作区后重试。")
                    } else {
                        workspacePaths.forEach { appendLine("已保存到工作区：$it") }
                    }
                }
            }.trim()
        }
        return "图片生成失败（已尝试全部可用配置）：${lastError?.javaClass?.simpleName ?: "无可用配置"}" +
            mediaHintTail(ctx, MediaKind.IMAGE, candidates.size)
    }
}

class EditImageTool : Tool {

    override val name: String = "edit_image"

    override val description: String =
        "基于已有图片进行编辑（改风格、换背景、局部修改、图生图、多图合成）。用户上传图片后说「把这张图改成…」" +
            "「换背景」「加个元素」「把这几张图合成」时调用；" +
            "本会话生成的图片同样可以再次编辑（用生成图编号 G1=最近生成，或直接传结果里给出的绝对路径）。" +
            "智能模型下可按「媒体能力说明」在 model 参数填写合适的能力配置显示名，" +
            "省略自动选择；其他模型优先使用图片类别模型。参数 image 可填会话图片的序号（1=最近上传）、生成图编号（G1）、" +
            "文件名关键词或绝对路径，支持逗号分隔多张（如「1,G2」，上限见模型配置）；prompt 描述编辑要求，" +
            "尽量原样使用用户的编辑提示词（只写需要修改的内容并沿用用户原话，如「把背景换成海边」「把外套改成红色」），" +
            "不要解释、扩写或添加用户未提及的修饰；未要求改变的部分保持原样，不要重写整幅画面；" +
            "仅在用户明确要求优化/润色编辑提示词时，才先按用户要求优化再用优化后的提示词填入 prompt；" +
            "n 为生成张数（1-4，默认 1）；" +
            "mask 可选（蒙版图片路径/序号，GIF 输出会自动忽略蒙版）；output_format 支持 png/jpeg/webp/gif；" +
            "resolution 清晰度、aspect_ratio 画幅、帧参数 frame_count/frame_duration_ms 同生成工具。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("prompt") {
                put("type", "string")
                put(
                    "description",
                    "编辑要求（用户原始提示词）：默认直接逐字沿用用户原话，只描述要改的内容；" +
                        "不要解释、改写、扩写或添加用户未提及的改动与修饰；" +
                        "仅当用户明确要求优化/润色编辑提示词时，才填入按用户要求优化后的版本",
                )
            }
            putJsonObject("n") {
                put("type", "integer")
                put("description", "可选生成张数 1-4，默认 1")
            }
            putJsonObject("image") {
                put("type", "string")
                put("description", "输入图片：会话上传图序号（1=最近上传）、本会话生成图编号（G1=最近生成）、" +
                    "文件名关键词或绝对路径；" +
                    "多张用逗号分隔（如 1,G2），模型不支持多图时只取第一张")
            }
            putJsonObject("model") {
                put("type", "string")
                put("description", "可选：指定能力配置的显示名称（多套配置时按媒体能力说明中的名称选择；省略自动选择）")
            }
            putJsonObject("mask") {
                put("type", "string")
                put("description", "可选蒙版：需重绘区域为透明的 PNG，填序号/关键词/绝对路径")
            }
            putJsonObject("size") {
                put("type", "string")
                put("description", "输出尺寸，如 1024x1024，默认 1024x1024")
            }
            putJsonObject("quality") {
                put("type", "string")
                put("description", "可选质量档位，如 auto、high、medium、low（省略用模型默认）")
            }
            putJsonObject("background") {
                put("type", "string")
                put("description", "可选背景处理，如 auto、opaque、transparent（省略用模型默认）")
            }
            putJsonObject("output_format") {
                put("type", "string")
                put("description", "可选输出格式：png、jpeg、webp、gif（gif 为动态图，忽略 mask；省略用模型默认）")
            }
            putJsonObject("resolution") {
                put("type", "string")
                put("description", "可选清晰度档位，如 512、1K、2K、4K、8K、auto")
            }
            putJsonObject("aspect_ratio") {
                put("type", "string")
                put("description", "可选画幅比例，如 1:1、16:9、9:16、auto")
            }
            putJsonObject("frame_count") {
                put("type", "integer")
                put("description", "可选 GIF 帧数（2-16）；仅 output_format=gif 时生效")
            }
            putJsonObject("frame_duration_ms") {
                put("type", "integer")
                put("description", "可选 GIF 每帧时长（毫秒，≥20）；仅 output_format=gif 时生效")
            }
            putJsonObject("save_to_workspace") {
                put("type", "boolean")
                put("description", "是否另存一份到当前会话工作区的 media/ 目录（默认 false；用户要求保存到工作区时传 true）")
            }
        }
        putJsonArray("required") {
            add(kotlinx.serialization.json.JsonPrimitive("prompt"))
            add(kotlinx.serialization.json.JsonPrimitive("image"))
        }
    }

    override val timeoutMs: Long = 9_999_000L

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val requested = argText(args, "model")
        val candidates = when (
            val resolved = resolveMedia(ctx, MediaKind.IMAGE, SmartCapability.EDIT, requested)
        ) {
            is MediaResolve.Ready -> resolved.models
            is MediaResolve.Failed -> return resolved.message
        }
        val prompt = unwrapMediaPrompt((args["prompt"] as? String).orEmpty())
        if (prompt.isEmpty()) return "缺少 prompt：请描述希望如何修改图片。"
        val imageArg = (args["image"] as? String)?.trim().orEmpty()
        if (imageArg.isEmpty()) return "缺少 image：请提供要编辑的图片序号、文件名或路径。"
        val n = ((args["n"] as? Number)?.toInt() ?: 1).coerceIn(1, 4)

        val images = sessionAttachments(ctx.appContext, ctx.sessionId)
            .filter { it.kind == "image" || it.mime.startsWith("image/") || isImageName(it.name) }
        val maxRefs = maxOf(1, candidates.maxOfOrNull { it.mediaOptions?.maxReferences ?: 1 } ?: 1)
        val sourceArgs = imageArg.split(',', '，', ';', '；', ' ')
            .map { it.trim() }.filter { it.isNotEmpty() }.take(maxRefs)
        val sources = sourceArgs.mapNotNull { ref -> resolveImage(ctx, ref) }
        if (sources.isEmpty()) {
            return "没有找到图片「$imageArg」。\n可用图片：\n" + imageList(ctx, images)
        }
        val missing = sourceArgs.size - sources.size
        val mask = (args["mask"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { resolveImage(ctx, it)?.first }

        var lastError: Exception? = null
        for (model in candidates) {
            val options = model.mediaOptions
            val size = configuredOption(argText(args, "size"), options) { it.sizes to it.size }
                ?: "1024x1024"
            val quality = configuredOption(argText(args, "quality"), options) { it.qualities to it.quality }.orEmpty()
            val background = configuredOption(argText(args, "background"), options) { it.backgrounds to it.background }.orEmpty()
            val outputFormat = configuredOption(argText(args, "output_format"), options) { it.outputFormats to it.outputFormat }.orEmpty()
            val resolution = configuredOption(argText(args, "resolution"), options) { it.resolutions to it.resolution }
                .orEmpty().takeUnless { isAutoChoice(it) }.orEmpty()
            val aspect = configuredOption(
                argText(args, "aspect_ratio"), options,
            ) { it.aspectRatios to it.aspectRatio }.orEmpty().takeUnless { isAutoChoice(it) }
            val isGif = outputFormat.equals("gif", ignoreCase = true)
            val frameCount = if (isGif) {
                configuredOption(argText(args, "frame_count"), options) { it.frameCounts to it.frameCount }
                    ?.toIntOrNull()?.coerceIn(2, 16) ?: 0
            } else 0
            val frameDuration = if (isGif) {
                configuredOption(
                    argText(args, "frame_duration_ms"), options,
                ) { it.frameDurations to it.frameDurationMs }?.toIntOrNull()?.coerceAtLeast(20) ?: 0
            } else 0
            val client = MediaClient(model.baseUrl, model.apiKey, model.requestModel)

            ctx.emitProgress("正在编辑图片…", 10)
            val batch = try {
                client.editImage(
                    prompt, sources.map { it.first }, mask, size, n, quality, background, outputFormat,
                    aspectRatio = aspect, resolution = resolution,
                    frameCount = frameCount, frameDurationMs = frameDuration,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FileLogger.log("media", "图片编辑失败，尝试下一套配置")
                lastError = e
                continue
            }
            ctx.checkCancelled()
            ctx.emitProgress("正在保存图片…", 85)

            val saved = batch.images.map { MediaFiles.saveImage(ctx.appContext, it.bytes) }
            val workspacePaths = if (argBool(args, "save_to_workspace")) {
                saved.mapNotNull { saveMediaToWorkspace(ctx, it) }
            } else emptyList()
            ctx.emitProgress("图片编辑完成", 100)
            return buildString {
                appendLine(
                    "已编辑图片「${sources.joinToString("、") { it.second }}」，生成 ${saved.size} 张结果。",
                )
                if (missing > 0) appendLine("（有 $missing 张参考图未找到，已忽略。）")
                appendLine("图片仅保存在应用内，需要留存时在查看器里点「保存」写入相册。")
                saved.forEach { appendLine("MEDIA_IMAGES=${it.absolutePath}") }
                if (argBool(args, "save_to_workspace")) {
                    if (workspacePaths.isEmpty()) {
                        appendLine("未能保存到工作区：当前会话未绑定工作区或写入失败，可先创建/选择工作区后重试。")
                    } else {
                        workspacePaths.forEach { appendLine("已保存到工作区：$it") }
                    }
                }
            }.trim()
        }
        return "图片编辑失败（已尝试全部可用配置）：${lastError?.javaClass?.simpleName ?: "无可用配置"}" +
            mediaHintTail(ctx, MediaKind.IMAGE, candidates.size)
    }
}

class GenerateVideoTool : Tool {

    override val name: String = "generate_video"

    override val description: String =
        "使用当前模型生成短视频。用户说「生成视频」「做一个动画」「图片动起来」时调用。" +
            "智能模型下可按「媒体能力说明」在 model 参数填写合适的能力配置显示名，省略自动选择（失败会自动换用其他配置）；" +
            "其他模型优先使用视频类别模型。参数 prompt 为视频描述；seconds 时长（秒，在模型配置的时长范围内取值，" +
            "省略则取范围中值）；resolution 清晰度（如 720p/1080p，按能力说明选择）；size 尺寸（默认 1280x720）；" +
            "aspect_ratio 画幅（如 16:9）；image 可选，作为首帧的图片（会话序号/生成图编号 G1=本会话最近生成图/文件名关键词/绝对路径）——" +
            "你之前生成的图片可以直接作为视频首帧。prompt 默认直接使用用户的视频提示词：原样使用用户的视频提示词，" +
            "直接填写用户给出的描述原话（仅去掉「帮我生成视频」等指令词），聚焦用户提到的内容——主体动作、场景变化与镜头运动，" +
            "不要解释、改写、扩写剧情或翻译，也不要添加用户未提及的元素与风格修饰（如「电影感、大片感、超高细节、8K」等）；" +
            "仅在用户明确要求优化/润色/扩写提示词时，才先按用户要求优化再用优化后的提示词填入 prompt；" +
            "提供首帧图时只描述它如何运动变化，不要另起与原图不符的画面。" +
            "视频生成耗时较长（通常数分钟），调用后请等待工具返回结果。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("prompt") {
                put("type", "string")
                put(
                    "description",
                    "视频内容描述（用户原始提示词）：默认直接逐字沿用用户原话的动作、场景与镜头要求；" +
                        "不要解释、改写、扩写剧情或添加用户未提及的风格修饰；有首帧参考图时只描述运动与变化；" +
                        "仅当用户明确要求优化/润色提示词时，才填入按用户要求优化后的版本",
                )
            }
            putJsonObject("model") {
                put("type", "string")
                put("description", "可选：指定能力配置的显示名称（多套配置时按媒体能力说明中的名称选择；省略自动选择）")
            }
            putJsonObject("seconds") {
                put("type", "string")
                put("description", "视频时长（秒），在模型配置的时长范围内取值（如范围 4-15 则传 8）；省略取范围中值")
            }
            putJsonObject("resolution") {
                put("type", "string")
                put("description", "可选清晰度档位，如 480p、720p、1080p、4k（以媒体能力说明中的清晰度为准）")
            }
            putJsonObject("size") {
                put("type", "string")
                put("description", "视频尺寸，如 1280x720、720x1280，默认 1280x720")
            }
            putJsonObject("aspect_ratio") {
                put("type", "string")
                put("description", "画幅比例，如 16:9、9:16、1:1")
            }
            putJsonObject("image") {
                put("type", "string")
                put("description", "可选首帧参考图：会话图片序号、生成图编号（G1=本会话最近生成的图片）、文件名关键词或绝对路径")
            }
        }
        putJsonArray("required") { add(kotlinx.serialization.json.JsonPrimitive("prompt")) }
    }

    override val timeoutMs: Long = 9_999_000L

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val requested = argText(args, "model")
        val candidates = when (
            val resolved = resolveMedia(ctx, MediaKind.VIDEO, SmartCapability.GENERATE, requested)
        ) {
            is MediaResolve.Ready -> resolved.models
            is MediaResolve.Failed -> return resolved.message
        }
        val prompt = unwrapMediaPrompt((args["prompt"] as? String).orEmpty())
        if (prompt.isEmpty()) return "缺少 prompt：请描述要生成的视频内容。"
        val reference = (args["image"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { resolveImage(ctx, it)?.first }

        var lastError: Exception? = null
        var current: MediaVideoTask? = null
        var usedModel: ModelConfig? = null
        var usedSeconds = ""
        var usedSize = ""
        for (model in candidates) {
            val options = model.mediaOptions
            val seconds = videoSecondsChoice(
                args["seconds"]?.let { (it as? Number)?.toInt()?.toString() ?: (it as? String)?.trim() },
                options,
            )
            val size = configuredOption(argText(args, "size"), options) { it.sizes to it.size }
                ?: "1280x720"
            val aspect = configuredOption(argText(args, "aspect_ratio"), options) { it.aspectRatios to it.aspectRatio }
            val resolution = configuredOption(argText(args, "resolution"), options) { it.resolutions to it.resolution }
                .orEmpty()
            val client = MediaClient(model.baseUrl, model.apiKey, model.requestModel)

            ctx.emitProgress("正在创建视频任务…", 5)
            val task = try {
                client.createVideo(prompt, seconds, size, aspect, resolution, reference)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FileLogger.log("media", "视频任务创建失败，尝试下一套配置")
                lastError = e
                continue
            }
            current = task
            usedModel = model
            usedSeconds = seconds
            usedSize = size
            break
        }
        val created = current
            ?: return "视频任务创建失败（已尝试全部可用配置）：${lastError?.javaClass?.simpleName ?: "无可用配置"}" +
                mediaHintTail(ctx, MediaKind.VIDEO, candidates.size)
        val model = usedModel!!

        var currentTask = created
        val deadline = System.currentTimeMillis() + timeoutMs - 60_000L
        while (true) {
            ctx.checkCancelled()
            when (currentTask.status.lowercase()) {
                "completed", "succeeded", "success" -> break
                "failed", "error", "cancelled", "canceled" ->
                    return "视频生成失败：${currentTask.error?.takeIf { it.isNotBlank() } ?: currentTask.status}" +
                        mediaHintTail(ctx, MediaKind.VIDEO, candidates.size)
                else -> Unit
            }
            if (System.currentTimeMillis() >= deadline) {
                return "视频生成超时，请稍后重试或调整描述。"
            }
            ctx.emitProgress(
                "视频生成中（${currentTask.progress.coerceIn(0, 99)}%）…",
                currentTask.progress.coerceIn(0, 99),
            )
            delay(5_000L)
            currentTask = try {
                MediaClient(model.baseUrl, model.apiKey, model.requestModel).getVideo(currentTask.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return "查询视频任务失败：${e.message ?: e.javaClass.simpleName}"
            }
        }
        ctx.emitProgress("正在下载视频…", 95)
        val bytes = try {
            MediaClient(model.baseUrl, model.apiKey, model.requestModel).downloadVideo(currentTask.id, currentTask.url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return "视频下载失败：${e.message ?: e.javaClass.simpleName}"
        }
        val file = MediaFiles.saveVideo(ctx.appContext, bytes)
        val exported = MediaFiles.export(ctx.appContext, file, "video/mp4")
        ctx.emitProgress("视频已生成", 100)
        return buildString {
            appendLine("已生成视频（${usedSeconds} 秒，$usedSize）。")
            exported?.let { appendLine("已同时保存到：$it") }
            appendLine("MEDIA_VIDEOS=${file.absolutePath}")
        }.trim()
    }
}

class GenerateSpeechTool : Tool {

    override val name: String = "generate_speech"

    override val description: String =
        "将文本转换为语音。用户要求朗读、配音、生成语音或音频时调用。" +
            "智能模型下可按「媒体能力说明」在 model 参数填写合适的能力配置显示名，省略自动选择；" +
            "其他模型使用已配置的 tts 类别模型。参数 text 必填（要朗读的文本）；voice 音色、format 输出格式、speed 语速可选，" +
            "取值来自当前语音模型的参数范围，省略时使用默认值；filename 可选，自定义生成的音频文件名（只填名称无需路径，" +
            "自动清洗非法字符并按输出格式补全扩展名；省略时使用随机名称 speech_日期_时间_随机数）；" +
            "style 为风格指令（如沉稳电台腔、语速稍慢；" +
            "MiMo 音色设计 voicedesign 模型必填，填音色描述）；clone_sample 为音色克隆参考音频（mp3/wav，" +
            "填会话音频附件序号/文件名或应用内绝对路径，仅 MiMo 克隆模型使用）；" +
            "save_to_workspace=true 时另存一份到当前会话工作区的 media/ 目录（用户要求保存到工作区时使用）。" +
            "text 默认直接使用用户要朗读的文字：必须原样使用用户要朗读的文字，逐字保留原有措辞与标点，不改写、不缩写、不增删、不解释；" +
            "仅在用户明确要求润色/改写要朗读的文字（如改得更口语、加语气词）时，才先按用户要求改写再填入 text；" +
            "style 仅在用户要求特定语气/情绪/节奏或音色设计模型需要音色描述时按用户原话填写，不解释不扩写，用户未提就省略；" +
            "用户指定音频文件名时填 filename（如「开场白」或「开场白.mp3」）。" +
            "生成结果仅保存在应用内供气泡预览播放，不会自动写入系统音频文件夹（用户需要时可在气泡菜单中自行保存至本机）。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("text") {
                put("type", "string")
                put("description", "要转换为语音的文本（用户原始文字）：默认原样使用用户提供的文字与标点，不改写、不缩写、不增删、不解释；" +
                    "仅当用户明确要求润色/改写文本时，才填入按用户要求改写后的版本")
            }
            putJsonObject("filename") {
                put("type", "string")
                put("description", "可选：自定义音频文件名（只取名称部分，如 开场白 或 开场白.mp3；自动清洗非法字符并按输出格式补全扩展名）；" +
                    "用户指定文件名时填写，省略使用随机名称")
            }
            putJsonObject("voice") {
                put("type", "string")
                put("description", "音色（可选，省略用语音模型默认音色）")
            }
            putJsonObject("format") {
                put("type", "string")
                put("description", "输出格式，如 mp3、wav（可选，省略用默认格式）")
            }
            putJsonObject("speed") {
                put("type", "string")
                put("description", "语速倍数，如 0.5、1.0、1.5（可选，省略用默认语速）")
            }
            putJsonObject("style") {
                put("type", "string")
                put(
                    "description",
                    "可选风格指令（自然语言描述音色/情绪/节奏）；仅在用户要求特定语气/情绪/节奏，" +
                        "或 MiMo voicedesign 模型必填音色描述时填写，尽量沿用用户原话、不解释不扩写；其余情况省略用模型默认",
                )
            }
            putJsonObject("clone_sample") {
                put("type", "string")
                put("description", "可选音色克隆参考音频（mp3/wav）：会话音频附件序号（1=最近）、文件名关键词或应用内绝对路径")
            }
            putJsonObject("save_to_workspace") {
                put("type", "boolean")
                put("description", "是否把语音另存一份到当前会话工作区的 media/ 目录（默认 false；用户要求保存到工作区时传 true）")
            }
            putJsonObject("model") {
                put("type", "string")
                put("description", "可选：指定能力配置的显示名称（多套配置时按媒体能力说明中的名称选择；省略自动选择）")
            }
        }
        putJsonArray("required") { add(kotlinx.serialization.json.JsonPrimitive("text")) }
    }

    override val timeoutMs: Long = 9_999_000L

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val requested = argText(args, "model")
        val candidates = when (
            val resolved = resolveMedia(ctx, MediaKind.TTS, SmartCapability.GENERATE, requested)
        ) {
            is MediaResolve.Ready -> resolved.models
            is MediaResolve.Failed -> return resolved.message
        }
        val text = (args["text"] as? String)?.trim().orEmpty()
        if (text.isEmpty()) return "缺少 text：请提供要转换为语音的文本。"
        val defaults = MediaOptions.forCategory(ModelCategory.TTS)
        val styleArg = (args["style"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val cloneArg = (args["clone_sample"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val cloneSample = cloneArg?.let { resolveCloneSample(ctx, it) }
        if (cloneArg != null && cloneSample == null) {
            return "没有找到参考音频「$cloneArg」：请先发送音频附件，或用会话附件序号/文件名/应用内绝对路径指定（仅支持 mp3/wav）。"
        }

        var lastError: Exception? = null
        for (model in candidates) {
            val options = model.mediaOptions ?: defaults
            val voice = pickOption(argText(args, "voice"), options.voices, options.voice, defaults.voices)
            val format = pickOption(
                argText(args, "format"),
                options.audioFormats,
                options.audioFormat,
                defaults.audioFormats,
            ).ifBlank { defaults.audioFormat }
            val speed = pickOption(argText(args, "speed"), options.speeds, options.speed, defaults.speeds)
            val instructions = styleArg ?: options.instructions.takeIf { it.isNotBlank() }.orEmpty()
            val maxChars = options.maxChars.takeIf { it > 0 } ?: defaults.maxChars
            if (maxChars > 0 && text.length > maxChars) {
                return "文本超过语音模型单次上限（$maxChars 字），请缩短后重试。"
            }

            ctx.emitProgress("正在生成语音…", 10)
            val result = try {
                MediaClient(model.baseUrl, model.apiKey, model.requestModel)
                    .generateSpeech(
                        text = text,
                        voice = voice,
                        format = format,
                        speed = speed,
                        style = instructions,
                        cloneSample = if (cloneArg != null) cloneSample?.first else null,
                    )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FileLogger.log("media", "语音生成失败，尝试下一套配置")
                lastError = e
                continue
            }
            val customFileName = AgentWorkspace.pickArg(args, listOf("filename", "file_name", "name", "audio_name"))
            ctx.checkCancelled()
            ctx.emitProgress("正在保存语音…", 90)

            val file = MediaFiles.saveAudio(ctx.appContext, result.bytes, result.format, customFileName)
            val workspacePath = if (argBool(args, "save_to_workspace")) {
                saveMediaToWorkspace(ctx, file)
            } else null
            ctx.emitProgress("语音已生成", 100)
            return buildString {
                val styleNote = if (instructions.isNotBlank()) "，含风格/音色指令" else ""
                appendLine(
                    "已生成语音（${result.format.uppercase()}，音色 ${voice.ifBlank { "默认" }}$styleNote），文件名：${file.name}。",
                )
                result.finalText?.takeIf { it.isNotBlank() }?.let {
                    appendLine("最终播报文本：$it")
                }
                appendLine("音频仅保存在应用内，未自动写入系统音频文件夹（用户需要时可在气泡菜单中保存至本机）。")
                if (argBool(args, "save_to_workspace")) {
                    if (workspacePath != null) {
                        appendLine("已保存到工作区：$workspacePath")
                    } else {
                        appendLine("未能保存到工作区：当前会话未绑定工作区或写入失败，可先创建/选择工作区后重试。")
                    }
                }
                appendLine("MEDIA_AUDIOS=${file.absolutePath}")
            }.trim()
        }
        val reason = lastError?.message?.takeIf { it.isNotBlank() }
            ?: lastError?.javaClass?.simpleName
            ?: "无可用配置"
        return "语音生成失败（已尝试全部可用配置）：$reason" +
            mediaHintTail(ctx, MediaKind.TTS, candidates.size)
    }
}
