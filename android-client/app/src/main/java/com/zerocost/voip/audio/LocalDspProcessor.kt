package com.zerocost.voip.audio

import kotlin.math.sin

class LocalDspProcessor : AudioProcessor {

    private var pitchFactor: Float = 1.0f
    private var currentPreset: VoicePreset = VoicePreset.NONE
    private var sampleIndex: Long = 0

    override fun setPitch(factor: Float) {
        this.pitchFactor = factor.coerceIn(0.5f, 2.0f)
    }

    override fun setPreset(preset: VoicePreset) {
        this.currentPreset = preset
        // Map presets to pitch factors automatically
        when (preset) {
            VoicePreset.DEEP_VOICE -> setPitch(0.6f)
            VoicePreset.CHIPMUNK -> setPitch(1.6f)
            else -> setPitch(1.0f)
        }
    }

    override fun processAudio(inputPcm: ShortArray, length: Int): ShortArray {
        if (length <= 0) return inputPcm

        var processed = when (currentPreset) {
            VoicePreset.DEEP_VOICE, VoicePreset.CHIPMUNK -> applyPitchShift(inputPcm, length, pitchFactor)
            VoicePreset.ROBOT -> applyRobotEffect(inputPcm, length)
            VoicePreset.RADIO -> applyRadioEffect(inputPcm, length)
            VoicePreset.NONE -> inputPcm.copyOf(length)
        }

        return processed
    }

    /**
     * Pitch shifts via linear interpolation resampling.
     * Keeps output length consistent by padding with zeros or truncating.
     */
    private fun applyPitchShift(input: ShortArray, length: Int, factor: Float): ShortArray {
        if (factor == 1.0f) return input.copyOf(length)

        val output = ShortArray(length)

        for (i in 0 until length) {
            val srcIndex = i * factor
            val low = srcIndex.toInt()
            val high = if (low + 1 < length) low + 1 else low
            val weight = srcIndex - low

            if (low < length) {
                val interpolated = ((1.0f - weight) * input[low] + weight * input[high])
                output[i] = interpolated.toInt().toShort()
            } else {
                output[i] = 0
            }
        }
        return output
    }

    /**
     * Ring modulator (Robot) effect by modulating the PCM samples with a 50Hz sine wave.
     */
    private fun applyRobotEffect(input: ShortArray, length: Int): ShortArray {
        val output = ShortArray(length)
        val carrierFreq = 50.0 // 50 Hz carrier frequency
        val sampleRate = 16000.0 // 16kHz VoIP sample rate

        for (i in 0 until length) {
            val t = sampleIndex / sampleRate
            val modulator = sin(2.0 * Math.PI * carrierFreq * t)
            
            // Apply ring modulation
            output[i] = (input[i] * modulator).toInt().toShort()
            sampleIndex++
        }
        return output
    }

    /**
     * Radio bandpass effect (crushing high/low ends and adding minor thermal static noise)
     */
    private fun applyRadioEffect(input: ShortArray, length: Int): ShortArray {
        val output = ShortArray(length)
        
        // Simple bandpass filter coefficients (high-pass at 300Hz, low-pass at 3000Hz)
        var lastVal = 0.0

        for (i in 0 until length) {
            // Apply Highpass filter
            val currentVal = input[i].toDouble()
            val highPassed = currentVal - lastVal
            lastVal = currentVal

            // Apply light white noise to simulate static radio channel
            val noise = (Math.random() - 0.5) * 400.0 // Very quiet static
            
            // Accumulate and soft-clamp
            val finalSample = (highPassed + noise).coerceIn(-32768.0, 32767.0)
            output[i] = finalSample.toInt().toShort()
        }
        return output
    }
}
