package com.joking.jstudio_app.builder.build

import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkPackagerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun writeUnsignedApk(file: File) {
        val arsc = ByteArray(16) { it.toByte() }
        val res = "<LinearLayout/>".toByteArray()
        val asset = "from-aapt".toByteArray()
        ZipOutputStream(FileOutputStream(file)).use { out ->
            out.putNextEntry(
                ZipEntry("resources.arsc").apply {
                    method = ZipEntry.STORED
                    size = arsc.size.toLong()
                    compressedSize = arsc.size.toLong()
                    crc = CRC32().apply { update(arsc) }.value
                    extra = byteArrayOf(0xFE.toByte(), 0xCA.toByte(), 0x00, 0x00)
                },
            )
            out.write(arsc)
            out.closeEntry()
            out.putNextEntry(ZipEntry("res/layout/activity_main.xml"))
            out.write(res)
            out.closeEntry()
            out.putNextEntry(ZipEntry("assets/from-aapt.txt"))
            out.write(asset)
            out.closeEntry()
        }
    }

    private fun dexFile(name: String, marker: String): File =
        temp.newFile(name).apply { writeText(marker) }

    @Test
    fun `packages all dex files assets and native libs`() {
        val unsigned = temp.newFile("unsigned.apk")
        writeUnsignedApk(unsigned)
        val classes = dexFile("classes.dex", "main-dex")
        val classes2 = dexFile("classes2.dex", "secondary-dex")
        val assets = temp.newFolder("assets").apply {
            File(this, "sub").mkdirs()
            File(this, "sub/native.txt").writeText("asset")
            File(this, "already.txt").writeText("local-asset")
        }
        val aarAssets = temp.newFolder("aar-assets").apply {
            File(this, "already.txt").writeText("aar-asset")
            File(this, "lib.txt").writeText("from-aar")
        }
        val so = temp.newFile("libfoo.so").apply { writeText("elf") }
        val output = File(temp.root, "unaligned.apk")

        ApkPackager.packageApk(
            unsignedApk = unsigned,
            dexFiles = listOf(classes, classes2),
            assetRoots = listOf(assets, aarAssets),
            nativeLibs = listOf(ApkPackager.NativeLib("lib/arm64-v8a/libfoo.so", so)),
            output = output,
        )

        ZipFile(output).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toList()
            assertTrue(names.contains("classes.dex"))
            assertTrue(names.contains("classes2.dex"))
            assertTrue(names.contains("assets/sub/native.txt"))
            assertTrue(names.contains("assets/already.txt"))
            assertTrue(names.contains("assets/lib.txt"))
            assertTrue(names.contains("lib/arm64-v8a/libfoo.so"))
            assertEquals(1, names.count { it == "assets/already.txt" })
            assertEquals(
                "local-asset",
                zip.getInputStream(zip.getEntry("assets/already.txt")).bufferedReader().readText(),
            )

            val arsc = zip.getEntry("resources.arsc")
            assertNotNull(arsc)
            assertEquals(ZipEntry.STORED, arsc!!.method)
            assertEquals(4, arsc.extra?.size)
            assertEquals("main-dex", zip.getInputStream(zip.getEntry("classes.dex")).bufferedReader().readText())
            assertEquals(
                "secondary-dex",
                zip.getInputStream(zip.getEntry("classes2.dex")).bufferedReader().readText(),
            )
        }
    }

    @Test
    fun `requires main dex`() {
        val unsigned = temp.newFile("unsigned.apk")
        writeUnsignedApk(unsigned)
        val classes2 = dexFile("classes2.dex", "secondary-dex")
        val output = File(temp.root, "out.apk")
        try {
            ApkPackager.packageApk(unsigned, listOf(classes2), emptyList(), emptyList(), output)
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains(ApkPackager.CLASSES_DEX))
        }
    }
}
