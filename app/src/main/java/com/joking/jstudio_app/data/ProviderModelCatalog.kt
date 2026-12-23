package com.joking.jstudio_app.data

import java.security.MessageDigest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class ProviderModel(
    val id: String,
    val displayName: String = "",
)

object ProviderModelCatalog {

    const val MAX_MODELS = 500

    private const val MAX_MODEL_ID_LENGTH = 200
    private const val MAX_DISPLAY_NAME_LENGTH = 120

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String, limit: Int = MAX_MODELS): List<ProviderModel>? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val root = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() ?: return null
        val items: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> {
                (root["data"] as? JsonArray)
                    ?: (root["models"] as? JsonArray)
                    ?: (root["result"] as? JsonArray)
                    ?: return emptyList()
            }
            else -> return null
        }
        val out = LinkedHashMap<String, ProviderModel>()
        val max = limit.coerceIn(1, MAX_MODELS)
        for (item in items) {
            val model = parseItem(item) ?: continue
            if (out.size >= max) break
            if (!out.containsKey(model.id)) out[model.id] = model
        }
        return out.values.toList()
    }

    private fun parseItem(item: JsonElement): ProviderModel? {
        val rawId: String
        val display: String
        when (item) {
            is JsonPrimitive -> {
                if (item is JsonNull) return null
                rawId = item.content.trim()
                display = ""
            }
            is JsonObject -> {
                rawId = firstText(item, "id", "model", "slug", "name").orEmpty()
                display = firstText(item, "display_name", "displayName", "display", "name")
                    .orEmpty()
            }
            else -> return null
        }
        val id = sanitizeId(rawId) ?: return null
        val cleanDisplay = ModelEndpointPolicy.sanitizeText(display, MAX_DISPLAY_NAME_LENGTH)
            .takeIf { it.isNotEmpty() && it != id && it != "models/$id" }
            .orEmpty()
        return ProviderModel(id = id, displayName = cleanDisplay)
    }

    private fun firstText(obj: JsonObject, vararg keys: String): String? {
        for (key in keys) {
            val primitive = obj[key] as? JsonPrimitive ?: continue
            if (primitive is JsonNull) continue
            val value = primitive.content.trim()
            if (value.isNotEmpty()) return value
        }
        return null
    }

    private fun sanitizeId(raw: String): String? {
        var value = raw.trim()
        if (value.startsWith("models/", ignoreCase = true)) value = value.substringAfter('/')
        if (value.isEmpty() || value.length > MAX_MODEL_ID_LENGTH) return null
        if (value.any { it.isWhitespace() || Character.isSpaceChar(it) || it.isISOControl() }) return null
        return value
    }
}

object ProviderModelCapabilities {

    private val UNSUPPORTED_HINTS = listOf(
        "embed", "rerank", "moderation", "transcribe", "transcription", "whisper",
        "bge-", "gte-", "jina-", "voyage", "paraphrase", "text-similarity",
        "nomic-embed", "mxbai-embed", "snowflake-arctic-embed", "llama-guard",
    )
    private val IMAGE_HINTS = listOf(
        "dall-e", "gpt-image", "image", "flux", "stable-diffusion", "sdxl",
        "imagen", "seedream", "kolors", "cogview", "playground-v2",
    )
    private val VIDEO_HINTS = listOf(
        "sora", "veo", "kling", "seedance", "hailuo", "runway", "pika",
        "luma-ray", "wan2", "wanx", "video",
    )
    private val TTS_HINTS = listOf(
        "tts", "text-to-speech", "speech", "cosyvoice", "sambert", "fish-speech",
    )
    private val VISION_HINTS = listOf(
        "vision", "-vl", "vl-", "4o", "4.1", "gpt-5", "claude", "gemini",
        "llava", "pixtral", "grok", "qwen-vl", "glm-4v", "internvl",
        "minicpm-v", "molmo", "idefics", "phi-4-multimodal", "mistral-small-3",
    )

