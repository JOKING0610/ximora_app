package com.joking.jstudio_app.browser

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserPerfTest {


    @Test
    fun progressNotify_firstAndHundredAlwaysNotify() {
        assertTrue(WebTab.shouldNotifyProgress(-1, 0))
        assertTrue(WebTab.shouldNotifyProgress(-1, 3))
        assertTrue(WebTab.shouldNotifyProgress(98, 100))
        assertTrue(WebTab.shouldNotifyProgress(100, 100))
    }

    @Test
    fun progressNotify_smallForwardStepsAreThrottled() {
        assertFalse(WebTab.shouldNotifyProgress(10, 11))
        assertFalse(WebTab.shouldNotifyProgress(10, 12))
        assertFalse(WebTab.shouldNotifyProgress(10, 14))
        assertTrue(WebTab.shouldNotifyProgress(10, 15))
        assertTrue(WebTab.shouldNotifyProgress(60, 65))
    }

    @Test
    fun progressNotify_regressionAlwaysNotifies() {
        assertTrue(WebTab.shouldNotifyProgress(80, 10))
        assertTrue(WebTab.shouldNotifyProgress(50, 49))
    }


    @Test
    fun snapshotParsesLegacyWithoutTitles() {
        val json = Json { ignoreUnknownKeys = true }
        val snap = json.decodeFromString(
            BrowserTabsStore.Snapshot.serializer(),
            """{"urls":["https://example.com/a","https://example.com/b"],"activeIndex":1}""",
        )
        assertEquals(listOf("https://example.com/a", "https://example.com/b"), snap.urls)
        assertEquals(1, snap.activeIndex)
        assertTrue(snap.titles.isEmpty())
    }

    @Test
    fun snapshotRoundTripsTitles() {
        val json = Json { ignoreUnknownKeys = true }
        val original = BrowserTabsStore.Snapshot(
            urls = listOf("https://a.test/", "https://b.test/"),
            activeIndex = 0,
            titles = listOf("A 站", "B 站"),
        )
        val decoded = json.decodeFromString(
            BrowserTabsStore.Snapshot.serializer(),
            json.encodeToString(BrowserTabsStore.Snapshot.serializer(), original),
        )
        assertEquals(original, decoded)
    }
}
