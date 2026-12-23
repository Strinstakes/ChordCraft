package com.chordcraft.app.core.network

import android.content.Context
import com.chordcraft.app.domain.model.PublicSongItem
import com.chordcraft.app.domain.model.SourceValidation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OnlineAudioRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val archiveApi: InternetArchiveApi
) {
    companion object {
        private const val MAX_DOWNLOAD_BYTES = 60L * 1024L * 1024L // 60 MB guard
        private val RESTRICTED_HOSTS = setOf(
            "youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be",
            "music.youtube.com", "open.spotify.com", "spotify.com",
            "music.apple.com", "soundcloud.com", "tidal.com"
        )
        private val AUDIO_EXTENSIONS = setOf("mp3", "wav", "ogg", "m4a", "aac", "flac", "opus")
    }

    suspend fun searchPublicSongs(query: String): Result<List<PublicSongItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim().ifBlank { "acoustic guitar" }
            val luceneQuery = "($clean) AND mediatype:(audio) AND (collection:(opensource_audio) OR collection:(netlabels) OR collection:(audio_music) OR licenseurl:*creativecommons* OR licenseurl:*publicdomain*)"
            val resp = archiveApi.searchAudio(query = luceneQuery, rows = 20)
            val docs = resp.response?.docs.orEmpty()
            docs.map { doc ->
                val creatorStr = when (val c = doc.creator) {
                    is JsonPrimitive -> c.content
                    is JsonArray -> c.firstOrNull()?.let { (it as? JsonPrimitive)?.content }.orEmpty()
                    else -> "Internet Archive Creator"
                }.ifBlank { "Internet Archive Creator" }

                val descStr = when (val d = doc.description) {
                    is JsonPrimitive -> d.content
                    is JsonArray -> d.firstOrNull()?.let { (it as? JsonPrimitive)?.content }.orEmpty()
                    else -> ""
                }.replace(Regex("<[^>]*>"), "").take(140)

                val licenseLabel = when {
                    doc.licenseUrl?.contains("publicdomain", true) == true ||
                        doc.licenseUrl?.contains("zero", true) == true -> "Public Domain"
                    doc.licenseUrl?.contains("creativecommons", true) == true -> "Creative Commons"
                    else -> "Open Archive Audio"
                }

                PublicSongItem(
                    id = doc.identifier,
                    title = doc.title?.trim().takeIf { !it.isNullOrBlank() } ?: doc.identifier,
                    artist = creatorStr,
                    description = descStr,
                    license = licenseLabel,
                    durationLabel = null,
                    streamUrl = null,
                    provider = "Internet Archive"
                )
            }
        }
    }

    suspend fun resolveArchiveAudioTracks(identifier: String): Result<List<Pair<String, String>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val meta = archiveApi.getItemMetadata(identifier)
                val audioFiles = meta.files.filter { entry ->
                    val ext = entry.name.substringAfterLast('.', "").lowercase()
                    ext in AUDIO_EXTENSIONS && !entry.name.endsWith("_64kb.mp3", true)
                }.ifEmpty {
                    meta.files.filter { entry ->
                        entry.name.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS
                    }
                }
                audioFiles.take(15).map { entry ->
                    val encodedName = entry.name.split("/").joinToString("/") { part ->
                        java.net.URLEncoder.encode(part, "UTF-8").replace("+", "%20")
                    }
                    val url = "https://archive.org/download/$identifier/$encodedName"
                    val label = entry.name.substringAfterLast('/')
                    label to url
                }
            }
        }

    suspend fun validateAudioUrl(rawUrl: String): SourceValidation = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        val parsed = runCatching { URI(trimmed) }.getOrNull()
        if (parsed == null || parsed.scheme !in setOf("https", "http") || parsed.host.isNullOrBlank()) {
            return@withContext SourceValidation(
                url = trimmed,
                supported = false,
                canPlay = false,
                canAnalyze = false,
                canCacheTemporarily = false,
                providerName = "Invalid URL",
                reason = "Enter a valid HTTPS URL to a direct MP3, WAV, OGG, FLAC, or M4A file."
            )
        }

        val host = parsed.host.lowercase()
        if (RESTRICTED_HOSTS.any { host == it || host.endsWith(".$it") }) {
            return@withContext SourceValidation(
                url = trimmed,
                supported = false,
                canPlay = false,
                canAnalyze = false,
                canCacheTemporarily = false,
                providerName = host,
                reason = "Streaming platforms ($host) do not permit automated audio extraction. Use the built-in Public Song Search (Internet Archive), a direct public audio file URL, or import an audio file from your device."
            )
        }

        return@withContext try {
            val headReq = Request.Builder()
                .url(trimmed)
                .head()
                .build()
            okHttpClient.newCall(headReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext SourceValidation(
                        url = trimmed,
                        supported = false,
                        canPlay = false,
                        canAnalyze = false,
                        canCacheTemporarily = false,
                        providerName = host,
                        reason = "Server returned HTTP ${resp.code}. Verify the URL is publicly accessible."
                    )
                }
                val contentType = resp.header("Content-Type")?.lowercase()
                val contentLen = resp.header("Content-Length")?.toLongOrNull()
                val pathExt = parsed.path.substringAfterLast('.', "").lowercase()
                val isAudioMime = contentType?.startsWith("audio/") == true ||
                    contentType == "application/ogg" ||
                    (contentType == "application/octet-stream" && pathExt in AUDIO_EXTENSIONS) ||
                    pathExt in AUDIO_EXTENSIONS

                if (!isAudioMime) {
                    return@withContext SourceValidation(
                        url = trimmed,
                        supported = false,
                        canPlay = false,
                        canAnalyze = false,
                        canCacheTemporarily = false,
                        providerName = host,
                        mimeType = contentType,
                        reason = "URL points to '${contentType ?: "webpage"}' rather than a direct audio stream."
                    )
                }

                if (contentLen != null && contentLen > MAX_DOWNLOAD_BYTES) {
                    return@withContext SourceValidation(
                        url = trimmed,
                        supported = false,
                        canPlay = true,
                        canAnalyze = false,
                        canCacheTemporarily = false,
                        providerName = host,
                        mimeType = contentType,
                        contentLengthBytes = contentLen,
                        reason = "File exceeds the 60 MB on-device cache limit."
                    )
                }

                SourceValidation(
                    url = trimmed,
                    supported = true,
                    canPlay = true,
                    canAnalyze = true,
                    canCacheTemporarily = true,
                    providerName = if (host.contains("archive.org")) "Internet Archive" else "Direct Public Audio",
                    mimeType = contentType,
                    contentLengthBytes = contentLen,
                    reason = "Permitted direct audio source verified and ready for on-device analysis."
                )
            }
        } catch (e: Exception) {
            SourceValidation(
                url = trimmed,
                supported = false,
                canPlay = false,
                canAnalyze = false,
                canCacheTemporarily = false,
                providerName = host,
                reason = "Network check failed: ${e.localizedMessage ?: "Connection error"}"
            )
        }
    }

    suspend fun downloadToCache(
        url: String,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        val cacheDir = File(context.cacheDir, "online_audio").apply { mkdirs() }
        val ext = URI(url).path.substringAfterLast('.', "mp3").lowercase()
            .takeIf { it in AUDIO_EXTENSIONS } ?: "mp3"
        val fileName = "${sha256Short(url)}.$ext"
        val outFile = File(cacheDir, fileName)
        if (outFile.exists() && outFile.length() > 4096L) {
            onProgress(1f)
            return@withContext outFile
        }

        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Failed to download audio: HTTP ${resp.code}")
            val body = resp.body ?: error("Empty response body")
            val totalBytes = body.contentLength()
            if (totalBytes > MAX_DOWNLOAD_BYTES) error("Audio file exceeds 60 MB limit")

            val tmpFile = File(cacheDir, "$fileName.tmp")
            body.byteStream().use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        copied += read
                        if (copied > MAX_DOWNLOAD_BYTES) {
                            tmpFile.delete()
                            error("Audio download exceeded 60 MB limit")
                        }
                        output.write(buf, 0, read)
                        if (totalBytes > 0) {
                            onProgress((copied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            onProgress(1f)
            outFile
        }
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }
}
