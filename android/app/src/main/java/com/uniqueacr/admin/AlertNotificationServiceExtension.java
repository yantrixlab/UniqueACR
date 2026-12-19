package com.uniqueacr.admin;

import android.content.Context;

import androidx.annotation.NonNull;

import com.onesignal.notifications.IDisplayableMutableNotification;
import com.onesignal.notifications.INotificationReceivedEvent;
import com.onesignal.notifications.INotificationServiceExtension;
import com.uniqueacr.admin.util.AlertSoundChannels;
import com.uniqueacr.admin.util.AlertSoundPrefs;

import org.json.JSONObject;

/**
 * Runs for every push before it is shown. For a service booking it swaps the notification onto the
 * channel that plays the sound this user picked for that service type. It never blocks or drops the
 * notification: any problem leaves the push on the channel the server chose.
 */
public class AlertNotificationServiceExtension implements INotificationServiceExtension {

    @Override
    public void onNotificationReceived(@NonNull INotificationReceivedEvent event) {
        try {
            Context context = event.getContext();
            IDisplayableMutableNotification notification = event.getNotification();
            JSONObject data = notification.getAdditionalData();
            if (data == null || !"booking".equals(data.optString("type"))) {
                return;
            }

            String sound = AlertSoundPrefs.resolve(context, data.optString("service_type", ""));
            if (AlertSoundPrefs.BUILTIN.equals(sound)) {
                return; // already on the built-in booking channel
            }

            String channelId = AlertSoundChannels.ensureChannel(context, sound);
            notification.setExtender(builder -> builder.setChannelId(channelId));
        } catch (Exception ignored) {
            // Show the notification as the server sent it.
        }
    }
}
