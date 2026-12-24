package org.schabi.newpipe.ringtone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream

/** Only sound that can be cut without encoding it again is used, the best of it first. */
class ChooseStreamTest {
    private fun audio(
        id: String,
        format: MediaFormat = MediaFormat.M4A,
        bitrate: Int = 128,
        delivery: DeliveryMethod = DeliveryMethod.PROGRESSIVE_HTTP,
        track: AudioTrackType? = null
    ) = AudioStream.Builder().setId(id).setContent("https://example.com/$id", true)
        .setMediaFormat(format).setAverageBitrate(bitrate).setDeliveryMethod(delivery)
        .setAudioTrackType(track).build()

    private fun chosen(vararg audio: AudioStream, video: List<VideoStream> = emptyList()): String? {
        val info = StreamInfo(0, "url", "url", StreamType.VIDEO_STREAM, "id", "name", 0)
        info.audioStreams = audio.toList()
        info.videoStreams = video
        return RingtoneAudio.chooseStream(info)?.id
    }

    @Test fun `the best AAC sound is taken, not the better sounding Opus`() {
        assertEquals(
            "good",
            chosen(audio("low", bitrate = 48), audio("good"), audio("opus", MediaFormat.WEBMA_OPUS, 160))
        )
    }

    @Test fun `the original voice goes before a better dubbed one`() {
        assertEquals(
            "original",
            chosen(
                audio("dubbed", bitrate = 192, track = AudioTrackType.DUBBED),
                audio("original", track = AudioTrackType.ORIGINAL)
            )
        )
    }

    @Test fun `a video with sound helps out when there is no plain sound file`() {
        val video = VideoStream.Builder().setId("video").setContent("https://example.com/v", true)
            .setMediaFormat(MediaFormat.MPEG_4).setResolution("360p").setIsVideoOnly(false).build()
        assertEquals(
            "video",
            chosen(audio("dash", delivery = DeliveryMethod.DASH), video = listOf(video))
        )
    }

    @Test fun `nothing usable is reported as such`() {
        assertNull(chosen(audio("opus", MediaFormat.WEBMA_OPUS)))
    }
}
