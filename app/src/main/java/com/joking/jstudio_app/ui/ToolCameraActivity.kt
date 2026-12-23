package com.joking.jstudio_app.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import com.joking.jstudio_app.util.ToolCameraBridge

class ToolCameraActivity : ComponentActivity() {

    private var delivered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val front = intent.getBooleanExtra(ToolCameraBridge.EXTRA_FRONT, false)
        val outputUri = intent.getParcelableExtra<Uri>(ToolCameraBridge.EXTRA_OUTPUT_URI)
        if (outputUri == null) {
            finishWith(null)
            return
        }
        val capture = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, outputUri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (front) {
                putExtra("android.intent.extras.CAMERA_FACING", 1)
                putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
            }
        }
        if (capture.resolveActivity(packageManager) == null) {
            finishWith(null)
            return
        }
        runCatching { startActivityForResult(capture, REQUEST_CODE) }
            .onFailure { finishWith(null) }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_CODE) return
        val outputUri = intent.getParcelableExtra<Uri>(ToolCameraBridge.EXTRA_OUTPUT_URI)
        if (resultCode != Activity.RESULT_OK || outputUri == null) {
            finishWith(null)
            return
        }
        finishWith(outputUri)
    }

    override fun onDestroy() {
        if (!delivered) finishWith(null)
        super.onDestroy()
    }

    private fun finishWith(uri: Uri?) {
        if (delivered) return
        delivered = true
        ToolCameraBridge.deliver(uri)
        finish()
    }

    private companion object {
        const val REQUEST_CODE = 2110
    }
}
