package com.joking.ximora.device.capture

interface FrameAccess {
    val width: Int
    val height: Int

    fun sample(l: Int, t: Int, r: Int, b: Int, grid: Int): IntArray

    fun snapshot(targetWidth: Int): android.graphics.Bitmap
}
