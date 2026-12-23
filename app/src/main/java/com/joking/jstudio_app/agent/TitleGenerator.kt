package com.joking.jstudio_app.agent

import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.data.SessionRepository
import com.joking.jstudio_app.network.ChatClient
import com.joking.jstudio_app.network.ChatCompletionRequest
import com.joking.jstudio_app.network.ChatMessage
import com.joking.jstudio_app.network.ChatStreamListener
import com.joking.jstudio_app.network.textContent
import com.joking.jstudio_app.util.FileLogger

object TitleGenerator {

    private const val SYSTEM_PROMPT = """你是会话标题生成器。根据用户的一条提问，拟一个简短的会话标题。

【要求】
- 只输出会话标题本身，不要输出任何其它内容
- 禁止自我介绍；禁止提及任何模型、厂商或产品名称
- 禁止「我是…」「作为一个…」「本模型…」「该模型…」这类表述
- 用 6 到 20 个字概括提问的主题或意图，不要逐字照抄整句
- 不要包含标点符号、引号、书名号、序号，也不要「关于」「询问」之类的前缀
- 不要加任何解释，不要 Markdown 代码块"""

    private const val MAX_TOKENS = 2048

    private const val MAX_TITLE_CHARS = 20

    const val FALLBACK_TITLE = "新对话"

    private const val WRAPPERS = "\"'“”「」『』《》〈〉（）()[]【】 "

    private val SELF_INTRO_PREFIXES = listOf(
        "我是", "我们是", "作为", "作为一个", "作为一名", "作为ai", "作为人工智能",
        "本模型", "该模型", "本助手", "该助手", "本次回答",
    )

    private val TITLE_PREFIX = Regex("^(会话)?标题\\s*[:：]\\s*")

    private val MODEL_NAME_HINTS = listOf(
        "chatgpt", "openai", "deepseek", "claude", "anthropic", "gemini", "gpt", "llama",
        "mistral", "grok", "qwen", "moonshot", "kimi", "chatglm", "glm", "ernie", "hunyuan",
        "minimax", "doubao", "豆包", "通义千问", "通义", "千问", "文心一言", "文心",
        "智谱", "混元", "讯飞星火", "星火", "星梦", "jstudio",
    )

    private val GENERIC_TOKENS = setOf(
        "chat", "model", "api", "ai", "pro", "max", "mini", "turbo", "plus", "flash",
        "lite", "base", "preview", "beta", "instruct", "latest",
    )

    suspend fun generate(model: ModelConfig, question: String): String? {
        val q = question.trim().takeLast(500)
        if (q.isEmpty()) return null
        val result = ChatClient(model).stream(
            request = ChatCompletionRequest(
                model = model.requestModel,
                messages = listOf(
                    ChatMessage(role = "system", content = textContent(SYSTEM_PROMPT)),
                    ChatMessage(role = "user", content = textContent("【用户提问】\n$q\n\n请输出会话标题：")),
                ),
                temperature = 0.3f,
                max_tokens = MAX_TOKENS,
                tools = null,
            ),
            listener = object : ChatStreamListener {},
        )
        val raw = result.content
        val title = SessionRepository.normalizeTitle(cleanTitle(raw, model))
        if (title == null) {
            if (raw.isBlank()) return null
            FileLogger.log("title", "标题清洗后为空，回退「$FALLBACK_TITLE」")
            return FALLBACK_TITLE
        }
        FileLogger.log("title", "生成会话标题：$title（${title.length} 字）")
        return title
    }

    private fun cleanTitle(raw: String, model: ModelConfig): String {
        val text = raw
            .replace(Regex("```[a-zA-Z]*"), "")
            .replace("```", "")
        var title = text.lines()
            .map { line -> line.trim().replace(TITLE_PREFIX, "") }
            .flatMap { line -> line.split('。', '！', '？', '；', ';', '!', '?', '\n') }
            .map { it.trim().trim(*WRAPPERS.toCharArray()) }
            .firstOrNull { it.isNotEmpty() && !isSelfIntro(it) }
            .orEmpty()
        for (keyword in modelKeywords(model)) {
            title = title.replace(keyword, "", ignoreCase = true)
        }
        title = title.trim(*WRAPPERS.toCharArray())
            .trim(' ', '：', ':', '-', '—', '、', '，', ',')
        return title.replace(Regex("\\s+"), " ").take(MAX_TITLE_CHARS)
    }

    private fun isSelfIntro(sentence: String): Boolean {
        val lower = sentence.lowercase()
        return SELF_INTRO_PREFIXES.any { lower.startsWith(it) } ||
            lower.contains("语言模型") ||
            lower.contains("language model")
    }

    private fun modelKeywords(model: ModelConfig): List<String> {
        val tokens = "${model.name} ${model.requestModel}"
            .split(Regex("[^A-Za-z0-9\\u4e00-\\u9fff]+"))
            .map { it.trim() }
            .filter { it.length >= 2 && it.lowercase() !in GENERIC_TOKENS }
        return (MODEL_NAME_HINTS + tokens)
            .filter { it.length >= 2 }
            .distinctBy { it.lowercase() }
    }
}
