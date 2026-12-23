package com.joking.jstudio_app.builder

import com.joking.jstudio_app.builder.project.ProjectLayout

object GeneratedFileParser {

    private val SOURCE_EXTENSIONS = setOf(
        "java", "kt", "kts", "xml", "gradle", "properties", "txt", "json", "pro", "md",
    )

    private val MARKERS = listOf("file:", "path:", "path=")

    fun parse(modelOutput: String): Map<String, String> {
        if (modelOutput.isBlank()) return emptyMap()
        val lines = modelOutput.split("\n")
        val files = LinkedHashMap<String, String>()
        var i = 0
        while (i < lines.size) {
            val trimmed = lines[i].trim()
            if (!trimmed.startsWith("```")) {
                i++
                continue
            }
            val info = trimmed.dropWhile { it == '`' }.trim()
            var end = i + 1
            while (end < lines.size && !lines[end].trim().startsWith("```")) end++
            val path = extractPath(info)
            if (path != null && ProjectLayout.isValidRelativePath(path)) {
                files[path] = lines.subList(i + 1, end).joinToString("\n")
            }
            i = if (end < lines.size) end + 1 else end
        }
        return files
    }

    private fun extractPath(info: String): String? {
        if (info.isEmpty()) return null
        val tokens = info.split(Regex("\\s+")).filter { it.isNotEmpty() }
        for (idx in tokens.indices) {
            val token = tokens[idx]
            for (marker in MARKERS) {
                if (token.startsWith(marker, ignoreCase = true)) {
                    val inline = token.substring(marker.length).trim()
                    return if (inline.isNotEmpty()) inline else tokens.getOrNull(idx + 1)?.trim()
                }
            }
        }
        return tokens.lastOrNull { looksLikePath(it) }
    }

    private fun looksLikePath(token: String): Boolean {
        if (token.contains('/')) return true
        val ext = token.substringAfterLast('.', "").lowercase()
        return ext.isNotEmpty() && ext in SOURCE_EXTENSIONS
    }
}
