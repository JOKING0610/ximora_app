package com.joking.jstudio_app.builder.build

import com.joking.jstudio_app.core.localizedText
import java.io.File

internal object BuildWarnings {

    private val FACTORY_OF = Regex("""\b(List|Map|Set)\.of\s*\(""")

    fun collect(
        sources: List<File>,
        minSdk: Int,
        manifest: File,
    ): List<String> {
        val texts = sources.mapNotNull { file ->
            runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        }
        val warnings = mutableListOf<String>()
        if (minSdk < 26 && texts.any { it.contains("java.time") }) {
            warnings += localizedText(
                "minSdk=$minSdk 但源码使用了 java.time（API 26+），Android 7.x 设备会运行崩溃；请提高 min_sdk 或做版本判断。",
                "minSdk=$minSdk but the code uses java.time (API 26+); it will crash on Android 7.x. Raise min_sdk or add version checks.",
            )
        }
        if (minSdk < 30 && texts.any { FACTORY_OF.containsMatchIn(it) }) {
            warnings += localizedText(
                "minSdk=$minSdk 但源码使用了 List.of / Map.of / Set.of（API 30+），低版本设备会运行崩溃；请改用 Arrays.asList / Collections 或提高 min_sdk。",
                "minSdk=$minSdk but the code uses List.of / Map.of / Set.of (API 30+); older devices will crash. Use Arrays.asList / Collections or raise min_sdk.",
            )
        }
        if (minSdk < 24 && texts.any { it.contains("java.util.stream") }) {
            warnings += localizedText(
                "minSdk=$minSdk 但源码使用了 java.util.stream（API 24+），低于 API 24 的设备会运行崩溃。",
                "minSdk=$minSdk but the code uses java.util.stream (API 24+); devices below API 24 will crash.",
            )
        }
        if (!hasLauncherActivity(manifest)) {
            warnings += localizedText(
                "清单中没有找到 MAIN/LAUNCHER 启动 Activity，安装后可能无法从桌面启动。",
                "No MAIN/LAUNCHER activity found in the manifest; the app may not launch from the launcher.",
            )
        }
        return warnings
    }

    private fun hasLauncherActivity(manifest: File): Boolean = runCatching {
        val doc = XmlDom.parse(manifest)
        val app = XmlDom.children(doc.documentElement)
            .firstOrNull { it.tagName == "application" }
            ?: return@runCatching false
        XmlDom.children(app).any { component ->
            if (component.tagName != "activity" && component.tagName != "activity-alias") return@any false
            XmlDom.children(component).any { filter ->
                filter.tagName == "intent-filter" &&
                    XmlDom.children(filter).any {
                        it.tagName == "action" && it.getAttributeNS(ANDROID_NS, "name") == "android.intent.action.MAIN"
                    } &&
                    XmlDom.children(filter).any {
                        it.tagName == "category" &&
                            it.getAttributeNS(ANDROID_NS, "name") == "android.intent.category.LAUNCHER"
                    }
            }
        }
    }.getOrDefault(true)

    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
}
