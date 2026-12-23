package com.joking.jstudio_app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompressionMetaTest {

    @Test
    fun encodeThenDecodeKeepsFields() {
        val meta = CompressionMeta(
            compressedCount = 12,
            beforeTokens = 8800,
            afterTokens = 1500,
            trigger = "manual",
            createdAt = 1730000000000L,
        )
        val decoded = decodeCompressionMeta(encodeCompressionMeta(meta))
        assertEquals(meta, decoded)
    }

    @Test
    fun decodeReturnsNullForEmptyOrCorrupt() {
        assertNull(decodeCompressionMeta(null))
        assertNull(decodeCompressionMeta(""))
        assertNull(decodeCompressionMeta("   "))
        assertNull(decodeCompressionMeta("{not a json"))
    }

    @Test
    fun decodeIgnoresUnknownFields() {
        val raw = """{"compressedCount":3,"beforeTokens":100,"afterTokens":20,"trigger":"auto","createdAt":5,"futureField":"x"}"""
        val decoded = decodeCompressionMeta(raw)
        assertEquals(
            CompressionMeta(compressedCount = 3, beforeTokens = 100, afterTokens = 20, trigger = "auto", createdAt = 5L),
            decoded,
        )
    }
}
