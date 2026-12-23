package com.joking.jstudio_app.bridge

import android.content.Context
import com.joking.jstudio_app.service.DeviceGateway
import com.joking.jstudio_app.service.ScreenSnapshot
import com.joking.jstudio_app.util.FileLogger
import kotlinx.coroutines.runBlocking

class AgentDeviceGateway(
    private val context: Context,
    private val gateway: com.joking.jstudio_app.device.AndroidDeviceGateway,
) : DeviceGateway {

    companion object {
        private const val TAG = "AgentDeviceGateway"
    }

    private var sessionId: String? = null
    private var lastObservation: com.joking.jstudio_app.core.Observation? = null

    private suspend fun ensureSession(): String {
        sessionId?.let { return it }
        val result = gateway.openSession(com.joking.jstudio_app.core.ExecutionMode.MAIN_DISPLAY)
        return when (result) {
            is com.joking.jstudio_app.core.DeviceResult.Success -> {
                sessionId = result.value.id
                FileLogger.log(TAG, "设备会话已打开：${result.value.id}")
                result.value.id
            }
            is com.joking.jstudio_app.core.DeviceResult.Unsupported -> {
                throw IllegalStateException("设备会话不支持：${result.reason}")
            }
            is com.joking.jstudio_app.core.DeviceResult.Failure -> {
                throw IllegalStateException("设备会话失败：${result.reason}")
            }
            is com.joking.jstudio_app.core.DeviceResult.SessionExpired -> {
                throw IllegalStateException("设备会话过期：${result.reason}")
            }
        }
    }

    suspend fun closeSession() {
        sessionId?.let { id ->
            runCatching { gateway.closeSession(id) }
            sessionId = null
            lastObservation = null
            FileLogger.log(TAG, "设备会话已关闭：$id")
        }
    }


    override fun capture(): ScreenSnapshot {
        return runBlocking {
            captureAsync()
        }
    }

    private suspend fun captureAsync(): ScreenSnapshot {
        val id = ensureSession()
        val result = gateway.observe(id)
        return when (result) {
            is com.joking.jstudio_app.core.DeviceResult.Success -> {
                lastObservation = result.value
                ScreenModelAdapter.toScreenSnapshot(result.value)
            }
            else -> ScreenSnapshot.empty()
        }
    }

    override suspend fun tap(x: Int, y: Int): Boolean {
        val id = ensureSession()
        val obs = lastObservation ?: return false
        val action = com.joking.jstudio_app.core.Action.Tap(x, y)
        return executeAction(id, obs.id, action)
    }

    override suspend fun longPress(x: Int, y: Int, durationMs: Long): Boolean {
        val id = ensureSession()
        val obs = lastObservation ?: return false
        val action = com.joking.jstudio_app.core.Action.LongPress(x, y, durationMs.toInt())
        return executeAction(id, obs.id, action)
    }

    override suspend fun swipe(fromX: Int, fromY: Int, toX: Int, toY: Int, durationMs: Long): Boolean {
        val id = ensureSession()
        val obs = lastObservation ?: return false
        val action = com.joking.jstudio_app.core.Action.Swipe(
            fromX, fromY, toX, toY, durationMs.toInt()
        )
        return executeAction(id, obs.id, action)
    }

    override suspend fun swipe(direction: String): Boolean {
        val m = context.resources.displayMetrics
        val geo = com.joking.jstudio_app.service.SwipeGeometry.forDirection(
            direction, m.widthPixels, m.heightPixels
        ) ?: return false
        return swipe(geo.from.x, geo.from.y, geo.to.x, geo.to.y, geo.durationMs)
    }

    override fun typeText(text: String): Boolean {
        return runBlocking {
            val id = ensureSession()
            val obs = lastObservation ?: return@runBlocking false
            val action = com.joking.jstudio_app.core.Action.InputText(
                text = text,
                mode = com.joking.jstudio_app.core.TextInputMode.REPLACE
            )
            executeAction(id, obs.id, action)
        }
    }

    override fun setTextByIndex(index: Int, text: String): Boolean {
        val obs = lastObservation ?: return false
        val node = obs.nodes.getOrNull(index) ?: return false
        return runBlocking {
            val id = ensureSession()
            val action = com.joking.jstudio_app.core.Action.InputText(
                text = text,
                node = com.joking.jstudio_app.core.NodeRef(node.ref.value),
                mode = com.joking.jstudio_app.core.TextInputMode.REPLACE
            )
            executeAction(id, obs.id, action)
        }
    }

    override fun setTextByLabel(label: String, text: String): Boolean {
        val obs = lastObservation ?: return false
        val node = obs.nodes.firstOrNull {
            (it.text?.contains(label, ignoreCase = true) == true) ||
            (it.contentDescription?.contains(label, ignoreCase = true) == true)
        } ?: return false
        return runBlocking {
            val id = ensureSession()
            val action = com.joking.jstudio_app.core.Action.InputText(
                text = text,
                node = com.joking.jstudio_app.core.NodeRef(node.ref.value),
                mode = com.joking.jstudio_app.core.TextInputMode.REPLACE
            )
            executeAction(id, obs.id, action)
        }
    }

    override fun submitFocused(): Boolean {
        return runBlocking {
            val id = ensureSession()
            val obs = lastObservation ?: return@runBlocking false
            val focusedNode = obs.nodes.firstOrNull { it.focused && it.editable }
            val action = if (focusedNode != null) {
                com.joking.jstudio_app.core.Action.InputText(
                    text = "",
                    node = com.joking.jstudio_app.core.NodeRef(focusedNode.ref.value),
                    mode = com.joking.jstudio_app.core.TextInputMode.REPLACE
                )
            } else {
                com.joking.jstudio_app.core.Action.PressKey(
                    com.joking.jstudio_app.core.DeviceKey.ENTER
                )
            }
            executeAction(id, obs.id, action)
        }
    }

    override fun pressBack(): Boolean {
        return runBlocking {
            val id = ensureSession()
            val obs = lastObservation ?: return@runBlocking false
            val action = com.joking.jstudio_app.core.Action.PressKey(
                com.joking.jstudio_app.core.DeviceKey.BACK
            )
            executeAction(id, obs.id, action)
        }
    }

    override fun pressHome(): Boolean {
        return runBlocking {
            val id = ensureSession()
            val obs = lastObservation ?: return@runBlocking false
            val action = com.joking.jstudio_app.core.Action.PressKey(
                com.joking.jstudio_app.core.DeviceKey.HOME
            )
            executeAction(id, obs.id, action)
        }
    }

    override fun pressRecents(): Boolean {
        return runBlocking {
            val id = ensureSession()
            val obs = lastObservation ?: return@runBlocking false
            val action = com.joking.jstudio_app.core.Action.PressKey(
                com.joking.jstudio_app.core.DeviceKey.RECENTS
            )
            executeAction(id, obs.id, action)
        }
    }

    override fun openNotifications(): Boolean {
        return com.joking.jstudio_app.service.StarAccessibilityService.instance?.openNotifications() ?: false
    }

    override fun findNodeByIndex(index: Int): android.view.accessibility.AccessibilityNodeInfo? {
        return null
    }

    override fun findNodeByText(query: String, editableOnly: Boolean): android.view.accessibility.AccessibilityNodeInfo? {
        return null
    }

    override fun clickNode(node: android.view.accessibility.AccessibilityNodeInfo): Boolean {
        return false
    }

    override fun longClickNode(node: android.view.accessibility.AccessibilityNodeInfo): Boolean {
        return false
    }

    override fun scrollNode(node: android.view.accessibility.AccessibilityNodeInfo, forward: Boolean): Boolean {
        return false
    }

    override suspend fun waitFor(
        timeoutMs: Long,
        untilText: String?,
        untilPackage: String?,
    ): ScreenSnapshot? {
        val id = ensureSession()
        val deadline = System.currentTimeMillis() + timeoutMs.coerceIn(200L, 60_000L)
        while (System.currentTimeMillis() < deadline) {
            kotlinx.coroutines.delay(350)
            val result = gateway.observe(id)
            if (result is com.joking.jstudio_app.core.DeviceResult.Success) {
                lastObservation = result.value
                val snap = ScreenModelAdapter.toScreenSnapshot(result.value)
                val textOk = untilText.isNullOrBlank() ||
                    snap.nodes.any { it.label().contains(untilText, ignoreCase = true) }
                val pkgOk = untilPackage.isNullOrBlank() ||
                    snap.packageName.contains(untilPackage, ignoreCase = true) ||
                    snap.appLabel.contains(untilPackage, ignoreCase = true)
                if (textOk && pkgOk) return snap
            }
        }
        return lastObservation?.let { ScreenModelAdapter.toScreenSnapshot(it) }
    }

    override fun isSnapshotStale(): Boolean {
        return lastObservation == null
    }

    override fun currentActivityName(): String {
        return lastObservation?.foregroundPackage ?: ""
    }


    private suspend fun executeAction(
        sessionId: String,
        observationId: String,
        action: com.joking.jstudio_app.core.Action,
    ): Boolean {
        val result = gateway.execute(sessionId, observationId, action)
        return when (result) {
            is com.joking.jstudio_app.core.ActionResult.Performed -> true
            else -> false
        }
    }
}
