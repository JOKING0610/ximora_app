package com.joking.jstudio_app.builder.toolchain

data class ToolchainComponent(
    val name: String,
    val relativePath: String,
    val sha256: String = "",
)

data class ToolchainManifest(
    val version: String,
    val downloadUrl: String,
    val supportedAbis: List<String>,
    val components: List<ToolchainComponent>,
)

object ToolchainLayout {

    const val JAVA_BIN = "bin/java"
    const val ECJ_JAR = "libs/ecj.jar"
    const val KOTLINC_JAR = "libs/kotlin-compiler.jar"
    const val D8_JAR = "libs/d8.jar"
    const val APKSIGNER_JAR = "libs/apksigner.jar"
    const val ANDROID_JAR = "libs/android.jar"

    const val COMPOSE_COMPILER_JAR = "libs/compose-compiler.jar"
    const val COMPOSE_LIBS_DIR = "libs/compose"

    fun aapt2RelativePath(abi: String): String = "bin/$abi/aapt2"

    val REQUIRED_NAMES: List<String> =
        listOf("jre", "ecj", "kotlinc", "d8", "apksigner", "android", "aapt2")
}
