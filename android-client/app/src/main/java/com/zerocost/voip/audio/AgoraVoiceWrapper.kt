package com.zerocost.voip.audio

import io.agora.rtc2.Constants
import io.agora.rtc2.RtcEngine

class AgoraVoiceWrapper(private val rtcEngine: RtcEngine?) : AudioProcessor {

    private var currentPreset: VoicePreset = VoicePreset.NONE

    override fun setPitch(factor: Float) {
        // Agora setLocalVoicePitch supports value range [0.5, 2.0]
        rtcEngine?.setLocalVoicePitch(factor.toDouble().coerceIn(0.5, 2.0))
    }

    override fun setPreset(preset: VoicePreset) {
        this.currentPreset = preset
        if (rtcEngine == null) return

        when (preset) {
            VoicePreset.NONE -> {
                rtcEngine.setAudioEffectPreset(Constants.AUDIO_EFFECT_OFF)
                rtcEngine.setLocalVoicePitch(1.0)
            }
            VoicePreset.DEEP_VOICE -> {
                rtcEngine.setAudioEffectPreset(Constants.VOICE_CHANGER_EFFECT_HULK)
            }
            VoicePreset.CHIPMUNK -> {
                rtcEngine.setAudioEffectPreset(Constants.VOICE_CHANGER_EFFECT_GIRL)
            }
            VoicePreset.ROBOT -> {
                // Ring-modulated metallic voice
                rtcEngine.setAudioEffectPreset(Constants.VOICE_CHANGER_EFFECT_PIGKING)
            }
            VoicePreset.RADIO -> {
                // Phonograph/vintage band-limited effect replicates telephone/radio sound
                rtcEngine.setAudioEffectPreset(Constants.ROOM_ACOUSTICS_PHONOGRAPH)
            }
        }
    }

    override fun processAudio(inputPcm: ShortArray, length: Int): ShortArray {
        // Agora handles DSP processing internally inside its native engine thread,
        // so we don't need to manually modify the byte buffer.
        return inputPcm.copyOf(length)
    }
}

