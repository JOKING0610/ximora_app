package com.joking.jstudio_app.builder.build

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BuildWarningsTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `warns about java time when min sdk is below 26`() {
        val source = temp.newFile("Main.kt").apply {
            writeText("import java.time.Instant\nclass Main")
        }
        val manifest = manifestWithLauncher(temp.newFile("AndroidManifest.xml"))

        val warnings = BuildWarnings.collect(listOf(source), 24, manifest)

        assertTrue(warnings.any { it.contains("java.time") })
    }

    @Test
    fun `warns about List of when min sdk is below 30`() {
        val source = temp.newFile("Main.java").apply {
            writeText("class Main { Object o = List.of(); }")
        }
        val manifest = manifestWithLauncher(temp.newFile("AndroidManifest.xml"))

        val warnings = BuildWarnings.collect(listOf(source), 24, manifest)

        assertTrue(warnings.any { it.contains("List.of") })
    }

    @Test
    fun `warns when launcher activity is missing`() {
        val manifest = temp.newFile("NoLauncher.xml").apply {
            writeText(
                """
                    <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example">
                        <application><activity android:name=".Main" /></application>
                    </manifest>
                """.trimIndent(),
            )
        }

        val warnings = BuildWarnings.collect(emptyList(), 24, manifest)

        assertTrue(warnings.any { it.contains("MAIN/LAUNCHER") })
    }

    private fun manifestWithLauncher(file: File): File = file.apply {
        writeText(
            """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example">
                    <application>
                        <activity android:name=".Main" android:exported="true">
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN" />
                                <category android:name="android.intent.category.LAUNCHER" />
                            </intent-filter>
                        </activity>
                    </application>
                </manifest>
            """.trimIndent(),
        )
    }
}
