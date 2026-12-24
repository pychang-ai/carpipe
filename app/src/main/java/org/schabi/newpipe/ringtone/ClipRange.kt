package org.schabi.newpipe.ringtone

/**
 * The part of a song that becomes the ringtone. Moving one end past the other pushes the other one
 * along, so the start can be put anywhere without having to move the end out of the way first.
 *
 * @param durationMillis the length of the song
 * @param wantedStart where the part begins at first
 */
class ClipRange(val durationMillis: Long, wantedStart: Long = 0) {
    var start = 0L
        private set
    var end = minOf(DEFAULT_LENGTH, durationMillis)
        private set

    private val shortest = minOf(SHORTEST_LENGTH, durationMillis)

    init {
        // close to the end of the song, step back so that a full length part still fits
        val length = end
        start = wantedStart.coerceIn(0, durationMillis - length)
        end = start + length
    }

    val length get() = end - start

    fun moveStart(millis: Long) {
        val oldLength = length
        start = millis.coerceIn(0, durationMillis - shortest)
        if (length < shortest) {
            end = minOf(start + oldLength, durationMillis)
        }
    }

    fun moveEnd(millis: Long) {
        val oldLength = length
        end = millis.coerceIn(shortest, durationMillis)
        if (length < shortest) {
            start = maxOf(end - oldLength, 0)
        }
    }

    companion object {
        const val DEFAULT_LENGTH = 30_000L
        const val SHORTEST_LENGTH = 1_000L

        /** Writes a time as minutes, seconds and tenths, such as 1:05.3. */
        fun format(millis: Long): String {
            val tenths = millis / 100
            return "${tenths / 600}:${(tenths / 10 % 60).toString().padStart(2, '0')}.${tenths % 10}"
        }
    }
}
