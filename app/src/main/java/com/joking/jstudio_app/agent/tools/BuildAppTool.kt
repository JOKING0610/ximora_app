package com.joking.jstudio_app.agent.tools

import android.os.Build
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.builder.build.BuildPipeline
import com.joking.jstudio_app.builder.build.KeystoreManager
import com.joking.jstudio_app.builder.build.ReleaseSigning
import com.joking.jstudio_app.builder.build.toSigningConfig
import com.joking.jstudio_app.builder.domain.BuildProgress
import com.joking.jstudio_app.builder.domain.BuildResult
import com.joking.jstudio_app.builder.domain.BuildStep
import com.joking.jstudio_app.builder.domain.StepState
import com.joking.jstudio_app.builder.project.ProjectLayout
import com.joking.jstudio_app.builder.project.ProjectStore
import com.joking.jstudio_app.builder.toolchain.ToolchainManager
import com.joking.jstudio_app.util.FileLogger
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File

class BuildAppTool : Tool {

    override val name: String = "build_app"

    override val description: String =
        "把本对话工作区（/storage/emulated/0/ximora/workspace/{会话ID}）里 create_app 创建的应用工程" +
            "编译、打包、签名为可安装的 APK（设备端构建，耗时可能数分钟）。无需参数。" +
            "支持 Java 与 Kotlin 混编、D8 多 dex、assets/、jniLibs/<abi>/*.so、libs/*.jar 与 libs/*.aar" +
            "（AAR 的代码、资源、assets、jni 与基础清单合并）；" +
            "minSdk/targetSdk 以工程 AndroidManifest.xml 的 uses-sdk 为准（可直接编辑清单调整）。" +
            "版本号可选用 version_name（版本名，1~32 个字符、不能含换行）与 version_code（版本号整数，1~2100000000）" +
            "指定：仅修改版本信息、不改包名，会先写回 project.json 再构建，APK 文件名随之变化。" +
            "默认使用设备 debug 签名；如需 release 签名，在工作区放 signing.properties" +
            "（storeFile/storePassword/keyAlias/keyPassword，storeFile 须在工程目录内）。" +
            "成功返回 APK 在工作区的绝对路径；失败返回具体编译错误（文件/行号/信息），" +
            "请用 read_workspace_file 查看源码、edit_file/write_file 修正后重试。" +
            "成功时可能附带构建提醒（如 API 级别不兼容、缺少启动 Activity），按提醒修正后再交付。"

