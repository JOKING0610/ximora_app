package com.joking.jstudio_app.agent.tools

import android.content.Context
import android.net.ConnectivityManager
import java.io.IOException

object NovelThreads {

    const val DEFAULT = 128

    const val MIN = 1

    const val MAX = 1024

    fun adaptive(context: Context): Int {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        if (network == null || caps == null) throw IOException("当前无可用网络，无法下载小说")
        return DEFAULT.coerceIn(MIN, MAX)
    }
}
