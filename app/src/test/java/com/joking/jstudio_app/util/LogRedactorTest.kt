package com.joking.jstudio_app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LogRedactorTest {

    @Test
    fun `sk_ 形态的中转 key 被整体遮盖`() {
        assertEquals("***", LogRedactor.redact("sk_tr_abc123456"))
        assertEquals("key=***", LogRedactor.redact("key=sk_tr_abc123456"))
    }

    @Test
    fun `sk- 形态的 key 被整体遮盖且大小写不敏感`() {
        assertEquals("***", LogRedactor.redact("sk-abcdefghijklmn"))
        assertEquals("***", LogRedactor.redact("SK-abcdefghijklmn"))
    }

    @Test
    fun `Bearer 请求头保留前缀并遮盖 token`() {
        assertEquals("Authorization: Bearer ***", LogRedactor.redact("Authorization: Bearer eyJ2Ijox.abc.def"))
        assertEquals("authorization: bearer ***", LogRedactor.redact("authorization: bearer eyJ2Ijox.abc.def"))
    }

    @Test
    fun `清单令牌与设备令牌被整体遮盖`() {
        assertEquals("***", LogRedactor.redact("m1:AAAA:BBBB"))
        assertEquals("***", LogRedactor.redact("b1:AAAA:BBBB"))
    }

    @Test
    fun `普通文本原样返回且不分配新串`() {
        val plain = "请求失败"
        assertSame(plain, LogRedactor.redact(plain))
        val http = "HTTP 401"
        assertSame(http, LogRedactor.redact(http))
        assertSame("", LogRedactor.redact(""))
    }

    @Test
    fun `多个密钥同时出现时全部被替换`() {
        val input = "Authorization: Bearer eyJ2Ijox.abc.def, key=sk_tr_abc123456, " +
            "manifest=m1:AAAA:BBBB, device=b1:CCCC:DDDD"
        val out = LogRedactor.redact(input)
        assertEquals("Authorization: Bearer ***, key=***, manifest=***, device=***", out)
        assertTrue(
            "仍残留明文: $out",
            !out.contains("eyJ2") && !out.contains("sk_tr") && !out.contains("m1:") && !out.contains("b1:"),
        )
    }
}
