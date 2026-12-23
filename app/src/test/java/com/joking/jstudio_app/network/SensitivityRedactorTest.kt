package com.joking.jstudio_app.network

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitivityRedactorTest {

    @Test
    fun idCardAndBankCardRedacted() {
        val r = SensitivityRedactor.redact("我的证件是 110101199003071234，卡号 6222021234567890123")
        assertTrue(r.contains("[已脱敏·身份证号]"))
        assertTrue(r.contains("[已脱敏·银行卡号]"))
        assertFalse(r.contains("110101199003071234"))
    }

    @Test
    fun idWithXSuffixRedacted() {
        assertTrue(SensitivityRedactor.redact("11010119900307123X").contains("[已脱敏·身份证号]"))
    }

    @Test
    fun ordinaryNumbersUntouched() {
        val text = "订单 2026-10-04 金额 1500 元，电话表 12345"
        assertEquals(text, SensitivityRedactor.redact(text))
    }

    @Test
    fun multimodalTextPartsRedactedImagesPassThrough() {
        val element = buildMultimodalContent(
            "卡号 6222021234567890123",
            listOf(
                MultimodalAttachment(
                    kind = "image", name = "p.png", mime = "image/png",
                    dataUrl = "data:image/png;base64,AAAA", size = 4,
                ),
                MultimodalAttachment(
                    kind = "file", name = "d.pdf", mime = "application/pdf",
                    dataUrl = "", size = 10, pages = listOf("data:image/jpeg;base64,BBBB"), pdfTotalPages = 1,
                ),
            ),
        )
        val redacted = SensitivityRedactor.redactElement(element).jsonArray
        val textPart = redacted.first { (it.jsonObject["type"]?.jsonPrimitive?.content) == "text" }
        val text = textPart.jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(text.contains("[已脱敏·银行卡号]"))
        assertTrue(text.contains("p.png"))
        val imageParts = redacted.filter { (it.jsonObject["type"]?.jsonPrimitive?.content) == "image_url" }
        assertEquals(2, imageParts.size)
        assertEquals(
            "data:image/png;base64,AAAA",
            imageParts[0].jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content,
        )
        assertEquals(
            "data:image/jpeg;base64,BBBB",
            imageParts[1].jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content,
        )
        val plain = textContent("普通文本 123")
        assertTrue(SensitivityRedactor.redactElement(plain) === plain)
    }

    @Test
    fun nonVisionModelHandlesImagesAsFiles() {
        val element = buildMultimodalContent(
            "看图",
            listOf(
                MultimodalAttachment(
                    kind = "image", name = "p.png", mime = "image/png",
                    dataUrl = "data:image/png;base64,AAAA", size = 4,
                ),
            ),
            allowImageParts = false,
        ).jsonArray
        val text = element.first().jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(text.contains("[附件文件]（图片）"))
        assertTrue(text.contains("按普通文件处理"))
        assertFalse(element.any { (it.jsonObject["type"]?.jsonPrimitive?.content) == "image_url" })
    }
}
