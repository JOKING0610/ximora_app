package com.joking.jstudio_app.agent.tools

import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.bridge.NodeRuntimeManager
import com.joking.jstudio_app.bridge.NodeWebBridge
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File

class WebServiceTool : Tool {

    override val name: String = "start_web_service"

    override val description: String =
        "控制应用内嵌的本地网页服务（Node.js + Express，监听 127.0.0.1:3000，仅本机可访问）。" +
            "action=start 启动服务；action=stop 停止服务；action=status 查询运行状态与端口；" +
            "action=serveDir 把一个已存在的静态页面目录挂载到服务上（需 dir=目录绝对路径、" +
            "name=访问别名），成功后返回可访问的 URL（如 http://127.0.0.1:3000/generated/demo/）。" +
            "典型工作流：先用 write_file 把 HTML/CSS/JS 页面写入会话工作区目录 → serveDir 挂载该目录 → " +
            "把返回的 URL 告诉用户（用户点链接即可在内置浏览器打开）；" +
            "也可以用 browser_open 打开该 URL 并 browser_screenshot 检查页面渲染效果。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                putJsonArray("enum") {
                    add(JsonPrimitive("start"))
                    add(JsonPrimitive("stop"))
                    add(JsonPrimitive("status"))
                    add(JsonPrimitive("serveDir"))
                }
                put("description", "操作类型：start / stop / status / serveDir")
            }
            putJsonObject("dir") {
                put("type", "string")
                put("description", "action=serveDir 时必填：要挂载的静态页面目录绝对路径（必须已存在）")
            }
            putJsonObject("name") {
                put("type", "string")
                put("description", "action=serveDir 时必填：访问别名（字母数字-_），URL 为 /generated/<name>/")
            }
        }
        putJsonArray("required") {
            add(JsonPrimitive("action"))
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val action = (args["action"] as? String)?.trim()?.lowercase() ?: "status"
        ctx.checkCancelled()
        if (!NodeWebBridge.SERVICE_ENABLED) {
            return "本地网页服务暂时停用。"
        }
        if (!NodeRuntimeManager.isUsable(ctx.appContext)) {
            return "本地网页服务不可用：尚未安装 Node.js 运行包。请引导用户到「设置 → 拓展包」导入运行包 zip 或在线安装，完成后重试。"
        }
        ctx.emitProgress("控制本地网页服务（$action）", null)
        if (!NodeWebBridge.ensureNodeReady()) {
            return "本地网页服务启动失败（等待 30 秒仍未就绪），请稍后重试。"
        }
        ctx.checkCancelled()
        return when (action) {
            "start" -> {
                val reply = NodeWebBridge.controlWebServer("start")
                "网页服务启动指令已执行：$reply（服务地址 ${NodeWebBridge.WEB_URL}）"
            }
            "stop" -> {
                val reply = NodeWebBridge.controlWebServer("stop")
                "网页服务停止指令已执行：$reply。注意：停止后应用界面（React WebView）将无法刷新，必要时尽快 start 恢复。"
            }
            "servedir" -> {
                val dir = (args["dir"] as? String)?.trim().orEmpty()
                val name = (args["name"] as? String)?.trim().orEmpty()
                if (dir.isEmpty() || name.isEmpty()) {
                    return "serveDir 需要 dir（页面目录绝对路径）与 name（访问别名）两个参数。"
                }
                val f = File(dir)
                if (!f.isDirectory) {
                    return "目录不存在或不是文件夹：$dir（请先用 write_file 生成页面文件）"
                }
                val reply = NodeWebBridge.controlWebServer("serveDir", dir = dir, name = name)
                "目录挂载结果：$reply\n" +
                    "请使用结果里的 url（/generated/ 开头）访问该页面；根路径 / 是应用自身界面，不是这个页面。"
            }
            else -> {
                val reply = NodeWebBridge.controlWebServer("status")
                "网页服务状态：$reply"
            }
        }
    }
}
