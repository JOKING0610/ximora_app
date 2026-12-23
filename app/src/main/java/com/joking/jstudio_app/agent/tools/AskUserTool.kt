package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.AskQuestion
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class AskUserTool : Tool {

    private val maxOptions = 8

    override val name: String = "ask_user"

    override val timeoutMs: Long get() = Long.MAX_VALUE

    override val description: String =
        "向用户提问并等待回答，用于需求不明确、需要在多个方案间做决定时（例如让用户挑一个方向）。" +
            "参数：questions（问题列表，可一次发起多个；每项为 {question, options, multi}，question 是要问的问题，" +
            "options 是选项列表，每项为完整文字、可自带序号如 \"a. 写周报\"，建议 2-4 个；" +
            "multi 表示该问题能否多选，默认 false（只能选一项），确实需要用户勾选多项时才设为 true）。" +
            "界面会为每个问题显示「其他」输入框供用户自行填写；用户可逐个作答并一次性确认。" +
            "调用后会等待用户作答，作答后你会拿到各问题的结果并继续回答；不要用它做寒暄或无关紧要的确认。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("questions") {
                put("type", "array")
                put(
                    "description",
                    "要向用户提问的问题列表（可一次发多个）。每项含 question（问题文本）与 options（选项数组，" +
                        "每项为完整选项文字；用户还可另在「其他」输入框填写）；需要多选时加 multi: true。",
                )
                putJsonObject("items") {
                    put("type", "object")
                    putJsonObject("properties") {
                        putJsonObject("question") {
                            put("type", "string")
                            put("description", "要问的问题，例如「你希望我做什么？」")
                        }
                        putJsonObject("options") {
                            put("type", "array")
                            put("description", "选项列表，每项为完整选项文字（可自带序号，如 \"a. 写一篇周报\"）；建议 2-4 个")
                            putJsonObject("items") { put("type", "string") }
                        }
                        putJsonObject("multi") {
                            put("type", "boolean")
                            put("description", "是否允许多选；默认 false（只能选一项）")
                        }
                    }
                    putJsonArray("required") { add(JsonPrimitive("question")) }
                }
            }
        }
        putJsonArray("required") {
            add(JsonPrimitive("questions"))
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val ask = ctx.askUser ?: return "当前环境无法向用户提问，请直接根据已有信息作答。"
        val questions = collectQuestions(args)
        if (questions.isEmpty()) return "请提供要问用户的问题（questions）。"
        return try {
            val answer = ask(questions)
            "用户的选择：$answer"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "提问失败：${e.message ?: "未知错误"}"
        }
    }

    internal fun collectQuestions(args: Map<String, Any?>): List<AskQuestion> {
        val raw = args["questions"]
        val items: List<Any?> = when (raw) {
            is List<*> -> raw
            is Map<*, *> -> listOf(raw)
            is String -> parseJsonArray(raw) ?: listOf(raw)
            else -> emptyList()
        }
        val parsed = items.mapNotNull { toQuestion(it) }
        if (parsed.isNotEmpty()) return parsed
        val single = (args["question"] as? String)?.trim().orEmpty()
        if (single.isEmpty()) return emptyList()
        val (question, inline) = splitQuestionOptions(single)
        val opts = normalizeOptions(args["options"]).ifEmpty { inline }
        return listOf(AskQuestion(question, opts.take(maxOptions), args["multi"].toBoolFlag()))
    }

    private fun toQuestion(raw: Any?): AskQuestion? = when (raw) {
        is Map<*, *> -> {
            val text = (raw["question"] as? String)?.trim()
                ?: (raw["text"] as? String)?.trim()
                ?: (raw["content"] as? String)?.trim()
                ?: ""
            if (text.isEmpty()) {
                null
            } else {
                val (question, inline) = splitQuestionOptions(text)
                val opts = normalizeOptions(raw["options"] ?: raw["choices"])
                    .ifEmpty { inline }
                AskQuestion(question, opts.take(maxOptions), raw["multi"].toBoolFlag())
            }
        }
        is String -> {
            val (question, opts) = splitQuestionOptions(raw.trim())
            if (question.isEmpty()) null else AskQuestion(question, opts.take(maxOptions))
        }
        else -> null
    }

    private fun normalizeOptions(raw: Any?): List<String> = when (raw) {
        is List<*> -> raw.mapNotNull { opt ->
            when (opt) {
                is String -> opt.trim()
                is Map<*, *> -> OPTION_TEXT_KEYS.firstNotNullOfOrNull { key ->
                    (opt[key] as? String)?.trim()?.takeIf { it.isNotEmpty() }
                }
                else -> opt?.toString()?.trim()
            }
        }.filter { it.isNotEmpty() }

        is String -> {
            val byLine = raw.split('\n', '；', ';').map { it.trim() }.filter { it.isNotEmpty() }
            if (byLine.size > 1) byLine else splitQuestionOptions(raw).second.ifEmpty { byLine }
        }

        else -> emptyList()
    }

    private fun splitQuestionOptions(raw: String): Pair<String, List<String>> {
        val text = raw.trim()
        if (text.isEmpty()) return "" to emptyList()
        val marks = OPTION_MARKERS
            .flatMap { re -> re.findAll(text).map { it.range.first to it.range.last } }
            .sortedBy { it.first }
        if (marks.size < 2) return text to emptyList()
        val question = text.substring(0, marks.first().first)
            .trim()
            .trimEnd(' ', '\t', '\n', ':', '：', ',', '，', ';', '；')
            .trim()
        if (question.isEmpty()) return text to emptyList()
        val options = marks.mapIndexed { i, m ->
            val to = if (i + 1 < marks.size) marks[i + 1].first else text.length
            text.substring(m.second + 1, to)
                .trim()
                .trimEnd(',', '，', ';', '；', '。', ' ')
                .trim()
        }.filter { it.isNotEmpty() }
        if (options.size < 2) return text to emptyList()
        return question to options
    }

    private fun parseJsonArray(raw: String): List<Any?>? = try {
        json.parseToJsonElement(raw.trim()).let { el ->
            (el as? kotlinx.serialization.json.JsonArray)?.map { it }
        }
    } catch (e: Exception) {
        null
    }

    private fun Any?.toBoolFlag(): Boolean = when (this) {
        is Boolean -> this
        is String -> equals("true", ignoreCase = true)
        is Int -> this != 0
        else -> false
    }

    private companion object {
        private val OPTION_TEXT_KEYS = listOf("text", "label", "option", "name", "value", "title", "content")

        private val OPTION_MARKERS = listOf(
            Regex("""(?<![A-Za-z0-9])([A-Za-z]|\d{1,2})[.、．)）](?!\d)\s*"""),
            Regex("""(?m)(?:^|\n)[ \t]*[-*•][ \t]+"""),
        )

        private val json = Json { ignoreUnknownKeys = true }
    }
}