package com.joking.jstudio_app.builder.build

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AarSupportTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `extracts aar and filters its bundled R classes`() {
        val project = temp.newFolder("project")
        val libs = File(project, "libs").apply { mkdirs() }
        val aar = File(libs, "demo.aar")
        writeAar(aar)
        val build = File(project, "build").apply { mkdirs() }

        val libraries = AarSupport.extract(project, build)

        assertEquals(1, libraries.size)
        val lib = libraries.single()
        assertEquals("com.lib", lib.packageName)
        assertTrue(lib.resDir?.isDirectory == true)
        assertTrue(lib.assetsDir?.isDirectory == true)
        assertTrue(lib.nativeLibs.any { it.entryName == "lib/arm64-v8a/libfoo.so" })
        assertEquals(1, lib.libJars.size)

        val classes = lib.classesJar
        assertNotNull(classes)
        val filtered = AarSupport.filterRClasses(
            File(lib.root, "classes.jar"),
            File(lib.root, "classes-direct-filtered.jar"),
            "com.lib",
        )
        ZipFile(filtered).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toList()
            assertFalse("direct filter still has R: $names", names.contains("com/lib/R.class"))
        }
        ZipFile(classes!!).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toList()
            assertTrue(names.contains("com/lib/Tool.class"))
            assertFalse("unexpected R entries: $names", names.contains("com/lib/R.class"))
            assertFalse("unexpected R entries: $names", names.contains("com/lib/R\$id.class"))
        }
    }

    private fun writeAar(target: File) {
        ZipOutputStream(FileOutputStream(target)).use { out ->
            fun put(name: String, bytes: ByteArray) {
                out.putNextEntry(ZipEntry(name))
                out.write(bytes)
                out.closeEntry()
            }
            put(
                "AndroidManifest.xml",
                """
                    <?xml version="1.0" encoding="utf-8"?>
                    <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                        package="com.lib" />
                """.trimIndent().toByteArray(),
            )
            put("classes.jar", classesJar())
            put("res/values/strings.xml", "<resources><string name=\"hello\">Hi</string></resources>".toByteArray())
            put("assets/data.txt", "asset".toByteArray())
            put("libs/extra.jar", classesJar())
            put("jni/arm64-v8a/libfoo.so", byteArrayOf(0x7f, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte()))
        }
    }

    private fun classesJar(): ByteArray {
        val buffer = ByteArrayOutputStream()
        ZipOutputStream(buffer).use { out ->
            listOf("com/lib/R.class", "com/lib/R\$id.class", "com/lib/Tool.class").forEach { name ->
                out.putNextEntry(ZipEntry(name))
                out.write(byteArrayOf(1))
                out.closeEntry()
            }
        }
        return buffer.toByteArray()
    }
}
