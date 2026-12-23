package com.joking.jstudio_app.data

data class ProviderPreset(
    val id: String,
    val label: String,
    val baseUrl: String,
    val apiType: String = "openai",
    val local: Boolean = false,
)

object ProviderPresets {

    val all: List<ProviderPreset> = listOf(
        ProviderPreset("openai", "OpenAI", "https://api.openai.com/v1"),
        ProviderPreset("anthropic", "Anthropic", "https://api.anthropic.com/v1", "anthropic"),
        ProviderPreset(
            "gemini",
            "Google Gemini",
            "https://generativelanguage.googleapis.com/v1beta",
            "gemini",
        ),
        ProviderPreset("deepseek", "DeepSeek", "https://api.deepseek.com/v1"),
        ProviderPreset("kimi", "Kimi", "https://api.moonshot.cn/v1"),
        ProviderPreset("glm", "智谱 GLM", "https://open.bigmodel.cn/api/paas/v4"),
        ProviderPreset("qwen", "通义千问", "https://dashscope.aliyuncs.com/compatible-mode/v1"),
        ProviderPreset("siliconflow", "硅基流动", "https://api.siliconflow.cn/v1"),
        ProviderPreset("openrouter", "OpenRouter", "https://openrouter.ai/api/v1"),
        ProviderPreset("groq", "Groq", "https://api.groq.com/openai/v1"),
        ProviderPreset("xai", "xAI", "https://api.x.ai/v1"),
        ProviderPreset("mistral", "Mistral", "https://api.mistral.ai/v1"),
        ProviderPreset("volcengine", "火山方舟", "https://ark.cn-beijing.volces.com/api/v3"),
        ProviderPreset("qianfan", "百度千帆", "https://qianfan.baidubce.com/v2"),
        ProviderPreset("hunyuan", "腾讯混元", "https://api.hunyuan.cloud.tencent.com/v1"),
        ProviderPreset("lingyi", "零一万物", "https://api.lingyiwanwu.com/v1"),
        ProviderPreset("modelscope", "ModelScope", "https://api-inference.modelscope.cn/v1"),
        ProviderPreset("lmstudio", "LM Studio", "http://127.0.0.1:1234/v1", local = true),
        ProviderPreset("ollama", "Ollama", "http://127.0.0.1:11434/v1", local = true),
    )

    fun find(id: String): ProviderPreset? = all.firstOrNull { it.id == id }

    fun findByBaseUrl(baseUrl: String): ProviderPreset? {
        val normalized = when (val result = ModelEndpointPolicy.checkBaseUrl(baseUrl, ModelEndpointPolicy.Source.CUSTOM)) {
            is ModelEndpointPolicy.UrlResult.Valid -> result.normalized
            is ModelEndpointPolicy.UrlResult.Invalid -> return null
        }
        return all.firstOrNull { preset ->
            val presetUrl = (ModelEndpointPolicy.checkBaseUrl(preset.baseUrl, ModelEndpointPolicy.Source.CUSTOM)
                as? ModelEndpointPolicy.UrlResult.Valid)?.normalized
            presetUrl == normalized
        }
    }
}
