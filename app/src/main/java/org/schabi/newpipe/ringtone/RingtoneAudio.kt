package org.schabi.newpipe.ringtone

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat as TrackFormat
import android.media.MediaMuxer
import android.net.Uri
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.upstream.DataSpec
import com.google.android.exoplayer2.upstream.DefaultHttpDataSource
import com.google.android.exoplayer2.upstream.HttpDataSource
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.schabi.newpipe.DownloaderImpl
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.player.datasource.YoutubeHttpDataSource
import org.schabi.newpipe.util.ExtractorHelper

/** Fetches the sound of a video and cuts parts out of it, without encoding it again. */
object RingtoneAudio {
    private const val MAX_FAILURES = 3
    private const val CODEC_TIMEOUT_MICROS = 10_000L

    /** YouTube slows a download down to playing speed unless it is asked for in pieces. */
    private const val PIECE_BYTES = 1024 * 1024L

    /** Only AAC can be cut and stored without encoding it again, which rules other formats out. */
    fun chooseStream(info: StreamInfo): Stream? {
        val audio = info.audioStreams
            .filter { it.format == MediaFormat.M4A && isPlainFile(it) }
            .sortedByDescending { it.averageBitrate }
        return audio.firstOrNull {
            it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL
        } ?: audio.firstOrNull()
            ?: info.videoStreams.firstOrNull { it.format == MediaFormat.MPEG_4 && isPlainFile(it) }
    }

    private fun isPlainFile(stream: Stream) = stream.isUrl && stream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP

    /**
     * Downloads the sound of a video. When the server stops halfway, a new address is requested and
     * the download goes on from where it was.
     *
     * @param onProgress gets the share that is done, from 0 to 1; may throw to stop the download
     */
    fun download(serviceId: Int, url: String, target: File, onProgress: (Float) -> Unit) {
        var stream = findStream(serviceId, url, false)
        var failures = 0
        RandomAccessFile(target, "rw").use { output ->
            output.setLength(0)
            while (true) {
                try {
                    downloadRest(serviceId, stream, output, onProgress)
                    return
                } catch (e: IOException) {
                    failures++
                    if (failures >= MAX_FAILURES) {
                        throw e
                    }
                    val fresh = findStream(serviceId, url, true)
                    if (fresh.id != stream.id) {
                        output.setLength(0)
                    }
                    stream = fresh
                }
            }
        }
    }

    private fun findStream(serviceId: Int, url: String, forceLoad: Boolean): Stream {
        val info = ExtractorHelper.getStreamInfo(serviceId, url, forceLoad).blockingGet()
        return chooseStream(info) ?: throw UnsupportedAudioException()
    }

    private fun downloadRest(
        serviceId: Int,
        stream: Stream,
        output: RandomAccessFile,
        onProgress: (Float) -> Unit
    ) {
        val fromYouTube = serviceId == ServiceList.YouTube.serviceId
        val factory: HttpDataSource.Factory = if (fromYouTube) {
            YoutubeHttpDataSource.Factory().setRangeParameterEnabled(true)
                .setRnParameterEnabled(true)
        } else {
            DefaultHttpDataSource.Factory().setUserAgent(DownloaderImpl.USER_AGENT)
        }
        val source = factory.createDataSource()
        val size = if (fromYouTube) stream.itagItem?.contentLength ?: 0 else 0
        output.seek(output.length())
        if (size <= 0) {
            readPiece(source, stream, output, C.LENGTH_UNSET.toLong(), 0, onProgress)
            return
        }
        while (output.length() < size) {
            val piece = minOf(PIECE_BYTES, size - output.length())
            readPiece(source, stream, output, piece, size, onProgress)
        }
    }

