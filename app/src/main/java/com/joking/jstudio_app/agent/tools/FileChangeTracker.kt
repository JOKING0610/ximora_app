package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.FileChangeInfo
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

object FileChangeTracker {

    private val FILE_TOOLS = setOf("write_file", "edit_file", "delete_file", "copy_file", "move_file", "workspace")

    private val WALK_TOOLS = setOf("create_app", "set_app_icon", "git")

    private const val MAX_SNAPSHOT_BYTES = 2 * 1024 * 1024
    private const val MAX_SNAPSHOT_LINES = 20_000
    private const val DP_CELL_LIMIT = 240_000L
    private const val CONTEXT_LINES = 3

    private const val MAX_WALK_FILES = 300
    private const val MAX_WALK_TEXT_CHARS = 4 * 1024 * 1024

    fun handles(toolName: String): Boolean = toolName in FILE_TOOLS

    fun handlesWorkspace(toolName: String): Boolean = toolName in WALK_TOOLS

    fun needsWorkspaceWalk(toolName: String, args: Map<String, Any?>): Boolean =
        toolName == "write_file" && AgentWorkspace.pickFileArg(args).isNullOrBlank()

    fun capture(toolName: String, args: Map<String, Any?>, workspace: File): Capture? {
        val effectiveName: String
        val effectiveArgs: Map<String, Any?>
        if (toolName == "workspace") {
            when ((args["action"] as? String)?.trim()?.lowercase() ?: "list") {
                "write" -> {
                    effectiveName = "write_file"
                    effectiveArgs = mapOf(
                        "filename" to argPath(args),
                        "content" to args["content"],
                        "mode" to args["mode"],
                    )
                }
                "edit" -> {
                    effectiveName = "edit_file"
                    effectiveArgs = mapOf("path" to argPath(args))
                }
                "delete" -> {
                    effectiveName = "delete_file"
                    effectiveArgs = mapOf("path" to argPath(args))
                }
                "move" -> {
                    effectiveName = "move_file"
                    effectiveArgs = mapOf("from" to argPath(args), "to" to args["to"])
                }
                else -> return null
            }
        } else {
            effectiveName = toolName
            effectiveArgs = args
        }
        val rawPath = when (effectiveName) {
            "write_file", "edit_file", "delete_file" -> AgentWorkspace.pickFileArg(effectiveArgs)
            "copy_file" -> (effectiveArgs["target"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
                ?: (effectiveArgs["source"] as? String)?.substringAfterLast('/')?.takeIf { it.isNotEmpty() }
                    ?.let { "imports/$it" }
            else -> null
        }?.trim().orEmpty()
        if (effectiveName == "move_file") return moveCapture(effectiveArgs, workspace) ?: skipCapture(effectiveArgs)
        if (rawPath.isEmpty()) return null
        val target = AgentWorkspace.resolveToolPathLenient(workspace, rawPath)?.file ?: return null
        val displayPath = displayPathOf(target, workspace, rawPath)
        val before = if (target.exists()) readSnapshot(target) else Snapshot(exists = false, text = null)
        if (before.exists && before.text == null) return null
        val op = when (effectiveName) {
            "edit_file" -> OP_EDIT
            "delete_file" -> OP_DELETE
            "copy_file" -> OP_CREATE
            else -> if ((effectiveArgs["mode"] as? String)?.trim()?.equals("append", ignoreCase = true) == true) {
                OP_APPEND
            } else {
                OP_OVERWRITE
            }
        }
        return Capture(target, displayPath, op, before)
    }

    private fun displayPathOf(target: File, workspace: File, rawPath: String): String {
        val rel = try {
            target.canonicalFile.relativeTo(workspace.canonicalFile).path.replace('\\', '/')
        } catch (e: Exception) {
            null
        }
        return rel?.takeIf { it.isNotEmpty() && it != "." && !it.startsWith("..") }
            ?: rawPath.replace('\\', '/')
    }

    private fun moveCapture(args: Map<String, Any?>, workspace: File): Capture? {
        val from = AgentWorkspace.pickArg(args, listOf("from", "from_path", "source", "src", "path")).orEmpty()
        val to = AgentWorkspace.pickArg(args, listOf("to", "to_path", "target", "dest", "destination")).orEmpty()
        if (from.isEmpty() || to.isEmpty()) return null
        val fromFile = AgentWorkspace.resolveToolPathLenient(workspace, from)?.file
            ?: AgentWorkspace.resolveIn(workspace, from)
            ?: return null
        val shownFrom = displayPathOf(fromFile, workspace, from)
        return Capture(
            fromFile,
            "$shownFrom → ${to.replace('\\', '/')}",
            OP_MOVE,
            Snapshot(exists = true, text = null),
        )
    }

    private fun skipCapture(args: Map<String, Any?>): Capture? {
        val raw = AgentWorkspace.pickArg(args, listOf("from", "from_path", "source", "src", "path")) ?: return null
        return Capture(File(raw), raw.replace('\\', '/'), OP_MOVE, Snapshot(exists = false, text = null))
    }

    class Capture internal constructor(
        private val target: File,
        private val path: String,
        private val op: String,
        private val before: Snapshot,
    ) {
        fun compute(): FileChangeInfo? {
            if (op == OP_MOVE) {
                return if (!target.exists()) FileChangeInfo(path = path, op = OP_MOVE) else null
            }
            val after = if (target.exists()) FileChangeTracker.readSnapshot(target) else Snapshot(exists = false, text = null)
            if (after.exists && after.text == null) return null
            return FileChangeTracker.diffFor(
                path = path,
                op = op,
                before = before.text.takeIf { before.exists },
                after = after.text.takeIf { after.exists },
            )
        }
    }


    private val WALK_IGNORED_DIR_NAMES = setOf(".git", ".gradle", "build", "bin")
    private val WALK_IGNORED_SUFFIXES = setOf("apk", "jar", "so", "png", "jpg", "jpeg", "webp", "gif")

    fun captureWorkspace(workspace: File): WorkspaceCapture? {
        val before = walkTextFiles(workspace)
        return WorkspaceCapture(workspace, before)
    }

    class WorkspaceCapture internal constructor(
        private val workspace: File,
        private val before: Map<String, String>,
    ) {
        fun compute(): List<FileChangeInfo> {
            val after = walkTextFiles(workspace)
            val changes = ArrayList<FileChangeInfo>()
            for ((path, text) in after) {
                val old = before[path]
                when {
                    old == null -> diffFor(path, OP_CREATE, null, text)?.let { changes += it }
                    old != text -> diffFor(path, OP_EDIT, old, text)?.let { changes += it }
                }
            }
            for ((path, old) in before) {
                if (!after.containsKey(path)) diffFor(path, OP_DELETE, old, null)?.let { changes += it }
            }
            return changes
        }
    }

    private fun walkTextFiles(workspace: File): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        var totalChars = 0L
        val iterator = workspace.walkTopDown()
            .onEnter { dir -> dir.name !in WALK_IGNORED_DIR_NAMES }
            .iterator()
        while (iterator.hasNext()) {
            if (out.size >= MAX_WALK_FILES || totalChars >= MAX_WALK_TEXT_CHARS) break
            val file = iterator.next()
            if (!file.isFile) continue
            if (file.extension.lowercase() in WALK_IGNORED_SUFFIXES) continue
            val rel = file.relativeToOrNull(workspace)?.path?.replace('\\', '/') ?: continue
            val text = readSnapshot(file).text ?: continue
            out[rel] = text
            totalChars += text.length
        }
        return out
    }

    fun diffFor(path: String, op: String, before: String?, after: String?): FileChangeInfo? {
        if (before == after) return null
        if (op != OP_DELETE && after == null) return null
        val oldLines = before?.let(::splitLines).orEmpty()
        val newLines = after?.let(::splitLines).orEmpty()
        if (oldLines.size > MAX_SNAPSHOT_LINES || newLines.size > MAX_SNAPSHOT_LINES) return null
        val ops = buildOps(oldLines, newLines)
        val added = ops.count { it.kind == '+' }
        val deleted = ops.count { it.kind == '-' }
        if (added == 0 && deleted == 0) return null
        val rendered = render(ops)
        return FileChangeInfo(
            path = path,
            op = if (op == OP_OVERWRITE && before == null) OP_CREATE else op,
            addedLines = added,
            deletedLines = deleted,
            diff = rendered,
            truncated = false,
        )
    }


    internal class Snapshot(val exists: Boolean, val text: String?)

    internal fun readSnapshot(file: File): Snapshot = try {
        if (file.length() > MAX_SNAPSHOT_BYTES) {
            Snapshot(true, null)
        } else {
            val bytes = file.readBytes()
            if (bytes.take(8000).any { it == 0.toByte() }) {
                Snapshot(true, null)
            } else {
                val text = decodeText(bytes)
                if (text.count { it == '\n' } + 1 > MAX_SNAPSHOT_LINES) Snapshot(true, null) else Snapshot(true, text)
            }
        }
    } catch (e: Exception) {
        Snapshot(true, null)
    }

    private fun decodeText(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
    } catch (e: CharacterCodingException) {
        try {
            Charset.forName("GBK").decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e2: Exception) {
            String(bytes, Charsets.ISO_8859_1)
        }
    }

    private fun splitLines(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val parts = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        return if (parts.lastOrNull() == "") parts.dropLast(1) else parts
    }


    private class LineOp(val kind: Char, val text: String)

    private fun buildOps(oldLines: List<String>, newLines: List<String>): List<LineOp> {
        var prefix = 0
        val maxPrefix = minOf(oldLines.size, newLines.size)
        while (prefix < maxPrefix && oldLines[prefix] == newLines[prefix]) prefix++
        var suffix = 0
        while (suffix < maxPrefix - prefix &&
            oldLines[oldLines.size - 1 - suffix] == newLines[newLines.size - 1 - suffix]
        ) {
            suffix++
        }
        val oldMid = oldLines.subList(prefix, oldLines.size - suffix)
        val newMid = newLines.subList(prefix, newLines.size - suffix)
        val mid = if (oldMid.size.toLong() * newMid.size > DP_CELL_LIMIT) {
            oldMid.map { LineOp('-', it) } + newMid.map { LineOp('+', it) }
        } else {
            lcsOps(oldMid, newMid)
        }
        val out = ArrayList<LineOp>(prefix + mid.size + suffix)
        for (i in 0 until prefix) out += LineOp(' ', oldLines[i])
        out += mid
        for (i in 0 until suffix) out += LineOp(' ', oldLines[oldLines.size - suffix + i])
        return out
    }

    private fun lcsOps(oldLines: List<String>, newLines: List<String>): List<LineOp> {
        val n = oldLines.size
        val m = newLines.size
        if (n == 0) return newLines.map { LineOp('+', it) }
        if (m == 0) return oldLines.map { LineOp('-', it) }
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (oldLines[i] == newLines[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }
        val out = ArrayList<LineOp>(n + m)
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                oldLines[i] == newLines[j] -> {
                    out += LineOp(' ', oldLines[i])
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    out += LineOp('-', oldLines[i])
                    i++
                }
                else -> {
                    out += LineOp('+', newLines[j])
                    j++
                }
            }
        }
        while (i < n) {
            out += LineOp('-', oldLines[i])
            i++
        }
        while (j < m) {
            out += LineOp('+', newLines[j])
            j++
        }
        return out
    }

