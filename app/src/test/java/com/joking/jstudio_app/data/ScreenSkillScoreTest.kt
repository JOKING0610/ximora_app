package com.joking.jstudio_app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenSkillScoreTest {

    @Test
    fun `同应用同目标的技能得分最高`() {
        val sameApp = ScreenSkillRepository.scoreSkill(
            skillGoal = "发消息给联系人",
            skillAppLabel = "微信",
            skillPackageName = "com.tencent.mm",
            haystack = "微信 发消息给联系人",
            appLabel = "微信",
            packageName = "com.tencent.mm",
        )
        val otherApp = ScreenSkillRepository.scoreSkill(
            skillGoal = "发消息给联系人",
            skillAppLabel = "QQ",
            skillPackageName = "com.tencent.mobileqq",
            haystack = "微信 发消息给联系人",
            appLabel = "微信",
            packageName = "com.tencent.mm",
        )
        assertTrue("同应用应得分更高：$sameApp vs $otherApp", sameApp > otherApp)
        assertTrue(sameApp >= ScreenSkillRepository.MATCH_MIN_SCORE)
    }

    @Test
    fun `无关目标与无关应用低于注入阈值`() {
        val unrelated = ScreenSkillRepository.scoreSkill(
            skillGoal = "关闭个性化推荐",
            skillAppLabel = "淘宝",
            skillPackageName = "com.taobao.taobao",
            haystack = "微信 发消息给联系人",
            appLabel = "微信",
            packageName = "com.tencent.mm",
        )
        assertTrue(
            "无关经验不应被注入（得分 $unrelated 应低于 ${ScreenSkillRepository.MATCH_MIN_SCORE}）",
            unrelated < ScreenSkillRepository.MATCH_MIN_SCORE,
        )
    }

    @Test
    fun `包名相同时即使应用显示名不同也算命中`() {
        val byPackage = ScreenSkillRepository.scoreSkill(
            skillGoal = "发消息",
            skillAppLabel = "WeChat",
            skillPackageName = "com.tencent.mm",
            haystack = "微信 发消息",
            appLabel = "微信",
            packageName = "com.tencent.mm",
        )
        val noMatch = ScreenSkillRepository.scoreSkill(
            skillGoal = "发消息",
            skillAppLabel = "WeChat",
            skillPackageName = "com.tencent.mm",
            haystack = "微信 发消息",
            appLabel = "微信",
            packageName = "com.other.app",
        )
        assertEquals(
            "包名命中应恰好高出应用加权分",
            ScreenSkillRepository.APP_MATCH_BONUS,
            byPackage - noMatch,
            1e-9,
        )
    }
}
