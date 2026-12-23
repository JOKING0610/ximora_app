package com.joking.jstudio_app.agent.tools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenGuardHighRiskTest {

    @Test
    fun `高风险词命中 isHighRisk`() {
        for (word in listOf("支付", "确认付款", "转账给张三", "充值中心", "输入密码", "获取验证码", "解除授权", "恢复出厂设置", "格式化存储")) {
            assertTrue("应判为高风险：$word", ScreenGuard.isHighRisk(word))
        }
    }

    @Test
    fun `常规敏感词不是高风险`() {
        for (word in listOf("发送消息", "删除文件", "分享给好友", "提交表单", "退出登录")) {
            assertTrue("应判为敏感：$word", ScreenGuard.isSensitive(word))
            assertFalse("不应判为高风险：$word", ScreenGuard.isHighRisk(word))
        }
    }

    @Test
    fun `普通词两者都不命中`() {
        for (word in listOf("搜索", "设置", "返回", "", "坐标(540,960)")) {
            assertFalse(ScreenGuard.isSensitive(word))
            assertFalse(ScreenGuard.isHighRisk(word))
        }
    }
}
