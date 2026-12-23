package com.joking.jstudio_app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joking.jstudio_app.R
import com.joking.jstudio_app.data.skill.InstalledSkill
import com.joking.jstudio_app.data.skill.SkillRepository
import com.joking.jstudio_app.data.skill.SkillSourceKind
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.LocalUiStyle
import com.joking.jstudio_app.ui.theme.UiStyle
import com.joking.jstudio_app.ui.theme.neumorphicRaised
import com.joking.jstudio_app.ui.theme.rememberNeuShadowStyle
import com.joking.jstudio_app.ui.theme.rememberOverlayGlassMaterial
import java.io.File
import java.io.IOException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { SkillRepository.getInstance(context) }

    var installed by remember { mutableStateOf<List<InstalledSkill>>(emptyList()) }
    var deleting by remember { mutableStateOf<InstalledSkill?>(null) }
    var viewingContent by remember { mutableStateOf<InstalledSkill?>(null) }
    var contentText by remember { mutableStateOf<String?>(null) }

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    fun sourceLabel(src: SkillSourceKind): String = context.getString(
        when (src) {
            SkillSourceKind.SKILLHUB -> R.string.skill_source_skillhub
            SkillSourceKind.CLAWHUB -> R.string.skill_source_clawhub
            SkillSourceKind.LOCAL -> R.string.skill_source_local
        },
    )
    fun refreshInstalled() {
        scope.launch { installed = repo.loadAll() }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = runCatching {
                val tmp = File(context.cacheDir, "skill-import-" + System.currentTimeMillis() + ".zip")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { input.copyTo(it) }
                } ?: throw IOException("无法读取所选文件")
                try {
                    repo.importLocalZip(tmp)
                } finally {
                    tmp.delete()
                }
            }
            res.onSuccess {
                refreshInstalled()
                toast(context.getString(R.string.skill_import_done, it.displayName))
            }.onFailure {
                toast(context.getString(R.string.skill_import_failed, it.message ?: ""))
            }
        }
    }

    LaunchedEffect(Unit) { refreshInstalled() }

    BackHandler(enabled = deleting == null && viewingContent == null) { onBack() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            val dark = isDark()
            val barGlass = rememberOverlayGlassMaterial(dark, RectangleShape)
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.skill_title),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, stringResource(R.string.skill_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = barGlass.fill),
                modifier = Modifier.then(barGlass.modifier),
            )
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            ManageTab(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .padding(innerPadding),
                installed = installed,
                onToggle = { skill, enabled ->
                    scope.launch {
                        repo.setEnabled(skill.id, enabled)
                        refreshInstalled()
                    }
                },
                onViewContent = { skill ->
                    viewingContent = skill
                    contentText = null
                    scope.launch {
                        contentText = runCatching { repo.readContent(skill.id) }
                            .getOrElse { it.message ?: "" }
                    }
                },
                onDelete = { deleting = it },
                onImport = { importLauncher.launch(arrayOf("*/*")) },
                sourceLabel = { sourceLabel(it) },
            )
        }
    }

    deleting?.let { skill ->
        val dark = isDark()
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = xmSurface(dark),
            titleContentColor = xmText(dark),
            textContentColor = xmTextSub(dark),
            title = { Text(stringResource(R.string.skill_delete_title)) },
            text = { Text(stringResource(R.string.skill_delete_desc, skill.displayName)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch {
                        repo.delete(skill.id)
                        refreshInstalled()
                    }
                }) { Text(stringResource(R.string.skill_delete), color = xmDanger(dark)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.skill_cancel)) } },
        )
    }

    viewingContent?.let { skill ->
        val dark = isDark()
        AlertDialog(
            onDismissRequest = { viewingContent = null },
            containerColor = xmSurface(dark),
            titleContentColor = xmText(dark),
            textContentColor = xmTextSub(dark),
            title = { Text(skill.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Box(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        contentText ?: stringResource(R.string.skill_loading),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = xmText(dark),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewingContent = null }) { Text(stringResource(R.string.skill_close)) }
            },
        )
    }
}

