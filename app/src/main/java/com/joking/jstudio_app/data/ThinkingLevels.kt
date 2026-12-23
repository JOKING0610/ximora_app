package com.joking.jstudio_app.data

object ThinkingLevels {

    val KNOWN = listOf(
        "default",
        "none",
        "low",
        "medium",
        "high",
        "xhigh",
        "adaptive",
        "extended",
        "max",
    )

    private val KNOWN_SET = KNOWN.toSet()
    private val TOKEN = Regex("[a-z0-9][a-z0-9._-]{0,31}")
    private const val MAX_LEVELS = 16

    fun normalize(raw: String): String? {
        val value = raw.trim().lowercase()
        return value.takeIf { TOKEN.matches(it) }
    }

    fun sanitize(values: Iterable<String>): List<String> {
        val out = LinkedHashSet<String>()
        for (value in values) {
            normalize(value)?.let { out.add(it) }
            if (out.size >= MAX_LEVELS) break
        }
        return out.toList()
    }

    fun ordered(values: Iterable<String>): List<String> {
        val set = sanitize(values).toSet()
        return KNOWN.filter { it in set } + set.filter { it !in KNOWN_SET }
    }

    private val STRENGTH_RANK = mapOf(
        "none" to 0,
        "default" to 1,
        "low" to 2,
        "medium" to 3,
        "high" to 4,
        "xhigh" to 5,
        "extended" to 6,
        "adaptive" to 6,
        "max" to 7,
    )

    private const val CUSTOM_RANK = 8

    fun highest(values: Iterable<String>): String? {
        val list = sanitize(values)
        if (list.isEmpty()) return null
        return list.maxWithOrNull(
            compareBy({ STRENGTH_RANK[it] ?: CUSTOM_RANK }, { list.indexOf(it) }),
        )
    }
}
