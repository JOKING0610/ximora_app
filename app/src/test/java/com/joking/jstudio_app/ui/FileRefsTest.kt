package com.joking.jstudio_app.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FileRefsTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("filerefs-test").toFile()
    }

    @After
    fun tearDown() {
        runCatching { tempDir.deleteRecursively() }
    }

    private fun touch(relative: String): File {
        val f = File(tempDir, relative)
        f.parentFile?.mkdirs()
        f.writeText("x")
        return f
    }

    private fun resolver(): FileRefResolver = FileRefResolver(listOf(tempDir), tempDir.absolutePath)


    @Test
    fun scan_absolutePathStripsChinesePunctuation() {
        val text = "已保存到/storage/emulated/0/ximora/workspace/demo/report.md。请查看"
        val cands = scanFileCandidates(text)
        assertEquals(1, cands.size)
        assertEquals("/storage/emulated/0/ximora/workspace/demo/report.md", cands[0].raw)
        assertEquals(cands[0].raw, text.substring(cands[0].start, cands[0].end))
    }

    @Test
    fun scan_detectsRelativeAndBareFiles() {
        val text = "修改 src/main/MainActivity.kt 与 docs/guide.md，并检查 project.json"
        val raws = scanFileCandidates(text).map { it.raw }
        assertEquals(listOf("src/main/MainActivity.kt", "docs/guide.md", "project.json"), raws)
    }

    @Test
    fun scan_ignoresUrlsDomainsAndNumbers() {
        val text = "详见 https://example.com/a/b.html 和 www.example.com/x.md 以及 example.com/index.html，比例 3.14/2"
        assertTrue(scanFileCandidates(text).isEmpty())
    }


    @Test
    fun expand_mapsSdcardAndFileSchemeToDeviceRoot() {
        val root = "/storage/emulated/0"
        assertEquals("/storage/emulated/0/Download/a.pdf", expandDevicePath("/sdcard/Download/a.pdf", root))
        assertEquals("/storage/emulated/0/ximora/download/a.md", expandDevicePath("/mnt/sdcard/ximora/download/a.md", root))
        assertEquals("/storage/emulated/0/a.txt", expandDevicePath("/storage/self/primary/a.txt", root))
        assertEquals("/storage/emulated/0/b.md", expandDevicePath("file:///storage/emulated/0/b.md", root))
    }


    @Test
    fun resolve_absolutePathAndSdCardAlias() {
        val f = touch("ximora/workspace/demo/report.md")
        val r = resolver()
        assertEquals(f.absolutePath, r.resolve(f.absolutePath)?.absolutePath)
        val sdcard = r.resolve("/sdcard/ximora/workspace/demo/report.md")
        assertEquals(f.absolutePath, sdcard?.absolutePath)
        val selfPrimary = r.resolve("/storage/self/primary/ximora/workspace/demo/report.md")
        assertEquals(f.absolutePath, selfPrimary?.absolutePath)
    }

    @Test
    fun resolve_relativeAgainstSearchRootsAndRejectsTraversal() {
        val f = touch("docs/guide.md")
        val r = resolver()
        assertEquals(f.absolutePath, r.resolve("docs/guide.md")?.absolutePath)
        assertEquals(f.absolutePath, r.resolve("./docs/guide.md")?.absolutePath)
        assertNull(r.resolve("docs/missing.md"))
        touch("secret.md")
        assertNull(r.resolve("../secret.md"))
        assertNull(r.resolve("docs/../../secret.md"))
    }


    @Test
    fun resolveSpans_nullResolverReturnsSameList() {
        val spans = parseInline("查看 `report.md`")
        assertSame(spans, resolveFileSpans(spans, null))
    }

    @Test
    fun resolveSpans_upgradesTextCodeAndLocalMarkdownLink() {
        touch("report.md")
        touch("docs/guide.md")
        val spans = parseInline("已生成report.md，详见 `docs/guide.md` 与 [指南](docs/guide.md)")
        val resolved = resolveFileSpans(spans, resolver())
        assertEquals(6, resolved.size)
        assertEquals("已生成", (resolved[0] as InlineSpan.Text).text)
        val first = resolved[1] as InlineSpan.File
        assertEquals("report.md", first.display)
        assertTrue(first.path.endsWith("report.md"))
        val codeFile = resolved[3] as InlineSpan.File
        assertEquals("docs/guide.md", codeFile.display)
        assertTrue(codeFile.path.endsWith("guide.md"))
        val linkFile = resolved[5] as InlineSpan.File
        assertEquals("指南", linkFile.display)
        assertTrue(linkFile.path.endsWith("guide.md"))
    }

    @Test
    fun resolveSpans_keepsMissingFilesAndExternalLinks() {
        val spans = parseInline("缺失 missing.md 与外链 [x](https://example.com/a.md)")
        val resolved = resolveFileSpans(spans, resolver())
        assertEquals(2, resolved.size)
        assertTrue(resolved.none { it is InlineSpan.File })
        assertTrue((resolved[0] as InlineSpan.Text).text.contains("missing.md"))
        val link = resolved[1] as InlineSpan.Link
        assertEquals("https://example.com/a.md", link.url)
    }

    @Test
    fun linkRanges_fileSpanCoversWrappedDisplay() {
        val spans = listOf(
            InlineSpan.Text("A "),
            InlineSpan.File("/tmp/a.md", "a.md"),
            InlineSpan.Text(" end"),
        )
        val ranges = linkRanges(spans)
        assertEquals(1, ranges.size)
        val range = ranges[0]
        assertEquals(2, range.start)
        assertEquals(8, range.end)
        val target = range.target as TapTarget.File
        assertEquals("/tmp/a.md", target.path)
        assertFalse(range.target is TapTarget.Url)
    }
}
