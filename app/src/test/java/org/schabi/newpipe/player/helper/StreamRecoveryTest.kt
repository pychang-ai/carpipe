package org.schabi.newpipe.player.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.player.helper.StreamRecovery.Cause
import org.schabi.newpipe.player.helper.StreamRecovery.GIVE_UP
import org.schabi.newpipe.player.playqueue.PlayQueueItem
import org.schabi.newpipe.player.playqueue.SinglePlayQueue

/** An interrupted video is loaded again, but a dead one does not keep the player busy. */
class StreamRecoveryTest {
    private val recovery = StreamRecovery()

    private fun item(name: String): PlayQueueItem = SinglePlayQueue(
        StreamInfoItem(0, "https://example.com/$name", name, StreamType.VIDEO_STREAM)
    ).item!!

    private fun fail(
        cause: Cause,
        position: Long = 60_000,
        now: Long = 0,
        name: String = "a"
    ) = recovery.nextDelay(item(name), position, cause, now)

    @Test fun `a refused stream is retried at once, then later, then given up`() {
        assertEquals(listOf(0L, 3_000L, 10_000L, GIVE_UP), List(4) { fail(Cause.SERVER) })
    }

    @Test fun `playing on for a while earns new attempts`() {
        repeat(3) { fail(Cause.SERVER) }
        assertEquals(GIVE_UP, fail(Cause.SERVER, 60_000 + StreamRecovery.MIN_PROGRESS_MILLIS - 1))
        assertEquals(0, fail(Cause.SERVER, 60_000 + StreamRecovery.MIN_PROGRESS_MILLIS))
    }

    @Test fun `another video gets its own attempts`() {
        repeat(4) { fail(Cause.SERVER) }
        assertEquals(0, fail(Cause.SERVER, name = "b"))
    }

    @Test fun `a lost connection is retried for minutes, but not for ever`() {
        assertEquals(
            listOf(0L, 2_000L, 5_000L, 10_000L, 10_000L),
            List(5) { fail(Cause.NETWORK) }
        )
        assertEquals(10_000, fail(Cause.NETWORK, now = StreamRecovery.MAX_NETWORK_MILLIS - 1))
        assertEquals(GIVE_UP, fail(Cause.NETWORK, now = StreamRecovery.MAX_NETWORK_MILLIS))
    }

    @Test fun `a refusal after a long time offline still gets its own attempts`() {
        repeat(20) { fail(Cause.NETWORK) }
        assertEquals(0, fail(Cause.SERVER))
    }

    @Test fun `a phone that cannot play a video is given one more chance`() {
        assertEquals(listOf(0L, GIVE_UP), List(2) { fail(Cause.DEVICE) })
    }

    @Test fun `asking to play again starts afresh`() {
        repeat(4) { fail(Cause.SERVER) }
        recovery.reset()
        assertEquals(0, fail(Cause.SERVER))
    }

    @Test fun `only a few videos in a row are skipped, until one plays`() {
        assertEquals(listOf(true, true, true, false), List(4) { recovery.shouldSkip() })
        recovery.onPlaying()
        assertTrue(recovery.shouldSkip())
    }

    @Test fun `waiting without receiving anything is noticed once per period`() {
        val wait = StreamRecovery.STUCK_MILLIS
        assertFalse(recovery.isStuck(true, 5, 0))
        assertFalse(recovery.isStuck(true, 5, wait - 1))
        assertTrue(recovery.isStuck(true, 5, wait))
        assertFalse(recovery.isStuck(true, 5, wait + 1))
    }

    @Test fun `a slow connection is not stuck as long as something arrives`() {
        val wait = StreamRecovery.STUCK_MILLIS
        recovery.isStuck(true, 5, 0)
        assertFalse(recovery.isStuck(true, 6, wait))
        assertFalse(recovery.isStuck(true, 6, wait + 1000))
    }

    @Test fun `playing or pausing is not waiting`() {
        val wait = StreamRecovery.STUCK_MILLIS
        recovery.isStuck(true, 5, 0)
        assertFalse(recovery.isStuck(false, 5, wait))
        assertFalse(recovery.isStuck(true, 5, wait + 1))
    }
}
