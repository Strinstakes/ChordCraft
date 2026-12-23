package com.chordcraft.app.core.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.min

data class DecodedAudio(
    val samples: FloatArray,
    val sampleRate: Int,
    val durationMs: Long,
    val originalSampleRate: Int
)

data class AudioFileInfo(
    val displayName: String,
    val durationMs: Long
)

@Singleton
class AudioDecoder @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val TARGET_SAMPLE_RATE = 22050
        private const val MAX_ANALYSIS_SECONDS = 720 // 12 minutes max buffer safety
        private const val CODEC_TIMEOUT_US = 10_000L

        fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
            if (srcRate == dstRate || input.isEmpty()) return input
            val ratio = srcRate.toDouble() / dstRate.toDouble()
            val outLen = ((input.size - 1) / ratio).toInt().coerceAtLeast(1)
            val output = FloatArray(outLen)
            for (i in 0 until outLen) {
                val srcPos = i * ratio
                val idx = srcPos.toInt()
                val frac = (srcPos - idx).toFloat()
                val s0 = input[idx]
                val s1 = if (idx + 1 < input.size) input[idx + 1] else s0
                output[i] = s0 + frac * (s1 - s0)
            }
            return output
        }

        fun normalizeAndRemoveDc(samples: FloatArray): FloatArray {
            if (samples.isEmpty()) return samples
            var sum = 0.0
            for (s in samples) sum += s
            val mean = (sum / samples.size).toFloat()

            var peak = 0f
            for (i in samples.indices) {
                val centered = samples[i] - mean
                samples[i] = centered
                val a = abs(centered)
                if (a > peak) peak = a
            }
            if (peak > 1e-6f) {
                val gain = 0.95f / peak
                for (i in samples.indices) {
                    samples[i] *= gain
                }
            }
            return samples
        }
    }

    fun resolveDisplayName(uri: Uri): String {
        if (uri.scheme == "file") {
            return File(uri.path ?: "Audio").nameWithoutExtension
        }
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) {
                            return name.substringBeforeLast('.')
                        }
                    }
                }
            }
        return uri.lastPathSegment?.substringBeforeLast('.') ?: "Imported Song"
    }

    suspend fun decodeToMonoFloat(
        uri: Uri,
        onProgress: (Float) -> Unit = {}
    ): DecodedAudio = withContext(Dispatchers.IO) {
        // Fast path for local WAV files
        if (uri.scheme == "file") {
            val file = File(requireNotNull(uri.path))
            if (file.extension.equals("wav", ignoreCase = true)) {
                file.inputStream().use { input ->
                    val wav = WavParser.tryParse(input)
                    if (wav != null) {
                        onProgress(0.8f)
                        val resampled = resampleLinear(wav.samples, wav.sampleRate, TARGET_SAMPLE_RATE)
                        val normalized = normalizeAndRemoveDc(resampled)
                        onProgress(1f)
                        return@withContext DecodedAudio(
                            samples = normalized,
                            sampleRate = TARGET_SAMPLE_RATE,
                            durationMs = wav.durationMs,
                            originalSampleRate = wav.sampleRate
                        )
                    }
                }
            }
        }

        val extractor = MediaExtractor()
        try {
            if (uri.scheme == "file") {
                extractor.setDataSource(requireNotNull(uri.path))
            } else {
                extractor.setDataSource(context, uri, null)
            }

            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = format
                    break
                }
            }

            val format = trackFormat ?: error("No audio track found in selected file")
            val mime = format.getString(MediaFormat.KEY_MIME) ?: error("Unknown audio MIME type")
            extractor.selectTrack(audioTrackIndex)

            val sourceSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val sourceChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }

            val maxSourceSamples = sourceSampleRate.toLong() * MAX_ANALYSIS_SECONDS
            val estimatedSamples = if (durationUs > 0) {
                ((durationUs / 1_000_000.0) * sourceSampleRate).toInt().coerceIn(1024, maxSourceSamples.toInt())
            } else {
                sourceSampleRate * 180
            }

            val monoSamples = FloatListBuffer(estimatedSamples)
            val codec = MediaCodec.createDecoderByType(mime)
            var currentSampleRate = sourceSampleRate
            var currentChannels = sourceChannels
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            try {
                codec.configure(format, null, null, 0)
                codec.start()

                val bufferInfo = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false

                while (!sawOutputEos) {
                    currentCoroutineContext().ensureActive()

                    if (!sawInputEos) {
                        val inIndex = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
                        if (inIndex >= 0) {
                            val inBuffer = codec.getInputBuffer(inIndex)!!
                            val sampleSize = extractor.readSampleData(inBuffer, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                sawInputEos = true
                            } else {
                                val pts = extractor.sampleTime
                                codec.queueInputBuffer(inIndex, 0, sampleSize, pts, 0)
                                extractor.advance()
                                if (durationUs > 0 && pts >= 0) {
                                    onProgress(((pts.toFloat() / durationUs.toFloat()) * 0.85f).coerceIn(0f, 0.85f))
                                }
                            }
                        }
                    }

                    val outIndex = codec.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
                    when {
                        outIndex >= 0 -> {
                            val outBuffer = codec.getOutputBuffer(outIndex)
                            if (outBuffer != null && bufferInfo.size > 0) {
                                outBuffer.position(bufferInfo.offset)
                                outBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                extractMonoChunk(
                                    buffer = outBuffer,
                                    channels = currentChannels,
                                    pcmEncoding = pcmEncoding,
                                    dest = monoSamples
                                )
                            }
                            codec.releaseOutputBuffer(outIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 ||
                                monoSamples.size >= maxSourceSamples
                            ) {
                                sawOutputEos = true
                            }
                        }

                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                currentSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                currentChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }
                        }
                    }
                }
            } finally {
                codec.stop()
                codec.release()
            }

            val rawArray = monoSamples.toFloatArray()
            if (rawArray.isEmpty()) error("Decoded audio contains no samples")

            val actualDurationMs = if (durationUs > 0) {
                durationUs / 1000L
            } else {
                (rawArray.size * 1000L) / currentSampleRate
            }

            val resampled = resampleLinear(rawArray, currentSampleRate, TARGET_SAMPLE_RATE)
            onProgress(0.95f)
            val normalized = normalizeAndRemoveDc(resampled)
            onProgress(1.0f)

            DecodedAudio(
                samples = normalized,
                sampleRate = TARGET_SAMPLE_RATE,
                durationMs = actualDurationMs,
                originalSampleRate = currentSampleRate
            )
        } finally {
            extractor.release()
        }
    }

    private fun extractMonoChunk(
        buffer: ByteBuffer,
        channels: Int,
        pcmEncoding: Int,
        dest: FloatListBuffer
    ) {
        val ch = channels.coerceAtLeast(1)
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val floatBuf = buffer.asFloatBuffer()
                val totalFloats = floatBuf.remaining()
                var i = 0
                while (i + ch - 1 < totalFloats) {
                    var sum = 0f
                    for (c in 0 until ch) {
                        sum += floatBuf.get(i + c)
                    }
                    dest.add(sum / ch)
                    i += ch
                }
            }

            else -> {
                val shortBuf = buffer.asShortBuffer()
                val totalShorts = shortBuf.remaining()
                var i = 0
                while (i + ch - 1 < totalShorts) {
                    var sum = 0f
                    for (c in 0 until ch) {
                        sum += shortBuf.get(i + c) / 32768f
                    }
                    dest.add(sum / ch)
                    i += ch
                }
            }
        }
    }
}

