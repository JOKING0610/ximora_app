package com.joking.jstudio_app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.joking.jstudio_app.R
import com.joking.jstudio_app.util.MediaFiles
import java.io.File

fun openDownloadedFile(
    context: Context,
    info: OpenFileInfo,
    useOpenWith: Boolean,
    openWithPackage: String,
) {
    try {
        val mime = mimeForDownload(info.fileName)
        val data = info.uri?.let { Uri.parse(it) }
            ?: info.path?.let { path ->
                runCatching {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        File(path),
                    )
                }.getOrNull()
            }
            ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(data, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (useOpenWith && openWithPackage.isNotBlank()) {
            intent.setPackage(openWithPackage)
            context.startActivity(intent)
        } else {
            context.startActivity(
                Intent.createChooser(intent, context.getString(R.string.chat_open_file, info.fileName)),
            )
        }
    } catch (e: Exception) {
    }
}

private fun mimeForDownload(fileName: String): String =
    when (fileName.substringAfterLast('.', "").lowercase()) {
        "txt", "md", "log" -> "text/plain"
        "json" -> "application/json"
        "html", "htm" -> "text/html"
        "epub" -> "application/epub+zip"
        "pdf" -> "application/pdf"
        else -> MediaFiles.mimeOf(fileName)
    }

fun openLocalMedia(context: Context, path: String, mime: String) {
    val file = File(path)
    if (!file.isFile) return
    try {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, file.name))
    } catch (e: Exception) {
    }
}

enum class FileOpenResult { OPENED, NOT_FOUND, NO_APP, FAILED }

fun openFileWithExternalApp(context: Context, path: String): FileOpenResult {
    val file = File(path)
    if (!file.isFile) return FileOpenResult.NOT_FOUND
    val authority = "${context.packageName}.fileprovider"
    val uri = runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrNull()
        ?: copyToShareCache(context, file)?.let { copy ->
            runCatching { FileProvider.getUriForFile(context, authority, copy) }.getOrNull()
        }
        ?: return FileOpenResult.FAILED
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeForFilePath(file.name))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return try {
        context.startActivity(
            Intent.createChooser(intent, file.name).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        FileOpenResult.OPENED
    } catch (e: Exception) {
        FileOpenResult.NO_APP
    }
}

private fun copyToShareCache(context: Context, file: File): File? = runCatching {
    if (file.length() > 200L * 1024 * 1024) return@runCatching null
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val dest = File(dir, "${System.currentTimeMillis()}_${file.name}")
    file.inputStream().use { input ->
        dest.outputStream().use { output -> input.copyTo(output) }
    }
    dest
}.getOrNull()

private fun mimeForFilePath(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase()
    if (ext.isNotEmpty()) {
        runCatching { android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) }
            .getOrNull()?.let { return it }
    }
    return when (ext) {
        "md", "markdown" -> "text/markdown"
        "json" -> "application/json"
        "txt", "log", "csv", "tsv" -> "text/plain"
        "html", "htm" -> "text/html"
        "xml" -> "text/xml"
        "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "css", "scss", "sh", "bat",
        "yaml", "yml", "toml", "gradle", "properties", "ini", "conf", "cfg", "sql", "c", "h", "cpp", "rs", "go",
        -> "text/plain"
        "epub" -> "application/epub+zip"
        "apk" -> "application/vnd.android.package-archive"
        "zip" -> "application/zip"
        else -> MediaFiles.mimeOf(name)
    }
}
