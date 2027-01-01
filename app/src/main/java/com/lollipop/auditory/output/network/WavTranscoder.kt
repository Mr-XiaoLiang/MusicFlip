package com.lollipop.auditory.output.network

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.lollipop.auditory.library.PlaybackDescriptor
import com.lollipop.auditory.library.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile

/** WAV 转码器：将本地音频解码为 PCM 16-bit 立体声 WAV，用于不支持源格式的 DLNA 渲染器。 */
object WavTranscoder {

    suspend fun transcode(context: Context, track: Track, output: File): Int = withContext(Dispatchers.IO) {
        val playback = track.playback as? PlaybackDescriptor.Local
            ?: throw IllegalStateException("Only local tracks can be transcoded")
        val extractor = android.media.MediaExtractor()
        extractor.setDataSource(context, playback.uri, null)
        var trackIndex = -1
        var inputFormat: android.media.MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                trackIndex = i
                inputFormat = format
                break
            }
        }
        if (trackIndex < 0 || inputFormat == null) {
            extractor.release()
            throw IllegalStateException("No audio track found")
        }
        extractor.selectTrack(trackIndex)
        val sourceRate = inputFormat.getInteger(android.media.MediaFormat.KEY_SAMPLE_RATE).takeIf { it > 0 } ?: 44100
        val targetRate = if (sourceRate == 48000) 48000 else 44100
        val mime = inputFormat.getString(android.media.MediaFormat.KEY_MIME)!!
        val codec = android.media.MediaCodec.createDecoderByType(mime)
        codec.configure(inputFormat, null, null, 0)
        codec.start()
        output.parentFile?.mkdirs()
        val raf = RandomAccessFile(output, "rw")
        raf.setLength(0)
        raf.write(ByteArray(44))
        var dataSize = 0L
        try {
            var inputDone = false
            var outputDone = false
            val info = android.media.MediaCodec.BufferInfo()
            var inputRate = sourceRate
            var resampler = RateConverter(inputRate, targetRate)
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buffer = codec.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                if (outIdx == android.media.MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val format = codec.outputFormat
                    val rate = format.getInteger(android.media.MediaFormat.KEY_SAMPLE_RATE)
                    if (rate > 0) {
                        inputRate = rate
                        resampler = RateConverter(inputRate, targetRate)
                    }
                } else if (outIdx >= 0) {
                    if (info.size > 0) {
                        val buffer = codec.getOutputBuffer(outIdx)!!
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val bytes = ByteArray(info.size)
                        buffer.get(bytes)
                        val pcmEncoding = if (codec.outputFormat.containsKey(android.media.MediaFormat.KEY_PCM_ENCODING)) {
                            codec.outputFormat.getInteger(android.media.MediaFormat.KEY_PCM_ENCODING)
                        } else {
                            android.media.AudioFormat.ENCODING_PCM_16BIT
                        }
                        val stereo = toStereoFloats(bytes, pcmEncoding)
                        val out = resampler.convert(stereo)
                        dataSize += writePcm16(raf, out)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if (info.flags and android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                    }
                }
            }
            writeWavHeader(raf, dataSize, targetRate)
        } finally {
            raf.close()
            codec.stop()
            codec.release()
            extractor.release()
        }
        targetRate
    }

    private fun toStereoFloats(bytes: ByteArray, encoding: Int): FloatArray {
        val frameBytes = when (encoding) {
            android.media.AudioFormat.ENCODING_PCM_FLOAT -> 4
            else -> 2
        }
        if (bytes.isEmpty() || bytes.size < frameBytes) return FloatArray(0)
        return when (encoding) {
            android.media.AudioFormat.ENCODING_PCM_FLOAT -> {
                val frames = bytes.size / 4
                FloatArray(frames) { i ->
                    val v = java.nio.ByteBuffer.wrap(bytes, i * 4, 4)
                        .order(java.nio.ByteOrder.LITTLE_ENDIAN).float
                    v.coerceIn(-1f, 1f)
                }
            }
            else -> {
                val frames = bytes.size / 2
                FloatArray(frames) { i ->
                    val lo = bytes[i * 2].toInt() and 0xFF
                    val hi = bytes[i * 2 + 1].toInt()
                    val s = ((hi shl 8) or lo).toShort().toInt()
                    (s / 32768f).coerceIn(-1f, 1f)
                }
            }
        }
    }

    private class RateConverter(
        private val inputRate: Int,
        private val targetRate: Int,
    ) {
        private var accumulator = 0L
        private var hasLast = false
        private var lastL = 0f
        private var lastR = 0f

        fun convert(interleaved: FloatArray): FloatArray {
            if (interleaved.isEmpty()) return interleaved
            val channels = 2
            val frames = interleaved.size / channels
            if (inputRate == targetRate) return interleaved
            val output = ArrayList<Float>(frames + 16)
            for (i in 0 until frames) {
                val l = interleaved[i * channels]
                val r = interleaved[i * channels + 1]
                lastL = l
                lastR = r
                hasLast = true
                accumulator += targetRate.toLong()
                while (accumulator >= inputRate) {
                    output.add(lastL)
                    output.add(lastR)
                    accumulator -= inputRate
                }
            }
            return output.toFloatArray()
        }
    }

    private fun writePcm16(raf: RandomAccessFile, floats: FloatArray): Long {
        val byteCount = (floats.size / 2) * 4
        val bytes = ByteArray(byteCount)
        var b = 0
        for (i in 0 until floats.size / 2) {
            val l = (floats[i * 2].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            val r = (floats[i * 2 + 1].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            bytes[b++] = (l.toInt() and 0xFF).toByte()
            bytes[b++] = ((l.toInt() shr 8) and 0xFF).toByte()
            bytes[b++] = (r.toInt() and 0xFF).toByte()
            bytes[b++] = ((r.toInt() shr 8) and 0xFF).toByte()
        }
        raf.write(bytes)
        return byteCount.toLong()
    }

    private fun writeWavHeader(raf: RandomAccessFile, dataSize: Long, sampleRate: Int) {
        raf.seek(0)
        val out = java.io.ByteArrayOutputStream()
        fun str(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun int(v: Int) = out.write(byteArrayOf(
            (v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte(),
            ((v shr 16) and 0xFF).toByte(), ((v shr 24) and 0xFF).toByte(),
        ))
        str("RIFF")
        int((36 + dataSize).toInt())
        str("WAVE")
        str("fmt ")
        int(16)
        int(1)
        int(2)
        int(sampleRate)
        int(sampleRate * 4)
        int(4)
        int(16)
        str("data")
        int(dataSize.toInt())
        raf.write(out.toByteArray())
    }

}
