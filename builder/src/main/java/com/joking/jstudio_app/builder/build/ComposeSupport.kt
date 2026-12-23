package com.joking.jstudio_app.builder.build

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

internal object ComposeSupport {

    internal val REQUIRED_ANDROID_RUNTIME = listOf(
        "androidx/compose/ui/platform/AndroidComposeView.class",
        "androidx/compose/ui/platform/AndroidUiDispatcher.class",
        "androidx/compose/ui/platform/ComposeView.class",
        "androidx/compose/ui/platform/WindowRecomposer_androidKt.class",
    )

    private val VERSIONED = Regex("""-\d+(\.\d+)+""")

    fun missingAndroidRuntime(libs: List<File>, aars: List<File> = emptyList()): List<String> {
        if (libs.isEmpty() && aars.isEmpty()) return REQUIRED_ANDROID_RUNTIME
        val found = HashSet<String>()
        libs.filter { it.isFile }.forEach { jar -> scanJarEntries(jar, found) }
        aars.filter { it.isFile }.forEach { aar ->
            runCatching {
                ZipFile(aar).use { zip ->
                    val classes = zip.getEntry("classes.jar") ?: return@use
                    zip.getInputStream(classes).use { input ->
                        java.util.zip.ZipInputStream(input).use { nested ->
                            var entry = nested.nextEntry
                            while (entry != null) {
                                if (entry.name in REQUIRED_ANDROID_RUNTIME) found += entry.name
                                entry = nested.nextEntry
                            }
                        }
                    }
                }
            }
        }
        return REQUIRED_ANDROID_RUNTIME.filterNot { it in found }
    }

    private fun scanJarEntries(jar: File, found: MutableSet<String>) {
        runCatching {
            ZipFile(jar).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    if (name in REQUIRED_ANDROID_RUNTIME) found += name
                }
            }
        }
    }

    fun mergeLibs(libs: List<File>, output: File): File? {
        val jars = libs.filter { it.isFile }
            .sortedWith(
                compareBy<File> { if (VERSIONED.containsMatchIn(it.name)) 0 else 1 }
                    .thenBy { it.name },
            )
        if (jars.isEmpty()) return null
        if (output.exists()) output.delete()
        val written = HashSet<String>()
        ZipOutputStream(FileOutputStream(output)).use { out ->
            jars.forEach { jar ->
                ZipFile(jar).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        if (entry.isDirectory) continue
                        val name = entry.name
                        if (!name.endsWith(".class") || name == "module-info.class") continue
                        if (!written.add(name)) continue
                        out.putNextEntry(
                            ZipEntry(name).apply {
                                method = ZipEntry.DEFLATED
                                time = entry.time
                            },
                        )
                        zip.getInputStream(entry).use { it.copyTo(out) }
                        out.closeEntry()
                    }
                }
            }
        }
        return output
    }
}
