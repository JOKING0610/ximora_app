package com.joking.jstudio_app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joking.jstudio_app.R
import com.joking.jstudio_app.agent.MemoryExtractor
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.resolveActiveChatConfig
import com.joking.jstudio_app.data.MemoryEntity
import com.joking.jstudio_app.data.MemoryRepository
import com.joking.jstudio_app.data.ScreenSkillEntity
import com.joking.jstudio_app.data.ScreenSkillRepository
import com.joking.jstudio_app.data.SettingsStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.vector.rememberVectorPainter

private const val SUMMARY_TRIGGER_COUNT = 10

@Composable
fun MemoryManagerContent(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { MemoryRepository.getInstance(context) }
    val skillRepo = remember { ScreenSkillRepository.getInstance(context) }
    val memories by repo.memories.collectAsStateWithLifecycle(initialValue = emptyList())
    val summary by repo.summary.collectAsStateWithLifecycle(initialValue = null)
    val skills by skillRepo.skills.collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by SettingsStore.settingsFlow(context)
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val timeFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    var editing by remember { mutableStateOf<MemoryEntity?>(null) }
    var addingMemory by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<MemoryEntity?>(null) }
    var clearing by remember { mutableStateOf(false) }
    var editingSummary by remember { mutableStateOf(false) }
    var consolidating by remember { mutableStateOf(false) }
    var editingSkill by remember { mutableStateOf<ScreenSkillEntity?>(null) }
    var addingSkill by remember { mutableStateOf(false) }
    var deletingSkill by remember { mutableStateOf<ScreenSkillEntity?>(null) }
    var clearingSkills by remember { mutableStateOf(false) }

    fun startSummary() {
        if (consolidating) return
        val modelConfig = resolveActiveChatConfig(settings.selectedModelId)
        if (modelConfig == null) {
            Toast.makeText(
                context,
                context.getString(R.string.chat_no_model_configured),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        consolidating = true
        scope.launch {
            try {
                when (val result = MemoryExtractor.consolidate(modelConfig, settings.summaryMaxChars, repo)) {
                    is MemoryExtractor.ConsolidateResult.NothingToConsolidate ->
                        Toast.makeText(
                            context,
                            context.getString(R.string.memory_summary_toast_nothing),
                            Toast.LENGTH_SHORT,
                        ).show()
                    is MemoryExtractor.ConsolidateResult.Failed ->
                        Toast.makeText(
                            context,
                            context.getString(R.string.memory_summary_toast_incomplete),
                            Toast.LENGTH_SHORT,
                        ).show()
                    is MemoryExtractor.ConsolidateResult.Done ->
                        Toast.makeText(
                            context,
                            if (result.deleted > 0) {
                                context.getString(R.string.memory_summary_toast_done_cleaned, result.deleted)
                            } else {
                                context.getString(R.string.memory_summary_toast_done)
                            },
                            Toast.LENGTH_SHORT,
                        ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = e.message
                    ?: context.getString(R.string.memory_summary_unknown_error)
                Toast.makeText(
                    context,
                    context.getString(R.string.memory_summary_toast_failed, reason),
                    Toast.LENGTH_SHORT,
                ).show()
            } finally {
                consolidating = false
            }
        }
    }

    Column(modifier.fillMaxWidth()) {
        SectionHeader(stringResource(R.string.memory_summary_section))
        SettingsCard {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(
                                    R.string.memory_summary_count,
                                    summary?.content?.length ?: 0,
                                    settings.summaryMaxChars,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                summary?.updatedAt?.let {
                                    stringResource(R.string.memory_summary_updated_at, timeFormat.format(Date(it)))
                                } ?: stringResource(R.string.memory_summary_never),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        val summaryText = summary?.content.orEmpty().trim()
                        if (summaryText.isEmpty()) {
                            SettingSubLabel(stringResource(R.string.memory_summary_empty))
                        } else {
                            Text(
                                summaryText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        SettingSubLabel(
                            stringResource(R.string.memory_summary_hint, SUMMARY_TRIGGER_COUNT),
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = { editingSummary = true }) {
                                Text(stringResource(R.string.memory_summary_edit))
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                enabled = !consolidating,
                                onClick = { startSummary() },
                            ) {
                                Text(
                                    stringResource(
                                        if (consolidating) R.string.memory_summary_consolidating
                                        else R.string.memory_summary_consolidate_now,
                                    ),
                                )
                            }
                        }
                    }

        SectionHeader(stringResource(R.string.memory_scattered_section))
        SettingsCard {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.memory_scattered_count, memories.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { addingMemory = true }) {
                                Text(stringResource(R.string.memory_add))
                            }
                            TextButton(
                                onClick = { clearing = true },
                                enabled = memories.isNotEmpty() || !summary?.content.isNullOrBlank(),
                            ) { Text(stringResource(R.string.memory_clear_all)) }
                        }
                        if (!settings.memoryEnabled) {
                            HorizontalDivider(
                                Modifier.padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                            SettingSubLabel(stringResource(R.string.memory_disabled_notice))
                        }
                    }
        if (memories.isEmpty()) {
            SettingsCard {
                SettingSubLabel(stringResource(R.string.memory_empty))
            }
        } else {
            memories.forEach { memory ->
                SettingsCard {
                    MemoryItemRow(
                        memory = memory,
                        time = timeFormat.format(Date(memory.createdAt)),
                        onEdit = { editing = memory },
                        onDelete = { deleting = memory },
                    )
                }
            }
        }

        SectionHeader(stringResource(R.string.memory_skill_section))
        SettingsCard {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.memory_scattered_count, skills.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { addingSkill = true }) {
                                Text(stringResource(R.string.memory_skill_add))
                            }
                            TextButton(
                                onClick = { clearingSkills = true },
                                enabled = skills.isNotEmpty(),
                            ) { Text(stringResource(R.string.memory_clear_all)) }
                        }
                        if (settings.accessMode == "off") {
                            HorizontalDivider(
                                Modifier.padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                            SettingSubLabel(stringResource(R.string.memory_skill_off_notice))
                        }
                    }
        if (skills.isEmpty()) {
            SettingsCard {
                SettingSubLabel(stringResource(R.string.memory_skill_empty))
            }
        } else {
            skills.forEach { skill ->
                SettingsCard {
                    SkillItemRow(
                        skill = skill,
                        steps = skillRepo.decodeSteps(skill),
                        onEdit = { editingSkill = skill },
                        onDelete = { deletingSkill = skill },
                    )
                }
            }
        }
    }

    editing?.let { memory ->
        EditMemoryDialog(
            title = stringResource(R.string.memory_edit_title),
            initial = memory.content,
            onDismiss = { editing = null },
            onSave = { text ->
                scope.launch { repo.update(memory.id, text) }
                editing = null
            },
        )
    }
    if (addingMemory) {
        EditMemoryDialog(
            title = stringResource(R.string.memory_add_title),
            initial = "",
            onDismiss = { addingMemory = false },
            onSave = { text ->
                addingMemory = false
                scope.launch {
                    val added = repo.addIfAbsent(listOf(text))
                    if (added == 0) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.memory_add_duplicate),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
        )
    }
    deleting?.let { memory ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.memory_delete_title)) },
            text = {
                Text(
                    stringResource(R.string.memory_delete_message, memory.content),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { repo.delete(memory.id) }
                        deleting = null
                    },
                ) { Text(stringResource(R.string.memory_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.memory_cancel)) }
            },
        )
    }
    if (clearing) {
        AlertDialog(
            onDismissRequest = { clearing = false },
            title = { Text(stringResource(R.string.memory_clear_title)) },
            text = { Text(stringResource(R.string.memory_clear_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { repo.clear() }
                        clearing = false
                    },
                ) { Text(stringResource(R.string.memory_clear_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { clearing = false }) { Text(stringResource(R.string.memory_cancel)) }
            },
        )
    }
    if (editingSummary) {
        EditSummaryDialog(
            initial = summary?.content.orEmpty(),
            maxChars = settings.summaryMaxChars,
            onDismiss = { editingSummary = false },
            onSave = { text ->
                scope.launch { repo.editSummary(text, maxChars = settings.summaryMaxChars) }
                editingSummary = false
            },
        )
    }
    editingSkill?.let { skill ->
        EditSkillDialog(
            title = stringResource(R.string.memory_skill_edit_title),
            initialApp = skill.appLabel.ifBlank { skill.packageName.orEmpty() },
            initialGoal = skill.goal,
            initialSteps = skillRepo.decodeSteps(skill),
            onDismiss = { editingSkill = null },
            onSave = { app, goal, steps ->
                editingSkill = null
                scope.launch { skillRepo.update(skill.id, app, goal, steps) }
            },
        )
    }
    if (addingSkill) {
        EditSkillDialog(
            title = stringResource(R.string.memory_skill_add_title),
            initialApp = "",
            initialGoal = "",
            initialSteps = emptyList(),
            onDismiss = { addingSkill = false },
            onSave = { app, goal, steps ->
                addingSkill = false
                scope.launch { skillRepo.addManual(app, goal, steps) }
            },
        )
    }
    deletingSkill?.let { skill ->
        AlertDialog(
            onDismissRequest = { deletingSkill = null },
            title = { Text(stringResource(R.string.memory_skill_delete_title)) },
            text = { Text(stringResource(R.string.memory_skill_delete_message, skillTitle(skill))) },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { skillRepo.forget(skill.id) }
                        deletingSkill = null
                    },
                ) { Text(stringResource(R.string.memory_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingSkill = null }) { Text(stringResource(R.string.memory_cancel)) }
            },
        )
    }
    if (clearingSkills) {
        AlertDialog(
            onDismissRequest = { clearingSkills = false },
            title = { Text(stringResource(R.string.memory_skill_clear_title)) },
            text = { Text(stringResource(R.string.memory_skill_clear_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { skillRepo.clear() }
                        clearingSkills = false
                    },
                ) { Text(stringResource(R.string.memory_clear_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { clearingSkills = false }) { Text(stringResource(R.string.memory_cancel)) }
            },
        )
    }
}

@Composable
private fun EditSummaryDialog(
    initial: String,
    maxChars: Int,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.memory_summary_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(maxChars) },
                    label = { Text(stringResource(R.string.memory_summary_edit_label)) },
                    minLines = 8,
                    maxLines = 14,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                SettingSubLabel(
                    stringResource(R.string.memory_summary_edit_counter, text.length, maxChars),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.trim() != initial.trim(),
                onClick = { onSave(text) },
            ) { Text(stringResource(R.string.memory_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.memory_cancel)) }
        },
    )
}

