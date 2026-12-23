package com.joking.jstudio_app.service

interface DeviceGateway {

    fun capture(): ScreenSnapshot

    suspend fun tap(x: Int, y: Int): Boolean

    suspend fun longPress(x: Int, y: Int, durationMs: Long = 800L): Boolean

    suspend fun swipe(fromX: Int, fromY: Int, toX: Int, toY: Int, durationMs: Long = 300L): Boolean

    suspend fun swipe(direction: String): Boolean

    fun typeText(text: String): Boolean

    fun setTextByIndex(index: Int, text: String): Boolean

    fun setTextByLabel(label: String, text: String): Boolean

    fun submitFocused(): Boolean

    fun pressBack(): Boolean

    fun pressHome(): Boolean

    fun pressRecents(): Boolean

    fun openNotifications(): Boolean

    fun findNodeByIndex(index: Int): android.view.accessibility.AccessibilityNodeInfo?

    fun findNodeByText(query: String, editableOnly: Boolean = false): android.view.accessibility.AccessibilityNodeInfo?

    fun clickNode(node: android.view.accessibility.AccessibilityNodeInfo): Boolean

    fun longClickNode(node: android.view.accessibility.AccessibilityNodeInfo): Boolean

    fun scrollNode(node: android.view.accessibility.AccessibilityNodeInfo, forward: Boolean): Boolean

    suspend fun waitFor(
        timeoutMs: Long,
        untilText: String? = null,
        untilPackage: String? = null,
    ): ScreenSnapshot?

    fun isSnapshotStale(): Boolean

    fun currentActivityName(): String
}
