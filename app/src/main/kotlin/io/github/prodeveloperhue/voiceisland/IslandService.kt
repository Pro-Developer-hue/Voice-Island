package io.github.prodeveloperhue.voiceisland

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import io.github.prodeveloperhue.voiceisland.IslandView.State

/** Android restarts enabled accessibility services after reboot, so the island returns. */
class IslandService : AccessibilityService() {
    private var island: IslandView? = null
    private var dictation: Dictation? = null
    private var pending: (() -> Unit)? = null
    private val hide = Runnable { show(State.IDLE) }

    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    // A field, because SharedPreferences holds listeners only weakly.
    private val onSetting = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> apply() }

    override fun onServiceConnected() {
        remove()
        prefs.registerOnSharedPreferenceChangeListener(onSetting)
        apply()
    }

    /** Shows or hides the island to match the app's switch. */
    private fun apply() {
        if (!prefs.getBoolean("on", true)) remove()
        else if (island == null) add()
    }

    private fun add() {
        dictation = Dictation(this)
        val windows = getSystemService(WindowManager::class.java)
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        val statusBar = if (id > 0) resources.getDimensionPixelSize(id)
            else (24 * resources.displayMetrics.density).toInt()
        val notch = if (Build.VERSION.SDK_INT >= 29)
            windows.defaultDisplay.cutout?.safeInsetTop ?: 0 else 0
        val view = IslandView(this, statusBar, notch)
        view.setOnClickListener { tap() }
        view.setOnLongClickListener {
            dictation?.cancel()
            show(State.IDLE)
            openApp()
            true
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        if (Build.VERSION.SDK_INT >= 28) params.layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        windows.addView(view, params)
        island = view
    }

    private fun tap() {
        when (island?.state) {
            State.IDLE -> begin()
            State.LISTENING -> {
                dictation?.stop()
                show(State.THINKING)
            }
            State.CONFIRM -> {
                val run = pending
                show(State.IDLE)
                run?.invoke()
            }
            else -> {
                dictation?.cancel()
                show(State.IDLE)
            }
        }
    }

    private fun begin() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            return setUp("Allow mic in app")
        if (!Model.ready(this)) return setUp("Get model in app")
        if (Inserter.inPassword(this)) return message("Password field")
        show(State.LOADING)
        dictation?.start(object : Dictation.Listener {
            override fun onListening() = show(State.LISTENING)
            override fun onThinking() = show(State.THINKING)
            override fun onError(message: String) = message(message)
            override fun onText(text: String) {
                if (text.isEmpty()) return message("Heard nothing")
                // While a text box has focus, speech is typed unless it starts with "command".
                val forced = text.startsWith("command ")
                val command = if (forced || !Inserter.inTextBox(this@IslandService))
                    Core.parse(text.removePrefix("command ")) else ""
                when {
                    command.isNotEmpty() -> act(command)
                    forced -> message("Unknown command")
                    else -> type(text)
                }
            }
        })
    }

    private fun type(text: String) {
        when (Inserter.insert(this, text)) {
            Inserter.Result.TYPED -> {
                show(State.DONE)
                later(1000)
            }
            Inserter.Result.COPIED -> message("Copied, paste it")
            Inserter.Result.PASSWORD -> message("Password field")
        }
    }

    private fun act(command: String) {
        val outcome = Actions.run(this, command)
        if (outcome.confirm == null) return message(outcome.message)
        pending = outcome.confirm
        show(State.CONFIRM, outcome.message)
        later(6000)
    }

    private fun setUp(why: String) {
        message(why)
        openApp()
    }

    private fun openApp() =
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    private fun message(text: String) {
        show(State.MESSAGE, text)
        later(2500)
    }

    private fun show(state: State, label: String = state.label) {
        pending = null // any change of state drops an unanswered question
        island?.let {
            it.removeCallbacks(hide)
            it.show(state, label)
        }
    }

    private fun later(ms: Long) {
        island?.postDelayed(hide, ms)
    }

    private fun remove() {
        dictation?.shutdown()
        dictation = null
        val view = island ?: return
        view.removeCallbacks(hide)
        view.stop()
        getSystemService(WindowManager::class.java).removeView(view)
        island = null
    }

    override fun onUnbind(intent: Intent?): Boolean {
        prefs.unregisterOnSharedPreferenceChangeListener(onSetting)
        remove()
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
