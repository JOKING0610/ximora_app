package com.joking.jstudio_app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.joking.jstudio_app.R
import com.joking.jstudio_app.agent.CronParser
import com.joking.jstudio_app.data.SchedulePresets
import com.joking.jstudio_app.data.TaskEntity
import com.joking.jstudio_app.data.TaskRepository
import com.joking.jstudio_app.data.TaskRunEntity
import com.joking.jstudio_app.data.TaskRunStatus
import com.joking.jstudio_app.data.TaskSchedule
import com.joking.jstudio_app.data.TaskScheduleCodec
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.LocalUiStyle
import com.joking.jstudio_app.ui.theme.UiStyle
import com.joking.jstudio_app.ui.theme.neumorphicRaised
import com.joking.jstudio_app.ui.theme.rememberNeuShadowStyle
import com.joking.jstudio_app.ui.theme.rememberOverlayGlassMaterial
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import androidx.compose.ui.graphics.vector.rememberVectorPainter

internal const val TASKS_FEATURE_ENABLED = true

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskScreen(
    viewModel: TaskViewModel = viewModel(),
    onBack: () -> Unit,
    onOpenSession: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val detailId by viewModel.detailTaskId.collectAsStateWithLifecycle()
    val runs by viewModel.runs.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val detailTask = detailId?.let { id -> tasks.firstOrNull { it.id == id } }
    val listState = rememberLazyListState()
    var showCreate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TaskEntity?>(null) }
    var deleting by remember { mutableStateOf<TaskEntity?>(null) }
    val titleNewTask = stringResource(R.string.task_new)
    val labelCreate = stringResource(R.string.task_create)
    val labelSave = stringResource(R.string.task_save)
    val labelCancel = stringResource(R.string.task_cancel)

    BackHandler(enabled = detailTask == null, onBack = onBack)
    BackHandler(enabled = detailTask != null) { viewModel.closeDetail() }
    LaunchedEffect(notice) {
        notice?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearNotice()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            val dark = isDark()
            val barGlass = rememberOverlayGlassMaterial(dark, RectangleShape)
            TopAppBar(
                title = {
                    Text(
                        detailTask?.title ?: stringResource(R.string.task_title),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (detailTask != null) viewModel.closeDetail() else onBack() }) {
                        Icon(Icons.Filled.ArrowBack, stringResource(R.string.task_back))
                    }
                },
                actions = {
                    if (detailTask == null) {
                        IconButton(onClick = { showCreate = true }) {
                            Icon(rememberVectorPainter(Icons.Filled.Add), titleNewTask)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = barGlass.fill),
                modifier = Modifier.then(barGlass.modifier),
            )
        },
    ) { innerPadding ->
        Box(
            Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (detailTask != null) {
                TaskDetail(
                    task = detailTask,
                    runs = runs,
                    contentPadding = innerPadding,
                    onToggle = { viewModel.setEnabled(detailTask.id, it) },
                    onRunNow = { viewModel.runNow(detailTask.id) },
                    onEdit = { editing = detailTask },
                    onDelete = { deleting = detailTask },
                    onOpenSession = onOpenSession,
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (tasks.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 28.dp, vertical = 40.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    stringResource(R.string.task_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = xmMuted(isDark()),
                                )
                                Spacer(Modifier.height(12.dp))
                                TextButton(onClick = { showCreate = true }) {
                                    Text(stringResource(R.string.task_new), color = xmPrimary(isDark()))
                                }
                            }
                        }
                    }
                    items(tasks, key = { it.id }) { task ->
                        TaskCard(
                            task = task,
                            onOpen = { viewModel.openDetail(task.id) },
                            onToggle = { viewModel.setEnabled(task.id, it) },
                            onRunNow = { viewModel.runNow(task.id) },
                            onEdit = { editing = task },
                            onDelete = { deleting = task },
                            onOpenSession = onOpenSession,
                        )
                    }
                }
            }
        }
    }

    if (showCreate) {
        TaskEditDialog(
            dialogTitle = titleNewTask,
            confirmLabel = labelCreate,
            initial = null,
            onDismiss = { showCreate = false },
            onConfirm = { title, prompt, schedule ->
                showCreate = false
                viewModel.create(title, prompt, schedule)
            },
        )
    }
    editing?.let { task ->
        TaskEditDialog(
            dialogTitle = stringResource(R.string.task_edit),
            confirmLabel = labelSave,
            initial = task,
            onDismiss = { editing = null },
            onConfirm = { title, prompt, schedule ->
                editing = null
                viewModel.update(task, title, prompt, schedule)
            },
        )
    }
    deleting?.let { task ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.task_delete_title)) },
            text = { Text(stringResource(R.string.task_delete_desc, task.title)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    viewModel.delete(task.id)
                }) { Text(stringResource(R.string.task_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(labelCancel) } },
        )
    }
}

