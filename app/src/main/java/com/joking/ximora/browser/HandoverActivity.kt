package com.joking.ximora.browser

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.CompletableDeferred

class HandoverActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tabId = intent.getStringExtra(EXTRA_TAB_ID) ?: ""
        val reason = intent.getStringExtra(EXTRA_REASON).orEmpty()
        val holder = BrowserEngine.peek()
        val tab = holder?.pool?.tabById(tabId)
        if (holder == null || tab == null) {
            HandoverCoordinator.complete(tabId, HandoverResult.UNLOCKED)
            finish()
            return
        }

        val dp = resources.displayMetrics.density
        fun dp(v: Int) = (v * dp).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val info = TextView(this).apply {
            text = "网页已交给你处理\n$reason\n\n处理完成后点下方按钮,星梦(Ximora)会继续接手。"
            setPadding(dp(20), dp(24), dp(20), dp(8))
            textSize = 15f
        }
        root.addView(
            info,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        val content = FrameLayout(this)
        root.addView(
            content,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(24))
        }
        val btnDone = Button(this).apply { text = "处理好了" }
        val btnMine = Button(this).apply { text = "我自己做完了" }
        val btnCancel = Button(this).apply { text = "取消" }
        buttons.addView(btnDone, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        buttons.addView(btnMine, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        buttons.addView(btnCancel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(
            buttons,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        setContentView(root)

        holder.host.detach(tab.view)
        content.addView(
            tab.view,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )

        fun finishWith(result: HandoverResult) {
            (tab.view.parent as? ViewGroup)?.removeView(tab.view)
            HandoverCoordinator.complete(tabId, result)
            finish()
        }
        btnDone.setOnClickListener { finishWith(HandoverResult.DONE) }
        btnMine.setOnClickListener { finishWith(HandoverResult.DONE) }
        btnCancel.setOnClickListener { finishWith(HandoverResult.CANCEL) }
    }

    override fun onBackPressed() {
        val tabId = intent.getStringExtra(EXTRA_TAB_ID).orEmpty()
        HandoverCoordinator.complete(tabId, HandoverResult.UNLOCKED)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        val tabId = intent.getStringExtra(EXTRA_TAB_ID).orEmpty()
        HandoverCoordinator.completeIfPending(tabId, HandoverResult.UNLOCKED)
    }

    companion object {
        private const val EXTRA_TAB_ID = "tab_id"
        private const val EXTRA_REASON = "reason"

        fun launch(context: Context, tabId: String, reason: String) {
            val i = Intent(context, HandoverActivity::class.java)
                .putExtra(EXTRA_TAB_ID, tabId)
                .putExtra(EXTRA_REASON, reason.take(200))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        }
    }
}

object HandoverCoordinator {
    private val pending = java.util.concurrent.ConcurrentHashMap<String, CompletableDeferred<HandoverResult>>()

    fun open(tabId: String, reason: String): CompletableDeferred<HandoverResult> {
        val d = CompletableDeferred<HandoverResult>()
        pending[tabId] = d
        HandoverActivity.launch(appContext(), tabId, reason)
        return d
    }

    fun complete(tabId: String, result: HandoverResult) {
        pending.remove(tabId)?.complete(result)
    }

    fun completeIfPending(tabId: String, result: HandoverResult) {
        pending[tabId]?.let { d ->
            if (!d.isCompleted) {
                pending.remove(tabId)
                d.complete(result)
            }
        }
    }

    fun cleanup(tabId: String) {
        pending.remove(tabId)
    }

    private fun appContext(): Context = BrowserEngine.peek()?.appContext
        ?: throw IllegalStateException("browser engine not ready")
}
