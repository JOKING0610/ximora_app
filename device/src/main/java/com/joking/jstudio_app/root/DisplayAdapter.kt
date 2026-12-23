package com.joking.jstudio_app.device.root

import com.joking.jstudio_app.core.localizedText
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Build
import android.os.IBinder
import android.view.Surface

internal object DisplayAdapter {
    const val WIDTH = 720
    const val HEIGHT = 1280
    const val DENSITY = 240

    fun create(context: Context, surface: Surface): VirtualDisplay {
        check(Build.VERSION.SDK_INT >= 34) { localizedText("系统原型需要 Android 14 或以上", "This system prototype requires Android 14 or later.") }
        var flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
            (1 shl 6) or
            (1 shl 8) or
            (1 shl 10) or
            (1 shl 11) or
            (1 shl 13) or
            (1 shl 14) or
            (1 shl 15)
        if (Build.VERSION.SDK_INT >= 35) flags = flags or (1 shl 16)
        val constructor = DisplayManager::class.java.getDeclaredConstructor(Context::class.java)
        constructor.isAccessible = true
        val manager = constructor.newInstance(context)
        val display = checkNotNull(manager.createVirtualDisplay(
            "MobileAgent", WIDTH, HEIGHT, DENSITY, surface, flags
        )) { localizedText("系统未返回虚拟屏", "The system returned no virtual display.") }
        try {
            val serviceManager = Class.forName("android.os.ServiceManager")
            val binder = serviceManager.getMethod("getService", String::class.java).invoke(null, "window")
            val windowManager = Class.forName("android.view.IWindowManager\$Stub")
                .getMethod("asInterface", IBinder::class.java).invoke(null, binder)
            Class.forName("android.view.IWindowManager")
                .getMethod("setDisplayImePolicy", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                .invoke(windowManager, display.display.displayId, 2)
            return display
        } catch (error: Exception) {
            display.release()
            throw error
        }
    }
}
