package com.joking.jstudio_app.builder.project

import android.content.Context
import com.joking.jstudio_app.builder.domain.BuildLanguage
import com.joking.jstudio_app.builder.domain.BuildProject
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object ProjectStore {

    const val PROJECT_META = "project.json"

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun create(
        context: Context,
        name: String,
        language: BuildLanguage,
        appEnglishName: String? = null,
        useCompose: Boolean = false,
    ): BuildProject? {
        val id = UUID.randomUUID().toString().replace("-", "")
        val project = BuildProject(
            id = id,
            name = name.trim().ifBlank { "App" },
            packageName = packageNameFor(appEnglishName),
            language = language,
            useCompose = useCompose,
        )
        val projectDir = ProjectLayout.projectDir(context, id) ?: return null
        ProjectScaffold.scaffold(project).forEach { (path, content) ->
            ProjectLayout.writeFile(projectDir, path, content)
        }
        if (!writeMeta(projectDir, project)) return null
        return project
    }

    fun packageNameFor(appEnglishName: String?): String {
        val base = (appEnglishName ?: "")
            .lowercase(Locale.US)
            .filter { it in 'a'..'z' || it in '0'..'9' }
            .let { if (it.isEmpty() || it[0].isDigit()) "app$it" else it }
        val digits = (1000 + java.util.Random().nextInt(9000)).toString()
        return "com.joking.xm.$base$digits"
    }

    fun list(context: Context): List<BuildProject> {
        val dir = ProjectLayout.projectsDir(context)
        val dirs = dir.listFiles()?.filter { it.isDirectory }.orEmpty()
        return dirs.mapNotNull { loadFromDir(it) }.sortedWith(compareBy({ it.name }, { it.id }))
    }

    fun load(context: Context, projectId: String): BuildProject? =
        ProjectLayout.projectDir(context, projectId)?.let { loadFromDir(it) }

    fun findLatestArtifact(context: Context, projectId: String): File? {
        val buildDir = ProjectLayout.projectDir(context, projectId)?.let { ProjectLayout.buildDir(it) }
            ?: return null
        return buildDir.listFiles { f ->
            f.isFile && (f.name.endsWith("-debug.apk") || f.name.endsWith("-release.apk"))
        }?.maxByOrNull { it.lastModified() }
    }

    fun loadFromDir(projectDir: File): BuildProject? {
        val meta = File(projectDir, PROJECT_META)
        if (!meta.isFile) return null
        return runCatching { json.decodeFromString<BuildProject>(meta.readText(Charsets.UTF_8)) }.getOrNull()
    }

    fun writeMeta(dir: File, project: BuildProject): Boolean = try {
        File(dir, PROJECT_META).writeText(json.encodeToString(project), Charsets.UTF_8)
        true
    } catch (e: Exception) {
        false
    }
}
