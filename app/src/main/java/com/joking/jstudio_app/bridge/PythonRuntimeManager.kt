package com.joking.jstudio_app.bridge

import android.content.Context
import android.net.Uri
import android.os.Build
import com.joking.jstudio_app.builder.download.SegmentedDownloader
import com.joking.jstudio_app.builder.toolchain.Sha256
import com.joking.jstudio_app.core.localizedText
import com.joking.jstudio_app.util.FileLogger
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class PythonRuntimeState { NOT_INSTALLED, INCOMPLETE, READY }

data class PythonRuntimeStatus(
    val state: PythonRuntimeState,
    val version: String = "",
    val abi: String = "",
    val missing: List<String> = emptyList(),
    val message: String = "",
) {
    val ready: Boolean get() = state == PythonRuntimeState.READY
}

data class PythonRunResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val timedOut: Boolean,
)

object PythonRuntimeManager {

    const val DEFAULT_VERSION = "3.11.0"
    private const val MARKER_NAME = "current"
    private const val MAX_OUTPUT_CHARS = 20_000

    private const val PIP_INDEX_URL = "https://pypi.tuna.tsinghua.edu.cn/simple"
    private const val PIP_TRUSTED_HOST = "pypi.tuna.tsinghua.edu.cn"

    private fun base(context: Context): File = File(context.filesDir, "python-runtime")
    private fun marker(context: Context): File = File(base(context), MARKER_NAME)

    fun currentVersion(context: Context): String {
        val m = marker(context)
        return if (m.isFile) m.readText(Charsets.UTF_8).trim() else ""
    }

    fun rootDir(context: Context): File? {
        val version = currentVersion(context)
        if (version.isEmpty()) return null
        val root = File(base(context), version)
        return if (root.isDirectory) root else null
    }

    private fun deviceAbis(): List<String> =
        Build.SUPPORTED_ABIS.toList().ifEmpty { listOf("arm64-v8a") }

    private fun pythonBin(dir: File): File? =
        listOf(File(dir, "bin/python3"), File(dir, "bin/python")).firstOrNull { it.isFile }

    private fun stdlibDir(dir: File): File? =
        File(dir, "lib").listFiles { f -> f.isDirectory && f.name.startsWith("python3") }?.firstOrNull()

    fun runtimeDir(context: Context): File? {
        val root = rootDir(context) ?: return null
        val runtimeRoot = File(root, "runtime")
        val abi = deviceAbis().firstOrNull { a ->
            val d = File(runtimeRoot, a)
            pythonBin(d) != null && stdlibDir(d) != null
        } ?: return null
        return File(runtimeRoot, abi)
    }

    fun isUsable(context: Context): Boolean = runtimeDir(context) != null


    fun status(context: Context): PythonRuntimeStatus {
        val root = rootDir(context)
        if (root == null) {
            return PythonRuntimeStatus(
                state = PythonRuntimeState.NOT_INSTALLED,
                message = localizedText(
                    "未导入 Python 运行包：导入后 skill 的 .py 脚本（python 工具）才可运行",
                    "Python runtime not imported: skill .py scripts (python tool) are unavailable until you import one.",
                ),
            )
        }
        val version = currentVersion(context)
        val missing = missingItems(root)
        if (missing.isEmpty()) {
            val abi = File(root, "runtime").listFiles { f -> f.isDirectory }
                ?.map { it.name }?.firstOrNull { deviceAbis().contains(it) }.orEmpty()
            patchPermissions(File(root, "runtime"))
            return PythonRuntimeStatus(
                state = PythonRuntimeState.READY,
                version = version,
                abi = abi,
                message = localizedText("Python 运行包已安装", "Python runtime installed"),
            )
        }
        return PythonRuntimeStatus(
            state = PythonRuntimeState.INCOMPLETE,
            version = version,
            missing = missing,
            message = localizedText(
                "Python 运行包不完整，缺少：${missing.joinToString(", ")}",
                "Python runtime is incomplete, missing: ${missing.joinToString(", ")}",
            ),
        )
    }

