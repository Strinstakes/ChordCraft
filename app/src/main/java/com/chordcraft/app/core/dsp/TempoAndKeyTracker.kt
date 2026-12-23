package com.chordcraft.app.core.dsp

import com.chordcraft.app.domain.model.PitchClass
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class TempoAndKeyResult(
    val bpm: Float,
    val beatsMs: List<Long>,
    val keyRootIndex: Int,
    val isMajorKey: Boolean,
    val keyLabel: String
)

@Singleton
class TempoAndKeyTracker @Inject constructor() {

    companion object {
        // Krumhansl-Schmuckler major & minor key profiles
        private val MAJOR_PROFILE = floatArrayOf(
            6.35f, 2.23f, 3.48f, 2.33f, 4.38f, 4.09f, 2.52f, 5.19f, 2.39f, 3.66f, 2.29f, 2.88f
        )
        private val MINOR_PROFILE = floatArrayOf(
            6.33f, 2.68f, 3.52f, 5.38f, 2.60f, 3.53f, 2.54f, 4.75f, 3.98f, 2.69f, 3.34f, 3.17f
        )
    }

    fun analyze(
        chromaData: ChromaAnalysisData,
        durationMs: Long
    ): TempoAndKeyResult {
        val bpm = estimateBpm(chromaData.spectralFlux, chromaData.frameDurationMs)
        val beatsMs = trackBeats(chromaData.spectralFlux, chromaData.frameDurationMs, bpm, durationMs)
        val (keyRoot, isMajor) = estimateKey(chromaData.chromaFrames, chromaData.frameEnergy)
        val keyRootName = PitchClass.fromIndex(keyRoot).displayName(useFlats = false)
        val keyLabel = if (isMajor) "$keyRootName Major" else "$keyRootName Minor"

        return TempoAndKeyResult(
            bpm = bpm,
            beatsMs = beatsMs,
            keyRootIndex = keyRoot,
            isMajorKey = isMajor,
            keyLabel = keyLabel
        )
    }

    private fun estimateBpm(flux: FloatArray, frameDurationMs: Double): Float {
        if (flux.size < 16 || frameDurationMs <= 0.0) return 110f

        // Normalize onset envelope by subtracting local mean
        val normFlux = FloatArray(flux.size)
        for (i in flux.indices) {
            val s = max(0, i - 8)
            val e = min(flux.size - 1, i + 8)
            var sum = 0f
            for (j in s..e) sum += flux[j]
            val localMean = sum / (e - s + 1)
            normFlux[i] = (flux[i] - localMean).coerceAtLeast(0f)
        }

        val minLag = max(2, ((60_000.0 / 180.0) / frameDurationMs).roundToInt())
        val maxLag = min(normFlux.size / 2, ((60_000.0 / 60.0) / frameDurationMs).roundToInt())
        if (maxLag <= minLag) return 110f

        var bestLag = (minLag + maxLag) / 2
        var bestScore = -1.0

        for (lag in minLag..maxLag) {
            var ac = 0.0
            val count = normFlux.size - lag
            for (i in 0 until count) {
                ac += normFlux[i] * normFlux[i + lag]
            }
            val bpm = 60_000.0 / (lag * frameDurationMs)
            // Mild tempo prior centered near 110 BPM to avoid octave-double/half confusion
            val prior = 1.0 - 0.18 * kotlin.math.abs(bpm - 110.0) / 110.0
            val score = (ac / max(1, count)) * prior
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
        }

        val rawBpm = (60_000.0 / (bestLag * frameDurationMs)).toFloat()
        return rawBpm.coerceIn(60f, 180f)
    }

    private fun trackBeats(
        flux: FloatArray,
        frameDurationMs: Double,
        bpm: Float,
        durationMs: Long
    ): List<Long> {
        if (durationMs <= 0L) return emptyList()
        val beatPeriodMs = (60_000.0 / bpm).coerceIn(300.0, 1200.0)

        // Find best phase offset using onset envelope alignment
        val periodFrames = max(1, (beatPeriodMs / frameDurationMs).roundToInt())
        var bestPhase = 0
        var bestPhaseScore = -1.0
        for (phase in 0 until periodFrames) {
            var score = 0.0
            var f = phase
            while (f < flux.size) {
                score += flux[f]
                f += periodFrames
            }
            if (score > bestPhaseScore) {
                bestPhaseScore = score
                bestPhase = phase
            }
        }

        val beats = mutableListOf<Long>()
        var t = (bestPhase * frameDurationMs).toLong()
        while (t < durationMs) {
            beats.add(t)
            t += beatPeriodMs.roundToInt()
        }
        return beats
    }

    private fun estimateKey(
        chromaFrames: Array<FloatArray>,
        frameEnergy: FloatArray
    ): Pair<Int, Boolean> {
        if (chromaFrames.isEmpty()) return 0 to true

        val avgChroma = FloatArray(12)
        for (i in chromaFrames.indices) {
            val w = frameEnergy.getOrElse(i) { 1f }
            val c = chromaFrames[i]
            for (pc in 0 until 12) {
                avgChroma[pc] += c[pc] * w
            }
        }

        var bestKey = 0
        var bestIsMajor = true
        var bestCorr = Float.NEGATIVE_INFINITY

        for (root in 0 until 12) {
            val majorCorr = pearsonCorrelation(avgChroma, MAJOR_PROFILE, root)
            if (majorCorr > bestCorr) {
                bestCorr = majorCorr
                bestKey = root
                bestIsMajor = true
            }
            val minorCorr = pearsonCorrelation(avgChroma, MINOR_PROFILE, root)
            if (minorCorr > bestCorr) {
                bestCorr = minorCorr
                bestKey = root
                bestIsMajor = false
            }
        }
        return bestKey to bestIsMajor
    }

    private fun pearsonCorrelation(chroma: FloatArray, profile: FloatArray, shift: Int): Float {
        var meanA = 0f
        var meanB = 0f
        for (i in 0 until 12) {
            meanA += chroma[(i + shift) % 12]
            meanB += profile[i]
        }
        meanA /= 12f
        meanB /= 12f

        var num = 0f
        var denA = 0f
        var denB = 0f
        for (i in 0 until 12) {
            val da = chroma[(i + shift) % 12] - meanA
            val db = profile[i] - meanB
            num += da * db
            denA += da * da
            denB += db * db
        }
        val denom = sqrt(denA * denB)
        return if (denom > 1e-6f) num / denom else 0f
    }
}
