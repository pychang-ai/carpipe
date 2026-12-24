package org.schabi.newpipe.util;

import android.content.Context;
import android.view.LayoutInflater;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import org.schabi.newpipe.R;
import org.schabi.newpipe.databinding.DialogPlaylistPlayChoiceBinding;
import org.schabi.newpipe.player.helper.PlayerHelper;

/**
 * Asks, when a video inside a playlist is tapped, whether to play only that video or the whole
 * playlist. The two answers are large buttons since this is meant to be used in a car.
 */
public final class PlaylistPlayChooser {
    private PlaylistPlayChooser() { }

    /**
     * @param context      an activity context
     * @param hasOthers    whether the playlist holds more than the tapped video; if not there is
     *                     nothing to choose and the video is played right away
     * @param playSingle   plays only the tapped video
     * @param playPlaylist plays the playlist, starting at the tapped video; repeating a single
     *                     video is turned off first
     */
    public static void choose(@NonNull final Context context,
                              final boolean hasOthers,
                              @NonNull final Runnable playSingle,
                              @NonNull final Runnable playPlaylist) {
        if (!hasOthers) {
            playSingle.run();
            return;
        }

        final DialogPlaylistPlayChoiceBinding binding =
                DialogPlaylistPlayChoiceBinding.inflate(LayoutInflater.from(context));
        final AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.playlist_play_choice_title)
                .setView(binding.getRoot())
                .create();
        binding.playSingle.setOnClickListener(v -> {
            dialog.dismiss();
            playSingle.run();
        });
        binding.playPlaylist.setOnClickListener(v -> {
            dialog.dismiss();
            PlayerHelper.stopRepeatingSingleVideo(context);
            playPlaylist.run();
        });
        dialog.show();
    }
}
