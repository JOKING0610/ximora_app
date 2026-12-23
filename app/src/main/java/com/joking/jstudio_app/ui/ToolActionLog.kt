package com.joking.jstudio_app.ui

import android.content.Context
import com.joking.jstudio_app.R
import com.joking.jstudio_app.agent.ToolResultInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

enum class ToolActionKind { Read, Query, Search, Edit, Command, System, Todo, Browser, Screen, Media, Other }

data class FileChangeChipData(
    val path: String,
    val addedLines: Int = 0,
    val deletedLines: Int = 0,
) {
    val name: String get() = fileNameOf(path)
}

data class ActionTargets(
    val target: String?,
    val chips: List<FileChangeChipData>,
    val extraCount: Int,
    val foundLines: Int?,
    val addedTotal: Int = 0,
    val deletedTotal: Int = 0,
)


private val actionLogJson = Json { ignoreUnknownKeys = true; isLenient = true }


private val EDIT_TOOLS = setOf(
    "write_file", "edit_file", "delete_file", "move_file", "copy_file",
    "create_app", "create_workspace", "set_app_icon", "memory_edit",
)

private val SEARCH_TOOLS = setOf(
    "search_workspace", "search_file", "history_search",
    "skill_search", "novel_search",
)

private val COMMAND_TOOLS = setOf(
    "adb", "python", "git", "http_request", "build_app", "start_web_service", "archive",
)

private val READ_TOOLS = setOf(
    "read_file", "read_workspace_file", "list_workspace", "attachment",
)

private val QUERY_TOOLS = setOf(
    "web_fetch", "view_attachment", "view_image", "ocr_image", "scan_code", "media_probe",
    "deep_read", "file_info", "clipboard_read", "contacts", "location_get", "usage_stats",
    "media_library", "system_storage_stats", "network_diag", "pick_file", "open_file",
    "time", "screen_skill", "notification_read", "notifications_list",
    "document_inspect", "recipe_list", "device_list_apps", "map",
)

private val SYSTEM_TOOLS = setOf(
    "device_control", "notification_send", "notifications_open", "notifications_action",
    "notifications_reply", "notifications_dismiss", "notifications_open_settings",
    "alarm_set", "system_open_uri", "system_open_panel", "system_share_text",
    "system_clear_cache", "system_free_memory", "app", "call", "email",
    "clipboard_write", "clipboard_clear", "file_share", "novel_download",
    "recipe_run", "recipe_save", "recipe_remove", "skill_install",
)

private val MEDIA_TOOL_KEYS = listOf(
    "image", "video", "audio", "music", "speech", "tts", "media", "camera", "photo", "record", "voice",
)

private fun mergedToolKind(tool: String, args: JsonObject?): ToolActionKind? = when (tool) {
    "sms" -> if (actionOf(args) == "send") ToolActionKind.System else ToolActionKind.Query
    "calendar" -> if (actionOf(args) in setOf("list", "query", "read", "get")) {
        ToolActionKind.Query
    } else {
        ToolActionKind.System
    }
    "skill" -> if (actionOf(args) == "install") ToolActionKind.System else ToolActionKind.Query
    else -> null
}

fun toolActionKind(name: String, args: String?): ToolActionKind {
    val tool = name.trim().lowercase(Locale.ROOT)
    if (tool == "workspace") {
        return when (workspaceAction(objectArgs(args))) {
            "write", "edit", "delete", "move", "copy" -> ToolActionKind.Edit
            "search" -> ToolActionKind.Search
            else -> ToolActionKind.Read
        }
    }
    mergedToolKind(tool, objectArgs(args))?.let { return it }
    return when {
        tool in READ_TOOLS -> ToolActionKind.Read
        tool in QUERY_TOOLS -> ToolActionKind.Query
        tool in EDIT_TOOLS -> ToolActionKind.Edit
        tool in SEARCH_TOOLS -> ToolActionKind.Search
        tool in COMMAND_TOOLS -> ToolActionKind.Command
        tool in SYSTEM_TOOLS -> ToolActionKind.System
        tool == "task" || tool.startsWith("task_") -> ToolActionKind.Todo
        tool.startsWith("browser_") -> ToolActionKind.Browser
        tool.startsWith("device_") -> ToolActionKind.Screen
        tool.startsWith("screen_") || tool == "app_launch" || tool == "app_list" ||
            tool == "screenshot" -> ToolActionKind.Screen
        MEDIA_TOOL_KEYS.any { tool.contains(it) } -> ToolActionKind.Media
        else -> ToolActionKind.Other
    }
}


fun actionPhrase(
    context: Context,
    kind: ToolActionKind,
    args: String?,
    result: String?,
    done: Boolean,
    name: String = "",
    fileCount: Int = 0,
): String {
    val json = objectArgs(args)
    TOOL_PHRASES[name.trim().lowercase(Locale.ROOT)]?.invoke(context, json, result, done)?.let { return it }
    return when (kind) {
        ToolActionKind.Read -> readPhrase(context, name, json, result, done)

        ToolActionKind.Search -> {
            val query = searchQuery(json)
            if (query.isNullOrEmpty()) {
                genericPhrase(context, name, done)
            } else {
                context.getString(
                    if (done) R.string.chat_action_searched else R.string.chat_action_searching,
                    query,
                )
            }
        }

        ToolActionKind.Edit -> editPhrase(context, name, json, result, done, fileCount)
        ToolActionKind.Command -> context.getString(
            if (done) R.string.chat_action_ran else R.string.chat_action_running,
        )

        ToolActionKind.Query -> genericPhrase(context, name, done)
        ToolActionKind.System -> genericPhrase(context, name, done)

        ToolActionKind.Todo -> context.getString(
            if (done) R.string.chat_action_todo_done else R.string.chat_action_todo_running,
        )

        ToolActionKind.Browser -> context.getString(
            if (done) R.string.chat_action_browser_done else R.string.chat_action_browser_running,
        )

        ToolActionKind.Screen -> context.getString(
            if (done) R.string.chat_action_screen_done else R.string.chat_action_screen_running,
        )

        ToolActionKind.Media -> context.getString(
            if (done) R.string.chat_action_media_done else R.string.chat_action_media_running,
        )

        ToolActionKind.Other -> genericPhrase(context, name, done)
    }
}

