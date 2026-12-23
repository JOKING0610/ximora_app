package com.joking.jstudio_app.agent.tools

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.nio.charset.Charset


private val CODE_EXTENSIONS = setOf(
    "kt", "kts", "java", "js", "mjs", "cjs", "ts", "jsx", "tsx", "py", "go", "rs",
    "rb", "php", "c", "h", "cpp", "hpp", "cc", "cs", "swift", "dart", "scala", "groovy",
    "lua", "r", "pl", "sh", "bash", "vue", "sql",
)

internal fun fileExtension(fileName: String): String = fileName.substringAfterLast('.', "").lowercase()

internal fun isCodeFile(fileName: String): Boolean = fileExtension(fileName) in CODE_EXTENSIONS

internal object ToolResultCache {
    private const val MAX = 48
    private val map = object : LinkedHashMap<String, String>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>): Boolean = size > MAX
    }

    fun key(file: File, params: String): String =
        file.absolutePath + '@' + file.lastModified() + '#' + params

    @Synchronized
    fun get(k: String): String? = map[k]

    @Synchronized
    fun put(k: String, v: String) {
        map[k] = v
    }
}

private const val STRUCTURE_BUDGET = 1600

private val DECL_REGEX = Regex(
    """^\s*(?:@\w+[ \t]*)*(?:public |private |internal |protected |open |abstract |sealed |data |static |final |suspend |inline |export )*""" +
        """\b(?:class|interface|object|enum|struct|trait)\s+([A-Za-z_]\w*)""",
)
private val FUNC_REGEX = Regex("""\b(?:fun|func|def|function|fn)\s+([A-Za-z_]\w*)\s*\(""")
private val IMPORT_REGEX = Regex("""^\s*import\s+(?:\(|[\w.*/{"',\s}]+)""")
private val TODO_REGEX = Regex("""(?://|#|/\*)\s*(?:TODO|FIXME|HACK)[:：]?\s*(.+)""")

internal object CodeStructureExtractor {
    private const val SCAN_BUDGET = 2_000_000L

    suspend fun summarize(lines: Flow<LineAt>): String? = runCatching {
        val kinds = ArrayList<String>()
        val funcs = ArrayList<String>()
        val todos = ArrayList<String>()
        var imports = 0
        var scanned = 0L
        lines.takeWhile { scanned < SCAN_BUDGET }.collect { line ->
            val text = line.text
            val lineNo = line.lineNo
            scanned += text.length + 1
            if (text.isBlank()) return@collect
            DECL_REGEX.find(text)?.let { if (kinds.size < 40) kinds.add("${it.groupValues[1]}@$lineNo") }
            FUNC_REGEX.find(text)?.let { if (funcs.size < 40) funcs.add("${it.groupValues[1]}@$lineNo") }
            if (IMPORT_REGEX.matches(text)) imports++
            TODO_REGEX.find(text)?.let { if (todos.size < 8) todos.add("L$lineNo ${it.groupValues[1].take(60)}") }
        }
        if (kinds.isEmpty() && funcs.isEmpty() && todos.isEmpty()) return null
        buildString {
            if (kinds.isNotEmpty()) appendLine("类型(${kinds.size}): ${kinds.joinToString(", ")}")
            if (funcs.isNotEmpty()) appendLine("函数(${funcs.size}): ${funcs.joinToString(", ")}")
            if (imports > 0) appendLine("导入: $imports 条")
            if (todos.isNotEmpty()) appendLine("TODO/FIXME: ${todos.joinToString("; ")}")
            if (scanned >= SCAN_BUDGET) append("（结构只扫描了前 2MB）")
        }.trim().take(STRUCTURE_BUDGET).ifBlank { null }
    }.getOrNull()
}

internal object JsonSchemaExtractor {
    private val json = Json { ignoreUnknownKeys = true }

    fun summarize(file: File, charset: Charset): String? {
        if (file.length() > 5_000_000L) {
            return "（文件超过 5MB，未做整体解析；可用 search_file 定位键名或分批读取）"
        }
        return runCatching {
            val root = json.parseToJsonElement(file.readText(charset))
            buildString {
                walk(root, 0)
            }.trim().take(STRUCTURE_BUDGET).ifBlank { null }
        }.getOrNull() ?: "（JSON 解析失败：可能不是合法 JSON，可分批读取原文）"
    }

