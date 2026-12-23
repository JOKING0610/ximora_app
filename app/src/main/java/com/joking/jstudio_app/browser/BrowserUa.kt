package com.joking.jstudio_app.browser

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object BrowserUa {
    const val MOBILE = "mobile"
    const val DESKTOP = "desktop"

    private const val PREFS = "browser_prefs"
    private const val KEY_UA_MODE = "ua_mode"

    var mode: String by mutableStateOf(MOBILE)
        private set

    fun isMobile(): Boolean = mode != DESKTOP

    fun load(context: Context) {
        mode = normalize(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_UA_MODE, MOBILE))
    }

    fun set(context: Context, value: String): Boolean {
        val v = normalize(value)
        if (v == mode) return false
        mode = v
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_UA_MODE, v).apply()
        return true
    }

    private fun normalize(value: String?): String = if (value == DESKTOP) DESKTOP else MOBILE
}
