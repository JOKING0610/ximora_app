package com.joking.jstudio_app.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import com.joking.jstudio_app.util.ToolFilePickerBridge

class ToolFilePickerActivity : ComponentActivity() {

    private var delivered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kind = intent.getStringExtra(ToolFilePickerBridge.EXTRA_KIND) ?: "file"
        val multiple = intent.getBooleanExtra(ToolFilePickerBridge.EXTRA_MULTIPLE, false)
        val picker = when (kind) {
            "image" -> if (multiple) {
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    type = "image/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
            } else {
                Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            }
            "directory" -> Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            else -> Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                if (multiple) putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }
        runCatching { startActivityForResult(picker, REQUEST_CODE) }
            .onFailure { finishWith(emptyList()) }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_CODE) return
        if (resultCode != Activity.RESULT_OK || data == null) {
            finishWith(emptyList())
            return
        }
        val uris = mutableListOf<Uri>()
        data.data?.let { uris += it }
        data.clipData?.let { clip ->
            for (index in 0 until clip.itemCount) uris += clip.getItemAt(index).uri
        }
        finishWith(uris.distinct())
    }

    override fun onDestroy() {
        if (!delivered) finishWith(emptyList())
        super.onDestroy()
    }

    private fun finishWith(uris: List<Uri>) {
        if (delivered) return
        delivered = true
        ToolFilePickerBridge.deliver(uris)
        finish()
    }

    private companion object {
        const val REQUEST_CODE = 2108
    }
}
