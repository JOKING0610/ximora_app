package com.joking.jstudio_app.agent

import android.content.Context
import com.joking.jstudio_app.agent.tools.AppLaunchTool
import com.joking.jstudio_app.agent.tools.AppListTool
import com.joking.jstudio_app.agent.tools.NotificationReadTool
import com.joking.jstudio_app.agent.tools.ScreenKeyTool
import com.joking.jstudio_app.agent.tools.ScreenReadTool
import com.joking.jstudio_app.agent.tools.ScreenShotTool
import com.joking.jstudio_app.agent.tools.ScreenSwipeTool
import com.joking.jstudio_app.agent.tools.ScreenTapTool
import com.joking.jstudio_app.agent.tools.ScreenTypeTool
import com.joking.jstudio_app.agent.tools.ScreenWaitTool
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.ModelConfig
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.CoroutineScope

class ScreenAgent(private val context: Context) {

    companion object {
        fun screenTools(): List<Tool> = listOf(
            ScreenReadTool(),
            ScreenWaitTool(),
            ScreenShotTool(),
            ScreenTapTool(),
            ScreenTypeTool(),
            ScreenSwipeTool(),
            ScreenKeyTool(),
            AppLaunchTool(),
            AppListTool(),
            NotificationReadTool(),
        )

        const val SYSTEM_PROMPT = """你是一个手机屏幕操控专家。你的任务是通过读取屏幕、点击、输入、滑动等操作完成用户指定的目标。

## 可用工具
- screen_read: 读取当前屏幕界面（返回元素序号、标签、状态、坐标）
- screen_wait: 等待界面稳定或出现指定内容
- screen_tap: 点击（按 text 标签 / node 序号 / 坐标）
- screen_type: 输入文本（到聚焦输入框或指定序号）
- screen_swipe: 滑动/滚动（按方向或节点序号）
- screen_key: 系统键（back/home/recents/notifications）
- app_launch: 启动应用（需「允许控制」模式；被拒时说明原因并结束，不要重试）
- app_list: 列出全部可启动应用（应用名+包名）；app_launch 无匹配或拿不准名称时先用它核对
- screenshot: 截图（含视觉转述）
- notification_read: 读取通知

## 操作策略
1. **先读后做**：每次操作前先 screen_read 了解当前界面
2. **语义优先**：优先用 text 标签或 node 序号定位，坐标只是兜底
3. **等待加载**：点击后用 screen_wait 等待界面变化
4. **敏感确认**：涉及支付/删除/发送等操作会弹用户确认，不要重试
5. **及时收敛**：目标达成后立即返回结果，不要过度操作

## 输出要求
- 每步操作后简要说明做了什么
- 遇到无法解决的问题时说明原因
- 最终输出：成功/失败 + 操作摘要"""
    }

    suspend fun execute(
        goal: String,
        model: ModelConfig,
        settings: AppSettings,
        scope: CoroutineScope,
    ): ScreenAgentResult {
        FileLogger.log("screen_agent", "开始执行屏幕任务：$goal")
        val runner = SubAgentRunner(context)
        val result = runner.run(
            model = model,
            settings = settings.copy(maxSteps = 10),
            prompt = "任务目标：$goal\n\n请开始执行。",
            scope = scope,
            allowedTools = screenTools(),
            maxSteps = 10,
            timeoutMs = 5 * 60_000L,
            outputCap = 3000,
        )
        return if (result.ok) {
            ScreenAgentResult.Success(result.text)
        } else {
            ScreenAgentResult.Failure(result.error ?: "未知错误")
        }
    }
}

sealed class ScreenAgentResult {
    data class Success(val summary: String) : ScreenAgentResult()
    data class Failure(val reason: String) : ScreenAgentResult()
}
