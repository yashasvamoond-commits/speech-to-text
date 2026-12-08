package com.vanilegal.app.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.sqrt

class AudioRecordingException(message: String, cause: Throwable? = null) : Exception(message, cause)

sealed interface RecorderEvent {
    data class Completed(
        val file: File,
        val reason: RecordingStopReason,
    ) : RecorderEvent

    data class Failed(val message: String) : RecorderEvent
}

enum class RecordingStopReason {
    MANUAL,
    SILENCE,
    MAX_LENGTH,
}

/**
 * Low-latency 16 kHz, mono, 16-bit PCM WAV recorder.
 *
 * AudioRecord runs on a dedicated thread. The UI observes a conflated amplitude flow for
 * its waveform and a SharedFlow for automatic completion/errors. Manual stop returns the
 * finalized WAV; automatic stop emits it exactly once.
 */
class AudioRecorderManager(
    private val cacheDir: File,
    private val scope: CoroutineScope,
) {

    private val lock = Any()
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _events = MutableSharedFlow<RecorderEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<RecorderEvent> = _events.asSharedFlow()

    private var session: Session? = null

    @SuppressLint("MissingPermission")
    fun start(
        sensitivity: Int,
        autoStopEnabled: Boolean,
        silenceDurationMs: Long,
    ): File = synchronized(lock) {
        session?.takeIf { !it.finished.get() }?.let {
            throw AudioRecordingException("A recording is already active")
        }
        cacheDir.mkdirs()
        deleteOrphanedFiles()

        val file = File.createTempFile("vanilegal_${UUID.randomUUID()}_", ".wav", cacheDir)
        var recorder: AudioRecord? = null
        var output: RandomAccessFile? = null
        try {
            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuffer <= 0) throw AudioRecordingException("Microphone buffer is unavailable")

            val requestedBufferSize = maxOf(minBuffer * 2, 4_096)
            val activeRecorder = createRecorder(MediaRecorder.AudioSource.VOICE_RECOGNITION, requestedBufferSize)
                ?: createRecorder(MediaRecorder.AudioSource.MIC, requestedBufferSize)
                ?: throw AudioRecordingException("Microphone could not be initialized")
            recorder = activeRecorder

            val activeOutput = RandomAccessFile(file, "rw")
            output = activeOutput
            activeOutput.setLength(0)
            activeOutput.write(ByteArray(WAV_HEADER_BYTES))

            activeRecorder.startRecording()
            if (activeRecorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw AudioRecordingException("Microphone did not start")
            }

            val newSession = Session(
                file = file,
                recorder = activeRecorder,
                output = activeOutput,
                sensitivity = sensitivity,
                autoStopEnabled = autoStopEnabled,
                silenceDurationMs = silenceDurationMs,
                bufferSize = requestedBufferSize,
            )
            session = newSession
            _isRecording.value = true
            _amplitude.value = 0f
            newSession.thread.start()
            file
        } catch (error: Exception) {
            runCatching { recorder?.stop() }
            recorder?.release()
            runCatching { output?.close() }
            file.delete()
            session = null
            _isRecording.value = false
            if (error is AudioRecordingException) throw error
            throw AudioRecordingException(error.message ?: "Microphone error", error)
        }
    }

    /** Stops and finalizes the active recording. Returns null if an automatic event owns it. */
    fun stop(): File? {
        val current = synchronized(lock) { session } ?: return null
        current.stopRequested.set(true)
        current.thread.join(STOP_JOIN_MS)
        synchronized(lock) {
            if (session === current) session = null
        }
        current.failure.get()?.let { throw AudioRecordingException(it) }
        if (!current.finished.get()) throw AudioRecordingException("Microphone did not stop promptly")
        return if (current.eventEmitted.get()) null else current.resultFile
    }

    fun cancel() {
        val current = synchronized(lock) { session } ?: return
        current.cancelled.set(true)
        current.stopRequested.set(true)
        current.thread.join(STOP_JOIN_MS)
        current.resultFile?.delete()
        current.file.delete()
        synchronized(lock) {
            if (session === current) session = null
        }
        _amplitude.value = 0f
    }

    fun release() = cancel()

    private fun record(current: Session) {
        val buffer = ShortArray(maxOf(512, current.bufferSize / 2))
        val encoded = ByteArray(buffer.size * 2)
        val byteBuffer = ByteBuffer.wrap(encoded).order(ByteOrder.LITTLE_ENDIAN)
        val vad = if (current.autoStopEnabled) {
            VoiceActivityDetector(current.sensitivity, current.silenceDurationMs)
        } else {
            null
        }
        val startedAt = System.nanoTime()
        var totalDataBytes = 0
        var stopReason = RecordingStopReason.MANUAL
        var autoStopped = false

        try {
            while (!current.stopRequested.get()) {
                val count = current.recorder.read(buffer, 0, buffer.size)
                when {
                    count < 0 -> throw AudioRecordingException(
                        "Audio read failed (${count}). The microphone may be in use by another app.",
                    )
                    count == 0 -> continue
                }

                byteBuffer.clear()
                var sumSquares = 0.0
                for (index in 0 until count) {
                    val sample = buffer[index].toInt()
                    byteBuffer.putShort(sample.toShort())
                    sumSquares += sample.toDouble() * sample.toDouble()
                }
                current.output.write(encoded, 0, count * 2)
                totalDataBytes += count * 2

                val rms = sqrt(sumSquares / count) / 32768.0
                val gain = 0.75f + current.sensitivity.coerceIn(0, 100) / 140f
                _amplitude.value = (rms * gain).toFloat().coerceIn(0f, 1f)

                if (vad?.onAmplitude(rms.toFloat(), System.nanoTime()) == VadEvent.AUTO_STOP) {
                    stopReason = RecordingStopReason.SILENCE
                    autoStopped = true
                    current.stopRequested.set(true)
                }

                val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
                if (elapsedMs >= MAX_RECORDING_MS) {
                    stopReason = RecordingStopReason.MAX_LENGTH
                    autoStopped = true
                    current.stopRequested.set(true)
                }
            }

            runCatching { current.recorder.stop() }
            runCatching { current.output.fd.sync() }
            writeWavHeader(current.output, totalDataBytes)
            current.resultFile = current.file
        } catch (error: Exception) {
            current.failure.set(error.message ?: "Audio recording failed")
            current.file.delete()
        } finally {
            runCatching { current.recorder.stop() }
            current.recorder.release()
            runCatching { current.output.close() }
            _isRecording.value = false
            _amplitude.value = 0f
            current.finished.set(true)
            current.done.countDown()

            if (!current.cancelled.get()) {
                val failure = current.failure.get()
                if (failure != null) {
                    scope.launch { _events.emit(RecorderEvent.Failed(failure)) }
                } else if (autoStopped) {
                    current.eventEmitted.set(true)
                    scope.launch { _events.emit(RecorderEvent.Completed(current.file, stopReason)) }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createRecorder(source: Int, bufferSize: Int): AudioRecord? = runCatching {
        val recorder = AudioRecord(
            source,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize,
        )
        if (recorder.state == AudioRecord.STATE_INITIALIZED) {
            recorder
        } else {
            recorder.release()
            null
        }
    }.getOrNull()

    private fun writeWavHeader(output: RandomAccessFile, dataSize: Int) {
        output.seek(0)
        output.writeBytes("RIFF")
        output.writeIntLe(36 + dataSize)
        output.writeBytes("WAVE")
        output.writeBytes("fmt ")
        output.writeIntLe(16)
        output.writeShortLe(1)
        output.writeShortLe(1)
        output.writeIntLe(SAMPLE_RATE)
        output.writeIntLe(SAMPLE_RATE * 2)
        output.writeShortLe(2)
        output.writeShortLe(16)
        output.writeBytes("data")
        output.writeIntLe(dataSize)
        output.seek(dataSize.toLong() + WAV_HEADER_BYTES)
    }

    private fun RandomAccessFile.writeIntLe(value: Int) {
        write(
            byteArrayOf(
                (value and 0xFF).toByte(),
                ((value ushr 8) and 0xFF).toByte(),
                ((value ushr 16) and 0xFF).toByte(),
                ((value ushr 24) and 0xFF).toByte(),
            ),
        )
    }

    private fun RandomAccessFile.writeShortLe(value: Int) {
        write(
            byteArrayOf(
                (value and 0xFF).toByte(),
                ((value ushr 8) and 0xFF).toByte(),
            ),
        )
    }

    private fun deleteOrphanedFiles() {
        // No session is active when start() reaches this point, so any leftover WAV belongs
        // to a previous process death and should not remain in cache.
        cacheDir.listFiles()?.forEach { file ->
            if (file.name.startsWith("vanilegal_") && file.extension == "wav") {
                file.delete()
            }
        }
    }

    private inner class Session(
        val file: File,
        val recorder: AudioRecord,
        val output: RandomAccessFile,
        val sensitivity: Int,
        val autoStopEnabled: Boolean,
        val silenceDurationMs: Long,
        val bufferSize: Int,
    ) {
        val stopRequested = AtomicBoolean(false)
        val cancelled = AtomicBoolean(false)
        val finished = AtomicBoolean(false)
        val eventEmitted = AtomicBoolean(false)
        val failure = AtomicReference<String?>(null)
        val done = CountDownLatch(1)
        @Volatile var resultFile: File? = null

        val thread = Thread({ record(this) }, "VaniLegal-AudioRecord").apply {
            isDaemon = true
        }
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val WAV_HEADER_BYTES = 44
        private const val MAX_RECORDING_MS = 10 * 60 * 1_000L
        private const val STOP_JOIN_MS = 3_000L
    }
}
