package com.joking.jstudio_app.builder.toolchain

import android.content.Context
import android.util.Base64
import com.joking.jstudio_app.builder.build.BuildPipeline
import com.joking.jstudio_app.builder.build.ComposeSupport
import com.joking.jstudio_app.builder.build.KeystoreManager
import com.joking.jstudio_app.builder.build.ZipAligner
import com.joking.jstudio_app.core.localizedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object Sha256 {

    fun hexOf(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    fun hexOf(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    private const val DEFAULT_BUFFER = 64 * 1024

    private fun ByteArray.toHex(): String {
        val out = StringBuilder(size * 2)
        for (b in this) {
            val v = b.toInt() and 0xff
            out.append(HEX[v ushr 4]).append(HEX[v and 0x0f])
        }
        return out.toString()
    }

    private const val HEX = "0123456789abcdef"
}

private fun normalizeZipEntryName(name: String): String = name.replace('\\', '/')

object ZipExtractor {

    fun extract(zip: File, destDir: File) {
        val root = destDir.canonicalFile
        if (!root.exists() && !root.mkdirs()) {
            throw IOException("Cannot create target directory: ${root.path}")
        }
        val rootPrefix = root.path + File.separator
        ZipInputStream(zip.inputStream().buffered()).use { zin ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val entry = zin.nextEntry ?: break
                val name = normalizeZipEntryName(entry.name)
                val target = File(root, name).canonicalFile
                if (target.path != root.path && !target.path.startsWith(rootPrefix)) {
                    throw IOException("Zip entry escapes target directory: ${entry.name}")
                }
                if (entry.isDirectory || name.endsWith("/")) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { output -> zin.copyTo(output, buffer.size) }
                }
                zin.closeEntry()
            }
        }
    }
}

object ToolchainVerifier {

    private const val AAPT2_NAME = "aapt2"

    fun verify(root: File, manifest: ToolchainManifest, abi: String): ToolchainStatus {
        val missing = LinkedHashSet<String>()
        for (component in manifest.components) {
            if (component.name == AAPT2_NAME) continue
            if (!File(root, component.relativePath).isFile) missing += component.name
        }
        var abiMismatch: String? = null
        if (!File(root, ToolchainLayout.aapt2RelativePath(abi)).isFile) {
            abiMismatch = abi
            missing += "aapt2"
        }
        return if (missing.isEmpty() && abiMismatch == null) {
            ToolchainStatus(
                state = ToolchainState.READY,
                version = manifest.version,
                message = localizedText("工具链已就绪", "Toolchain is ready."),
            )
        } else {
            ToolchainStatus(
                state = ToolchainState.INCOMPLETE,
                version = manifest.version,
                missing = missing.toList(),
                abiMismatch = abiMismatch,
                message = buildIncompleteMessage(missing, abiMismatch),
            )
        }
    }

    private fun buildIncompleteMessage(missing: Set<String>, abiMismatch: String?): String {
        val names = missing.joinToString(", ")
        return if (abiMismatch != null) {
            localizedText(
                "工具链不完整：缺少 $names，且缺少 ABI $abiMismatch 的 aapt2",
                "Toolchain is incomplete: missing $names, and aapt2 for ABI $abiMismatch",
            )
        } else {
            localizedText(
                "工具链不完整，缺少组件：$names",
                "Toolchain is incomplete, missing components: $names",
            )
        }
    }
}

object ToolchainManager {

    const val DEFAULT_VERSION = "1.0.0"

    private val VERSION_JSON_NAMES = listOf("version.json", "toolchain-version.json")

    private const val MARKER_NAME = "current.version"

    private const val METADATA_NAME = "version.json"

    private const val PREFLIGHT_FILE = ".preflight"

