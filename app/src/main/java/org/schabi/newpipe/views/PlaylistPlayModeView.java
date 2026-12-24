package org.schabi.newpipe.views;

import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.widget.RadioGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import org.schabi.newpipe.R;
import org.schabi.newpipe.player.helper.PlayerHelper;

/**
 * Two options on top of a playlist that tell what tapping a video in it plays: the whole playlist
 * from there on, which is the default, or only that video. The choice counts for all playlists and
 * is remembered.
 */
public final class PlaylistPlayModeView extends RadioGroup {
    public PlaylistPlayModeView(@NonNull final Context context,
                                @Nullable final AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
        LayoutInflater.from(context).inflate(R.layout.playlist_play_mode, this);
        // the choice may have changed on another playlist since this one was left
        setSaveFromParentEnabled(false);
        showCurrentMode();
        setOnCheckedChangeListener((group, checkedId) ->
                PreferenceManager.getDefaultSharedPreferences(context).edit()
                        .putBoolean(context.getString(R.string.playlist_play_single_key),
                                checkedId == R.id.play_single)
                        .apply());
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        showCurrentMode();
    }

    private void showCurrentMode() {
        check(playsSingle(getContext()) ? R.id.play_single : R.id.play_playlist);
    }

    private static boolean playsSingle(@NonNull final Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(context.getString(R.string.playlist_play_single_key), false);
    }

    /**
     * Plays what the chosen mode asks for.
     *
     * @param context      used to look up the mode
     * @param hasOthers    whether the playlist holds more than the tapped video
     * @param playSingle   plays only the tapped video
     * @param playPlaylist plays the playlist, starting at the tapped video; repeating a single
     *                     video is turned off first
     */
    public static void play(@NonNull final Context context,
                            final boolean hasOthers,
                            @NonNull final Runnable playSingle,
                            @NonNull final Runnable playPlaylist) {
        if (!hasOthers || playsSingle(context)) {
            playSingle.run();
        } else {
            PlayerHelper.stopRepeatingSingleVideo(context);
            playPlaylist.run();
        }
    }
}
