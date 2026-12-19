package com.uniqueacr.admin.util;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import com.uniqueacr.admin.R;

/** Plays a short preview of a sound so it can be heard while choosing. Only one plays at a time. */
public final class SoundPreview {

    private static final long MAX_PREVIEW_MS = 4000L;

    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static MediaPlayer player;

    private SoundPreview() {
    }

    public static void play(Context context, String value) {
        stop();
        if (AlertSoundPrefs.SILENT.equals(value)) {
            return;
        }

        try {
            Context app = context.getApplicationContext();
            MediaPlayer next = new MediaPlayer();
            next.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            if (value == null || AlertSoundPrefs.BUILTIN.equals(value)) {
                Uri uri = Uri.parse("android.resource://" + app.getPackageName() + "/" + R.raw.booking_alert);
                next.setDataSource(app, uri);
            } else {
                next.setDataSource(app, Uri.parse(value));
            }
            next.setOnCompletionListener(mp -> stop());
            next.setOnErrorListener((mp, what, extra) -> {
                stop();
                return true;
            });
            next.setOnPreparedListener(MediaPlayer::start);
            next.prepareAsync();
            player = next;
            HANDLER.postDelayed(SoundPreview::stop, MAX_PREVIEW_MS);
        } catch (Exception e) {
            stop();
        }
    }

    public static void stop() {
        HANDLER.removeCallbacksAndMessages(null);
        if (player != null) {
            try {
                player.release();
            } catch (RuntimeException ignored) {
                // already released
            }
            player = null;
        }
    }
}
