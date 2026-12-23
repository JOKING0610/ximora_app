package com.joking.jstudio_app.data.skill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillResultKeyTest {

    private fun summary(slug: String, namespace: String = "zcwl") = SkillSummary(
        source = SkillSourceKind.SKILLHUB,
        slug = slug,
        namespace = namespace,
        displayName = slug,
        description = "",
        version = "1.0",
        downloads = 0L,
        stars = 0L,
        ownerName = namespace,
        verified = false,
        iconUrl = null,
        tags = emptyList(),
    )

    @Test
    fun `键包含来源命名空间与slug`() {
        assertEquals("SKILLHUB/zcwl/multi-search-engine", skillResultKey(summary("multi-search-engine")))
    }

    @Test
    fun `榜单重复slug去重后key唯一`() {
        val raw = listOf(
            summary("multi-search-engine"),
            summary("pdf"),
            summary("multi-search-engine"),
            summary("multi-search-engine"),
        )
        val deduped = raw.distinctBy { skillResultKey(it) }
        assertEquals(2, deduped.size)
        val keys = deduped.map { skillResultKey(it) }
        assertEquals("去重后 key 必须唯一", keys.size, keys.toSet().size)
    }

    @Test
    fun `同名slug不同命名空间键不同`() {
        val a = skillResultKey(summary("pdf", namespace="alice"))
        val b = skillResultKey(summary("pdf", namespace="bob"))
        assertTrue("不同命名空间的同名 slug 不能 key 冲突", a != b)
        val deduped = listOf(summary("pdf", "alice"), summary("pdf", "bob")).distinctBy { skillResultKey(it) }
        assertEquals(2, deduped.size)
    }
}