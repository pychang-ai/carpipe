package org.schabi.newpipe.player.helper;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Keeps on the phone why playback stopped, as the system log is long gone by the time the phone is
 * connected to a computer. Never leaves the phone by itself.
 */
public final class PlaybackLog {
    public static final String FILE_NAME = "playback-log.txt";
    private static final String TAG = "PlaybackLog";
    private static final long MAX_BYTES = 200_000;
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor();

    private PlaybackLog() {
    }

    @NonNull
    @SuppressWarnings("deprecation") // the replacement needs a newer Android than supported
    public static String networkName(@NonNull final Context context) {
        final ConnectivityManager manager =
                ContextCompat.getSystemService(context, ConnectivityManager.class);
        final NetworkInfo network = manager == null ? null : manager.getActiveNetworkInfo();
        return network == null ? "none"
                : network.getTypeName() + (network.isConnected() ? "" : " (not connected)");
    }

    public static void add(@NonNull final Context context, @NonNull final String message) {
        Log.i(TAG, message);
        final File file = new File(context.getFilesDir(), FILE_NAME);
        final Date now = new Date();
        WRITER.execute(() -> {
            if (file.length() > MAX_BYTES) {
                file.renameTo(new File(file.getPath() + ".old"));
            }
            try (FileWriter writer = new FileWriter(file, true)) {
                writer.write(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(now)
                        + " " + message + "\n");
            } catch (final IOException e) {
                Log.w(TAG, "Could not write", e);
            }
        });
    }
}