@Composable
private fun ManageTab(
    modifier: Modifier,
    installed: List<InstalledSkill>,
    onToggle: (InstalledSkill, Boolean) -> Unit,
    onViewContent: (InstalledSkill) -> Unit,
    onDelete: (InstalledSkill) -> Unit,
    onImport: () -> Unit,
    sourceLabel: (SkillSourceKind) -> String,
) {
    val dark = isDark()
    val enabledCount = installed.count { it.enabled }
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SkillCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).clip(uiShape(12.dp)).background(xmPrimarySoft(dark)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = xmPrimary(dark),
                        )
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.skill_enabled_count, installed.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = xmText(dark),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            stringResource(R.string.skill_manage_enabled, enabledCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = xmMuted(dark),
                        )
                    }
                }
            }
        }
        if (installed.isEmpty()) {
            item {
                SkillStateCard(
                    icon = Icons.Filled.Star,
                    title = stringResource(R.string.skill_manage_empty_title),
                    desc = stringResource(R.string.skill_manage_empty),
                )
            }
        } else {
            items(installed, key = { it.id }) { skill ->
                InstalledSkillCard(
                    skill = skill,
                    onToggle = { onToggle(skill, it) },
                    onViewContent = { onViewContent(skill) },
                    onDelete = { onDelete(skill) },
                    sourceLabel = sourceLabel(skill.sourceKind),
                )
            }
        }
        item {
            SkillCard(onClick = onImport) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(36.dp).clip(uiShape(10.dp)).background(xmSurfaceSubtle(dark)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                            tint = xmPrimary(dark),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.skill_import_local),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = xmText(dark),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            stringResource(R.string.skill_import_local_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = xmMuted(dark),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledSkillCard(
    skill: InstalledSkill,
    onToggle: (Boolean) -> Unit,
    onViewContent: () -> Unit,
    onDelete: () -> Unit,
    sourceLabel: String,
) {
    val dark = isDark()
    SkillCard {
        Row(verticalAlignment = Alignment.Top) {
            SkillAvatar(skill.displayName, 42.dp)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f).alpha(if (skill.enabled) 1f else 0.55f)) {
                Text(
                    skill.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = xmText(dark),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SkillTagPill(
                        text = sourceLabel,
                        tint = xmPrimary(dark),
                        bg = xmPrimarySoft(dark),
                    )
                    if (skill.version.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "v" + skill.version,
                            style = MaterialTheme.typography.labelSmall,
                            color = xmMuted(dark),
                            maxLines = 1,
                        )
                    }
                    if (skill.namespace.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "@" + skill.namespace,
                            style = MaterialTheme.typography.labelSmall,
                            color = xmMuted(dark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (skill.description.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        skill.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = xmTextSub(dark),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = skill.enabled, onCheckedChange = onToggle)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SkillActionPill(
                label = stringResource(R.string.skill_view_content),
                onClick = onViewContent,
            )
            Spacer(Modifier.weight(1f))
            SkillActionPill(
                label = stringResource(R.string.skill_delete),
                danger = true,
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun SkillCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = isDark()
    val style = LocalUiStyle.current
    val neu = style == UiStyle.NEUMORPHIC
    val shape = uiShape(16.dp)
    val softShadow = if (neu) {
        Modifier.neumorphicRaised(shape, rememberNeuShadowStyle(dark), intensity = 0.55f)
    } else {
        Modifier
    }
    Surface(
        shape = shape,
        color = if (neu) AppColors.surface(dark, style) else MaterialTheme.colorScheme.surface,
        border = if (neu) null else BorderStroke(uiBorderWidth(), xmBorder(dark)),
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth().then(softShadow),
    ) {
        Column(
            Modifier
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(padding),
            content = content,
        )
    }
}

internal fun skillInitial(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return "#"
    val ch = trimmed.firstOrNull { it.isLetterOrDigit() } ?: trimmed.first()
    return ch.uppercaseChar().toString()
}

@Composable
private fun SkillAvatar(name: String, size: Dp = 44.dp) {
    val dark = isDark()
    val shape = uiShape(if (size >= 48.dp) 14.dp else 12.dp)
    val brush = Brush.linearGradient(
        listOf(xmPrimarySoft(dark), xmPrimary(dark).copy(alpha = 0.16f)),
    )
    Box(
        Modifier.size(size).clip(shape).background(brush),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            skillInitial(name),
            style = if (size >= 48.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = xmPrimary(dark),
            maxLines = 1,
        )
    }
}

@Composable
private fun SkillTagPill(
    text: String,
    tint: Color,
    bg: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = tint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Composable
private fun SkillActionPill(
    label: String,
    primary: Boolean = false,
    danger: Boolean = false,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val dark = isDark()
    val bg = when {
        danger -> xmDangerBg(dark)
        primary -> xmPrimary(dark)
        else -> xmPrimarySoft(dark)
    }
    val fg = when {
        danger -> xmDanger(dark)
        primary -> xmOnPrimary(dark)
        else -> xmPrimary(dark)
    }
    Row(
        Modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(if (enabled) bg else xmSurfaceSubtle(dark))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = if (enabled) fg else xmMuted(dark),
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = if (enabled) fg else xmMuted(dark),
            maxLines = 1,
        )
    }
}

@Composable
private fun SkillStateCard(
    icon: ImageVector,
    title: String,
    desc: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val dark = isDark()
    SkillCard(padding = PaddingValues(horizontal = 20.dp, vertical = 26.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(xmPrimarySoft(dark)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = xmPrimary(dark))
            }
            Spacer(Modifier.height(12.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = xmText(dark),
                textAlign = TextAlign.Center,
            )
            if (!desc.isNullOrBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = xmTextSub(dark),
                    textAlign = TextAlign.Center,
                )
            }
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(14.dp))
                SkillActionPill(label = actionLabel, primary = true, onClick = onAction)
            }
        }
    }
}

@Composable
private fun isDark(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
private fun xmText(dark: Boolean): Color = AppColors.text(dark, LocalUiStyle.current)

@Composable
private fun xmTextSub(dark: Boolean): Color = AppColors.textSub(dark, LocalUiStyle.current)

@Composable
private fun xmMuted(dark: Boolean): Color = AppColors.muted(dark, LocalUiStyle.current)

@Composable
private fun xmPrimary(dark: Boolean): Color = AppColors.primary(dark, LocalUiStyle.current)

@Composable
private fun xmPrimarySoft(dark: Boolean): Color = AppColors.primarySoft(dark, LocalUiStyle.current)

@Composable
private fun xmOnPrimary(dark: Boolean): Color = AppColors.onPrimary(dark, LocalUiStyle.current)

@Composable
private fun xmDanger(dark: Boolean): Color = AppColors.danger(dark, LocalUiStyle.current)

@Composable
private fun xmDangerBg(dark: Boolean): Color = AppColors.dangerSoft(dark, LocalUiStyle.current)

@Composable
private fun xmSurface(dark: Boolean): Color = AppColors.surface(dark, LocalUiStyle.current)

@Composable
private fun xmSurfaceSubtle(dark: Boolean): Color = AppColors.surfaceSubtle(dark, LocalUiStyle.current)

@Composable
private fun xmBorder(dark: Boolean): Color = AppColors.hairline(dark, LocalUiStyle.current)
