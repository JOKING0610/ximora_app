package com.joking.jstudio_app.device.root

import com.joking.jstudio_app.core.localizedText
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal object DeviceCommands {
    fun run(vararg arguments: String): String {
        val process = ProcessBuilder(*arguments).redirectErrorStream(true).start()
        val reader = Executors.newSingleThreadExecutor()
        val output = reader.submit<String> {
            process.inputStream.bufferedReader().use { it.readText() }
        }
        try {
            check(process.waitFor(10, TimeUnit.SECONDS)) { localizedText("设备命令超时：${arguments.first()}", "Device command timed out: ${arguments.first()}") }
            val text = output.get(2, TimeUnit.SECONDS)
            check(process.exitValue() == 0 && !text.contains("Error:") && !text.contains("Exception")) {
                text.take(1000).ifBlank { localizedText("设备命令失败：${process.exitValue()}", "Device command failed: ${process.exitValue()}") }
            }
            return text
        } finally {
            process.destroy()
            output.cancel(true)
            reader.shutdownNow()
        }
    }

    fun packageDisplays(dump: String, packageName: String): Set<Int> {
        check(Regex("(?m)^\\s*Display #0").containsMatchIn(dump)) { localizedText("无法识别任务显示归属，停止启动应用", "Could not determine the task display; app launch stopped.") }
        var display: Int? = null
        val result = mutableSetOf<Int>()
        val activity = Regex("\\b${Regex.escape(packageName)}/")
        for (line in dump.lineSequence()) {
            if (line.trimStart().startsWith("Resumed activities in task display areas")) break
            Regex("^\\s*Display #(\\d+)").find(line)?.let { display = it.groupValues[1].toInt() }
            if (line.contains("ActivityRecord{") && activity.containsMatchIn(line)) {
                display?.let(result::add)
            }
        }
        return result
    }

    fun packageWindowDisplays(dump: String, packageName: String): Set<Int> {
        check(Regex("(?m)^\\s*Display: mDisplayId=\\d+\\b").containsMatchIn(dump)) {
            localizedText("无法识别窗口显示归属，停止启动应用", "Could not determine the window display; app launch stopped.")
        }
        var display: Int? = null
        val result = mutableSetOf<Int>()
        for (line in dump.lineSequence()) {
            Regex("^\\s*Display: mDisplayId=(\\d+)\\b").find(line)?.let {
                display = it.groupValues[1].toInt()
            }
            if (line.contains(packageName)) display?.let(result::add)
        }
        return result
    }

    fun browserDisplays(dump: String): Set<Int> = packageDisplays(dump, "com.android.browser")
}
