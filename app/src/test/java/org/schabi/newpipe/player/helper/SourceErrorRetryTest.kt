package org.schabi.newpipe.player.helper

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.player.playqueue.PlayQueueItem
import org.schabi.newpipe.player.playqueue.SinglePlayQueue

/** An interrupted video is loaded again once, but a dead one does not keep the player busy. */
class SourceErrorRetryTest {
    private val retry = SourceErrorRetry()
    private val wait = SourceErrorRetry.MIN_MILLIS_BETWEEN_RETRIES

    private fun item(name: String): PlayQueueItem = SinglePlayQueue(
        StreamInfoItem(0, "https://example.com/$name", name, StreamType.VIDEO_STREAM)
    ).item!!

    @Test fun `the first interruption is retried, even right after the phone started`() {
        assertTrue(retry.shouldRetry(item("a"), 0))
    }

    @Test fun `failing again straight away gives up`() {
        retry.shouldRetry(item("a"), 1000)
        assertFalse(retry.shouldRetry(item("a"), 1000 + wait - 1))
    }

    @Test fun `a later interruption of the same video is retried again`() {
        retry.shouldRetry(item("a"), 1000)
        assertTrue(retry.shouldRetry(item("a"), 1000 + wait))
    }

    @Test fun `giving up does not push the next retry further away`() {
        retry.shouldRetry(item("a"), 0)
        retry.shouldRetry(item("a"), wait - 1)
        assertTrue(retry.shouldRetry(item("a"), wait))
    }

    @Test fun `another video gets its own retry`() {
        retry.shouldRetry(item("a"), 1000)
        assertTrue(retry.shouldRetry(item("b"), 1001))
    }
}