    private fun missingItems(root: File): List<String> {
        val missing = LinkedHashSet<String>()
        val runtimeRoot = File(root, "runtime")
        val matched = deviceAbis().firstOrNull { abi ->
            val d = File(runtimeRoot, abi)
            pythonBin(d) != null && stdlibDir(d) != null
        }
        if (matched == null) {
            val provided = runtimeRoot.listFiles { f -> f.isDirectory }?.map { it.name }?.joinToString(", ") ?: "无"
            missing.add("runtime/(${deviceAbis().joinToString("/")})/bin/python3 + lib/python3.x/（包内仅有：$provided）")
        }
        return missing.toList()
    }

    private fun patchPermissions(runtimeRoot: File) {
        if (!runtimeRoot.isDirectory) return
        runtimeRoot.listFiles { f -> f.isDirectory }?.forEach { abiDir ->
            pythonBin(abiDir)?.let { runCatching { it.setExecutable(true, false) } }
            File(abiDir, "lib").walkTopDown().filter { it.isFile && it.name.endsWith(".so") }
                .forEach { runCatching { it.setExecutable(true, false) } }
        }
    }


    suspend fun installFromZip(context: Context, zipFile: File, expectedSha256: String? = null): PythonRuntimeStatus =
        withContext(Dispatchers.IO) {
            if (!zipFile.isFile) {
                return@withContext incomplete(context, "运行包文件不存在", "The runtime package does not exist.")
            }
            if (!expectedSha256.isNullOrEmpty()) {
                val actual = runCatching { Sha256.hexOf(zipFile) }.getOrNull()
                if (actual == null || !actual.equals(expectedSha256, ignoreCase = true)) {
                    return@withContext incomplete(context, "运行包校验失败：SHA-256 不匹配", "Verification failed: SHA-256 mismatch.")
                }
            }
            val version = readVersionFromZip(zipFile) ?: DEFAULT_VERSION
            val staging = File(base(context), ".staging-$version")
            val target = File(base(context), version)
            try {
                deleteOtherVersions(context, version)
                staging.deleteRecursively()
                staging.mkdirs()
                extractZip(zipFile, staging)
                flattenSingleRoot(staging)
                val missing = missingItems(staging)
                if (missing.isNotEmpty()) {
                    staging.deleteRecursively()
                    return@withContext PythonRuntimeStatus(
                        state = PythonRuntimeState.INCOMPLETE,
                        version = version,
                        missing = missing,
                        message = localizedText(
                            "Python 运行包不完整，缺少：${missing.joinToString(", ")}",
                            "Python runtime is incomplete, missing: ${missing.joinToString(", ")}",
                        ),
                    )
                }
                target.deleteRecursively()
                target.parentFile?.mkdirs()
                if (!staging.renameTo(target)) {
                    staging.copyRecursively(target, overwrite = true)
                    staging.deleteRecursively()
                }
                marker(context).writeText(version, Charsets.UTF_8)
                patchPermissions(File(target, "runtime"))
                FileLogger.log("python", "运行包安装完成 version=$version root=${target.absolutePath}")
                status(context)
            } catch (e: Exception) {
                staging.deleteRecursively()
                FileLogger.logError("python", "运行包安装失败：${e.message}", e)
                incomplete(context, "运行包解压失败：${e.message}", "Extraction failed: ${e.message}.")
            }
        }