    private val preflightChecked: MutableSet<String> =
        java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap())

    private val composeCheckCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    private val httpClient: OkHttpClient by lazy { OkHttpClient() }

    private fun appVersionCode(context: Context): Long = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
    }.getOrDefault(0L)

    private fun writePreflight(file: File, result: String, context: Context) {
        val tag = if (result.startsWith("ok")) "ok" else "fail"
        file.writeText("$tag|${appVersionCode(context)}|$result", Charsets.UTF_8)
    }

    private fun isStaleFailedPreflight(text: String, context: Context): Boolean {
        if (!text.startsWith("fail|")) return true
        val recorded = text.removePrefix("fail|").substringBefore('|').toLongOrNull() ?: return true
        return recorded != appVersionCode(context)
    }

    private fun preflightResultText(text: String): String {
        if (!text.startsWith("ok|") && !text.startsWith("fail|")) return text
        return text.substringAfter('|', "").substringAfter('|', text)
    }

    fun toolchainRoot(context: Context, version: String): File =
        File(toolchainBase(context), version)

    private fun toolchainBase(context: Context): File =
        File(File(context.filesDir, "builder"), "toolchain")

    private fun markerFile(context: Context): File =
        File(toolchainBase(context), MARKER_NAME)

    fun currentVersion(context: Context): String {
        val marker = markerFile(context)
        if (!marker.isFile) return ""
        return marker.readText(Charsets.UTF_8).trim()
    }

    fun readVersionFromZip(zipFile: File): String? {
        return try {
            ZipInputStream(zipFile.inputStream().buffered()).use { zin ->
                var entry = zin.nextEntry
                while (entry != null) {
                    val n = normalizeZipEntryName(entry.name).substringAfterLast('/')
                    if (!entry.isDirectory && (n in VERSION_JSON_NAMES || n.endsWith(".version.json"))) {
                        val text = zin.readBytes().toString(Charsets.UTF_8).trim()
                        if (text.isEmpty()) return null
                        return org.json.JSONObject(text).optString("version").trim().ifBlank { null }
                    }
                    zin.closeEntry()
                    entry = zin.nextEntry
                }
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    fun readMetadata(root: File): Map<String, String> {
        val file = File(root, METADATA_NAME)
        if (!file.isFile) return emptyMap()
        return try {
            val obj = org.json.JSONObject(file.readText())
            val out = LinkedHashMap<String, String>()
            for (key in listOf("kotlin", "compose", "jre", "android", "d8", "ecj", "aapt2")) {
                val v = obj.optString(key).trim()
                if (v.isNotEmpty()) out[key] = v
            }
            val abis = obj.optJSONArray("abi")?.let { arr ->
                (0 until arr.length()).mapNotNull { i -> arr.optString(i).trim().ifBlank { null } }
            }
            if (!abis.isNullOrEmpty()) out["abi"] = abis.joinToString(", ")
            out
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun deleteOtherVersions(context: Context, keepVersion: String) {
        toolchainBase(context).listFiles()?.forEach { f ->
            if (f.isDirectory && f.name != keepVersion && !f.name.startsWith(".staging")) {
                f.deleteRecursively()
            }
        }
    }

    fun manifest(context: Context, version: String): ToolchainManifest = ToolchainManifest(
        version = version,
        downloadUrl = "",
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        components = listOf(
            ToolchainComponent("jre", ToolchainLayout.JAVA_BIN),
            ToolchainComponent("ecj", ToolchainLayout.ECJ_JAR),
            ToolchainComponent("kotlinc", ToolchainLayout.KOTLINC_JAR),
            ToolchainComponent("d8", ToolchainLayout.D8_JAR),
            ToolchainComponent("apksigner", ToolchainLayout.APKSIGNER_JAR),
            ToolchainComponent("android", ToolchainLayout.ANDROID_JAR),
            ToolchainComponent("aapt2", ToolchainLayout.aapt2RelativePath("arm64-v8a")),
        ),
    )

    fun status(context: Context, abi: String): ToolchainStatus {
        val version = currentVersion(context)
        if (version.isEmpty()) {
            return ToolchainStatus(
                state = ToolchainState.NOT_INSTALLED,
                message = localizedText("尚未安装工具链", "Toolchain is not installed."),
            )
        }
        val root = toolchainRoot(context, version)
        if (!root.isDirectory) {
            return ToolchainStatus(
                state = ToolchainState.INCOMPLETE,
                version = version,
                missing = ToolchainLayout.REQUIRED_NAMES,
                message = localizedText("工具链文件缺失，请重新安装", "Toolchain files are missing. Please reinstall."),
            )
        }
        val status = ToolchainVerifier.verify(root, manifest(context, version), abi)
        if (status.state == ToolchainState.READY) {
            root.makeBinariesExecutable(abi)
            val preflight = File(root, PREFLIGHT_FILE)
            if (!preflight.isFile && preflightChecked.add("${root.absolutePath}#$version")) {
                runCatching {
                    val probe = File(context.cacheDir, "toolchain-probe").apply { mkdirs() }
                    writePreflight(preflight, preflightToolchain(context, root, abi, probe), context)
                }
            }
            if (preflight.isFile) {
                val text = preflight.readText(Charsets.UTF_8).trim()
                if (!text.startsWith("ok")) {
                    if (isStaleFailedPreflight(text, context) &&
                        preflightChecked.add("${root.absolutePath}#stale#$version")
                    ) {
                        runCatching {
                            val probe = File(context.cacheDir, "toolchain-probe").apply { mkdirs() }
                            writePreflight(preflight, preflightToolchain(context, root, abi, probe), context)
                        }
                    }
                    val result = preflight.readText(Charsets.UTF_8).trim()
                    if (!result.startsWith("ok")) {
                        return status.copy(
                            state = ToolchainState.INCOMPLETE,
                            message = localizedText(
                                "工具链自检失败：${preflightResultText(result).take(200)}",
                                "Toolchain self-check failed: ${preflightResultText(result).take(200)}",
                            ),
                        )
                    }
                }
            }
        }
        return status.copy(hasCompose = composeAvailable(root), metadata = readMetadata(root))
    }

    private fun composeAvailable(root: File): Boolean {
        val compiler = File(root, ToolchainLayout.COMPOSE_COMPILER_JAR)
        if (!compiler.isFile) return false
        val libsDir = File(root, ToolchainLayout.COMPOSE_LIBS_DIR)
        val libs = libsDir.listFiles { f -> f.isFile && f.extension == "jar" }?.toList().orEmpty()
        val aars = libsDir.listFiles { f -> f.isFile && f.extension.equals("aar", true) }?.toList().orEmpty()
        if (libs.isEmpty() && aars.isEmpty()) return false
        val key = "${root.absolutePath}#${compiler.lastModified()}#${libsDir.lastModified()}"
        return composeCheckCache.computeIfAbsent(key) {
            ComposeSupport.missingAndroidRuntime(libs, aars).isEmpty()
        }
    }

    fun resolvePaths(context: Context, abi: String): ToolchainPaths? {
        val status = status(context, abi)
        if (status.state != ToolchainState.READY) return null
        val version = status.version ?: return null
        val root = toolchainRoot(context, version)
        return ToolchainPaths(
            root = root,
            javaBin = File(root, ToolchainLayout.JAVA_BIN),
            ecjJar = File(root, ToolchainLayout.ECJ_JAR),
            kotlincJar = File(root, ToolchainLayout.KOTLINC_JAR),
            d8Jar = File(root, ToolchainLayout.D8_JAR),
            apksignerJar = File(root, ToolchainLayout.APKSIGNER_JAR),
            androidJar = File(root, ToolchainLayout.ANDROID_JAR),
            aapt2 = File(root, ToolchainLayout.aapt2RelativePath(abi)),
            composeCompilerJar = File(root, ToolchainLayout.COMPOSE_COMPILER_JAR).takeIf { it.isFile },
            composeLibs = File(root, ToolchainLayout.COMPOSE_LIBS_DIR)
                .listFiles { f -> f.isFile && f.extension == "jar" }
                ?.toList()
                .orEmpty(),
            composeAars = File(root, ToolchainLayout.COMPOSE_LIBS_DIR)
                .listFiles { f -> f.isFile && f.extension.equals("aar", ignoreCase = true) }
                ?.toList()
                .orEmpty(),
        )
    }

    suspend fun installFromUrl(
        context: Context,
        url: String,
        version: String,
        expectedSha256: String?,
        abi: String,
        onProgress: (InstallPhase, Int) -> Unit,
    ): ToolchainStatus = withContext(Dispatchers.IO) {
        if (url.isBlank()) {
            return@withContext ToolchainStatus(
                state = ToolchainState.INCOMPLETE,
                version = version,
                message = localizedText("下载地址为空，请在设置中配置工具链地址", "The download URL is empty. Configure it in settings."),
            )
        }
        onProgress(InstallPhase.DOWNLOAD, 0)
        val temp = File(context.cacheDir, "toolchain-$version-${System.nanoTime()}.zip")
        try {
            downloadTo(url, temp) { p -> onProgress(InstallPhase.DOWNLOAD, p) }
            installFromZip(context, temp, version, expectedSha256, abi, onProgress).withDownloadHint()
        } catch (e: Exception) {
            ToolchainStatus(
                state = ToolchainState.INCOMPLETE,
                version = version,
                message = localizedText("工具链下载失败：${e.message}", "Toolchain download failed: ${e.message}"),
            ).withDownloadHint()
        } finally {
            temp.delete()
        }
    }

    private fun ToolchainStatus.withDownloadHint(): ToolchainStatus {
        val transferFailure =
            message.startsWith(localizedText("工具链下载失败", "Toolchain download failed")) ||
                message.startsWith(localizedText("工具链校验失败", "Toolchain verification failed")) ||
                message.startsWith(localizedText("工具链解压失败", "Toolchain extraction failed")) ||
                message.startsWith(localizedText("下载不完整", "Incomplete download"))
        if (!transferFailure) return this
        return copy(
            transferFailed = true,
            message = message + localizedText(
                "\n安装包可能不完整或已损坏，请点「重试下载」重新下载后再试。",
                "\nThe package may be incomplete or corrupted. Tap Retry download to re-download and retry.",
            ),
        )
    }

    suspend fun installFromZip(
        context: Context,
        zipFile: File,
        version: String,
        expectedSha256: String?,
        abi: String,
        onProgress: (InstallPhase, Int) -> Unit,
    ): ToolchainStatus = withContext(Dispatchers.IO) {
        if (!zipFile.isFile) {
            return@withContext ToolchainStatus(
                state = ToolchainState.INCOMPLETE,
                version = version,
                message = localizedText("工具链安装包不存在", "The toolchain package does not exist."),
            )
        }
        if (!expectedSha256.isNullOrEmpty()) {
            onProgress(InstallPhase.VERIFY, 0)
            val actual = try {
                Sha256.hexOf(zipFile)
            } catch (e: Exception) {
                null
            }
            if (actual == null) {
                return@withContext ToolchainStatus(
                    state = ToolchainState.INCOMPLETE,
                    version = version,
                    message = localizedText("无法读取工具链安装包", "Could not read the toolchain package."),
                )
            }
            if (!actual.equals(expectedSha256, ignoreCase = true)) {
                return@withContext ToolchainStatus(
                    state = ToolchainState.INCOMPLETE,
                    version = version,
                    message = localizedText(
                        "工具链校验失败：SHA-256 不匹配",
                        "Toolchain verification failed: SHA-256 mismatch.",
                    ),
                )
            }
            onProgress(InstallPhase.VERIFY, 100)
        }

        val effectiveVersion = version.ifBlank { readVersionFromZip(zipFile) ?: DEFAULT_VERSION }
        deleteOtherVersions(context, effectiveVersion)

        val staging = File(toolchainBase(context), ".staging-$effectiveVersion")
        val target = toolchainRoot(context, effectiveVersion)
        try {
            onProgress(InstallPhase.EXTRACT, 90)
            toolchainBase(context).listFiles()?.forEach { f ->
                if (f.isDirectory && f.name.startsWith(".staging")) f.deleteRecursively()
            }
            staging.mkdirs()
            ZipExtractor.extract(zipFile, staging)

            val manifest = manifest(context, effectiveVersion)
            val staged = ToolchainVerifier.verify(staging, manifest, abi)
            if (staged.state != ToolchainState.READY) {
                staging.deleteRecursively()
                return@withContext staged
            }

            target.deleteRecursively()
            target.parentFile?.mkdirs()
            if (!staging.renameTo(target)) {
                staging.copyRecursively(target, overwrite = true)
                staging.deleteRecursively()
            }
            target.makeBinariesExecutable(abi)
            markerFile(context).writeText(effectiveVersion, Charsets.UTF_8)
            onProgress(InstallPhase.EXTRACT, 100)
            onProgress(InstallPhase.PREFLIGHT, 0)
            val probe = File(context.cacheDir, "toolchain-probe").apply { mkdirs() }
            val preflight = preflightToolchain(context, target, abi, probe)
            writePreflight(File(target, PREFLIGHT_FILE), preflight, context)
            val installed = ToolchainVerifier.verify(target, manifest(context, effectiveVersion), abi)
            onProgress(InstallPhase.PREFLIGHT, 100)
            if (!preflight.startsWith("ok")) {
                return@withContext installed.copy(
                    state = ToolchainState.INCOMPLETE,
                    message = localizedText(
                        "工具链自检失败：${preflight.take(200)}",
                        "Toolchain self-check failed: ${preflight.take(200)}",
                    ),
                )
            }
            installed.copy(hasCompose = composeAvailable(target), metadata = readMetadata(target))
        } catch (e: Exception) {
            staging.deleteRecursively()
            ToolchainStatus(
                state = ToolchainState.INCOMPLETE,
                version = effectiveVersion,
                message = localizedText("工具链解压失败：${e.message}", "Toolchain extraction failed: ${e.message}"),
            )
        }
    }

    fun delete(context: Context) {
        toolchainBase(context).deleteRecursively()
    }

    private fun preflightToolchain(context: Context, root: File, abi: String, probeDir: File): String {
        val aapt2 = File(root, ToolchainLayout.aapt2RelativePath(abi))
        val java = File(root, ToolchainLayout.JAVA_BIN)
        val prefixLib = File(root, "prefix/$abi/lib")
        val jreLib = File(root, "bin/jvm/java-21-openjdk/lib")
        val ldPath = listOf(jreLib, File(jreLib, "server"), prefixLib)
            .filter { it.isDirectory }
            .joinToString(":") { it.absolutePath }
        val results = listOf(
            "aapt2" to Triple(listOf(aapt2.absolutePath, "version"), aapt2, ldPath),
            "java" to Triple(listOf(java.absolutePath, "-version"), java, ldPath),
        )
        val outputs = ArrayList<String>(2)
        for ((name, spec) in results) {
            val (command, bin, envLd) = spec
            if (!bin.isFile) return "$name missing at ${bin.path}"
            try {
                val builder = ProcessBuilder(command).apply { redirectErrorStream(true) }
                if (envLd.isNotEmpty()) builder.environment()["LD_LIBRARY_PATH"] = envLd
                val proc = builder.start()
                val output = StringBuilder()
                Thread({
                    proc.inputStream.bufferedReader().forEachLine { line ->
                        if (output.length < 300) output.append(line).append('\n')
                    }
                }, "toolchain-preflight").apply { isDaemon = true; start() }
                val finished = proc.waitFor(20, TimeUnit.SECONDS)
                if (!finished) {
                    proc.destroyForcibly()
                    return "$name did not exit within 20s"
                }
                val code = proc.exitValue()
                if (code != 0) return "$name exited $code: ${output.toString().trim().take(200)}"
                outputs.add(output.toString().trim().lineSequence().firstOrNull()?.take(80) ?: name)
            } catch (e: Exception) {
                return "$name failed to start: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        val kotlincSummary = runKotlincProbe(root, java, ldPath, probeDir)
        if (!kotlincSummary.startsWith("ok")) return kotlincSummary
        val d8Summary = runD8Probe(root, java, ldPath, probeDir)
        if (!d8Summary.startsWith("ok")) return d8Summary
        val apkSummary = runApkProbe(root, java, ldPath, probeDir, context)
        if (!apkSummary.startsWith("ok")) return apkSummary
        val ecjSummary = runEcjProbe(root, java, ldPath, probeDir)
        val warnSuffix = if (ecjSummary.startsWith("ok")) "" else " [warn: $ecjSummary]"
        listOf("P.kt", "out.jar", "E.java", "dexout", "ecjout", "apkprobe")
            .forEach { File(probeDir, it).let { f -> if (f.isDirectory) f.deleteRecursively() else f.delete() } }
        return "ok ${outputs.joinToString(" / ")} / kotlinc / d8 / apksigner$warnSuffix"
    }

    private const val APK_PROBE_MANIFEST_B64 =
        "AwAIABAEAAABABwAaAIAABAAAAAAAAAAAAAAAFwAAAAAAAAAAAAAAA4AAAAsAAAAUAAAAHYAAACsAAAAtAAAAMYAAADgAAAAAgEAAFoBAABuAQ" +
        "AAgAEAALQBAADoAQAA9gEAAAUAbABhAGIAZQBsAAAADQBtAGkAbgBTAGQAawBWAGUAcgBzAGkAbwBuAAAAEAB0AGEAcgBnAGUAdABTAGQAawBW" +
        "AGUAcgBzAGkAbwBuAAAAEQBjAG8AbQBwAGkAbABlAFMAZABrAFYAZQByAHMAaQBvAG4AAAAZAGMAbwBtAHAAaQBsAGUAUwBkAGsAVgBlAHIAcw" +
        "BpAG8AbgBDAG8AZABlAG4AYQBtAGUAAAACADEANgAAAAcAYQBuAGQAcgBvAGkAZAAAAAsAYQBwAHAAbABpAGMAYQB0AGkAbwBuAAAADwBjAG8A" +
        "bQAuAHAAcgBvAGIAZQAuAGMAaABlAGMAawAAACoAaAB0AHQAcAA6AC8ALwBzAGMAaABlAG0AYQBzAC4AYQBuAGQAcgBvAGkAZAAuAGMAbwBtAC" +
        "8AYQBwAGsALwByAGUAcwAvAGEAbgBkAHIAbwBpAGQAAAAIAG0AYQBuAGkAZgBlAHMAdAAAAAcAcABhAGMAawBhAGcAZQAAABgAcABsAGEAdABm" +
        "AG8AcgBtAEIAdQBpAGwAZABWAGUAcgBzAGkAbwBuAEMAbwBkAGUAAAAYAHAAbABhAHQAZgBvAHIAbQBCAHUAaQBsAGQAVgBlAHIAcwBpAG8Abg" +
        "BOAGEAbQBlAAAABQBwAHIAbwBiAGUAAAAIAHUAcwBlAHMALQBzAGQAawAAAAAAgAEIABwAAAABAAEBDAIBAXACAQFyBQEBcwUBAQABEAAYAAAA" +
        "AgAAAP////8GAAAACQAAAAIBEACIAAAAAgAAAP//////////CgAAABQAFAAFAAAAAAAAAAkAAAADAAAA/////wgAABAkAAAACQAAAAQAAAAFAA" +
        "AACAAAAwUAAAD/////CwAAAAgAAAAIAAADCAAAAP////8MAAAA/////wgAABAkAAAA/////w0AAAD/////CAAAEBAAAAACARAATAAAAAMAAAD/" +
        "/////////w8AAAAUABQAAgAAAAAAAAAJAAAAAQAAAP////8IAAAQGAAAAAkAAAACAAAA/////wgAABAcAAAAAwEQABgAAAADAAAA//////////" +
        "8PAAAAAgEQADgAAAAEAAAA//////////8HAAAAFAAUAAEAAAAAAAAACQAAAAAAAAAOAAAACAAAAw4AAAADARAAGAAAAAQAAAD//////////wcA" +
        "AAADARAAGAAAAAIAAAD//////////woAAAABARAAGAAAAAIAAAD/////BgAAAAkAAAA="

    private fun runApkProbe(root: File, java: File, ldPath: String, probeDir: File, context: Context): String {
        val apksigner = File(root, "libs/apksigner.jar")
        if (!apksigner.isFile) return "apksigner probe: apksigner.jar missing"
        val keystore = try {
            KeystoreManager.ensure(context)
        } catch (e: Exception) {
            return "apksigner probe: keystore unavailable (${e.message ?: e.javaClass.simpleName})"
        }
        if (!keystore.file.isFile) return "apksigner probe: keystore file missing"
        val t = File(probeDir, "apkprobe").apply { deleteRecursively(); mkdirs() }
        val unaligned = File(t, "unaligned.apk")
        val manifest = Base64.decode(APK_PROBE_MANIFEST_B64, Base64.NO_WRAP)
        ZipOutputStream(unaligned.outputStream().buffered()).use { zos ->
            fun putStored(name: String, data: ByteArray) {
                val entry = ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = data.size.toLong()
                    compressedSize = data.size.toLong()
                    crc = CRC32().apply { update(data) }.value
                }
                zos.putNextEntry(entry)
                zos.write(data)
                zos.closeEntry()
            }
            putStored("AndroidManifest.xml", manifest)
            putStored("resources.arsc", ByteArray(16))
        }
        ZipAligner.align(unaligned, File(t, "aligned.apk"))
        val signCmd = listOf(
            java.absolutePath, "-Xmx256m", "-jar", apksigner.path, "sign",
            "--ks", keystore.file.path,
            "--ks-pass", "pass:${keystore.storePassword}",
            "--key-pass", "pass:${keystore.keyPassword}",
            "--ks-key-alias", keystore.keyAlias,
            "--out", File(t, "signed.apk").path,
            File(t, "aligned.apk").path,
        )
        val signOut = runProcessProbe(signCmd, ldPath, "apksigner-sign")
        if (!signOut.startsWith("ok")) return "apksigner probe: $signOut"
        val verifyOut = runProcessProbe(
            listOf(java.absolutePath, "-Xmx256m", "-jar", apksigner.path, "verify", File(t, "signed.apk").path),
            ldPath, "apksigner-verify",
        )
        if (!verifyOut.startsWith("ok")) return "apksigner probe: $verifyOut"
        val signed = File(t, "signed.apk")
        val bytes = signed.readBytes()
        if (!ZipAligner.bytesContains(bytes, "APK Sig Block 42".toByteArray())) {
            return "apksigner probe: v2 signing block missing"
        }
        val mis = ZipAligner.misalignment(signed, "resources.arsc")
        if (mis != null) return "apksigner probe: $mis"
        t.deleteRecursively()
        return "ok"
    }

    private fun runProcessProbe(command: List<String>, ldPath: String, threadName: String): String {
        return try {
            val builder = ProcessBuilder(command).apply {
                redirectErrorStream(true)
                if (ldPath.isNotEmpty()) environment()["LD_LIBRARY_PATH"] = ldPath
            }
            val proc = builder.start()
            val output = StringBuilder()
            Thread({
                proc.inputStream.bufferedReader().forEachLine { line ->
                    if (output.length < 400) output.append(line).append('\n')
                }
            }, threadName).apply { isDaemon = true; start() }
            if (!proc.waitFor(90, TimeUnit.SECONDS)) {
                proc.destroyForcibly()
                return "did not exit within 90s"
            }
            val code = proc.exitValue()
            if (code != 0) "exited $code: ${output.toString().trim().take(250)}" else "ok"
        } catch (e: Exception) {
            "failed: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun runD8Probe(root: File, java: File, ldPath: String, probeDir: File): String {
        val d8Jar = File(root, "libs/d8.jar")
        val stdlib = File(root, "libs/kotlin-stdlib.jar")
        val androidJar = File(root, "libs/android.jar")
        val inputJar = File(probeDir, "out.jar")
        if (!d8Jar.isFile) return "d8 probe: d8.jar missing"
        if (!inputJar.isFile) return "d8 probe: kotlinc output jar missing"
        val tmp = File(probeDir, "tmp").apply { mkdirs() }
        val dexOut = File(probeDir, "dexout").apply {
            deleteRecursively()
            mkdirs()
        }
        val command = listOf(
            java.absolutePath,
            "-Djava.io.tmpdir=${tmp.path}",
            "-Djansi.passthrough=true",
            "-DnoColor=true",
            "-Xmx512m",
            "-cp", d8Jar.path,
            "com.android.tools.r8.D8",
            "--min-api", "26",
            "--lib", androidJar.path,
            "--output", dexOut.path,
            inputJar.path,
            stdlib.path,
        )
        return try {
            val builder = ProcessBuilder(command).apply {
                redirectErrorStream(true)
                environment()["LD_LIBRARY_PATH"] = ldPath
                environment()["TMPDIR"] = tmp.path
            }
            val proc = builder.start()
            val output = StringBuilder()
            Thread({
                proc.inputStream.bufferedReader().forEachLine { line ->
                    if (output.length < 400) output.append(line).append('\n')
                }
            }, "d8-probe").apply { isDaemon = true; start() }
            if (!proc.waitFor(90, TimeUnit.SECONDS)) {
                proc.destroyForcibly()
                return "d8 probe did not exit within 90s"
            }
            val code = proc.exitValue()
            if (code != 0) return "d8 probe exited $code: ${output.toString().trim().take(250)}"
            if (!File(dexOut, "classes.dex").isFile) return "d8 probe: classes.dex missing"
            dexOut.deleteRecursively()
            "ok"
        } catch (e: Exception) {
            "d8 probe failed: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun runEcjProbe(root: File, java: File, ldPath: String, probeDir: File): String {
        val ecj = File(root, "libs/ecj.jar")
        val androidJar = File(root, "libs/android.jar")
        if (!ecj.isFile || !androidJar.isFile) return "ecj skipped (missing jar)"
        val tmp = File(probeDir, "tmp").apply { mkdirs() }
        val src = File(probeDir, "E.java").apply {
            writeText("import java.util.*;\npublic class E { public List<String> l; }\n", Charsets.UTF_8)
        }
        val outDir = File(probeDir, "ecjout").apply { deleteRecursively(); mkdirs() }
        val command = listOf(
            java.absolutePath,
            "-Djava.io.tmpdir=${tmp.path}",
            "-Djansi.passthrough=true",
            "-DnoColor=true",
            "-Xmx256m",
            "-jar", ecj.path,
            "-1.8",
            "-d", outDir.path,
            "-bootclasspath", androidJar.path,
            src.path,
        )
        return try {
            val builder = ProcessBuilder(command).apply {
                redirectErrorStream(true)
                environment()["LD_LIBRARY_PATH"] = ldPath
            }
            val proc = builder.start()
            val output = StringBuilder()
            Thread({
                proc.inputStream.bufferedReader().forEachLine { line ->
                    if (output.length < 300) output.append(line).append('\n')
                }
            }, "ecj-probe").apply { isDaemon = true; start() }
            if (!proc.waitFor(60, TimeUnit.SECONDS)) {
                proc.destroyForcibly()
                return "ecj probe timeout"
            }
            val code = proc.exitValue()
            outDir.deleteRecursively()
            if (code != 0) "ecj exited $code: ${output.toString().trim().take(150)}" else "ok"
        } catch (e: Exception) {
            "ecj probe failed: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun runKotlincProbe(root: File, java: File, ldPath: String, probeDir: File): String {
        val kotlincJar = File(root, "libs/kotlin-compiler.jar")
        val stdlib = File(root, "libs/kotlin-stdlib.jar")
        val androidJar = File(root, "libs/android.jar")
        if (!kotlincJar.isFile) return "kotlinc probe: kotlin-compiler.jar missing"
        if (!stdlib.isFile) return "kotlinc probe: kotlin-stdlib.jar missing"
        if (!androidJar.isFile) return "kotlinc probe: android.jar missing"
        val tmp = File(probeDir, "tmp").apply { mkdirs() }
        val src = File(probeDir, "P.kt").apply {
            parentFile?.mkdirs()
            writeText(
                "class P(val s: String?) {\n" +
                    "    fun f(a: List<String>): Int = a.size + android.R.id.text1\n" +
                    "}\n",
                Charsets.UTF_8,
            )
        }
        val out = File(probeDir, "out.jar").apply { delete() }
        val classpath = buildList {
            add(kotlincJar.path)
            BuildPipeline.KOTLINC_RUNTIME_JARS.map { File(root, "libs/$it") }
                .filter { it.isFile }
                .forEach { add(it.path) }
        }.joinToString(":")
        val command = listOf(
            java.absolutePath,
            "-Djava.io.tmpdir=${tmp.path}",
            "-Djansi.passthrough=true",
            "-DnoColor=true",
            "-Xmx512m",
            "-cp", classpath,
            "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
            "-no-stdlib",
            "-no-reflect",
            "-Xlambdas=class",
            "-Xsam-conversions=class",
            "-classpath", listOf(stdlib.path, androidJar.path).joinToString(":"),
            "-jvm-target", "11",
            "-nowarn",
            "-d", out.path,
            src.path,
        )
        return try {
            val builder = ProcessBuilder(command).apply {
                redirectErrorStream(true)
                environment()["LD_LIBRARY_PATH"] = ldPath
                environment()["TMPDIR"] = tmp.path
            }
            val proc = builder.start()
            val output = StringBuilder()
            Thread({
                proc.inputStream.bufferedReader().forEachLine { line ->
                    if (output.length < 600) output.append(line).append('\n')
                }
            }, "kotlinc-probe").apply { isDaemon = true; start() }
            if (!proc.waitFor(120, TimeUnit.SECONDS)) {
                proc.destroyForcibly()
                return "kotlinc probe did not exit within 120s"
            }
            val code = proc.exitValue()
            if (code != 0) return "kotlinc probe exited $code: ${output.toString().trim().take(300)}"
            val hasClass = ZipInputStream(out.inputStream().buffered()).use { zin ->
                var found = false
                while (!found) {
                    val entry = zin.nextEntry ?: break
                    if (entry.name == "P.class") found = true
                    zin.closeEntry()
                }
                found
            }
            if (!hasClass) return "kotlinc probe: P.class missing in output"
            "ok"
        } catch (e: Exception) {
            "kotlinc probe failed: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun downloadTo(url: String, dest: File, onProgress: (Int) -> Unit) {
        com.joking.jstudio_app.builder.download.SegmentedDownloader.download(url, dest, onProgress = onProgress)
    }

    private fun File.makeBinariesExecutable(abi: String) {
        File(this, ToolchainLayout.JAVA_BIN).setExecutable(true, false)
        File(this, ToolchainLayout.aapt2RelativePath(abi)).setExecutable(true, false)
        File(this, "bin/zipalign").setExecutable(true, false)
        val trees = listOf("bin/jvm", "prefix/$abi")
        for (tree in trees) {
            val dir = File(this, tree)
            if (!dir.isDirectory) continue
            dir.walkTopDown().forEach { f ->
                if (!f.isFile || f.canExecute()) return@forEach
                runCatching {
                    val head = ByteArray(4)
                    val n = f.inputStream().use { it.read(head) }
                    val isElf = n == 4 && head[0] == 0x7f.toByte() &&
                        head[1] == 'E'.code.toByte() && head[2] == 'L'.code.toByte() &&
                        head[3] == 'F'.code.toByte()
                    val isScript = n >= 2 && head[0] == '#'.code.toByte() && head[1] == '!'.code.toByte()
                    if (isElf || isScript) f.setExecutable(true, false)
                }
            }
        }
    }
}
