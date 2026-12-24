package org.schabi.newpipe.ringtone

import org.junit.Assert.assertEquals
import org.junit.Test

/** The chosen part always stays inside the song and never becomes empty. */
class ClipRangeTest {
    private fun assertRange(start: Long, end: Long, range: ClipRange) = assertEquals(start to end, range.start to range.end)

    @Test fun `half a minute is chosen at first`() {
        assertRange(0, 30_000, ClipRange(196_000))
        assertRange(60_000, 90_000, ClipRange(196_000, 60_000))
    }

    @Test fun `a start near the end of the song still leaves half a minute`() {
        assertRange(166_000, 196_000, ClipRange(196_000, 190_000))
    }

    @Test fun `a song shorter than half a minute is chosen whole`() {
        assertRange(0, 12_000, ClipRange(12_000, 5_000))
        assertRange(0, 400, ClipRange(400))
    }

    @Test fun `each end moves on its own`() {
        val range = ClipRange(196_000)
        range.moveStart(10_000)
        range.moveEnd(25_500)
        assertRange(10_000, 25_500, range)
    }

    @Test fun `moving the start past the end takes the end along`() {
        val range = ClipRange(196_000)
        range.moveStart(100_000)
        assertRange(100_000, 130_000, range)
    }

    @Test fun `moving the end before the start takes the start along`() {
        val range = ClipRange(196_000, 100_000)
        range.moveEnd(50_000)
        assertRange(20_000, 50_000, range)
    }

    @Test fun `neither end leaves the song`() {
        val range = ClipRange(196_000)
        range.moveStart(-1)
        range.moveEnd(500_000)
        assertRange(0, 196_000, range)
        range.moveStart(500_000)
        assertRange(195_000, 196_000, range)
        range.moveEnd(-5)
        assertRange(0, 1_000, range)
    }

    @Test fun `times are written with tenths`() {
        assertEquals("0:00.0", ClipRange.format(0))
        assertEquals("1:05.3", ClipRange.format(65_399))
        assertEquals("61:00.0", ClipRange.format(3_660_000))
    }
}
