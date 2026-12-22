package io.github.prodeveloperhue.voiceisland

object Core {
    init { System.loadLibrary("voice_core") }
    @JvmStatic external fun status(): String
}
