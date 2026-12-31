package com.example.player.subtitle

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

data class DialogueAudioChunk(
    val wavBytes: ByteArray,
    val startPositionMs: Long,
    val endPositionMs: Long
)

/**
 * Intercepts decoded PCM audio frames live from ExoPlayer's audio pipeline without
 * pre-extracting the entire video's audio track. Uses lightweight RMS Voice Activity
 * Detection (VAD) to segment spoken dialogue utterances into short WAV clips (1-3.8s)
 * and emits each utterance immediately for live speech-to-subtitle inference.
 */
@UnstableApi
class LiveDialogueAudioSink : TeeAudioProcessor.AudioBufferSink {

    @Volatile
    var isEnabled: Boolean = false

    @Volatile
    var currentPlaybackPositionMs: Long = 0L

    private val chunkChannel = Channel<DialogueAudioChunk>(
        capacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val dialogueChunks: Flow<DialogueAudioChunk> = chunkChannel.receiveAsFlow()

    private var inputSampleRate = 48000
    private var inputChannels = 2
    private var inputEncoding = C.ENCODING_PCM_16BIT

    private val targetSampleRate = 16000
    private val pcmBuffer = ByteArrayOutputStream(16000 * 2 * 4)

    private var speechDetected = false
    private var speechDurationMs = 0L
    private var silenceDurationMs = 0L
    private var segmentStartPosMs = 0L

    private val lock = Any()

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        synchronized(lock) {
            inputSampleRate = sampleRateHz.coerceAtLeast(8000)
            inputChannels = channelCount.coerceAtLeast(1)
            inputEncoding = encoding
            resetSegmentLocked()
        }
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!isEnabled) return
        val encoding: Int
        val channels: Int
        val sampleRate: Int
        synchronized(lock) {
            encoding = inputEncoding
            channels = inputChannels
            sampleRate = inputSampleRate
        }
        if (encoding != C.ENCODING_PCM_16BIT &&
            encoding != C.ENCODING_PCM_FLOAT &&
            encoding != C.ENCODING_PCM_24BIT &&
            encoding != C.ENCODING_PCM_32BIT
        ) return

        runCatching {
            val copy = buffer.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN)
            val remaining = copy.remaining()
            if (remaining <= 0) return

            val mono16kBytes = convertToMono16kPcm16(copy, sampleRate, channels, encoding)
            if (mono16kBytes.isEmpty()) return

            val sampleCount = mono16kBytes.size / 2
            val chunkDurationMs = (sampleCount * 1000L) / targetSampleRate
            val rms = computeRms(mono16kBytes)
            val isVoiceActive = rms > 95.0

