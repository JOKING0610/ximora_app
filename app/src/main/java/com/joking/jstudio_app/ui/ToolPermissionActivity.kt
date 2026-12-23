package com.joking.jstudio_app.ui

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import com.joking.jstudio_app.util.ToolPermissionBridge

class ToolPermissionActivity : ComponentActivity() {

    private var delivered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val permissions = intent.getStringArrayExtra(ToolPermissionBridge.EXTRA_PERMISSIONS).orEmpty()
        if (permissions.isEmpty()) {
            finishWith(false)
            return
        }
        ActivityCompat.requestPermissions(this, permissions, REQUEST_CODE)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CODE) return
        val granted = grantResults.isNotEmpty() &&
            grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        finishWith(granted)
    }

    override fun onDestroy() {
        if (!delivered) finishWith(false)
        super.onDestroy()
    }

    private fun finishWith(granted: Boolean) {
        if (delivered) return
        delivered = true
        ToolPermissionBridge.deliver(granted)
        finish()
    }

    private companion object {
        const val REQUEST_CODE = 2107
    }
}