    override val timeoutMs: Long = 9_999_000L

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("version_name") {
                put("type", "string")
                put("description", "应用版本名（1~32 个字符，不能含换行）；省略则沿用工程现有版本名")
            }
            putJsonObject("version_code") {
                put("type", "integer")
                put("description", "应用版本号（1~2100000000 的整数）；省略则沿用工程现有版本号")
            }
        }
        putJsonArray("required") { }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val context = ctx.appContext
        val ws = AgentWorkspace.dirFor(context, ctx.sessionId)
            ?: return AgentWorkspace.MISSING_HINT
        val loaded = ProjectStore.loadFromDir(ws)
            ?: return "当前工作区没有应用工程，请先用 create_app 创建。"
        ctx.checkCancelled()

        val nameArg = args["version_name"]
        val codeArg = args["version_code"]
        val versionName = if (nameArg == null) {
            loaded.versionName
        } else {
            AppVersionArgs.parseName(nameArg) ?: return AppVersionArgs.NAME_ERROR
        }
        val versionCode = if (codeArg == null) {
            loaded.versionCode
        } else {
            AppVersionArgs.parseCode(codeArg) ?: return AppVersionArgs.CODE_ERROR
        }
        val project = if (nameArg != null || codeArg != null) {
            val updated = loaded.copy(versionName = versionName, versionCode = versionCode)
            if (!ProjectStore.writeMeta(ws, updated)) {
                return "版本信息写入 project.json 失败，请检查工作区存储是否可用后重试。"
            }
            updated
        } else {
            loaded
        }

        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val paths = ToolchainManager.resolvePaths(context, abi)
            ?: return "工具链未就绪，无法构建。请引导用户去「构建工坊」安装工具链。"

        val signing = try {
            ReleaseSigning.load(ws) ?: KeystoreManager.ensure(context).toSigningConfig()
        } catch (e: Exception) {
            return "签名配置无效：${e.message}。请修正工作区 signing.properties 后重试；不需要 release 签名时删除该文件即可使用 debug 签名。"
        }
        val pipeline = BuildPipeline(paths, signing)
        val explicitVersionName = nameArg?.let { versionName }
        val explicitVersionCode = codeArg?.let { versionCode }
        FileLogger.log(
            "build",
            "开始构建 APK：工程=${project.name}(${project.id}) 版本=${project.versionName}(${project.versionCode})",
        )
        ctx.emitProgress("开始构建「${project.name}」", 0)
        val stepTraces = LinkedHashMap<Int, StepTrace>()
        val result = pipeline.build(
            project = project,
            projectDir = ws,
            explicitVersionName = explicitVersionName,
            explicitVersionCode = explicitVersionCode,
        ) { p ->
            recordStep(stepTraces, p)
            val pct = (p.stepIndex * 100 / p.stepTotal.coerceAtLeast(1)).coerceIn(0, 100)
            if (p.message.isNotBlank() || p.state != StepState.RUNNING) {
                ctx.emitProgress(progressText(p), pct)
            }
        }
        return when (result) {
            is BuildResult.Success -> {
                val staged = result.artifact.apk
                val dest = File(ws, staged.name)
                val apk = moveArtifact(staged, dest)
                FileLogger.log("build", "构建成功：${apk.absolutePath}（${apk.length() / 1024} KB）")
                val signLabel = if (signing.isDebug) "debug" else "release"
                buildString {
                    append("构建成功（$signLabel 签名，版本 ${project.versionName} / ${project.versionCode}）。")
                    stepsSection(stepTraces)?.let { append('\n').append(it) }
                    append("\nAPK：${apk.absolutePath}（${apk.length() / 1024} KB）。")
                    append("文件已在本对话工作区中，可提示用户直接安装或到「构建工坊」查看。")
                    if (result.warnings.isNotEmpty()) {
                        append("\n构建提醒：")
                        result.warnings.take(MAX_WARNINGS).forEach { append("\n- ").append(it) }
                        if (result.warnings.size > MAX_WARNINGS) {
                            append("\n- （其余 ${result.warnings.size - MAX_WARNINGS} 条提醒省略）")
                        }
                    }
                    append("\nAPK_PATH=${apk.absolutePath}")
                }
            }

            is BuildResult.Failure -> {
                FileLogger.logError(
                    "build",
                    "构建失败${result.step?.let { "于「${stepName(it)}」步骤" } ?: ""}：" +
                        (result.errors.firstOrNull()?.let { "${it.file}:${it.line} ${it.message}" } ?: result.message) +
                        "\n管线日志尾部：\n${result.logs.takeLast(2000)}",
                    null,
                )
                buildString {
                    append("构建失败")
                    result.step?.let { append("于「${stepName(it)}」步骤") }
                    append("：\n")
                    if (result.errors.isEmpty()) {
                        append(result.message)
                    } else {
                        result.errors.take(MAX_ERRORS).forEach { e ->
                            val loc = listOfNotNull(e.file, e.line?.toString(), e.column?.toString()).joinToString(":")
                            append("- ").append(loc).append(" [").append(e.kind).append("] ").append(e.message).append('\n')
                        }
                        if (result.errors.size > MAX_ERRORS) {
                            append("（其余 ${result.errors.size - MAX_ERRORS} 处错误省略）\n")
                        }
                    }
                    stepsSection(stepTraces)?.let { append('\n').append(it).append('\n') }
                    val tailLogs = result.logs.takeLast(MAX_LOG_CHARS)
                    if (tailLogs.isNotBlank()) append("\n最近日志：\n").append(tailLogs)
                    append("\n请用 read_workspace_file 查看相关文件，用 edit_file/write_file 修正后再次 build_app。")
                }
            }

            is BuildResult.Cancelled -> {
                FileLogger.log("build", "构建已取消：工程=${project.name}(${project.id})")
                buildString {
                    append("构建已取消（运行被中止）。")
                    stepsSection(stepTraces)?.let { append('\n').append(it) }
                }
            }
        }
    }

    private data class StepTrace(
        val index: Int,
        val step: BuildStep,
        val state: StepState,
        val elapsedMs: Long = 0L,
    )

    private fun recordStep(traces: LinkedHashMap<Int, StepTrace>, p: BuildProgress) {
        if (p.message.isBlank() && p.elapsedMs <= 0L && p.state == StepState.RUNNING) return
        val prev = traces[p.stepIndex]
        val elapsed = if (p.elapsedMs > 0L) p.elapsedMs else prev?.elapsedMs ?: 0L
        traces[p.stepIndex] = StepTrace(p.stepIndex, p.step, p.state, elapsed)
    }

    private fun progressText(p: BuildProgress): String {
        val prefix = if (p.stepIndex > 0) "${p.stepIndex}/${p.stepTotal} " else ""
        val base = prefix + stepText(p.step, p.state)
        val dur = if (p.state != StepState.RUNNING && p.elapsedMs > 0L) {
            if (isZh()) "（${formatStepDuration(p.elapsedMs)}）" else " (${formatStepDuration(p.elapsedMs)})"
        } else {
            ""
        }
        return base + dur
    }

    private fun stepsSection(traces: Map<Int, StepTrace>): String? {
        if (traces.isEmpty()) return null
        val zh = isZh()
        return buildString {
            appendLine(if (zh) "构建步骤：" else "Build steps:")
            traces.values.sortedBy { it.index }.forEach { t ->
                val state = when (t.state) {
                    StepState.RUNNING -> if (zh) "进行中" else "running"
                    StepState.SUCCEEDED -> if (zh) "完成" else "done"
                    StepState.FAILED -> if (zh) "失败" else "failed"
                    StepState.SKIPPED -> if (zh) "跳过" else "skipped"
                }
                append("${t.index}. ${stepName(t.step)} · $state")
                if (t.state != StepState.RUNNING && t.elapsedMs > 0L) {
                    append(" · ").append(formatStepDuration(t.elapsedMs))
                }
                appendLine()
            }
        }.trimEnd()
    }

    private fun formatStepDuration(ms: Long): String =
        if (ms < 1000L) "${ms}ms" else String.format(java.util.Locale.US, "%.1fs", ms / 1000.0)

    private fun isZh(): Boolean =
        java.util.Locale.getDefault().language.equals("zh", ignoreCase = true)

    private fun moveArtifact(staged: File, dest: File): File {
        if (!staged.isFile) return dest.takeIf { it.isFile } ?: staged
        if (dest.isFile) dest.delete()
        if (staged.renameTo(dest)) {
            ProjectLayout.buildDir(dest.parentFile!!).deleteRecursively()
            return dest
        }
        val copied = runCatching {
            staged.copyTo(dest, overwrite = true)
            staged.delete()
        }.isSuccess
        return if (copied) {
            ProjectLayout.buildDir(dest.parentFile!!).deleteRecursively()
            dest
        } else {
            staged
        }
    }

    private fun stepText(step: BuildStep, state: StepState): String {
        val verb = when (state) {
            StepState.RUNNING -> "进行中"
            StepState.SUCCEEDED -> "完成"
            StepState.FAILED -> "失败"
            StepState.SKIPPED -> "跳过"
        }
        return "${stepName(step)}$verb"
    }

    private fun stepName(step: BuildStep): String =
        if (java.util.Locale.getDefault().language.equals("zh", ignoreCase = true)) step.labelZh else step.labelEn

    private companion object {
        const val MAX_ERRORS = 30
        const val MAX_LOG_CHARS = 4_000
        const val MAX_WARNINGS = 5
    }
}
