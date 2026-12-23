package com.joking.jstudio_app.builder.build

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReleaseSigningTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `loads valid release signing config`() {
        val project = temp.newFolder("project")
        val keys = File(project, "keys").apply { mkdirs() }
        File(keys, "release.jks").writeText("fake")
        File(project, "signing.properties").writeText(
            """
                storeFile=keys/release.jks
                storePassword=store-pass
                keyAlias=release
                keyPassword=key-pass
            """.trimIndent(),
        )

        val config = ReleaseSigning.load(project)

        assertEquals("store-pass", config!!.storePassword)
        assertEquals("release", config.keyAlias)
        assertEquals("key-pass", config.keyPassword)
        assertFalse(config.isDebug)
        assertTrue(config.file.isFile)
    }

    @Test
    fun `returns null when signing properties is absent`() {
        assertNull(ReleaseSigning.load(temp.newFolder("empty")))
    }

    @Test
    fun `rejects keystore outside project`() {
        val project = temp.newFolder("project2")
        val outside = temp.newFile("outside.jks").apply { writeText("fake") }
        val outsidePath = outside.absolutePath.replace('\\', '/')
        File(project, "signing.properties").writeText(
            """
                storeFile=$outsidePath
                storePassword=store-pass
                keyAlias=release
            """.trimIndent(),
        )
        try {
            ReleaseSigning.load(project)
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("工程目录内"))
        }
    }

    @Test
    fun `key password defaults to store password`() {
        val project = temp.newFolder("project3")
        File(project, "release.jks").writeText("fake")
        File(project, "signing.properties").writeText(
            """
                storeFile=release.jks
                storePassword=store-pass
                keyAlias=release
            """.trimIndent(),
        )

        val config = ReleaseSigning.load(project)

        assertEquals("store-pass", config!!.keyPassword)
    }
}
