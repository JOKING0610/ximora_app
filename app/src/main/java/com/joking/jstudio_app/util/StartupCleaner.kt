package com.joking.jstudio_app.util

import android.content.Context
import java.io.File

object StartupCleaner {

    private val CACHE_TEMP_PREFIXES = listOf(
        "toolchain-",
        "node-runtime-",
        "update-",
    )

    fun clean(context: Context) {
        runCatching {
            val cache = context.cacheDir
            cache.listFiles()?.forEach { f ->
                val name = f.name
                if (f.isFile && (name.endsWith(".zip") || name.endsWith(".apk")) &&
                    CACHE_TEMP_PREFIXES.any { name.startsWith(it) }
                ) {
                    f.delete()
                }
            }
            File(cache, "toolchain-probe").deleteRecursively()
            listOf(
                File(File(context.filesDir, "builder"), "toolchain"),
                File(context.filesDir, "node-runtime"),
            ).forEach { base ->
                base.listFiles()?.forEach { d ->
                    if (d.isDirectory && d.name.startsWith(".staging")) d.deleteRecursively()
                }
            }
        }
    }
}
