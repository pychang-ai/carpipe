package org.schabi.newpipe.views;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.widget.RadioGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import org.schabi.newpipe.R;
import org.schabi.newpipe.player.helper.PlayerHelper;

/**
 * Two options that tell what is played of a playlist: all of it from the tapped video on, which is
 * the default, or only that video. Shown on top of playlists and below a video that is playing from
 * one. The choice counts for all playlists, is remembered, and applies to what is playing already.
 */
public final class PlaylistPlayModeView extends RadioGroup {
    // keep a reference, the preferences only hold a weak one
    private final SharedPreferences.OnSharedPreferenceChangeListener listener =
            (preferences, key) -> showCurrentMode();

    public PlaylistPlayModeView(@NonNull final Context context,
                                @Nullable final AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
        // otherwise a label that wraps in large text is cut off
        setBaselineAligned(false);
        LayoutInflater.from(context).inflate(R.layout.playlist_play_mode, this);
        // the choice may have changed on another playlist since this one was left
        setSaveFromParentEnabled(false);
        showCurrentMode();
        // Only save what the user taps. Several of these views are on screen and follow each
        // other, and a RadioGroup also reports the changes made by following.
        findViewById(R.id.play_single).setOnClickListener(v -> savePlaysSingle(context, true));
        findViewById(R.id.play_playlist).setOnClickListener(v -> savePlaysSingle(context, false));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        showCurrentMode();
        PreferenceManager.getDefaultSharedPreferences(getContext())
                .registerOnSharedPreferenceChangeListener(listener);
    }

    @Override
    protected void onDetachedFromWindow() {
        PreferenceManager.getDefaultSharedPreferences(getContext())
                .unregisterOnSharedPreferenceChangeListener(listener);
        super.onDetachedFromWindow();
    }

    private void showCurrentMode() {
        check(playsSingle(getContext()) ? R.id.play_single : R.id.play_playlist);
    }

    public static boolean playsSingle(@NonNull final Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(context.getString(R.string.playlist_play_single_key), false);
    }

    public static void savePlaysSingle(@NonNull final Context context, final boolean single) {
        if (single != playsSingle(context)) {
            PreferenceManager.getDefaultSharedPreferences(context).edit()
                    .putBoolean(context.getString(R.string.playlist_play_single_key), single)
                    .apply();
        }
    }

    /**
     * Plays a video tapped in a playlist. The player itself stops after that video if only one is
     * to be played, so the rest of the playlist is at hand when the user changes their mind.
     *
     * @param context      used to look up the mode
     * @param hasOthers    whether the playlist holds more than the tapped video
     * @param playSingle   plays only the tapped video
     * @param playPlaylist plays the playlist, starting at the tapped video; repeating a single
     *                     video is turned off first if the whole playlist is to be played
     */
    public static void play(@NonNull final Context context,
                            final boolean hasOthers,
                            @NonNull final Runnable playSingle,
                            @NonNull final Runnable playPlaylist) {
        if (!hasOthers) {
            playSingle.run();
            return;
        }
        if (!playsSingle(context)) {
            PlayerHelper.stopRepeatingSingleVideo(context);
        }
        playPlaylist.run();
    }
}
