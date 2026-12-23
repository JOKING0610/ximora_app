package com.joking.jstudio_app.agent.tools

import android.content.Context
import android.os.Environment
import com.joking.jstudio_app.data.AppDatabase
import com.joking.jstudio_app.util.PermissionManager
import java.io.File

object AgentWorkspace {

    const val ROOT_LABEL = "ximora/workspace"

    const val MISSING_HINT = "本对话还没有工作区：优先提示用户在对话开始前选择工作区；" +
        "若用户未选择，可调用 create_workspace 创建一个并绑定（名称贴合任务即可）。"

    @Suppress("DEPRECATION")
    fun root(): File = File(Environment.getExternalStorageDirectory(), ROOT_LABEL)

    suspend fun dirFor(context: Context, sessionId: String?): File? {
        if (sessionId == null) return null
        val path = try {
            AppDatabase.getInstance(context).sessionDao().getById(sessionId)?.workspacePath
        } catch (e: Exception) {
            null
        } ?: return null
        return insideRoot(File(path))
    }

    suspend fun bind(context: Context, sessionId: String, dir: File): Boolean = try {
        AppDatabase.getInstance(context).sessionDao().setWorkspacePath(sessionId, dir.absolutePath)
        true
    } catch (e: Exception) {
        false
    }

    sealed class CreateResult {
        data class Created(val dir: File) : CreateResult()
        data class Failed(val reason: String) : CreateResult()
    }

    suspend fun create(context: Context, sessionId: String, rawName: String): CreateResult {
        val name = rawName.trim()
        if (name.isEmpty()) return CreateResult.Failed("工作区名称不能为空：请给一个如「项目笔记」「demo-app」的名称。")
        if (name.length > 60) return CreateResult.Failed("工作区名称过长（最多 60 字）。")
        if (name == "." || name == ".." || name.startsWith(".")) {
            return CreateResult.Failed("工作区名称不能以点开头（不能是 . 或 ..）。")
        }
        val badChars = name.filter { it in ILLEGAL }.toSet()
        if (badChars.isNotEmpty()) {
            return CreateResult.Failed("工作区名称含非法字符：${badChars.joinToString(" ")}；换一个不含路径分隔符与特殊字符的名称。")
        }
        if (!PermissionManager.ensureStoragePermission(context)) {
            return CreateResult.Failed("没有存储权限：请用户在系统设置里授予存储权限后重试。")
        }
        ensureNoMedia(root())
        val rootDir = root()
        if (!rootDir.isDirectory && !rootDir.mkdirs()) {
            return CreateResult.Failed("无法创建工作区根目录，多为存储权限未授予所致。")
        }
        val dir = File(rootDir, name)
        if (dir.isFile) return CreateResult.Failed("ximora/workspace 下已存在同名文件「$name」，换一个工作区名称。")
        if (!dir.isDirectory && !dir.mkdirs()) {
            return CreateResult.Failed("工作区目录创建失败，请稍后重试。")
        }
        ensureNoMedia(dir)
        if (!bind(context, sessionId, dir)) return CreateResult.Failed("工作区绑定失败，请稍后重试。")
        return CreateResult.Created(dir)
    }

    private fun ensureNoMedia(dir: File) {
        runCatching {
            if (!dir.isDirectory && !dir.mkdirs()) return@runCatching
            val marker = File(dir, ".nomedia")
            if (!marker.isFile) marker.writeText("")
        }
    }

    private fun insideRoot(dir: File): File? = try {
        val rootCanonical = root().canonicalPath
        val canonical = dir.canonicalPath
        if (canonical.startsWith(rootCanonical + File.separator) && dir.isDirectory) dir else null
    } catch (e: Exception) {
        null
    }

    fun pickFileArg(args: Map<String, Any?>): String? = pickArg(args, FILE_ARG_KEYS)

    fun pickArg(args: Map<String, Any?>, keys: List<String>): String? {
        for (key in keys) {
            val value = (args[key] as? String)?.trim()
            if (!value.isNullOrEmpty()) return value
        }
        return null
    }

    fun pickContentArg(args: Map<String, Any?>): String? {
        for (key in CONTENT_ARG_KEYS) {
            val value = args[key] as? String
            if (value != null) return value
        }
        return null
    }

    fun autoFileName(prefix: String = "未命名"): String {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault())
            .format(java.util.Date())
        return "${prefix}_$stamp.txt"
    }

    fun resolveToolPath(base: File, raw: String): File? {
        toolRelativePath(base, raw)?.let { return resolveIn(base, it) }
        var value = raw.trim().replace('\\', '/')
        if (value.startsWith("file://")) value = value.removePrefix("file://")
        if (!value.startsWith("/")) return null
        val rootPath = root().absolutePath.replace('\\', '/').trimEnd('/')
        if (value == rootPath) return null
        if (value.startsWith("$rootPath/")) {
            return resolveIn(root(), value.removePrefix("$rootPath/").trim('/'))
        }
        return null
    }

    data class ToolPath(val file: File, val adjustedFrom: String? = null)

    fun resolveToolPathLenient(base: File, raw: String): ToolPath? {
        resolveToolPath(base, raw)?.let { return ToolPath(it) }
        var value = raw.trim().replace('\\', '/')
        if (value.startsWith("file://")) value = value.removePrefix("file://")
        if (!value.startsWith("/")) return null
        val marker = "/ximora/workspace/"
        if (value.contains(marker)) {
            val rel = value.substringAfter(marker).trim('/')
            if (rel.isNotEmpty()) return resolveIn(root(), rel)?.let { ToolPath(it) }
            return null
        }
        val relative = value.substringAfterLast('/')
        if (relative.isEmpty()) return null
        val file = resolveIn(base, relative) ?: return null
        return ToolPath(file, value)
    }

    fun toolRelativePath(base: File, raw: String): String? {
        var value = raw.trim().replace('\\', '/')
        if (value.startsWith("file://")) value = value.removePrefix("file://")
        if (value.isEmpty()) return null
        if (!value.startsWith("/")) return value
        val basePath = base.absolutePath.replace('\\', '/').trimEnd('/')
        if (value == basePath) return null
        if (value.startsWith("$basePath/")) return value.removePrefix("$basePath/")
        return null
    }

    fun resolveIn(base: File, rawRel: String): File? {
        val rel = rawRel.trim().replace('\\', '/')
        if (rel.isEmpty() || rel.startsWith("/")) return null
        val segments = rel.split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.isEmpty() || segments.any { it == ".." }) return null
        var current = base
        for (seg in segments) {
            val clean = seg
                .replace("..", "")
                .map { if (it in ILLEGAL) '_' else it }
                .joinToString("")
                .trim('.', ' ')
                .take(80)
            if (clean.isEmpty()) return null
            current = File(current, clean)
        }
        return try {
            val target = current.canonicalPath
            if (target.startsWith(base.canonicalPath + File.separator)) current else null
        } catch (e: Exception) {
            null
        }
    }

    private val ILLEGAL = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

    private val FILE_ARG_KEYS = listOf("filename", "path", "file_path", "filepath", "file", "name")

    private val CONTENT_ARG_KEYS = listOf("content", "text", "data", "body")
}
