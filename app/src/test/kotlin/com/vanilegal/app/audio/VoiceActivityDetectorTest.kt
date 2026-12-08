package com.vanilegal.app.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceActivityDetectorTest {

    @Test
    fun `does not auto stop during silence before speech begins`() {
        val vad = VoiceActivityDetector(sensitivity = 70, silenceDurationMs = 2_500)
        var event = VadEvent.WAITING_FOR_SPEECH
        repeat(100) { index ->
            event = vad.onAmplitude(0.005f, index * 100_000_000L)
        }
        assertEquals(VadEvent.WAITING_FOR_SPEECH, event)
    }

    @Test
    fun `auto stops after configured silence following speech`() {
        val vad = VoiceActivityDetector(sensitivity = 70, silenceDurationMs = 2_500)
        assertEquals(VadEvent.SPEECH_STARTED, vad.onAmplitude(0.2f, 0L))
        assertEquals(VadEvent.SILENCE_STARTED, vad.onAmplitude(0.005f, 1_000_000_000L))
        assertEquals(VadEvent.SILENCE, vad.onAmplitude(0.005f, 2_000_000_000L))
        assertEquals(VadEvent.AUTO_STOP, vad.onAmplitude(0.005f, 3_600_000_000L))
    }

    @Test
    fun `higher sensitivity accepts quieter speech`() {
        val low = VoiceActivityDetector(sensitivity = 0, silenceDurationMs = 2_500)
        val high = VoiceActivityDetector(sensitivity = 100, silenceDurationMs = 2_500)

        assertEquals(VadEvent.WAITING_FOR_SPEECH, low.onAmplitude(0.05f, 0L))
        assertEquals(VadEvent.SPEECH_STARTED, high.onAmplitude(0.05f, 0L))
    }
}
