package com.vanilegal.app.audio

import kotlin.math.max

/** Lightweight amplitude VAD. It starts silence timing only after speech has been heard. */
class VoiceActivityDetector(
    sensitivity: Int,
    private val silenceDurationMs: Long,
) {
    private val baseThreshold: Float
    private val silenceDurationNanos: Long

    private var speechDetected = false
    private var silenceStartedAtNanos: Long? = null

    init {
        val safeSensitivity = sensitivity.coerceIn(0, 100)
        baseThreshold = 0.105f - (safeSensitivity / 100f) * 0.072f
        silenceDurationNanos = silenceDurationMs.coerceAtLeast(500L) * 1_000_000L
    }

    fun onAmplitude(amplitude: Float, nowNanos: Long): VadEvent {
        val normalized = amplitude.coerceIn(0f, 1f)
        if (normalized >= baseThreshold) {
            silenceStartedAtNanos = null
            if (!speechDetected) {
                speechDetected = true
                return VadEvent.SPEECH_STARTED
            }
            return VadEvent.SPEECH
        }

        if (!speechDetected) return VadEvent.WAITING_FOR_SPEECH

        val silenceStart = silenceStartedAtNanos
        if (silenceStart == null) {
            silenceStartedAtNanos = nowNanos
            return VadEvent.SILENCE_STARTED
        }

        val silentFor = max(0L, nowNanos - silenceStart)
        return if (silentFor >= silenceDurationNanos) VadEvent.AUTO_STOP else VadEvent.SILENCE
    }
}

enum class VadEvent {
    WAITING_FOR_SPEECH,
    SPEECH_STARTED,
    SPEECH,
    SILENCE_STARTED,
    SILENCE,
    AUTO_STOP,
}
