package com.joking.jstudio_app.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.joking.jstudio_app.R
import com.joking.jstudio_app.data.AppSettings
import com.joking.jstudio_app.data.SettingsStore
import com.joking.jstudio_app.ui.theme.JStudioAppTheme
import com.joking.jstudio_app.ui.theme.UiStyle
import com.joking.jstudio_app.util.FileLogger
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.atomic.AtomicReference

object OperationConfirm {

    private val pending = AtomicReference<CompletableDeferred<ConfirmResult>?>(null)

    const val EXTRA_TITLE = "confirm_title"
    const val EXTRA_MESSAGE = "confirm_message"
    const val EXTRA_ALLOW_ALWAYS = "confirm_allow_always"
    const val EXTRA_ALLOW_ONCE_LABEL = "confirm_allow_once_label"
    const val EXTRA_ALLOW_ALWAYS_LABEL = "confirm_allow_always_label"
    const val EXTRA_DENY_LABEL = "confirm_deny_label"

    @Volatile
    var scriptRunSessionAllowed: Boolean = false

    enum class ConfirmResult {
        ALLOW_ONCE,

        ALLOW_ALWAYS,

        DENY,
    }

    suspend fun request(
        context: Context,
        title: String,
        message: String,
        allowAlways: Boolean = true,
        allowOnceLabel: String? = null,
        allowAlwaysLabel: String? = null,
        denyLabel: String? = null,
    ): ConfirmResult {
        val deferred = CompletableDeferred<ConfirmResult>()
        if (!pending.compareAndSet(null, deferred)) return ConfirmResult.DENY
        val started = runCatching {
            context.startActivity(
                Intent(context, OperationConfirmActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(EXTRA_TITLE, title)
                    .putExtra(EXTRA_MESSAGE, message)
                    .putExtra(EXTRA_ALLOW_ALWAYS, allowAlways)
                    .putExtra(EXTRA_ALLOW_ONCE_LABEL, allowOnceLabel)
                    .putExtra(EXTRA_ALLOW_ALWAYS_LABEL, allowAlwaysLabel)
                    .putExtra(EXTRA_DENY_LABEL, denyLabel),
            )
        }.isSuccess
        if (!started) {
            pending.set(null)
            return ConfirmResult.DENY
        }
        return try {
            kotlinx.coroutines.withTimeoutOrNull(CONFIRM_TIMEOUT_MS) { deferred.await() }
                ?: ConfirmResult.DENY
        } finally {
            pending.set(null)
        }
    }

    fun deliver(result: ConfirmResult) {
        pending.getAndSet(null)?.complete(result)
    }

    private const val CONFIRM_TIMEOUT_MS = 120_000L
}

class OperationConfirmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra(OperationConfirm.EXTRA_TITLE)
            ?: getString(R.string.confirm_op_title)
        val message = intent.getStringExtra(OperationConfirm.EXTRA_MESSAGE).orEmpty()
        val allowAlways = intent.getBooleanExtra(OperationConfirm.EXTRA_ALLOW_ALWAYS, true)
        val allowOnceLabel = intent.getStringExtra(OperationConfirm.EXTRA_ALLOW_ONCE_LABEL)
        val allowAlwaysLabel = intent.getStringExtra(OperationConfirm.EXTRA_ALLOW_ALWAYS_LABEL)
        val denyLabel = intent.getStringExtra(OperationConfirm.EXTRA_DENY_LABEL)
        setContent {
            val settings = SettingsStore.settingsFlow(this@OperationConfirmActivity)
                .collectAsStateWithLifecycle(AppSettings()).value
            JStudioAppTheme(uiStyle = UiStyle.fromKey(settings.uiStyle)) {
                ConfirmDialog(title, message, allowAlways, allowOnceLabel, allowAlwaysLabel, denyLabel)
            }
        }
    }

    @Composable
    private fun ConfirmDialog(
        title: String,
        message: String,
        allowAlways: Boolean,
        allowOnceLabel: String?,
        allowAlwaysLabel: String?,
        denyLabel: String?,
    ) {
        val context = LocalContext.current
        fun settle(result: OperationConfirm.ConfirmResult) {
            OperationConfirm.deliver(result)
            finish()
        }
        val onceText = allowOnceLabel ?: context.getString(R.string.confirm_op_allow_once)
        val alwaysText = allowAlwaysLabel ?: context.getString(R.string.confirm_op_allow_session)
        val denyText = denyLabel ?: context.getString(R.string.confirm_op_deny)
        BackHandler { settle(OperationConfirm.ConfirmResult.DENY) }
        AlertDialog(
            onDismissRequest = { settle(OperationConfirm.ConfirmResult.DENY) },
            title = { Text(title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                    ) { Text(message) }
                    if (allowAlways) {
                        Text(
                            context.getString(R.string.confirm_op_always_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            FileLogger.log("accessibility", "用户确认本次敏感操作：$message")
                            settle(OperationConfirm.ConfirmResult.ALLOW_ONCE)
                        },
                    ) { Text(onceText, color = MaterialTheme.colorScheme.primary) }
                    if (allowAlways) {
                        TextButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                FileLogger.log("accessibility", "用户选择本次会话始终允许：$message")
                                settle(OperationConfirm.ConfirmResult.ALLOW_ALWAYS)
                            },
                        ) { Text(alwaysText, color = MaterialTheme.colorScheme.primary) }
                    }
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { settle(OperationConfirm.ConfirmResult.DENY) },
                    ) { Text(denyText, color = MaterialTheme.colorScheme.error) }
                }
            },
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        OperationConfirm.deliver(OperationConfirm.ConfirmResult.DENY)
    }
}
