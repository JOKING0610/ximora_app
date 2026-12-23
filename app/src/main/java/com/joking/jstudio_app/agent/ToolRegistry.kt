package com.joking.jstudio_app.agent

import android.content.Context
import com.joking.jstudio_app.agent.tools.AppLaunchTool
import com.joking.jstudio_app.agent.tools.AppListTool
import com.joking.jstudio_app.agent.tools.AskUserTool
import com.joking.jstudio_app.agent.tools.BuildAppTool
import com.joking.jstudio_app.agent.tools.CopyFileTool
import com.joking.jstudio_app.agent.tools.CreateAppTool
import com.joking.jstudio_app.agent.tools.CreateWorkspaceTool
import com.joking.jstudio_app.agent.tools.DeepReadTool
import com.joking.jstudio_app.agent.tools.DelegateResultTool
import com.joking.jstudio_app.agent.tools.DelegateTaskTool
import com.joking.jstudio_app.agent.tools.DeleteFileTool
import com.joking.jstudio_app.agent.tools.EditFileTool
import com.joking.jstudio_app.agent.tools.FileInfoTool
import com.joking.jstudio_app.agent.tools.EditImageTool
import com.joking.jstudio_app.agent.tools.GenerateImageTool
import com.joking.jstudio_app.agent.tools.GenerateSpeechTool
import com.joking.jstudio_app.agent.tools.GenerateVideoTool
import com.joking.jstudio_app.agent.tools.MoveFileTool
import com.joking.jstudio_app.agent.tools.GitTool
import com.joking.jstudio_app.agent.tools.HistorySearchTool
import com.joking.jstudio_app.agent.tools.ListWorkspaceTool
import com.joking.jstudio_app.agent.tools.ReadWorkspaceFileTool
import com.joking.jstudio_app.agent.tools.MemoryEditTool
import com.joking.jstudio_app.agent.tools.NovelDownloadTool
import com.joking.jstudio_app.agent.tools.NovelSearchTool
import com.joking.jstudio_app.agent.tools.NotificationReadTool
import com.joking.jstudio_app.agent.tools.ReadFileTool
import com.joking.jstudio_app.agent.tools.ScreenKeyTool
import com.joking.jstudio_app.agent.tools.ScreenBatchTool
import com.joking.jstudio_app.agent.tools.ScreenReadTool
import com.joking.jstudio_app.agent.tools.ScreenShotTool
import com.joking.jstudio_app.agent.tools.ScreenSkillTool
import com.joking.jstudio_app.agent.tools.ScreenSwipeTool
import com.joking.jstudio_app.agent.tools.ScreenTapTool
import com.joking.jstudio_app.agent.tools.ScreenTypeTool
import com.joking.jstudio_app.agent.tools.ScreenWaitTool
import com.joking.jstudio_app.agent.tools.SearchFileTool
import com.joking.jstudio_app.agent.tools.SetAppIconTool
import com.joking.jstudio_app.agent.tools.SkillReadTool
import com.joking.jstudio_app.agent.tools.PythonTool
import com.joking.jstudio_app.agent.tools.SystemTimeTool
import com.joking.jstudio_app.agent.tools.TaskCreateTool
import com.joking.jstudio_app.agent.tools.TaskDeleteTool
import com.joking.jstudio_app.agent.tools.TaskListTool
import com.joking.jstudio_app.agent.tools.TaskRunTool
import com.joking.jstudio_app.agent.tools.TaskUpdateTool
import com.joking.jstudio_app.agent.tools.ViewAttachmentTool
import com.joking.jstudio_app.agent.tools.BROWSER_TOOL_NAMES
import com.joking.jstudio_app.agent.tools.BrowserToolSet
import com.joking.jstudio_app.agent.tools.BrowserOpenTool
import com.joking.jstudio_app.agent.tools.BrowserReadTool
import com.joking.jstudio_app.agent.tools.BrowserObserveTool
import com.joking.jstudio_app.agent.tools.BrowserTapTool
import com.joking.jstudio_app.agent.tools.BrowserTypeTool
import com.joking.jstudio_app.agent.tools.BrowserScrollTool
import com.joking.jstudio_app.agent.tools.BrowserBackTool
import com.joking.jstudio_app.agent.tools.BrowserRecordTool
import com.joking.jstudio_app.agent.tools.BrowserScreenshotTool
import com.joking.jstudio_app.agent.tools.BrowserTabsTool
import com.joking.jstudio_app.agent.tools.BrowserWaitForTool
import com.joking.jstudio_app.agent.tools.BrowserPressKeyTool
import com.joking.jstudio_app.agent.tools.BrowserDialogTool
import com.joking.jstudio_app.agent.tools.BrowserDownloadTool
import com.joking.jstudio_app.agent.tools.BrowserHandToUserTool
import com.joking.jstudio_app.agent.tools.BrowserCloseTool
import com.joking.jstudio_app.agent.tools.MergedTools
import com.joking.jstudio_app.agent.tools.ModuleTools
import com.joking.jstudio_app.agent.tools.HiddenTool
import com.joking.jstudio_app.agent.tools.ToolAvailabilityGate
import com.joking.jstudio_app.agent.tools.ToolPackageCatalog
import com.joking.jstudio_app.agent.tools.ToolSecurityCatalog
import com.joking.jstudio_app.agent.tools.AdbTool
import com.joking.jstudio_app.agent.tools.HttpTools
import com.joking.jstudio_app.agent.tools.CommunicationTools
import com.joking.jstudio_app.agent.tools.DeviceExtras
import com.joking.jstudio_app.agent.tools.CalendarTool
import com.joking.jstudio_app.agent.tools.SystemExtras
import com.joking.jstudio_app.agent.tools.ContentTools
import com.joking.jstudio_app.agent.tools.CaptureTools
import com.joking.jstudio_app.agent.tools.OcrTools
import com.joking.jstudio_app.agent.tools.WebServiceTool
import com.joking.jstudio_app.agent.tools.WriteFileTool
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.SessionEntity