@Composable
private fun TaskCard(
    task: TaskEntity,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenSession: (String) -> Unit,
) {
    val dark = isDark()
    val schedule = TaskScheduleCodec.decode(task.schedule)
    SettingsCard(modifier = Modifier.clickable(onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    scheduleSummary(schedule),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (schedule.kind == TaskSchedule.KIND_MANUAL) xmMuted(dark) else xmPrimary(dark),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (schedule.kind != TaskSchedule.KIND_MANUAL) {
                Switch(checked = task.enabled, onCheckedChange = onToggle)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            task.prompt,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(nextFireText(task), style = MaterialTheme.typography.labelSmall, color = xmMuted(dark))
        if (task.lastFiredAt > 0) {
            Text(lastFiredText(task), style = MaterialTheme.typography.labelSmall, color = xmMuted(dark))
        }
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniActionButton(stringResource(R.string.task_run_now), primary = true, onClick = onRunNow)
            task.sessionId?.takeIf { it.isNotBlank() }?.let { sid ->
                MiniActionButton(stringResource(R.string.task_open_session), onClick = { onOpenSession(sid) })
            }
            Spacer(Modifier.weight(1f))
            MiniActionButton(stringResource(R.string.task_edit), onClick = onEdit)
            MiniActionButton(stringResource(R.string.task_delete), danger = true, onClick = onDelete)
        }
    }
}

@Composable
private fun TaskDetail(
    task: TaskEntity,
    runs: List<TaskRunEntity>,
    contentPadding: PaddingValues,
    onToggle: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenSession: (String) -> Unit,
) {
    val dark = isDark()
    val schedule = TaskScheduleCodec.decode(task.schedule)
    Column(
        modifier = Modifier
            .widthIn(max = 680.dp)
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SettingsCard {
            Text(
                task.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                scheduleSummary(schedule),
                style = MaterialTheme.typography.labelMedium,
                color = if (schedule.kind == TaskSchedule.KIND_MANUAL) xmMuted(dark) else xmPrimary(dark),
            )
            Spacer(Modifier.height(2.dp))
            Text(nextFireText(task), style = MaterialTheme.typography.labelSmall, color = xmMuted(dark))
            if (task.lastFiredAt > 0) {
                Text(lastFiredText(task), style = MaterialTheme.typography.labelSmall, color = xmMuted(dark))
            }
            Spacer(Modifier.height(6.dp))
            if (schedule.kind == TaskSchedule.KIND_MANUAL) {
                Text(
                    stringResource(R.string.task_schedule_manual_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = xmMuted(dark),
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FeatureToggleRow(
                    label = stringResource(R.string.task_enabled),
                    subLabel = scheduleSummary(schedule),
                    checked = task.enabled,
                    onCheckedChange = onToggle,
                )
            }
        }

        SettingsCard {
            Text(
                stringResource(R.string.task_detail_prompt),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                task.prompt,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SettingsCard {
            Text(
                stringResource(R.string.task_detail_runs),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            if (runs.isEmpty()) {
                Text(
                    stringResource(R.string.task_detail_runs_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = xmMuted(dark),
                )
            } else {
                runs.forEach { run -> RunRow(run = run, onOpenSession = onOpenSession) }
            }
        }

        SettingsCard {
            Text(
                stringResource(R.string.task_detail_created, timeFormatFull.format(Date(task.createdAt))),
                style = MaterialTheme.typography.labelSmall,
                color = xmMuted(dark),
            )
            Text(
                stringResource(R.string.task_detail_updated, timeFormatFull.format(Date(task.updatedAt))),
                style = MaterialTheme.typography.labelSmall,
                color = xmMuted(dark),
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                MiniActionButton(stringResource(R.string.task_run_now), primary = true, onClick = onRunNow)
                task.sessionId?.takeIf { it.isNotBlank() }?.let { sid ->
                    MiniActionButton(stringResource(R.string.task_open_session), onClick = { onOpenSession(sid) })
                }
                Spacer(Modifier.weight(1f))
                MiniActionButton(stringResource(R.string.task_edit), onClick = onEdit)
                MiniActionButton(stringResource(R.string.task_delete), danger = true, onClick = onDelete)
            }
        }
    }
}

@Composable
private fun RunRow(run: TaskRunEntity, onOpenSession: (String) -> Unit) {
    val dark = isDark()
    val sid = run.sessionId?.takeIf { it.isNotBlank() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (sid != null) Modifier.clickable { onOpenSession(sid) } else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(timeFormat.format(Date(run.firedAt)), style = MaterialTheme.typography.labelSmall, color = xmMuted(dark))
                Spacer(Modifier.width(6.dp))
                Text(
                    runStatusLabel(run.status),
                    style = MaterialTheme.typography.labelSmall,
                    color = runStatusColor(run.status, dark),
                )
                if (run.manual) {
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.task_run_manual), style = MaterialTheme.typography.labelSmall, color = xmMuted(dark))
                }
            }
            if (run.note.isNotBlank()) {
                Text(
                    run.note,
                    style = MaterialTheme.typography.labelSmall,
                    color = xmMuted(dark),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (sid != null) {
            Icon(
                Icons.Filled.KeyboardArrowRight,
                null,
                modifier = Modifier.size(16.dp),
                tint = xmMuted(dark),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskEditDialog(
    dialogTitle: String,
    confirmLabel: String,
    initial: TaskEntity?,
    onDismiss: () -> Unit,
    onConfirm: (title: String, prompt: String, schedule: TaskSchedule) -> Unit,
) {
    val dark = isDark()
    val initialSchedule = remember(initial?.id) { TaskScheduleCodec.decode(initial?.schedule) }
    val initCron = remember(initial?.id) { CronParser.parse(initialSchedule.cron) }
    var title by remember(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var prompt by remember(initial?.id) { mutableStateOf(initial?.prompt.orEmpty()) }
    var kind by remember(initial?.id) { mutableStateOf(initialSchedule.kind) }
    var preset by remember(initial?.id) { mutableStateOf(SchedulePresets.resolve(initialSchedule)) }
    var onceAt by remember(initial?.id) {
        mutableStateOf(initialSchedule.at.takeIf { it > 0 } ?: defaultOnceTime())
    }
    var presetHour by remember(initial?.id) { mutableStateOf(initCron?.hours?.singleOrNull() ?: 9) }
    var presetMinute by remember(initial?.id) { mutableStateOf(initCron?.minutes?.singleOrNull() ?: 0) }
    var presetWeekday by remember(initial?.id) { mutableStateOf(initCron?.daysOfWeek?.singleOrNull() ?: 1) }
    var presetDaysInput by remember(initial?.id) { mutableStateOf(intervalDaysOf(initCron).toString()) }
    val presetDays = presetDaysInput.toIntOrNull() ?: 0
    var pickingTime by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val customCron = initialSchedule.cron.takeIf {
        initialSchedule.kind == TaskSchedule.KIND_CRON && preset == null && it.isNotBlank()
    }
    val presetCron = preset?.let {
        if (it == SchedulePresets.INTERVAL && presetDays !in 2..30) null
        else SchedulePresets.toCron(it, presetHour, presetMinute, presetWeekday, presetDays)
    }
    val intervalAnchor = remember(initial?.id, preset, presetDays, presetHour, presetMinute) {
        val initialDays = initialSchedule.everyDays.takeIf { it in 2..30 } ?: intervalDaysOf(initCron)
        val unchanged = initialSchedule.preset == SchedulePresets.INTERVAL &&
            initialSchedule.anchorAt > 0 &&
            preset == SchedulePresets.INTERVAL &&
            initialDays == presetDays &&
            initCron?.hours?.singleOrNull() == presetHour &&
            initCron?.minutes?.singleOrNull() == presetMinute
        if (unchanged) initialSchedule.anchorAt else nextTimeOfDay(presetHour, presetMinute)
    }
    val schedule: TaskSchedule? = when (kind) {
        TaskSchedule.KIND_ONCE -> TaskSchedule(kind = TaskSchedule.KIND_ONCE, at = onceAt)
        TaskSchedule.KIND_CRON -> {
            val cron = presetCron ?: customCron
            cron?.let {
                TaskSchedule(
                    kind = TaskSchedule.KIND_CRON,
                    cron = it,
                    preset = preset ?: SchedulePresets.CUSTOM,
                    everyDays = if (preset == SchedulePresets.INTERVAL) presetDays else 0,
                    anchorAt = if (preset == SchedulePresets.INTERVAL) intervalAnchor else 0,
                )
            }
        }
        else -> TaskSchedule()
    }
    val onceFuture = onceAt > System.currentTimeMillis()
    val scheduleUsable = when {
        schedule == null -> false
        schedule.kind == TaskSchedule.KIND_ONCE -> onceFuture
        schedule.kind == TaskSchedule.KIND_CRON -> TaskScheduleCodec.isUsable(schedule)
        else -> true
    }
    val canSave = prompt.isNotBlank() && scheduleUsable

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text(stringResource(R.string.task_prompt_label)) },
                    minLines = 4,
                    maxLines = 10,
                    isError = prompt.isBlank(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= TaskRepository.TITLE_MAX_CHARS) title = it },
                    label = { Text(stringResource(R.string.task_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                Text(
                    stringResource(R.string.task_schedule_section),
                    style = MaterialTheme.typography.labelMedium,
                    color = xmMuted(dark),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        TaskSchedule.KIND_MANUAL to stringResource(R.string.task_trigger_manual),
                        TaskSchedule.KIND_ONCE to stringResource(R.string.task_trigger_once),
                        TaskSchedule.KIND_CRON to stringResource(R.string.task_trigger_cron),
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = kind == key,
                            onClick = {
                                kind = key
                                if (key == TaskSchedule.KIND_CRON && preset == null && customCron == null) {
                                    preset = SchedulePresets.DAILY
                                }
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                when (kind) {
                    TaskSchedule.KIND_ONCE -> {
                        val todayStart = startOfDay(System.currentTimeMillis())
                        val tomorrowStart = addDays(todayStart, 1)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(
                                selected = startOfDay(onceAt) == todayStart,
                                onClick = { onceAt = withDate(onceAt, todayStart) },
                                label = { Text(stringResource(R.string.task_once_today), style = MaterialTheme.typography.labelSmall) },
                            )
                            FilterChip(
                                selected = startOfDay(onceAt) == tomorrowStart,
                                onClick = { onceAt = withDate(onceAt, tomorrowStart) },
                                label = { Text(stringResource(R.string.task_once_tomorrow), style = MaterialTheme.typography.labelSmall) },
                            )
                            FilterChip(
                                selected = startOfDay(onceAt) != todayStart && startOfDay(onceAt) != tomorrowStart,
                                onClick = { showDatePicker = true },
                                label = { Text(stringResource(R.string.task_once_pick_date), style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                        TimeRow(
                            hour = hourOf(onceAt),
                            minute = minuteOf(onceAt),
                            onClick = { pickingTime = true },
                        )
                        Text(
                            if (onceFuture) {
                                stringResource(R.string.task_cron_next, timeFormatFull.format(Date(onceAt)))
                            } else {
                                stringResource(R.string.task_once_future_hint)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (onceFuture) xmMuted(dark) else xmDanger(dark),
                        )
                    }
                    TaskSchedule.KIND_CRON -> {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(
                                SchedulePresets.DAILY to stringResource(R.string.task_preset_daily),
                                SchedulePresets.WEEKLY to stringResource(R.string.task_preset_weekly),
                                SchedulePresets.WEEKDAY to stringResource(R.string.task_preset_weekday),
                                SchedulePresets.INTERVAL to stringResource(R.string.task_preset_interval),
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = preset == key,
                                    onClick = { preset = key },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }
                        if (customCron != null) {
                            Text(
                                stringResource(R.string.task_schedule_cron, customCron),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                stringResource(R.string.task_custom_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = xmMuted(dark),
                            )
                        }
                        if (preset == SchedulePresets.WEEKLY) {
                            val weekLabels = stringResource(R.string.task_weekday_labels).split(',')
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                listOf(1, 2, 3, 4, 5, 6, 0).forEachIndexed { i, dow ->
                                    FilterChip(
                                        selected = presetWeekday == dow,
                                        onClick = { presetWeekday = dow },
                                        label = {
                                            Text(
                                                weekLabels.getOrElse(i) { "$dow" },
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                        if (preset == SchedulePresets.INTERVAL) {
                            OutlinedTextField(
                                value = presetDaysInput,
                                onValueChange = { input -> presetDaysInput = input.filter(Char::isDigit).take(2) },
                                label = { Text(stringResource(R.string.task_interval_label)) },
                                isError = presetDays !in 2..30,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            )
                        }
                        if (preset != null) {
                            TimeRow(
                                hour = presetHour,
                                minute = presetMinute,
                                onClick = { pickingTime = true },
                            )
                            Text(
                                scheduleNextText(schedule),
                                style = MaterialTheme.typography.labelSmall,
                                color = xmMuted(dark),
                            )
                        }
                    }
                    else -> Text(
                        stringResource(R.string.task_schedule_manual_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = xmMuted(dark),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    val s = schedule ?: return@TextButton
                    onConfirm(title.trim(), prompt.trim(), s)
                },
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.task_cancel)) }
        },
    )

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = utcMidnightOfLocal(onceAt))
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { utc -> onceAt = withUtcDate(onceAt, utc) }
                    showDatePicker = false
                }) { Text(stringResource(R.string.task_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.task_cancel)) }
            },
        ) { DatePicker(state = datePickerState) }
    }
    if (pickingTime) {
        val forOnce = kind == TaskSchedule.KIND_ONCE
        TimePickDialog(
            hour = if (forOnce) hourOf(onceAt) else presetHour,
            minute = if (forOnce) minuteOf(onceAt) else presetMinute,
            onDismiss = { pickingTime = false },
            onConfirm = { h, m ->
                if (forOnce) {
                    onceAt = withTime(onceAt, h, m)
                } else {
                    presetHour = h
                    presetMinute = m
                }
                pickingTime = false
            },
        )
    }
}

@Composable
private fun MiniActionButton(
    label: String,
    enabled: Boolean = true,
    primary: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val dark = isDark()
    val style = LocalUiStyle.current
    val softPrimary = primary && enabled && style == UiStyle.NEUMORPHIC
    val softShadow = rememberNeuShadowStyle(dark)
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        modifier = Modifier
            .height(30.dp)
            .then(
                if (softPrimary) {
                    Modifier
                        .neumorphicRaised(CircleShape, softShadow, intensity = 0.28f)
                        .clip(CircleShape)
                        .background(AppColors.surface(dark, style))
                } else {
                    Modifier
                },
            ),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = when {
                !enabled -> xmMuted(dark)
                danger -> xmDanger(dark)
                primary -> xmPrimary(dark)
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun TimeRow(hour: Int, minute: Int, onClick: () -> Unit) {
    val dark = isDark()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.task_time_label),
            style = MaterialTheme.typography.labelSmall,
            color = xmMuted(dark),
        )
        Spacer(Modifier.width(6.dp))
        TextButton(
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.height(30.dp),
        ) {
            Text(
                "%02d:%02d".format(hour, minute),
                style = MaterialTheme.typography.labelMedium,
                color = xmPrimary(dark),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickDialog(
    hour: Int,
    minute: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.task_time_label)) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) {
                Text(stringResource(R.string.task_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.task_cancel)) } },
    )
}

@Composable
private fun scheduleNextText(schedule: TaskSchedule?): String {
    if (schedule == null) return stringResource(R.string.task_cron_invalid)
    return TaskScheduleCodec.nextFireAt(schedule, System.currentTimeMillis())
        ?.let { stringResource(R.string.task_cron_next, timeFormatFull.format(Date(it))) }
        ?: stringResource(R.string.task_cron_never)
}

@Composable
private fun scheduleSummary(schedule: TaskSchedule): String {
    when (schedule.kind) {
        TaskSchedule.KIND_ONCE -> return stringResource(
            R.string.task_schedule_once,
            timeFormatFull.format(Date(schedule.at)),
        )
        TaskSchedule.KIND_CRON -> Unit
        else -> return stringResource(R.string.task_schedule_manual)
    }
    val cron = CronParser.parse(schedule.cron)
    val time = cron?.let { c ->
        c.minutes.singleOrNull()?.let { m ->
            c.hours.singleOrNull()?.let { h -> "%02d:%02d".format(h, m) }
        }
    }.orEmpty()
    return when (SchedulePresets.resolve(schedule)) {
        SchedulePresets.DAILY -> stringResource(R.string.task_schedule_daily, time)
        SchedulePresets.WEEKDAY -> stringResource(R.string.task_schedule_weekday, time)
        SchedulePresets.WEEKLY -> {
            val names = stringResource(R.string.task_weekday_labels).split(',')
            val dow = cron?.daysOfWeek?.singleOrNull()
            stringResource(
                R.string.task_schedule_weekly,
                dow?.let { names.getOrNull((it + 6) % 7) }.orEmpty(),
                time,
            )
        }
        SchedulePresets.INTERVAL -> stringResource(
            R.string.task_schedule_interval,
            schedule.everyDays.takeIf { it in 2..30 } ?: intervalDaysOf(cron),
            time,
        )
        else -> stringResource(R.string.task_schedule_cron, schedule.cron)
    }
}

@Composable
private fun nextFireText(task: TaskEntity): String {
    val schedule = TaskScheduleCodec.decode(task.schedule)
    return when {
        schedule.kind == TaskSchedule.KIND_ONCE && !task.enabled && task.lastFiredAt > 0 ->
            stringResource(R.string.task_status_once_done)
        !task.enabled -> stringResource(R.string.task_status_off)
        schedule.kind == TaskSchedule.KIND_MANUAL -> stringResource(R.string.task_never_fire)
        task.nextFireAt > 0 -> stringResource(R.string.task_next_fire, timeFormatFull.format(Date(task.nextFireAt)))
        schedule.kind == TaskSchedule.KIND_ONCE -> stringResource(R.string.task_status_once_expired)
        else -> stringResource(R.string.task_never_fire)
    }
}

@Composable
private fun lastFiredText(task: TaskEntity): String =
    if (task.lastFiredAt > 0) {
        stringResource(R.string.task_last_fired, timeFormatFull.format(Date(task.lastFiredAt)))
    } else {
        stringResource(R.string.task_never_fired)
    }

@Composable
private fun runStatusLabel(status: String): String = when (status) {
    TaskRunStatus.DELIVERED -> stringResource(R.string.task_run_status_delivered)
    TaskRunStatus.QUEUED -> stringResource(R.string.task_run_status_queued)
    TaskRunStatus.FAILED -> stringResource(R.string.task_run_status_failed)
    else -> stringResource(R.string.task_run_status_skipped)
}

@Composable
private fun runStatusColor(status: String, dark: Boolean): Color = when (status) {
    TaskRunStatus.DELIVERED -> xmPrimary(dark)
    TaskRunStatus.FAILED -> xmDanger(dark)
    else -> xmMuted(dark)
}


private fun startOfDay(ms: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ms
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun addDays(ms: Long, days: Int): Long = Calendar.getInstance().apply {
    timeInMillis = ms
    add(Calendar.DAY_OF_YEAR, days)
}.timeInMillis

private fun withDateParts(base: Long, year: Int, month: Int, day: Int): Long {
    val b = Calendar.getInstance().apply { timeInMillis = base }
    return Calendar.getInstance().apply {
        set(year, month, day, b.get(Calendar.HOUR_OF_DAY), b.get(Calendar.MINUTE), 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun withDate(base: Long, dayStart: Long): Long {
    val d = Calendar.getInstance().apply { timeInMillis = dayStart }
    return withDateParts(base, d.get(Calendar.YEAR), d.get(Calendar.MONTH), d.get(Calendar.DAY_OF_MONTH))
}

private fun withTime(base: Long, hour: Int, minute: Int): Long {
    val b = Calendar.getInstance().apply { timeInMillis = base }
    return withDateParts(base, b.get(Calendar.YEAR), b.get(Calendar.MONTH), b.get(Calendar.DAY_OF_MONTH))
        .let { dayStart ->
            Calendar.getInstance().apply {
                timeInMillis = dayStart
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
}

private fun withUtcDate(base: Long, utcMillis: Long): Long {
    val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    return withDateParts(base, u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH))
}

private fun utcMidnightOfLocal(ms: Long): Long {
    val l = Calendar.getInstance().apply { timeInMillis = ms }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(l.get(Calendar.YEAR), l.get(Calendar.MONTH), l.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

private fun defaultOnceTime(): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, 1)
    set(Calendar.HOUR_OF_DAY, 9)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun nextTimeOfDay(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, hour)
    set(Calendar.MINUTE, minute)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
    if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
}.timeInMillis

private fun hourOf(ms: Long): Int = Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.HOUR_OF_DAY)

private fun minuteOf(ms: Long): Int = Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.MINUTE)

private fun intervalDaysOf(cron: CronParser.Cron?): Int {
    val dom = cron?.daysOfMonth?.sorted() ?: return 2
    if (dom.size < 2 || dom.first() != 1) return 2
    return (dom[1] - dom[0]).coerceIn(2, 30)
}


private val timeFormat = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
private val timeFormatFull = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

@Composable
private fun isDark(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
private fun xmMuted(dark: Boolean): Color = AppColors.muted(dark, LocalUiStyle.current)

@Composable
private fun xmPrimary(dark: Boolean): Color = AppColors.primary(dark, LocalUiStyle.current)

@Composable
private fun xmDanger(dark: Boolean): Color = AppColors.danger(dark, LocalUiStyle.current)
