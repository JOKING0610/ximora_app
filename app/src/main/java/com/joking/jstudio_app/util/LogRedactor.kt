package com.joking.jstudio_app.util

object LogRedactor {

    private const val MASK = "***"

    private val SK_KEY = Regex("""(?<![A-Za-z0-9])sk[-_][A-Za-z0-9_-]{8,}""", RegexOption.IGNORE_CASE)

    private val BEARER = Regex("""(bearer)\s+[A-Za-z0-9._~+/=-]{8,}""", RegexOption.IGNORE_CASE)

    private val MANIFEST_TOKEN = Regex("""(?<![A-Za-z0-9])m1:[A-Za-z0-9+/=_-]+:[A-Za-z0-9+/=_-]+""")

    private val BUILTIN_TOKEN = Regex("""(?<![A-Za-z0-9])b1:[A-Za-z0-9+/=_-]+:[A-Za-z0-9+/=_-]+""")

    fun redact(text: String): String {
        if (text.isEmpty()) return text
        var out = text
        if (out.contains("Bearer", ignoreCase = true)) out = replaceBearer(out)
        if (out.contains("m1:", ignoreCase = true)) out = replaceAll(out, MANIFEST_TOKEN)
        if (out.contains("b1:", ignoreCase = true)) out = replaceAll(out, BUILTIN_TOKEN)
        if (out.contains("sk-", ignoreCase = true) || out.contains("sk_", ignoreCase = true)) {
            out = replaceAll(out, SK_KEY)
        }
        return out
    }

    private fun replaceBearer(text: String): String {
        var hit = false
        val out = BEARER.replace(text) { m ->
            hit = true
            m.groupValues[1] + " " + MASK
        }
        return if (hit) out else text
    }

    private fun replaceAll(text: String, regex: Regex): String {
        var hit = false
        val out = regex.replace(text) {
            hit = true
            MASK
        }
        return if (hit) out else text
    }
}
