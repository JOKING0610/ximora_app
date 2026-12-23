package com.joking.jstudio_app.builder.build

import com.joking.jstudio_app.builder.domain.BuildError

object BuildErrorParser {

    private val ECJ_HEADER = Regex("""^(\d+)\.\s+(ERROR|WARNING)\s+in\s+(.+?)\s+\(at line (\d+)\)\s*$""")

    private val GENERIC = Regex(
        """^(.+?):(\d+):(?:(\d+(?:-\d+)?):)?\s*(error|warning)\s*:\s*(.+)$""",
        RegexOption.IGNORE_CASE,
    )

    private val SEPARATOR = Regex("""^-{3,}$""")
    private val SUMMARY = Regex("""^\d+\s+problems?\b.*""", RegexOption.IGNORE_CASE)

    fun parse(output: String): List<BuildError> {
        if (output.isBlank()) return emptyList()
        val lines = output.lines()
        val errors = mutableListOf<BuildError>()
        var i = 0
        while (i < lines.size) {
            val trimmed = lines[i].trim()
            val header = ECJ_HEADER.matchEntire(trimmed)
            if (header != null) {
                i = readEcjBlock(lines, i, header, errors)
                continue
            }
            val generic = GENERIC.matchEntire(trimmed)
            if (generic != null) {
                errors += BuildError(
                    file = generic.groupValues[1],
                    line = generic.groupValues[2].toIntOrNull(),
                    column = generic.groupValues[3].substringBefore('-').toIntOrNull(),
                    kind = generic.groupValues[4].lowercase(),
                    message = generic.groupValues[5].trim(),
                    raw = trimmed,
                )
            }
            i++
        }
        return errors
    }

    private fun readEcjBlock(
        lines: List<String>,
        start: Int,
        header: MatchResult,
        errors: MutableList<BuildError>,
    ): Int {
        val kind = header.groupValues[2].lowercase()
        val file = header.groupValues[3]
        val line = header.groupValues[4].toIntOrNull()
        val raw = StringBuilder(lines[start])

        var j = start + 1
        if (j < lines.size && lines[j].isNotBlank() && !lines[j].contains('^')) {
            raw.append('\n').append(lines[j]); j++
        }
        var column: Int? = null
        if (j < lines.size && lines[j].contains('^')) {
            column = lines[j].indexOf('^').takeIf { it >= 0 }
            raw.append('\n').append(lines[j]); j++
        }
        val messageLines = mutableListOf<String>()
        while (j < lines.size) {
            val t = lines[j].trim()
            val boundary = t.isEmpty() ||
                SEPARATOR.matches(t) ||
                SUMMARY.matches(t) ||
                ECJ_HEADER.matchEntire(t) != null
            if (boundary) break
            messageLines += t
            raw.append('\n').append(lines[j])
            j++
        }
        errors += BuildError(
            file = file,
            line = line,
            column = column,
            kind = kind,
            message = messageLines.joinToString(" ").trim(),
            raw = raw.toString(),
        )
        return j
    }

    fun summarize(errors: List<BuildError>, max: Int = 20): String {
        if (errors.isEmpty()) return ""
        return errors.take(max).joinToString("\n") { error ->
            val location = buildString {
                append(error.file ?: "<unknown>")
                error.line?.let { append(':').append(it) }
            }
            "$location: ${error.message}"
        }
    }
}
