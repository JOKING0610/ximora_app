package com.joking.jstudio_app.builder

import com.joking.jstudio_app.builder.domain.BuildArtifact
import com.joking.jstudio_app.builder.domain.BuildError
import com.joking.jstudio_app.builder.domain.BuildLanguage
import com.joking.jstudio_app.builder.domain.BuildProgress
import com.joking.jstudio_app.builder.domain.BuildProject
import com.joking.jstudio_app.builder.domain.BuildResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BuilderFacadeTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val project = BuildProject(
        id = "proj12345678",
        name = "Demo",
        packageName = "com.example.demo",
        language = BuildLanguage.JAVA,
    )

    private fun buildError() = BuildError(
        file = "src/com/example/demo/MainActivity.java",
        line = 3,
        column = 5,
        kind = "error",
        message = "cannot find symbol",
        raw = "src/...:3:5: error: cannot find symbol",
    )

    private class FakeGenerator(
        private val results: List<Map<String, String>>,
    ) : BuildCodeGenerator {
        var calls = 0
            private set
        val errorsPerCall = mutableListOf<List<BuildError>>()

        override suspend fun generate(
            project: BuildProject,
            requirement: String,
            existingFiles: Map<String, String>,
            previousErrors: List<BuildError>,
        ): Result<Map<String, String>> {
            errorsPerCall.add(previousErrors)
            val files = results.getOrElse(calls) { results.lastOrNull() ?: emptyMap() }
            calls++
            return Result.success(files)
        }
    }

    private class ScriptedExecutor(
        private val results: List<BuildResult>,
    ) : BuildExecutor {
        var calls = 0
            private set

        override suspend fun execute(
            project: BuildProject,
            projectDir: File,
            onProgress: (BuildProgress) -> Unit,
        ): BuildResult {
            val result = results[minOf(calls, results.size - 1)]
            calls++
            return result
        }
    }

    private fun successResult(): BuildResult.Success {
        val apk = temp.newFile("app.apk")
        return BuildResult.Success(BuildArtifact(apk, 1024L, "sha256"), "build logs")
    }

    @Test
    fun firstBuildSuccess_returnsSuccessWithZeroAttempts() = runBlocking {
        val generator = FakeGenerator(listOf(mapOf("AndroidManifest.xml" to "<manifest/>")))
        val executor = ScriptedExecutor(listOf(successResult()))

        val outcome = BuilderFacade(generator, executor)
            .generateAndBuild(project, temp.newFolder("proj"), "做一个待办清单")

        assertTrue(outcome is BuilderFacadeOutcome.Success)
        assertEquals(0, (outcome as BuilderFacadeOutcome.Success).attempts)
        assertEquals(1, generator.calls)
        assertEquals(1, executor.calls)
    }

    @Test
    fun repeatedFailure_stopsAtLimitAndReportsAttempts() = runBlocking {
        val generator = FakeGenerator(listOf(mapOf("src/A.java" to "class A {}")))
        val executor = ScriptedExecutor(
            listOf(BuildResult.Failure(null, listOf(buildError()), "logs", "fail")),
        )

        val outcome = BuilderFacade(generator, executor, autoFixLimit = 2)
            .generateAndBuild(project, temp.newFolder("proj"), "需求")

        assertTrue(outcome is BuilderFacadeOutcome.Failed)
        val failed = outcome as BuilderFacadeOutcome.Failed
        assertEquals(2, failed.attempts)
        assertEquals(1, failed.errors.size)
        assertEquals(3, generator.calls)
        assertEquals(3, executor.calls)
        assertTrue(generator.errorsPerCall.first().isEmpty())
        assertTrue(generator.errorsPerCall.drop(1).all { it.isNotEmpty() })
    }

    @Test
    fun failureWithoutParseableErrors_stopsImmediately() = runBlocking {
        val generator = FakeGenerator(listOf(mapOf("src/A.java" to "class A {}")))
        val executor = ScriptedExecutor(
            listOf(BuildResult.Failure(null, emptyList(), "logs", "unparseable")),
        )

        val outcome = BuilderFacade(generator, executor, autoFixLimit = 3)
            .generateAndBuild(project, temp.newFolder("proj"), "需求")

        assertTrue(outcome is BuilderFacadeOutcome.Failed)
        assertEquals(0, (outcome as BuilderFacadeOutcome.Failed).attempts)
        assertEquals(1, generator.calls)
        assertEquals(1, executor.calls)
    }

    @Test
    fun cancelledBuild_returnsCancelled() = runBlocking {
        val generator = FakeGenerator(listOf(mapOf("src/A.java" to "class A {}")))
        val executor = ScriptedExecutor(listOf(BuildResult.Cancelled))

        val outcome = BuilderFacade(generator, executor)
            .generateAndBuild(project, temp.newFolder("proj"), "需求")

        assertTrue(outcome is BuilderFacadeOutcome.Cancelled)
        assertEquals(0, (outcome as BuilderFacadeOutcome.Cancelled).attempts)
        assertEquals(1, executor.calls)
    }
}
