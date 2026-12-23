package com.joking.ximora.agent

import android.content.Context
import com.joking.ximora.agent.tools.AppLaunchTool
import com.joking.ximora.agent.tools.AppListTool
import com.joking.ximora.agent.tools.AskUserTool
import com.joking.ximora.agent.tools.BuildAppTool
import com.joking.ximora.agent.tools.CopyFileTool
import com.joking.ximora.agent.tools.CreateAppTool
import com.joking.ximora.agent.tools.CreateWorkspaceTool
import com.joking.ximora.agent.tools.DeepReadTool
import com.joking.ximora.agent.tools.DelegateResultTool
import com.joking.ximora.agent.tools.DelegateTaskTool
import com.joking.ximora.agent.tools.DeleteFileTool
import com.joking.ximora.agent.tools.EditFileTool
import com.joking.ximora.agent.tools.FileInfoTool
import com.joking.ximora.agent.tools.EditImageTool
import com.joking.ximora.agent.tools.GenerateImageTool
import com.joking.ximora.agent.tools.GenerateSpeechTool
import com.joking.ximora.agent.tools.GenerateVideoTool
import com.joking.ximora.agent.tools.MoveFileTool
import com.joking.ximora.agent.tools.GitTool
import com.joking.ximora.agent.tools.HistorySearchTool
import com.joking.ximora.agent.tools.ListWorkspaceTool
import com.joking.ximora.agent.tools.ReadWorkspaceFileTool
import com.joking.ximora.agent.tools.MemoryEditTool
import com.joking.ximora.agent.tools.NovelDownloadTool
import com.joking.ximora.agent.tools.NovelSearchTool
import com.joking.ximora.agent.tools.NotificationReadTool
import com.joking.ximora.agent.tools.ReadFileTool
import com.joking.ximora.agent.tools.ScreenKeyTool
import com.joking.ximora.agent.tools.ScreenBatchTool
import com.joking.ximora.agent.tools.ScreenReadTool
import com.joking.ximora.agent.tools.ScreenShotTool
import com.joking.ximora.agent.tools.ScreenSkillTool
import com.joking.ximora.agent.tools.ScreenSwipeTool
import com.joking.ximora.agent.tools.ScreenTapTool
import com.joking.ximora.agent.tools.ScreenTypeTool
import com.joking.ximora.agent.tools.ScreenWaitTool
import com.joking.ximora.agent.tools.SearchFileTool
import com.joking.ximora.agent.tools.SetAppIconTool
import com.joking.ximora.agent.tools.SkillReadTool
import com.joking.ximora.agent.tools.PythonTool
import com.joking.ximora.agent.tools.SystemTimeTool
import com.joking.ximora.agent.tools.TaskCreateTool
import com.joking.ximora.agent.tools.TaskDeleteTool
import com.joking.ximora.agent.tools.TaskListTool
import com.joking.ximora.agent.tools.TaskRunTool
import com.joking.ximora.agent.tools.TaskUpdateTool
import com.joking.ximora.agent.tools.ViewAttachmentTool
import com.joking.ximora.agent.tools.BROWSER_TOOL_NAMES
import com.joking.ximora.agent.tools.BrowserToolSet
import com.joking.ximora.agent.tools.BrowserOpenTool
import com.joking.ximora.agent.tools.BrowserReadTool
import com.joking.ximora.agent.tools.BrowserObserveTool
import com.joking.ximora.agent.tools.BrowserTapTool
import com.joking.ximora.agent.tools.BrowserTypeTool
import com.joking.ximora.agent.tools.BrowserScrollTool
import com.joking.ximora.agent.tools.BrowserBackTool
import com.joking.ximora.agent.tools.BrowserRecordTool
import com.joking.ximora.agent.tools.BrowserScreenshotTool
import com.joking.ximora.agent.tools.BrowserTabsTool
import com.joking.ximora.agent.tools.BrowserWaitForTool
import com.joking.ximora.agent.tools.BrowserPressKeyTool
import com.joking.ximora.agent.tools.BrowserDialogTool
import com.joking.ximora.agent.tools.BrowserDownloadTool
import com.joking.ximora.agent.tools.BrowserHandToUserTool
import com.joking.ximora.agent.tools.BrowserCloseTool
import com.joking.ximora.agent.tools.MergedTools
import com.joking.ximora.agent.tools.ModuleTools
import com.joking.ximora.agent.tools.HiddenTool
import com.joking.ximora.agent.tools.ToolAvailabilityGate
import com.joking.ximora.agent.tools.ToolPackageCatalog
import com.joking.ximora.agent.tools.ToolSecurityCatalog
import com.joking.ximora.agent.tools.AdbTool
import com.joking.ximora.agent.tools.HttpTools
import com.joking.ximora.agent.tools.CommunicationTools
import com.joking.ximora.agent.tools.DeviceExtras
import com.joking.ximora.agent.tools.CalendarTool
import com.joking.ximora.agent.tools.SystemExtras
import com.joking.ximora.agent.tools.ContentTools
import com.joking.ximora.agent.tools.CaptureTools
import com.joking.ximora.agent.tools.OcrTools
import com.joking.ximora.agent.tools.WebServiceTool
import com.joking.ximora.agent.tools.WriteFileTool
import com.joking.ximora.data.AppSettings
import com.joking.ximora.data.SessionEntity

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
