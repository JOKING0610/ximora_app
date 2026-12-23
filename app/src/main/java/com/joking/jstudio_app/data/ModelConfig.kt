package com.joking.jstudio_app.data

const val DEFAULT_CONTEXT_LENGTH = 128_000

object BillingMode {
    const val FREE = "free"
    const val TOKEN = "token"
    const val CALL = "call"

    fun normalize(raw: String): String = when (raw.trim().lowercase()) {
        TOKEN -> TOKEN
        CALL -> CALL
        else -> FREE
    }
}

data class ModelEndpoint(
    val baseUrl: String,
    val apiKey: String,
    val label: String = "",
) {
    override fun toString(): String =
        "ModelEndpoint(baseUrl=$baseUrl, apiKey=${maskSecret(apiKey)}, label=$label)"
}

data class ModelConfig(
    val id: String,
    val name: String,
    val baseUrl: String,
    val upstreamModelId: String = "",
    val apiKey: String = "",
    val series: String = "other",
    val contextLength: Int? = null,
    val maxOutput: Int? = null,
    val imageInput: Boolean = true,
    val tools: Boolean = true,
    val reasoningMode: String = "effort",
    val category: String = ModelCategory.CHAT,
    val compose: SmartCompose = SmartCompose(),
    val mediaOptions: MediaOptions? = null,
    val systemPrompt: String = "",
    val alternatives: List<ModelEndpoint> = emptyList(),
    val billingMode: String = BillingMode.FREE,
    val billingInputMultiplier: Double = 1.0,
    val billingOutputMultiplier: Double = 1.0,
    val billingCacheReadMultiplier: Double = 1.0,
    val billingCacheWriteMultiplier: Double = 1.0,
    val billingPerCall: Double = 0.0,
) {
    val effectiveContextLength: Int
        get() = contextLength?.takeIf { it > 0 } ?: DEFAULT_CONTEXT_LENGTH

    val requestModel: String
        get() = upstreamModelId.ifBlank { id }

    override fun toString(): String =
        "ModelConfig(id=$id, name=$name, baseUrl=$baseUrl, upstreamModelId=$upstreamModelId, " +
            "apiKey=${maskSecret(apiKey)}, series=$series, contextLength=$contextLength, " +
            "maxOutput=$maxOutput, imageInput=$imageInput, tools=$tools, reasoningMode=$reasoningMode, " +
            "category=$category, compose=$compose, mediaOptions=$mediaOptions, " +
            "systemPrompt=$systemPrompt, alternatives=$alternatives, " +
            "billingMode=$billingMode, billingInputMultiplier=$billingInputMultiplier, " +
            "billingOutputMultiplier=$billingOutputMultiplier, " +
            "billingCacheReadMultiplier=$billingCacheReadMultiplier, " +
            "billingCacheWriteMultiplier=$billingCacheWriteMultiplier, billingPerCall=$billingPerCall)"
}

private fun maskSecret(value: String): String = if (value.isEmpty()) "" else "***"

fun emptyModelConfig(): ModelConfig = ModelConfig(
    id = "",
    name = "",
    baseUrl = "",
    apiKey = "",
)

fun resolveCustomChatConfig(selectedKey: String): ModelConfig? {
    if (selectedKey.isEmpty()) return null
    val entry = CustomModels.find(selectedKey) ?: return null
    if (!ModelCategory.supportsChat(entry.category)) return null
    return entry.toModelConfig()
}

fun resolveActiveChatConfig(selectedKey: String): ModelConfig? =
    resolveCustomChatConfig(selectedKey)
        ?: CustomModels.models.value.firstOrNull { ModelCategory.supportsChat(it.category) }
            ?.toModelConfig()

fun RemoteModelEntry.toModelConfig(): ModelConfig = ModelConfig(
    id = id,
    name = name,
    baseUrl = baseUrl,
    upstreamModelId = upstreamModelId,
    apiKey = key,
    series = apiType,
    contextLength = contextLength,
    maxOutput = outputLength,
    imageInput = imageInput,
    tools = tools,
    reasoningMode = effectiveReasoningMode,
    category = category,
    compose = compose,
    mediaOptions = mediaOptions,
    systemPrompt = systemPrompt,
    alternatives = alternatives,
    billingMode = billingMode,
    billingInputMultiplier = billingInputMultiplier,
    billingOutputMultiplier = billingOutputMultiplier,
    billingCacheReadMultiplier = billingCacheReadMultiplier,
    billingCacheWriteMultiplier = billingCacheWriteMultiplier,
    billingPerCall = billingPerCall,
)
