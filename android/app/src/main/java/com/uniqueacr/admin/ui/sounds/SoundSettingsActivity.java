package com.uniqueacr.admin.ui.sounds;

import android.content.Intent;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.IntentCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.uniqueacr.admin.R;
import com.uniqueacr.admin.model.ServiceTypes;
import com.uniqueacr.admin.network.ApiClient;
import com.uniqueacr.admin.network.ApiService;
import com.uniqueacr.admin.util.AlertSoundChannels;
import com.uniqueacr.admin.util.AlertSoundPrefs;
import com.uniqueacr.admin.util.SoundPreview;
import com.uniqueacr.admin.util.SoundTitles;
import com.uniqueacr.admin.util.WindowInsetsHelper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** One row per service type (plus a default) where the user picks which sound plays for a new booking. */
public class SoundSettingsActivity extends AppCompatActivity {

    /** Used when the list cannot be fetched; matches the website booking form. */
    private static final List<String> FALLBACK_TYPES = Arrays.asList(
            "Installation", "Uninstallation", "Repair", "Maintenance", "AMC", "Microwave Oven Repair");

    private final Map<String, TextView> subtitles = new LinkedHashMap<>();
    private LinearLayout rowsContainer;
    private View scroll;
    private View loading;
    private String pendingPickerKey;

    private final ActivityResultLauncher<Intent> pickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                Intent data = result.getData();
                if (result.getResultCode() != RESULT_OK || data == null || pendingPickerKey == null) {
                    return;
                }
                Uri picked = IntentCompat.getParcelableExtra(data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri.class);
                if (picked != null) {
                    choose(pendingPickerKey, picked.toString());
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sound_settings);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        WindowInsetsHelper.padToolbarForStatusBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        rowsContainer = findViewById(R.id.soundRows);
        scroll = findViewById(R.id.soundScroll);
        loading = findViewById(R.id.loading);
        WindowInsetsHelper.padBottomForNavigationBar(scroll);

        ApiClient.getApiService(this).getServiceTypes().enqueue(new Callback<ApiService.ServiceTypesResponse>() {
            @Override
            public void onResponse(Call<ApiService.ServiceTypesResponse> call, Response<ApiService.ServiceTypesResponse> response) {
                ServiceTypes data = response.isSuccessful() && response.body() != null ? response.body().getData() : null;
                List<String> list = data != null && data.getBookingTypes() != null && !data.getBookingTypes().isEmpty()
                        ? data.getBookingTypes()
                        : FALLBACK_TYPES;
                buildRows(list);
            }

            @Override
            public void onFailure(Call<ApiService.ServiceTypesResponse> call, Throwable t) {
                buildRows(FALLBACK_TYPES);
            }
        });
    }

    @Override
    protected void onStop() {
        super.onStop();
        SoundPreview.stop();
    }

    private void buildRows(List<String> types) {
        loading.setVisibility(View.GONE);
        rowsContainer.removeAllViews();
        subtitles.clear();

        List<String> keys = new ArrayList<>();
        keys.add(AlertSoundPrefs.KEY_DEFAULT);
        keys.addAll(types);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            boolean isDefault = AlertSoundPrefs.KEY_DEFAULT.equals(key);
            String title = isDefault ? getString(R.string.sounds_default_row) : key;

            View row = inflater.inflate(R.layout.item_sound_row, rowsContainer, false);
            ((TextView) row.findViewById(R.id.soundTitle)).setText(title);
            subtitles.put(key, row.findViewById(R.id.soundSubtitle));
            row.setOnClickListener(v -> showSheet(key, title));
            row.findViewById(R.id.soundPlay).setOnClickListener(v -> SoundPreview.play(this, AlertSoundPrefs.resolve(this, key)));
            rowsContainer.addView(row);

            // Rows glide in one after another.
            row.setAlpha(0f);
            row.setTranslationY(40f);
            row.animate().alpha(1f).translationY(0f).setStartDelay(i * 55L).setDuration(340)
                    .setInterpolator(new DecelerateInterpolator(1.5f)).start();
        }

        refreshSubtitles();
        scroll.setVisibility(View.VISIBLE);
    }

    private void refreshSubtitles() {
        String defaultValue = AlertSoundPrefs.getExplicit(this, AlertSoundPrefs.KEY_DEFAULT);
        for (Map.Entry<String, TextView> entry : subtitles.entrySet()) {
            String key = entry.getKey();
            String explicit = AlertSoundPrefs.getExplicit(this, key);
            String text;
            if (AlertSoundPrefs.KEY_DEFAULT.equals(key)) {
                text = SoundTitles.describe(this, explicit);
            } else if (explicit == null) {
                text = getString(R.string.sound_use_default) + " · " + SoundTitles.describe(this, defaultValue);
            } else {
                text = SoundTitles.describe(this, explicit);
            }
            entry.getValue().setText(text);
        }
    }

    private void showSheet(String key, String title) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View sheet = getLayoutInflater().inflate(R.layout.sheet_sound_options, null, false);
        ((TextView) sheet.findViewById(R.id.sheetTitle)).setText(getString(R.string.sound_sheet_title, title));
        LinearLayout options = sheet.findViewById(R.id.sheetOptions);

        String current = AlertSoundPrefs.getExplicit(this, key);
        boolean isCustomUri = current != null
                && !AlertSoundPrefs.BUILTIN.equals(current) && !AlertSoundPrefs.SILENT.equals(current);

        if (!AlertSoundPrefs.KEY_DEFAULT.equals(key)) {
            addOption(options, R.drawable.ic_notifications, getString(R.string.sound_use_default), current == null, () -> {
                dialog.dismiss();
                choose(key, null);
            });
        }
        addOption(options, R.drawable.ic_music_blue, getString(R.string.sound_builtin), AlertSoundPrefs.BUILTIN.equals(current), () -> {
            dialog.dismiss();
            choose(key, AlertSoundPrefs.BUILTIN);
        });
        addOption(options, R.drawable.ic_phone_sound,
                isCustomUri ? SoundTitles.describe(this, current) : getString(R.string.sound_phone), isCustomUri, () -> {
                    dialog.dismiss();
                    openPicker(key, current);
                });
        addOption(options, R.drawable.ic_volume_off, getString(R.string.sound_silent), AlertSoundPrefs.SILENT.equals(current), () -> {
            dialog.dismiss();
            choose(key, AlertSoundPrefs.SILENT);
        });

        dialog.setContentView(sheet);
        dialog.show();
    }

    private void addOption(LinearLayout parent, @DrawableRes int icon, String label, boolean checked, Runnable onClick) {
        View option = getLayoutInflater().inflate(R.layout.item_sound_option, parent, false);
        ((ImageView) option.findViewById(R.id.optionIcon)).setImageResource(icon);
        ((TextView) option.findViewById(R.id.optionLabel)).setText(label);
        option.findViewById(R.id.optionCheck).setVisibility(checked ? View.VISIBLE : View.INVISIBLE);
        option.setOnClickListener(v -> onClick.run());
        parent.addView(option);
    }

    private void openPicker(String key, String currentValue) {
        pendingPickerKey = key;
        Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, getString(R.string.sound_phone))
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, AlertSoundChannels.existingUriFor(currentValue));
        pickerLauncher.launch(intent);
    }

    /** Saves the choice, rebuilds the notification channels it needs, and plays it once so it can be heard. */
    private void choose(@NonNull String key, String value) {
        AlertSoundPrefs.set(this, key, value);
        AlertSoundChannels.sync(this);
        refreshSubtitles();
        SoundPreview.play(this, AlertSoundPrefs.resolve(this, key));
    }
}
