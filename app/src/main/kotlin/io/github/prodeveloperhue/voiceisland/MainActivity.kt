package io.github.prodeveloperhue.voiceisland

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {
    private val tick = Runnable { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<TextView>(R.id.status).text = Core.status()
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        findViewById<Switch>(R.id.enabled).apply {
            isChecked = prefs.getBoolean("on", true)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("on", on).apply() }
        }
        findViewById<Button>(R.id.accessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.app_info).setOnClickListener {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)))
        }
        findViewById<Button>(R.id.microphone).setOnClickListener {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
        findViewById<Button>(R.id.model).setOnClickListener {
            Model.download(this)
            refresh()
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onPause() {
        super.onPause()
        findViewById<Button>(R.id.model).removeCallbacks(tick)
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) =
        refresh()

    private fun refresh() {
        val me = ComponentName(this, IslandService::class.java)
        val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').any { ComponentName.unflattenFromString(it) == me }
        val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        findViewById<Button>(R.id.accessibility).setText(if (on) R.string.island_on else R.string.island_off)
        findViewById<Button>(R.id.microphone).apply {
            setText(if (mic) R.string.mic_on else R.string.mic_off)
            isEnabled = !mic
        }
        findViewById<Button>(R.id.model).apply {
            val percent = Model.percent
            val ready = Model.ready(context)
            text = when {
                ready -> getString(R.string.model_on)
                percent != null -> getString(R.string.model_loading, percent)
                Model.error != null -> getString(R.string.model_failed, Model.error)
                else -> getString(R.string.model_off)
            }
            isEnabled = !ready && percent == null
            removeCallbacks(tick)
            if (percent != null) postDelayed(tick, 500)
        }
    }
}