private enum class EditVerb { Create, Edit, Delete, Move, Copy }

private val FILE_EDIT_TOOLS = setOf(
    "workspace", "write_file", "edit_file", "delete_file", "move_file", "copy_file",
)

internal fun isFileBatchRead(name: String, args: JsonObject?): Boolean {
    val tool = name.trim().lowercase(Locale.ROOT)
    return when (tool) {
        "read_file", "read_workspace_file" -> true
        "workspace" -> workspaceAction(args) == "read"
        "attachment" -> workspaceAction(args) !in setOf("info", "search")
        else -> false
    }
}

private fun lowerName(name: String): String = name.trim().lowercase(Locale.ROOT)

private fun readPhrase(
    context: Context,
    name: String,
    args: JsonObject?,
    result: String?,
    done: Boolean,
): String {
    val tool = lowerName(name)
    val target = pathTarget(args)
    if (tool == "list_workspace" || (tool == "workspace" && workspaceAction(args) == "list")) {
        return when {
            target.isEmpty() -> context.getString(
                if (done) R.string.chat_action_dir_default_done else R.string.chat_action_dir_default_running,
            )
            else -> context.getString(
                if (done) R.string.chat_action_dir_done else R.string.chat_action_dir_running,
                target,
            )
        }
    }
    if (target.isEmpty()) return genericPhrase(context, name, done)
    if (isFileBatchRead(name, args)) {
        if (!done) return context.getString(R.string.chat_action_file_read_running, target)
        val range = parseReadLineRange(result)?.let { " ${it.first}-${it.second}" }.orEmpty()
        return context.getString(R.string.chat_action_file_read_done, target) + range
    }
    return context.getString(
        if (done) R.string.chat_action_read_done else R.string.chat_action_read_running,
        target,
    )
}

private fun editPhrase(
    context: Context,
    name: String,
    args: JsonObject?,
    result: String?,
    done: Boolean,
    fileCount: Int,
): String {
    if (done && fileCount > 1) {
        return context.resources.getQuantityString(
            R.plurals.chat_action_edited_files,
            fileCount,
            fileCount,
        )
    }
    val target = pathTarget(args)
    if (target.isEmpty()) return genericPhrase(context, name, done)
    val fileStyle = lowerName(name) in FILE_EDIT_TOOLS
    val verb = editVerb(name, args, result)
    if (fileStyle && done && (verb == EditVerb.Move || verb == EditVerb.Copy)) {
        val dst = destinationOf(args)
        if (dst.isNotEmpty()) {
            val res = if (verb == EditVerb.Move) R.string.chat_action_file_moved_to else R.string.chat_action_file_copied_to
            return context.getString(res, target, dst)
        }
    }
    val res = when (verb) {
        EditVerb.Create -> when {
            done && fileStyle -> R.string.chat_action_file_created
            done -> R.string.chat_action_created
            fileStyle -> R.string.chat_action_file_creating
            else -> R.string.chat_action_creating
        }
        EditVerb.Delete -> when {
            done && fileStyle -> R.string.chat_action_file_deleted
            done -> R.string.chat_action_deleted
            fileStyle -> R.string.chat_action_file_deleting
            else -> R.string.chat_action_deleting
        }
        EditVerb.Move -> when {
            done && fileStyle -> R.string.chat_action_file_moved
            done -> R.string.chat_action_moved
            fileStyle -> R.string.chat_action_file_moving
            else -> R.string.chat_action_moving
        }
        EditVerb.Copy -> when {
            done && fileStyle -> R.string.chat_action_file_copied
            done -> R.string.chat_action_copied
            fileStyle -> R.string.chat_action_file_copying
            else -> R.string.chat_action_copying
        }
        EditVerb.Edit -> when {
            done && fileStyle -> R.string.chat_action_file_edit_done
            done -> R.string.chat_action_edit_done
            fileStyle -> R.string.chat_action_file_edit_running
            else -> R.string.chat_action_edit_running
        }
    }
    return context.getString(res, target)
}

private fun editVerb(name: String, args: JsonObject?, result: String?): EditVerb {
    val tool = name.trim().lowercase(Locale.ROOT)
    return when {
        tool == "workspace" -> when (workspaceAction(args)) {
            "delete" -> EditVerb.Delete
            "move" -> EditVerb.Move
            "copy" -> EditVerb.Copy
            "write" -> if (mentionsCreate(result)) EditVerb.Create else EditVerb.Edit
            else -> EditVerb.Edit
        }

        tool == "delete_file" -> EditVerb.Delete
        tool == "move_file" -> EditVerb.Move
        tool == "copy_file" -> EditVerb.Copy
        tool == "write_file" -> if (mentionsCreate(result)) EditVerb.Create else EditVerb.Edit
        tool == "create_app" || tool == "create_workspace" -> EditVerb.Create
        else -> EditVerb.Edit
    }
}

private fun mentionsCreate(result: String?): Boolean =
    result != null && (result.contains("新建") || result.contains("创建"))

