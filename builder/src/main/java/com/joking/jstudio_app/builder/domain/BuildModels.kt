package com.joking.jstudio_app.builder.domain

import kotlinx.serialization.Serializable

@Serializable
enum class BuildLanguage { JAVA, KOTLIN }

@Serializable
data class BuildProject(
    val id: String,
    val name: String,
    val packageName: String,
    val language: BuildLanguage,
    val minSdk: Int = 24,
    val targetSdk: Int = 34,
    val versionCode: Int = 1,
    val versionName: String = "1.0",
    val useCompose: Boolean = false,
)

enum class BuildStep(val labelZh: String, val labelEn: String) {
    RES_COMPILE("编译资源", "Compile resources"),
    RES_LINK("链接资源", "Link resources"),
    R_COMPILE("编译资源类", "Compile R class"),
    SOURCE_COMPILE("编译源码", "Compile sources"),
    DEX("生成 DEX", "Generate DEX"),
    PACKAGE("打包", "Package"),
    ALIGN("对齐", "Align"),
    SIGN("签名", "Sign"),
}

enum class StepState { RUNNING, SUCCEEDED, FAILED, SKIPPED }

data class BuildProgress(
    val step: BuildStep,
    val state: StepState,
    val message: String = "",
    val logLine: String? = null,
    val elapsedMs: Long = 0L,
    val stepIndex: Int = 0,
    val stepTotal: Int = 8,
)

data class BuildError(
    val file: String?,
    val line: Int?,
    val column: Int?,
    val kind: String,
    val message: String,
    val raw: String,
)

data class BuildArtifact(
    val apk: java.io.File,
    val sizeBytes: Long,
    val sha256: String,
)

sealed interface BuildResult {
    data class Success(
        val artifact: BuildArtifact,
        val logs: String,
        val warnings: List<String> = emptyList(),
    ) : BuildResult
    data class Failure(
        val step: BuildStep?,
        val errors: List<BuildError>,
        val logs: String,
        val message: String,
    ) : BuildResult

    data object Cancelled : BuildResult
}
