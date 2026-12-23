package com.joking.jstudio_app.builder.build

import com.joking.jstudio_app.builder.toolchain.ZipExtractor
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

internal data class AarLibrary(
    val name: String,
    val root: File,
    val manifest: File?,
    val packageName: String?,
    val classesJar: File?,
    val resDir: File?,
    val assetsDir: File?,
    val nativeLibs: List<ApkPackager.NativeLib>,
    val libJars: List<File> = emptyList(),
)

internal object AarSupport {

    fun extract(projectDir: File, buildDir: File): List<AarLibrary> {
        val libsDir = File(projectDir, "libs")
        if (!libsDir.isDirectory) return emptyList()
        val aarFiles = libsDir.listFiles { f ->
            f.isFile && f.extension.equals("aar", ignoreCase = true)
        }?.sortedBy { it.name } ?: return emptyList()
        return extractFiles(aarFiles, File(buildDir, "aar"))
    }

    fun extractFiles(aarFiles: List<File>, destRoot: File): List<AarLibrary> {
        if (aarFiles.isEmpty()) return emptyList()
        destRoot.deleteRecursively()
        destRoot.mkdirs()
        return aarFiles.sortedBy { it.name }.mapIndexed { index, aar ->
            val base = File(destRoot, aar.nameWithoutExtension)
            val dest = (if (base.exists()) File(destRoot, "${aar.nameWithoutExtension}-$index") else base)
                .apply { mkdirs() }
            ZipExtractor.extract(aar, dest)

            val manifest = File(dest, "AndroidManifest.xml").takeIf { it.isFile }
            val packageName = manifest?.let { readPackage(it) }
            val rawClasses = File(dest, "classes.jar").takeIf { it.isFile }
            val classesJar = rawClasses?.let {
                filterRClasses(it, File(dest, "${aar.nameWithoutExtension}-classes.jar"), packageName)
            }

            AarLibrary(
                name = aar.name,
                root = dest,
                manifest = manifest,
                packageName = packageName,
                classesJar = classesJar,
                resDir = File(dest, "res").takeIf { it.isDirectory },
                assetsDir = File(dest, "assets").takeIf { it.isDirectory },
                nativeLibs = collectNativeLibs(File(dest, "jni")),
                libJars = collectLibJars(File(dest, "libs")),
            )
        }
    }

    private fun readPackage(manifest: File): String? {
        val pkg = XmlDom.parse(manifest).documentElement.getAttribute("package").trim()
        return pkg.ifBlank { null }
    }

    internal fun filterRClasses(source: File, output: File, packageName: String?): File {
        if (packageName == null) return source
        val packagePath = packageName.replace('.', '/')
        val rClass = "$packagePath/R.class"
        val rPrefix = "$packagePath/R$"
        var removed = false
        ZipFile(source).use { zip ->
            ZipOutputStream(FileOutputStream(output)).use { out ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    if (entry.name == rClass || entry.name.startsWith(rPrefix)) {
                        removed = true
                        continue
                    }
                    out.putNextEntry(
                        ZipEntry(entry.name).apply {
                            method = ZipEntry.DEFLATED
                            time = entry.time
                        },
                    )
                    zip.getInputStream(entry).use { it.copyTo(out) }
                    out.closeEntry()
                }
            }
        }
        return if (removed) {
            output
        } else {
            output.delete()
            source
        }
    }

    private fun collectLibJars(libsRoot: File): List<File> {
        if (!libsRoot.isDirectory) return emptyList()
        return libsRoot.listFiles { f -> f.isFile && f.extension == "jar" }
            ?.sortedBy { it.name }
            ?: emptyList()
    }

    private fun collectNativeLibs(jniRoot: File): List<ApkPackager.NativeLib> {
        if (!jniRoot.isDirectory) return emptyList()
        return jniRoot.listFiles()
            ?.filter { it.isDirectory }
            ?.sortedBy { it.name }
            ?.flatMap { abiDir ->
                abiDir.listFiles { f -> f.isFile && f.extension == "so" }
                    ?.sortedBy { it.name }
                    ?.map { so ->
                        val entry = "lib/${abiDir.name}/${so.name}"
                        ApkPackager.NativeLib(entry, so)
                    }
                    ?: emptyList()
            }
            ?: emptyList()
    }
}
