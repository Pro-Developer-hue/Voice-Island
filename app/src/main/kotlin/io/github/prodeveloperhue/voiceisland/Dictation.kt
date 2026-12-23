package io.github.prodeveloperhue.voiceisland

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

private const val RATE = 16000

/** Microphone to text, on one worker thread. Audio stays in memory and is never stored. */
class Dictation(private val context: Context) {
    interface Listener {
        fun onListening()
        fun onThinking()
        fun onText(text: String)
        fun onError(message: String)
    }

    private class Session {
        @Volatile var stop = false
        @Volatile var cancelled = false
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var handle = 0L // worker thread only
    private var current: Session? = null
    private val unload = Runnable { if (!worker.isShutdown) worker.execute { close() } }

    fun start(listener: Listener) {
        cancel()
        main.removeCallbacks(unload)
        val session = Session()
        current = session
        worker.execute {
            try {
                run(session, listener)
            } catch (e: Throwable) {
                post(session) { listener.onError("Dictation failed") }
            }
            // Keep the model briefly for a follow-up sentence, then free its RAM.
            main.removeCallbacks(unload)
            main.postDelayed(unload, 30_000)
        }
    }

    /** Finish and deliver the text. */
    fun stop() { current?.stop = true }

    /** Drop the current dictation. */
    fun cancel() { current?.cancelled = true }

    fun shutdown() {
        cancel()
        main.removeCallbacks(unload)
        worker.execute { close() }
        worker.shutdown()
    }

    private fun close() {
        if (handle != 0L) Core.close(handle)
        handle = 0
    }

    private fun post(session: Session, action: () -> Unit) {
        main.post { if (!session.cancelled) action() }
    }

    @SuppressLint("MissingPermission") // the service checks before calling start
    private fun run(session: Session, listener: Listener) {
        if (session.cancelled) return
        if (handle == 0L) handle = Core.open(Model.dir(context).absolutePath)
        if (handle == 0L) return post(session) { listener.onError("Model failed") }
        if (session.cancelled) return

        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT)
        // 4 s of buffer, so a slow phone does not drop words.
        val record = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE * 8))
        var text = ""
        try {
            if (record.state != AudioRecord.STATE_INITIALIZED)
                return post(session) { listener.onError("Mic busy") }
            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING)
                return post(session) { listener.onError("Mic busy") }
            post(session) { listener.onListening() }

            val chunk = ShortArray(RATE / 10)
            var samples = 0
            var changedAt = 0
            var silent = true
            var tail = 3 // 0.3 s after the stop tap, so the last word is not cut
            while (!session.cancelled && tail > 0) {
                if (session.stop) tail--
                val n = record.read(chunk, 0, chunk.size)
                if (n <= 0) return post(session) { listener.onError("Mic busy") }
                samples += n
                if (silent) silent = (0 until n).all { chunk[it] == 0.toShort() }
                // Android feeds pure zeros when it blocks the microphone.
                if (silent && samples > RATE * 2)
                    return post(session) { listener.onError("Mic blocked") }
                val heard = Core.feed(handle, chunk, n)
                if (heard != text) {
                    text = heard
                    changedAt = samples
                }
                val quiet = samples - changedAt
                if (text.isEmpty() && samples > RATE * 8) break
                if (text.isNotEmpty() && quiet > RATE * 7 / 2) break
                if (samples > RATE * 60) break
            }
        } finally {
            record.release()
            // Also resets the recognizer after a cancel or an error.
            text = Core.finish(handle)
        }
        post(session) { listener.onThinking() }
        post(session) { listener.onText(text) }
    }
}
