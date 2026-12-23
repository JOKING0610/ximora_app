package com.joking.jstudio_app.agent.tools

import org.junit.Assert.assertEquals
import org.junit.Test

class NovelTitleFormatTest {

    @Test
    fun intToChineseBasics() {
        assertEquals("零", intToChinese(0))
        assertEquals("一", intToChinese(1))
        assertEquals("十", intToChinese(10))
        assertEquals("十一", intToChinese(11))
        assertEquals("二十", intToChinese(20))
        assertEquals("一百零一", intToChinese(101))
        assertEquals("一千零二十三", intToChinese(1023))
        assertEquals("一万二千三百四十五", intToChinese(12345))
    }

    @Test
    fun processTitleKeepsNormalizedPrefix() {
        assertEquals("第3章 试炼", processTitle("第3章 试炼", 7))
        assertEquals("第十二章 风雪", processTitle("第十二章 风雪", 12))
        assertEquals("第一节 开端", processTitle("第一节 开端", 1))
        assertEquals("第两百部分 上", processTitle("第两百部分 上", 200))
    }

    @Test
    fun processTitleAddsChinesePrefix() {
        assertEquals("第一章 开端", processTitle("开端", 1))
        assertEquals("第十章 大结局", processTitle("大结局", 10))
        assertEquals("第一百二十章 尾声", processTitle("尾声", 120))
    }
}
