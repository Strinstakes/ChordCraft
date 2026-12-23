package com.chordcraft.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.chordcraft.app.domain.model.AnalysisSpeedMode
import com.chordcraft.app.domain.model.GuitarTuning
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "chordcraft_prefs")

data class UserSettings(
    val defaultCapo: Int = 0,
    val defaultTuning: GuitarTuning = GuitarTuning.STANDARD,
    val leftHanded: Boolean = false,
    val useFlats: Boolean = false,
    val analysisSpeedMode: AnalysisSpeedMode = AnalysisSpeedMode.BALANCED,
    val defaultPlaybackSpeed: Float = 1.0f,
    val tutorialHintDismissed: Boolean = false
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val DEFAULT_CAPO = intPreferencesKey("default_capo")
        val DEFAULT_TUNING = stringPreferencesKey("default_tuning")
        val LEFT_HANDED = booleanPreferencesKey("left_handed")
        val USE_FLATS = booleanPreferencesKey("use_flats")
        val ANALYSIS_MODE = stringPreferencesKey("analysis_mode")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val TUTORIAL_HINT_DISMISSED = booleanPreferencesKey("tutorial_hint_dismissed")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            defaultCapo = (prefs[Keys.DEFAULT_CAPO] ?: 0).coerceIn(0, 12),
            defaultTuning = GuitarTuning.fromId(prefs[Keys.DEFAULT_TUNING] ?: GuitarTuning.STANDARD.id),
            leftHanded = prefs[Keys.LEFT_HANDED] ?: false,
            useFlats = prefs[Keys.USE_FLATS] ?: false,
            analysisSpeedMode = runCatching {
                AnalysisSpeedMode.valueOf(prefs[Keys.ANALYSIS_MODE] ?: AnalysisSpeedMode.BALANCED.name)
            }.getOrDefault(AnalysisSpeedMode.BALANCED),
            defaultPlaybackSpeed = (prefs[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.5f, 1.5f),
            tutorialHintDismissed = prefs[Keys.TUTORIAL_HINT_DISMISSED] ?: false
        )
    }

    suspend fun setDefaultCapo(capo: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_CAPO] = capo.coerceIn(0, 12) }
    }

    suspend fun setDefaultTuning(tuning: GuitarTuning) {
        context.dataStore.edit { it[Keys.DEFAULT_TUNING] = tuning.id }
    }

    suspend fun setLeftHanded(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LEFT_HANDED] = enabled }
    }

    suspend fun setUseFlats(useFlats: Boolean) {
        context.dataStore.edit { it[Keys.USE_FLATS] = useFlats }
    }

    suspend fun setAnalysisSpeedMode(mode: AnalysisSpeedMode) {
        context.dataStore.edit { it[Keys.ANALYSIS_MODE] = mode.name }
    }

    suspend fun setDefaultPlaybackSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 1.5f) }
    }

    suspend fun setTutorialHintDismissed(dismissed: Boolean) {
        context.dataStore.edit { it[Keys.TUTORIAL_HINT_DISMISSED] = dismissed }
    }
}