    private fun render(ops: List<LineOp>): String {
        var oldNo = 1
        var newNo = 1
        val located = ops.map { op ->
            val line = LocatedLine(op.kind, op.text, oldNo, newNo)
            when (op.kind) {
                '-' -> oldNo++
                '+' -> newNo++
                else -> {
                    oldNo++
                    newNo++
                }
            }
            line
        }
        val changed = located.indices.filter { located[it].kind != ' ' }
        if (changed.isEmpty()) return ""

        val ranges = ArrayList<IntRange>()
        var start = (changed.first() - CONTEXT_LINES).coerceAtLeast(0)
        var end = (changed.first() + CONTEXT_LINES).coerceAtMost(located.lastIndex)
        for (idx in changed.drop(1)) {
            val s = (idx - CONTEXT_LINES).coerceAtLeast(0)
            val e = (idx + CONTEXT_LINES).coerceAtMost(located.lastIndex)
            if (s <= end + 1) {
                end = maxOf(end, e)
            } else {
                ranges += start..end
                start = s
                end = e
            }
        }
        ranges += start..end

        val out = StringBuilder()
        for (range in ranges) {
            val oldCount = range.count { located[it].kind != '+' }
            val newCount = range.count { located[it].kind != '-' }
            val oldStart = located[range.first].oldNo
            val newStart = located[range.first].newNo
            out.append("@@ -").append(oldStart).append(',').append(oldCount)
                .append(" +").append(newStart).append(',').append(newCount).append(" @@\n")
            for (i in range) {
                val line = located[i]
                out.append(line.kind).append(line.text).append('\n')
            }
        }
        return out.toString().trimEnd('\n')
    }

    private class LocatedLine(val kind: Char, val text: String, val oldNo: Int, val newNo: Int)

    private const val OP_CREATE = "create"
    private const val OP_OVERWRITE = "overwrite"
    private const val OP_APPEND = "append"
    private const val OP_EDIT = "edit"
    private const val OP_DELETE = "delete"
    private const val OP_MOVE = "move"
}
