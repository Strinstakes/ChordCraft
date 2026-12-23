package com.chordcraft.app.core.dsp

import com.chordcraft.app.domain.model.ChordCandidate
import com.chordcraft.app.domain.model.ChordQuality
import com.chordcraft.app.domain.model.DetectedChord
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Hybrid DSP + Viterbi HMM chord recognizer.
 * - Matches harmonic-weighted chord templates across 10 qualities x 12 roots + No-Chord state.
 * - Incorporates bass chroma weighting, key-aware transition priors, and Viterbi smoothing.
 * - Aligns chord changes toward nearby detected beats when appropriate and returns top-3 alternatives.
 */
@Singleton
class ChordRecognizer @Inject constructor() {

    private data class ChordStateTemplate(
        val rootIndex: Int,
        val quality: ChordQuality,
        val template: FloatArray,
        val parsimonyBonus: Float
    )

    private val supportedQualities = listOf(
        ChordQuality.MAJOR,
        ChordQuality.MINOR,
        ChordQuality.DOMINANT7,
        ChordQuality.MAJOR7,
        ChordQuality.MINOR7,
        ChordQuality.SUS4,
        ChordQuality.SUS2,
        ChordQuality.DIMINISHED,
        ChordQuality.AUGMENTED,
        ChordQuality.POWER5
    )

    private val states: List<ChordStateTemplate> = buildTemplates()
    private val noChordStateIndex: Int = states.size // last state = UNKNOWN / No-Chord

    private fun buildTemplates(): List<ChordStateTemplate> {
        val list = mutableListOf<ChordStateTemplate>()
        for (root in 0 until 12) {
            for (quality in supportedQualities) {
                val vec = FloatArray(12) { -0.18f } // slight clash penalty for non-chord tones
                quality.intervals.forEachIndexed { idx, interval ->
                    val pc = (root + interval) % 12
                    val weight = when {
                        interval == 0 -> 1.0f
                        interval == 7 -> 0.85f
                        interval == 3 || interval == 4 -> 0.92f
                        else -> 0.68f
                    }
                    vec[pc] = weight
                    // Mild harmonic overtone contribution (perfect 5th above root/3rd)
                    val overtonePc = (pc + 7) % 12
                    if (vec[overtonePc] < 0f) {
                        vec[overtonePc] = 0.12f
                    }
                }
                // Parsimony bonus prevents unnecessary 7th/sus over-fitting on clean triads
                val parsimony = when (quality) {
                    ChordQuality.MAJOR, ChordQuality.MINOR -> 0.095f
                    ChordQuality.DOMINANT7, ChordQuality.MINOR7, ChordQuality.MAJOR7 -> 0.005f
                    ChordQuality.SUS4, ChordQuality.SUS2 -> 0.005f
                    ChordQuality.POWER5 -> -0.015f
                    ChordQuality.DIMINISHED, ChordQuality.AUGMENTED -> -0.02f
                    ChordQuality.UNKNOWN -> 0f
                    ChordQuality.ADD9 -> 0.0f
                }
                list.add(ChordStateTemplate(root, quality, normalizeTemplate(vec), parsimony))
            }
        }
        return list
    }

    private fun normalizeTemplate(vec: FloatArray): FloatArray {
        var normSq = 0.0
        for (v in vec) {
            if (v > 0f) normSq += v * v
        }
        val norm = sqrt(normSq).toFloat().coerceAtLeast(1e-6f)
        return FloatArray(vec.size) { i -> vec[i] / norm }
    }

