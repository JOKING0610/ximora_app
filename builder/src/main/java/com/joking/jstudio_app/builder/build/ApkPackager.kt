package com.joking.jstudio_app.builder.build

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

internal object ApkPackager {

    const val CLASSES_DEX = "classes.dex"

    data class NativeLib(val entryName: String, val file: File)

    fun packageApk(
        unsignedApk: File,
        dexFiles: List<File>,
        assetRoots: List<File>,
        nativeLibs: List<NativeLib>,
        output: File,
    ) {
        val dexByName = dexFiles.filter { it.isFile }.associateBy { it.name }
        require(dexByName.containsKey(CLASSES_DEX)) { "missing $CLASSES_DEX" }
        if (output.exists()) output.delete()
        ZipFile(unsignedApk).use { zip ->
            ZipOutputStream(FileOutputStream(output)).use { out ->
                val written = HashSet<String>()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val copy = ZipEntry(entry.name)
                    copy.time = entry.time
                    copy.extra = entry.extra
                    if (entry.method == ZipEntry.STORED) {
                        copy.method = ZipEntry.STORED
                        copy.size = entry.size
                        copy.compressedSize = entry.compressedSize
                        copy.crc = entry.crc
                    } else {
                        copy.method = ZipEntry.DEFLATED
                    }
                    out.putNextEntry(copy)
                    zip.getInputStream(entry).use { it.copyTo(out) }
                    out.closeEntry()
                    written += entry.name
                }

                dexByName.values.sortedBy { it.name }.forEach { dex ->
                    if (written.add(dex.name)) {
                        out.putNextEntry(
                            ZipEntry(dex.name).apply {
                                method = ZipEntry.DEFLATED
                                time = System.currentTimeMillis()
                            },
                        )
                        dex.inputStream().use { it.copyTo(out) }
                        out.closeEntry()
                    }
                }

                assetRoots.filter { it.isDirectory }.forEach { assetsDir ->
                    val rootPrefix = assetsDir.canonicalPath + File.separator
                    assetsDir.walkTopDown()
                        .filter { it.isFile }
                        .sortedBy { it.path }
                        .forEach { f ->
                            val rel = f.canonicalPath.removePrefix(rootPrefix).replace(File.separatorChar, '/')
                            val name = "assets/$rel"
                            if (written.add(name)) {
                                out.putNextEntry(
                                    ZipEntry(name).apply {
                                        method = ZipEntry.DEFLATED
                                        time = f.lastModified()
                                    },
                                )
                                f.inputStream().use { it.copyTo(out) }
                                out.closeEntry()
                            }
                        }
                }

                nativeLibs.forEach { lib ->
                    if (!lib.file.isFile || !written.add(lib.entryName)) return@forEach
                    out.putNextEntry(
                        ZipEntry(lib.entryName).apply {
                            method = ZipEntry.DEFLATED
                            time = lib.file.lastModified()
                        },
                    )
                    lib.file.inputStream().use { it.copyTo(out) }
                    out.closeEntry()
                }
            }
        }
    }
}
