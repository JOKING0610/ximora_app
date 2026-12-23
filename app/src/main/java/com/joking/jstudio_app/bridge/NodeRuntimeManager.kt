package com.joking.jstudio_app.bridge

import android.content.Context
import android.net.Uri
import android.os.Build
import com.joking.jstudio_app.builder.toolchain.Sha256
import com.joking.jstudio_app.core.localizedText
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

enum class NodeRuntimeState { NOT_INSTALLED, INCOMPLETE, READY }

data class NodeRuntimeStatus(
    val state: NodeRuntimeState,
    val version: String = "",
    val abi: String = "",
    val missing: List<String> = emptyList(),
    val message: String = "",
) {
    val ready: Boolean get() = state == NodeRuntimeState.READY
}

object NodeRuntimeManager {

    const val DEFAULT_VERSION = "1.0.0"

    val RUNTIME_LIBS = listOf("libc++_shared.so", "libnode.so", "libnodejsmobiledemo.so")

    private val PROJECT_FILES = listOf("main.js", "package.json")

    private const val MARKER_NAME = "current"

    private val httpClient: OkHttpClient by lazy { OkHttpClient() }

    private fun base(context: Context): File = File(context.filesDir, "node-runtime")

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

    fun libDir(context: Context): File? {
        val root = rootDir(context) ?: return null
        val runtimeRoot = File(root, "runtime")
        val abi = deviceAbis().firstOrNull { a -> RUNTIME_LIBS.all { File(runtimeRoot, "$a/$it").isFile } } ?: return null
        return File(runtimeRoot, abi)
    }

    fun projectDir(context: Context): File? {
        val root = rootDir(context) ?: return null
        val dir = File(root, "project")
        return if (dir.isDirectory && PROJECT_FILES.all { File(dir, it).isFile }) dir else null
    }

    fun isUsable(context: Context): Boolean =
        libDir(context) != null && projectDir(context) != null

    private fun deviceAbis(): List<String> =
        Build.SUPPORTED_ABIS.toList().ifEmpty { listOf("arm64-v8a") }


    fun status(context: Context): NodeRuntimeStatus {
        val root = rootDir(context)
        if (root == null) {
            return NodeRuntimeStatus(
                state = NodeRuntimeState.NOT_INSTALLED,
                message = localizedText(
                    "未导入运行包：导入后网页服务（start_web_service 等）才可用",
                    "Runtime not imported: the web service is unavailable until you import one.",
                ),
            )
        }
        val version = currentVersion(context)
        val missing = missingItems(root)
        if (missing.isEmpty()) {
            val abi = File(root, "runtime").listFiles { f -> f.isDirectory }
                ?.map { it.name }
                ?.firstOrNull { a -> deviceAbis().contains(a) }
                .orEmpty()
            patchLibPermissions(File(root, "runtime"))
            return NodeRuntimeStatus(
                state = NodeRuntimeState.READY,
                version = version,
                abi = abi,
                message = localizedText("Node.js 运行包已安装", "Node.js runtime installed"),
            )
        }
        return NodeRuntimeStatus(
            state = NodeRuntimeState.INCOMPLETE,
            version = version,
            missing = missing,
            message = localizedText(
                "运行包不完整，缺少：${missing.joinToString(", ")}",
                "Runtime is incomplete, missing: ${missing.joinToString(", ")}",
            ),
        )
    }

    private fun missingItems(root: File): List<String> {
        val missing = LinkedHashSet<String>()
        val runtimeRoot = File(root, "runtime")
        val matchedAbi = deviceAbis().firstOrNull { abi ->
            RUNTIME_LIBS.all { File(runtimeRoot, "$abi/$it").isFile }
        }
        if (matchedAbi == null) {
            val provided = runtimeRoot.listFiles { f -> f.isDirectory }?.map { it.name }?.joinToString(", ") ?: "无"
            val missingAbi = "runtime/(${deviceAbis().joinToString("/")})/（包内仅有：$provided；需 ${RUNTIME_LIBS.joinToString("、")}）"
            missing.add(missingAbi)
        } else {
            RUNTIME_LIBS.forEach { lib ->
                if (!File(runtimeRoot, "$matchedAbi/$lib").isFile) missing.add("runtime/$matchedAbi/$lib")
            }
        }
        val project = File(root, "project")
        PROJECT_FILES.forEach { f -> if (!File(project, f).isFile) missing.add("project/$f") }
        if (!File(project, "node_modules").isDirectory) missing.add("project/node_modules/")
        return missing.toList()
    }

    private fun patchLibPermissions(runtimeRoot: File) {
        if (!runtimeRoot.isDirectory) return
        val abiDirs = runtimeRoot.listFiles { f -> f.isDirectory } ?: return
        for (abiDir in abiDirs) {
            for (lib in RUNTIME_LIBS) {
                File(abiDir, lib).takeIf { it.isFile }?.let { runCatching { it.setExecutable(true, false) } }
            }
        }
    }


    suspend fun installFromZip(context: Context, zipFile: File, expectedSha256: String? = null): NodeRuntimeStatus =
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
                    return@withContext NodeRuntimeStatus(
                        state = NodeRuntimeState.INCOMPLETE,
                        version = version,
                        missing = missing,
                        message = localizedText(
                            "运行包不完整，缺少：${missing.joinToString(", ")}",
                            "Runtime is incomplete, missing: ${missing.joinToString(", ")}",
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
                FileLogger.log("node", "运行包安装完成 version=$version root=${target.absolutePath}")
                status(context)
            } catch (e: Exception) {
                staging.deleteRecursively()
                FileLogger.logError("node", "运行包安装失败：${e.message}", e)
                incomplete(context, "运行包解压失败：${e.message}", "Extraction failed: ${e.message}.")
            }
        }

    suspend fun importZip(context: Context, uri: Uri): NodeRuntimeStatus {
        val temp = File(context.cacheDir, "node-runtime-import-${System.nanoTime()}.zip")
        return try {
            val copied = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { source ->
                    temp.outputStream().use { sink -> source.copyTo(sink) }
                } != null
            }
            if (!copied) {
                incomplete(context, "无法读取所选文件", "Unable to read the selected file.")
            } else {
                installFromZip(context, temp)
            }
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
    ): NodeRuntimeStatus = withContext(Dispatchers.IO) {
        if (url.isBlank()) {
            return@withContext incomplete(
                context,
                "下载地址为空，请在设置中配置 Node.js 运行包地址",
                "The download URL is empty. Configure it in settings.",
            )
        }
        onProgress(0)
        val temp = File(context.cacheDir, "node-runtime-${System.nanoTime()}.zip")
        try {
            downloadTo(url, temp, onProgress)
            installFromZip(context, temp, expectedSha256)
        } catch (e: Exception) {
            FileLogger.logError("node", "运行包下载失败：${e.message}", e)
            incomplete(context, "运行包下载失败：${e.message}", "Download failed: ${e.message}.")
        } finally {
            temp.delete()
        }
    }

    fun delete(context: Context) {
        FileLogger.log("node", "删除 Node.js 运行包")
        base(context).deleteRecursively()
    }

    private fun incomplete(context: Context, zh: String, en: String): NodeRuntimeStatus =
        NodeRuntimeStatus(
            state = NodeRuntimeState.INCOMPLETE,
            version = currentVersion(context),
            message = localizedText(zh, en),
        )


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

    private fun downloadTo(url: String, dest: File, onProgress: (Int) -> Unit) {
        com.joking.jstudio_app.builder.download.SegmentedDownloader.download(url, dest, onProgress = onProgress)
    }
}
