package com.chordcraft.app.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.chordcraft.app.domain.model.DetectedChord
import com.chordcraft.app.domain.model.SongAnalysis
import com.chordcraft.app.domain.model.SongSourceType
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val sourceUri: String,
    val cachedAudioPath: String?,
    val sourceType: String,
    val durationMs: Long,
    val sampleRate: Int,
    val tempoBpm: Float?,
    val musicalKey: String?,
    val chordsJson: String,
    val waveformJson: String,
    val beatsJson: String,
    val analysisVersion: Int,
    val createdAtMs: Long,
    val lastPositionMs: Long
)

@Dao
interface SongDao {
    @Query("SELECT * FROM songs ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<SongEntity?>

    @Query("SELECT * FROM songs WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SongEntity?

    @Upsert
    suspend fun upsert(entity: SongEntity)

    @Query("UPDATE songs SET chordsJson = :chordsJson WHERE id = :id")
    suspend fun updateChords(id: String, chordsJson: String)

    @Query("UPDATE songs SET lastPositionMs = :positionMs WHERE id = :id")
    suspend fun updateLastPosition(id: String, positionMs: Long)

    @Query("DELETE FROM songs WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [SongEntity::class],
    version = 1,
    exportSchema = true
)
abstract class ChordCraftDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
}

object SongEntityMapper {
    private val json = Json { ignoreUnknownKeys = true }

    fun toEntity(model: SongAnalysis): SongEntity = SongEntity(
        id = model.id,
        title = model.title,
        artist = model.artist,
        sourceUri = model.sourceUri,
        cachedAudioPath = model.cachedAudioPath,
        sourceType = model.sourceType.name,
        durationMs = model.durationMs,
        sampleRate = model.sampleRate,
        tempoBpm = model.tempoBpm,
        musicalKey = model.musicalKey,
        chordsJson = json.encodeToString(model.chords),
        waveformJson = json.encodeToString(model.waveformPeaks),
        beatsJson = json.encodeToString(model.beatsMs),
        analysisVersion = model.analysisVersion,
        createdAtMs = model.createdAtMs,
        lastPositionMs = model.lastPositionMs
    )

    fun toDomain(entity: SongEntity): SongAnalysis = SongAnalysis(
        id = entity.id,
        title = entity.title,
        artist = entity.artist,
        sourceUri = entity.sourceUri,
        cachedAudioPath = entity.cachedAudioPath,
        sourceType = runCatching { SongSourceType.valueOf(entity.sourceType) }
            .getOrDefault(SongSourceType.LOCAL_FILE),
        durationMs = entity.durationMs,
        sampleRate = entity.sampleRate,
        tempoBpm = entity.tempoBpm,
        musicalKey = entity.musicalKey,
        chords = runCatching { json.decodeFromString<List<DetectedChord>>(entity.chordsJson) }
            .getOrDefault(emptyList()),
        waveformPeaks = runCatching { json.decodeFromString<List<Float>>(entity.waveformJson) }
            .getOrDefault(emptyList()),
        beatsMs = runCatching { json.decodeFromString<List<Long>>(entity.beatsJson) }
            .getOrDefault(emptyList()),
        analysisVersion = entity.analysisVersion,
        createdAtMs = entity.createdAtMs,
        lastPositionMs = entity.lastPositionMs
    )

    fun encodeChords(chords: List<DetectedChord>): String = json.encodeToString(chords)
}
