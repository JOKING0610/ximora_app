package com.joking.jstudio_app.device.accessibility

import android.view.accessibility.AccessibilityNodeInfo

internal fun collectVisibleNodes(
    node: AccessibilityNodeInfo,
    into: MutableList<AccessibilityNodeInfo>,
    max: Int,
) {
    if (into.size >= max) return
    if (node.isVisibleToUser) into += node
    for (index in 0 until node.childCount) {
        if (into.size >= max) return
        node.getChild(index)?.let { collectVisibleNodes(it, into, max) }
    }
}

internal fun nodeMatchesAny(node: AccessibilityNodeInfo, matchTexts: List<String>): Boolean {
    val text = node.text?.toString()
    val desc = node.contentDescription?.toString()
    return matchTexts.any { match ->
        text?.contains(match, ignoreCase = true) == true || desc?.contains(match, ignoreCase = true) == true
    }
}

internal fun clickableSelfOrAncestor(
    node: AccessibilityNodeInfo,
    recyclable: MutableList<AccessibilityNodeInfo>,
): AccessibilityNodeInfo? {
    var current: AccessibilityNodeInfo? = node
    repeat(4) {
        if (current == null) return null
        if (current.isClickable && current.isEnabled) return current
        current = current.parent?.also { recyclable += it }
    }
    return if (current?.isClickable == true && current.isEnabled) current else null
}
