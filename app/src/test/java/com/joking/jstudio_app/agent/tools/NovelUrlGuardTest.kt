package com.joking.jstudio_app.agent.tools

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NovelUrlGuardTest {

    @Test
    fun allowsWhitelistedBookPage() {
        assertNull(ZxcsSource().validateBookUrl("https://zxcs.zip/book/123.html"))
        assertNull(B80Source().validateBookUrl("https://www.80txt.net/html/abc123.html"))
        assertNull(QishuDeSource().validateBookUrl("https://www.qishu.de/book/1.html"))
    }

    @Test
    fun rejectsOtherHostAndInsecureSchemes() {
        assertNotNull(ZxcsSource().validateBookUrl("https://example.com/book/1"))
        assertNotNull(ZxcsSource().validateBookUrl("https://127.0.0.1/book/1"))
        assertNotNull(ZxcsSource().validateBookUrl("http://zxcs.zip/book/1"))
        assertNotNull(ZxcsSource().validateBookUrl("https://zxcs.zip:8080/book/1"))
        assertNotNull(ZxcsSource().validateBookUrl("https://zxcs.zip@evil.com/book/1"))
        assertNotNull(ZxcsSource().validateBookUrl("not a url"))
    }

    @Test
    fun rejectsSourceMismatch() {
        assertNotNull(ZxcsSource().validateBookUrl("https://www.80txt.net/html/abc.html"))
    }
}
