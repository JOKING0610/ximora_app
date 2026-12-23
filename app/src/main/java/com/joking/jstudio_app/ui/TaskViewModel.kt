package com.joking.jstudio_app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.joking.jstudio_app.R
import com.joking.jstudio_app.data.SessionRepository
import com.joking.jstudio_app.data.TaskEntity
import com.joking.jstudio_app.data.TaskRepository
import com.joking.jstudio_app.data.TaskRunEntity
import com.joking.jstudio_app.data.TaskSchedule
import com.joking.jstudio_app.data.TaskScheduleCodec
import com.joking.jstudio_app.service.TaskFireResult
import com.joking.jstudio_app.service.TaskScheduler
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TaskViewModel(app: Application) : AndroidViewModel(app) {

    private val appContext = app.applicationContext
    private val repo = TaskRepository.getInstance(appContext)

    val tasks: StateFlow<List<TaskEntity>> = repo.tasks
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _detailTaskId = MutableStateFlow<String?>(null)
    val detailTaskId: StateFlow<String?> = _detailTaskId.asStateFlow()

    val detailTask: StateFlow<TaskEntity?> = combine(_detailTaskId, tasks) { id, list ->
        id?.let { taskId -> list.firstOrNull { it.id == taskId } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val runs: StateFlow<List<TaskRunEntity>> = _detailTaskId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repo.runs(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun openDetail(id: String) {
        _detailTaskId.value = id
    }

    fun closeDetail() {
        _detailTaskId.value = null
    }

    fun clearNotice() {
        _notice.value = null
    }

    fun create(title: String, prompt: String, schedule: TaskSchedule) {
        val p = prompt.trim()
        if (p.isEmpty()) return
        viewModelScope.launch {
            try {
                val id = repo.create(
                    prompt = p,
                    title = normalizedTitle(title, p),
                    schedule = schedule,
                )
                repo.get(id)?.let { TaskScheduler.schedule(appContext, it) }
                _notice.value = appContext.getString(R.string.task_notice_created)
                _detailTaskId.value = id
            } catch (e: Exception) {
                FileLogger.logError("task", "创建任务失败：${e.message}", e)
                _notice.value = appContext.getString(R.string.task_save_failed, e.message.orEmpty())
            }
        }
    }

    fun update(task: TaskEntity, title: String, prompt: String, schedule: TaskSchedule) {
        val p = prompt.trim()
        if (p.isEmpty()) return
        viewModelScope.launch {
            try {
                val saved = repo.update(
                    task.copy(
                        title = normalizedTitle(title, p) ?: task.title,
                        prompt = p,
                        schedule = TaskScheduleCodec.encode(schedule),
                    ),
                )
                TaskScheduler.schedule(appContext, saved)
                _notice.value = appContext.getString(R.string.task_notice_saved)
            } catch (e: Exception) {
                FileLogger.logError("task", "保存任务失败：${e.message}", e)
                _notice.value = appContext.getString(R.string.task_save_failed, e.message.orEmpty())
            }
        }
    }

    fun setEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch {
            try {
                val task = repo.setEnabled(id, enabled) ?: return@launch
                if (enabled) TaskScheduler.schedule(appContext, task)
                else TaskScheduler.cancel(appContext, id)
            } catch (e: Exception) {
                FileLogger.logError("task", "切换任务启用状态失败：${e.message}", e)
            }
        }
    }

    fun runNow(id: String) {
        viewModelScope.launch {
            when (TaskScheduler.runNow(appContext, id)) {
                TaskFireResult.DELIVERED ->
                    _notice.value = appContext.getString(R.string.task_notice_delivered)
                TaskFireResult.QUEUED ->
                    _notice.value = appContext.getString(R.string.task_notice_queued)
                TaskFireResult.IGNORED ->
                    _notice.value = appContext.getString(R.string.task_notice_missing)
            }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            try {
                TaskScheduler.cancel(appContext, id)
                repo.delete(id)
                if (_detailTaskId.value == id) _detailTaskId.value = null
                _notice.value = appContext.getString(R.string.task_notice_deleted)
            } catch (e: Exception) {
                FileLogger.logError("task", "删除任务失败：${e.message}", e)
            }
        }
    }

    private fun normalizedTitle(title: String, prompt: String): String? {
        val t = title.trim().takeIf { it.isNotEmpty() }
            ?: SessionRepository.normalizeTitle(prompt)
            ?: return null
        return t.take(TaskRepository.TITLE_MAX_CHARS)
    }
}
