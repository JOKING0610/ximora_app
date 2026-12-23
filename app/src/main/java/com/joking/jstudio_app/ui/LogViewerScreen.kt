package com.joking.jstudio_app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joking.jstudio_app.R
import com.joking.jstudio_app.ui.theme.AppColors
import com.joking.jstudio_app.ui.theme.LocalUiStyle
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogViewerScreen(
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var logContent by remember { mutableStateOf("") }
    var isRefreshing by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    BackHandler(onBack = onBack)

    fun loadLog() {
        scope.launch {
            isRefreshing = true
            logContent = withContext(Dispatchers.IO) { FileLogger.readLog() }
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) { loadLog() }

    val lineCount = remember(logContent) { logContent.lines().size }
    LaunchedEffect(lineCount) {
        if (lineCount > 0) {
            listState.animateScrollToItem(lineCount - 1)
        }
    }

    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val style = LocalUiStyle.current
    val pageBg = AppColors.pageBg(dark, style)
    val barBg = AppColors.surface(dark, style)
    val textColor = AppColors.text(dark, style)
    val subTextColor = AppColors.textSub(dark, style)

    Scaffold(
        containerColor = pageBg,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.log_title), color = textColor) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, stringResource(R.string.log_back), tint = textColor)
                    }
                },
                actions = {
                    IconButton(onClick = { loadLog() }, enabled = !isRefreshing) {
                        Icon(
                            Icons.Filled.Refresh,
                            stringResource(R.string.log_refresh),
                            tint = if (isRefreshing) subTextColor else textColor,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = barBg,
                    titleContentColor = textColor,
                    navigationIconContentColor = textColor,
                    actionIconContentColor = textColor,
                ),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .background(pageBg)
                .padding(padding),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = FileLogger.logFilePath(),
                    style = MaterialTheme.typography.labelSmall,
                    color = subTextColor,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.log_stats, logContent.lines().size, logContent.length),
                    style = MaterialTheme.typography.labelSmall,
                    color = subTextColor,
                )
            }

            if (logContent.isEmpty()) {
                Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.log_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = subTextColor,
                    )
                }
            } else {
                SelectionContainer {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                    ) {
                        val lines = logContent.lines()
                        itemsIndexed(lines) { index, line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                ),
                                color = when {
                                    line.contains("[ERROR]") || line.contains("失败") || line.contains("错误") ->
                                        MaterialTheme.colorScheme.error
                                    line.contains("[WARN]") || line.contains("警告") ->
                                        MaterialTheme.colorScheme.tertiary
                                    line.contains("成功") || line.contains("完成") ->
                                        MaterialTheme.colorScheme.primary
                                    else -> textColor
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 1.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
