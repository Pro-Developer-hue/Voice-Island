package io.github.prodeveloperhue.voiceisland

object Core {
    init { System.loadLibrary("voice_core") }
    @JvmStatic external fun status(): String

    // Speech: call all of these from the same thread.
    @JvmStatic external fun open(modelPath: String): Long
    @JvmStatic external fun feed(handle: Long, audio: ShortArray, len: Int): String
    @JvmStatic external fun finish(handle: Long): String
    @JvmStatic external fun close(handle: Long)
}
