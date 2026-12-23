package com.joking.jstudio_app.data.skill

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SkillRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun repo() = SkillRepository(tmp.newFolder("skills"))

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    private val skillMd = """
        ---
        name: demo
        displayName: 演示技能
        description: 一个演示用的纯提示词技能。
        version: 2.1.0
        ---
        # 演示
        用 file_read 读取后总结。
    """.trimIndent()

    @Test
    fun `安装解析元数据并解压资源`() = runBlocking {
        val r = repo()
        val bytes = zip("SKILL.md" to skillMd, "references/cheatsheet.md" to "速查表")
        val skill = r.installZip(bytes, SkillSourceKind.SKILLHUB, "demo", "ns", "2.1.0")
        assertEquals("demo", skill.name)
        assertEquals("演示技能", skill.displayName)
        assertEquals("2.1.0", skill.version)
        assertEquals(SkillSourceKind.SKILLHUB, skill.sourceKind)
        assertEquals(SkillCompatibility.PROMPT_ONLY, skill.compatibilityKind)
        assertTrue(skill.resourceFiles.contains("references/cheatsheet.md"))
        assertTrue(r.readContent(skill.id)!!.contains("# 演示"))
        assertEquals("速查表", r.readContent(skill.id, "references/cheatsheet.md"))
    }

    @Test
    fun `目录块仅列启用技能`() = runBlocking {
        val r = repo()
        val a = r.installZip(zip("SKILL.md" to skillMd), SkillSourceKind.SKILLHUB, "a", "ns")
        val b = r.installZip(
            zip("SKILL.md" to skillMd.replace("name: demo", "name: other")),
            SkillSourceKind.SKILLHUB, "b", "ns",
        )
        r.setEnabled(b.id, false)
        val block = r.buildCatalogBlock()!!
        assertTrue(block.contains(a.id))
        assertFalse(block.contains(b.id))
        assertTrue(block.contains("不授予新权限"))
    }

    @Test
    fun `无启用技能时目录块为 null`() = runBlocking {
        assertNull(repo().buildCatalogBlock())
    }

    @Test
    fun `删除技能`() = runBlocking {
        val r = repo()
        val s = r.installZip(zip("SKILL.md" to skillMd), SkillSourceKind.LOCAL, "x")
        assertTrue(r.delete(s.id))
        assertNull(r.get(s.id))
        assertNull(r.buildCatalogBlock())
    }

    @Test
    fun `同来源同 slug 重复安装即更新`() = runBlocking {
        val r = repo()
        val first = r.installZip(zip("SKILL.md" to skillMd), SkillSourceKind.CLAWHUB, "demo", "owner")
        val updated = r.installZip(
            zip("SKILL.md" to skillMd.replace("version: 2.1.0", "version: 3.0.0")),
            SkillSourceKind.CLAWHUB, "demo", "owner",
        )
        assertEquals(first.id, updated.id)
        assertEquals("3.0.0", updated.version)
        assertEquals(1, r.loadAll().size)
    }

    @Test
    fun `单层包裹目录可识别`() = runBlocking {
        val r = repo()
        val bytes = zip("demo/SKILL.md" to skillMd, "demo/ref.md" to "参考")
        val s = r.installZip(bytes, SkillSourceKind.LOCAL, "demo")
        assertTrue(r.readContent(s.id)!!.contains("# 演示"))
    }

    @Test
    fun `缺少 SKILL_md 拒绝安装`() = runBlocking {
        val r = repo()
        val result = runCatching { r.installZip(zip("readme.txt" to "没有技能文件"), SkillSourceKind.LOCAL, "x") }
        assertTrue(result.isFailure)
    }

    @Test
    fun `zip 路径穿越被拒绝`() = runBlocking {
        val r = repo()
        val bytes = zip("SKILL.md" to skillMd, "../evil.txt" to "恶意")
        val result = runCatching { r.installZip(bytes, SkillSourceKind.LOCAL, "x") }
        assertTrue(result.isFailure)
    }

    @Test
    fun `资源路径穿越读取被拒绝`() = runBlocking {
        val r = repo()
        val s = r.installZip(zip("SKILL.md" to skillMd), SkillSourceKind.LOCAL, "x")
        assertNull(r.readContent(s.id, "../../secret"))
    }

    @Test
    fun `storeId 净化非法字符且稳定`() {
        val id = SkillRepository.storeId(SkillSourceKind.SKILLHUB, "ns/team", "my skill!")
        assertEquals("skillhub_ns_team_my_skill_", id)
        assertEquals(id, SkillRepository.storeId(SkillSourceKind.SKILLHUB, "ns/team", "my skill!"))
    }
}