package com.joking.jstudio_app.builder.project

import com.joking.jstudio_app.builder.domain.BuildLanguage
import com.joking.jstudio_app.builder.domain.BuildProject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectScaffoldTest {

    private fun project(language: BuildLanguage) = BuildProject(
        id = "proj-12345678",
        name = "Demo",
        packageName = "com.example.demo",
        language = language,
    )

    @Test
    fun scaffold_kotlin_producesCoreSkeleton() {
        val files = ProjectScaffold.scaffold(project(BuildLanguage.KOTLIN))

        assertTrue(files.containsKey("AndroidManifest.xml"))
        assertTrue(files.containsKey("res/layout/activity_main.xml"))
        assertTrue(files.containsKey("res/values/strings.xml"))
        assertTrue(files.containsKey("src/com/example/demo/MainActivity.kt"))

        val manifest = files.getValue("AndroidManifest.xml")
        assertTrue(manifest.contains("package=\"com.example.demo\""))
        assertTrue(manifest.contains("@string/app_name"))
        assertTrue(manifest.contains("android:exported=\"true\""))
    }

    @Test
    fun scaffold_java_producesCoreSkeleton() {
        val files = ProjectScaffold.scaffold(project(BuildLanguage.JAVA))

        assertTrue(files.containsKey("AndroidManifest.xml"))
        assertTrue(files.containsKey("res/layout/activity_main.xml"))
        assertTrue(files.containsKey("res/values/strings.xml"))
        assertTrue(files.containsKey("src/com/example/demo/MainActivity.java"))
    }

    @Test
    fun scaffold_stringsContainRequiredEntries() {
        val strings = ProjectScaffold.scaffold(project(BuildLanguage.KOTLIN))
            .getValue("res/values/strings.xml")
        assertTrue(strings.contains("name=\"app_name\""))
        assertTrue(strings.contains("name=\"hello\""))
    }

    @Test
    fun scaffold_containsNoGradleComposeOrThirdParty() {
        val files = ProjectScaffold.scaffold(project(BuildLanguage.KOTLIN))
        val joined = files.values.joinToString("\n").lowercase()
        assertFalse(joined.contains("gradle"))
        assertFalse(joined.contains("compose"))
        assertFalse(files.keys.any { it.endsWith(".gradle") || it.endsWith(".gradle.kts") })
        assertEquals(4, files.size)
    }
}
