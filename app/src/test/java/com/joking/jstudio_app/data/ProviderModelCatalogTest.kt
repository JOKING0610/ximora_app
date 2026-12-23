package com.joking.jstudio_app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderModelCatalogTest {

    private fun ids(text: String): List<String> =
        ProviderModelCatalog.parse(text)?.map { it.id }.orEmpty()

    @Test
    fun parsesOpenAiDataList() {
        val text = """
            {"object":"list","data":[
              {"id":"gpt-4o","object":"model","owned_by":"openai"},
              {"id":"gpt-4o-mini","object":"model"}
            ]}
        """.trimIndent()
        assertEquals(listOf("gpt-4o", "gpt-4o-mini"), ids(text))
    }

    @Test
    fun parsesAnthropicDisplayName() {
        val text = """
            {"data":[
              {"id":"claude-sonnet-4-5","display_name":"Claude Sonnet 4.5","type":"model"}
            ]}
        """.trimIndent()
        val models = ProviderModelCatalog.parse(text)!!
        assertEquals("claude-sonnet-4-5", models[0].id)
        assertEquals("Claude Sonnet 4.5", models[0].displayName)
    }

    @Test
    fun parsesGeminiModelsAndStripsPrefix() {
        val text = """
            {"models":[
              {"name":"models/gemini-2.5-flash","displayName":"Gemini 2.5 Flash"},
              {"name":"models/text-embedding-004","displayName":"Embedding 004"}
            ]}
        """.trimIndent()
        val models = ProviderModelCatalog.parse(text)!!
        assertEquals(listOf("gemini-2.5-flash", "text-embedding-004"), models.map { it.id })
        assertEquals("Gemini 2.5 Flash", models[0].displayName)
    }

    @Test
    fun parsesRootArrayAndResultAndDeduplicates() {
        assertEquals(listOf("a", "b"), ids("""["a","b","a"]"""))
        assertEquals(listOf("m1", "m2"), ids("""{"result":[{"model":"m1"},{"slug":"m2"}]}"""))
        assertEquals(listOf("m1"), ids("""[{"id":"m1"},{"id":"m1"}]"""))
    }

    @Test
    fun invalidPayloadReturnsNullAndEmptyListStaysEmpty() {
        assertNull(ProviderModelCatalog.parse("not json"))
        assertEquals(emptyList<String>(), ProviderModelCatalog.parse("[]"))
        assertEquals(emptyList<String>(), ProviderModelCatalog.parse("""{"object":"list"}"""))
        assertEquals(
            emptyList<String>(),
            ProviderModelCatalog.parse("""[{"id":"has space"},{"id":""}]"""),
        )
    }

    @Test
    fun respectsLimit() {
        val text = (1..10).joinToString(",", "[", "]") { """{"id":"m$it"}""" }
        assertEquals(3, ProviderModelCatalog.parse(text, limit = 3)?.size)
    }

    @Test
    fun classifiesMediaAndSkipsUnusableModels() {
        assertNull(ProviderModelCapabilities.category("text-embedding-3-large"))
        assertNull(ProviderModelCapabilities.category("bge-m3"))
        assertNull(ProviderModelCapabilities.category("whisper-1"))
        assertNull(ProviderModelCapabilities.category("llama-guard-3-8b"))
        assertEquals(ModelCategory.IMAGE, ProviderModelCapabilities.category("dall-e-3"))
        assertEquals(ModelCategory.IMAGE, ProviderModelCapabilities.category("gemini-2.5-flash-image"))
        assertEquals(ModelCategory.IMAGE, ProviderModelCapabilities.category("flux-1.1-pro"))
        assertEquals(ModelCategory.VIDEO, ProviderModelCapabilities.category("veo-3.0-generate"))
        assertEquals(ModelCategory.VIDEO, ProviderModelCapabilities.category("sora-2"))
        assertEquals(ModelCategory.TTS, ProviderModelCapabilities.category("tts-1-hd"))
        assertEquals(ModelCategory.TTS, ProviderModelCapabilities.category("cosyvoice-v2"))
        assertEquals(ModelCategory.CHAT, ProviderModelCapabilities.category("deepseek-chat"))
    }

    @Test
    fun detectsVisionChatModels() {
        assertTrue(ProviderModelCapabilities.supportsImageInput("gpt-4o"))
        assertTrue(ProviderModelCapabilities.supportsImageInput("claude-sonnet-4-5"))
        assertTrue(ProviderModelCapabilities.supportsImageInput("qwen2.5-vl-72b-instruct"))
        assertFalse(ProviderModelCapabilities.supportsImageInput("deepseek-chat"))
        assertFalse(ProviderModelCapabilities.supportsImageInput("gpt-4o-mini-tts"))
    }

    @Test
    fun providerImportPreservesExistingSettingsAndSkipsEmbeddings() {        val provider = CustomProvider(
            id = "prov-1",
            name = "示例",
            baseUrl = "https://api.example.com/v1",
            key = "sk-1",
            contextLength = 32000,
            outputLength = 2048,
            thinkingLevels = listOf("low", "high"),
            reasoningMode = "thinking",
        )
        val existing = RemoteModelEntry(
            id = "custom-old",
            name = "我的 GPT",
            baseUrl = "https://old.example.com/v1",
            apiType = "openai",
            upstreamModelId = "gpt-4o",
            contextLength = 64000,
            outputLength = 4096,
            key = "sk-old",
            tags = listOf("主力"),
            thinkingLevels = listOf("low", "high"),
            provider = "旧供应商",
            providerId = "prov-1",
            imageInput = true,
            tools = false,
        )
        val result = ProviderModelImport.build(
            provider = provider,
            models = listOf(
                ProviderModel("gpt-4o", "GPT-4o"),
                ProviderModel("text-embedding-3-small"),
                ProviderModel("deepseek-chat"),
            ),
            existing = listOf(existing),
        )
        assertEquals(1, result.skipped)
        assertEquals(2, result.entries.size)
        val gpt = result.entries.first { it.upstreamModelId == "gpt-4o" }
        assertEquals("custom-old", gpt.id)
        assertEquals("我的 GPT", gpt.name)
        assertEquals(128_000, gpt.contextLength)
        assertEquals(16_384, gpt.outputLength)
        assertTrue(gpt.thinkingLevels.isEmpty())
        assertEquals("auto", gpt.reasoningMode)
        assertTrue(gpt.tags.isEmpty())
        assertEquals(0, gpt.dailyMinutes)
        assertFalse(gpt.tools)
        assertEquals(provider.baseUrl, gpt.baseUrl)
        assertEquals(provider.key, gpt.key)
        assertEquals("示例", gpt.provider)
        assertEquals("prov-1", gpt.providerId)

        val newModel = result.entries.first { it.upstreamModelId == "deepseek-chat" }
        assertEquals(ModelCategory.CHAT, newModel.category)
        assertEquals(128_000, newModel.contextLength)
        assertEquals(8_192, newModel.outputLength)
        assertTrue(newModel.thinkingLevels.isEmpty())
        assertEquals("auto", newModel.reasoningMode)
        assertEquals(
            ProviderModelIds.entryId(provider.id, "deepseek-chat"),
            newModel.id,
        )
        assertEquals(
            newModel.id,
            ProviderModelIds.entryId(provider.id, "deepseek-chat"),
        )
    }

    @Test
    fun providerImportInfersLimitsWhenProviderDefaultsEmpty() {
        val provider = CustomProvider(
            id = "prov-auto",
            name = "自动",
            baseUrl = "https://api.example.com/v1",
        )
        val result = ProviderModelImport.build(
            provider = provider,
            models = listOf(
                ProviderModel("gpt-4o"),
                ProviderModel("claude-sonnet-4-5"),
                ProviderModel("gemini-2.5-flash"),
                ProviderModel("deepseek-chat"),
            ),
            existing = emptyList(),
        )
        fun entry(id: String) = result.entries.first { it.upstreamModelId == id }
        assertEquals(128_000, entry("gpt-4o").contextLength)
        assertEquals(16_384, entry("gpt-4o").outputLength)
        assertEquals(200_000, entry("claude-sonnet-4-5").contextLength)
        assertEquals(1_000_000, entry("gemini-2.5-flash").contextLength)
        assertEquals(128_000, entry("deepseek-chat").contextLength)
        assertEquals(8_192, entry("deepseek-chat").outputLength)
    }

    @Test
    fun providerModelDefaultsPreferProtocolAndKnownFamilies() {
        assertEquals(200_000, ProviderModelDefaults.inferContext("anthropic", "unknown-model"))
        assertEquals(1_000_000, ProviderModelDefaults.inferContext("gemini", "unknown-model"))
        assertEquals(131_072, ProviderModelDefaults.inferContext("openai", "gemma-3-27b"))
        assertEquals(400_000, ProviderModelDefaults.inferContext("openai", "gpt-5"))
        assertEquals(1_047_576, ProviderModelDefaults.inferContext("openai", "gpt-4.1-mini"))
        assertEquals(131_072, ProviderModelDefaults.inferContext("openai", "qwen3-max"))
        assertEquals(256_000, ProviderModelDefaults.inferContext("openai", "kimi-k2"))
        assertEquals(128_000, ProviderModelDefaults.inferContext("openai", "unknown-model"))
        assertEquals(128_000, ProviderModelDefaults.inferOutput("openai", "gpt-5"))
        assertEquals(8_192, ProviderModelDefaults.inferOutput("anthropic", "unknown-model"))
    }

    @Test
    fun providerModelDefaultsInferThinkingLevels() {
        assertEquals(
            listOf("default", "low", "medium", "high"),
            ProviderModelDefaults.inferThinkingLevels("openai/o3-mini"),
        )
        assertEquals(
            listOf("low", "high"),
            ProviderModelDefaults.inferThinkingLevels("gemini-3-pro-preview"),
        )
        assertEquals(listOf("default"), ProviderModelDefaults.inferThinkingLevels("deepseek-reasoner"))
        assertTrue(ProviderModelDefaults.inferThinkingLevels("gpt-4o").isEmpty())
        assertTrue(ProviderModelDefaults.inferThinkingLevels("qwen3-instruct").isEmpty())
        assertTrue(ProviderModelDefaults.inferThinkingLevels("unknown-model").isEmpty())
        assertEquals(listOf("adaptive"), ProviderModelDefaults.inferThinkingLevels("claude-opus-4.8"))
        assertEquals(
            listOf("medium", "high", "xhigh"),
            ProviderModelDefaults.inferThinkingLevels("gpt-5.5-pro"),
        )
        assertEquals(
            listOf("low", "high", "max"),
            ProviderModelDefaults.inferThinkingLevels("deepseek-v4-pro"),
        )
        assertEquals(
            listOf("xhigh", "custom-level"),
            ThinkingLevels.sanitize(listOf(" xhigh ", "custom-level", "custom-level", "bad value")),
        )
    }

    @Test
    fun providerImportAppliesBuiltInThinkingDefaults() {
        val provider = CustomProvider(
            id = "prov-thinking",
            name = "思考",
            baseUrl = "https://api.example.com/v1",
        )
        val result = ProviderModelImport.build(
            provider = provider,
            models = listOf(
                ProviderModel("o3-mini"),
                ProviderModel("gpt-4o"),
                ProviderModel("deepseek-reasoner"),
                ProviderModel("unknown-model"),
            ),
            existing = emptyList(),
        )
        fun levels(id: String) = result.entries.first { it.upstreamModelId == id }.thinkingLevels
        assertEquals(listOf("default", "low", "medium", "high"), levels("o3-mini"))
        assertTrue(levels("gpt-4o").isEmpty())
        assertEquals(listOf("default"), levels("deepseek-reasoner"))
        assertTrue(levels("unknown-model").isEmpty())
    }
}
