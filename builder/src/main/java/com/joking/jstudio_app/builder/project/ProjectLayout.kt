package com.joking.jstudio_app.builder.project

import android.content.Context
import java.io.File
import java.io.IOException

object ProjectLayout {

    fun builderRoot(context: Context): File = File(context.filesDir, "builder")

    fun projectsDir(context: Context): File = File(builderRoot(context), "projects")

    fun projectDir(context: Context, projectId: String): File? {
        if (!isValidProjectId(projectId)) return null
        return File(projectsDir(context), projectId)
    }

    fun buildDir(projectDir: File): File = File(projectDir, "build")

    fun isValidProjectId(id: String): Boolean =
        id.length in 8..64 && id.all { it.isLetterOrDigit() || it == '-' }

    fun isValidRelativePath(relativePath: String): Boolean {
        if (relativePath.isEmpty()) return false
        if (relativePath.startsWith('/') || relativePath.startsWith('\\')) return false
        if ('\\' in relativePath) return false
        if (relativePath.any { it == ':' || it in ILLEGAL || it.code < 0x20 }) return false
        return relativePath.split('/').none { it == ".." }
    }

    fun resolve(projectDir: File, relativePath: String): File? {
        if (!isValidRelativePath(relativePath)) return null
        val candidate = File(projectDir, relativePath)
        val base = try {
            projectDir.canonicalFile
        } catch (e: IOException) {
            return null
        }
        val target = try {
            candidate.canonicalFile
        } catch (e: IOException) {
            return null
        }
        val basePath = base.path
        val targetPath = target.path
        return if (targetPath == basePath || targetPath.startsWith(basePath + File.separator)) {
            candidate
        } else {
            null
        }
    }

    fun writeFile(projectDir: File, relativePath: String, content: String): File? {
        val file = resolve(projectDir, relativePath) ?: return null
        return try {
            file.parentFile?.mkdirs()
            file.writeText(content, Charsets.UTF_8)
            file
        } catch (e: IOException) {
            null
        }
    }

    fun listFiles(projectDir: File): List<File> {
        if (!projectDir.isDirectory) return emptyList()
        val buildPath = buildDir(projectDir).canonicalFile.path
        return projectDir.walkTopDown()
            .filter { it.isFile }
            .filterNot { it.canonicalFile.path == buildPath || it.canonicalFile.path.startsWith(buildPath + File.separator) }
            .sortedBy { it.relativeTo(projectDir).path.replace(File.separatorChar, '/') }
            .toList()
    }

    private val ILLEGAL = setOf('*', '?', '"', '<', '>', '|')
}
