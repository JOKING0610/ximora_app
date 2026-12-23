package com.joking.jstudio_app.builder.build

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManifestMergerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val androidNs = "http://schemas.android.com/apk/res/android"
    private val toolsNs = "http://schemas.android.com/tools"

    @Test
    fun `merges permissions components placeholders and strips tools attrs`() {
        val app = temp.newFile("AndroidManifest.xml").apply { writeText(APP_MANIFEST) }
        val libDir = temp.newFolder("lib")
        val libManifest = File(libDir, "AndroidManifest.xml").apply { writeText(LIB_MANIFEST) }
        val lib = AarLibrary(
            name = "lib.aar",
            root = libDir,
            manifest = libManifest,
            packageName = "com.lib",
            classesJar = null,
            resDir = null,
            assetsDir = null,
            nativeLibs = emptyList(),
        )
        val lib2Dir = temp.newFolder("lib2")
        val lib2Manifest = File(lib2Dir, "AndroidManifest.xml").apply { writeText(LIB2_MANIFEST) }
        val lib2 = AarLibrary(
            name = "lib2.aar",
            root = lib2Dir,
            manifest = lib2Manifest,
            packageName = "com.lib2",
            classesJar = null,
            resDir = null,
            assetsDir = null,
            nativeLibs = emptyList(),
        )

        val out = File(temp.root, "merged/AndroidManifest.xml")
        ManifestMerger.merge(app, listOf(lib, lib2), out)
        val root = XmlDom.parse(out).documentElement
        val top = XmlDom.children(root)

        val permissions = top.filter { it.tagName == "uses-permission" }
            .map { it.getAttributeNS(androidNs, "name") }
        assertTrue(permissions.contains("android.permission.INTERNET"))
        assertEquals(1, permissions.count { it == "android.permission.CAMERA" })

        val application = top.first { it.tagName == "application" }
        val components = XmlDom.children(application)
        assertTrue(
            components.any {
                it.tagName == "activity" && it.getAttributeNS(androidNs, "name") == ".MainActivity"
            },
        )
        val libActivity = components.firstOrNull {
            it.getAttributeNS(androidNs, "name") == "com.lib.LibActivity"
        }
        assertNotNull(libActivity)
        assertNull(libActivity!!.getAttributeNS(toolsNs, "node").ifBlank { null })

        val provider = components.first { it.tagName == "provider" }
        assertEquals("com.example.app.fileprovider", provider.getAttributeNS(androidNs, "authorities"))

        val startup = components.filter {
            it.tagName == "provider" &&
                it.getAttributeNS(androidNs, "name") == "androidx.startup.InitializationProvider"
        }
        assertEquals(1, startup.size)
        val startupMeta = XmlDom.children(startup.single())
            .filter { it.tagName == "meta-data" }
            .map { it.getAttributeNS(androidNs, "name") }
        assertTrue(startupMeta.contains("lib1.init"))
        assertTrue(startupMeta.contains("lib2.init"))

        assertTrue(
            components.any {
                it.tagName == "meta-data" && it.getAttributeNS(androidNs, "name") == "lib.meta"
            },
        )
        assertTrue(
            components.any {
                it.tagName == "meta-data" && it.getAttributeNS(androidNs, "name") == "plainMeta"
            },
        )

        val queries = top.first { it.tagName == "queries" }
        assertTrue(
            XmlDom.children(queries).any {
                it.tagName == "package" && it.getAttributeNS(androidNs, "name") == "com.other"
            },
        )
    }

    private companion object {
        val APP_MANIFEST = """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                package="com.example.app">
                <uses-sdk android:minSdkVersion="24" android:targetSdkVersion="34" />
                <uses-permission android:name="android.permission.CAMERA" />
                <application android:label="App">
                    <activity android:name=".MainActivity" android:exported="true" />
                </application>
            </manifest>
        """.trimIndent()

        val LIB_MANIFEST = """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                xmlns:tools="http://schemas.android.com/tools"
                package="com.lib">
                <uses-permission android:name="android.permission.INTERNET" />
                <uses-permission android:name="android.permission.CAMERA" />
                <queries>
                    <package android:name="com.other" />
                </queries>
                <application>
                    <activity
                        android:name=".LibActivity"
                        android:exported="false"
                        tools:node="merge" />
                    <provider
                        android:name="com.lib.FileProvider"
                        android:authorities="${'$'}{applicationId}.fileprovider"
                        android:exported="false" />
                    <meta-data android:name="lib.meta" android:value="1" />
                    <meta-data android:name="plainMeta" android:value="2" />
                    <provider
                        android:name="androidx.startup.InitializationProvider"
                        android:authorities="${'$'}{applicationId}.lib-startup"
                        android:exported="false">
                        <meta-data android:name="lib1.init" android:value="androidx.startup" />
                    </provider>
                </application>
            </manifest>
        """.trimIndent()

        val LIB2_MANIFEST = """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                package="com.lib2">
                <application>
                    <provider
                        android:name="androidx.startup.InitializationProvider"
                        android:authorities="${'$'}{applicationId}.lib2-startup"
                        android:exported="false">
                        <meta-data android:name="lib2.init" android:value="androidx.startup" />
                    </provider>
                </application>
            </manifest>
        """.trimIndent()
    }
}
