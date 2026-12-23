package com.joking.jstudio_app.core

enum class ExecutionMode { MAIN_DISPLAY, VIRTUAL_DISPLAY }

enum class DeviceModePreference { AUTO, MAIN_DISPLAY, VIRTUAL_DISPLAY }

enum class DeviceCapability {
    SCREENSHOT,
    NODES,
    POINTER_INPUT,
    TEXT_INPUT,
    APP_LAUNCH,
    SEMANTIC_ACTIONS,
    COMPLEX_GESTURES,
    SYSTEM_NAVIGATION,
}

data class ExecutionSession(
    val id: String,
    val mode: ExecutionMode,
    val capabilities: Set<DeviceCapability>,
)

data class Viewport(val width: Int, val height: Int) {
    init {
        require(width > 0 && height > 0) { localizedText("显示尺寸必须大于 0", "Display dimensions must be greater than 0.") }
    }
}

data class NodeRef(val value: String)

data class NodeBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    init {
        require(right >= left && bottom >= top) { localizedText("节点边界无效", "Invalid node bounds.") }
    }
}

data class NodeSnapshot(
    val ref: NodeRef,
    val bounds: NodeBounds,
    val text: String?,
    val contentDescription: String?,
    val className: String?,
    val packageName: String?,
    val editable: Boolean,
    val focused: Boolean,
    val enabled: Boolean,
    val visible: Boolean,
    val viewId: String? = null,
    val hintText: String? = null,
    val clickable: Boolean = false,
    val longClickable: Boolean = false,
    val scrollable: Boolean = false,
    val selected: Boolean = false,
    val checkable: Boolean = false,
    val checked: Boolean = false,
    val supportedActions: Set<NodeActionKind> = emptySet(),
)

class Screenshot(
    val bytes: ByteArray,
    val mimeType: String,
    val width: Int,
    val height: Int,
)

data class Observation(
    val id: String,
    val sessionId: String,
    val capturedAtEpochMillis: Long,
    val contentRevision: Long,
    val viewport: Viewport,
    val rotationDegrees: Int,
    val foregroundPackage: String?,
    val screenshot: Screenshot?,
    val nodes: List<NodeSnapshot>,
) {
    init {
        require(rotationDegrees in setOf(0, 90, 180, 270)) { localizedText("旋转角度无效", "Invalid rotation.") }
    }
}

enum class DeviceKey {
    BACK,
    ENTER,
    HOME,
    RECENTS,
    ESCAPE,
    DELETE,
    TAB,
    DPAD_UP,
    DPAD_DOWN,
    DPAD_LEFT,
    DPAD_RIGHT,
}

enum class NodeActionKind {
    CLICK,
    LONG_CLICK,
    SCROLL_FORWARD,
    SCROLL_BACKWARD,
    SCROLL_UP,
    SCROLL_DOWN,
    SCROLL_LEFT,
    SCROLL_RIGHT,
    SET_TEXT,
}

enum class TextInputMode { REPLACE, APPEND }

data class GesturePoint(val x: Int, val y: Int)

data class GestureStroke(
    val points: List<GesturePoint>,
    val startTimeMs: Long = 0,
    val durationMs: Long = 500,
) {
    init {
        require(points.size >= 2) { localizedText("每条轨迹至少需要两个点", "Each gesture path requires at least two points.") }
        require(points.drop(1).any { it != points.first() }) { localizedText("轨迹必须产生实际位移；点击请使用 tap", "A gesture path must include movement; use tap for a tap.") }
        require(startTimeMs >= 0 && durationMs in 1..10_000) { localizedText("轨迹时间参数无效", "Invalid gesture timing.") }
    }
}

data class LaunchableApp(
    val label: String,
    val packageName: String,
)

data class AppTarget(val packageName: String) {
    init {
        require(packageName.length <= 255 && PACKAGE_PATTERN.matches(packageName)) { localizedText("应用包名格式无效", "Invalid app package name.") }
    }

    private companion object {
        val PACKAGE_PATTERN = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
    }
}

sealed interface Action {
    data class Tap(val x: Int, val y: Int) : Action
    data class LongPress(val x: Int, val y: Int, val durationMs: Int = 700) : Action
    data class Swipe(
        val startX: Int,
        val startY: Int,
        val endX: Int,
        val endY: Int,
        val durationMs: Int = 350,
    ) : Action
    data class InputText(
        val text: String,
        val node: NodeRef? = null,
        val mode: TextInputMode = TextInputMode.REPLACE,
    ) : Action
    data class PerformNodeAction(val node: NodeRef, val action: NodeActionKind) : Action
    data class MultiStrokeGesture(val strokes: List<GestureStroke>) : Action
    data class PressKey(val key: DeviceKey) : Action
    data class OpenApp(val target: AppTarget) : Action
    data class Wait(val durationMs: Long) : Action
    data object EnableNodeAccess : Action
}

sealed interface DeviceResult<out T> {
    data class Success<T>(val value: T) : DeviceResult<T>
    data class Unsupported(val reason: String) : DeviceResult<Nothing>
    data class SessionExpired(val reason: String) : DeviceResult<Nothing>
    data class Failure(val reason: String, val retryable: Boolean = false) : DeviceResult<Nothing>
}

sealed interface ActionResult {
    data class Performed(val detail: String = "") : ActionResult
    data class Unsupported(val reason: String) : ActionResult
    data class SessionExpired(val reason: String) : ActionResult
    data class ObservationMismatch(val reason: String) : ActionResult
    data class TargetMismatch(val reason: String) : ActionResult
    data class Failure(val reason: String, val retryable: Boolean = false) : ActionResult
}

data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
)

interface DeviceGateway {
    suspend fun availability(): DeviceResult<Unit> = DeviceResult.Success(Unit)
    suspend fun listApps(): DeviceResult<List<LaunchableApp>> =
        DeviceResult.Unsupported(localizedText("当前设备不支持读取应用列表", "This device does not support listing apps."))
    suspend fun openSession(mode: ExecutionMode): DeviceResult<ExecutionSession>
    suspend fun observe(sessionId: String): DeviceResult<Observation>
    suspend fun inspect(sessionId: String): DeviceResult<Observation> = observe(sessionId)
    suspend fun execute(sessionId: String, observationId: String?, action: Action): ActionResult
    suspend fun closeSession(sessionId: String): DeviceResult<Unit>
    suspend fun clearPackageCache(packageName: String): DeviceResult<Long> =
        DeviceResult.Unsupported(localizedText("当前设备不支持清理应用缓存", "This device does not support clearing app caches."))
    suspend fun shell(command: String): DeviceResult<ShellResult> =
        DeviceResult.Unsupported(localizedText("当前设备不支持 shell 命令", "This device does not support shell commands."))
}