    /** Adds the next [length] bytes of a stream to a file, or all the rest if that is unset. */
    private fun readPiece(
        source: HttpDataSource,
        stream: Stream,
        output: RandomAccessFile,
        length: Long,
        size: Long,
        onProgress: (Float) -> Unit
    ) {
        val start = output.length()
        try {
            val expected = source.open(DataSpec(Uri.parse(stream.content), start, length))
            val total = if (size > 0) size else start + expected
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = source.read(buffer, 0, buffer.size)
                if (count == C.RESULT_END_OF_INPUT) {
                    break
                }
                output.write(buffer, 0, count)
                onProgress((output.length().toFloat() / total).coerceIn(0f, 1f))
            }
            if (output.length() < start + expected) {
                throw IOException("Only got ${output.length()} of ${start + expected} bytes")
            }
        } finally {
            source.close()
        }
    }

    /** Opens the sound track of a file and hands it to [use] together with its format. */
    private fun <T> withAudioTrack(file: File, use: (MediaExtractor, TrackFormat) -> T): T {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            for (track in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(track)
                if (format.getString(TrackFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    extractor.selectTrack(track)
                    return use(extractor, format)
                }
            }
            throw IOException("No sound in $file")
        } finally {
            extractor.release()
        }
    }

    /** @return the length of the sound, or 0 when the file does not tell */
    fun durationMillis(file: File): Long = withAudioTrack(file) { _, format ->
        if (format.containsKey(TrackFormat.KEY_DURATION)) {
            format.getLong(TrackFormat.KEY_DURATION) / 1000
        } else {
            0
        }
    }

    /** Copies the sound between two times into a new file, exact to about a fortieth second. */
    fun cut(source: File, target: File, startMillis: Long, endMillis: Long) {
        withAudioTrack(source) { extractor, format ->
            val muxer = MediaMuxer(target.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                val track = muxer.addTrack(format)
                muxer.start()
                // jumping there does not work for files made of fragments, so walk there instead
                while (extractor.sampleTime in 0 until startMillis * 1000) {
                    extractor.advance()
                }
                val firstTime = extractor.sampleTime
                if (firstTime !in 0 until endMillis * 1000) {
                    throw IOException("No sound between $startMillis and $endMillis ms")
                }
                val buffer = ByteBuffer.allocate(256 * 1024)
                val sample = MediaCodec.BufferInfo()
                while (extractor.sampleTime in 0 until endMillis * 1000) {
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) {
                        break
                    }
                    val time = extractor.sampleTime - firstTime
                    sample.set(0, size, time, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                    muxer.writeSampleData(track, buffer, sample)
                    extractor.advance()
                }
                muxer.stop()
            } finally {
                muxer.release()
            }
        }
    }

    /**
     * Measures how loud the sound is over time, to draw it. Averages are used because the highest
     * values of most songs are the same all the way through.
     *
     * @param loudness gets the average power of each equally long stretch
     * @param onProgress called now and then while filling in; may throw to stop
     */
    fun readLoudness(file: File, durationMillis: Long, loudness: FloatArray, onProgress: () -> Unit) {
        withAudioTrack(file) { extractor, format ->
            val mimeType = format.getString(TrackFormat.KEY_MIME)!!
            val codec = MediaCodec.createDecoderByType(mimeType)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                val info = MediaCodec.BufferInfo()
                val chunksIn = IntArray(loudness.size)
                var inputDone = false
                var chunks = 0
                while (true) {
                    if (!inputDone) {
                        inputDone = feed(extractor, codec)
                    }
                    if (++chunks % 200 == 0) {
                        onProgress()
                    }
                    val index = codec.dequeueOutputBuffer(info, CODEC_TIMEOUT_MICROS)
                    if (index < 0) {
                        continue
                    }
                    val bucket = (info.presentationTimeUs * loudness.size / (durationMillis * 1000))
                        .toInt().coerceIn(loudness.indices)
                    val chunk = codec.getOutputBuffer(index)!!
                    if (info.size > 0) {
                        val count = ++chunksIn[bucket]
                        loudness[bucket] += (averagePower(chunk) - loudness[bucket]) / count
                    }
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        break
                    }
                }
            } finally {
                codec.release()
            }
        }
        onProgress()
    }

    /** @return whether everything has been handed to the decoder */
    private fun feed(extractor: MediaExtractor, codec: MediaCodec): Boolean {
        val index = codec.dequeueInputBuffer(CODEC_TIMEOUT_MICROS)
        if (index < 0) {
            return false
        }
        val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
        if (size < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            return true
        }
        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
        extractor.advance()
        return false
    }

    private fun averagePower(pcm: ByteBuffer): Float {
        val buffer = pcm.order(ByteOrder.nativeOrder()).asShortBuffer()
        val samples = ShortArray(buffer.remaining())
        buffer.get(samples)
        var sum = 0.0
        for (sample in samples) {
            sum += sample.toDouble() * sample
        }
        return (sum / samples.size).toFloat()
    }
}

/** The video offers no sound in a format that can be cut. */
class UnsupportedAudioException : Exception("No AAC audio offered")