    private fun StringBuilder.walk(el: JsonElement, depth: Int) {
        val indent = "  ".repeat(depth)
        when (el) {
            is JsonObject -> {
                if (depth >= 3) {
                    appendLine("$indent{${el.size} 键}")
                    return
                }
                el.forEach { (k, v) ->
                    when (v) {
                        is JsonObject -> { appendLine("$indent$k: {"); walk(v, depth + 1); appendLine("$indent}") }
                        is JsonArray -> {
                            appendLine("$indent$k: [${v.size} 项]")
                            if (v.isNotEmpty()) walk(v[0], depth + 1)
                        }
                        else -> appendLine("$indent$k: ${primitiveHint(v)}")
                    }
                }
            }
            is JsonArray -> {
                appendLine("$indent[${el.size} 项]")
                if (el.isNotEmpty() && depth < 3) walk(el[0], depth + 1)
            }
            else -> appendLine("$indent${primitiveHint(el)}")
        }
    }

    private fun primitiveHint(el: JsonElement): String = when {
        el is JsonNull -> "null"
        el is JsonPrimitive && el.isString -> "\"${el.content.take(40)}\""
        el is JsonPrimitive -> el.content.take(40)
        else -> "?"
    }
}

internal object LogStructureExtractor {
    private val LEVEL_REGEX = Regex("""\b(ERROR|FATAL|WARN(?:ING)?|Exception|CRITICAL|panic)\b""", RegexOption.IGNORE_CASE)

    suspend fun summarize(lines: Flow<LineAt>): String? = runCatching {
        var errors = 0
        var warns = 0
        var lineCount = 0L
        val samples = ArrayList<String>()
        lines.collect { line ->
            lineCount = line.lineNo
            val text = line.text
            val level = LEVEL_REGEX.find(text)?.value?.uppercase() ?: return@collect
            if (level.startsWith("ERROR") || level.startsWith("FATAL") ||
                level.startsWith("CRITICAL") || level == "PANIC" || level.startsWith("EXCEPTION")
            ) {
                errors++
                if (samples.size < 30) samples.add("L$lineCount ${text.trim().take(140)}")
            } else {
                warns++
            }
        }
        if (errors == 0 && warns == 0) return null
        buildString {
            appendLine("级别扫描: ERROR/FATAL/Exception $errors 处，WARN $warns 处（共 $lineCount 行）")
            if (samples.isNotEmpty()) append(samples.joinToString("\n"))
        }.trim().take(STRUCTURE_BUDGET)
    }.getOrNull()
}

internal object CsvStructureExtractor {

    suspend fun summarize(lines: Flow<LineAt>, delimiter: Char): String? = runCatching {
        var rows = 0L
        var header = ""
        val samples = ArrayList<String>()
        lines.collect { line ->
            val text = line.text
            if (rows == 0L) header = text
            if (rows in 1..3) samples.add("第${rows}行 ${text.take(140)}")
            rows++
        }
        if (rows == 0L) return null
        buildString {
            appendLine("表头(${header.split(delimiter).size} 列): ${header.take(200)}")
            appendLine("数据行: ${rows - 1}")
            if (samples.isNotEmpty()) append(samples.joinToString("\n"))
        }.trim().take(STRUCTURE_BUDGET)
    }.getOrNull()

    suspend fun queryColumn(
        lines: Flow<LineAt>,
        delimiter: Char,
        column: String,
        value: String,
        maxRows: Int = 20,
    ): String? = runCatching {
        var headerCells: List<String>? = null
        var colIndex = -1
        val hits = ArrayList<String>()
        var total = 0
        lines.collect { line ->
            val cells = line.text.split(delimiter)
            if (headerCells == null) {
                headerCells = cells
                colIndex = cells.indexOfFirst { it.trim().equals(column, ignoreCase = true) }
                if (colIndex < 0) colIndex = column.toIntOrNull() ?: -1
                return@collect
            }
            if (colIndex !in cells.indices) return@collect
            if (cells[colIndex].contains(value, ignoreCase = true)) {
                total++
                if (hits.size < maxRows) hits.add("L${line.lineNo} ${line.text.take(160)}")
            }
        }
        if (headerCells == null || colIndex < 0) return null
        buildString {
            appendLine("列查询 ${headerCells!!.getOrElse(colIndex) { colIndex.toString() }} 含「$value」: 共 $total 行")
            append(hits.joinToString("\n"))
        }.trim().take(STRUCTURE_BUDGET + 2000)
    }.getOrNull()
}
