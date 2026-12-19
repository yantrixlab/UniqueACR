package com.uniqueacr.admin.ui.trash;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.uniqueacr.admin.R;
import com.uniqueacr.admin.model.Enquiry;
import com.uniqueacr.admin.model.PaginatedResponse;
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

/** Everything that was removed, with full control: restore, delete forever, empty. Super admins only. */
public class TrashActivity extends AppCompatActivity implements AuthInterceptor.UnauthorizedListener {

    private MaterialToolbar toolbar;
    private SwipeRefreshLayout swipeRefresh;
    private RecyclerView recyclerView;
    private View emptyState;
    private View actionBar;
    private TrashAdapter adapter;

    private int currentPage = 1;
    private boolean hasMorePages = true;
    private boolean isLoading = false;
    private int loadGeneration = 0;
    private boolean busy = false;
    private int total = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!SessionManager.getInstance(this).isSuperAdmin()) {
            finish();
            return;
        }

        setContentView(R.layout.activity_trash);

        toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        WindowInsetsHelper.padToolbarForStatusBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        swipeRefresh = findViewById(R.id.swipeRefresh);
        recyclerView = findViewById(R.id.trashRecyclerView);
        emptyState = findViewById(R.id.emptyState);
        actionBar = findViewById(R.id.actionBar);

        WindowInsetsHelper.padBottomForNavigationBar(recyclerView);

        adapter = new TrashAdapter(new TrashAdapter.Listener() {
            @Override
            public void onItemClick(Enquiry enquiry) {
                if (adapter.isSelectionMode()) {
                    adapter.toggle(enquiry);
                    updateSelectionUi();
                }
            }

            @Override
            public void onItemLongClick(Enquiry enquiry) {
                if (!adapter.isSelectionMode()) {
                    adapter.startSelection(enquiry);
                } else {
                    adapter.toggle(enquiry);
                }
                updateSelectionUi();
            }
        });

        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        recyclerView.setLayoutManager(layoutManager);
        recyclerView.setAdapter(adapter);
        recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                if (dy <= 0 || isLoading || !hasMorePages) {
                    return;
                }
                if (layoutManager.getChildCount() + layoutManager.findFirstVisibleItemPosition() >= layoutManager.getItemCount() - 3) {
                    load(currentPage + 1, false);
                }
            }
        });

        swipeRefresh.setOnRefreshListener(() -> {
            adapter.clearSelection();
            updateSelectionUi();
            load(1, true);
        });

        findViewById(R.id.restoreButton).setOnClickListener(v -> restoreSelected());
        findViewById(R.id.deleteForeverButton).setOnClickListener(v -> confirmDeleteSelected());

        // Back leaves selection mode first, then the screen.
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (adapter.isSelectionMode()) {
                    adapter.clearSelection();
                    updateSelectionUi();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });

        load(1, true);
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

    private void load(int page, boolean isRefresh) {
        if (isRefresh) {
            loadGeneration++;
        }
        final int generation = loadGeneration;
        isLoading = true;
        if (isRefresh) {
            swipeRefresh.setRefreshing(true);
        }

        ApiClient.getApiService(this).getTrash(page).enqueue(new Callback<PaginatedResponse<Enquiry>>() {
            @Override
            public void onResponse(Call<PaginatedResponse<Enquiry>> call, Response<PaginatedResponse<Enquiry>> response) {
                if (generation != loadGeneration) {
                    return;
                }
                isLoading = false;
                swipeRefresh.setRefreshing(false);

                if (!response.isSuccessful() || response.body() == null) {
                    Toast.makeText(TrashActivity.this, R.string.error_loading_trash, Toast.LENGTH_SHORT).show();
                    return;
                }

                PaginatedResponse<Enquiry> body = response.body();
                currentPage = body.getCurrentPage();
                hasMorePages = body.hasMorePages();
                total = body.getTotal();

                if (isRefresh) {
                    adapter.setItems(body.getData());
                } else {
                    adapter.append(body.getData());
                }
                showTotal();
                updateEmptyState();
            }

            @Override
            public void onFailure(Call<PaginatedResponse<Enquiry>> call, Throwable t) {
                if (generation != loadGeneration) {
                    return;
                }
                isLoading = false;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(TrashActivity.this, R.string.error_loading_trash, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showTotal() {
        if (!adapter.isSelectionMode() && getSupportActionBar() != null) {
            getSupportActionBar().setSubtitle(total > 0 ? getString(R.string.trash_count, total) : null);
        }
    }

    private void updateEmptyState() {
        boolean empty = adapter.getItemCount() == 0;
        if (empty && emptyState.getVisibility() != View.VISIBLE) {
            emptyState.setVisibility(View.VISIBLE);
            emptyState.setTranslationY(24f);
            emptyState.animate().alpha(1f).translationY(0f).setDuration(350)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else if (!empty && emptyState.getVisibility() == View.VISIBLE) {
            emptyState.setAlpha(0f);
            emptyState.setVisibility(View.GONE);
        }
    }

    /** Title, back icon and the bottom action bar follow whether anything is selected. */
    private void updateSelectionUi() {
        boolean selecting = adapter.isSelectionMode();
        int count = adapter.getSelectedCount();

        if (selecting && count == 0) {
            // Deselecting the last item ends selection mode.
            adapter.clearSelection();
            selecting = false;
        }

        toolbar.setNavigationIcon(selecting ? R.drawable.ic_close : R.drawable.ic_arrow_back);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(selecting ? getString(R.string.trash_selected, count) : getString(R.string.trash_title));
        }
        showTotal();
        setActionBarVisible(selecting);
        invalidateOptionsMenu();
    }

    private void setActionBarVisible(boolean visible) {
        if (visible) {
            if (actionBar.getVisibility() != View.VISIBLE) {
                actionBar.setVisibility(View.VISIBLE);
                actionBar.setAlpha(0f);
                actionBar.setTranslationY(160f);
                actionBar.animate().alpha(1f).translationY(0f).setDuration(280)
                        .setInterpolator(new DecelerateInterpolator(1.6f)).start();
            }
        } else if (actionBar.getVisibility() == View.VISIBLE) {
            actionBar.animate().alpha(0f).translationY(160f).setDuration(200)
                    .withEndAction(() -> actionBar.setVisibility(View.GONE)).start();
        }
    }

    private void setBusy(boolean value) {
        busy = value;
        findViewById(R.id.restoreButton).setEnabled(!value);
        findViewById(R.id.deleteForeverButton).setEnabled(!value);
    }

    private void restoreSelected() {
        List<Long> ids = adapter.getSelectedIds();
        if (ids.isEmpty() || busy) {
            return;
        }
        setBusy(true);
        ApiClient.getApiService(this).restoreFromTrash(new ApiService.IdsRequest(ids)).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                setBusy(false);
                if (!response.isSuccessful()) {
                    toastError();
                    return;
                }
                afterBulkAction(ids);
                Toast.makeText(TrashActivity.this, getString(R.string.restored_count, ids.size()), Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                setBusy(false);
                toastError();
            }
        });
    }

    private void confirmDeleteSelected() {
        List<Long> ids = adapter.getSelectedIds();
        if (ids.isEmpty() || busy) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.confirm_delete_forever_title)
                .setMessage(getString(R.string.confirm_delete_forever_message, ids.size()))
                .setPositiveButton(R.string.action_delete_forever, (d, w) -> deleteForever(ids, false))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void confirmEmptyTrash() {
        if (adapter.getItemCount() == 0 || busy) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_empty_trash)
                .setMessage(R.string.confirm_empty_trash_message)
                .setPositiveButton(R.string.action_empty_trash, (d, w) -> deleteForever(new ArrayList<>(), true))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void deleteForever(List<Long> ids, boolean all) {
        setBusy(true);
        ApiService.TrashDeleteRequest request = all
                ? new ApiService.TrashDeleteRequest(true, null)
                : new ApiService.TrashDeleteRequest(null, ids);

        ApiClient.getApiService(this).deleteFromTrash(request).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                setBusy(false);
                if (!response.isSuccessful()) {
                    toastError();
                    return;
                }
                if (all) {
                    adapter.clearSelection();
                    adapter.setItems(new ArrayList<>());
                    total = 0;
                    updateSelectionUi();
                    updateEmptyState();
                } else {
                    afterBulkAction(ids);
                }
                Toast.makeText(TrashActivity.this, R.string.deleted_forever, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                setBusy(false);
                toastError();
            }
        });
    }

    /** Rows leave the list with an animation; if more are waiting on the server, fetch the next page. */
    private void afterBulkAction(List<Long> ids) {
        adapter.removeAll(ids);
        adapter.clearSelection();
        total = Math.max(0, total - ids.size());
        updateSelectionUi();
        updateEmptyState();
        if (hasMorePages && adapter.getItemCount() < 10) {
            load(1, true);
        }
    }

    private void toastError() {
        Toast.makeText(this, R.string.error_trash_action, Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_trash, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        // Emptying the whole trash is hidden while picking individual items.
        menu.findItem(R.id.action_empty_trash).setVisible(!adapter.isSelectionMode());
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_select_all) {
            adapter.toggleSelectAll();
            updateSelectionUi();
            return true;
        }
        if (item.getItemId() == R.id.action_empty_trash) {
            confirmEmptyTrash();
            return true;
        }
        return super.onOptionsItemSelected(item);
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
