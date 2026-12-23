package com.joking.jstudio_app.agent.tools

import org.eclipse.jgit.api.Git
import org.eclipse.jgit.api.ResetCommand
import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.storage.file.FileRepositoryBuilder
import org.eclipse.jgit.treewalk.CanonicalTreeParser
import org.eclipse.jgit.treewalk.EmptyTreeIterator
import org.eclipse.jgit.treewalk.FileTreeIterator
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.treewalk.AbstractTreeIterator

object WorkspaceGit {

    private const val AUTHOR_NAME = "JStudio"
    private const val AUTHOR_EMAIL = "jstudio@local.device"

    private const val SHORT_LEN = 7

    private const val MAX_DIFF_CHARS = 8000

    private const val NO_REPO = "工作区还没有 git 仓库：请先调用 git（action=init）初始化。"

    fun hasRepo(dir: File): Boolean = File(dir, ".git").exists()

    private fun open(dir: File): Git? = runCatching {
        if (!hasRepo(dir)) return null
        Git(FileRepositoryBuilder().setGitDir(File(dir, ".git")).readEnvironment().findGitDir().build())
    }.getOrNull()

    fun init(dir: File): String {
        if (hasRepo(dir)) return "该工作区已经是 git 仓库，无需重复初始化。"
        return try {
            Git.init().setDirectory(dir).call()
            "git 仓库已初始化：后续文件修改可用 git（action=status/commit）跟踪与提交。"
        } catch (e: Exception) {
            "git init 失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun status(dir: File): String {
        val git = open(dir) ?: return NO_REPO
        return try {
            git.use { g ->
                val s = g.status().call()
                val branch = g.repository.branch
                if (s.isClean) {
                    return@use "分支 $branch：没有改动（工作区干净）。"
                }
                buildString {
                    appendLine("分支 $branch 的当前改动：")
                    s.added.takeIf { it.isNotEmpty() }?.let { appendLine("已暂存（新增）：${it.joinToString("、")}") }
                    s.changed.takeIf { it.isNotEmpty() }?.let { appendLine("已暂存（修改）：${it.joinToString("、")}") }
                    s.removed.takeIf { it.isNotEmpty() }?.let { appendLine("已暂存（删除）：${it.joinToString("、")}") }
                    s.modified.takeIf { it.isNotEmpty() }?.let { appendLine("未暂存（修改）：${it.joinToString("、")}") }
                    s.missing.takeIf { it.isNotEmpty() }?.let { appendLine("未暂存（缺失）：${it.joinToString("、")}") }
                    s.untracked.takeIf { it.isNotEmpty() }?.let { appendLine("未跟踪（新文件）：${it.joinToString("、")}") }
                }.trimEnd()
            }
        } catch (e: Exception) {
            "git status 失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun stage(dir: File, path: String?): String {
        val git = open(dir) ?: return NO_REPO
        return try {
            git.use { g ->
                val pattern = path?.trim().takeUnless { it.isNullOrEmpty() } ?: "."
                g.add().addFilepattern(pattern).call()
                g.add().setUpdate(true).addFilepattern(pattern).call()
                "已暂存：${if (pattern == ".") "全部改动" else pattern}。可用 git（action=commit）提交。"
            }
        } catch (e: Exception) {
            "git add 失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun unstage(dir: File, path: String?): String {
        val git = open(dir) ?: return NO_REPO
        return try {
            git.use { g ->
                val cmd = g.reset().setRef("HEAD").setMode(ResetCommand.ResetType.MIXED)
                path?.trim().takeUnless { it.isNullOrEmpty() }?.let { cmd.addPath(it) }
                cmd.call()
                "已取消暂存${path?.let { "（$it）" }.orEmpty()}，改动仍保留在工作区。"
            }
        } catch (e: Exception) {
            "git reset 失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun discard(dir: File, path: String?): String {
        val git = open(dir) ?: return NO_REPO
        return try {
            git.use { g ->
                val cmd = g.checkout().setStartPoint("HEAD")
                if (path.isNullOrBlank()) {
                    cmd.setAllPaths(true)
                } else {
                    cmd.addPath(path.trim())
                }
                cmd.call()
                "已撤回未提交修改${path?.let { "（$it）" } ?: "（全部已跟踪文件）"}，恢复到最近一次提交的状态。"
            }
        } catch (e: Exception) {
            "git restore 失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun commit(dir: File, message: String): String {
        val git = open(dir) ?: return NO_REPO
        return try {
            git.use { g ->
                g.add().addFilepattern(".").call()
                g.add().setUpdate(true).addFilepattern(".").call()
                if (g.status().call().isClean) {
                    return@use "没有需要提交的改动（工作区与最近一次提交一致）。"
                }
                val c = g.commit()
                    .setAuthor(AUTHOR_NAME, AUTHOR_EMAIL)
                    .setCommitter(AUTHOR_NAME, AUTHOR_EMAIL)
                    .setMessage(message)
                    .call()
                "已提交：${c.name.take(SHORT_LEN)}「${message.trim().take(80)}」。"
            }
        } catch (e: Exception) {
            "git commit 失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun diff(dir: File): String {
        val git = open(dir) ?: return NO_REPO
        return try {
            git.use { g ->
                val repo = g.repository
                val headTree = repo.resolve("HEAD^{tree}")
                    ?: return@use "仓库还没有任何提交：可先 git（action=commit）创建首次提交。"
                val reader = repo.newObjectReader()
                val oldIter = CanonicalTreeParser().apply { reset(reader, headTree) }
                val out = ByteArrayOutputStream()
                DiffFormatter(out).use { df ->
                    df.setRepository(repo)
                    df.scan(oldIter, FileTreeIterator(repo)).forEach { df.format(it) }
                }
                val patch = out.toString("UTF-8")
                when {
                    patch.isBlank() -> "没有未提交的改动（工作区与最近一次提交一致）。"
                    patch.length > MAX_DIFF_CHARS -> patch.take(MAX_DIFF_CHARS) + "\n…（改动内容过长已截断）"
                    else -> patch
                }
            }
        } catch (e: Exception) {
            "git diff 失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun history(dir: File, limit: Int): String {
        val git = open(dir) ?: return NO_REPO
        return try {
            git.use { g ->
                val commits = g.log().setMaxCount(limit).call().toList()
                if (commits.isEmpty()) {
                    "还没有任何提交：修改文件后用 git（action=commit）提交第一个版本。"
                } else {
                    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                    buildString {
                        append("最近 ${commits.size} 次提交（最新在前，传 commit 参数可查看某次的文件改动）：\n")
                        commits.forEach { c ->
                            append("${c.name.take(SHORT_LEN)} | ${fmt.format(Date(c.commitTime * 1000L))} | ${c.shortMessage}\n")
                        }
                    }.trimEnd()
                }
            }
        } catch (e: Exception) {
            "读取提交历史失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun show(dir: File, ref: String): String {
        val git = open(dir) ?: return NO_REPO
        return try {
            git.use { g ->
                val repo = g.repository
                val objectId = repo.resolve(ref)
                    ?: return@use "无法解析提交「$ref」：请先用 git（action=log）查看历史里的短哈希。"
                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                RevWalk(repo).use { walk ->
                    val commit = walk.parseCommit(objectId)
                    val header = buildString {
                        append("commit ${commit.name.take(SHORT_LEN)}\n")
                        append("作者：${commit.authorIdent.name} <${commit.authorIdent.emailAddress}>\n")
                        append("时间：${fmt.format(Date(commit.commitTime * 1000L))}\n\n")
                        append(commit.fullMessage.trim()).append("\n\n")
                    }
                    repo.newObjectReader().use { reader ->
                        val oldIter: AbstractTreeIterator = if (commit.parentCount > 0) {
                            val parent = walk.parseCommit(commit.getParent(0).id)
                            CanonicalTreeParser().apply { reset(reader, parent.tree) }
                        } else {
                            EmptyTreeIterator()
                        }
                        val newIter = CanonicalTreeParser().apply { reset(reader, commit.tree) }
                        val out = ByteArrayOutputStream()
                        DiffFormatter(out).use { df ->
                            df.setRepository(repo)
                            val diffs = df.scan(oldIter, newIter)
                            df.format(diffs)
                        }
                        val patch = out.toString("UTF-8")
                        val body = if (patch.isBlank()) "（该提交没有文件改动）" else patch
                        if (body.length > MAX_DIFF_CHARS) {
                            header + body.take(MAX_DIFF_CHARS) + "\n…（改动内容过长已截断）"
                        } else header + body
                    }
                }
            }
        } catch (e: Exception) {
            "找不到提交「$ref」或读取失败：${e.message ?: e.javaClass.simpleName}"
        }
    }
}
