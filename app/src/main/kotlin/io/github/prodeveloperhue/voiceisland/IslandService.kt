package io.github.prodeveloperhue.voiceisland

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import io.github.prodeveloperhue.voiceisland.IslandView.State

/** Android restarts enabled accessibility services after reboot, so the island returns. */
class IslandService : AccessibilityService() {
    private var island: IslandView? = null
    private var next: Runnable? = null

    override fun onServiceConnected() {
        remove()
        val view = IslandView(this)
        view.setOnClickListener {
            when (view.state) {
                State.IDLE -> go(State.LISTENING, 8000) { go(State.IDLE) }
                State.LISTENING -> go(State.THINKING, 1200) {
                    go(State.DONE, 1000) { go(State.IDLE) }
                }
                else -> go(State.IDLE)
            }
        }
        view.setOnLongClickListener {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        params.y = (4 * resources.displayMetrics.density).toInt()
        getSystemService(WindowManager::class.java).addView(view, params)
        island = view
    }

    /** Switches state, replacing any pending transition. */
    private fun go(state: State, after: Long = 0, then: (() -> Unit)? = null) {
        val view = island ?: return
        next?.let { view.removeCallbacks(it) }
        next = null
        view.show(state)
        if (then != null) next = Runnable { then() }.also { view.postDelayed(it, after) }
    }

    private fun remove() {
        val view = island ?: return
        next?.let { view.removeCallbacks(it) }
        view.stop()
        getSystemService(WindowManager::class.java).removeView(view)
        island = null
    }

    override fun onUnbind(intent: Intent?): Boolean {
        remove()
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
