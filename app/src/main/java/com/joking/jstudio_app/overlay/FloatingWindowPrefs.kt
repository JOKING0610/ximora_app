package com.joking.jstudio_app.overlay

import android.content.Context

object FloatingWindowPrefs {
    private const val FILE_NAME = "floating_window"
    private const val KEY_WIDTH = "width"
    private const val KEY_HEIGHT = "height"
    private const val KEY_X = "x"
    private const val KEY_Y = "y"

    data class Frame(
        val widthDp: Float,
        val heightDp: Float,
        val xDp: Float,
        val yDp: Float,
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): Frame? {
        val p = prefs(context)
        if (!p.contains(KEY_WIDTH) || !p.contains(KEY_HEIGHT) ||
            !p.contains(KEY_X) || !p.contains(KEY_Y)
        ) {
            return null
        }
        val w = p.getFloat(KEY_WIDTH, Float.NaN)
        val h = p.getFloat(KEY_HEIGHT, Float.NaN)
        val x = p.getFloat(KEY_X, Float.NaN)
        val y = p.getFloat(KEY_Y, Float.NaN)
        if (!w.isFinite() || !h.isFinite() || !x.isFinite() || !y.isFinite()) return null
        if (w <= 0f || h <= 0f) return null
        return Frame(widthDp = w, heightDp = h, xDp = x, yDp = y)
    }

    fun save(context: Context, frame: Frame) {
        prefs(context).edit()
            .putFloat(KEY_WIDTH, frame.widthDp)
            .putFloat(KEY_HEIGHT, frame.heightDp)
            .putFloat(KEY_X, frame.xDp)
            .putFloat(KEY_Y, frame.yDp)
            .apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }
}
