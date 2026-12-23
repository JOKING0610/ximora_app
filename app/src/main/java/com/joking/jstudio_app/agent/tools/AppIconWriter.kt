package com.joking.jstudio_app.agent.tools

import java.io.File

internal object AppIconWriter {

    private const val PREVIEW_REL_PATH = "drawable/ic_launcher.png"

    fun write(ws: File, pngBytes: ByteArray): String? {
        val manifestFile = File(ws, "AndroidManifest.xml")
        if (!manifestFile.isFile) return null
        val manifest = try {
            manifestFile.readText()
        } catch (e: Exception) {
            return null
        }
        val ref = Regex("android:icon=\"@(\\w+)/([\\w.]+)\"").find(manifest)
        val type: String
        val name: String
        var updated = manifest
        if (ref == null) {
            type = "drawable"
            name = "ic_launcher"
            updated = manifest.replaceFirst(
                "<application",
                "<application\n        android:icon=\"@drawable/ic_launcher\"",
            )
        } else {
            type = ref.groupValues[1]
            name = ref.groupValues[2]
            val resDir = File(ws, "res")
            resDir.listFiles { f -> f.isDirectory && f.name.startsWith(type) }?.forEach { dir ->
                dir.listFiles { f -> f.name.substringBefore('.') == name }?.forEach { old ->
                    runCatching { old.delete() }
                }
            }
        }
        val roundRef = Regex("android:roundIcon=\"@[^\"]*\"")
        updated = if (roundRef.containsMatchIn(updated)) {
            updated.replace(roundRef, "android:roundIcon=\"@$type/$name\"")
        } else {
            updated.replaceFirst(
                "android:icon=\"@$type/$name\"",
                "android:icon=\"@$type/$name\"\n        android:roundIcon=\"@$type/$name\"",
            )
        }
        val relPath = "$type/$name.png"
        return try {
            val resDir = File(ws, "res")
            val iconFile = File(resDir, relPath)
            iconFile.parentFile?.mkdirs()
            iconFile.writeBytes(pngBytes)
            if (updated != manifest) manifestFile.writeText(updated)
            if (relPath != PREVIEW_REL_PATH) {
                val preview = File(resDir, PREVIEW_REL_PATH)
                preview.parentFile?.mkdirs()
                preview.writeBytes(pngBytes)
            }
            relPath
        } catch (e: Exception) {
            null
        }
    }
}