internal class FloatListBuffer(initialCapacity: Int = 8192) {
    private var data = FloatArray(initialCapacity.coerceAtLeast(1024))
    var size: Int = 0
        private set

    fun add(value: Float) {
        if (size == data.size) {
            data = data.copyOf((data.size * 1.5).toInt().coerceAtLeast(size + 1024))
        }
        data[size++] = value
    }

    fun toFloatArray(): FloatArray = data.copyOf(size)
}

object WavParser {
    data class WavData(
        val samples: FloatArray,
        val sampleRate: Int,
        val durationMs: Long
    )

    fun tryParse(input: InputStream): WavData? {
        val bytes = input.readBytes()
        if (bytes.size < 44) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (String(bytes, 0, 4) != "RIFF" || String(bytes, 8, 4) != "WAVE") return null

        var pos = 12
        var channels = 1
        var sampleRate = 22050
        var bitsPerSample = 16
        var audioFormat = 1
        var dataOffset = -1
        var dataSize = 0

        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4)
            val chunkSize = buf.getInt(pos + 4)
            val contentStart = pos + 8
            if (chunkId == "fmt " && chunkSize >= 16 && contentStart + 16 <= bytes.size) {
                audioFormat = buf.getShort(contentStart).toInt() and 0xFFFF
                channels = buf.getShort(contentStart + 2).toInt() and 0xFFFF
                sampleRate = buf.getInt(contentStart + 4)
                bitsPerSample = buf.getShort(contentStart + 14).toInt() and 0xFFFF
            } else if (chunkId == "data") {
                dataOffset = contentStart
                dataSize = min(chunkSize, bytes.size - contentStart)
                break
            }
            pos = contentStart + chunkSize + (chunkSize and 1)
        }

        if (dataOffset < 0 || dataSize <= 0 || channels <= 0) return null
        if (audioFormat != 1 && audioFormat != 3) return null

        val bytesPerSample = bitsPerSample / 8
        if (bytesPerSample <= 0) return null
        val totalFrames = dataSize / (bytesPerSample * channels)
        val mono = FloatArray(totalFrames)

        var offset = dataOffset
        for (f in 0 until totalFrames) {
            var sum = 0f
            for (c in 0 until channels) {
                val sample = when {
                    audioFormat == 1 && bitsPerSample == 16 ->
                        buf.getShort(offset).toFloat() / 32768f
                    audioFormat == 3 && bitsPerSample == 32 ->
                        buf.getFloat(offset)
                    audioFormat == 1 && bitsPerSample == 8 ->
                        ((bytes[offset].toInt() and 0xFF) - 128) / 128f
                    else -> return null
                }
                sum += sample
                offset += bytesPerSample
            }
            mono[f] = sum / channels
        }

        val durationMs = (totalFrames * 1000L) / sampleRate.coerceAtLeast(1)
        return WavData(mono, sampleRate, durationMs)
    }
}
