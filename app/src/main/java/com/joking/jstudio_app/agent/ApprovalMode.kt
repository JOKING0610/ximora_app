package com.joking.jstudio_app.agent

object ApprovalMode {

    const val MANUAL = "manual"
    const val AUTO = "auto"
    const val FULL = "full"

    fun normalize(value: String?): String = when (value) {
        AUTO -> AUTO
        FULL -> FULL
        else -> MANUAL
    }

    fun needsUserConfirm(mode: String?, isHighRisk: Boolean): Boolean = when (normalize(mode)) {
        AUTO -> isHighRisk
        FULL -> false
        else -> true
    }

    fun skipsAllConfirms(mode: String?): Boolean = normalize(mode) == FULL
}