@Composable
private fun MemoryItemRow(
    memory: MemoryEntity,
    time: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                memory.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                time,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
            Icon(
                rememberVectorPainter(Icons.Filled.Edit),
                stringResource(R.string.memory_edit_title),
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(
                rememberVectorPainter(Icons.Filled.Delete),
                stringResource(R.string.memory_delete),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun SkillItemRow(
    skill: ScreenSkillEntity,
    steps: List<String>,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                skillTitle(skill),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            steps.forEachIndexed { index, step ->
                if (index > 0) Spacer(Modifier.height(2.dp))
                Text(
                    "${index + 1}. $step",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
            Icon(
                rememberVectorPainter(Icons.Filled.Edit),
                stringResource(R.string.memory_skill_edit_title),
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(
                rememberVectorPainter(Icons.Filled.Delete),
                stringResource(R.string.memory_delete),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

private fun skillTitle(skill: ScreenSkillEntity): String =
    skill.appLabel.ifBlank { skill.packageName.orEmpty() } + " · " + skill.goal

@Composable
private fun EditMemoryDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(MemoryRepository.MAX_CONTENT_CHARS) },
                    label = { Text(stringResource(R.string.memory_edit_label)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                SettingSubLabel(
                    stringResource(R.string.memory_edit_max_chars, MemoryRepository.MAX_CONTENT_CHARS),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank() && text.trim() != initial.trim(),
                onClick = { onSave(text) },
            ) { Text(stringResource(R.string.memory_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.memory_cancel)) }
        },
    )
}

@Composable
private fun EditSkillDialog(
    title: String,
    initialApp: String,
    initialGoal: String,
    initialSteps: List<String>,
    onDismiss: () -> Unit,
    onSave: (app: String, goal: String, steps: List<String>) -> Unit,
) {
    var app by remember { mutableStateOf(initialApp) }
    var goal by remember { mutableStateOf(initialGoal) }
    var stepsText by remember { mutableStateOf(initialSteps.joinToString("\n")) }
    val parsedSteps = stepsText.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = app,
                    onValueChange = { app = it },
                    label = { Text(stringResource(R.string.memory_skill_app)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                OutlinedTextField(
                    value = goal,
                    onValueChange = { goal = it.take(ScreenSkillRepository.MAX_GOAL_CHARS) },
                    label = { Text(stringResource(R.string.memory_skill_goal)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                OutlinedTextField(
                    value = stepsText,
                    onValueChange = { stepsText = it },
                    label = { Text(stringResource(R.string.memory_skill_steps)) },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                SettingSubLabel(
                    stringResource(R.string.memory_scattered_count, parsedSteps.size),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = goal.isNotBlank() && parsedSteps.isNotEmpty(),
                onClick = { onSave(app, goal.trim(), parsedSteps) },
            ) { Text(stringResource(R.string.memory_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.memory_cancel)) }
        },
    )
}
