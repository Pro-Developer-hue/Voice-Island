package io.github.prodeveloperhue.voiceisland

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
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
        findViewById<Switch>(R.id.sd).setOnCheckedChangeListener { _, on ->
            Model.move(this, on)
            refresh()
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
        findViewById<Button>(R.id.contacts).setOnClickListener {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 2)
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
        findViewById<Button>(R.id.contacts).apply {
            val allowed = checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
            setText(if (allowed) R.string.contacts_on else R.string.contacts_off)
            isEnabled = !allowed
        }
        findViewById<Switch>(R.id.sd).apply {
            val shown = Model.sdRoot(context) != null || Model.onSd(context)
            visibility = if (shown) View.VISIBLE else View.GONE
            isEnabled = Model.percent == null && Model.movingTo == null
            isChecked = Model.movingTo ?: Model.onSd(context)
        }
        findViewById<Button>(R.id.model).apply {
            val percent = Model.percent
            val ready = Model.ready(context)
            val moving = Model.movingTo != null
            text = when {
                moving -> getString(R.string.model_moving)
                ready && Model.error != null -> getString(R.string.move_failed, Model.error)
                ready -> getString(R.string.model_on)
                percent != null -> getString(R.string.model_loading, percent)
                Model.error != null -> getString(R.string.model_failed, Model.error)
                else -> getString(R.string.model_off)
            }
            isEnabled = !ready && percent == null && !moving
            removeCallbacks(tick)
            if (percent != null || moving) postDelayed(tick, 500)
        }
    }
}
