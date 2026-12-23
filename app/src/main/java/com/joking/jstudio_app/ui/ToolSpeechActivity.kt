package com.joking.jstudio_app.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import com.joking.jstudio_app.util.ToolSpeechBridge

class ToolSpeechActivity : ComponentActivity() {

    private var delivered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val language = intent.getStringExtra(ToolSpeechBridge.EXTRA_LANGUAGE) ?: "zh-CN"
        val prompt = intent.getStringExtra(ToolSpeechBridge.EXTRA_PROMPT)
        val maxSeconds = intent.getIntExtra(ToolSpeechBridge.EXTRA_MAX_SECONDS, 30).coerceIn(5, 60)
        val recognize = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, maxSeconds * 1000L)
            if (!prompt.isNullOrBlank()) putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
        }
        if (recognize.resolveActivity(packageManager) == null) {
            finishWith(null)
            return
        }
        runCatching { startActivityForResult(recognize, REQUEST_CODE) }
            .onFailure { finishWith(null) }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_CODE) return
        if (resultCode != Activity.RESULT_OK) {
            finishWith(null)
            return
        }
        val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        finishWith(text?.trim()?.takeIf { it.isNotEmpty() })
    }

    override fun onDestroy() {
        if (!delivered) finishWith(null)
        super.onDestroy()
    }

    private fun finishWith(text: String?) {
        if (delivered) return
        delivered = true
        ToolSpeechBridge.deliver(text)
        finish()
    }

    private companion object {
        const val REQUEST_CODE = 2109
    }
}
