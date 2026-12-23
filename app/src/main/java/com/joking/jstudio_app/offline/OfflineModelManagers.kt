package com.joking.jstudio_app.offline

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.joking.jstudio_app.core.localizedText
import com.joking.jstudio_app.speech.SpeechRecognizerCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

enum class OfflineModelState { NOT_INSTALLED, INCOMPLETE, READY }

data class OfflineModelStatus(
    val state: OfflineModelState,
    val message: String = "",
    val detail: String = "",
    val files: List<String> = emptyList(),
) {
    val ready: Boolean get() = state == OfflineModelState.READY
}

enum class SpeechModelTier(val id: String, val defaultUrl: String) {
    STANDARD(
        id = "standard",
        defaultUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
            "sherpa-onnx-streaming-zipformer-small-ctc-zh-int8-2025-04-01.tar.bz2",
    ),
}

object SpeechModelManager {

    private val httpClient: OkHttpClient by lazy { OkHttpClient() }

    private fun rootDir(context: Context): File =
        File(context.filesDir, "offline-models/speech")

    private fun tierDir(context: Context, tier: SpeechModelTier): File =
        File(rootDir(context), tier.id)

    private fun ensureLegacyMigrated(context: Context) {
        val retired = File(rootDir(context), "high")
        if (retired.exists()) retired.deleteRecursively()
        val legacy = File(rootDir(context), "current")
        if (!legacy.isDirectory) return
        val target = File(tierDir(context, SpeechModelTier.STANDARD), "current")
        if (target.exists()) return
        target.parentFile?.mkdirs()
        if (!legacy.renameTo(target)) {
            legacy.copyRecursively(target, overwrite = true)
            legacy.deleteRecursively()
        }
    }

    fun modelDir(context: Context, tier: SpeechModelTier): File? {
        ensureLegacyMigrated(context)
        return findModelDir(tierDir(context, tier))
    }

    fun activeTier(context: Context): SpeechModelTier? {
        ensureLegacyMigrated(context)
        return SpeechModelTier.STANDARD.takeIf { findModelDir(tierDir(context, it)) != null }
    }

    fun activeModelDir(context: Context): File? =
        activeTier(context)?.let { modelDir(context, it) }

    fun status(context: Context, tier: SpeechModelTier): OfflineModelStatus {
        val dir = modelDir(context, tier)
        if (dir == null) {
            val tierRoot = tierDir(context, tier)
            val hasSomething = tierRoot.isDirectory && tierRoot.walkTopDown().any { it.isFile }
            return OfflineModelStatus(
                state = if (hasSomething) OfflineModelState.INCOMPLETE else OfflineModelState.NOT_INSTALLED,
                message = localizedText(
                    "未导入语音模型：导入后语音输入才可离线使用",
                    "No speech model imported: offline voice input is unavailable until you import one.",
                ),
            )
        }
        val onnx = dir.walkTopDown().firstOrNull { it.isFile && it.name.endsWith(".onnx") }
        return OfflineModelStatus(
            state = OfflineModelState.READY,
            message = localizedText("语音模型已安装", "Speech model installed"),
            detail = onnx?.name.orEmpty(),
            files = listOfNotNull(onnx?.name, "tokens.txt"),
        )
    }

    suspend fun installFromUri(
        context: Context,
        uri: Uri,
        tier: SpeechModelTier,
    ): Result<OfflineModelStatus> =
        withContext(Dispatchers.IO) {
            runCatching {
                val imported = copyUriToCache(context, uri, "speech-import")
                try {
                    installArchive(context, imported.file, imported.name, tier)
                } finally {
                    imported.file.delete()
                }
                status(context, tier)
            }
        }

