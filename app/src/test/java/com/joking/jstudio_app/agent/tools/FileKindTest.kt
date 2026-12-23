package com.joking.jstudio_app.agent.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FileKindTest {

    private val docXml = """<?xml version="1.0" encoding="UTF-8"?>
        |<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
        |<w:body><w:p><w:r><w:t>合同编号 A-2026-001</w:t></w:r></w:p>
        |<w:p><w:r><w:t>第二条 付款方式</w:t></w:r></w:p></w:body></w:document>""".trimMargin()

    private val footerXml = """<?xml version="1.0" encoding="UTF-8"?>
        |<w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
        |<w:p><w:r><w:t>第 1 页 / 共 12 页</w:t></w:r></w:p></w:ftr>""".trimMargin()

    private fun zipFile(name: String, entries: Map<String, String>): File {
        val file = File.createTempFile("fk-", name).apply { deleteOnExit() }
        ZipOutputStream(file.outputStream()).use { z ->
            entries.forEach { (entryName, content) ->
                z.putNextEntry(ZipEntry(entryName))
                z.write(content.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
        }
        return file
    }

    @Test
    fun docxDetectedByContentNotByExtension() {
        val f = zipFile(
            "sneaky-pdf",
            mapOf(
                "[Content_Types].xml" to "<?xml version=\"1.0\"?><Types/>",
                "word/document.xml" to docXml,
            ),
        )
        val fakePdfName = File(f.parentFile, "renamed-as-pdf.docx").also { it.deleteOnExit() }
        f.copyTo(fakePdfName, overwrite = true)
        assertEquals(FileKind.Docx, FileKindProbe.of(fakePdfName))
        assertEquals(FileKind.Docx, FileKindProbe.ofBytes(fakePdfName.readBytes()))
    }

    @Test
    fun docxExtractionIncludesHeaderFooterComments() {
        val f = zipFile(
            "docx-parts",
            mapOf(
                "word/document.xml" to docXml,
                "word/footer1.xml" to footerXml,
                "word/comments.xml" to """<?xml version="1.0"?><w:comments xmlns:w="w"><w:p><w:r><w:t>这里要复核金额</w:t></w:r></w:p></w:comments>""",
            ),
        )
        val text = DocTextCache.get(f, FileKind.Docx)
        assertNotNull("docx 正文应能提取", text)
        assertTrue("正文缺失：$text", text!!.contains("合同编号 A-2026-001"))
        assertTrue("页脚内容缺失：$text", text.contains("第 1 页 / 共 12 页"))
        assertTrue("批注内容缺失：$text", text.contains("这里要复核金额"))
    }

    @Test
    fun epubAndOdfDistinguishedByMimetypeEntry() {
        val epub = zipFile("epub", mapOf("mimetype" to "application/epub+zip", "OEBPS/a.xhtml" to "<html/>"))
        assertEquals(FileKind.Epub, FileKindProbe.of(epub))
        assertEquals(FileKind.Epub, FileKindProbe.ofBytes(epub.readBytes()))
        val odt = zipFile("odt", mapOf("mimetype" to "application/vnd.oasis.opendocument.text"))
        assertEquals(FileKind.Odf, FileKindProbe.of(odt))
        assertTrue(FileKind.Odf.needsConversion)
    }

    @Test
    fun pdfOleAndRtfDetectedByMagic() {
        val pdf = tempFile("%PDF-1.7\n1 0 obj<</Root 2 0 R>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF".toByteArray(), "pdf")
        assertEquals(FileKind.Pdf, FileKindProbe.of(pdf))
        val ole = ByteArray(600)
        byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte())
            .copyInto(ole)
        val oleFile = tempFile(ole, "ole")
        assertEquals(FileKind.LegacyOffice, FileKindProbe.of(oleFile))
        assertTrue(FileKind.LegacyOffice.conversionHint.contains("docx"))
        val rtf = tempFile("{\\rtf1\\ansi\\deff0 {\\fonttbl{\\f0 Times;}}\\pard Hello\\par \\u20013? ab\\par}".toByteArray(), "rtf")
        assertEquals(FileKind.Rtf, FileKindProbe.of(rtf))
        val text = extractRtf(rtf)
        assertNotNull(text)
        assertTrue("RTF 正文缺失：$text", text!!.contains("Hello"))
        assertTrue("RTF Unicode 转义未处理：$text", text.contains('中'))
        assertTrue("字体表漏进正文：$text", !text.contains("Times"))
    }

    @Test
    fun plainTextAndImageAndZip() {
        assertEquals(FileKind.Text, FileKindProbe.of(tempFile("hello\nworld\n".toByteArray(), "txt")))
        val png = ByteArray(32)
        byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()).copyInto(png)
        assertEquals(FileKind.Image, FileKindProbe.of(tempFile(png, "png")))
        val plainZip = zipFile("zip", mapOf("a.txt" to "x"))
        assertEquals(FileKind.Zip, FileKindProbe.of(plainZip))
    }

    @Test
    fun mismatchNoteOnlyWhenNameAndContentDisagree() {
        assertNull(kindMismatchNote("a.txt", "text/plain", FileKind.Text))
        assertNull(kindMismatchNote("a.docx", "", FileKind.Docx))
        val note = kindMismatchNote("a.docx", "application/pdf", FileKind.Pdf)
        assertNotNull(note)
        assertTrue(note!!.contains(".docx") && note.contains("PDF"))
    }

    @Test
    fun kindLabelsAreModelFacing() {
        assertEquals("Word 文档", FileKind.Docx.label)
        assertTrue(FileKind.Docx.isExtractableDoc)
        assertTrue(FileKind.Rtf.isExtractableDoc)
        assertTrue(!FileKind.Pdf.isExtractableDoc)
    }

    private fun tempFile(bytes: ByteArray, label: String): File =
        File.createTempFile("fk-$label-", ".bin").apply {
            deleteOnExit()
            writeBytes(bytes)
        }
}
