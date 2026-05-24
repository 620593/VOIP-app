package com.zerocost.voip.audio

enum class VoicePreset {
    NONE,
    DEEP_VOICE,   // Hulk-like deep pitch
    CHIPMUNK,     // High pitch
    ROBOT,        // Metallic ring-modulated effect
    RADIO         // Bandpass high-frequency crackly radio
}

interface AudioProcessor {
    fun processAudio(inputPcm: ShortArray, length: Int): ShortArray
    fun setPitch(factor: Float)
    fun setPreset(preset: VoicePreset)
}
