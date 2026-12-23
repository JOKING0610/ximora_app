package com.joking.jstudio_app.ui

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joking.jstudio_app.R
import com.joking.jstudio_app.data.SettingsStore
import com.joking.jstudio_app.util.FileLogger
import com.joking.jstudio_app.util.MultiThreadDownloader
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import androidx.compose.ui.graphics.vector.rememberVectorPainter

internal val FONT_PRESETS: List<String> = listOf(
    "system",
)

internal fun Typography.withFontFamily(family: FontFamily?): Typography {
    if (family == null) return this
    return copy(
        displayLarge = displayLarge.copy(fontFamily = family),
        displayMedium = displayMedium.copy(fontFamily = family),
        displaySmall = displaySmall.copy(fontFamily = family),
        headlineLarge = headlineLarge.copy(fontFamily = family),
        headlineMedium = headlineMedium.copy(fontFamily = family),
        headlineSmall = headlineSmall.copy(fontFamily = family),
        titleLarge = titleLarge.copy(fontFamily = family),
        titleMedium = titleMedium.copy(fontFamily = family),
        titleSmall = titleSmall.copy(fontFamily = family),
        bodyLarge = bodyLarge.copy(fontFamily = family),
        bodyMedium = bodyMedium.copy(fontFamily = family),
        bodySmall = bodySmall.copy(fontFamily = family),
        labelLarge = labelLarge.copy(fontFamily = family),
        labelMedium = labelMedium.copy(fontFamily = family),
        labelSmall = labelSmall.copy(fontFamily = family),
    )
}

internal fun Typography.withFontScale(scale: Float): Typography {
    if (scale == 1f) return this
    fun androidx.compose.ui.text.TextStyle.scaled() =
        if (fontSize.type == TextUnitType.Sp) copy(fontSize = (fontSize.value * scale).sp) else this
    return copy(
        displayLarge = displayLarge.scaled(),
        displayMedium = displayMedium.scaled(),
        displaySmall = displaySmall.scaled(),
        headlineLarge = headlineLarge.scaled(),
        headlineMedium = headlineMedium.scaled(),
        headlineSmall = headlineSmall.scaled(),
        titleLarge = titleLarge.scaled(),
        titleMedium = titleMedium.scaled(),
        titleSmall = titleSmall.scaled(),
        bodyLarge = bodyLarge.scaled(),
        bodyMedium = bodyMedium.scaled(),
        bodySmall = bodySmall.scaled(),
        labelLarge = labelLarge.scaled(),
        labelMedium = labelMedium.scaled(),
        labelSmall = labelSmall.scaled(),
    )
}

internal fun Typography.withBodyLineHeight(scale: Float): Typography {
    if (scale == 1f) return this
    fun androidx.compose.ui.text.TextStyle.scaled() =
        if (lineHeight.type == TextUnitType.Sp) copy(lineHeight = (lineHeight.value * scale).sp) else this
    return copy(
        bodyLarge = bodyLarge.scaled(),
        bodyMedium = bodyMedium.scaled(),
        bodySmall = bodySmall.scaled(),
    )
}

internal fun customFontDir(context: Context): File =
    File(context.filesDir, "fonts").apply { mkdirs() }

internal val FONT_EXTENSIONS = setOf("ttf", "otf")

internal fun listCustomFonts(context: Context): List<File> =
    customFontDir(context).listFiles { f ->
        f.isFile && f.extension.lowercase() in FONT_EXTENSIONS
    }?.sortedBy { it.name.lowercase() } ?: emptyList()

internal fun chatFontDisplayName(chatFont: String, context: Context): String = when {
    chatFont.isBlank() || chatFont == "system" -> context.getString(R.string.font_follow_system)
    chatFont.startsWith("custom:") -> chatFont.removePrefix("custom:").substringBeforeLast('.')
    else -> context.getString(R.string.font_follow_system)
}

internal fun presetFontFamily(id: String): FontFamily = when (id) {
    else -> FontFamily.Default
}

internal fun resolveChatFontFamily(chatFont: String, context: Context): FontFamily? = when {
    chatFont.isBlank() || chatFont == "system" -> null
    chatFont.startsWith("custom:") -> {
        val f = File(customFontDir(context), chatFont.removePrefix("custom:"))
        if (f.isFile) loadCustomFontFamily(f) else null
    }
    else -> null
}

internal fun loadCustomFontFamily(file: File): FontFamily? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val font = android.graphics.fonts.Font.Builder(file).build()
        val family = android.graphics.fonts.FontFamily.Builder(font).build()
        FontFamily(Typeface.CustomFallbackBuilder(family).setSystemFallback("sans-serif").build())
    } else {
        FontFamily(Typeface.createFromFile(file))
    }
}.getOrNull()

internal suspend fun importFontFile(context: Context, uri: Uri): File? = withContext(Dispatchers.IO) {
    try {
        val displayName = context.contentResolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }?.takeIf { it.isNotBlank() } ?: "font.ttf"
        val ext = displayName.substringAfterLast('.', "").lowercase()
        if (ext !in FONT_EXTENSIONS) return@withContext null
        val target = File(customFontDir(context), displayName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: return@withContext null
        target
    } catch (e: Exception) {
        FileLogger.logError("font", "导入字体失败：${e.message}", e)
        null
    }
}

@Composable
internal fun FontPickerDialog(
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var fonts by remember { mutableStateOf(listCustomFonts(context)) }

    fun delete(file: File) {
        file.delete()
        fonts = listCustomFonts(context)
        if (selected == "custom:${file.name}") onSelect("system")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.font_picker_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FONT_PRESETS.forEach { id ->
                    FontOptionRow(
                        label = chatFontDisplayName(id, context),
                        family = presetFontFamily(id),
                        selected = selected == id || (id == "system" && selected.isBlank()),
                        onClick = { onSelect(id) },
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Text(
                    stringResource(R.string.font_installed_section),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (fonts.isEmpty()) {
                    Text(
                        stringResource(R.string.font_installed_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                } else {
                    fonts.forEach { file ->
                        FontOptionRow(
                            label = file.nameWithoutExtension,
                            family = remember(file.path) {
                                loadCustomFontFamily(file) ?: FontFamily.Default
                            },
                            selected = selected == "custom:${file.name}",
                            onClick = { onSelect("custom:${file.name}") },
                            onDelete = { delete(file) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.font_done)) }
        },
    )
}

@Composable
private fun FontOptionRow(
    label: String,
    family: FontFamily,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                fontFamily = family,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                stringResource(R.string.font_preview_sample),
                fontFamily = family,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (selected) {
            Icon(
                rememberVectorPainter(Icons.Filled.Check),
                stringResource(R.string.font_selected),
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        if (onDelete != null) {
            Spacer(Modifier.size(8.dp))
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    rememberVectorPainter(Icons.Filled.Delete),
                    stringResource(R.string.font_delete),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
