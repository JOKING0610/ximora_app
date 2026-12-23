package com.joking.jstudio_app.builder.project

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ProjectLayoutTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun relativePath_rejectsUnsafePaths() {
        assertFalse(ProjectLayout.isValidRelativePath(""))
        assertFalse(ProjectLayout.isValidRelativePath("../x"))
        assertFalse(ProjectLayout.isValidRelativePath("/abs/x"))
        assertFalse(ProjectLayout.isValidRelativePath("\\abs\\x"))
        assertFalse(ProjectLayout.isValidRelativePath("a/../../b"))
        assertFalse(ProjectLayout.isValidRelativePath("a:b/c"))
        assertFalse(ProjectLayout.isValidRelativePath("a/b?.txt"))
    }

    @Test
    fun relativePath_acceptsSafePaths() {
        assertTrue(ProjectLayout.isValidRelativePath("AndroidManifest.xml"))
        assertTrue(ProjectLayout.isValidRelativePath("src/com/example/demo/MainActivity.kt"))
        assertTrue(ProjectLayout.isValidRelativePath("res/values/strings.xml"))
    }

    @Test
    fun resolve_rejectsEscapingPath() {
        val projectDir = temp.newFolder("proj")
        assertNull(ProjectLayout.resolve(projectDir, "../evil.txt"))
        assertNull(ProjectLayout.resolve(projectDir, "/abs/evil.txt"))
        assertNull(ProjectLayout.resolve(projectDir, "a/../../evil.txt"))
    }

    @Test
    fun resolve_acceptsLegalPath() {
        val projectDir = temp.newFolder("proj")
        val resolved = ProjectLayout.resolve(projectDir, "src/a/b.txt")
        assertNotNull(resolved)
        assertTrue(resolved!!.path.startsWith(projectDir.path))
    }

    @Test
    fun writeFile_persistsUtf8Content() {
        val projectDir = temp.newFolder("proj")
        val written = ProjectLayout.writeFile(projectDir, "res/values/strings.xml", "你好")
        assertNotNull(written)
        assertEquals("你好", written!!.readText(Charsets.UTF_8))
        assertEquals(
            File(projectDir, "res/values/strings.xml").canonicalPath,
            written.canonicalPath,
        )
    }

    @Test
    fun writeFile_rejectsUnsafePathAndWritesNothing() {
        val projectDir = temp.newFolder("proj")
        assertNull(ProjectLayout.writeFile(projectDir, "../evil.txt", "x"))
        assertFalse(File(temp.root, "evil.txt").exists())
    }

    @Test
    fun listFiles_excludesBuildDirAndSortsByRelativePath() {
        val projectDir = temp.newFolder("proj")
        ProjectLayout.writeFile(projectDir, "res/values/strings.xml", "a")
        ProjectLayout.writeFile(projectDir, "AndroidManifest.xml", "b")
        ProjectLayout.writeFile(projectDir, "build/tmp.txt", "c")

        val files = ProjectLayout.listFiles(projectDir)
        val relatives = files.map { it.relativeTo(projectDir).path.replace(File.separatorChar, '/') }
        assertEquals(listOf("AndroidManifest.xml", "res/values/strings.xml"), relatives)
    }
}