    fun category(modelId: String): String? {
        val id = modelId.lowercase()
        if (UNSUPPORTED_HINTS.any { id.contains(it) }) return null
        if (VIDEO_HINTS.any { id.contains(it) }) return ModelCategory.VIDEO
        if (TTS_HINTS.any { id.contains(it) }) return ModelCategory.TTS
        if (IMAGE_HINTS.any { id.contains(it) }) return ModelCategory.IMAGE
        return ModelCategory.CHAT
    }

    fun supportsImageInput(modelId: String): Boolean {
        if (category(modelId) != ModelCategory.CHAT) return false
        val id = modelId.lowercase()
        return VISION_HINTS.any { id.contains(it) }
    }
}

object ProviderModelIds {

    fun entryId(providerId: String, modelId: String): String {
        val digest = MessageDigest.getInstance("SHA-1")
            .digest("$providerId\u0000$modelId".toByteArray(Charsets.UTF_8))
        val hex = "0123456789abcdef"
        val hash = buildString {
            digest.take(10).forEach { byte ->
                val value = byte.toInt() and 0xFF
                append(hex[value ushr 4])
                append(hex[value and 0x0F])
            }
        }
        return "custom-$hash"
    }
}

object ProviderModelImport {

    data class Result(
        val entries: List<RemoteModelEntry>,
        val skipped: Int,
    )

    fun build(
        provider: CustomProvider,
        models: List<ProviderModel>,
        existing: List<RemoteModelEntry>,
        selectedIds: Set<String>? = null,
    ): Result {
        val oldByModel = existing
            .filter { it.providerId == provider.id }
            .associateBy { it.upstreamModelId }
        var skipped = 0
        val entries = ArrayList<RemoteModelEntry>(models.size)
        for (model in models) {
            val picked = selectedIds == null || model.id in selectedIds
            val category = ProviderModelCapabilities.category(model.id)
            if (category == null) {
                if (picked) skipped++
                continue
            }
            if (!picked) continue
            val old = oldByModel[model.id]
            val contextLength = ProviderModelDefaults.contextLength(provider, model.id)
            val outputLength = ProviderModelDefaults.outputLength(provider, model.id)
            val thinkingLevels = if (category == ModelCategory.CHAT) {
                ProviderModelDefaults.thinkingLevels(provider, model.id)
            } else {
                emptyList()
            }
            if (old != null) {
                entries.add(
                    old.copy(
                        name = if (old.name == old.upstreamModelId && model.displayName.isNotBlank()) {
                            model.displayName
                        } else {
                            old.name
                        },
                        provider = provider.name,
                        providerId = provider.id,
                        baseUrl = provider.baseUrl,
                        apiType = provider.apiType.ifBlank { "openai" },
                        key = provider.key,
                        contextLength = contextLength,
                        outputLength = outputLength,
                        thinkingLevels = thinkingLevels,
                        reasoningMode = "auto",
                        tags = emptyList(),
                        dailyMinutes = 0,
                        weeklyMinutes = 0,
                        monthlyMinutes = 0,
                        usageResetAt = "",
                    )
                )
            } else {
                entries.add(
                    RemoteModelEntry(
                        id = ProviderModelIds.entryId(provider.id, model.id),
                        name = model.displayName.ifBlank { model.id },
                        baseUrl = provider.baseUrl,
                        apiType = provider.apiType.ifBlank { "openai" },
                        upstreamModelId = model.id,
                        contextLength = contextLength,
                        outputLength = outputLength,
                        key = provider.key,
                        tags = emptyList(),
                        thinkingLevels = thinkingLevels,
                        provider = provider.name,
                        providerId = provider.id,
                        imageInput = ProviderModelCapabilities.supportsImageInput(model.id),
                        tools = true,
                        reasoningMode = "auto",
                        category = category,
                    )
                )
            }
        }
        return Result(entries = entries, skipped = skipped)
    }
}
