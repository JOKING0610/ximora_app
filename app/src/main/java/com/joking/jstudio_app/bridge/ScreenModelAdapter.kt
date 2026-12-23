package com.joking.jstudio_app.bridge

import com.joking.jstudio_app.core.NodeSnapshot
import com.joking.jstudio_app.core.Observation
import com.joking.jstudio_app.service.ScreenSnapshot
import com.joking.jstudio_app.service.UiNode

object ScreenModelAdapter {

    fun toScreenSnapshot(obs: Observation): ScreenSnapshot {
        val nodes = obs.nodes.mapIndexed { index, node -> toUiNode(node, index) }
        return ScreenSnapshot(
            packageName = obs.foregroundPackage ?: "",
            appLabel = "",
            activityName = "",
            nodes = nodes,
            capturedAt = obs.capturedAtEpochMillis,
            isSelfUi = false,
            windowCount = 1,
            screenWidth = obs.viewport.width,
            screenHeight = obs.viewport.height,
            truncated = false,
        )
    }

    fun toUiNode(node: NodeSnapshot, index: Int): UiNode {
        return UiNode(
            index = index,
            path = emptyList(),
            className = node.className ?: "",
            viewId = node.viewId ?: "",
            text = node.text ?: "",
            desc = node.contentDescription ?: "",
            hint = node.hintText ?: "",
            labelTotal = maxOf(
                node.text?.length ?: 0,
                node.contentDescription?.length ?: 0,
                node.hintText?.length ?: 0
            ),
            left = node.bounds.left,
            top = node.bounds.top,
            right = node.bounds.right,
            bottom = node.bounds.bottom,
            clickable = node.clickable,
            longClickable = node.longClickable,
            editable = node.editable,
            scrollable = node.scrollable,
            checkable = node.checkable,
            checked = node.checked,
            enabled = node.enabled,
            focused = node.focused,
            selected = node.selected,
            password = false,
            depth = 0,
        )
    }
}
