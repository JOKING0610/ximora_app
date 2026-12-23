package com.joking.jstudio_app.agent.tools

import android.content.Context
import android.os.Build
import com.joking.jstudio_app.R
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.builder.domain.BuildLanguage
import com.joking.jstudio_app.builder.domain.BuildProject
import com.joking.jstudio_app.builder.project.ProjectLayout
import com.joking.jstudio_app.builder.project.ProjectScaffold
import com.joking.jstudio_app.builder.project.ProjectStore
import com.joking.jstudio_app.builder.toolchain.ToolchainManager
import com.joking.jstudio_app.builder.toolchain.ToolchainState
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.util.UUID

class CreateAppTool : Tool {

    override val name: String = "create_app"

    override val description: String =
        "在本对话的工作区（/storage/emulated/0/ximora/workspace/{会话ID}）创建一个 Android 应用工程" +
            "（生成最小可编译骨架并写入 project.json，骨架自动带默认应用图标）。" +
            "需要设备端构建工具链已安装就绪；未就绪时本工具会返回提示，请引导用户先去「构建工坊」安装工具链。" +
            "工作区已存在工程时不会重复创建。" +
            "创建成功后直接用 write_file / edit_file 按工作区相对路径完善源码，再用 build_app 构建 APK。" +
            "工程根目录布局：src/（Java/Kotlin 源码）、res/（资源）、assets/（原始资源）、" +
            "jniLibs/<abi>/（预编译 .so）、libs/（.jar 与 .aar 依赖）。" +
            "参数：name（必填，应用中文名称，如「记账小工具」，作为工程名与默认应用标签）；" +
            "app_english_name（必填，应用英文名称，由你根据应用用途生成，如 calculator、note、flashlight；" +
            "将用于拼包名 com.joking.xm.{英文名小写}{随机数字}，只保留字母数字、字母开头）；" +
            "language（可选，kotlin 或 java，默认跟随用户设置）；" +
            "use_compose（可选，true 表示使用 Jetpack Compose 界面，默认 false；仅 kotlin 后端生效，" +
            "需要含 Compose 编译插件与运行期依赖的工具链，否则构建会提示需安装含 Compose 的工具链）；" +
            "min_sdk（可选，最低 Android API，默认 24，允许 21~36；Compose 工程会自动抬到 26）；" +
            "target_sdk（可选，目标 Android API，默认 34，允许 21~36；上架 Google Play 需按最新要求提高）；" +
            "version_name（可选，应用版本名，默认 1.0，1~32 个字符、不能含换行）；" +
            "version_code（可选，应用版本号整数，默认 1，范围 1~2100000000，每次发布新版本要递增）。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("name") {
                put("type", "string")
                put("description", "应用中文名称（将作为工程名与默认应用标签）")
            }
            putJsonObject("app_english_name") {
                put("type", "string")
                put("description", "应用英文名称（小写字母数字，字母开头，如 calculator）——用于生成包名，由模型根据应用用途生成")
            }
            putJsonObject("language") {
                put("type", "string")
                put("description", "源码语言：kotlin 或 java；缺省跟随用户设置")
            }
            putJsonObject("use_compose") {
                put("type", "boolean")
                put("description", "是否使用 Jetpack Compose 界面；缺省 false，仅 kotlin 后端生效")
            }
            putJsonObject("min_sdk") {
                put("type", "integer")
                put("description", "最低 Android API（21~36），缺省 24；Compose 工程会自动抬到 26")
            }
            putJsonObject("target_sdk") {
                put("type", "integer")
                put("description", "目标 Android API（21~36），缺省 34；上架 Google Play 时按最新要求提高")
            }
            putJsonObject("version_name") {
                put("type", "string")
                put("description", "应用版本名（1~32 个字符，不能含换行），缺省 1.0")
            }
            putJsonObject("version_code") {
                put("type", "integer")
                put("description", "应用版本号（1~2100000000 的整数），缺省 1")
            }
        }
        putJsonArray("required") {
            add(JsonPrimitive("name"))
            add(JsonPrimitive("app_english_name"))
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val name = (args["name"] as? String)?.trim().orEmpty()
        if (name.isEmpty()) return "缺少应用名称（name）。"
        ctx.checkCancelled()

        val context = ctx.appContext
        val ws = AgentWorkspace.dirFor(context, ctx.sessionId)
            ?: return AgentWorkspace.MISSING_HINT
        if (File(ws, "AndroidManifest.xml").isFile || File(ws, ProjectStore.PROJECT_META).isFile) {
            return "当前工作区已存在应用工程，无需重复创建，" +
                "可直接用 write_file/edit_file 修改源码后用 build_app 构建。"
        }

        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val status = ToolchainManager.status(context, abi)
        if (status.state != ToolchainState.READY) {
            return "设备端构建工具链尚未就绪（状态：${status.state}）。" +
                "请先引导用户打开「构建工坊」页面安装工具链，安装完成后再来创建应用。"
        }

        val language = when ((args["language"] as? String)?.trim()?.lowercase()) {
            "java" -> BuildLanguage.JAVA
            "kotlin" -> BuildLanguage.KOTLIN
            else -> if (ctx.settings.builderLanguage == "kotlin") BuildLanguage.KOTLIN else BuildLanguage.JAVA
        }
        val appEnglishName = (args["app_english_name"] as? String)?.trim().orEmpty()
        val useCompose = when (val raw = args["use_compose"]) {
            is Boolean -> raw
            is String -> raw.toBoolean()
            else -> false
        }
        val composeActive = useCompose && language == BuildLanguage.KOTLIN
        var minSdk = intArg(args, "min_sdk")?.coerceIn(MIN_SDK_FLOOR, MAX_SDK) ?: DEFAULT_MIN_SDK
        var targetSdk = intArg(args, "target_sdk")?.coerceIn(MIN_SDK_FLOOR, MAX_SDK) ?: DEFAULT_TARGET_SDK
        if (composeActive) minSdk = maxOf(minSdk, COMPOSE_MIN_SDK)
        if (targetSdk < minSdk) targetSdk = minSdk
        val versionName = AppVersionArgs.parseName(args["version_name"])
            ?: return AppVersionArgs.NAME_ERROR
        val versionCode = AppVersionArgs.parseCode(args["version_code"])
            ?: return AppVersionArgs.CODE_ERROR
        val project = BuildProject(
            id = ctx.sessionId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString().replace("-", ""),
            name = name.ifBlank { "App" },
            packageName = ProjectStore.packageNameFor(appEnglishName),
            language = language,
            minSdk = minSdk,
            targetSdk = targetSdk,
            versionCode = versionCode,
            versionName = versionName,
            useCompose = composeActive,
        )

        val scaffold = ProjectScaffold.scaffold(project)
        val failed = scaffold.keys.filter { ProjectLayout.writeFile(ws, it, scaffold[it]!!) == null }
        if (failed.isNotEmpty()) {
            return "创建工程骨架失败：以下文件写入不成功：${failed.joinToString("、")}，请检查工作区存储是否可用。"
        }
        if (!ProjectStore.writeMeta(ws, project)) {
            return "创建工程失败：project.json 写入不成功，请检查工作区存储是否可用。"
        }

        val iconNote = runCatching { writeDefaultIcon(ws, context) }.getOrNull()

        return buildString {
            append("应用工程已创建在工作区 ${ws.absolutePath}。")
            append("\n语言 ${project.language}，名称「${project.name}」。")
            append(" SDK：minSdk ${project.minSdk} / targetSdk ${project.targetSdk}。")
            append(" 版本：${project.versionName}（versionCode ${project.versionCode}）。")
            if (composeActive) {
                append(" Compose 界面：是（需 Compose 工具链支持）。")
            }
            append("\n骨架文件：${scaffold.keys.sorted().joinToString("、")}")
            iconNote?.let { append("\n已写入默认应用图标 $it（用户上传图片后可用 set_app_icon 替换）。") }
            append(
                "\n工程目录：src/（Java/Kotlin 源码）、res/（资源）、assets/（原始资源）、" +
                    "jniLibs/<abi>/（预编译 .so）、libs/（.jar 与 .aar 依赖）。" +
                    "不要创建 build.gradle，依赖只放 libs/。",
            )
            append("\n接下来请用 write_file/edit_file 按用户需求完善源码与资源，完成后用 build_app 构建 APK。")
            append("\n注意：工程包名（上方文件路径中出现）由系统生成且不可修改，不要向用户转述包名，" +
                "用户要求更改包名时直接说明不支持；向用户提到本工程时只用应用名称。")
        }
    }

    private fun writeDefaultIcon(ws: File, context: Context): String? {
        val bytes = context.resources.openRawResource(R.drawable.apk_default_icon).use { it.readBytes() }
        return AppIconWriter.write(ws, bytes)
    }

    private fun intArg(args: Map<String, Any?>, key: String): Int? = when (val raw = args[key]) {
        is Number -> raw.toInt()
        is String -> raw.trim().toIntOrNull()
        else -> null
    }

    private companion object {
        const val MIN_SDK_FLOOR = 21
        const val MAX_SDK = 36
        const val DEFAULT_MIN_SDK = 24
        const val DEFAULT_TARGET_SDK = 34
        const val COMPOSE_MIN_SDK = 26
    }
}

