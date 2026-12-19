package com.uniqueacr.admin.util;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;

import com.uniqueacr.admin.MyApplication;
import com.uniqueacr.admin.R;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Android fixes a notification channel's sound when it is created, so every distinct sound the user
 * picks gets its own channel. Built-in uses the booking_alerts channel from {@link MyApplication}.
 */
public final class AlertSoundChannels {

    private static final String SOUND_PREFIX = "booking_snd_";
    private static final String SILENT_ID = "booking_silent";

    private AlertSoundChannels() {
    }

    /** Creates (if needed) and returns the channel id that plays {@code soundValue}. */
    public static String ensureChannel(Context context, String soundValue) {
        if (soundValue == null || AlertSoundPrefs.BUILTIN.equals(soundValue)) {
            return MyApplication.BOOKING_CHANNEL_ID;
        }

        NotificationManager manager = context.getSystemService(NotificationManager.class);
        boolean silent = AlertSoundPrefs.SILENT.equals(soundValue);
        String id = silent ? SILENT_ID : SOUND_PREFIX + Integer.toHexString(soundValue.hashCode());
        if (manager == null) {
            return id;
        }
        if (manager.getNotificationChannel(id) != null) {
            return id;
        }

        NotificationChannel channel = new NotificationChannel(
                id,
                context.getString(silent ? R.string.sound_silent : R.string.channel_bookings_name)
                        + (silent ? "" : " · " + SoundTitles.describe(context, soundValue)),
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(context.getString(R.string.channel_bookings_description));
        channel.setShowBadge(true);
        if (silent) {
            channel.setSound(null, null);
            channel.enableVibration(true);
        } else {
            channel.enableVibration(true);
            channel.setSound(Uri.parse(soundValue), new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
        }
        manager.createNotificationChannel(channel);
        return id;
    }

    /** Creates the channels for every chosen sound and removes channels for sounds no longer used. */
    public static void sync(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }

        List<String> inUse = AlertSoundPrefs.allValuesInUse(context);
        Set<String> keep = new HashSet<>();
        for (String value : inUse) {
            keep.add(ensureChannel(context, value));
        }

        for (NotificationChannel channel : manager.getNotificationChannels()) {
            String id = channel.getId();
            if (id.startsWith(SOUND_PREFIX) && !keep.contains(id)) {
                manager.deleteNotificationChannel(id);
            }
        }
    }

    /** Where a RingtoneManager picker should start from; the built-in alert has no Uri. */
    public static Uri existingUriFor(String soundValue) {
        if (soundValue == null || AlertSoundPrefs.BUILTIN.equals(soundValue) || AlertSoundPrefs.SILENT.equals(soundValue)) {
            return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        }
        return Uri.parse(soundValue);
    }
}