    suspend fun installFromUrl(
        context: Context,
        url: String,
        tier: SpeechModelTier,
        onProgress: (Int) -> Unit = {},
    ): Result<OfflineModelStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val imported = downloadToCache(url, "speech-download", onProgress)
            try {
                installArchive(context, imported.file, imported.name, tier)
            } finally {
                imported.file.delete()
            }
            status(context, tier)
        }
    }

    fun delete(context: Context, tier: SpeechModelTier) {
        ensureLegacyMigrated(context)
        tierDir(context, tier).deleteRecursively()
        SpeechRecognizerCache.invalidate()
    }

    private fun installArchive(context: Context, archive: File, archiveName: String, tier: SpeechModelTier) {
        val base = tierDir(context, tier)
        val staging = File(base, ".install-${System.currentTimeMillis()}")
        staging.deleteRecursively()
        staging.mkdirs()
        try {
            when {
                archiveName.endsWith(".zip") -> extractZip(archive, staging)
                archiveName.endsWith(".tar.bz2") || archiveName.endsWith(".tbz2") ->
                    extractTarBz2(archive, staging)
                archiveName.endsWith(".onnx") || archiveName.endsWith(".txt") -> {
                    archive.copyTo(File(staging, archiveName), overwrite = true)
                }
                else -> error("不支持的模型包格式：$archiveName（请使用 zip 或 tar.bz2）")
            }
            flattenSingleRoot(staging)
            val found = findModelDir(staging) ?: error("模型包缺少 tokens.txt 或 *.onnx")
            if (found != staging) {
                val children = found.listFiles().orEmpty()
                children.forEach { child ->
                    val target = File(staging, child.name)
                    if (target.exists()) target.deleteRecursively()
                    if (!child.renameTo(target)) child.copyRecursively(target, overwrite = true)
                }
            }
            base.mkdirs()
            base.listFiles()?.filter { it != staging }?.forEach { it.deleteRecursively() }
            val target = File(base, "current")
            target.deleteRecursively()
            if (!staging.renameTo(target)) {
                staging.copyRecursively(target, overwrite = true)
                staging.deleteRecursively()
            }
            SpeechRecognizerCache.invalidate()
        } finally {
            if (staging.exists()) staging.deleteRecursively()
        }
    }

    private fun findModelDir(root: File): File? {
        if (!root.isDirectory) return null
        val dirs = root.walkTopDown().filter { it.isDirectory }.toList()
        return dirs.firstOrNull { dir ->
            File(dir, "tokens.txt").isFile &&
                dir.listFiles()?.any { it.isFile && it.name.endsWith(".onnx") } == true
        }
    }
}


private val importHttpClient: OkHttpClient by lazy { OkHttpClient() }

private class ImportedFile(val file: File, val name: String)

private fun copyUriToCache(context: Context, uri: Uri, prefix: String): ImportedFile {
    val display = runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull()
    val safeName = display?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "$prefix.bin"
    val temp = File(context.cacheDir, "$prefix-${System.currentTimeMillis()}-$safeName")
    context.contentResolver.openInputStream(uri)?.use { input ->
        FileOutputStream(temp).use { out -> input.copyTo(out) }
    } ?: error("无法读取所选文件")
    return ImportedFile(temp, safeName)
}

private fun downloadToCache(url: String, prefix: String, onProgress: (Int) -> Unit): ImportedFile {
    val request = Request.Builder().url(url).build()
    importHttpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) error("下载失败：HTTP ${response.code}")
        val body = response.body ?: error("下载失败：响应为空")
        val name = url.substringAfterLast('/').substringBefore('?').ifBlank { "$prefix.bin" }
        val temp = File.createTempFile("$prefix-", "-$name")
        val total = body.contentLength()
        var copied = 0L
        body.byteStream().use { input ->
            FileOutputStream(temp).use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    copied += read
                    if (total > 0) onProgress(((copied * 100) / total).toInt().coerceIn(0, 100))
                }
            }
        }
        onProgress(100)
        return ImportedFile(temp, name)
    }
}

private fun extractZip(archive: File, dest: File) {
    dest.mkdirs()
    ZipInputStream(BufferedInputStream(archive.inputStream())).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
            val name = entry.name.replace('\\', '/')
            if (name.startsWith("__MACOSX/")) {
                zip.closeEntry()
                entry = zip.nextEntry
                continue
            }
            val target = safeTarget(dest, name)
            if (entry.isDirectory) {
                target.mkdirs()
            } else {
                target.parentFile?.mkdirs()
                target.outputStream().use { out -> zip.copyTo(out) }
            }
            zip.closeEntry()
            entry = zip.nextEntry
        }
    }
}

private fun extractTarBz2(archive: File, dest: File) {
    dest.mkdirs()
    BufferedInputStream(archive.inputStream()).use { buffered ->
        BZip2CompressorInputStream(buffered).use { bz ->
            TarArchiveInputStream(bz).use { tar ->
                var entry = tar.nextEntry
                while (entry != null) {
                    val name = entry.name.replace('\\', '/')
                    val target = safeTarget(dest, name)
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        target.outputStream().use { out -> tar.copyTo(out) }
                    }
                    entry = tar.nextEntry
                }
            }
        }
    }
}

private fun flattenSingleRoot(root: File) {
    val children = root.listFiles().orEmpty()
    if (children.size != 1 || !children[0].isDirectory) return
    val only = children[0]
    only.listFiles().orEmpty().forEach { child ->
        val target = File(root, child.name)
        if (target.exists()) target.deleteRecursively()
        if (!child.renameTo(target)) child.copyRecursively(target, overwrite = true)
    }
    only.deleteRecursively()
}

private fun safeTarget(root: File, relative: String): File {
    val target = File(root, relative)
    val canonicalRoot = root.canonicalFile
    val canonicalTarget = target.canonicalFile
    require(canonicalTarget.path.startsWith(canonicalRoot.path + File.separator) || canonicalTarget == canonicalRoot) {
        "模型包含非法路径：$relative"
    }
    return target
}