    fun recognize(
        chromaData: ChromaAnalysisData,
        tempoAndKey: TempoAndKeyResult,
        durationMs: Long
    ): List<DetectedChord> {
        val frames = chromaData.chromaFrames
        if (frames.isEmpty()) return emptyList()

        val numFrames = frames.size
        val numStates = states.size + 1 // +1 for No-Chord

        // Compute scale-invariant energy threshold for silence / no-chord
        val sortedEnergy = chromaData.frameEnergy.sortedArray()
        val refEnergy = sortedEnergy[(sortedEnergy.size * 0.9f).toInt().coerceIn(0, sortedEnergy.lastIndex)]
        val silenceThreshold = (refEnergy * 0.05f).coerceAtLeast(1e-5f)

        // Diatonic pitch classes for the estimated key (adds gentle key awareness)
        val diatonicScale = if (tempoAndKey.isMajorKey) {
            setOf(0, 2, 4, 5, 7, 9, 11)
        } else {
            setOf(0, 2, 3, 5, 7, 8, 10)
        }.map { (tempoAndKey.keyRootIndex + it) % 12 }.toSet()

        val keyPrior = FloatArray(states.size) { idx ->
            val st = states[idx]
            val rootInKey = st.rootIndex in diatonicScale
            val chordPcs = st.quality.pitchClassesForRoot(com.chordcraft.app.domain.model.PitchClass.fromIndex(st.rootIndex))
            val allInKey = chordPcs.all { it in diatonicScale }
            when {
                allInKey -> 0.045f
                rootInKey -> 0.02f
                else -> 0f
            }
        }

        // Frame-wise score matrix [frame][state]
        val frameScores = Array(numFrames) { FloatArray(numStates) }
        for (f in 0 until numFrames) {
            val chroma = frames[f]
            val bass = chromaData.bassChromaFrames[f]
            val energy = chromaData.frameEnergy[f]

            if (energy < silenceThreshold) {
                for (s in 0 until states.size) frameScores[f][s] = -2.0f
                frameScores[f][noChordStateIndex] = 1.0f
                continue
            }

            var maxChordScore = Float.NEGATIVE_INFINITY
            for (s in 0 until states.size) {
                val st = states[s]
                var dot = 0f
                for (pc in 0 until 12) {
                    dot += chroma[pc] * st.template[pc]
                }
                val bassBonus = bass[st.rootIndex] * 0.14f
                val total = dot + st.parsimonyBonus + keyPrior[s] + bassBonus
                frameScores[f][s] = total
                if (total > maxChordScore) maxChordScore = total
            }
            // No-chord only wins if all templates match poorly
            frameScores[f][noChordStateIndex] = if (maxChordScore < 0.25f) 0.5f else -0.6f
        }

        // Convert frame scores into log-emission probabilities via softmax temperature
        val temperature = 7.0f
        val logEmissions = Array(numFrames) { f ->
            val scores = frameScores[f]
            val maxVal = scores.maxOrNull() ?: 0f
            var sumExp = 0.0
            val probs = DoubleArray(numStates)
            for (s in 0 until numStates) {
                val e = exp(((scores[s] - maxVal) * temperature).toDouble().coerceIn(-30.0, 0.0))
                probs[s] = e
                sumExp += e
            }
            FloatArray(numStates) { s -> ln((probs[s] / sumExp).coerceAtLeast(1e-9)).toFloat() }
        }

        // Viterbi decoding with musically informed transition penalties
        val stayLogProb = ln(0.90f)
        val switchSameRootLogProb = ln(0.015f)
        val switchOtherLogProb = ln(0.0008f)

        val dp = FloatArray(numStates) { s -> logEmissions[0][s] }
        val backptr = Array(numFrames) { IntArray(numStates) }

        for (f in 1 until numFrames) {
            val nextDp = FloatArray(numStates)
            val prevEmission = logEmissions[f]
            for (curr in 0 until numStates) {
                var bestPrev = 0
                var bestScore = Float.NEGATIVE_INFINITY
                val currRoot = if (curr < states.size) states[curr].rootIndex else -1
                for (prev in 0 until numStates) {
                    val trans = when {
                        prev == curr -> stayLogProb
                        prev < states.size && curr < states.size && states[prev].rootIndex == currRoot ->
                            switchSameRootLogProb
                        else -> switchOtherLogProb
                    }
                    val candidate = dp[prev] + trans
                    if (candidate > bestScore) {
                        bestScore = candidate
                        bestPrev = prev
                    }
                }
                nextDp[curr] = bestScore + prevEmission[curr]
                backptr[f][curr] = bestPrev
            }
            for (s in 0 until numStates) dp[s] = nextDp[s]
        }

        // Backtrack optimal chord sequence
        val bestPath = IntArray(numFrames)
        var bestFinalState = 0
        var bestFinalScore = Float.NEGATIVE_INFINITY
        for (s in 0 until numStates) {
            if (dp[s] > bestFinalScore) {
                bestFinalScore = dp[s]
                bestFinalState = s
            }
        }
        bestPath[numFrames - 1] = bestFinalState
        for (f in numFrames - 1 downTo 1) {
            bestPath[f - 1] = backptr[f][bestPath[f]]
        }

        // Group contiguous identical states into segments
        data class RawSegment(val stateIdx: Int, val startFrame: Int, val endFrame: Int)
        val rawSegments = mutableListOf<RawSegment>()
        var segStart = 0
        for (f in 1 until numFrames) {
            if (bestPath[f] != bestPath[segStart]) {
                rawSegments.add(RawSegment(bestPath[segStart], segStart, f))
                segStart = f
            }
        }
        rawSegments.add(RawSegment(bestPath[segStart], segStart, numFrames))

        // Absorb very short segments (< 350ms) into neighbors
        val minFrames = max(1, (350.0 / chromaData.frameDurationMs).toInt())
        val cleaned = mutableListOf<RawSegment>()
        for (seg in rawSegments) {
            if ((seg.endFrame - seg.startFrame) < minFrames && cleaned.isNotEmpty()) {
                val last = cleaned.removeAt(cleaned.lastIndex)
                cleaned.add(last.copy(endFrame = seg.endFrame))
            } else {
                cleaned.add(seg)
            }
        }
        // Merge adjacent segments that became identical after cleanup
        val merged = mutableListOf<RawSegment>()
        for (seg in cleaned) {
            val last = merged.lastOrNull()
            if (last != null && last.stateIdx == seg.stateIdx) {
                merged[merged.lastIndex] = last.copy(endFrame = seg.endFrame)
            } else {
                merged.add(seg)
            }
        }

        // Build final DetectedChord list with beat snapping, confidence, bass note & alternatives
        val frameMs = chromaData.frameDurationMs
        val beats = tempoAndKey.beatsMs
        val results = mutableListOf<DetectedChord>()

        merged.forEachIndexed { idx, seg ->
            val rawStartMs = (seg.startFrame * frameMs).toLong().coerceIn(0L, durationMs)
            val rawEndMs = if (idx == merged.lastIndex) durationMs else (seg.endFrame * frameMs).toLong().coerceIn(rawStartMs, durationMs)

            // Snap chord boundary softly to nearest beat if within 110ms
            val startMs = if (idx == 0) 0L else snapToNearestBeat(rawStartMs, beats, maxSnapMs = 110L)
            val endMs = if (idx == merged.lastIndex) durationMs else snapToNearestBeat(rawEndMs, beats, maxSnapMs = 110L)
            val fixedStart = results.lastOrNull()?.endMs ?: startMs
            val fixedEnd = max(fixedStart + 100L, endMs).coerceAtMost(durationMs)
            if (fixedEnd <= fixedStart) return@forEachIndexed

            if (seg.stateIdx == noChordStateIndex) {
                results.add(
                    DetectedChord(
                        id = UUID.randomUUID().toString(),
                        startMs = fixedStart,
                        endMs = fixedEnd,
                        rootIndex = 0,
                        quality = ChordQuality.UNKNOWN,
                        confidence = 0.45f,
                        alternatives = emptyList()
                    )
                )
                return@forEachIndexed
            }

            val st = states[seg.stateIdx]
            // Average state scores across segment frames to extract calibrated confidence & top-3 alternatives
            val avgScores = FloatArray(states.size)
            val count = (seg.endFrame - seg.startFrame).coerceAtLeast(1)
            val avgBass = FloatArray(12)
            for (f in seg.startFrame until seg.endFrame) {
                for (s in 0 until states.size) {
                    avgScores[s] += frameScores[f][s]
                }
                for (pc in 0 until 12) {
                    avgBass[pc] += chromaData.bassChromaFrames[f][pc]
                }
            }
            for (s in avgScores.indices) avgScores[s] /= count
            for (pc in avgBass.indices) avgBass[pc] /= count

            val sortedIndices = avgScores.indices.sortedByDescending { avgScores[it] }
            val topScore = avgScores[sortedIndices[0]]
            val chosenScore = avgScores[seg.stateIdx]
            val secondDistinct = sortedIndices.firstOrNull { it != seg.stateIdx }?.let { avgScores[it] } ?: 0f

            // Calibrate confidence 0.35..0.99 from template match strength + margin
            val margin = (chosenScore - secondDistinct).coerceIn(-0.2f, 0.35f)
            val calibratedConf = (0.48f + (topScore.coerceIn(0f, 1.1f) * 0.34f) + (margin * 0.55f))
                .coerceIn(0.35f, 0.99f)

            val alternatives = sortedIndices
                .filter { it != seg.stateIdx }
                .take(3)
                .mapIndexed { rank, altIdx ->
                    val altSt = states[altIdx]
                    val altConf = (calibratedConf * (0.72f - rank * 0.16f)).coerceIn(0.10f, 0.85f)
                    ChordCandidate(
                        rootIndex = altSt.rootIndex,
                        quality = altSt.quality,
                        confidence = altConf
                    )
                }

            // Detect distinct bass slash note if bass pitch is strongly dominant and != root
            var bestBassPc = 0
            var bestBassEnergy = -1f
            for (pc in 0 until 12) {
                if (avgBass[pc] > bestBassEnergy) {
                    bestBassEnergy = avgBass[pc]
                    bestBassPc = pc
                }
            }
            val slashBass = if (
                bestBassPc != st.rootIndex &&
                bestBassEnergy > 0.65f &&
                avgBass[st.rootIndex] < bestBassEnergy * 0.55f
            ) {
                bestBassPc
            } else {
                null
            }

            results.add(
                DetectedChord(
                    id = UUID.randomUUID().toString(),
                    startMs = fixedStart,
                    endMs = fixedEnd,
                    rootIndex = st.rootIndex,
                    quality = st.quality,
                    bassIndex = slashBass,
                    confidence = calibratedConf,
                    alternatives = alternatives
                )
            )
        }

        return results
    }

    private fun snapToNearestBeat(timeMs: Long, beats: List<Long>, maxSnapMs: Long): Long {
        if (beats.isEmpty()) return timeMs
        var lo = 0
        var hi = beats.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val v = beats[mid]
            if (v < timeMs) lo = mid + 1 else if (v > timeMs) hi = mid - 1 else return v
        }
        val candidates = listOfNotNull(beats.getOrNull(hi), beats.getOrNull(lo))
        val closest = candidates.minByOrNull { kotlin.math.abs(it - timeMs) } ?: return timeMs
        return if (kotlin.math.abs(closest - timeMs) <= maxSnapMs) closest else timeMs
    }
}
