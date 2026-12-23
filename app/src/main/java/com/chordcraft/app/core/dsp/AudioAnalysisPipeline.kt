package com.chordcraft.app.core.dsp

import android.net.Uri
import com.chordcraft.app.core.audio.AudioDecoder
import com.chordcraft.app.core.audio.DecodedAudio
import com.chordcraft.app.domain.model.AnalysisSpeedMode
import com.chordcraft.app.domain.model.AnalysisStage
import com.chordcraft.app.domain.model.SongAnalysis
import com.chordcraft.app.domain.model.SongSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioAnalysisPipeline @Inject constructor(
    private val audioDecoder: AudioDecoder,
    private val chromagramExtractor: ChromagramExtractor,
    private val tempoAndKeyTracker: TempoAndKeyTracker,
    private val chordRecognizer: ChordRecognizer
) {

    fun analyzeUri(
        uri: Uri,
        title: String?,
        artist: String?,
        sourceType: SongSourceType,
        cachedAudioPath: String? = null,
        speedMode: AnalysisSpeedMode = AnalysisSpeedMode.BALANCED,
        onCompleted: suspend (SongAnalysis) -> Unit
    ): Flow<AnalysisStage> = flow {
        emit(AnalysisStage.Running("Decoding audio stream...", 0.05f))

        val decoded = audioDecoder.decodeToMonoFloat(uri) { decProg ->
            // Progress inside callback can't emit directly; keep stage clean
        }
        emit(AnalysisStage.Running("Extracting 12-tone chromagram...", 0.35f))

        val analysis = analyzeDecodedAudio(
            decoded = decoded,
            title = title ?: audioDecoder.resolveDisplayName(uri),
            artist = artist ?: "Unknown Artist",
            sourceUri = uri.toString(),
            cachedAudioPath = cachedAudioPath,
            sourceType = sourceType,
            speedMode = speedMode,
            onStage = { label, prog ->
                // handled below
            }
        )

        emit(AnalysisStage.Running("Saving chord timeline & voicings...", 0.92f))
        onCompleted(analysis)
        emit(AnalysisStage.Completed(analysis.id))
    }.flowOn(Dispatchers.Default)

    fun analyzeDecodedAudio(
        decoded: DecodedAudio,
        title: String,
        artist: String,
        sourceUri: String,
        cachedAudioPath: String?,
        sourceType: SongSourceType,
        speedMode: AnalysisSpeedMode = AnalysisSpeedMode.BALANCED,
        onStage: (String, Float) -> Unit = { _, _ -> }
    ): SongAnalysis {
        onStage("Extracting chromagram...", 0.40f)
        val chromaData = chromagramExtractor.extract(
            samples = decoded.samples,
            sampleRate = decoded.sampleRate,
            hopSize = speedMode.hopSize
        )

        onStage("Tracking tempo & musical key...", 0.72f)
        val tempoAndKey = tempoAndKeyTracker.analyze(
            chromaData = chromaData,
            durationMs = decoded.durationMs
        )

        onStage("Running Viterbi chord decoder...", 0.85f)
        val chords = chordRecognizer.recognize(
            chromaData = chromaData,
            tempoAndKey = tempoAndKey,
            durationMs = decoded.durationMs
        )

        return SongAnalysis(
            id = UUID.randomUUID().toString(),
            title = title,
            artist = artist,
            sourceUri = sourceUri,
            cachedAudioPath = cachedAudioPath,
            sourceType = sourceType,
            durationMs = decoded.durationMs,
            sampleRate = decoded.originalSampleRate,
            tempoBpm = tempoAndKey.bpm,
            musicalKey = tempoAndKey.keyLabel,
            chords = chords,
            waveformPeaks = chromaData.waveformPeaks,
            beatsMs = tempoAndKey.beatsMs
        )
    }
}
