package io.github.prodeveloperhue.voiceisland

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.GestureResultCallback
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract.CommonDataKinds.Phone

/** Carries out a parsed command. */
object Actions {
    class Outcome(
        val message: String,
        /** When set, the message is a question and this runs only after a tap. */
        val confirm: (() -> Unit)? = null
    )

    fun run(service: AccessibilityService, command: String): Outcome {
        val verb = command.substringBefore('\t')
        val arg = command.substringAfter('\t', "")
        return try {
            when (verb) {
                "back" -> global(service, AccessibilityService.GLOBAL_ACTION_BACK)
                "home" -> global(service, AccessibilityService.GLOBAL_ACTION_HOME)
                "recents" -> global(service, AccessibilityService.GLOBAL_ACTION_RECENTS)
                "notifications" -> global(service, AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
                "scroll" -> scroll(service, arg == "down")
                "volume" -> volume(service, arg)
                "torch" -> torch(service, arg == "on")
                "open" -> open(service, arg)
                "alarm" -> alarm(service, arg)
                "call" -> call(service, arg)
                else -> Outcome("Unknown command")
            }
        } catch (e: Exception) {
            Outcome("Could not do that")
        }
    }

    private fun done(ok: Boolean = true) = Outcome(if (ok) "Done" else "Could not do that")

    private fun global(service: AccessibilityService, action: Int) =
        done(service.performGlobalAction(action))

    private fun scroll(service: AccessibilityService, down: Boolean): Outcome {
        val screen = service.resources.displayMetrics
        val x = screen.widthPixels / 2f
        val low = screen.heightPixels * 0.7f
        val high = screen.heightPixels * 0.3f
        val path = Path().apply {
            moveTo(x, if (down) low else high)
            lineTo(x, if (down) high else low)
        }
        val swipe = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 300)).build()
        return done(service.dispatchGesture(swipe, null as GestureResultCallback?, null))
    }

    private fun volume(service: AccessibilityService, how: String): Outcome {
        val audio = service.getSystemService(AudioManager::class.java)
        val step = when (how) {
            "up" -> AudioManager.ADJUST_RAISE
            "down" -> AudioManager.ADJUST_LOWER
            else -> AudioManager.ADJUST_MUTE
        }
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, step, AudioManager.FLAG_SHOW_UI)
        return done()
    }

    private fun torch(service: AccessibilityService, on: Boolean): Outcome {
        val cameras = service.getSystemService(CameraManager::class.java)
        val id = cameras.cameraIdList.firstOrNull {
            cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return Outcome("No torch")
        cameras.setTorchMode(id, on)
        return done()
    }

    /** "you tube" and "What's App" both reduce to the app's plain name. */
    private fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    private fun open(service: AccessibilityService, spoken: String): Outcome {
        val pm = service.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcher, 0)
            .map { plain(it.loadLabel(pm).toString()) to it.activityInfo.packageName }
        val want = plain(spoken)
        val match = apps.firstOrNull { it.first == want }
            ?: apps.filter { it.first.startsWith(want) }.minByOrNull { it.first.length }
            ?: apps.filter { want.length > 3 && want in it.first }.minByOrNull { it.first.length }
        val start = match?.let { pm.getLaunchIntentForPackage(it.second) }
            ?: return Outcome("App not found")
        service.startActivity(start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return done()
    }

    private fun alarm(service: AccessibilityService, time: String): Outcome {
        val (hour, minute) = time.split(':').map { it.toInt() }
        service.startActivity(Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return Outcome("Alarm $time")
    }

    /** Opens the dialer with the number filled in; the call button stays with the user. */
    private fun call(service: AccessibilityService, spoken: String): Outcome {
        if (service.checkSelfPermission(Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED) return Outcome("Allow contacts in app")
        val found = mutableListOf<Pair<String, String>>() // name to number
        service.contentResolver.query(Phone.CONTENT_URI,
            arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null,
            "${Phone.IS_SUPER_PRIMARY} DESC")?.use {
            while (it.moveToNext()) {
                val name = it.getString(0) ?: continue
                val number = it.getString(1) ?: continue
                found.add(name to number)
            }
        }
        val want = plain(spoken)
        var matches = found.filter { plain(it.first) == want }
        if (matches.isEmpty()) matches = found.filter { c ->
            c.first.split(' ').any { plain(it) == want }
        }
        if (matches.map { it.first }.distinct().size > 1) return Outcome("Many matches")
        val (name, number) = matches.firstOrNull() ?: return Outcome("Contact not found")
        return Outcome("Call ${name.take(10)}? Tap") {
            service.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