private fun genericPhrase(context: Context, name: String, done: Boolean): String {
    val display = name.trim()
    if (display.isEmpty()) return context.getString(R.string.chat_action_group_fallback, 1)
    return context.getString(
        if (done) R.string.chat_action_generic_done else R.string.chat_action_generic_running,
        display,
    )
}


private typealias ToolPhrase = (context: Context, args: JsonObject?, result: String?, done: Boolean) -> String?

private fun phrase(doneRes: Int, runningRes: Int): ToolPhrase =
    { context, _, _, done -> context.getString(if (done) doneRes else runningRes) }

private fun phraseOf(
    doneRes: Int,
    runningRes: Int,
    target: (JsonObject?) -> String?,
): ToolPhrase = { context, args, _, done ->
    target(args)?.takeIf { it.isNotEmpty() }
        ?.let { context.getString(if (done) doneRes else runningRes, it) }
}

private fun phraseWithPlain(
    doneRes: Int,
    plainRes: Int,
    runningRes: Int,
    target: (JsonObject?) -> String?,
): ToolPhrase = { context, args, _, done ->
    val t = target(args)?.takeIf { it.isNotEmpty() }
    when {
        done && t != null -> context.getString(doneRes, t)
        done -> context.getString(plainRes)
        else -> context.getString(runningRes)
    }
}

private fun pathArg(args: JsonObject?): String? =
    args?.text("path", "filename", "file", "file_name", "file_path", "output")
        ?.let(::fileNameOf)?.takeIf { it.isNotEmpty() }

