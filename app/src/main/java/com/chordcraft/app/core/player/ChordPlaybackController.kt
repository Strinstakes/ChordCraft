package com.chordcraft.app.core.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class PlaybackState(
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val loopStartMs: Long? = null,
    val loopEndMs: Long? = null,
    val loadedUri: String? = null,
    val errorMessage: String? = null
)

@Singleton
class ChordPlaybackController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: ExoPlayer? = null
    private var pollingJob: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        return ExoPlayer.Builder(context)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { exo ->
                exo.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _state.update { it.copy(isPlaying = isPlaying) }
                        if (isPlaying) startPolling() else stopPolling()
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        val dur = exo.duration.takeIf { it != C.TIME_UNSET } ?: _state.value.durationMs
                        _state.update {
                            it.copy(
                                isReady = playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED,
                                isBuffering = playbackState == Player.STATE_BUFFERING,
                                durationMs = dur,
                                positionMs = exo.currentPosition.coerceAtLeast(0L)
                            )
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        _state.update {
                            it.copy(
                                isPlaying = false,
                                isBuffering = false,
                                errorMessage = error.localizedMessage ?: "Playback failed"
                            )
                        }
                    }
                })
                player = exo
            }
    }

    fun load(uriString: String, startPositionMs: Long = 0L, autoPlay: Boolean = false) {
        val exo = ensurePlayer()
        if (_state.value.loadedUri == uriString && _state.value.isReady) {
            if (startPositionMs > 0L) seekTo(startPositionMs)
            if (autoPlay) play()
            return
        }

        _state.update {
            it.copy(
                loadedUri = uriString,
                errorMessage = null,
                isReady = false,
                loopStartMs = null,
                loopEndMs = null
            )
        }

        val mediaItem = MediaItem.fromUri(Uri.parse(uriString))
        exo.setMediaItem(mediaItem)
        exo.prepare()
        if (startPositionMs > 0L) {
            exo.seekTo(startPositionMs)
        }
        exo.playWhenReady = autoPlay
    }

    fun togglePlayPause() {
        val exo = player ?: return
        if (exo.playbackState == Player.STATE_ENDED) {
            exo.seekTo(0L)
            exo.play()
        } else if (exo.isPlaying) {
            exo.pause()
        } else {
            exo.play()
        }
    }

    fun play() {
        player?.play()
    }

    fun pause() {
        player?.pause()
    }

    fun seekTo(positionMs: Long) {
        val exo = player ?: return
        val clamped = positionMs.coerceIn(0L, (_state.value.durationMs).coerceAtLeast(positionMs))
        exo.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun seekBy(deltaMs: Long) {
        val current = player?.currentPosition ?: _state.value.positionMs
        seekTo(current + deltaMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 1.5f)
        player?.playbackParameters = PlaybackParameters(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun setLoopRange(startMs: Long?, endMs: Long?) {
        if (startMs != null && endMs != null && endMs > startMs + 300L) {
            _state.update { it.copy(loopStartMs = startMs, loopEndMs = endMs) }
        } else {
            _state.update { it.copy(loopStartMs = startMs, loopEndMs = null) }
        }
    }

    fun clearLoop() {
        _state.update { it.copy(loopStartMs = null, loopEndMs = null) }
    }

    private fun startPolling() {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (isActive) {
                val exo = player
                if (exo != null) {
                    val pos = exo.currentPosition.coerceAtLeast(0L)
                    val loopStart = _state.value.loopStartMs
                    val loopEnd = _state.value.loopEndMs
                    if (loopStart != null && loopEnd != null && pos >= loopEnd) {
                        exo.seekTo(loopStart)
                        _state.update { it.copy(positionMs = loopStart) }
                    } else {
                        _state.update { it.copy(positionMs = pos) }
                    }
                }
                delay(35L)
            }
        }
    }

    private fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    fun release() {
        stopPolling()
        player?.release()
        player = null
        _state.value = PlaybackState()
    }
}
