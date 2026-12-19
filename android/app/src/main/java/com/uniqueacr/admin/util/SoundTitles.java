package com.uniqueacr.admin.util;

import android.content.Context;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;

import com.uniqueacr.admin.R;

/** Human readable names for a stored sound value. */
public final class SoundTitles {

    private SoundTitles() {
    }

    public static String describe(Context context, String value) {
        if (value == null || AlertSoundPrefs.BUILTIN.equals(value)) {
            return context.getString(R.string.sound_builtin);
        }
        if (AlertSoundPrefs.SILENT.equals(value)) {
            return context.getString(R.string.sound_silent);
        }
        try {
            Ringtone ringtone = RingtoneManager.getRingtone(context, Uri.parse(value));
            if (ringtone != null) {
                String title = ringtone.getTitle(context);
                if (title != null && !title.isEmpty()) {
                    return title;
                }
            }
        } catch (RuntimeException ignored) {
            // The sound may have been removed from the phone; fall through to the generic label.
        }
        return context.getString(R.string.sound_custom);
    }
}