internal fun hostOf(args: JsonObject?): String? {
    val url = args?.text("url", "link", "uri", "target") ?: return null
    return url.trim()
        .replaceFirst(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://"), "")
        .substringBefore('/')
        .substringBefore(':')
        .removePrefix("www.")
        .takeIf { it.isNotBlank() }
}

private fun tapPoint(args: JsonObject?): String? {
    val x = args?.coordOf("x") ?: return null
    val y = args?.coordOf("y") ?: return null
    return "${x.toInt()}, ${y.toInt()}"
}

private fun JsonObject.coordOf(key: String): Float? =
    (this[key] as? JsonPrimitive)?.content?.toFloatOrNull()

private fun actionOf(args: JsonObject?): String =
    args?.text("action", "op", "operation", "mode")?.lowercase(Locale.ROOT).orEmpty()

private fun delegatePhrase(context: Context, args: JsonObject?, result: String?, done: Boolean): String {
    if (!done) return context.getString(R.string.chat_action_delegate_running)
    val count = result?.let { Regex("(?m)^【D\\d+ ").findAll(it).count() } ?: 0
    return if (count > 0) {
        context.getString(R.string.chat_action_delegate_count_done, count)
    } else {
        context.getString(R.string.chat_action_delegate_done)
    }
}

private fun skillPhrase(context: Context, args: JsonObject?, result: String?, done: Boolean): String? {
    val name = args?.text("name", "skill", "id")?.takeIf { it.isNotEmpty() }
    return when (actionOf(args)) {
        "search" -> context.getString(
            if (done) R.string.chat_action_skill_search_done else R.string.chat_action_skill_search_running,
        )
        "install" -> name?.let {
            context.getString(
                if (done) R.string.chat_action_skill_install_done else R.string.chat_action_skill_install_running,
                it,
            )
        }
        "read" -> name?.let {
            context.getString(
                if (done) R.string.chat_action_skill_read_done else R.string.chat_action_skill_read_running,
                it,
            )
        }
        else -> null
    }
}

private fun taskPhrase(context: Context, args: JsonObject?, result: String?, done: Boolean): String? {
    val (doneRes, runningRes) = when (actionOf(args)) {
        "create", "new" -> R.string.chat_action_task_created to R.string.chat_action_task_creating
        "list", "query" -> R.string.chat_action_task_listed to R.string.chat_action_task_listing
        "delete", "remove" -> R.string.chat_action_task_deleted to R.string.chat_action_task_deleting
        "run" -> R.string.chat_action_task_ran to R.string.chat_action_task_running2
        else -> R.string.chat_action_task_updated to R.string.chat_action_task_updating
    }
    return context.getString(if (done) doneRes else runningRes)
}

private fun smsPhrase(context: Context, args: JsonObject?, result: String?, done: Boolean): String? {
    val sent = actionOf(args) == "send"
    val res = when {
        done && sent -> R.string.chat_action_sms_sent_done
        done -> R.string.chat_action_sms_read_done
        sent -> R.string.chat_action_sms_sent_running
        else -> R.string.chat_action_sms_read_running
    }
    return context.getString(res)
}

private fun calendarPhrase(context: Context, args: JsonObject?, result: String?, done: Boolean): String? {
    val (doneRes, runningRes) = when (actionOf(args)) {
        "create", "add", "insert", "new" -> R.string.chat_action_calendar_added to R.string.chat_action_calendar_adding
        "list", "query", "read", "get" -> R.string.chat_action_calendar_queried to R.string.chat_action_calendar_querying
        else -> R.string.chat_action_calendar_updated to R.string.chat_action_calendar_updating
    }
    return context.getString(if (done) doneRes else runningRes)
}

private fun archivePhrase(context: Context, args: JsonObject?, result: String?, done: Boolean): String? {
    val op = actionOf(args)
    val extract = op.contains("extract") || op.contains("unzip") || op.contains("decompress")
    val res = when {
        done && extract -> R.string.chat_action_extracted
        done -> R.string.chat_action_archived
        extract -> R.string.chat_action_extracting
        else -> R.string.chat_action_archiving
    }
    return context.getString(res)
}

private fun screenKeyPhrase(context: Context, args: JsonObject?, result: String?, done: Boolean): String? {
    val key = args?.text("key", "button")?.trim()?.lowercase(Locale.ROOT) ?: return null
    if (key.isEmpty()) return null
    val label = context.getString(
        when (key) {
            "back" -> R.string.chat_key_back
            "home" -> R.string.chat_key_home
            "enter", "return" -> R.string.chat_key_enter
            "menu" -> R.string.chat_key_menu
            "recents", "overview" -> R.string.chat_key_recents
            "volume_up" -> R.string.chat_key_volume_up
            "volume_down" -> R.string.chat_key_volume_down
            "power" -> R.string.chat_key_power
            else -> return context.getString(
                if (done) R.string.chat_action_key_pressed_done else R.string.chat_action_key_pressed_running,
            )
        },
    )
    return context.getString(
        if (done) R.string.chat_action_screen_key_done else R.string.chat_action_screen_key_running,
        label,
    )
}

private val TOOL_PHRASES: Map<String, ToolPhrase> = mapOf(
    "web_fetch" to phraseOf(R.string.chat_action_fetch_page_done, R.string.chat_action_fetch_page_running, ::hostOf),
    "delegate_result" to ::delegatePhrase,

    "skill" to ::skillPhrase,
    "skill_search" to phrase(R.string.chat_action_skill_search_done, R.string.chat_action_skill_search_running),
    "skill_install" to phraseOf(
        R.string.chat_action_skill_install_done,
        R.string.chat_action_skill_install_running,
    ) { a -> a?.text("name", "skill", "id") },
    "skill_read" to phraseOf(
        R.string.chat_action_skill_read_done,
        R.string.chat_action_skill_read_running,
    ) { a -> a?.text("name", "skill", "id") },
    "task" to ::taskPhrase,

    "browser_open" to phraseOf(R.string.chat_action_page_opened, R.string.chat_action_page_opening, ::hostOf),
    "browser_read" to phrase(R.string.chat_action_page_read_done, R.string.chat_action_page_read_running),
    "browser_observe" to phrase(R.string.chat_action_page_observed_done, R.string.chat_action_page_observed_running),
    "browser_tap" to phrase(R.string.chat_action_page_tapped_done, R.string.chat_action_page_tapped_running),
    "browser_type" to phrase(R.string.chat_action_text_typed_done, R.string.chat_action_text_typed_running),
    "browser_scroll" to phrase(R.string.chat_action_page_scrolled_done, R.string.chat_action_page_scrolled_running),
    "browser_back" to phrase(R.string.chat_action_page_back_done, R.string.chat_action_page_back_running),
    "browser_screenshot" to phrase(R.string.chat_action_page_shot_done, R.string.chat_action_page_shot_running),
    "browser_record" to phrase(R.string.chat_action_page_recorded_done, R.string.chat_action_page_recorded_running),
    "browser_tabs" to phrase(R.string.chat_action_tabs_switched_done, R.string.chat_action_tabs_switched_running),
    "browser_wait_for" to phrase(R.string.chat_action_page_waited_done, R.string.chat_action_page_waited_running),
    "browser_press_key" to phrase(R.string.chat_action_key_pressed_done, R.string.chat_action_key_pressed_running),
    "browser_dialog" to phrase(R.string.chat_action_dialog_done, R.string.chat_action_dialog_running),
    "browser_download" to phraseOf(
        R.string.chat_action_file_downloaded_done,
        R.string.chat_action_file_downloaded_running,
    ) { a -> a?.text("filename", "name", "file", "url")?.let(::fileNameOf) },
    "browser_hand_to_user" to phrase(R.string.chat_action_browser_handed_done, R.string.chat_action_browser_handed_running),
    "browser_close" to phrase(R.string.chat_action_browser_closed_done, R.string.chat_action_browser_closed_running),

    "screen_read" to phrase(R.string.chat_action_screen_read_done, R.string.chat_action_screen_read_running),
    "screen_wait" to phrase(R.string.chat_action_screen_waited_done, R.string.chat_action_screen_waited_running),
    "screenshot" to phrase(R.string.chat_action_screenshot_done, R.string.chat_action_screenshot_running),
    "screen_tap" to phraseOf(R.string.chat_action_screen_tapped_done, R.string.chat_action_screen_tapped_running, ::tapPoint),
    "screen_type" to phrase(R.string.chat_action_text_typed_done, R.string.chat_action_text_typed_running),
    "screen_swipe" to phrase(R.string.chat_action_screen_swiped_done, R.string.chat_action_screen_swiped_running),
    "screen_key" to ::screenKeyPhrase,
    "screen_batch" to phraseOf(R.string.chat_action_screen_batch_done, R.string.chat_action_screen_batch_running) { a ->
        (a?.get("steps") as? JsonArray)?.size?.toString()
    },
    "app_launch" to phraseOf(
        R.string.chat_action_app_launched_done,
        R.string.chat_action_app_launched_running,
    ) { a -> a?.text("app", "package", "name", "target") },
    "app_list" to phrase(R.string.chat_action_app_listed_done, R.string.chat_action_app_listed_running),
    "notification_read" to phrase(R.string.chat_action_notif_read_done, R.string.chat_action_notif_read_running),
    "screen_skill" to phrase(R.string.chat_action_screen_skill_done, R.string.chat_action_screen_skill_running),

    "device_list_apps" to phrase(R.string.chat_action_app_listed_done, R.string.chat_action_app_listed_running),
    "device_open" to phraseWithPlain(
        R.string.chat_action_device_opened_done,
        R.string.chat_action_device_opened_plain,
        R.string.chat_action_device_opened_running,
    ) { a -> a?.text("app", "package", "name", "target") },
    "device_observe" to phrase(R.string.chat_action_device_observed_done, R.string.chat_action_device_observed_running),
    "device_action" to phrase(R.string.chat_action_device_acted_done, R.string.chat_action_device_acted_running),
    "device_batch" to phrase(R.string.chat_action_device_batch_done, R.string.chat_action_device_batch_running),
    "device_gesture" to phrase(R.string.chat_action_gesture_done, R.string.chat_action_gesture_running),
    "device_wait_for" to phrase(R.string.chat_action_device_waited_done, R.string.chat_action_device_waited_running),
    "device_close" to phrase(R.string.chat_action_device_closed_done, R.string.chat_action_device_closed_running),

    "notifications_list" to phrase(R.string.chat_action_notif_list_done, R.string.chat_action_notif_list_running),
    "notifications_open" to phrase(R.string.chat_action_notif_open_done, R.string.chat_action_notif_open_running),
    "notifications_action" to phrase(R.string.chat_action_notif_action_done, R.string.chat_action_notif_action_running),
    "notifications_reply" to phrase(R.string.chat_action_notif_reply_done, R.string.chat_action_notif_reply_running),
    "notifications_dismiss" to phrase(R.string.chat_action_notif_dismiss_done, R.string.chat_action_notif_dismiss_running),
    "notifications_open_settings" to phrase(R.string.chat_action_notif_settings_done, R.string.chat_action_notif_settings_running),

    "clipboard_read" to phrase(R.string.chat_action_clip_read_done, R.string.chat_action_clip_read_running),
    "clipboard_write" to phrase(R.string.chat_action_clip_written_done, R.string.chat_action_clip_written_running),
    "clipboard_clear" to phrase(R.string.chat_action_clip_cleared_done, R.string.chat_action_clip_cleared_running),

    "contacts" to phrase(R.string.chat_action_contacts_done, R.string.chat_action_contacts_running),
    "sms" to ::smsPhrase,
    "call" to phraseWithPlain(
        R.string.chat_action_call_done,
        R.string.chat_action_call_plain,
        R.string.chat_action_call_running,
    ) { a -> a?.text("number", "phone", "to", "contact") },
    "email" to phrase(R.string.chat_action_email_done, R.string.chat_action_email_running),
    "map" to phraseWithPlain(
        R.string.chat_action_map_done,
        R.string.chat_action_map_plain,
        R.string.chat_action_map_running,
    ) { a -> a?.text("query", "location", "keyword", "q", "destination") },

    "camera_photo" to phrase(R.string.chat_action_photo_done, R.string.chat_action_photo_running),
    "audio_record" to phrase(R.string.chat_action_audio_done, R.string.chat_action_audio_running),
    "screen_record" to phrase(R.string.chat_action_screen_rec_done, R.string.chat_action_screen_rec_running),
    "speech_recognize" to phrase(R.string.chat_action_speech_done, R.string.chat_action_speech_running),

    "calendar" to ::calendarPhrase,
    "device_control" to phrase(R.string.chat_action_device_ctrl_done, R.string.chat_action_device_ctrl_running),
    "notification_send" to phrase(R.string.chat_action_notif_sent_done, R.string.chat_action_notif_sent_running),
    "alarm_set" to phrase(R.string.chat_action_alarm_done, R.string.chat_action_alarm_running),
    "location_get" to phrase(R.string.chat_action_location_done, R.string.chat_action_location_running),
    "system_open_uri" to phraseWithPlain(
        R.string.chat_action_uri_done,
        R.string.chat_action_uri_plain,
        R.string.chat_action_uri_running,
        ::hostOf,
    ),
    "system_share_text" to phrase(R.string.chat_action_text_shared_done, R.string.chat_action_text_shared_running),
    "system_storage_stats" to phrase(R.string.chat_action_storage_done, R.string.chat_action_storage_running),
    "system_clear_cache" to phrase(R.string.chat_action_cache_done, R.string.chat_action_cache_running),
    "system_free_memory" to phrase(R.string.chat_action_memory_freed_done, R.string.chat_action_memory_freed_running),
    "network_diag" to phrase(R.string.chat_action_netdiag_done, R.string.chat_action_netdiag_running),
    "usage_stats" to phrase(R.string.chat_action_usage_done, R.string.chat_action_usage_running),
    "media_library" to phrase(R.string.chat_action_medialib_done, R.string.chat_action_medialib_running),

    "document_write" to phraseOf(R.string.chat_action_doc_written_done, R.string.chat_action_doc_written_running, ::pathArg),
    "document_inspect" to phraseOf(R.string.chat_action_doc_inspected_done, R.string.chat_action_doc_inspected_running, ::pathArg),
    "document_edit" to phraseOf(R.string.chat_action_doc_edited_done, R.string.chat_action_doc_edited_running, ::pathArg),
    "image_render" to phraseOf(R.string.chat_action_image_rendered_done, R.string.chat_action_image_rendered_running, ::pathArg),
    "file_share" to phraseOf(R.string.chat_action_file_shared_done, R.string.chat_action_file_shared_running, ::pathArg),
    "open_file" to phraseOf(R.string.chat_action_file_opened_done, R.string.chat_action_file_opened_running, ::pathArg),
    "pick_file" to phrase(R.string.chat_action_file_picked_done, R.string.chat_action_file_picked_running),
    "media_probe" to phraseOf(R.string.chat_action_media_probed_done, R.string.chat_action_media_probed_running, ::pathArg),
    "view_image" to phraseOf(R.string.chat_action_image_viewed_done, R.string.chat_action_image_viewed_running, ::pathArg),
    "ocr_image" to phrase(R.string.chat_action_ocr_done, R.string.chat_action_ocr_running),
    "scan_code" to phrase(R.string.chat_action_scan_done, R.string.chat_action_scan_running),
    "deep_read" to phraseOf(R.string.chat_action_deep_read_done, R.string.chat_action_deep_read_running, ::pathArg),
    "file_info" to phraseOf(R.string.chat_action_file_info_done, R.string.chat_action_file_info_running, ::pathArg),

    "novel_search" to phraseOf(
        R.string.chat_action_novel_searched_done,
        R.string.chat_action_novel_searched_running,
    ) { a -> a?.text("name", "title", "query", "q", "keyword") },
    "novel_download" to phraseOf(
        R.string.chat_action_novel_downloaded_done,
        R.string.chat_action_novel_downloaded_running,
    ) { a -> a?.text("name", "title", "file", "path")?.let(::fileNameOf) },

    "time" to phrase(R.string.chat_action_time_done, R.string.chat_action_time_running),
    "memory_edit" to phrase(R.string.chat_action_memory_edit_done, R.string.chat_action_memory_edit_running),
    "create_workspace" to phraseWithPlain(
        R.string.chat_action_workspace_done,
        R.string.chat_action_workspace_plain,
        R.string.chat_action_workspace_running,
    ) { a -> a?.text("name", "workspace") },

    "build_app" to phrase(R.string.chat_action_apk_done, R.string.chat_action_apk_running),
    "set_app_icon" to phrase(R.string.chat_action_icon_done, R.string.chat_action_icon_running),
    "archive" to ::archivePhrase,

    "recipe_list" to phrase(R.string.chat_action_recipe_list_done, R.string.chat_action_recipe_list_running),
    "recipe_run" to phraseOf(
        R.string.chat_action_recipe_ran_done,
        R.string.chat_action_recipe_ran_running,
    ) { a -> a?.text("name", "id", "recipe") },
    "recipe_save" to phraseOf(
        R.string.chat_action_recipe_saved_done,
        R.string.chat_action_recipe_saved_running,
    ) { a -> a?.text("name", "recipe") },
    "recipe_remove" to phraseOf(
        R.string.chat_action_recipe_removed_done,
        R.string.chat_action_recipe_removed_running,
    ) { a -> a?.text("name", "id", "recipe") },
)


fun actionTargets(context: Context, call: ToolCallDisplay, result: ToolResultInfo?): ActionTargets {
    val args = objectArgs(call.arguments)
    return when (toolActionKind(call.name, call.arguments)) {
        ToolActionKind.Edit, ToolActionKind.Read -> fileTargets(args, result)
        ToolActionKind.Query -> fileTargets(args, result)
        ToolActionKind.Search -> searchTargets(context, args, result)
        ToolActionKind.Command -> commandTargets(args)
        else -> ActionTargets(null, emptyList(), 0, null)
    }
}

private fun fileTargets(args: JsonObject?, result: ToolResultInfo?): ActionTargets {
    val changes = result?.fileChanges.orEmpty()
    if (changes.isNotEmpty()) {
        val chips = changes.map {
            FileChangeChipData(path = it.path, addedLines = it.addedLines, deletedLines = it.deletedLines)
        }
        val first = fileNameOf(changes.first().path)
        return ActionTargets(
            target = (if (first.isNotEmpty()) first else pathTarget(args)).takeIf { it.isNotEmpty() },
            chips = chips,
            extraCount = 0,
            foundLines = null,
            addedTotal = changes.sumOf { it.addedLines },
            deletedTotal = changes.sumOf { it.deletedLines },
        )
    }
    val rawPath = rawPathOf(args)
    val (added, deleted) = parseChangeStats(result?.result.orEmpty())
    val chips = if (rawPath.isNotEmpty() && (added > 0 || deleted > 0)) {
        listOf(FileChangeChipData(path = rawPath, addedLines = added, deletedLines = deleted))
    } else {
        emptyList()
    }
    return ActionTargets(
        target = fileNameOf(rawPath).takeIf { it.isNotEmpty() },
        chips = chips,
        extraCount = 0,
        foundLines = null,
        addedTotal = added,
        deletedTotal = deleted,
    )
}

private fun searchTargets(context: Context, args: JsonObject?, result: ToolResultInfo?): ActionTargets {
    val query = searchQuery(args).orEmpty()
    return ActionTargets(
        target = if (query.isEmpty()) null else quoteKeyword(context, query),
        chips = emptyList(),
        extraCount = 0,
        foundLines = parseSearchLineCount(result?.result.orEmpty()),
    )
}

private fun commandTargets(args: JsonObject?): ActionTargets {
    val command = commandOf(args)?.trim()
    if (command.isNullOrEmpty()) return ActionTargets(null, emptyList(), 0, null)
    return ActionTargets(command, emptyList(), 0, null)
}


internal data class ActionSummaryPart(val kind: ToolActionKind, val count: Int)

private val SUMMARY_ORDER = listOf(
    ToolActionKind.Edit,
    ToolActionKind.Read,
    ToolActionKind.Query,
    ToolActionKind.Search,
    ToolActionKind.Command,
    ToolActionKind.System,
    ToolActionKind.Todo,
    ToolActionKind.Browser,
    ToolActionKind.Screen,
    ToolActionKind.Media,
    ToolActionKind.Other,
)

internal fun actionSummaryParts(
    calls: List<ToolCallDisplay>,
    results: List<ToolResultInfo>,
): List<ActionSummaryPart> {
    if (calls.isEmpty()) return emptyList()
    val counts = LinkedHashMap<ToolActionKind, Int>()
    calls.forEach { call ->
        val kind = toolActionKind(call.name, call.arguments)
        val increment = if (kind == ToolActionKind.Edit) {
            results.firstOrNull { it.toolCallId == call.id }?.fileChanges?.size?.coerceAtLeast(1) ?: 1
        } else {
            1
        }
        counts[kind] = (counts[kind] ?: 0) + increment
    }
    return SUMMARY_ORDER.mapNotNull { kind ->
        counts[kind]?.takeIf { it > 0 }?.let { ActionSummaryPart(kind, it) }
    }
}

internal fun isListDirCall(call: ToolCallDisplay): Boolean {
    val tool = call.name.trim().lowercase(Locale.ROOT)
    return tool == "list_workspace" || (tool == "workspace" && workspaceAction(objectArgs(call.arguments)) == "list")
}

internal fun isSearchWorkspaceCall(call: ToolCallDisplay): Boolean =
    call.name.trim().lowercase(Locale.ROOT) == "search_workspace"

internal fun isSearchFileCall(call: ToolCallDisplay): Boolean =
    call.name.trim().lowercase(Locale.ROOT) == "search_file"

internal fun commandTextOf(name: String, args: String?): String? {
    val tool = lowerName(name)
    if (tool !in COMMAND_TOOLS) return null
    val json = objectArgs(args)
    return when (tool) {
        "python" -> {
            val list = (json?.get("args") as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            if (list.isEmpty()) "python" else "python " + list.joinToString(" ") { shellArg(it) }
        }
        "git" -> {
            val action = json?.text("action", "operation") ?: "status"
            buildString {
                append("git ").append(action)
                json?.text("path")?.let { append(' ').append(shellArg(it)) }
                if (action == "commit") json?.text("message")?.let { append(" -m ").append(shellArg(it)) }
                json?.text("commit")?.let { append(' ').append(shellArg(it)) }
            }
        }
        "adb" -> {
            val action = json?.text("action") ?: "status"
            buildString {
                append("adb ").append(action)
                json?.text("command")?.let { append(' ').append(it) }
                json?.text("path")?.let { append(' ').append(shellArg(it)) }
                json?.text("package")?.let { append(' ').append(it) }
                json?.text("key")?.let { append(' ').append(it) }
                val host = json?.text("host")
                if (host != null) {
                    append(' ').append(host)
                    (json["port"] as? JsonPrimitive)?.contentOrNull?.let { append(':').append(it) }
                }
            }
        }
        "http_request" -> httpCommandLines(json)
        "start_web_service" -> {
            val action = json?.text("action") ?: "status"
            buildString {
                append("start_web_service ").append(action)
                if (action.equals("serveDir", ignoreCase = true)) {
                    json?.text("dir")?.let { append(' ').append(shellArg(it)) }
                    json?.text("name")?.let { append(" as ").append(it) }
                }
            }
        }
        "archive" -> {
            val action = json?.text("action") ?: "list"
            buildString {
                append("archive ").append(action)
                json?.text("source", "path")?.let { append(' ').append(shellArg(it)) }
                json?.text("target")?.let { append(" -> ").append(shellArg(it)) }
            }
        }
        "build_app" -> {
            val versionName = json?.text("version_name")
            val versionCode = json?.text("version_code")
            buildString {
                append("build_app")
                if (versionName != null) append(" version_name=").append(shellArg(versionName))
                if (versionCode != null) append(" version_code=").append(versionCode)
            }
        }
        else -> json?.let { commandOf(it) } ?: tool
    }
}

private fun httpCommandLines(args: JsonObject?): String? {
    val requests = args?.get("requests") as? JsonArray
    if (requests != null) {
        val lines = requests.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val url = obj.text("url") ?: return@mapNotNull null
            val method = obj.text("method")?.uppercase(Locale.ROOT) ?: "GET"
            "$method $url"
        }
        if (lines.isNotEmpty()) return lines.joinToString("\n")
    }
    val url = args?.text("url") ?: return null
    val method = args.text("method")?.uppercase(Locale.ROOT) ?: "GET"
    return "$method $url"
}

private fun shellArg(value: String): String =
    if (value.isNotEmpty() && value.all { it.isLetterOrDigit() || it in "-_./:=@%+," }) {
        value
    } else {
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    }

internal fun listDirGroupLines(context: Context, calls: List<ToolCallDisplay>): String? {
    if (calls.isEmpty() || !calls.all(::isListDirCall)) return null
    return calls.joinToString("\n") { call ->
        val target = pathTarget(objectArgs(call.arguments))
        if (target.isEmpty()) {
            context.getString(R.string.chat_action_dir_default_done)
        } else {
            context.getString(R.string.chat_action_dir_done, target)
        }
    }
}

fun summarizeActionGroup(
    context: Context,
    calls: List<ToolCallDisplay>,
    results: List<ToolResultInfo>,
): String {
    if (calls.isEmpty()) return ""
    listDirGroupLines(context, calls)?.let { return it }
    val parts = actionSummaryParts(calls, results)
    if (parts.isEmpty()) return context.getString(R.string.chat_action_group_fallback, calls.size)
    if (parts.size == 1 && parts.first().kind == ToolActionKind.Other) {
        return context.getString(R.string.chat_action_group_fallback, parts.first().count)
    }
    val segments = parts.mapIndexed { index, part ->
        val res = if (index == 0) summaryFirstRes(part.kind) else summaryRes(part.kind)
        context.getString(res, part.count)
    }
    return segments.joinToString(segmentSeparator(context))
}

private fun summaryFirstRes(kind: ToolActionKind): Int = when (kind) {
    ToolActionKind.Edit -> R.string.chat_summary_edited_first
    ToolActionKind.Read -> R.string.chat_summary_read_first
    ToolActionKind.Query -> R.string.chat_summary_query_first
    ToolActionKind.Search -> R.string.chat_summary_search_first
    ToolActionKind.Command -> R.string.chat_summary_command_first
    ToolActionKind.System -> R.string.chat_summary_system_first
    ToolActionKind.Todo -> R.string.chat_summary_todo_first
    ToolActionKind.Browser -> R.string.chat_summary_browser_first
    ToolActionKind.Screen -> R.string.chat_summary_screen_first
    ToolActionKind.Media -> R.string.chat_summary_media_first
    ToolActionKind.Other -> R.string.chat_summary_other_first
}

private fun summaryRes(kind: ToolActionKind): Int = when (kind) {
    ToolActionKind.Edit -> R.string.chat_summary_edited
    ToolActionKind.Read -> R.string.chat_summary_read
    ToolActionKind.Query -> R.string.chat_summary_query
    ToolActionKind.Search -> R.string.chat_summary_search
    ToolActionKind.Command -> R.string.chat_summary_command
    ToolActionKind.System -> R.string.chat_summary_system
    ToolActionKind.Todo -> R.string.chat_summary_todo
    ToolActionKind.Browser -> R.string.chat_summary_browser
    ToolActionKind.Screen -> R.string.chat_summary_screen
    ToolActionKind.Media -> R.string.chat_summary_media
    ToolActionKind.Other -> R.string.chat_summary_other
}


fun formatThinkingDuration(context: Context, ms: Long?): String? {
    if (ms == null || ms < 0) return null
    return when {
        ms < 1_000L -> context.getString(R.string.chat_thinking_duration_lt_1s)
        ms < 60_000L -> context.getString(R.string.chat_thinking_duration_seconds, (ms / 1_000L).toInt())
        else -> {
            val totalSeconds = ms / 1_000L
            context.getString(
                R.string.chat_thinking_duration_minutes,
                (totalSeconds / 60L).toInt(),
                (totalSeconds % 60L).toInt(),
            )
        }
    }
}


internal fun fileNameOf(path: String): String {
    val normalized = path.trim().replace('\\', '/').trimEnd('/')
    if (normalized.isEmpty()) return ""
    return normalized.substringAfterLast('/').ifEmpty { normalized }
}

internal fun parseSearchLineCount(text: String): Int? {
    if (text.isBlank()) return null
    val explicit = FOUND_LINES_RE.find(text)
    if (explicit != null) {
        val value = explicit.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.toIntOrNull()
        if (value != null) return value
    }
    val rows = NUMBERED_RESULT_RE.findAll(text).count()
    return rows.takeIf { it > 0 }
}

internal fun parseChangeStats(text: String): Pair<Int, Int> {
    if (text.isBlank()) return 0 to 0
    val head = text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
    val added = ADDED_STAT_RE.find(head)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    val deleted = DELETED_STAT_RE.find(head)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    return added to deleted
}

internal fun parseReadLineRange(text: String?): Pair<Long, Long>? {
    if (text.isNullOrBlank()) return null
    val m = LINE_RANGE_RE.find(text.take(300)) ?: return null
    val start = m.groupValues[1].toLongOrNull() ?: return null
    val end = m.groupValues[2].toLongOrNull() ?: return null
    if (start <= 0L || end < start) return null
    return start to end
}

private val LINE_RANGE_RE = Regex("""第\s*(\d+)\s*-\s*(\d+)\s*行""")

private val FOUND_LINES_RE = Regex("""(?:找到|命中|共)\s*(\d+)\s*行|(\d+)\s+lines?\s+found""")

private val NUMBERED_RESULT_RE = Regex("""(?m)^\d+\.\s""")

private val ADDED_STAT_RE = Regex("""(?<![\w%])\+\s*(\d+)(?![\w.])""")

private val DELETED_STAT_RE = Regex("""(?<![\w.])[−–-]\s*(\d+)(?![\w.])""")


internal fun objectArgs(args: String?): JsonObject? {
    val raw = args?.trim().orEmpty()
    if (raw.isEmpty() || !raw.startsWith("{")) return null
    return runCatching { actionLogJson.parseToJsonElement(raw).jsonObject }.getOrNull()
}

private fun JsonObject.text(vararg keys: String): String? {
    for (key in keys) {
        val element = this[key] ?: continue
        val value = runCatching { element.jsonPrimitive.contentOrNull }.getOrNull()
        if (!value.isNullOrBlank()) return value.trim()
    }
    return null
}

private fun workspaceAction(args: JsonObject?): String {
    val action = args?.text("action", "op") ?: return ""
    return action.lowercase(Locale.ROOT)
}

private fun rawPathOf(args: JsonObject?): String =
    args?.text("path", "filename", "file", "file_path", "target", "to", "from", "source", "name").orEmpty()

private fun destinationOf(args: JsonObject?): String =
    args?.text("to", "target", "dest", "destination", "new_path").orEmpty()

private fun pathTarget(args: JsonObject?): String = fileNameOf(rawPathOf(args))

private fun searchQuery(args: JsonObject?): String? =
    args?.text("query", "q", "keyword", "keywords", "pattern")

private fun commandOf(args: JsonObject?): String? {
    if (args == null) return null
    args.text("command", "cmd", "shell", "script", "action")?.let { return it }
    val list = args["args"] as? JsonArray ?: return null
    return list.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .takeIf { it.isNotBlank() }
}

private fun quoteKeyword(context: Context, query: String): String =
    if (isChinese(context)) "「$query」" else "\"$query\""

private fun segmentSeparator(context: Context): String = if (isChinese(context)) "，" else ", "

private fun isChinese(context: Context): Boolean {
    val language = runCatching {
        context.resources.configuration.locales.get(0)?.language
    }.getOrNull()
    return language == null || language.startsWith("zh")
}
