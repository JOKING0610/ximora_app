package com.joking.jstudio_app.builder.build

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ComposeSupportTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `merges compose jars without duplicate classes`() {
        val first = jar("compose-1.0.0.jar", listOf("A.class", "B.class"))
        val second = jar("compose.jar", listOf("A.class", "C.class"))

        val merged = ComposeSupport.mergeLibs(listOf(second, first), File(temp.root, "merged.jar"))

        ZipFile(merged!!).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toList()
            assertEquals(3, names.size)
            assertTrue(names.containsAll(listOf("A.class", "B.class", "C.class")))
        }
    }

    @Test
    fun `detects missing android compose runtime`() {
        val plain = jar("common-1.0.0.jar", listOf("androidx/compose/ui/Modifier.class"))

        val missing = ComposeSupport.missingAndroidRuntime(listOf(plain))

        assertTrue(missing.any { it.contains("AndroidComposeView") })
    }

    @Test
    fun `accepts compose jars with android runtime classes`() {
        val android = jar("ui-android-1.0.0.jar", ComposeSupport.REQUIRED_ANDROID_RUNTIME)

        assertTrue(ComposeSupport.missingAndroidRuntime(listOf(android)).isEmpty())
    }

    @Test
    fun `accepts android runtime classes inside aar classes jar`() {
        val classes = java.io.ByteArrayOutputStream()
        ZipOutputStream(classes).use { out ->
            ComposeSupport.REQUIRED_ANDROID_RUNTIME.forEach { entry ->
                out.putNextEntry(ZipEntry(entry))
                out.write(byteArrayOf(1))
                out.closeEntry()
            }
        }
        val aar = File(temp.root, "ui-android.aar")
        ZipOutputStream(FileOutputStream(aar)).use { out ->
            out.putNextEntry(ZipEntry("classes.jar"))
            out.write(classes.toByteArray())
            out.closeEntry()
        }

        assertTrue(ComposeSupport.missingAndroidRuntime(emptyList(), listOf(aar)).isEmpty())
    }

    @Test
    fun `returns all required classes when no jars`() {
        val missing = ComposeSupport.missingAndroidRuntime(emptyList())
        assertFalse(missing.isEmpty())
        assertEquals(ComposeSupport.REQUIRED_ANDROID_RUNTIME.size, missing.size)
    }

    private fun jar(name: String, entries: List<String>): File {
        val file = File(temp.root, name)
        ZipOutputStream(FileOutputStream(file)).use { out ->
            entries.forEach { entry ->
                out.putNextEntry(ZipEntry(entry))
                out.write(byteArrayOf(1))
                out.closeEntry()
            }
        }
        return file
    }
}
