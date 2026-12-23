package com.joking.jstudio_app.agent

import com.joking.jstudio_app.service.ScreenSnapshot
import com.joking.jstudio_app.service.StarAccessibilityService
import com.joking.jstudio_app.util.FileLogger

object ActionReflector {

    enum class Outcome {
        SUCCESS,
        FAILURE,
        UNCERTAIN,
    }

    fun reflect(
        before: ScreenSnapshot,
        after: ScreenSnapshot,
        actionDescription: String,
    ): Outcome {
        if (before.packageName != after.packageName) {
            FileLogger.log("reflector", "包名变化：${before.packageName} → ${after.packageName}，判定成功")
            return Outcome.SUCCESS
        }

        if (before.activityName != after.activityName && after.activityName.isNotBlank()) {
            FileLogger.log("reflector", "Activity 变化：${before.activityName} → ${after.activityName}，判定成功")
            return Outcome.SUCCESS
        }

        val nodeCountDiff = after.nodes.size - before.nodes.size
        if (nodeCountDiff > 5 || nodeCountDiff < -5) {
            FileLogger.log("reflector", "节点数量变化：${before.nodes.size} → ${after.nodes.size}，判定成功")
            return Outcome.SUCCESS
        }

        val beforeText = before.nodes.joinToString(" ") { it.label() }
        val afterText = after.nodes.joinToString(" ") { it.label() }
        if (beforeText != afterText) {
            FileLogger.log("reflector", "文本内容变化，判定成功")
            return Outcome.SUCCESS
        }

        if (before.nodes.size == after.nodes.size &&
            beforeText == afterText &&
            before.activityName == after.activityName
        ) {
            FileLogger.log("reflector", "界面完全没变，判定失败")
            return Outcome.FAILURE
        }

        FileLogger.log("reflector", "界面有变化但不确定是否达到目标")
        return Outcome.UNCERTAIN
    }

    fun isUnchanged(before: ScreenSnapshot, after: ScreenSnapshot): Boolean {
        if (before.packageName != after.packageName) return false
        if (before.activityName != after.activityName) return false
        if (before.nodes.size != after.nodes.size) return false
        val beforeText = before.nodes.joinToString(" ") { it.label() }
        val afterText = after.nodes.joinToString(" ") { it.label() }
        return beforeText == afterText
    }

    fun similarity(a: ScreenSnapshot, b: ScreenSnapshot): Double {
        if (a.packageName != b.packageName) return 0.0
        if (a.nodes.isEmpty() && b.nodes.isEmpty()) return 1.0
        if (a.nodes.isEmpty() || b.nodes.isEmpty()) return 0.0

        val aLabels = a.nodes.map { it.label() }.toSet()
        val bLabels = b.nodes.map { it.label() }.toSet()
        val intersection = aLabels.intersect(bLabels).size
        val union = aLabels.union(bLabels).size
        return if (union == 0) 1.0 else intersection.toDouble() / union
    }
}
