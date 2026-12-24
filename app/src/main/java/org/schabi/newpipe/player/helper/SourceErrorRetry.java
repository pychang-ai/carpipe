package org.schabi.newpipe.player.helper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.schabi.newpipe.player.playqueue.PlayQueueItem;

/**
 * Decides whether a stream the server stopped delivering should be loaded again. YouTube sometimes
 * answers 403 about a minute into a video, and a freshly requested stream then plays on, so giving
 * up on the video would make the driver reach for the phone. A video that fails again shortly after
 * being reloaded is really unavailable and is not tried any further.
 */
public final class SourceErrorRetry {
    static final long MIN_MILLIS_BETWEEN_RETRIES = 30_000;

    @Nullable
    private PlayQueueItem lastItem;
    private long lastRetryMillis;

    /**
     * @param item      the item that failed
     * @param nowMillis the current time, from a clock that never goes back
     * @return whether to load the item again; if so the attempt is remembered
     */
    public boolean shouldRetry(@NonNull final PlayQueueItem item, final long nowMillis) {
        if (item.isSameItem(lastItem)
                && nowMillis - lastRetryMillis < MIN_MILLIS_BETWEEN_RETRIES) {
            return false;
        }
        lastItem = item;
        lastRetryMillis = nowMillis;
        return true;
    }
}