    suspend fun importZip(context: Context, uri: Uri): PythonRuntimeStatus {
        val temp = File(context.cacheDir, "python-runtime-import-${System.nanoTime()}.zip")
        return try {
            val copied = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { source ->
                    temp.outputStream().use { sink -> source.copyTo(sink) }
                } != null
            }
            if (!copied) incomplete(context, "无法读取所选文件", "Unable to read the selected file.")
            else installFromZip(context, temp)
        } catch (e: Exception) {
            incomplete(context, "导入运行包失败：${e.message}", "Import failed: ${e.message}.")
        } finally {
            temp.delete()
        }
    }

    suspend fun installFromUrl(
        context: Context,
        url: String,
        expectedSha256: String? = null,
        onProgress: (Int) -> Unit = {},
    ): PythonRuntimeStatus = withContext(Dispatchers.IO) {
        if (url.isBlank()) {
            return@withContext incomplete(
                context,
                "下载地址为空，请在设置中配置 Python 运行包地址",
                "The download URL is empty. Configure it in settings.",
            )
        }
        onProgress(0)
        val temp = File(context.cacheDir, "python-runtime-${System.nanoTime()}.zip")
        try {
            SegmentedDownloader.download(url, temp, onProgress = onProgress)
            installFromZip(context, temp, expectedSha256)
        } catch (e: Exception) {
            FileLogger.logError("python", "运行包下载失败：${e.message}", e)
            incomplete(context, "运行包下载失败：${e.message}", "Download failed: ${e.message}.")
        } finally {
            temp.delete()
        }
    }

    fun delete(context: Context) {
        FileLogger.log("python", "删除 Python 运行包")
        base(context).deleteRecursively()
    }

    private fun incomplete(context: Context, zh: String, en: String): PythonRuntimeStatus =
        PythonRuntimeStatus(
            state = PythonRuntimeState.INCOMPLETE,
            version = currentVersion(context),
            message = localizedText(zh, en),
        )


    fun runScript(
        context: Context,
        script: File?,
        inlineCode: String? = null,
        args: List<String> = emptyList(),
        workDir: File? = null,
        timeoutMs: Long = 60_000L,
    ): PythonRunResult {
        val pyArgs = mutableListOf<String>()
        if (script != null) pyArgs.add(script.absolutePath)
        else if (!inlineCode.isNullOrBlank()) {
            pyArgs.add("-c"); pyArgs.add(inlineCode)
        } else throw IOException("未提供脚本或代码")
        pyArgs.addAll(args)
        return runCommand(context, pyArgs, workDir, timeoutMs)
    }

    fun runCommand(
        context: Context,
        pythonArgs: List<String>,
        workDir: File? = null,
        timeoutMs: Long = 120_000L,
    ): PythonRunResult {
        val rt = runtimeDir(context) ?: throw IOException("Python 运行包未就绪，请先在设置-拓展安装运行包")
        val bin = pythonBin(rt) ?: throw IOException("运行包缺少 bin/python3")
        val command = ArrayList<String>(pythonArgs.size + 1)
        command.add(bin.absolutePath)
        command.addAll(pythonArgs)

        val pb = ProcessBuilder(command)
        val env = pb.environment()
        env["LD_LIBRARY_PATH"] = File(rt, "lib").absolutePath + ":" + (System.getenv("LD_LIBRARY_PATH").orEmpty())
        env["PYTHONHOME"] = rt.absolutePath
        env["PYTHONDONTWRITEBYTECODE"] = "1"
        env["PYTHONIOENCODING"] = "utf-8"
        env["PYTHONUNBUFFERED"] = "1"
        val home = File(context.cacheDir, "python-home").apply { mkdirs() }
        val tmp = File(context.cacheDir, "python-tmp").apply { mkdirs() }
        env["HOME"] = home.absolutePath
        env["TMPDIR"] = tmp.absolutePath
        File(rt, "etc/tls/cert.pem").takeIf { it.isFile }?.let { env["SSL_CERT_FILE"] = it.absolutePath }
        env["PIP_INDEX_URL"] = PIP_INDEX_URL
        env["PIP_TRUSTED_HOST"] = PIP_TRUSTED_HOST
        env["PIP_DISABLE_PIP_VERSION_CHECK"] = "1"
        env["PIP_NO_CACHE_DIR"] = "1"
        env["PIP_BREAK_SYSTEM_PACKAGES"] = "1"
        workDir?.takeIf { it.isDirectory }?.let { pb.directory(it) }
        pb.redirectErrorStream(false)

        val proc = pb.start()
        val outSb = StringBuilder()
        val errSb = StringBuilder()
        val outThread = Thread { drain(proc.inputStream, outSb) }.apply { isDaemon = true; start() }
        val errThread = Thread { drain(proc.errorStream, errSb) }.apply { isDaemon = true; start() }
        val finished = proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        if (!finished) {
            proc.destroyForcibly()
            proc.waitFor(3, TimeUnit.SECONDS)
        }
        outThread.join(2000)
        errThread.join(2000)
        val exit = if (finished) proc.exitValue() else -1
        FileLogger.log("python", "执行 exit=$exit timedOut=${!finished} args=${pythonArgs.take(3)}")
        return PythonRunResult(exit, outSb.toString(), errSb.toString(), !finished)
    }

    private fun drain(stream: java.io.InputStream, sb: StringBuilder) {
        runCatching {
            stream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buf = CharArray(4096)
                while (true) {
                    val n = reader.read(buf)
                    if (n < 0) break
                    if (sb.length < MAX_OUTPUT_CHARS) {
                        sb.append(buf, 0, minOf(n, MAX_OUTPUT_CHARS - sb.length))
                    }
                }
            }
        }
    }


    fun readVersionFromZip(zipFile: File): String? = try {
        ZipInputStream(zipFile.inputStream().buffered()).use { zin ->
            var entry = zin.nextEntry
            while (entry != null) {
                if (!entry.isDirectory &&
                    entry.name.replace('\\', '/').substringAfterLast('/') == "version.json"
                ) {
                    val text = zin.readBytes().toString(Charsets.UTF_8).trim()
                    if (text.isEmpty()) return null
                    val v = org.json.JSONObject(text).optString("version").trim()
                    return v.ifBlank { null }
                }
                zin.closeEntry()
                entry = zin.nextEntry
            }
            null
        }
    } catch (e: Exception) {
        null
    }

    private fun extractZip(zip: File, destDir: File) {
        val root = destDir.canonicalFile
        if (!root.exists() && !root.mkdirs()) throw IOException("Cannot create target directory: ${root.path}")
        val rootPrefix = root.path + File.separator
        ZipInputStream(zip.inputStream().buffered()).use { zin ->
            while (true) {
                val entry = zin.nextEntry ?: break
                val name = entry.name.replace('\\', '/')
                if (name.startsWith("__MACOSX") || name.endsWith(".DS_Store")) {
                    zin.closeEntry()
                    continue
                }
                val target = File(root, name).canonicalFile
                if (target.path != root.path && !target.path.startsWith(rootPrefix)) {
                    throw IOException("Zip entry escapes target directory: ${entry.name}")
                }
                if (entry.isDirectory || name.endsWith("/")) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { output -> zin.copyTo(output, 64 * 1024) }
                }
                zin.closeEntry()
            }
        }
    }

    private fun flattenSingleRoot(dir: File) {
        val entries = dir.listFiles { f -> !f.name.startsWith(".") } ?: return
        val visible = entries.filterNot { it.name == "__MACOSX" }
        if (visible.size != 1 || !visible[0].isDirectory) return
        val wrap = visible[0]
        wrap.listFiles()?.forEach { child ->
            val dest = File(dir, child.name)
            if (!child.renameTo(dest)) {
                child.copyRecursively(dest, overwrite = true)
                child.deleteRecursively()
            }
        }
        wrap.deleteRecursively()
    }

    private fun deleteOtherVersions(context: Context, keep: String) {
        base(context).listFiles()?.forEach { f ->
            if (f.isDirectory && f.name != keep && !f.name.startsWith(".staging")) f.deleteRecursively()
        }
    }
}