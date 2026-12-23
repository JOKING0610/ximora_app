package com.joking.jstudio_app.builder.toolchain

import com.joking.jstudio_app.builder.build.ZipAligner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ToolchainTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun apkProbeSeed_centralDirectoryOffsetIsValid() {
        val name = "resources.arsc".toByteArray()
        val data = ByteArray(16)
        val crc = java.util.zip.CRC32().apply { update(data) }.value.toInt()
        val src = temp.newFile("probe.apk")
        src.outputStream().use { out ->
            fun le32(v: Int) {
                out.write(v and 0xff); out.write((v ushr 8) and 0xff)
                out.write((v ushr 16) and 0xff); out.write((v ushr 24) and 0xff)
            }
            fun le16(v: Int) {
                out.write(v and 0xff); out.write((v ushr 8) and 0xff)
            }
            le32(0x04034b50.toInt()); le16(20); le16(0); le16(0)
            le16(0); le16(0)
            le32(crc); le32(data.size); le32(data.size)
            le16(name.size); le16(0)
            out.write(name)
            out.write(data)
            le32(0x02014b50.toInt()); le16(20); le16(20); le16(0)
            le16(0); le16(0); le16(0)
            le32(crc); le32(data.size); le32(data.size)
            le16(name.size); le16(0); le16(0); le16(0); le16(0); le32(0); le32(0)
            out.write(name)
            le32(0x06054b50.toInt()); le16(0); le16(0)
            le16(1); le16(1)
            le32(46 + name.size); le32(30 + name.size + data.size); le16(0)
        }
        val aligned = temp.newFile("probe-aligned.apk")
        ZipAligner.align(src, aligned)
        assertNull(ZipAligner.misalignment(aligned, "resources.arsc"))
    }

    @Test
    fun sha256_emptyBytes_matchesKnownVector() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Sha256.hexOf(ByteArray(0)),
        )
    }

    @Test
    fun sha256_fileContent_matchesKnownVector() {
        val file = temp.newFile("abc.txt")
        file.writeText("abc", Charsets.UTF_8)
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Sha256.hexOf(file),
        )
    }

    @Test
    fun verify_missingComponents_reportsIncompleteAndMissingNames() {
        val root = temp.newFolder("toolchain")

        val status = ToolchainVerifier.verify(root, defaultManifest(), "arm64-v8a")

        assertEquals(ToolchainState.INCOMPLETE, status.state)
        assertEquals(ToolchainLayout.REQUIRED_NAMES, status.missing)
    }

    @Test
    fun verify_partialComponents_listsOnlyMissing() {
        val root = temp.newFolder("toolchain")
        writeFiles(root, ToolchainLayout.JAVA_BIN, ToolchainLayout.ECJ_JAR)

        val status = ToolchainVerifier.verify(root, defaultManifest(), "arm64-v8a")

        assertEquals(ToolchainState.INCOMPLETE, status.state)
        assertEquals(listOf("kotlinc", "d8", "apksigner", "android", "aapt2"), status.missing)
    }

    @Test
    fun verify_aapt2AbiMismatch_setsAbiMismatchAndMissing() {
        val root = temp.newFolder("toolchain")
        writeAllComponents(root, "arm64-v8a")

        val status = ToolchainVerifier.verify(root, defaultManifest(), "armeabi-v7a")

        assertEquals(ToolchainState.INCOMPLETE, status.state)
        assertEquals("armeabi-v7a", status.abiMismatch)
        assertEquals(listOf("aapt2"), status.missing)
    }

    @Test
    fun verify_allComponentsPresent_isReady() {
        val root = temp.newFolder("toolchain")
        writeAllComponents(root, "arm64-v8a")

        val status = ToolchainVerifier.verify(root, defaultManifest(), "arm64-v8a")

        assertEquals(ToolchainState.READY, status.state)
        assertTrue(status.missing.isEmpty())
        assertEquals(null, status.abiMismatch)
    }

    @Test
    fun zipExtractor_rejectsZipSlipEntry() {
        val dest = temp.newFolder("dest")
        val zip = temp.newFile("evil.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("../evil.txt"))
            out.write("pwned".toByteArray())
            out.closeEntry()
        }

        assertThrows(Exception::class.java) { ZipExtractor.extract(zip, dest) }

        assertFalse(File(temp.root, "evil.txt").exists())
        assertFalse(File(dest.parentFile, "evil.txt").exists())
    }

    @Test
    fun zipExtractor_extractsNestedFilesInsideRoot() {
        val dest = temp.newFolder("clean")
        val zip = temp.newFile("clean.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("libs/ecj.jar"))
            out.write("data".toByteArray())
            out.closeEntry()
        }

        ZipExtractor.extract(zip, dest)

        val extracted = File(dest, "libs/ecj.jar")
        assertTrue(extracted.isFile)
        assertEquals("data", extracted.readText())
    }

    @Test
    fun zipExtractor_backslashDirectoryEntries_extractAsTree() {
        val dest = temp.newFolder("backslash")
        val zip = temp.newFile("backslash.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("bin\\jvm\\"))
            out.closeEntry()
            out.putNextEntry(ZipEntry("bin\\jvm\\etc\\"))
            out.closeEntry()
            out.putNextEntry(ZipEntry("bin\\jvm\\etc\\java.sh"))
            out.write("sh".toByteArray())
            out.closeEntry()
            out.putNextEntry(ZipEntry("bin\\arm64-v8a\\aapt2"))
            out.write("elf".toByteArray())
            out.closeEntry()
            out.putNextEntry(ZipEntry("bin\\arm64-v8a\\"))
            out.closeEntry()
        }

        ZipExtractor.extract(zip, dest)

        assertEquals("sh", File(dest, "bin/jvm/etc/java.sh").readText())
        assertEquals("elf", File(dest, "bin/arm64-v8a/aapt2").readText())
        assertFalse(File(dest, "bin/jvm").isFile)
        assertFalse(File(dest, "bin/jvm/etc").isFile)
        assertFalse(File(dest, "bin/arm64-v8a").isFile)
    }

    @Test
    fun zipExtractor_streamingRead_survivesBrokenCentralDirectory() {
        val dest = temp.newFolder("trunc")
        val zip = temp.newFile("trunc.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("libs/ecj.jar"))
            out.write("data".toByteArray())
            out.closeEntry()
            out.putNextEntry(ZipEntry("bin/java"))
            out.write("sh".toByteArray())
            out.closeEntry()
        }
        val bytes = zip.readBytes()
        val cen = String(bytes, Charsets.ISO_8859_1).indexOf("PK\u0001\u0002")
        assertTrue("zip 里没找到中央目录签名", cen > 0)
        zip.writeBytes(bytes.copyOf(cen))

        ZipExtractor.extract(zip, dest)

        assertEquals("data", File(dest, "libs/ecj.jar").readText())
        assertEquals("sh", File(dest, "bin/java").readText())
    }

    private fun defaultManifest(): ToolchainManifest = ToolchainManifest(
        version = "1.0.0",
        downloadUrl = "",
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        components = listOf(
            ToolchainComponent("jre", ToolchainLayout.JAVA_BIN),
            ToolchainComponent("ecj", ToolchainLayout.ECJ_JAR),
            ToolchainComponent("kotlinc", ToolchainLayout.KOTLINC_JAR),
            ToolchainComponent("d8", ToolchainLayout.D8_JAR),
            ToolchainComponent("apksigner", ToolchainLayout.APKSIGNER_JAR),
            ToolchainComponent("android", ToolchainLayout.ANDROID_JAR),
            ToolchainComponent("aapt2", ToolchainLayout.aapt2RelativePath("arm64-v8a")),
        ),
    )

    private fun writeAllComponents(root: File, abi: String) {
        writeFiles(
            root,
            ToolchainLayout.JAVA_BIN,
            ToolchainLayout.ECJ_JAR,
            ToolchainLayout.KOTLINC_JAR,
            ToolchainLayout.D8_JAR,
            ToolchainLayout.APKSIGNER_JAR,
            ToolchainLayout.ANDROID_JAR,
            ToolchainLayout.aapt2RelativePath(abi),
        )
    }

    private fun writeFiles(root: File, vararg relativePaths: String) {
        for (path in relativePaths) {
            val file = File(root, path)
            file.parentFile?.mkdirs()
            file.writeText("x", Charsets.UTF_8)
        }
    }
}
