package com.joking.jstudio_app.builder.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildErrorParserTest {

    @Test
    fun parse_ecjOutput_extractsFileLineKindAndMessage() {
        val output = listOf(
            "----------",
            "1. ERROR in /tmp/src/com/example/MainActivity.java (at line 12)",
            "\tsetContentView(R.layout.activity_main)",
            "\t                             ^",
            "activity_main cannot be resolved or is not a field",
            "----------",
            "2 problems (1 error, 1 warning)",
        ).joinToString("\n")

        val errors = BuildErrorParser.parse(output)

        assertEquals(1, errors.size)
        val error = errors.first()
        assertEquals("/tmp/src/com/example/MainActivity.java", error.file)
        assertEquals(12, error.line)
        assertEquals("error", error.kind)
        assertTrue(error.message.contains("activity_main cannot be resolved or is not a field"))
        assertTrue(error.raw.contains("activity_main cannot be resolved"))
    }

    @Test
    fun parse_kotlincOutput_extractsFileLineColumnKindAndMessage() {
        val output = listOf(
            "src/com/example/MainActivity.kt:12:26: error: unresolved reference: activity_main",
            "    setContentView(R.layout.activity_main)",
            "                         ^",
        ).joinToString("\n")

        val errors = BuildErrorParser.parse(output)

        assertEquals(1, errors.size)
        val error = errors.first()
        assertEquals("src/com/example/MainActivity.kt", error.file)
        assertEquals(12, error.line)
        assertEquals(26, error.column)
        assertEquals("error", error.kind)
        assertTrue(error.message.contains("unresolved reference: activity_main"))
    }

    @Test
    fun parse_aapt2Output_extractsFileLineColumnKindAndMessage() {
        val output =
            "AndroidManifest.xml:5:5-30: error: resource string/app_name (aka com.example.demo:string/app_name) not found."

        val errors = BuildErrorParser.parse(output)

        assertEquals(1, errors.size)
        val error = errors.first()
        assertEquals("AndroidManifest.xml", error.file)
        assertEquals(5, error.line)
        assertEquals(5, error.column)
        assertEquals("error", error.kind)
        assertTrue(error.message.contains("string/app_name"))
    }

    @Test
    fun parse_garbageOutput_returnsEmptyList() {
        val output = "some random garbage line\nnot a compiler diagnostic at all\n\t\t"

        val errors = BuildErrorParser.parse(output)

        assertTrue(errors.isEmpty())
    }

    @Test
    fun summarize_formatsOneLinePerErrorAndRespectsMax() {
        val output = listOf(
            "src/com/example/A.kt:1:1: error: first",
            "src/com/example/B.kt:2:2: error: second",
            "src/com/example/C.kt:3:3: error: third",
        ).joinToString("\n")

        val errors = BuildErrorParser.parse(output)
        val summary = BuildErrorParser.summarize(errors, max = 2)

        val lines = summary.lines()
        assertEquals(2, lines.size)
        assertEquals("src/com/example/A.kt:1: first", lines[0])
        assertNotNull(lines[1])
        assertEquals("src/com/example/B.kt:2: second", lines[1])
    }
}
