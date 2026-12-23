package com.joking.jstudio_app.overlay

object BallStyle {
    const val BODY_COLOR: Long = 0xFFF8FAFF

    const val EYE_COLOR: Long = 0xFF22231F

    const val BODY_DARK: Long = 0xFFE2E9F3

    const val BODY_LIGHT: Long = 0xFFFFFFFF

    const val EYE_DIAMETER_RATIO = 0.18f

    const val EYE_CENTER_GAP_RATIO = 0.39f

    const val EYE_CENTER_Y_RATIO = 0.47f

    const val BALL_DIAMETER_DP = 56f

    const val BALL_MIN_DP = 40f

    const val BALL_MAX_DP = 80f

    const val WINDOW_SIZE_DP = 72f

    fun windowSizeDp(ballDiameterDp: Float): Float = ballDiameterDp / 0.78f + 1f
}