interface ToolRegistry {
    fun getTools(settings: AppSettings): List<Tool>

    fun findTool(name: String): Tool?
}

class DefaultToolRegistry(
    private val appContext: Context? = null,
) : ToolRegistry {

    companion object {
        private val SCREEN_TOOL_NAMES = setOf(
            "screen_read", "screen_wait", "screenshot", "screen_tap", "screen_type",
            "screen_swipe", "screen_key", "screen_batch", "app_launch", "app_list",
            "notification_read", "screen_skill",
        )

        val CHAT_MODE_TOOLS = setOf(
            "time", "history_search",
            "ask_user", "attachment", "view_attachment",
            "memory_edit",
            "skill",
            "task",
            "generate_image", "edit_image", "generate_video", "generate_speech",
            "delegate_task", "delegate_result",
            "browser_open", "browser_read", "browser_screenshot",
        )
    }

    private val baseTools: List<Tool> = listOf(
        WebServiceTool(),
        DeepReadTool(),
        CreateWorkspaceTool(),
        GitTool(),
        CopyFileTool(),
        ListWorkspaceTool(),
        ReadWorkspaceFileTool(),
        WriteFileTool(),
        EditFileTool(),
        DeleteFileTool(),
        MoveFileTool(),
        AdbTool(),
        *MergedTools.all().toTypedArray(),
        *HttpTools.all().toTypedArray(),
        *CommunicationTools.all().toTypedArray(),
        *DeviceExtras.all().toTypedArray(),
        CalendarTool(),
        *SystemExtras.all().toTypedArray(),
        *ContentTools.all().toTypedArray(),
        *OcrTools.all().toTypedArray(),
        *CaptureTools.all().toTypedArray(),
        BrowserOpenTool(),
        BrowserReadTool(),
        BrowserObserveTool(),
        BrowserTapTool(),
        BrowserTypeTool(),
        BrowserScrollTool(),
        BrowserBackTool(),
        BrowserScreenshotTool(),
        BrowserRecordTool(),
        BrowserTabsTool(),
        BrowserWaitForTool(),
        BrowserPressKeyTool(),
        BrowserDialogTool(),
        BrowserDownloadTool(),
        BrowserHandToUserTool(),
        BrowserCloseTool(),
        ScreenReadTool(),
        ScreenWaitTool(),
        ScreenShotTool(),
        ScreenTapTool(),
        ScreenTypeTool(),
        ScreenSwipeTool(),
        ScreenKeyTool(),
        ScreenBatchTool(),
        AppLaunchTool(),
        AppListTool(),
        NotificationReadTool(),
        ScreenSkillTool(),
        AskUserTool(),
        MemoryEditTool(),
        HistorySearchTool(),
        ViewAttachmentTool(),
        PythonTool(),
        CreateAppTool(),
        BuildAppTool(),
        SetAppIconTool(),
        NovelSearchTool(),
        NovelDownloadTool(),
        GenerateImageTool(),
        EditImageTool(),
        GenerateVideoTool(),
        GenerateSpeechTool(),
        DelegateTaskTool(),
        DelegateResultTool(),
    )

    private val moduleTools: List<Tool> by lazy {
        appContext?.let { ModuleTools.all(it) }.orEmpty()
    }

    private val allTools: List<Tool> get() = baseTools + moduleTools

    private val toolsByName: Map<String, Tool> get() = allTools.associateBy { it.name }

    override fun getTools(settings: AppSettings): List<Tool> {
        val filtered = allTools
            .filter { ToolPackageCatalog.isEnabled(ToolPackageCatalog.packageOf(it.name), settings.toolPackageOverrides) }
            .filter { settings.memoryEnabled || it.name != "memory_edit" }
            .filter { settings.browserEnabled || it.name !in BROWSER_TOOL_NAMES }
            .filter { settings.accessMode != "off" || it.name !in SCREEN_TOOL_NAMES }
            .filter { settings.chatMode != SessionEntity.MODE_CHAT || ToolSecurityCatalog.chatModeVisible(it.name) }

        val ctx = appContext ?: return filtered
        val available = ArrayList<Tool>(filtered.size)
        val hidden = ArrayList<HiddenTool>()
        filtered.forEach { tool ->
            val reason = ToolAvailabilityGate.reasonFor(tool.name, ctx)
            if (reason == null) available += tool else hidden += HiddenTool(tool.name, reason)
        }
        ToolAvailabilityGate.publish(hidden)
        return available
    }

    override fun findTool(name: String): Tool? = toolsByName[name]
}
