package com.joking.jstudio_app.builder

import com.joking.jstudio_app.builder.domain.BuildArtifact
import com.joking.jstudio_app.builder.domain.BuildError
import com.joking.jstudio_app.builder.domain.BuildProgress
import com.joking.jstudio_app.builder.domain.BuildProject
import com.joking.jstudio_app.builder.domain.BuildResult
import com.joking.jstudio_app.builder.project.ProjectLayout
import com.joking.jstudio_app.core.AgentLog
import com.joking.jstudio_app.core.localizedText
import java.io.File

fun interface BuildExecutor {
    suspend fun execute(
        project: BuildProject,
        projectDir: File,
        onProgress: (BuildProgress) -> Unit,
    ): BuildResult
}

class BuilderFacade(
    private val generator: BuildCodeGenerator,
    private val executor: BuildExecutor,
    autoFixLimit: Int = 3,
) {

    private val autoFixLimit: Int = autoFixLimit.coerceIn(0, 5)

    suspend fun generateAndBuild(
        project: BuildProject,
        projectDir: File,
        requirement: String,
        onProgress: (BuildProgress) -> Unit = {},
        onFixAttempt: (attempt: Int, limit: Int) -> Unit = { _, _ -> },
        onGenerated: (Map<String, String>) -> Unit = {},
    ): BuilderFacadeOutcome {
        var attempt = 0
        var previousErrors: List<BuildError> = emptyList()
        while (true) {
            val existingFiles = readExistingFiles(projectDir)
            val generated = generator.generate(project, requirement, existingFiles, previousErrors)
                .getOrElse { return BuilderFacadeOutcome.GenerationFailed(generationMessage(it)) }
            writeGenerated(projectDir, generated)
            onGenerated(generated)

            when (val result = executor.execute(project, projectDir, onProgress)) {
                is BuildResult.Success ->
                    return BuilderFacadeOutcome.Success(result.artifact, attempt)

                is BuildResult.Cancelled ->
                    return BuilderFacadeOutcome.Cancelled(attempt)

                is BuildResult.Failure -> {
                    if (result.errors.isEmpty() || attempt >= autoFixLimit) {
                        return BuilderFacadeOutcome.Failed(
                            errors = result.errors,
                            logs = result.logs,
                            attempts = attempt,
                            message = failureMessage(result.errors, attempt),
                        )
                    }
                    previousErrors = result.errors
                    attempt++
                    AgentLog.i("builder") { "构建失败，开始第 $attempt 次自动修正" }
                    onFixAttempt(attempt, autoFixLimit)
                }
            }
        }
    }

    private fun readExistingFiles(projectDir: File): Map<String, String> =
        ProjectLayout.listFiles(projectDir).associate { file ->
            val relative = file.relativeTo(projectDir).path.replace(File.separatorChar, '/')
            relative to runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
        }

    private fun writeGenerated(projectDir: File, files: Map<String, String>) {
        files.forEach { (path, content) ->
            if (!ProjectLayout.isValidRelativePath(path)) {
                AgentLog.w("builder") { "丢弃非法生成路径：$path" }
                return@forEach
            }
            ProjectLayout.writeFile(projectDir, path, content)
        }
    }

    private fun generationMessage(error: Throwable): String {
        val detail = error.message?.trim().orEmpty()
        return if (detail.isEmpty()) {
            localizedText("代码生成失败，请重试", "Code generation failed. Please try again.")
        } else {
            localizedText("代码生成失败：$detail", "Code generation failed: $detail")
        }
    }

    private fun failureMessage(errors: List<BuildError>, attempts: Int): String =
        if (errors.isEmpty()) {
            localizedText(
                "构建失败且无法解析具体错误，已停止自动修正",
                "Build failed with no parseable errors; auto-fix stopped.",
            )
        } else {
            localizedText(
                "构建失败：经 $attempts 次自动修正后仍有 ${errors.size} 处错误",
                "Build failed: still ${errors.size} error(s) after $attempts auto-fix attempt(s).",
            )
        }
}

sealed interface BuilderFacadeOutcome {
    data class Success(val artifact: BuildArtifact, val attempts: Int) : BuilderFacadeOutcome
    data class Failed(
        val errors: List<BuildError>,
        val logs: String,
        val attempts: Int,
        val message: String,
    ) : BuilderFacadeOutcome

    data class GenerationFailed(val message: String) : BuilderFacadeOutcome
    data class Cancelled(val attempts: Int) : BuilderFacadeOutcome
}
