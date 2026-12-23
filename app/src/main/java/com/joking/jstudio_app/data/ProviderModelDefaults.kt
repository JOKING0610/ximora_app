package com.joking.jstudio_app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object ProviderModelDefaults {

    const val FALLBACK_CONTEXT = 128_000
    const val FALLBACK_OUTPUT = 8_192

    private const val DEFAULTS_RESOURCE = "model_defaults.json"
    private val json = Json { ignoreUnknownKeys = true }

    private data class Rule(
        val keywords: List<String>,
        val context: Int,
        val output: Int,
        val thinking: List<String>,
    )

    @Serializable
    private data class DefaultsPayload(val rules: List<DefaultsRule> = emptyList())

    @Serializable
    private data class DefaultsRule(
        val match: List<String> = emptyList(),
        val context: Int = 0,
        val output: Int = 0,
        @SerialName("thinking_levels") val thinkingLevels: List<String> = emptyList(),
    )

    private val rules: List<Rule> by lazy { loadRules() }

    private fun loadRules(): List<Rule> = runCatching {
        val stream = ProviderModelDefaults::class.java.classLoader
            ?.getResourceAsStream(DEFAULTS_RESOURCE)
            ?: return@runCatching emptyList<Rule>()
        val payload = stream.bufferedReader(Charsets.UTF_8).use { reader ->
            json.decodeFromString<DefaultsPayload>(reader.readText())
        }
        payload.rules.mapNotNull { rule ->
            val keywords = rule.match.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            if (keywords.isEmpty()) return@mapNotNull null
            Rule(
                keywords = keywords,
                context = rule.context.takeIf { it > 0 } ?: FALLBACK_CONTEXT,
                output = rule.output.takeIf { it > 0 } ?: FALLBACK_OUTPUT,
                thinking = ThinkingLevels.sanitize(rule.thinkingLevels),
            )
        }
    }.getOrDefault(emptyList())

    private fun match(modelId: String): Rule? {
        val id = modelId.lowercase()
        return rules.firstOrNull { rule -> rule.keywords.all { id.contains(it) } }
    }

    fun contextLength(provider: CustomProvider, modelId: String): Int =
        inferContext(provider.apiType, modelId)

    fun outputLength(provider: CustomProvider, modelId: String): Int =
        inferOutput(provider.apiType, modelId)

    fun thinkingLevels(provider: CustomProvider, modelId: String): List<String> =
        inferThinkingLevels(modelId)

    fun inferContext(apiType: String, modelId: String): Int =
        match(modelId)?.context ?: when {
            apiType.equals("anthropic", ignoreCase = true) -> 200_000
            apiType.equals("gemini", ignoreCase = true) -> 1_000_000
            else -> FALLBACK_CONTEXT
        }

    fun inferOutput(apiType: String, modelId: String): Int =
        match(modelId)?.output ?: FALLBACK_OUTPUT

    fun inferThinkingLevels(modelId: String): List<String> =
        match(modelId)?.thinking.orEmpty()
}
