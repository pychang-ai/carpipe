package org.schabi.newpipe.player.helper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.schabi.newpipe.player.playqueue.PlayQueueItem;

import java.util.Arrays;

/**
 * Decides when a stream that stopped by itself is loaded again, and when to give up on it, so that
 * the driver does not have to reach for the phone. Attempts are counted until the video has played
 * on for a while from where it first failed.
 */
public final class StreamRecovery {
    public enum Cause {
        /** YouTube refused to deliver, a freshly requested stream often plays on. */
        SERVER(0, 3_000, 10_000),
        /** No connection, or nothing arrives: worth trying for as long as a tunnel may take. */
        NETWORK(0, 2_000, 5_000, 10_000),
        /** The phone failed to decode or output the sound. */
        DEVICE(0);

        private final long[] delays;

        Cause(final long... delays) {
            this.delays = delays;
        }
    }

    public static final long GIVE_UP = -1;
    static final long MAX_NETWORK_MILLIS = 10 * 60_000;
    static final long MIN_PROGRESS_MILLIS = 10_000;
    static final long STUCK_MILLIS = 30_000;
    static final int MAX_SKIPS_IN_A_ROW = 3;

    @Nullable
    private PlayQueueItem failedItem;
    private long failedPosition;
    private long firstFailureMillis;
    private final int[] attempts = new int[Cause.values().length];
    private int skipsInARow;

    private boolean isWaiting;
    private long waitingSinceMillis;
    private long lastBufferedPosition;

    /**
     * @param item      the item that failed
     * @param position  where in the item it failed, in milliseconds
     * @param cause     why it failed
     * @param nowMillis the current time, from a clock that never goes back
     * @return how long to wait before loading the item again, or {@link #GIVE_UP}
     */
    public long nextDelay(@NonNull final PlayQueueItem item,
                          final long position,
                          @NonNull final Cause cause,
                          final long nowMillis) {
        if (!item.isSameItem(failedItem)
                || Math.abs(position - failedPosition) >= MIN_PROGRESS_MILLIS) {
            failedItem = item;
            failedPosition = position;
            firstFailureMillis = nowMillis;
            Arrays.fill(attempts, 0);
        }

        final int attempt = attempts[cause.ordinal()]++;
        if (cause == Cause.NETWORK) {
            return nowMillis - firstFailureMillis >= MAX_NETWORK_MILLIS ? GIVE_UP
                    : cause.delays[Math.min(attempt, cause.delays.length - 1)];
        }
        return attempt < cause.delays.length ? cause.delays[attempt] : GIVE_UP;
    }

    /** Starts counting afresh, as the user asked to play again. */
    public void reset() {
        failedItem = null;
        skipsInARow = 0;
    }

    /** To be called while sound is really playing. */
    public void onPlaying() {
        skipsInARow = 0;
    }

    /**
     * @return whether to go on with the next item. When several in a row failed the cause is not
     * the items, and going on would only run through the whole queue in silence.
     */
    public boolean shouldSkip() {
        return ++skipsInARow <= MAX_SKIPS_IN_A_ROW;
    }

    /**
     * Notices playback that neither goes on nor reports an error. To be called regularly.
     *
     * @param waiting          whether the player should be playing but is waiting for data
     * @param bufferedPosition up to where the current item has been loaded
     * @param nowMillis        the current time, from a clock that never goes back
     * @return whether nothing has arrived for too long
     */
    public boolean isStuck(final boolean waiting,
                           final long bufferedPosition,
                           final long nowMillis) {
        if (!waiting || !isWaiting || bufferedPosition != lastBufferedPosition) {
            isWaiting = waiting;
            waitingSinceMillis = nowMillis;
            lastBufferedPosition = bufferedPosition;
            return false;
        }
        if (nowMillis - waitingSinceMillis < STUCK_MILLIS) {
            return false;
        }
        isWaiting = false;
        return true;
    }
}
