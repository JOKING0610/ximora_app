package com.joking.jstudio_app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenSkillSplitAppTest {

    @Test
    fun `完整包名按包名归类`() {
        val (label, pkg) = ScreenSkillRepository.splitApp("com.tencent.mm")
        assertEquals("", label)
        assertEquals("com.tencent.mm", pkg)
    }

    @Test
    fun `应用显示名按显示名归类`() {
        val (label, pkg) = ScreenSkillRepository.splitApp("微信")
        assertEquals("微信", label)
        assertNull(pkg)
    }

    @Test
    fun `含空格的带点输入不算包名`() {
        val (label, pkg) = ScreenSkillRepository.splitApp("a.b c")
        assertEquals("a.b c", label)
        assertNull(pkg)
    }

    @Test
    fun `过短的带点输入不算包名`() {
        val (label, pkg) = ScreenSkillRepository.splitApp("a.b")
        assertEquals("a.b", label)
        assertNull(pkg)
    }

    @Test
    fun `首尾空白被裁剪`() {
        val (label, pkg) = ScreenSkillRepository.splitApp("  com.tencent.mm  ")
        assertEquals("", label)
        assertEquals("com.tencent.mm", pkg)
    }
}
