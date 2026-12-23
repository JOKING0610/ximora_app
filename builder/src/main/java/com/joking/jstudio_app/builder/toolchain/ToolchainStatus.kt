package com.joking.jstudio_app.builder.toolchain

enum class ToolchainState { NOT_INSTALLED, INSTALLING, READY, INCOMPLETE }

enum class InstallPhase { DOWNLOAD, VERIFY, EXTRACT, PREFLIGHT }

data class ToolchainStatus(
    val state: ToolchainState,
    val version: String? = null,
    val missing: List<String> = emptyList(),
    val abiMismatch: String? = null,
    val message: String = "",
    val hasCompose: Boolean = false,
    val metadata: Map<String, String> = emptyMap(),
    val transferFailed: Boolean = false,
)

data class ToolchainPaths(
    val root: java.io.File,
    val javaBin: java.io.File,
    val ecjJar: java.io.File,
    val kotlincJar: java.io.File,
    val d8Jar: java.io.File,
    val apksignerJar: java.io.File,
    val androidJar: java.io.File,
    val aapt2: java.io.File,
    val composeCompilerJar: java.io.File? = null,
    val composeLibs: List<java.io.File> = emptyList(),
    val composeAars: List<java.io.File> = emptyList(),
)
