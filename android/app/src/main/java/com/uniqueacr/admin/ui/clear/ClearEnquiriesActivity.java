package com.uniqueacr.admin.ui.clear;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.uniqueacr.admin.R;
import com.uniqueacr.admin.model.ServiceTypeCount;
import com.uniqueacr.admin.model.ServiceTypes;
import com.uniqueacr.admin.network.ApiClient;
import com.uniqueacr.admin.network.ApiService;
import com.uniqueacr.admin.network.AuthInterceptor;
import com.uniqueacr.admin.ui.login.LoginActivity;
import com.uniqueacr.admin.util.SessionManager;
import com.uniqueacr.admin.util.WindowInsetsHelper;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Super admins pick one or more service types (or all) and move every matching enquiry to the trash
 * in one go. The caller gets the batch id back so it can offer an undo.
 */
public class ClearEnquiriesActivity extends AppCompatActivity implements AuthInterceptor.UnauthorizedListener {

    public static final String RESULT_BATCH = "batch";
    public static final String RESULT_COUNT = "count";

    private final List<ServiceTypeCount> types = new ArrayList<>();
    private final List<MaterialCheckBox> checks = new ArrayList<>();
    private final List<Boolean> selected = new ArrayList<>();

    private View contentScroll;
    private View loading;
    private View messageState;
    private TextView messageText;
    private LinearLayout typeContainer;
    private MaterialCardView selectAllCard;
    private MaterialCheckBox selectAllCheck;
    private MaterialButton clearButton;
    private boolean busy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!SessionManager.getInstance(this).isSuperAdmin()) {
            finish();
            return;
        }

        setContentView(R.layout.activity_clear_enquiries);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        WindowInsetsHelper.padToolbarForStatusBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        WindowInsetsHelper.padBottomForNavigationBar(findViewById(R.id.bottomBar));

        contentScroll = findViewById(R.id.contentScroll);
        loading = findViewById(R.id.loading);
        messageState = findViewById(R.id.messageState);
        messageText = findViewById(R.id.messageText);
        typeContainer = findViewById(R.id.typeContainer);
        selectAllCard = findViewById(R.id.selectAllCard);
        selectAllCheck = findViewById(R.id.selectAllCheck);
        clearButton = findViewById(R.id.clearButton);

        selectAllCard.setOnClickListener(v -> toggleAll());
        clearButton.setOnClickListener(v -> confirmClear());
        findViewById(R.id.retryButton).setOnClickListener(v -> loadTypes());

        loadTypes();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ApiClient.setUnauthorizedListener(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ApiClient.setUnauthorizedListener(null);
    }

    private void loadTypes() {
        messageState.setVisibility(View.GONE);
        loading.setVisibility(View.VISIBLE);

        ApiClient.getApiService(this).getServiceTypes().enqueue(new Callback<ApiService.ServiceTypesResponse>() {
            @Override
            public void onResponse(Call<ApiService.ServiceTypesResponse> call, Response<ApiService.ServiceTypesResponse> response) {
                loading.setVisibility(View.GONE);
                ServiceTypes data = response.isSuccessful() && response.body() != null ? response.body().getData() : null;
                if (data == null || data.getBreakdown() == null) {
                    showMessage(getString(R.string.error_loading_types), true);
                    return;
                }
                if (data.getBreakdown().isEmpty()) {
                    showMessage(getString(R.string.clear_none_available), false);
                    return;
                }
                showTypes(data);
            }

            @Override
            public void onFailure(Call<ApiService.ServiceTypesResponse> call, Throwable t) {
                loading.setVisibility(View.GONE);
                showMessage(getString(R.string.error_loading_types), true);
            }
        });
    }

    private void showMessage(String text, boolean canRetry) {
        messageText.setText(text);
        findViewById(R.id.retryButton).setVisibility(canRetry ? View.VISIBLE : View.GONE);
        messageState.setVisibility(View.VISIBLE);
    }

    private void showTypes(ServiceTypes data) {
        types.clear();
        checks.clear();
        selected.clear();
        typeContainer.removeAllViews();
        types.addAll(data.getBreakdown());

        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < types.size(); i++) {
            ServiceTypeCount type = types.get(i);
            View row = inflater.inflate(R.layout.item_clear_type, typeContainer, false);
            ((TextView) row.findViewById(R.id.typeLabel)).setText(type.getLabel());
            ((TextView) row.findViewById(R.id.typeCount)).setText(String.valueOf(type.getCount()));
            MaterialCheckBox check = row.findViewById(R.id.typeCheck);
            checks.add(check);
            selected.add(false);

            final int index = i;
            row.setOnClickListener(v -> {
                selected.set(index, !selected.get(index));
                refreshSelection();
            });
            typeContainer.addView(row);
        }

        ((TextView) findViewById(R.id.selectAllCount)).setText(String.valueOf(data.getTotal()));
        refreshSelection();

        contentScroll.setVisibility(View.VISIBLE);
        contentScroll.setTranslationY(32f);
        contentScroll.animate().alpha(1f).translationY(0f).setDuration(380)
                .setInterpolator(new DecelerateInterpolator(1.5f)).start();
    }

    private void toggleAll() {
        boolean everythingSelected = !selected.contains(false);
        for (int i = 0; i < selected.size(); i++) {
            selected.set(i, !everythingSelected);
        }
        refreshSelection();
    }

    private int selectedEnquiryCount() {
        int sum = 0;
        for (int i = 0; i < types.size(); i++) {
            if (selected.get(i)) {
                sum += types.get(i).getCount();
            }
        }
        return sum;
    }

    private void refreshSelection() {
        boolean all = !selected.isEmpty() && !selected.contains(false);
        for (int i = 0; i < checks.size(); i++) {
            checks.get(i).setChecked(selected.get(i));
        }
        selectAllCheck.setChecked(all);
        selectAllCard.setStrokeWidth(all ? (int) (2 * getResources().getDisplayMetrics().density) : 0);

        int count = selectedEnquiryCount();
        boolean any = selected.contains(true);
        clearButton.setEnabled(any && !busy);
        clearButton.setText(any ? getString(R.string.clear_button, count) : getString(R.string.clear_button_idle));
        clearButton.animate().cancel();
        clearButton.setScaleX(0.96f);
        clearButton.setScaleY(0.96f);
        clearButton.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
    }

    private void confirmClear() {
        if (busy) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.clear_confirm_title)
                .setMessage(getString(R.string.clear_confirm_message, selectedEnquiryCount()))
                .setPositiveButton(R.string.clear_confirm_action, (d, w) -> clear())
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void clear() {
        busy = true;
        clearButton.setEnabled(false);

        boolean all = !selected.contains(false);
        List<String> values = new ArrayList<>();
        for (int i = 0; i < types.size(); i++) {
            if (selected.get(i)) {
                values.add(types.get(i).getValue());
            }
        }

        ApiService.ClearRequest request = all
                ? new ApiService.ClearRequest(true, null)
                : new ApiService.ClearRequest(null, values);

        ApiClient.getApiService(this).clearEnquiries(request).enqueue(new Callback<ApiService.ClearResponse>() {
            @Override
            public void onResponse(Call<ApiService.ClearResponse> call, Response<ApiService.ClearResponse> response) {
                busy = false;
                if (!response.isSuccessful() || response.body() == null || response.body().getData() == null) {
                    refreshSelection();
                    Toast.makeText(ClearEnquiriesActivity.this, R.string.error_clearing, Toast.LENGTH_SHORT).show();
                    return;
                }
                ApiService.ClearResult result = response.body().getData();
                Intent data = new Intent()
                        .putExtra(RESULT_BATCH, result.getBatch())
                        .putExtra(RESULT_COUNT, result.getCleared());
                setResult(RESULT_OK, data);
                finish();
            }

            @Override
            public void onFailure(Call<ApiService.ClearResponse> call, Throwable t) {
                busy = false;
                refreshSelection();
                Toast.makeText(ClearEnquiriesActivity.this, R.string.error_clearing, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onUnauthorized() {
        runOnUiThread(() -> {
            Intent intent = new Intent(this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }
}