            synchronized(lock) {
                if (!isEnabled) return

                if (!speechDetected) {
                    if (isVoiceActive) {
                        speechDetected = true
                        segmentStartPosMs = (currentPlaybackPositionMs - chunkDurationMs).coerceAtLeast(0L)
                        speechDurationMs = chunkDurationMs
                        silenceDurationMs = 0L
                        pcmBuffer.write(mono16kBytes)
                    }
                } else {
                    pcmBuffer.write(mono16kBytes)
                    speechDurationMs += chunkDurationMs
                    if (isVoiceActive) {
                        silenceDurationMs = 0L
                    } else {
                        silenceDurationMs += chunkDurationMs
                    }

                    val reachedNaturalPause = silenceDurationMs >= 320L && speechDurationMs >= 750L
                    val reachedMaxWindow = speechDurationMs >= 3200L

                    if (reachedNaturalPause || reachedMaxWindow) {
                        emitSegmentLocked()
                    }
                }
            }
        }
    }

    fun forceFlushIfPending() {
        synchronized(lock) {
            if (speechDetected && speechDurationMs >= 700L) {
                emitSegmentLocked()
            } else {
                resetSegmentLocked()
            }
        }
    }

    fun reset() {
        synchronized(lock) {
            resetSegmentLocked()
        }
    }

    private fun emitSegmentLocked() {
        val rawPcm = pcmBuffer.toByteArray()
        val startMs = segmentStartPosMs
        val endMs = (startMs + speechDurationMs).coerceAtLeast(startMs + 500L)
        resetSegmentLocked()

        if (rawPcm.size >= targetSampleRate) { // >= 0.5s of 16kHz mono 16-bit PCM
            val wav = wrapWithWavHeader(rawPcm, targetSampleRate, 1, 16)
            chunkChannel.trySend(DialogueAudioChunk(wav, startMs, endMs))
        }
    }

    private fun resetSegmentLocked() {
        pcmBuffer.reset()
        speechDetected = false
        speechDurationMs = 0L
        silenceDurationMs = 0L
        segmentStartPosMs = 0L
    }

    private fun convertToMono16kPcm16(
        buffer: ByteBuffer,
        sampleRate: Int,
        channels: Int,
        encoding: Int
    ): ByteArray {
        val safeChannels = channels.coerceAtLeast(1)
        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_32BIT -> 4
            C.ENCODING_PCM_24BIT -> 3
            else -> 2
        }
        val totalFrames = buffer.remaining() / (bytesPerSample * safeChannels)
        if (totalFrames <= 0) return ByteArray(0)

        val step = (sampleRate.toDouble() / targetSampleRate.toDouble()).coerceAtLeast(1.0)
        val outCount = (totalFrames / step).toInt().coerceAtLeast(1)
        val out = ByteArray(outCount * 2)

        var frameIndex = 0.0
        var outPos = 0
        val startPos = buffer.position()
        val limit = buffer.limit()

        while (outPos + 1 < out.size && frameIndex.toInt() < totalFrames) {
            val fIdx = frameIndex.toInt()
            var sum = 0f
            for (ch in 0 until safeChannels) {
                val byteOffset = startPos + (fIdx * safeChannels + ch) * bytesPerSample
                if (byteOffset + bytesPerSample > limit) break
                val sample = when (encoding) {
                    C.ENCODING_PCM_FLOAT -> (buffer.getFloat(byteOffset).coerceIn(-1f, 1f) * 32767f)
                    C.ENCODING_PCM_32BIT -> (buffer.getInt(byteOffset) shr 16).toFloat()
                    C.ENCODING_PCM_24BIT -> {
                        val b0 = buffer.get(byteOffset).toInt() and 0xFF
                        val b1 = buffer.get(byteOffset + 1).toInt() and 0xFF
                        val b2 = buffer.get(byteOffset + 2).toInt()
                        val s24 = (b2 shl 16) or (b1 shl 8) or b0
                        (s24 shr 8).toFloat()
                    }
                    else -> buffer.getShort(byteOffset).toFloat()
                }
                sum += sample
            }
            val mono = (sum / safeChannels).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[outPos] = (mono and 0xFF).toByte()
            out[outPos + 1] = ((mono shr 8) and 0xFF).toByte()
            outPos += 2
            frameIndex += step
        }
        return if (outPos == out.size) out else out.copyOf(outPos)
    }

    private fun computeRms(pcm16: ByteArray): Double {
        if (pcm16.size < 2) return 0.0
        var sumSq = 0.0
        val count = pcm16.size / 2
        var i = 0
        while (i + 1 < pcm16.size) {
            val lo = pcm16[i].toInt() and 0xFF
            val hi = pcm16[i + 1].toInt()
            val sample = (hi shl 8) or lo
            sumSq += sample * sample.toDouble()
            i += 2
        }
        return sqrt(sumSq / count)
    }

    private fun wrapWithWavHeader(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcmData.size
        val totalSize = totalDataLen + 36

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM chunk size
        header.putShort(1) // AudioFormat = 1 (PCM)
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(totalDataLen)

        return header.array() + pcmData
    }
}
