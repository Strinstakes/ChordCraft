package com.chordcraft.app.core.dsp

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ChromaAnalysisData(
    /** [numFrames][12] L2-normalized harmonic chromagram (C=0..B=11). */
    val chromaFrames: Array<FloatArray>,
    /** [numFrames][12] L2-normalized low-frequency bass chromagram (55Hz..190Hz). */
    val bassChromaFrames: Array<FloatArray>,
    /** RMS energy per frame. */
    val frameEnergy: FloatArray,
    /** Half-wave rectified spectral flux onset envelope per frame. */
    val spectralFlux: FloatArray,
    /** Frame duration in milliseconds (hopSize / sampleRate * 1000). */
    val frameDurationMs: Double,
    /** Estimated tuning offset in semitones relative to A4=440Hz (-0.5..+0.5). */
    val tuningOffsetSemitones: Float,
    /** Downsampled waveform peak amplitudes (0..1) for UI rendering. */
    val waveformPeaks: List<Float>
)

@Singleton
class ChromagramExtractor @Inject constructor() {

    companion object {
        const val FFT_SIZE = 4096
        private const val MIN_FREQ_HZ = 55.0   // A1
        private const val MAX_FREQ_HZ = 2100.0 // ~C7
        private const val BASS_MAX_FREQ_HZ = 185.0 // ~F#3
        private const val WAVEFORM_BARS = 140
    }

