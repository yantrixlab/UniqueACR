package com.uniqueacr.admin.util;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Which alert sound plays for a new service booking, per service type, stored on this device.
 * A value is {@link #BUILTIN}, {@link #SILENT}, or the string form of a sound Uri chosen from the phone.
 */
public final class AlertSoundPrefs {

    public static final String BUILTIN = "builtin";
    public static final String SILENT = "silent";
    /** Key for "all other bookings" (and any type the user has not set). */
    public static final String KEY_DEFAULT = "__default__";

    private static final String PREFS = "alert_sounds";
    private static final String KEY_PREFIX = "sound_";

    private AlertSoundPrefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** The value set for exactly this key, or null when the user has not chosen one. */
    public static String getExplicit(Context context, String typeKey) {
        return prefs(context).getString(KEY_PREFIX + normalize(typeKey), null);
    }

    /** The sound to play for a booking of this service type (falls back to the default, then built-in). */
    public static String resolve(Context context, String serviceType) {
        String value = getExplicit(context, serviceType);
        if (value == null) {
            value = getExplicit(context, KEY_DEFAULT);
        }
        return value == null ? BUILTIN : value;
    }

    /** Pass null to remove the choice so the type follows the default again. */
    public static void set(Context context, String typeKey, String value) {
        SharedPreferences.Editor editor = prefs(context).edit();
        if (value == null) {
            editor.remove(KEY_PREFIX + normalize(typeKey));
        } else {
            editor.putString(KEY_PREFIX + normalize(typeKey), value);
        }
        editor.apply();
    }

    /** Every sound value currently in use, so channels for unused sounds can be cleaned up. */
    public static List<String> allValuesInUse(Context context) {
        List<String> values = new ArrayList<>();
        for (Map.Entry<String, ?> entry : prefs(context).getAll().entrySet()) {
            if (entry.getKey().startsWith(KEY_PREFIX) && entry.getValue() instanceof String) {
                values.add((String) entry.getValue());
            }
        }
        return values;
    }

    private static String normalize(String typeKey) {
        return typeKey == null ? KEY_DEFAULT : typeKey.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
