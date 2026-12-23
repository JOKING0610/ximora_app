package com.joking.jstudio_app.builder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratedFileParserTest {

    @Test
    fun parse_extractsMultipleFilesWithFilePrefix() {
        val output = "```file:AndroidManifest.xml\n<manifest/>\n```\n" +
            "```file:src/com/example/demo/MainActivity.java\npackage com.example.demo;\n```"

        val files = GeneratedFileParser.parse(output)

        assertEquals(2, files.size)
        assertEquals("<manifest/>", files["AndroidManifest.xml"])
        assertEquals("package com.example.demo;", files["src/com/example/demo/MainActivity.java"])
    }

    @Test
    fun parse_supportsLanguageAndBarePathInfoLines() {
        val output = "```java file:src/Demo.java\nclass Demo {}\n```\n" +
            "```kotlin path:src/Other.kt\nclass Other\n```\n" +
            "```src/Bare.kt\nclass Bare\n```"

        val files = GeneratedFileParser.parse(output)

        assertEquals("class Demo {}", files["src/Demo.java"])
        assertEquals("class Other", files["src/Other.kt"])
        assertEquals("class Bare", files["src/Bare.kt"])
    }

    @Test
    fun parse_dropsIllegalPaths() {
        val output = "```file:../evil.txt\nx\n```\n" +
            "```file:/abs/x\nx\n```\n" +
            "```file:a/../../b\nx\n```\n" +
            "```file:src/Good.kt\ny\n```"

        val files = GeneratedFileParser.parse(output)

        assertEquals(1, files.size)
        assertTrue(files.containsKey("src/Good.kt"))
    }

    @Test
    fun parse_ignoresFencesWithoutPath() {
        val output = "```java\nclass NoPath {}\n```\n" +
            "some prose without fences"

        assertTrue(GeneratedFileParser.parse(output).isEmpty())
    }

    @Test
    fun parse_emptyOrNoFenceReturnsEmpty() {
        assertTrue(GeneratedFileParser.parse("").isEmpty())
        assertTrue(GeneratedFileParser.parse("just some text\nno fences here").isEmpty())
    }
}
