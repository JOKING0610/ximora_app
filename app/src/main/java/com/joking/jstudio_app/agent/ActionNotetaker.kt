package com.joking.jstudio_app.agent

import com.joking.jstudio_app.util.FileLogger

object ActionNotetaker {

    data class ActionRecord(
        val action: String,
        val target: String,
        val success: Boolean,
        val timestamp: Long = System.currentTimeMillis(),
    )

    data class TaskExperience(
        val taskPattern: String,
        val actions: List<ActionRecord>,
        val success: Boolean,
        val timestamp: Long = System.currentTimeMillis(),
    )

    private val recentActions = mutableListOf<ActionRecord>()

    private val taskExperiences = mutableMapOf<String, TaskExperience>()

    private const val MAX_RECENT_ACTIONS = 50

    private const val MAX_TASK_EXPERIENCES = 20

    fun record(action: String, target: String, success: Boolean) {
        recentActions.add(ActionRecord(action, target, success))
        if (recentActions.size > MAX_RECENT_ACTIONS) {
            recentActions.removeAt(0)
        }
        FileLogger.log("notetaker", "记录动作：$action $target ${if (success) "成功" else "失败"}")
    }

    fun saveExperience(taskPattern: String, success: Boolean) {
        if (recentActions.isEmpty()) return
        val experience = TaskExperience(
            taskPattern = taskPattern,
            actions = recentActions.toList(),
            success = success,
        )
        taskExperiences[taskPattern] = experience
        if (taskExperiences.size > MAX_TASK_EXPERIENCES) {
            val oldest = taskExperiences.minByOrNull { it.value.timestamp }
            oldest?.let { taskExperiences.remove(it.key) }
        }
        FileLogger.log("notetaker", "保存任务经验：$taskPattern ${if (success) "成功" else "失败"}（${recentActions.size} 个动作）")
    }

    fun findSimilarExperience(taskPattern: String): TaskExperience? {
        taskExperiences[taskPattern]?.let { return it }

        val keywords = taskPattern.split(" ", "，", "。", "！", "？").filter { it.length >= 2 }
        val bestMatch = taskExperiences
            .filter { it.value.success }
            .map { (pattern, experience) ->
                val overlap = keywords.count { pattern.contains(it) }
                pattern to (overlap to experience)
            }
            .filter { it.second.first > 0 }
            .maxByOrNull { it.second.first }
            ?.second?.second

        return bestMatch
    }

    fun getRecentActions(): List<ActionRecord> = recentActions.toList()

    fun clear() {
        recentActions.clear()
    }

    fun getAllExperiences(): Map<String, TaskExperience> = taskExperiences.toMap()
}