    fun extract(
        samples: FloatArray,
        sampleRate: Int,
        hopSize: Int = 1024,
        onProgress: (Float) -> Unit = {}
    ): ChromaAnalysisData {
        if (samples.isEmpty()) {
            return ChromaAnalysisData(
                chromaFrames = emptyArray(),
                bassChromaFrames = emptyArray(),
                frameEnergy = FloatArray(0),
                spectralFlux = FloatArray(0),
                frameDurationMs = (hopSize * 1000.0) / sampleRate,
                tuningOffsetSemitones = 0f,
                waveformPeaks = emptyList()
            )
        }

        val fft = FftProcessor(FFT_SIZE)
        val halfBins = FFT_SIZE / 2
        val binFreqHz = sampleRate.toDouble() / FFT_SIZE

        val numFrames = max(1, ((samples.size - FFT_SIZE).coerceAtLeast(0) / hopSize) + 1)
        val minBin = max(1, (MIN_FREQ_HZ / binFreqHz).toInt())
        val maxBin = min(halfBins - 1, (MAX_FREQ_HZ / binFreqHz).toInt())
        val bassMaxBin = min(maxBin, (BASS_MAX_FREQ_HZ / binFreqHz).toInt())

        val realBuf = DoubleArray(FFT_SIZE)
        val imagBuf = DoubleArray(FFT_SIZE)
        val magBuf = DoubleArray(halfBins + 1)
        val prevLogMag = DoubleArray(maxBin + 1)

        // First pass: compute spectrograms & estimate global tuning offset
        val rawMagFrames = Array(numFrames) { FloatArray(maxBin + 1) }
        val frameEnergy = FloatArray(numFrames)
        val spectralFlux = FloatArray(numFrames)
        val tuningHistogram = DoubleArray(36) // 36 bins per semitone / 3 bins per semitone -> -0.5..+0.5

        val magScale = 1.0 / (FFT_SIZE * 0.25)
        for (frame in 0 until numFrames) {
            val offset = frame * hopSize
            fft.computeMagnitudeSpectrum(samples, offset, realBuf, imagBuf, magBuf)

            var energySum = 0.0
            var fluxSum = 0.0
            val outMag = rawMagFrames[frame]

            for (b in 1..maxBin) {
                val m = magBuf[b] * magScale
                outMag[b] = m.toFloat()
                energySum += m * m

                val logM = ln(1.0 + 6.0 * m)
                val diff = logM - prevLogMag[b]
                if (diff > 0.0) fluxSum += diff
                prevLogMag[b] = logM
            }

            frameEnergy[frame] = sqrt(energySum / maxBin).toFloat()
            spectralFlux[frame] = fluxSum.toFloat()

            // Collect tuning evidence from local spectral peaks
            for (b in max(minBin, 8) until maxBin - 1) {
                val m = magBuf[b]
                if (m > magBuf[b - 1] && m > magBuf[b + 1] && m > 0.5) {
                    val denom = magBuf[b - 1] - 2.0 * m + magBuf[b + 1]
                    val delta = if (abs(denom) > 1e-9) 0.5 * (magBuf[b - 1] - magBuf[b + 1]) / denom else 0.0
                    val exactFreq = (b + delta.coerceIn(-0.5, 0.5)) * binFreqHz
                    val midi = 69.0 + 12.0 * ln(exactFreq / 440.0) / ln(2.0)
                    val dev = midi - midi.roundToInt() // -0.5..+0.5
                    val histIdx = (((dev + 0.5) * 35.0).roundToInt()).coerceIn(0, 35)
                    tuningHistogram[histIdx] += m
                }
            }

            if (frame % 40 == 0) {
                onProgress((frame.toFloat() / numFrames) * 0.6f)
            }
        }

        // Estimate tuning deviation
        var bestTuningIdx = 17
        var bestTuningWeight = -1.0
        for (i in tuningHistogram.indices) {
            if (tuningHistogram[i] > bestTuningWeight) {
                bestTuningWeight = tuningHistogram[i]
                bestTuningIdx = i
            }
        }
        val tuningOffset = ((bestTuningIdx / 35.0) - 0.5).toFloat().coerceIn(-0.45f, 0.45f)

        // Precompute pitch-class weights for each FFT bin using Gaussian soft-mapping around semitones
        val binWeights = Array(maxBin + 1) { DoubleArray(12) }
        for (b in minBin..maxBin) {
            val freq = b * binFreqHz
            val midi = 69.0 + 12.0 * ln(freq / 440.0) / ln(2.0) - tuningOffset
            val nearestMidi = midi.roundToInt()
            val dist = midi - nearestMidi
            // Gaussian window around semitone center (sigma = 0.28 semitones)
            val semitoneWeight = exp(-0.5 * (dist / 0.28) * (dist / 0.28))
            val pc = ((nearestMidi % 12) + 12) % 12
            // Slight octave weighting favoring mid-guitar register (110Hz - 880Hz)
            val registerWeight = when {
                freq < 90.0 -> 0.75
                freq <= 660.0 -> 1.0
                freq <= 1320.0 -> 0.85
                else -> 0.65
            }
            binWeights[b][pc] = semitoneWeight * registerWeight
        }

        // Second pass: temporal harmonic smoothing (5-frame median-like emphasis) + chroma projection
        val chromaFrames = Array(numFrames) { FloatArray(12) }
        val bassChromaFrames = Array(numFrames) { FloatArray(12) }

        for (frame in 0 until numFrames) {
            val chroma = FloatArray(12)
            val bassChroma = FloatArray(12)
            val fStart = max(0, frame - 2)
            val fEnd = min(numFrames - 1, frame + 2)
            val span = (fEnd - fStart + 1).toDouble()

            for (b in minBin..maxBin) {
                // Temporal harmonic average suppresses sharp percussive drum spikes
                var temporalAvg = 0.0
                for (f in fStart..fEnd) {
                    temporalAvg += rawMagFrames[f][b]
                }
                temporalAvg /= span

                // Gentle log compression balances chord intervals without inflating weak 3rd partials
                val compressed = ln(1.0 + 2.5 * temporalAvg).toFloat()
                val weights = binWeights[b]
                for (pc in 0 until 12) {
                    val w = weights[pc].toFloat()
                    if (w > 0f) {
                        val contrib = compressed * w
                        chroma[pc] += contrib
                        if (b <= bassMaxBin) {
                            bassChroma[pc] += contrib
                        }
                    }
                }
            }

            normalizeL2InPlace(chroma)
            normalizeL2InPlace(bassChroma)
            chromaFrames[frame] = chroma
            bassChromaFrames[frame] = bassChroma

            if (frame % 40 == 0) {
                onProgress(0.6f + (frame.toFloat() / numFrames) * 0.35f)
            }
        }

        val waveform = computeWaveformPeaks(samples, WAVEFORM_BARS)
        onProgress(1.0f)

        return ChromaAnalysisData(
            chromaFrames = chromaFrames,
            bassChromaFrames = bassChromaFrames,
            frameEnergy = frameEnergy,
            spectralFlux = spectralFlux,
            frameDurationMs = (hopSize * 1000.0) / sampleRate,
            tuningOffsetSemitones = tuningOffset,
            waveformPeaks = waveform
        )
    }

    private fun normalizeL2InPlace(vec: FloatArray) {
        var normSq = 0.0
        for (v in vec) normSq += v * v
        val norm = sqrt(normSq).toFloat()
        if (norm > 1e-6f) {
            for (i in vec.indices) vec[i] /= norm
        }
    }

    private fun computeWaveformPeaks(samples: FloatArray, bars: Int): List<Float> {
        if (samples.isEmpty()) return List(bars) { 0f }
        val step = max(1, samples.size / bars)
        val peaks = FloatArray(bars)
        var globalMax = 1e-6f
        for (b in 0 until bars) {
            val start = b * step
            val end = min(samples.size, start + step)
            var peak = 0f
            for (i in start until end) {
                val a = abs(samples[i])
                if (a > peak) peak = a
            }
            peaks[b] = peak
            if (peak > globalMax) globalMax = peak
        }
        return peaks.map { (it / globalMax).coerceIn(0.05f, 1f) }
    }
}
