package com.joking.jstudio_app.data.skill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillMdTest {

    private val sample = """
        ---
        name: pdf
        version: 1.0.0
        displayName: PDF
        tagline: PDF 处理助手
        description: "处理日常 PDF：转换、合并、压缩。"
        tags: [PDF, 办公, '提效']
        license: proprietary
        ---

        # PDF
        正文内容。
    """.trimIndent()

    @Test
    fun `解析完整 frontmatter`() {
        val fm = SkillMd.parseFrontmatter(sample)!!
        assertEquals("pdf", fm.name)
        assertEquals("PDF", fm.displayName)
        assertEquals("1.0.0", fm.version)
        assertEquals("处理日常 PDF：转换、合并、压缩。", fm.description)
        assertEquals("proprietary", fm.license)
        assertEquals(listOf("PDF", "办公", "提效"), fm.tags)
    }

    @Test
    fun `description 缺失时回退 tagline`() {
        val text = "---\nname: x\ntagline: 一句话简介\n---\n正文"
        assertEquals("一句话简介", SkillMd.parseFrontmatter(text)!!.description)
    }

    @Test
    fun `name 缺失时回退 displayName`() {
        val text = "---\ndisplayName: 展示名\n---\n正文"
        assertEquals("展示名", SkillMd.parseFrontmatter(text)!!.name)
    }

    @Test
    fun `无 frontmatter 返回 null`() {
        assertNull(SkillMd.parseFrontmatter("# 标题\n没有头部"))
    }

    @Test
    fun `缺少结束标记返回 null`() {
        assertNull(SkillMd.parseFrontmatter("---\nname: x\n正文没有结束"))
    }

    @Test
    fun `name 与 displayName 均缺失返回 null`() {
        assertNull(SkillMd.parseFrontmatter("---\nversion: 1.0\n---\n正文"))
    }

    @Test
    fun `body 去掉 frontmatter`() {
        val body = SkillMd.body(sample)
        assertTrue(body.startsWith("# PDF"))
        assertTrue(!body.contains("---"))
    }

    @Test
    fun `body 无 frontmatter 时返回原文`() {
        assertEquals("# 标题", SkillMd.body("# 标题"))
    }

    @Test
    fun `纯提示词技能判为 PROMPT_ONLY`() {
        val md = "---\nname: x\n---\n# 做法\n用 file_read 读取文件，再总结。"
        assertEquals(SkillCompatibility.PROMPT_ONLY, SkillMd.detectCompatibility(md, emptyList(), emptyList()))
    }

    @Test
    fun `含 bash 代码块判为 HAS_SCRIPTS`() {
        val md = "---\nname: x\n---\n# 做法\n```bash\npython3 run.py\n```"
        assertEquals(SkillCompatibility.HAS_SCRIPTS, SkillMd.detectCompatibility(md, emptyList(), emptyList()))
    }

    @Test
    fun `含脚本文件判为 HAS_SCRIPTS`() {
        val md = "---\nname: x\n---\n# 做法\n参考脚本。"
        assertEquals(
            SkillCompatibility.HAS_SCRIPTS,
            SkillMd.detectCompatibility(md, listOf("scripts/run.py", "references/a.md"), emptyList()),
        )
    }

    @Test
    fun `仅限桌面系统判为 DESKTOP_ONLY`() {
        val md = "---\nname: x\n---\n# 做法\n纯文本。"
        assertEquals(SkillCompatibility.DESKTOP_ONLY, SkillMd.detectCompatibility(md, emptyList(), listOf("macos")))
    }

    @Test
    fun `声明 android 不判为桌面专属`() {
        val md = "---\nname: x\n---\n# 做法\n纯文本。"
        assertEquals(SkillCompatibility.PROMPT_ONLY, SkillMd.detectCompatibility(md, emptyList(), listOf("android")))
    }
}