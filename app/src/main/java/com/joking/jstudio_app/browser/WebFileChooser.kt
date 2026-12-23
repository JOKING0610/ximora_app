package com.joking.jstudio_app.browser

import android.content.Intent
import android.net.Uri

object WebFileChooser {

    private var launcher: ((Intent) -> Unit)? = null
    private var pending: ((Array<Uri>?) -> Unit)? = null

    fun register(launch: ((Intent) -> Unit)?) {
        launcher = launch
        if (launch == null) {
            pending?.invoke(null)
            pending = null
        }
    }

    fun request(intent: Intent, onResult: (Array<Uri>?) -> Unit): Boolean {
        val l = launcher ?: return false
        pending?.invoke(null)
        pending = onResult
        l(intent)
        return true
    }

    fun deliver(uris: Array<Uri>?) {
        val cb = pending ?: return
        pending = null
        cb(uris)
    }
}
