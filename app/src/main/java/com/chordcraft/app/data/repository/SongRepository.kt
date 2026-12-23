package com.chordcraft.app.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.chordcraft.app.core.audio.AudioDecoder
import com.chordcraft.app.core.audio.GuitarSynthesizer
import com.chordcraft.app.core.database.SongDao
import com.chordcraft.app.core.database.SongEntityMapper
import com.chordcraft.app.core.dsp.AudioAnalysisPipeline
import com.chordcraft.app.core.network.OnlineAudioRepository
import com.chordcraft.app.domain.model.AnalysisSpeedMode
import com.chordcraft.app.domain.model.AnalysisStage
import com.chordcraft.app.domain.model.ChordQuality
import com.chordcraft.app.domain.model.SongAnalysis
import com.chordcraft.app.domain.model.SongSourceType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SongRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val songDao: SongDao,
    private val audioDecoder: AudioDecoder,
    private val analysisPipeline: AudioAnalysisPipeline,
    private val onlineAudioRepository: OnlineAudioRepository,
    private val guitarSynthesizer: GuitarSynthesizer
) {
    fun observeAllSongs(): Flow<List<SongAnalysis>> =
        songDao.observeAll().map { list -> list.map(SongEntityMapper::toDomain) }

    fun observeSong(id: String): Flow<SongAnalysis?> =
        songDao.observeById(id).map { it?.let(SongEntityMapper::toDomain) }

    suspend fun getSong(id: String): SongAnalysis? =
        songDao.getById(id)?.let(SongEntityMapper::toDomain)

    fun analyzeLocalUri(
        uri: Uri,
        speedMode: AnalysisSpeedMode
    ): Flow<AnalysisStage> = flow {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val title = audioDecoder.resolveDisplayName(uri)
        emit(AnalysisStage.Running("Copying audio locally for reliable playback...", 0.05f))

        // Cache a local copy in app files so playback & re-analysis always survive SAF permission expiry
        val localCopy = copyUriToAppStorage(uri, title)
        val targetUri = Uri.fromFile(localCopy)

        analysisPipeline.analyzeUri(
            uri = targetUri,
            title = title,
            artist = "Local Audio",
            sourceType = SongSourceType.LOCAL_FILE,
            cachedAudioPath = localCopy.absolutePath,
            speedMode = speedMode,
            onCompleted = { analysis ->
                songDao.upsert(SongEntityMapper.toEntity(analysis))
            }
        ).collect { emit(it) }
    }.catch { err ->
        emit(AnalysisStage.Failed(err.localizedMessage ?: "Failed to analyze local audio"))
    }.flowOn(Dispatchers.IO)

    fun analyzeOnlineUrl(
        url: String,
        title: String,
        artist: String,
        sourceType: SongSourceType,
        speedMode: AnalysisSpeedMode
    ): Flow<AnalysisStage> = flow {
        emit(AnalysisStage.Running("Validating public audio source...", 0.04f))
        val validation = onlineAudioRepository.validateAudioUrl(url)
        if (!validation.canAnalyze) {
            emit(AnalysisStage.Failed(validation.reason))
            return@flow
        }

        emit(AnalysisStage.Running("Downloading public audio stream...", 0.14f))
        val cachedFile = onlineAudioRepository.downloadToCache(url)
        val targetUri = Uri.fromFile(cachedFile)

        analysisPipeline.analyzeUri(
            uri = targetUri,
            title = title.ifBlank { url.substringAfterLast('/').substringBeforeLast('.') },
            artist = artist.ifBlank { validation.providerName },
            sourceType = sourceType,
            cachedAudioPath = cachedFile.absolutePath,
            speedMode = speedMode,
            onCompleted = { analysis ->
                songDao.upsert(SongEntityMapper.toEntity(analysis.copy(sourceUri = url)))
            }
        ).collect { emit(it) }
    }.catch { err ->
        emit(AnalysisStage.Failed(err.localizedMessage ?: "Failed to analyze online audio"))
    }.flowOn(Dispatchers.IO)

    fun generateAndAnalyzeDemoSong(speedMode: AnalysisSpeedMode): Flow<AnalysisStage> = flow {
        emit(AnalysisStage.Running("Synthesizing acoustic guitar demo (G-D-Em-C)...", 0.08f))
        val demoDir = File(context.filesDir, "songs").apply { mkdirs() }
        val demoFile = File(demoDir, "demo_acoustic_progression.wav")
        guitarSynthesizer.generateDemoSongWav(demoFile)
        val uri = Uri.fromFile(demoFile)

        analysisPipeline.analyzeUri(
            uri = uri,
            title = "Acoustic Demo (G–D–Em–C)",
            artist = "ChordCraft Synth Guitar",
            sourceType = SongSourceType.BUILTIN_DEMO,
            cachedAudioPath = demoFile.absolutePath,
            speedMode = speedMode,
            onCompleted = { analysis ->
                songDao.upsert(SongEntityMapper.toEntity(analysis))
            }
        ).collect { emit(it) }
    }.catch { err ->
        emit(AnalysisStage.Failed(err.localizedMessage ?: "Demo generation failed"))
    }.flowOn(Dispatchers.IO)

    suspend fun updateChordCorrection(
        songId: String,
        chordId: String,
        newRootIndex: Int,
        newQuality: ChordQuality,
        newBassIndex: Int?
    ) = withContext(Dispatchers.IO) {
        val current = getSong(songId) ?: return@withContext
        val updated = current.chords.map { chord ->
            if (chord.id == chordId) {
                chord.copy(
                    rootIndex = newRootIndex,
                    quality = newQuality,
                    bassIndex = newBassIndex,
                    confidence = 1.0f,
                    isUserCorrected = true
                )
            } else {
                chord
            }
        }
        songDao.updateChords(songId, SongEntityMapper.encodeChords(updated))
    }

    suspend fun updateLastPosition(songId: String, positionMs: Long) {
        songDao.updateLastPosition(songId, positionMs)
    }

    suspend fun deleteSong(songId: String) = withContext(Dispatchers.IO) {
        val song = getSong(songId)
        song?.cachedAudioPath?.let { path ->
            runCatching { File(path).delete() }
        }
        songDao.deleteById(songId)
    }

    private fun copyUriToAppStorage(uri: Uri, title: String): File {
        val songsDir = File(context.filesDir, "songs").apply { mkdirs() }
        val safeName = title.replace(Regex("[^A-Za-z0-9._-]"), "_").take(40)
        val mimeExt = context.contentResolver.getType(uri)?.substringAfterLast('/')
            ?.substringBefore(';')?.lowercase() ?: "audio"
        val outFile = File(songsDir, "${safeName}_${System.currentTimeMillis()}.$mimeExt")
        context.contentResolver.openInputStream(uri)?.use { input ->
            outFile.outputStream().use { output ->
                input.copyTo(output, bufferSize = 16 * 1024)
            }
        } ?: error("Cannot read selected audio file")
        return outFile
    }
}
