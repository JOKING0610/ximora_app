package com.joking.jstudio_app.data.skill

import kotlinx.serialization.Serializable

enum class SkillSourceKind { SKILLHUB, CLAWHUB, LOCAL }

val STORE_SOURCES: List<SkillSourceKind> = listOf(SkillSourceKind.SKILLHUB, SkillSourceKind.CLAWHUB)

enum class SkillCompatibility { PROMPT_ONLY, HAS_SCRIPTS, DESKTOP_ONLY, UNKNOWN }

data class SkillFrontmatter(
    val name: String,
    val displayName: String,
    val description: String,
    val version: String,
    val tags: List<String>,
    val license: String,
    val raw: Map<String, String>,
)

@Serializable
data class InstalledSkill(
    val id: String,
    val name: String,
    val displayName: String,
    val description: String,
    val version: String,
    val source: String = SkillSourceKind.LOCAL.name,
    val sourceSlug: String = "",
    val namespace: String = "",
    val enabled: Boolean = true,
    val installedAt: Long = 0L,
    val compatibility: String = SkillCompatibility.UNKNOWN.name,
    val tags: List<String> = emptyList(),
    val resourceFiles: List<String> = emptyList(),
) {
    val sourceKind: SkillSourceKind
        get() = runCatching { SkillSourceKind.valueOf(source) }.getOrDefault(SkillSourceKind.LOCAL)

    val compatibilityKind: SkillCompatibility
        get() = runCatching { SkillCompatibility.valueOf(compatibility) }.getOrDefault(SkillCompatibility.UNKNOWN)
}

data class SkillSummary(
    val source: SkillSourceKind,
    val slug: String,
    val namespace: String,
    val displayName: String,
    val description: String,
    val version: String,
    val downloads: Long,
    val stars: Long,
    val ownerName: String,
    val verified: Boolean,
    val iconUrl: String?,
    val tags: List<String>,
)

data class SkillDetail(
    val summary: SkillSummary,
    val changelog: String,
    val securityStatus: String,
    val securityText: String,
    val osRestrictions: List<String>,
    val files: List<String>,
)

fun skillResultKey(s: SkillSummary): String = s.source.name + "/" + s.namespace + "/" + s.slug

object SkillMd {

    fun parseFrontmatter(text: String): SkillFrontmatter? {
        val lines = text.lines()
        if (lines.isEmpty() || lines[0].trim() != "---") return null
        var end = -1
        for (i in 1 until lines.size) {
            if (lines[i].trim() == "---") {
                end = i
                break
            }
        }
        if (end < 0) return null
        val raw = LinkedHashMap<String, String>()
        val lists = LinkedHashMap<String, List<String>>()
        for (i in 1 until end) {
            val line = lines[i].trimEnd()
            if (line.isBlank() || line.trimStart().startsWith("#")) continue
            val idx = line.indexOf(':')
            if (idx <= 0) continue
            val key = line.substring(0, idx).trim()
            val value = line.substring(idx + 1).trim()
            if (key.isEmpty()) continue
            if (value.startsWith("[") && value.endsWith("]")) {
                val inner = value.substring(1, value.length - 1).trim()
                lists[key] = if (inner.isEmpty()) emptyList()
                else inner.split(",").map { stripQuotes(it.trim()) }.filter { it.isNotEmpty() }
            } else {
                raw[key] = stripQuotes(value)
            }
        }
        val name = raw["name"].orEmpty().ifBlank { raw["displayName"].orEmpty() }
        if (name.isBlank()) return null
        return SkillFrontmatter(
            name = name,
            displayName = raw["displayName"].orEmpty().ifBlank { name },
            description = raw["description"].orEmpty().ifBlank { raw["tagline"].orEmpty() },
            version = raw["version"].orEmpty(),
            tags = lists["tags"].orEmpty(),
            license = raw["license"].orEmpty(),
            raw = raw,
        )
    }

    fun body(text: String): String {
        val lines = text.lines()
        if (lines.isEmpty() || lines[0].trim() != "---") return text
        for (i in 1 until lines.size) {
            if (lines[i].trim() == "---") {
                return lines.drop(i + 1).joinToString("\n").trimStart('\n')
            }
        }
        return text
    }

    fun detectCompatibility(
        markdown: String,
        resourceFiles: List<String>,
        osRestrictions: List<String>,
    ): SkillCompatibility {
        val os = osRestrictions.map { it.lowercase() }
        val hasAndroid = os.any { it.contains("android") }
        if (os.isNotEmpty() && !hasAndroid &&
            os.any { it.contains("macos") || it.contains("darwin") || it.contains("linux") || it.contains("windows") }
        ) {
            return SkillCompatibility.DESKTOP_ONLY
        }
        val scriptExtensions = listOf(".py", ".sh", ".bash", ".zsh", ".js", ".ts", ".rb", ".pl")
        val hasScriptFile = resourceFiles.any { f ->
            val lower = f.lowercase()
            scriptExtensions.any { lower.endsWith(it) }
        }
        val body = body(markdown).lowercase()
        val scriptFence = Regex("```\\s*(bash|sh|shell|zsh|python|py|node|javascript|js|console)")
        val commandHints = listOf("python3 ", "python ", "npm ", "npx ", "bash ", "pip install", "./scripts/", "node ")
        val hasScriptContent = scriptFence.containsMatchIn(body) || commandHints.any { body.contains(it) }
        return when {
            hasScriptFile || hasScriptContent -> SkillCompatibility.HAS_SCRIPTS
            osRestrictions.isNotEmpty() && !hasAndroid -> SkillCompatibility.UNKNOWN
            else -> SkillCompatibility.PROMPT_ONLY
        }
    }

    private fun stripQuotes(value: String): String {
        if (value.length >= 2 && value.first() == value.last() && (value.first() == '\'' || value.first() == '"')) {
            return value.substring(1, value.length - 1)
        }
        return value
    }
}