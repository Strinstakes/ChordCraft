package com.chordcraft.app.core.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.chordcraft.app.domain.model.GuitarVoicing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Kotlin Karplus-Strong physical-modeling plucked acoustic guitar synthesizer.
 * Used for:
 * 1) Real-time audio preview when tapping any guitar chord diagram.
 * 2) Generating an offline playable acoustic guitar demo song so users can test chord analysis immediately.
 */
@Singleton
class GuitarSynthesizer @Inject constructor() {

    companion object {
        const val SAMPLE_RATE = 22050
    }

    suspend fun playVoicing(voicing: GuitarVoicing) {
        playMidiNotes(voicing.soundingMidiNotes())
    }

    suspend fun playMidiNotes(midiNotes: List<Int>, durationSec: Float = 1.6f) = withContext(Dispatchers.IO) {
        if (midiNotes.isEmpty()) return@withContext

        val samples = synthesizeStrum(
            midiNotes = midiNotes,
            durationSec = durationSec,
            strumDelayMs = 28f,
            damping = 0.996f
        )
        val pcm16 = floatToPcm16(samples)

        val bufferBytes = pcm16.size * 2
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(bufferBytes)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(minBuf)
            .build()

        try {
            track.write(pcm16, 0, pcm16.size)
            track.play()
            kotlinx.coroutines.delay(1650L)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    /**
     * Generates a rich 18-second acoustic guitar chord progression WAV:
     * G -> D -> Em -> C -> G -> D -> C -> G (at ~106 BPM)
     */
    fun generateDemoSongWav(outputFile: File): File {
        data class DemoChordEvent(val midiNotes: List<Int>, val startSec: Float, val durSec: Float)

        val gMaj = listOf(43, 47, 50, 55, 59, 67)
        val dMaj = listOf(50, 57, 62, 66)
        val eMin = listOf(40, 47, 52, 55, 59, 64)
        val cMaj = listOf(48, 52, 55, 60, 64)

        val beatSec = 0.56f // ~107 BPM
        val chordBarSec = beatSec * 4f // ~2.24s per bar
        val progression = listOf(gMaj, dMaj, eMin, cMaj, gMaj, dMaj, cMaj, gMaj)

        val totalSec = progression.size * chordBarSec + 1.0f
        val totalSamples = (totalSec * SAMPLE_RATE).toInt()
        val mix = FloatArray(totalSamples)

        progression.forEachIndexed { barIdx, notes ->
            val barStart = barIdx * chordBarSec
            // Down-strum on beat 1, softer strums on beats 2.5 and 3.5 for realistic folk rhythm
            val strums = listOf(
                barStart to 1.0f,
                barStart + beatSec * 1.5f to 0.72f,
                barStart + beatSec * 2.5f to 0.85f,
                barStart + beatSec * 3.5f to 0.65f
            )
            val barEnd = barStart + chordBarSec
            strums.forEach { (startTime, velocity) ->
                val durInBar = (barEnd - startTime).coerceAtLeast(0.25f)
                val strum = synthesizeStrum(
                    midiNotes = notes,
                    durationSec = durInBar,
                    strumDelayMs = 22f,
                    damping = 0.995f
                )
                val fadeSamples = (0.025f * SAMPLE_RATE).toInt().coerceAtMost(strum.size)
                for (f in 0 until fadeSamples) {
                    val idx = strum.size - 1 - f
                    strum[idx] *= f.toFloat() / fadeSamples.toFloat()
                }
                val offset = (startTime * SAMPLE_RATE).toInt()
                for (i in strum.indices) {
                    val dst = offset + i
                    if (dst < mix.size) {
                        mix[dst] += strum[i] * velocity
                    }
                }
            }
        }

        // Normalize mix
        var peak = 0f
        for (s in mix) {
            val a = abs(s)
            if (a > peak) peak = a
        }
        if (peak > 1e-6f) {
            val scale = 0.9f / peak
            for (i in mix.indices) mix[i] *= scale
        }

        writeWavFile(outputFile, mix, SAMPLE_RATE)
        return outputFile
    }

    fun synthesizeStrum(
        midiNotes: List<Int>,
        durationSec: Float,
        strumDelayMs: Float = 24f,
        damping: Float = 0.996f,
        sampleRate: Int = SAMPLE_RATE
    ): FloatArray {
        val totalSamples = (durationSec * sampleRate).toInt().coerceAtLeast(1)
        val mix = FloatArray(totalSamples)
        val rng = Random(42)

        midiNotes.forEachIndexed { index, midi ->
            val freq = 440.0 * 2.0.pow((midi - 69) / 12.0)
            val delaySamples = ((index * strumDelayMs / 1000f) * sampleRate).toInt()
            val stringSamples = karplusStrongNote(
                freqHz = freq,
                numSamples = (totalSamples - delaySamples).coerceAtLeast(0),
                sampleRate = sampleRate,
                damping = damping,
                rng = rng
            )
            for (i in stringSamples.indices) {
                mix[delaySamples + i] += stringSamples[i] / midiNotes.size.toFloat()
            }
        }
        return mix
    }

    private fun karplusStrongNote(
        freqHz: Double,
        numSamples: Int,
        sampleRate: Int,
        damping: Float,
        rng: Random
    ): FloatArray {
        if (numSamples <= 0 || freqHz <= 20.0) return FloatArray(0)
        val period = (sampleRate / freqHz).roundToInt().coerceAtLeast(2)
        val ring = FloatArray(period) { i ->
            val noise = rng.nextFloat() * 2f - 1f
            val fundamental = sin(2.0 * PI * i / period).toFloat()
            0.65f * noise + 0.35f * fundamental
        }
        val out = FloatArray(numSamples)
        var ptr = 0
        for (i in 0 until numSamples) {
            val nextPtr = (ptr + 1) % period
            val sample = ring[ptr]
            out[i] = sample
            ring[ptr] = damping * 0.5f * (ring[ptr] + ring[nextPtr])
            ptr = nextPtr
        }
        return out
    }

    private fun floatToPcm16(samples: FloatArray): ShortArray {
        val out = ShortArray(samples.size)
        for (i in samples.indices) {
            val clamped = samples[i].coerceIn(-1f, 1f)
            out[i] = (clamped * 32767f).toInt().toShort()
        }
        return out
    }

    fun writeWavFile(file: File, samples: FloatArray, sampleRate: Int = SAMPLE_RATE) {
        val pcm16 = floatToPcm16(samples)
        val dataBytes = pcm16.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataBytes)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16) // PCM fmt chunk size
            putShort(1) // PCM linear
            putShort(1) // mono
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(dataBytes)
        }.array()

        val body = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        pcm16.forEach { body.putShort(it) }

        file.parentFile?.mkdirs()
        FileOutputStream(file).use { fos ->
            fos.write(header)
            fos.write(body.array())
        }
    }
}