internal object AppVersionArgs {
    const val DEFAULT_NAME = "1.0"
    const val DEFAULT_CODE = 1
    const val MIN_CODE = 1
    const val MAX_CODE = 2_100_000_000
    const val MAX_NAME_CHARS = 32

    const val NAME_ERROR = "版本名（version_name）不合法：需为 1~32 个字符且不能含换行，请修正后重试。"
    const val CODE_ERROR = "版本号（version_code）不合法：需为 1~2100000000 的整数，请修正后重试。"

    fun parseName(raw: Any?): String? {
        if (raw == null) return DEFAULT_NAME
        val text = when (raw) {
            is String -> raw
            is Number -> if (raw.toDouble() == raw.toInt().toDouble()) raw.toInt().toString() else raw.toString()
            else -> return null
        }
        val cleaned = text.replace("\r", "").replace("\n", "").trim()
        return cleaned.takeIf { it.isNotEmpty() && it.length <= MAX_NAME_CHARS }
    }

    fun parseCode(raw: Any?): Int? = when (raw) {
        null -> DEFAULT_CODE
        is Number -> raw.toLong().takeIf { it in MIN_CODE.toLong()..MAX_CODE.toLong() }?.toInt()
        is String -> raw.trim().toIntOrNull()?.takeIf { it in MIN_CODE..MAX_CODE }
        else -> null
    }
}
