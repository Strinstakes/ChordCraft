package com.chordcraft.app.domain.model

data class SourceValidation(
    val url: String,
    val supported: Boolean,
    val canPlay: Boolean,
    val canAnalyze: Boolean,
    val canCacheTemporarily: Boolean,
    val providerName: String,
    val mimeType: String? = null,
    val contentLengthBytes: Long? = null,
    val reason: String
)

data class PublicSongItem(
    val id: String,
    val title: String,
    val artist: String,
    val description: String,
    val license: String,
    val durationLabel: String?,
    val streamUrl: String?,
    val provider: String = "Internet Archive"
)

sealed interface AnalysisStage {
    data object Idle : AnalysisStage
    data class Running(
        val stepLabel: String,
        val progress: Float // 0f..1f
    ) : AnalysisStage
    data class Completed(val songId: String) : AnalysisStage
    data class Failed(val message: String) : AnalysisStage
}
