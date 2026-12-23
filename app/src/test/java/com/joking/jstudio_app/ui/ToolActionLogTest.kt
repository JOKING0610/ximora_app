package com.joking.jstudio_app.ui

import com.joking.jstudio_app.agent.FileChangeInfo
import com.joking.jstudio_app.agent.ToolResultInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolActionLogTest {

    private fun call(id: String, name: String, arguments: String = "{}") =
        ToolCallDisplay(id = id, name = name, arguments = arguments)

    private fun result(id: String, name: String, changes: List<FileChangeInfo> = emptyList()) =
        ToolResultInfo(toolCallId = id, toolName = name, result = "", fileChanges = changes)


    @Test
    fun toolActionKind_mapsReadTools() {
        assertEquals(ToolActionKind.Read, toolActionKind("read_file", """{"path":"a.kt"}"""))
        assertEquals(ToolActionKind.Read, toolActionKind("read_workspace_file", null))
        assertEquals(ToolActionKind.Read, toolActionKind("list_workspace", null))
    }

    @Test
    fun toolActionKind_mapsWorkspaceByAction() {
        assertEquals(ToolActionKind.Read, toolActionKind("workspace", """{"action":"read"}"""))
        assertEquals(ToolActionKind.Read, toolActionKind("workspace", """{"action":"list"}"""))
        assertEquals(ToolActionKind.Read, toolActionKind("workspace", null))
        assertEquals(ToolActionKind.Edit, toolActionKind("workspace", """{"action":"write"}"""))
        assertEquals(ToolActionKind.Edit, toolActionKind("workspace", """{"action":"edit"}"""))
        assertEquals(ToolActionKind.Edit, toolActionKind("workspace", """{"action":"delete"}"""))
        assertEquals(ToolActionKind.Edit, toolActionKind("workspace", """{"action":"move"}"""))
        assertEquals(ToolActionKind.Search, toolActionKind("workspace", """{"action":"search"}"""))
    }

    @Test
    fun toolActionKind_mapsEditTools() {
        listOf("write_file", "edit_file", "delete_file", "move_file", "copy_file").forEach {
            assertEquals(it, ToolActionKind.Edit, toolActionKind(it, """{"path":"a.kt"}"""))
        }
    }

    @Test
    fun toolActionKind_mapsSearchTools() {
        listOf("search_workspace", "search_file", "novel_search", "history_search", "skill_search").forEach {
            assertEquals(it, ToolActionKind.Search, toolActionKind(it, """{"query":"x"}"""))
        }
    }

    @Test
    fun toolActionKind_mapsCommandTodoBrowserScreenMedia() {
        listOf("adb", "python", "git", "http_request", "build_app").forEach {
            assertEquals(it, ToolActionKind.Command, toolActionKind(it, null))
        }
        assertEquals(ToolActionKind.Todo, toolActionKind("task", """{"action":"list"}"""))
        assertEquals(ToolActionKind.Todo, toolActionKind("task_create", null))
        assertEquals(ToolActionKind.Todo, toolActionKind("task_update", null))
        assertEquals(ToolActionKind.Browser, toolActionKind("browser_open", null))
        assertEquals(ToolActionKind.Browser, toolActionKind("browser_record", null))
        assertEquals(ToolActionKind.Screen, toolActionKind("screen_tap", null))
        assertEquals(ToolActionKind.Screen, toolActionKind("screen_batch", null))
        assertEquals(ToolActionKind.Screen, toolActionKind("app_launch", null))
        listOf("generate_image", "edit_image", "generate_video", "generate_speech", "audio_record").forEach {
            assertEquals(it, ToolActionKind.Media, toolActionKind(it, null))
        }
    }

    @Test
    fun toolActionKind_unknownFallsBackToOther() {
        assertEquals(ToolActionKind.Other, toolActionKind("delegate_task", """{"task":"x"}"""))
        assertEquals(ToolActionKind.Other, toolActionKind("some_unknown_tool", null))
        assertEquals(ToolActionKind.Other, toolActionKind("", null))
    }

    @Test
    fun toolActionKind_mapsQueryAndSystemTools() {
        listOf(
            "web_fetch", "view_image", "ocr_image", "deep_read", "contacts",
            "clipboard_read", "location_get", "media_library", "pick_file", "open_file",
        ).forEach {
            assertEquals(it, ToolActionKind.Query, toolActionKind(it, null))
        }
        listOf(
            "device_control", "notification_send", "alarm_set", "call", "email",
            "clipboard_write", "clipboard_clear", "system_open_uri", "file_share",
        ).forEach {
            assertEquals(it, ToolActionKind.System, toolActionKind(it, null))
        }
        assertEquals(ToolActionKind.Screen, toolActionKind("device_action", null))
        assertEquals(ToolActionKind.Screen, toolActionKind("device_batch", null))
        assertEquals(ToolActionKind.Screen, toolActionKind("device_open", null))
        assertEquals(ToolActionKind.Query, toolActionKind("device_list_apps", null))
        assertEquals(ToolActionKind.System, toolActionKind("sms", """{"action":"send"}"""))
        assertEquals(ToolActionKind.Query, toolActionKind("sms", """{"action":"read"}"""))
        assertEquals(ToolActionKind.Query, toolActionKind("calendar", """{"action":"list"}"""))
        assertEquals(ToolActionKind.System, toolActionKind("calendar", """{"action":"add"}"""))
        assertEquals(ToolActionKind.System, toolActionKind("skill", """{"action":"install"}"""))
        assertEquals(ToolActionKind.Query, toolActionKind("skill", """{"action":"search"}"""))
        assertEquals(ToolActionKind.Media, toolActionKind("image_render", null))
    }

    @Test
    fun actionSummaryParts_groupsQueryAndSystem() {
        val calls = listOf(
            call("1", "web_fetch"),
            call("2", "contacts"),
            call("3", "alarm_set"),
            call("4", "unknown_tool"),
        )
        val parts = actionSummaryParts(calls, emptyList())
        assertEquals(listOf(ToolActionKind.Query, ToolActionKind.System, ToolActionKind.Other), parts.map { it.kind })
        assertEquals(listOf(2, 1, 1), parts.map { it.count })
    }

    @Test
    fun toolActionKind_brokenArgsDoesNotThrow() {
        assertEquals(ToolActionKind.Read, toolActionKind("workspace", "{not json"))
        assertEquals(ToolActionKind.Read, toolActionKind("workspace", """{"action":123}"""))
    }


    @Test
    fun fileNameOf_extractsBasename() {
        assertEquals("App.kt", fileNameOf("src/main/App.kt"))
        assertEquals("App.kt", fileNameOf("src\\main\\App.kt"))
        assertEquals("dir", fileNameOf("src/main/dir/"))
        assertEquals("a.kt", fileNameOf("a.kt"))
        assertEquals("", fileNameOf(""))
        assertEquals("", fileNameOf("   "))
    }


    @Test
    fun parseSearchLineCount_countsNumberedRows() {
        assertEquals(3, parseSearchLineCount("1. 第一条\n2. 第二条\n3. 第三条"))
        assertNull(parseSearchLineCount("没有找到匹配内容。"))
        assertNull(parseSearchLineCount(""))
    }

    @Test
    fun parseSearchLineCount_prefersExplicitCount() {
        assertEquals(12, parseSearchLineCount("搜索「x」\n扫描 3 个文本文件；命中 12 行\n1. a\n2. b"))
        assertEquals(7, parseSearchLineCount("已搜索，找到 7 行"))
        assertEquals(5, parseSearchLineCount("Done, 5 lines found"))
    }


    @Test
    fun parseChangeStats_readsFirstLine() {
        assertEquals(3 to 1, parseChangeStats("已编辑 a.kt（+3 −1）"))
        assertEquals(0 to 0, parseChangeStats(""))
        assertEquals(0 to 0, parseChangeStats("已覆盖 file-3.kt"))
    }


    @Test
    fun actionSummaryParts_ordersByPriority() {
        val calls = listOf(
            call("1", "novel_search"),
            call("2", "read_file"),
            call("3", "edit_file"),
            call("4", "adb"),
            call("5", "read_file"),
        )
        val parts = actionSummaryParts(calls, emptyList())
        assertEquals(listOf(ToolActionKind.Edit, ToolActionKind.Read, ToolActionKind.Search, ToolActionKind.Command), parts.map { it.kind })
        assertEquals(listOf(1, 2, 1, 1), parts.map { it.count })
    }

    @Test
    fun actionSummaryParts_listsAllKinds() {
        val calls = listOf(
            call("1", "read_file"),
            call("2", "novel_search"),
            call("3", "adb"),
            call("4", "task_create"),
            call("5", "browser_open"),
            call("6", "screen_tap"),
            call("7", "generate_image"),
        )
        val parts = actionSummaryParts(calls, emptyList())
        assertEquals(7, parts.size)
        assertEquals(
            listOf(
                ToolActionKind.Read,
                ToolActionKind.Search,
                ToolActionKind.Command,
                ToolActionKind.Todo,
                ToolActionKind.Browser,
                ToolActionKind.Screen,
                ToolActionKind.Media,
            ),
            parts.map { it.kind },
        )
        assertEquals(List(7) { 1 }, parts.map { it.count })
    }

    @Test
    fun actionSummaryParts_countsEditedFiles() {
        val calls = listOf(call("1", "create_app", "{}"), call("2", "edit_file", "{}"))
        val results = listOf(
            result(
                "1",
                "create_app",
                listOf(
                    FileChangeInfo(path = "a.kt", op = "create", addedLines = 3),
                    FileChangeInfo(path = "b.kt", op = "create", addedLines = 2),
                ),
            ),
            result("2", "edit_file", listOf(FileChangeInfo(path = "c.kt", op = "edit", addedLines = 1, deletedLines = 1))),
        )
        val parts = actionSummaryParts(calls, results)
        assertEquals(1, parts.size)
        assertEquals(ToolActionKind.Edit, parts.first().kind)
        assertEquals(3, parts.first().count)
    }

    @Test
    fun actionSummaryParts_onlyOtherKinds() {
        val calls = listOf(call("1", "delegate_task", "{}"), call("2", "unknown_tool", "{}"))
        val parts = actionSummaryParts(calls, emptyList())
        assertEquals(1, parts.size)
        assertEquals(ToolActionKind.Other, parts.first().kind)
        assertEquals(2, parts.first().count)
    }

    @Test
    fun actionSummaryParts_emptyCalls() {
        val parts = actionSummaryParts(emptyList(), emptyList())
        assertTrue(parts.isEmpty())
    }


    @Test
    fun commandTextOf_pythonJoinsAndQuotesArgs() {
        assertEquals(
            "python -m pip install requests",
            commandTextOf("python", """{"args":["-m","pip","install","requests"]}"""),
        )
        assertEquals(
            "python -c \"import sys; print(1)\"",
            commandTextOf("python", """{"args":["-c","import sys; print(1)"]}"""),
        )
        assertEquals("python", commandTextOf("python", null))
    }

    @Test
    fun commandTextOf_gitAdbAndBuild() {
        assertEquals("git commit -m \"fix bug\"", commandTextOf("git", """{"action":"commit","message":"fix bug"}"""))
        assertEquals("git add src", commandTextOf("git", """{"action":"add","path":"src"}"""))
        assertEquals("adb shell pm list packages", commandTextOf("adb", """{"action":"shell","command":"pm list packages"}"""))
        assertEquals("adb install /sdcard/a.apk", commandTextOf("adb", """{"action":"install","path":"/sdcard/a.apk"}"""))
        assertEquals(
            "build_app version_name=1.2 version_code=3",
            commandTextOf("build_app", """{"version_name":"1.2","version_code":3}"""),
        )
        assertEquals("build_app", commandTextOf("build_app", null))
    }

    @Test
    fun commandTextOf_httpSingleAndBatchAndOthers() {
        assertEquals("GET https://a.com/x", commandTextOf("http_request", """{"url":"https://a.com/x"}"""))
        assertEquals(
            "POST https://a.com/p\nDELETE https://a.com/q",
            commandTextOf(
                "http_request",
                """{"requests":[{"url":"https://a.com/p","method":"post"},{"url":"https://a.com/q","method":"DELETE"}]}""",
            ),
        )
        assertEquals(
            "archive zip src -> out.zip",
            commandTextOf("archive", """{"action":"zip","source":"src","target":"out.zip"}"""),
        )
        assertEquals(
            "start_web_service serveDir /tmp/site as demo",
            commandTextOf("start_web_service", """{"action":"serveDir","dir":"/tmp/site","name":"demo"}"""),
        )
        assertNull(commandTextOf("read_file", """{"path":"a.kt"}"""))
    }
}
