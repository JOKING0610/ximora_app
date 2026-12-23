package com.joking.jstudio_app.builder.build

import com.joking.jstudio_app.builder.domain.BuildArtifact
import com.joking.jstudio_app.builder.domain.BuildProgress
import com.joking.jstudio_app.builder.domain.BuildProject
import com.joking.jstudio_app.builder.domain.BuildResult
import com.joking.jstudio_app.builder.domain.BuildStep
import com.joking.jstudio_app.builder.domain.StepState
import com.joking.jstudio_app.builder.project.ProjectLayout
import com.joking.jstudio_app.builder.toolchain.Sha256
import com.joking.jstudio_app.builder.toolchain.ToolchainPaths
import com.joking.jstudio_app.core.localizedText
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.jar.JarOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class BuildPipeline(
    private val toolchain: ToolchainPaths,
    private val signing: SigningConfig,
    private val runner: ToolRunner = ToolRunner(),
) {

    suspend fun build(
        project: BuildProject,
        projectDir: File,
        explicitVersionName: String? = null,
        explicitVersionCode: Int? = null,
        onProgress: (BuildProgress) -> Unit = {},
    ): BuildResult {
        val buildDir = ProjectLayout.buildDir(projectDir)
        val logs = StringBuilder()
        val sources = collectSources(projectDir)
        val hasKotlin = sources.kotlin.isNotEmpty()
        val useCompose = project.useCompose && hasKotlin
        val manifest = readManifestInfo(projectDir)
        val minSdk = if (useCompose) {
            maxOf(manifest.minSdk ?: project.minSdk, COMPOSE_MIN_SDK)
        } else {
            manifest.minSdk ?: project.minSdk
        }
        val targetSdk = maxOf(manifest.targetSdk ?: project.targetSdk, minSdk)
        val versionCode = explicitVersionCode
            ?.takeIf { it >= MIN_VERSION_CODE }
            ?: manifest.versionCode ?: project.versionCode
        val versionName = explicitVersionName?.trim()?.takeIf { it.isNotEmpty() }
            ?: manifest.versionName?.takeIf { it.isNotBlank() }
            ?: project.versionName
        appendLog(
            logs,
            localizedText(
                "版本信息：versionName=$versionName versionCode=$versionCode" +
                    "（优先级：工具参数 > AndroidManifest > project.json）",
                "Version: versionName=$versionName versionCode=$versionCode" +
                    " (params > AndroidManifest > project.json)",
            ),
        )
        try {
            buildDir.mkdirs()
            val appManifest = File(projectDir, "AndroidManifest.xml")
            if (!appManifest.isFile) {
                val msg = localizedText(
                    "工程缺少 AndroidManifest.xml，无法构建。请用 create_app 重新创建工程或补回清单文件。",
                    "The project is missing AndroidManifest.xml. Recreate it with create_app or restore the manifest.",
                )
                onProgress(progress(BuildStep.RES_LINK, StepState.FAILED, 2, msg))
                return BuildResult.Failure(BuildStep.RES_LINK, emptyList(), logs.toString(), msg)
            }
            if (minSdk < MIN_SUPPORTED_SDK) {
                val msg = localizedText(
                    "minSdk=$minSdk 过低：设备端构建最低支持 API $MIN_SUPPORTED_SDK，请把 AndroidManifest.xml 的 uses-sdk 调整到 $MIN_SUPPORTED_SDK 以上。",
                    "minSdk=$minSdk is too low: device builds support API $MIN_SUPPORTED_SDK or higher. Update uses-sdk in AndroidManifest.xml.",
                )
                onProgress(progress(BuildStep.RES_LINK, StepState.FAILED, 2, msg))
                return BuildResult.Failure(BuildStep.RES_LINK, emptyList(), logs.toString(), msg)
            }
            val projectAars = try {
                AarSupport.extract(projectDir, buildDir)
            } catch (e: Exception) {
                val msg = localizedText(
                    "AAR 依赖准备失败：${e.message}",
                    "Failed to prepare AAR dependencies: ${e.message}",
                )
                onProgress(progress(BuildStep.RES_COMPILE, StepState.FAILED, 1, msg))
                return BuildResult.Failure(BuildStep.RES_COMPILE, emptyList(), logs.toString(), msg)
            }
            val composeAars = try {
                if (useCompose && toolchain.composeAars.isNotEmpty()) {
                    AarSupport.extractFiles(toolchain.composeAars, File(buildDir, "aar-compose"))
                } else {
                    emptyList()
                }
            } catch (e: Exception) {
                val msg = localizedText(
                    "Compose AAR 准备失败：${e.message}",
                    "Failed to prepare Compose AARs: ${e.message}",
                )
                onProgress(progress(BuildStep.RES_COMPILE, StepState.FAILED, 1, msg))
                return BuildResult.Failure(BuildStep.RES_COMPILE, emptyList(), logs.toString(), msg)
            }
            val aars = projectAars + composeAars
            val aarClassesJars = projectAars.mapNotNull { it.classesJar } + projectAars.flatMap { it.libJars }
            val composeAarClassesJars =
                composeAars.mapNotNull { it.classesJar } + composeAars.flatMap { it.libJars }
            val aarResZips = mutableListOf<File>()

            currentCoroutineContext().ensureActive()
            val resDir = File(projectDir, "res")
            val compiledRes = File(buildDir, "compiled_res.zip")
            if (!resDir.isDirectory) {
                reportSkipped(
                    BuildStep.RES_COMPILE, 1, onProgress,
                    localizedText("无资源目录，跳过资源编译", "No res directory, skipping resource compilation."),
                )
            } else {
                toolStep(
                    BuildStep.RES_COMPILE, 1,
                    listOf(toolchain.aapt2.path, "compile", "--dir", resDir.path, "-o", compiledRes.path),
                    projectDir, logs, onProgress,
                )?.let { return it }
            }
            aars.forEach { aar ->
                val aarRes = aar.resDir ?: return@forEach
                val out = File(aar.root, "compiled_res.zip")
                toolStep(
                    BuildStep.RES_COMPILE, 1,
                    listOf(toolchain.aapt2.path, "compile", "--dir", aarRes.path, "-o", out.path),
                    projectDir, logs, onProgress,
                    reportProgress = false,
                )?.let { return it }
                aarResZips += out
            }

            currentCoroutineContext().ensureActive()
            val unsignedApk = File(buildDir, "unsigned.apk")
            val genDir = File(buildDir, "gen")
            val manifestForLink = if (aars.any { it.manifest != null }) {
                val merged = File(buildDir, "merged/AndroidManifest.xml")
                try {
                    ManifestMerger.merge(File(projectDir, "AndroidManifest.xml"), aars, merged)
                } catch (e: Exception) {
                    val msg = localizedText(
                        "AAR 清单合并失败：${e.message}",
                        "AAR manifest merge failed: ${e.message}",
                    )
                    onProgress(progress(BuildStep.RES_LINK, StepState.FAILED, 2, msg))
                    return BuildResult.Failure(BuildStep.RES_LINK, emptyList(), logs.toString(), msg)
                }
            } else {
                File(projectDir, "AndroidManifest.xml")
            }
            val linkCommand = buildList {
                add(toolchain.aapt2.path); add("link")
                add("-o"); add(unsignedApk.path)
                add("-I"); add(toolchain.androidJar.path)
                add("--manifest"); add(manifestForLink.path)
                aarResZips.forEach { add("-R"); add(it.path) }
                if (compiledRes.isFile) { add("-R"); add(compiledRes.path) }
                aars.mapNotNull { it.packageName }.distinct().forEach {
                    add("--extra-packages"); add(it)
                }
                add("--java"); add(genDir.path)
                add("--min-sdk-version"); add(minSdk.toString())
                add("--target-sdk-version"); add(targetSdk.toString())
                add("--version-code"); add(versionCode.toString())
                add("--version-name"); add(versionName)
                add("--auto-add-overlay")
            }
            toolStep(BuildStep.RES_LINK, 2, linkCommand, projectDir, logs, onProgress)?.let { return it }

            currentCoroutineContext().ensureActive()
            val rJar = File(buildDir, "r.jar")
            val rSources = genDir.walkTopDown().filter { it.isFile && it.extension == "java" }.toList()
            if (rSources.isEmpty()) {
                reportSkipped(
                    BuildStep.R_COMPILE, 3, onProgress,
                    localizedText("无资源类，跳过 R 编译", "No resource class, skipping R compilation."),
                )
            } else {
                val rClasses = File(buildDir, "rclasses").apply { mkdirs() }
                val rCommand = buildList {
                    add(toolchain.javaBin.path)
                    addAll(javaProcessProps())
                    add("-Xmx256m")
                    add("-jar"); add(toolchain.ecjJar.path)
                    add("-bootclasspath"); add(toolchain.androidJar.path)
                    add("-d"); add(rClasses.path)
                    add("-source"); add("1.8")
                    add("-target"); add("1.8")
                    add("-nowarn"); add("-proc:none")
                    rSources.forEach { add(it.path) }
                }
                toolStep(BuildStep.R_COMPILE, 3, rCommand, projectDir, logs, onProgress)?.let { return it }
                jarDirectory(rClasses, rJar)
            }

            currentCoroutineContext().ensureActive()
            if (useCompose && (toolchain.composeCompilerJar == null || toolchain.composeLibs.isEmpty())) {
                val msg = localizedText(
                    "该工程使用 Compose，但工具链缺少 Compose 编译插件或运行期依赖（compose-compiler.jar / libs/compose），请安装含 Compose 的工具链",
                    "This project uses Compose but the toolchain lacks the compose compiler plugin or runtime libs. Install a Compose-capable toolchain.",
                )
                onProgress(progress(BuildStep.SOURCE_COMPILE, StepState.FAILED, 4, msg))
                return BuildResult.Failure(BuildStep.SOURCE_COMPILE, emptyList(), logs.toString(), msg)
            }
            val classesDir = File(buildDir, "classes").apply { mkdirs() }
            val javaSources = compiledJavaSources(projectDir, sources.java)
            if (sources.kotlin.isEmpty() && javaSources.isEmpty() && aarClassesJars.isEmpty()) {
                val msg = localizedText(
                    "工程没有可编译的源码（src/ 下没有 .java/.kt，libs/ 下也没有 AAR），无法生成 APK。请补全源码后重试。",
                    "The project has no compilable sources (no .java/.kt under src/ and no AAR in libs/). Add sources and retry.",
                )
                onProgress(progress(BuildStep.SOURCE_COMPILE, StepState.FAILED, 4, msg))
                return BuildResult.Failure(BuildStep.SOURCE_COMPILE, emptyList(), logs.toString(), msg)
            }
            val composeClasspath = if (useCompose) {
                val missing = ComposeSupport.missingAndroidRuntime(toolchain.composeLibs, toolchain.composeAars)
                if (missing.isNotEmpty()) {
                    val msg = localizedText(
                        "工具链的 Compose 组件缺少 Android 运行库（缺 ${missing.joinToString()}），无法构建可运行的 Compose 应用。请更新含 Android 版 Compose 的工具链。",
                        "The toolchain Compose component is not the Android runtime (missing ${missing.joinToString()}). Install a toolchain with Android Compose libs.",
                    )
                    onProgress(progress(BuildStep.SOURCE_COMPILE, StepState.FAILED, 4, msg))
                    return BuildResult.Failure(BuildStep.SOURCE_COMPILE, emptyList(), logs.toString(), msg)
                }
                ComposeSupport.mergeLibs(
                    toolchain.composeLibs + composeAarClassesJars,
                    File(buildDir, "compose-libs.jar"),
                )?.let { listOf(it) }.orEmpty()
            } else {
                emptyList()
            }
            if (hasKotlin) {
                val kotlinSources = sources.kotlin + sources.java
                val kotlinSuffix = if (javaSources.isNotEmpty()) {
                    localizedText("（Kotlin）", " (Kotlin)")
                } else {
                    ""
                }
                val compileCommand = kotlinCompileCommand(
                    projectDir = projectDir,
                    classesDir = classesDir,
                    sources = kotlinSources,
                    rJar = rJar.takeIf { it.isFile },
                    useCompose = useCompose,
                    composeClasspath = composeClasspath,
                    extraClasspath = aarClassesJars,
                )
                toolStep(
                    BuildStep.SOURCE_COMPILE, 4, compileCommand, projectDir, logs, onProgress,
                    labelSuffix = kotlinSuffix,
                )?.let { return it }
                if (javaSources.isNotEmpty()) {
                    val javaCommand = javaCompileCommand(
                        projectDir = projectDir,
                        classesDir = classesDir,
                        sources = javaSources,
                        rJar = rJar.takeIf { it.isFile },
                        extraClasspath = aarClassesJars + composeClasspath,
                    )
                    toolStep(
                        BuildStep.SOURCE_COMPILE, 4, javaCommand, projectDir, logs, onProgress,
                        reportProgress = false,
                        labelSuffix = localizedText("（Java）", " (Java)"),
                    )?.let { return it }
                }
            } else if (javaSources.isEmpty()) {
                reportSkipped(
                    BuildStep.SOURCE_COMPILE, 4, onProgress,
                    localizedText("无源码，跳过源码编译", "No sources, skipping source compilation."),
                )
            } else {
                val compileCommand = javaCompileCommand(
                    projectDir = projectDir,
                    classesDir = classesDir,
                    sources = javaSources,
                    rJar = rJar.takeIf { it.isFile },
                    extraClasspath = aarClassesJars,
                )
                toolStep(BuildStep.SOURCE_COMPILE, 4, compileCommand, projectDir, logs, onProgress)?.let { return it }
            }

            currentCoroutineContext().ensureActive()
            val dexOut = File(buildDir, "dexout").apply { mkdirs() }
            val classesJar = File(buildDir, "classes.jar")
            jarDirectory(classesDir, classesJar)
            val dexCommand = buildList {
                add(toolchain.javaBin.path)
                addAll(javaProcessProps())
                add("-Xmx512m")
                add("-cp"); add(toolchain.d8Jar.path)
                add("com.android.tools.r8.D8")
                add("--min-api"); add(minSdk.toString())
                add("--lib"); add(toolchain.androidJar.path)
                add("--output"); add(dexOut.path)
                add(classesJar.path)
                if (rJar.isFile) add(rJar.path)
                if (hasKotlin) {
                    kotlinStdlib()?.let { add(it.path) }
                }
                projectLibJars(projectDir).forEach { add(it.path) }
                aarClassesJars.forEach { add(it.path) }
                if (useCompose) {
                    composeClasspath.forEach { add(it.path) }
                }
            }
            toolStep(BuildStep.DEX, 5, dexCommand, projectDir, logs, onProgress)?.let { return it }

            currentCoroutineContext().ensureActive()
            val unalignedApk = File(buildDir, "unaligned.apk")
            val dexFiles = dexOut.listFiles { f ->
                f.isFile && DEX_FILE_NAME.matches(f.name)
            }?.sortedBy { it.name }.orEmpty()
            if (dexFiles.none { it.name == ApkPackager.CLASSES_DEX }) {
                val msg = localizedText("D8 未产出 classes.dex", "D8 did not produce classes.dex.")
                onProgress(progress(BuildStep.PACKAGE, StepState.FAILED, 6, msg))
                return BuildResult.Failure(BuildStep.PACKAGE, emptyList(), logs.toString(), msg)
            }
            val nativeLibs = (projectNativeLibs(projectDir) + aars.flatMap { it.nativeLibs })
                .distinctBy { it.entryName }
            val assetRoots = buildList {
                File(projectDir, "assets").takeIf { it.isDirectory }?.let { add(it) }
                aars.mapNotNull { it.assetsDir }.forEach { add(it) }
            }
            onProgress(progress(BuildStep.PACKAGE, StepState.RUNNING, 6, startMessage(BuildStep.PACKAGE)))
            val packageStart = System.currentTimeMillis()
            try {
                ApkPackager.packageApk(
                    unsignedApk = unsignedApk,
                    dexFiles = dexFiles,
                    assetRoots = assetRoots,
                    nativeLibs = nativeLibs,
                    output = unalignedApk,
                )
            } catch (e: Exception) {
                val msg = localizedText("打包失败：${e.message}", "Packaging failed: ${e.message}")
                onProgress(progress(BuildStep.PACKAGE, StepState.FAILED, 6, msg, System.currentTimeMillis() - packageStart))
                return BuildResult.Failure(BuildStep.PACKAGE, emptyList(), logs.toString(), msg)
            }
            onProgress(
                progress(
                    BuildStep.PACKAGE, StepState.SUCCEEDED, 6, doneMessage(BuildStep.PACKAGE),
                    System.currentTimeMillis() - packageStart,
                ),
            )

            currentCoroutineContext().ensureActive()
            val zipalign = File(toolchain.root, "bin/zipalign")
            val alignedApk = File(buildDir, "aligned.apk")
            val signInput: File
            if (zipalign.isFile) {
                toolStep(
                    BuildStep.ALIGN, 7,
                    listOf(zipalign.path, "-f", "4", unalignedApk.path, alignedApk.path),
                    projectDir, logs, onProgress,
                )?.let { return it }
                signInput = alignedApk
            } else {
                val alignStart = System.currentTimeMillis()
                onProgress(progress(BuildStep.ALIGN, StepState.RUNNING, 7, startMessage(BuildStep.ALIGN)))
                ZipAligner.align(unalignedApk, alignedApk)
                onProgress(
                    progress(
                        BuildStep.ALIGN, StepState.SUCCEEDED, 7,
                        doneMessage(BuildStep.ALIGN) + "（JVM 兜底）",
                        System.currentTimeMillis() - alignStart,
                    ),
                )
                signInput = alignedApk
            }

            currentCoroutineContext().ensureActive()
            val artifactName = "${project.packageName}-${versionCode}-${if (signing.isDebug) "debug" else "release"}.apk"
            val artifactFile = File(buildDir, artifactName)
            val signCommand = buildList {
                add(toolchain.javaBin.path)
                addAll(javaProcessProps())
                add("-Xmx256m")
                add("-jar"); add(toolchain.apksignerJar.path)
                add("sign")
                add("--ks"); add(signing.file.path)
                add("--ks-pass"); add("pass:${signing.storePassword}")
                add("--key-pass"); add("pass:${signing.keyPassword}")
                add("--ks-key-alias"); add(signing.keyAlias)
                add("--out"); add(artifactFile.path)
                add(signInput.path)
            }
            toolStep(BuildStep.SIGN, 8, signCommand, projectDir, logs, onProgress)?.let { return it }

            if (!artifactFile.isFile) {
                val msg = localizedText("签名未产出 APK", "Signing did not produce an APK.")
                onProgress(progress(BuildStep.SIGN, StepState.FAILED, 8, msg))
                return BuildResult.Failure(BuildStep.SIGN, emptyList(), logs.toString(), msg)
            }
            val artifact = BuildArtifact(artifactFile, artifactFile.length(), Sha256.hexOf(artifactFile))
            val verifyMsg = verifyArtifact(artifactFile, hasKotlin)
            if (verifyMsg != null) {
                onProgress(progress(BuildStep.SIGN, StepState.FAILED, 8, verifyMsg))
                return BuildResult.Failure(BuildStep.SIGN, emptyList(), logs.toString(), verifyMsg)
            }
            return BuildResult.Success(
                artifact = artifact,
                logs = logs.toString(),
                warnings = BuildWarnings.collect(
                    sources = sources.kotlin + javaSources,
                    minSdk = minSdk,
                    manifest = manifestForLink,
                ),
            )
        } catch (e: CancellationException) {
            return BuildResult.Cancelled
        } finally {
            cleanup(buildDir)
        }
    }

    private suspend fun toolStep(
        step: BuildStep,
        index: Int,
        command: List<String>,
        workingDir: File,
        logs: StringBuilder,
        onProgress: (BuildProgress) -> Unit,
        reportProgress: Boolean = true,
        labelSuffix: String = "",
    ): BuildResult? {
        if (reportProgress) {
            onProgress(progress(step, StepState.RUNNING, index, startMessage(step) + labelSuffix))
        }
        val start = System.currentTimeMillis()
        val tmpDir = File(toolchain.root, "tmp").apply { mkdirs() }
        var lastEmit = 0L
        val result = runner.run(
            command = command,
            workingDir = workingDir,
            env = mapOf("TMPDIR" to tmpDir.path),
            onLine = { line ->
                val now = System.currentTimeMillis()
                if (now - lastEmit >= PROGRESS_THROTTLE_MS) {
                    lastEmit = now
                    onProgress(progress(step, StepState.RUNNING, index, "", logLine = truncate(line)))
                }
            },
        )
        appendLog(logs, result.stdout)
        appendLog(logs, result.stderr)
        val elapsed = System.currentTimeMillis() - start
        if (result.cancelled) return BuildResult.Cancelled
        if (result.exitCode != 0 || result.timedOut) {
            val errors = BuildErrorParser.parse(result.stderr + "\n" + result.stdout)
            val msg = failureMessage(step, result.timedOut) + labelSuffix
            onProgress(progress(step, StepState.FAILED, index, msg, elapsed))
            return BuildResult.Failure(step, errors, logs.toString(), msg)
        }
        if (reportProgress) {
            onProgress(progress(step, StepState.SUCCEEDED, index, doneMessage(step) + labelSuffix, elapsed))
        }
        return null
    }

    private fun reportSkipped(
        step: BuildStep,
        index: Int,
        onProgress: (BuildProgress) -> Unit,
        message: String,
    ) {
        onProgress(progress(step, StepState.SKIPPED, index, message))
    }

    private fun progress(
        step: BuildStep,
        state: StepState,
        index: Int,
        message: String,
        elapsedMs: Long = 0L,
        logLine: String? = null,
    ) = BuildProgress(step, state, message, logLine, elapsedMs, index, TOTAL_STEPS)

    private data class SourceSet(val kotlin: List<File>, val java: List<File>)

    private fun collectSources(projectDir: File): SourceSet {
        val kotlin = mutableListOf<File>()
        val java = mutableListOf<File>()
        fun collect(root: File) {
            if (!root.isDirectory) return
            root.walkTopDown().filter { it.isFile }.forEach { f ->
                when (f.extension) {
                    "kt" -> kotlin += f
                    "java" -> java += f
                }
            }
        }
        collect(File(projectDir, "src"))
        collect(File(projectDir, "gen"))
        return SourceSet(kotlin.sortedBy { it.path }, java.sortedBy { it.path })
    }

    private fun compiledJavaSources(projectDir: File, sources: List<File>): List<File> {
        val genPrefix = File(projectDir, "gen").canonicalPath + File.separator
        return sources.filterNot { it.canonicalPath.startsWith(genPrefix) }
    }

    private fun javaCompileCommand(
        projectDir: File,
        classesDir: File,
        sources: List<File>,
        rJar: File? = null,
        extraClasspath: List<File> = emptyList(),
    ): List<String> = buildList {
        add(toolchain.javaBin.path)
        addAll(javaProcessProps())
        add("-Xmx512m")
        add("-jar"); add(toolchain.ecjJar.path)
        add("-bootclasspath"); add(toolchain.androidJar.path)
        add("-d"); add(classesDir.path)
        val javaCp = buildList {
            add(classesDir)
            rJar?.let { add(it) }
            addAll(extraClasspath)
            addAll(projectLibJars(projectDir))
        }
        if (javaCp.isNotEmpty()) {
            add("-cp"); add(javaCp.joinToString(File.pathSeparator) { it.path })
        }
        add("-source"); add("1.8")
        add("-target"); add("1.8")
        add("-nowarn"); add("-proc:none")
        sources.forEach { add(it.path) }
    }

    private fun kotlinCompileCommand(
        projectDir: File,
        classesDir: File,
        sources: List<File>,
        rJar: File? = null,
        useCompose: Boolean,
        composeClasspath: List<File> = emptyList(),
        extraClasspath: List<File> = emptyList(),
    ): List<String> = buildList {
        val stdlib = kotlinStdlib()
        val classpath = buildList {
            add(toolchain.androidJar.path)
            rJar?.let { add(it.path) }
            stdlib?.let { add(it.path) }
            if (useCompose) composeClasspath.forEach { add(it.path) }
            extraClasspath.forEach { add(it.path) }
            addAll(projectLibJars(projectDir))
        }.joinToString(File.pathSeparator)
        val kotlincClasspath = buildList {
            add(toolchain.kotlincJar.path)
            KOTLINC_RUNTIME_JARS.map { File(toolchain.root, "libs/$it") }
                .filter { it.isFile }
                .forEach { add(it.path) }
        }.joinToString(File.pathSeparator)
        add(toolchain.javaBin.path)
        addAll(javaProcessProps())
        add("-Xmx768m")
        add("-cp"); add(kotlincClasspath)
        add("org.jetbrains.kotlin.cli.jvm.K2JVMCompiler")
        add("-d"); add(classesDir.path)
        add("-classpath"); add(classpath)
        add("-jvm-target"); add("11")
        add("-no-stdlib")
        add("-Xlambdas=class"); add("-Xsam-conversions=class")
        add("-no-reflect"); add("-nowarn")
        if (useCompose) {
            toolchain.composeCompilerJar?.let {
                add("-Xplugin"); add(it.path)
            }
        }
        sources.forEach { add(it.path) }
    }

    private fun kotlinStdlib(): File? =
        File(toolchain.root, "libs/kotlin-stdlib.jar").takeIf { it.isFile }

    private fun jarDirectory(dir: File, outJar: File) {
        if (outJar.exists()) outJar.delete()
        JarOutputStream(FileOutputStream(outJar)).use { out ->
            dir.walkTopDown().filter { it.isFile }.forEach { f ->
                val name = f.relativeTo(dir).path.replace(File.separatorChar, '/')
                out.putNextEntry(ZipEntry(name))
                f.inputStream().use { it.copyTo(out) }
                out.closeEntry()
            }
        }
    }

    private fun javaProcessProps(): List<String> {
        val tmp = File(toolchain.root, "tmp").apply { mkdirs() }
        return listOf(
            "-Djava.io.tmpdir=${tmp.path}",
            "-Djansi.passthrough=true",
            "-DnoColor=true",
        )
    }

    private fun projectLibJars(projectDir: File): List<File> {
        val dir = File(projectDir, "libs")
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles { f -> f.isFile && f.extension == "jar" }
            ?.sortedBy { it.path }
            ?: emptyList()
    }

    private fun projectNativeLibs(projectDir: File): List<ApkPackager.NativeLib> {
        val root = File(projectDir, "jniLibs")
        if (!root.isDirectory) return emptyList()
        val libs = LinkedHashMap<String, ApkPackager.NativeLib>()
        root.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }?.forEach { abiDir ->
            abiDir.listFiles { f -> f.isFile && f.extension == "so" }
                ?.sortedBy { it.name }
                ?.forEach { so ->
                    val entry = "lib/${abiDir.name}/${so.name}"
                    libs.putIfAbsent(entry, ApkPackager.NativeLib(entry, so))
                }
        }
        return libs.values.toList()
    }

    private data class ManifestInfo(
        val versionCode: Int? = null,
        val versionName: String? = null,
        val minSdk: Int? = null,
        val targetSdk: Int? = null,
    )

    private fun readManifestInfo(projectDir: File): ManifestInfo {
        val manifest = File(projectDir, "AndroidManifest.xml")
        if (!manifest.isFile) return ManifestInfo()
        return try {
            val parser = Xml.newPullParser().apply { setInput(manifest.inputStream(), null) }
            var info = ManifestInfo()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "manifest" -> info = info.copy(
                            versionCode = parser.getAttributeValue(ANDROID_NS, "versionCode")
                                ?.toIntOrNull() ?: info.versionCode,
                            versionName = parser.getAttributeValue(ANDROID_NS, "versionName")
                                ?: info.versionName,
                        )
                        "uses-sdk" -> info = info.copy(
                            minSdk = parser.getAttributeValue(ANDROID_NS, "minSdkVersion")
                                ?.toIntOrNull() ?: info.minSdk,
                            targetSdk = parser.getAttributeValue(ANDROID_NS, "targetSdkVersion")
                                ?.toIntOrNull() ?: info.targetSdk,
                        )
                    }
                }
                event = parser.next()
            }
            info
        } catch (e: Exception) {
            ManifestInfo()
        }
    }

    private fun cleanup(buildDir: File) {
        File(buildDir, "classes").deleteRecursively()
        File(buildDir, "gen").deleteRecursively()
        File(buildDir, "rclasses").deleteRecursively()
        File(buildDir, "dexout").deleteRecursively()
        File(buildDir, "aar").deleteRecursively()
        File(buildDir, "merged").deleteRecursively()
        File(buildDir, "compiled_res.zip").delete()
        File(buildDir, "compose-libs.jar").delete()
        File(buildDir, "r.jar").delete()
        File(buildDir, "unsigned.apk").delete()
        File(buildDir, "unaligned.apk").delete()
        File(buildDir, "aligned.apk").delete()
    }

    private fun verifyArtifact(apk: File, kotlinBackend: Boolean): String? {
        val arscErr = ZipAligner.misalignment(apk, "resources.arsc")
        if (arscErr != null) return localizedText(
            "成品复验失败：$arscErr（targetSdk>=30 装机将被拒）",
            "Artifact check failed: $arscErr (targetSdk>=30 install will be rejected).",
        )
        val bytes = apk.readBytes()
        if (!ZipAligner.bytesContains(bytes, "APK Sig Block 42".toByteArray())) {
            return localizedText(
                "成品复验失败：缺少 v2 签名块",
                "Artifact check failed: missing v2 signing block.",
            )
        }
        if (kotlinBackend) {
            val dexBytes = ArrayList<ByteArray>()
            try {
                ZipInputStream(FileInputStream(apk)).use { zin ->
                    var ze = zin.nextEntry
                    while (ze != null) {
                        if (ze.name.endsWith(".dex")) {
                            val buf = ByteArrayOutputStream()
                            zin.copyTo(buf)
                            dexBytes.add(buf.toByteArray())
                        }
                        zin.closeEntry()
                        ze = zin.nextEntry
                    }
                }
            } catch (e: Exception) {
                return localizedText(
                    "成品复验失败：读取 dex 失败（${e.message}）",
                    "Artifact check failed: cannot read dex (${e.message}).",
                )
            }
            if (dexBytes.isEmpty()) {
                return localizedText(
                    "成品复验失败：APK 中未找到 dex",
                    "Artifact check failed: no dex entries in APK.",
                )
            }
            val marker = "Lkotlin/jvm/internal/Intrinsics;".toByteArray()
            if (dexBytes.none { d -> ZipAligner.bytesContains(d, marker) }) {
                return localizedText(
                    "成品复验失败：dex 中未见 kotlin-stdlib（装机即闪退）",
                    "Artifact check failed: kotlin-stdlib not found in dex (runtime crash expected).",
                )
            }
        }
        return null
    }

    private fun appendLog(logs: StringBuilder, text: String) {
        if (text.isEmpty() || logs.length >= MAX_LOGS) return
        val remaining = MAX_LOGS - logs.length
        if (text.length <= remaining) {
            logs.append(text)
        } else {
            logs.append(text.subSequence(0, remaining))
        }
        if (logs.isNotEmpty() && logs.last() != '\n') logs.append('\n')
    }

    private fun truncate(line: String): String =
        if (line.length <= MAX_LINE) line else line.substring(0, MAX_LINE) + "…"

    private fun startMessage(step: BuildStep): String =
        localizedText("正在${step.labelZh}", "Running: ${step.labelEn}")

    private fun doneMessage(step: BuildStep): String =
        localizedText("${step.labelZh}完成", "${step.labelEn} done.")

    private fun failureMessage(step: BuildStep, timedOut: Boolean): String =
        if (timedOut) {
            localizedText("${step.labelZh}超时", "${step.labelEn} timed out.")
        } else {
            localizedText("${step.labelZh}失败", "${step.labelEn} failed.")
        }

    internal companion object {
        const val TOTAL_STEPS = 8
        const val MAX_LOGS = 64 * 1024
        const val MAX_LINE = 4_000
        const val PROGRESS_THROTTLE_MS = 300L

        val DEX_FILE_NAME = Regex("classes\\d*\\.dex")

        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

        const val COMPOSE_MIN_SDK = 26

        const val MIN_SUPPORTED_SDK = 21

        const val MIN_VERSION_CODE = 1

        val KOTLINC_RUNTIME_JARS = listOf(
            "kotlin-stdlib.jar",
            "kotlin-script-runtime.jar",
            "kotlinx-coroutines-core.jar",
            "kotlin-reflect.jar",
            "kotlin-daemon-embeddable.jar",
            "trove4j.jar",
            "annotations-13.0.jar",
        )
    }
}
