package com.uniqueacr.admin.ui.enquiries;

import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.tabs.TabLayout;
import com.onesignal.OneSignal;
import com.uniqueacr.admin.R;
import com.uniqueacr.admin.model.Enquiry;
import com.uniqueacr.admin.model.AdminProfile;
import com.uniqueacr.admin.model.EnquiryStats;
import com.uniqueacr.admin.model.PaginatedResponse;
import com.uniqueacr.admin.network.ApiClient;
import com.uniqueacr.admin.network.ApiService;
import com.uniqueacr.admin.network.AuthInterceptor;
import com.uniqueacr.admin.ui.clear.ClearEnquiriesActivity;
import com.uniqueacr.admin.ui.common.UndoBar;
import com.uniqueacr.admin.ui.sounds.SoundSettingsActivity;
import com.uniqueacr.admin.ui.trash.TrashActivity;
import com.uniqueacr.admin.ui.login.LoginActivity;
import com.uniqueacr.admin.util.RoleLabel;
import com.uniqueacr.admin.util.SessionManager;
import com.uniqueacr.admin.util.WindowInsetsHelper;

import java.util.ArrayList;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class EnquiryListActivity extends AppCompatActivity implements AuthInterceptor.UnauthorizedListener {

    private SwipeRefreshLayout swipeRefresh;
    private RecyclerView recyclerView;
    private TextView emptyText;
    private TextView statPendingBookings;
    private TextView statCompletedBookings;
    private TextView statPendingOther;
    private TabLayout tabLayout;
    private EnquiryAdapter adapter;

    private static final String TYPE_BOOKING = "booking";
    private static final String TYPE_OTHER = "other";

    private String currentType = TYPE_BOOKING;
    private int currentPage = 1;
    private boolean hasMorePages = true;
    private boolean isLoading = false;
    // Bumped on every refresh/tab switch so a slow response for a previous tab is ignored.
    private int loadGeneration = 0;

    // Result of the "clear by service type" screen: lets us offer an undo for the whole batch.
    private final ActivityResultLauncher<Intent> clearLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                Intent data = result.getData();
                if (result.getResultCode() != RESULT_OK || data == null) {
                    return;
                }
                String batch = data.getStringExtra(ClearEnquiriesActivity.RESULT_BATCH);
                int cleared = data.getIntExtra(ClearEnquiriesActivity.RESULT_COUNT, 0);
                loadEnquiries(1, true);
                loadStats();
                if (batch != null && cleared > 0) {
                    UndoBar.show(this, getString(R.string.enquiries_moved_to_trash, cleared), () -> undoClear(batch));
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_enquiry_list);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        WindowInsetsHelper.padToolbarForStatusBar(toolbar);

        swipeRefresh = findViewById(R.id.swipeRefresh);
        recyclerView = findViewById(R.id.enquiryRecyclerView);
        emptyText = findViewById(R.id.emptyText);
        statPendingBookings = findViewById(R.id.statPendingBookings);
        statCompletedBookings = findViewById(R.id.statCompletedBookings);
        statPendingOther = findViewById(R.id.statPendingOther);
        tabLayout = findViewById(R.id.tabLayout);

        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                currentType = tab.getPosition() == 0 ? TYPE_BOOKING : TYPE_OTHER;
                emptyText.setText(tab.getPosition() == 0 ? R.string.empty_bookings : R.string.empty_enquiries);
                adapter.setEnquiries(new ArrayList<>());
                emptyText.setVisibility(View.GONE);
                loadEnquiries(1, true);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                recyclerView.smoothScrollToPosition(0);
            }
        });

        // Every admin role can remove an enquiry; it goes to the trash (super admins) and can be undone.
        boolean canDelete = true;
        adapter = new EnquiryAdapter(
                enquiry -> {
                    Intent intent = new Intent(this, EnquiryDetailActivity.class);
                    intent.putExtra(EnquiryDetailActivity.EXTRA_ENQUIRY_ID, enquiry.getId());
                    startActivity(intent);
                },
                this::deleteEnquiry,
                canDelete
        );

        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        recyclerView.setLayoutManager(layoutManager);
        recyclerView.setAdapter(adapter);
        WindowInsetsHelper.padBottomForNavigationBar(recyclerView);
        attachSwipeToDelete();
        recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                if (dy <= 0 || isLoading || !hasMorePages) {
                    return;
                }
                int visibleItemCount = layoutManager.getChildCount();
                int totalItemCount = layoutManager.getItemCount();
                int firstVisible = layoutManager.findFirstVisibleItemPosition();
                if ((visibleItemCount + firstVisible) >= totalItemCount - 3) {
                    loadEnquiries(currentPage + 1, false);
                }
            }
        });

        swipeRefresh.setOnRefreshListener(() -> {
            loadEnquiries(1, true);
            loadStats();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        ApiClient.setUnauthorizedListener(this);
        // Refresh every time the screen becomes visible so tapping a push notification
        // (or just switching back to the app) always shows the latest enquiries.
        loadEnquiries(1, true);
        loadStats();
        showProfile();
        refreshProfile();
        // Defensive re-tag: OneSignal.login() at sign-in time can race with the tag call
        // and silently drop it. Re-applying here on every resume is harmless (same value)
        // and guarantees the tag eventually sticks.
        OneSignal.getUser().addTag("role", "admin");
    }

    @Override
    protected void onPause() {
        super.onPause();
        ApiClient.setUnauthorizedListener(null);
    }

    @Override
    protected void onStop() {
        super.onStop();
        UndoBar.dismissCurrent();
    }

    /** Shows who is signed in and their role (email is blank until the profile has been fetched once). */
    private void showProfile() {
        SessionManager session = SessionManager.getInstance(this);
        String email = session.getUserEmail();
        String role = session.getUserRole();
        if (email == null || email.isEmpty()) {
            return;
        }

        TextView avatar = findViewById(R.id.profileAvatar);
        TextView emailText = findViewById(R.id.profileEmail);
        TextView roleText = findViewById(R.id.profileRole);

        avatar.setText(email.substring(0, 1).toUpperCase());
        emailText.setText(email);
        roleText.setText(RoleLabel.format(role));

        int background;
        int text;
        if ("super_admin".equals(role)) {
            background = Color.parseColor("#E8EAF6");
            text = Color.parseColor("#3949AB");
        } else if ("editor".equals(role)) {
            background = Color.parseColor("#E0F2F1");
            text = Color.parseColor("#00796B");
        } else {
            background = Color.parseColor("#ECEFF1");
            text = Color.parseColor("#546E7A");
        }
        roleText.setBackgroundTintList(ColorStateList.valueOf(background));
        roleText.setTextColor(text);

        findViewById(R.id.profileStrip).setVisibility(View.VISIBLE);
    }

    /** Sessions created before the email was stored (or a role change) are corrected from the server. */
    private void refreshProfile() {
        ApiClient.getApiService(this).getMe().enqueue(new Callback<ApiService.MeResponse>() {
            @Override
            public void onResponse(Call<ApiService.MeResponse> call, Response<ApiService.MeResponse> response) {
                if (!response.isSuccessful() || response.body() == null || response.body().getData() == null) {
                    return;
                }
                AdminProfile profile = response.body().getData();
                SessionManager.getInstance(EnquiryListActivity.this)
                        .saveProfile(profile.getName(), profile.getEmail(), profile.getRole());
                showProfile();
            }

            @Override
            public void onFailure(Call<ApiService.MeResponse> call, Throwable t) {
                // Keep showing whatever is already stored.
            }
        });
    }

    private void loadStats() {
        ApiClient.getApiService(this).getEnquiryStats().enqueue(new Callback<ApiService.EnquiryStatsResponse>() {
            @Override
            public void onResponse(Call<ApiService.EnquiryStatsResponse> call, Response<ApiService.EnquiryStatsResponse> response) {
                if (!response.isSuccessful() || response.body() == null || response.body().getData() == null) {
                    return;
                }
                EnquiryStats stats = response.body().getData();
                statPendingBookings.setText(String.valueOf(stats.getPendingBookings()));
                statCompletedBookings.setText(String.valueOf(stats.getCompletedBookings()));
                statPendingOther.setText(String.valueOf(stats.getPendingOther()));
            }

            @Override
            public void onFailure(Call<ApiService.EnquiryStatsResponse> call, Throwable t) {
                // Keep the previous numbers; the list itself reports connectivity problems.
            }
        });
    }

    private void loadEnquiries(int page, boolean isRefresh) {
        if (isRefresh) {
            loadGeneration++;
        }
        final int generation = loadGeneration;

        isLoading = true;
        if (isRefresh) {
            swipeRefresh.setRefreshing(true);
        }

        ApiService apiService = ApiClient.getApiService(this);
        apiService.getEnquiries(page, currentType).enqueue(new Callback<PaginatedResponse<Enquiry>>() {
            @Override
            public void onResponse(Call<PaginatedResponse<Enquiry>> call, Response<PaginatedResponse<Enquiry>> response) {
                if (generation != loadGeneration) {
                    return;
                }
                isLoading = false;
                swipeRefresh.setRefreshing(false);

                if (!response.isSuccessful() || response.body() == null) {
                    Toast.makeText(EnquiryListActivity.this, R.string.error_loading_enquiries, Toast.LENGTH_SHORT).show();
                    return;
                }

                PaginatedResponse<Enquiry> body = response.body();
                currentPage = body.getCurrentPage();
                hasMorePages = body.hasMorePages();

                if (isRefresh) {
                    adapter.setEnquiries(body.getData());
                } else {
                    adapter.appendEnquiries(body.getData());
                }

                emptyText.setVisibility(adapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(Call<PaginatedResponse<Enquiry>> call, Throwable t) {
                if (generation != loadGeneration) {
                    return;
                }
                isLoading = false;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(EnquiryListActivity.this, R.string.error_loading_enquiries, Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** Removes the row straight away, then tells the server; the undo bar offers 10 seconds to bring it back. */
    private void deleteEnquiry(Enquiry enquiry) {
        int index = adapter.removeEnquiry(enquiry.getId());
        if (index < 0) {
            return;
        }
        updateEmptyState();

        ApiClient.getApiService(this).deleteEnquiry(enquiry.getId()).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (!response.isSuccessful()) {
                    restoreRow(index, enquiry);
                    return;
                }
                loadStats();
                int message = enquiry.isBooking() ? R.string.booking_moved_to_trash : R.string.enquiry_moved_to_trash;
                UndoBar.show(EnquiryListActivity.this, getString(message), () -> undoDelete(enquiry, index));
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                restoreRow(index, enquiry);
            }
        });
    }

    /** The server did not accept the delete, so put the row back where it was. */
    private void restoreRow(int index, Enquiry enquiry) {
        adapter.insertEnquiry(index, enquiry);
        updateEmptyState();
        Toast.makeText(this, R.string.error_deleting_enquiry, Toast.LENGTH_SHORT).show();
    }

    private void undoDelete(Enquiry enquiry, int index) {
        ApiClient.getApiService(this).restoreEnquiry(enquiry.getId()).enqueue(new Callback<ApiService.EnquiryResponse>() {
            @Override
            public void onResponse(Call<ApiService.EnquiryResponse> call, Response<ApiService.EnquiryResponse> response) {
                if (!response.isSuccessful()) {
                    Toast.makeText(EnquiryListActivity.this, R.string.error_restoring, Toast.LENGTH_SHORT).show();
                    return;
                }
                boolean onThisTab = enquiry.isBooking() == TYPE_BOOKING.equals(currentType);
                if (onThisTab) {
                    adapter.insertEnquiry(index, enquiry);
                    recyclerView.smoothScrollToPosition(Math.min(index, Math.max(0, adapter.getItemCount() - 1)));
                }
                updateEmptyState();
                loadStats();
                Toast.makeText(EnquiryListActivity.this, R.string.restored, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(Call<ApiService.EnquiryResponse> call, Throwable t) {
                Toast.makeText(EnquiryListActivity.this, R.string.error_restoring, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void undoClear(String batch) {
        ApiClient.getApiService(this).restoreBatch(new ApiService.BatchRequest(batch)).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (!response.isSuccessful()) {
                    Toast.makeText(EnquiryListActivity.this, R.string.error_restoring, Toast.LENGTH_SHORT).show();
                    return;
                }
                loadEnquiries(1, true);
                loadStats();
                Toast.makeText(EnquiryListActivity.this, R.string.restored, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                Toast.makeText(EnquiryListActivity.this, R.string.error_restoring, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateEmptyState() {
        emptyText.setVisibility(adapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
    }

    /** Swiping a card away deletes it (with the same undo as the delete button). */
    private void attachSwipeToDelete() {
        Drawable trashIcon = ContextCompat.getDrawable(this, R.drawable.ic_delete);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(ContextCompat.getColor(this, R.color.colorError));
        float density = getResources().getDisplayMetrics().density;

        ItemTouchHelper.SimpleCallback callback = new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) {
            @Override
            public boolean onMove(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder from, @NonNull RecyclerView.ViewHolder to) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {
                int position = holder.getBindingAdapterPosition();
                if (position != RecyclerView.NO_POSITION) {
                    deleteEnquiry(adapter.getEnquiryAt(position));
                }
            }

            @Override
            public void onChildDraw(@NonNull Canvas canvas, @NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder holder,
                                    float dX, float dY, int actionState, boolean isCurrentlyActive) {
                View item = holder.itemView;
                if (dX != 0 && trashIcon != null) {
                    RectF background = new RectF(item.getLeft(), item.getTop() + 6 * density, item.getRight(), item.getBottom() - 6 * density);
                    paint.setAlpha((int) (255 * Math.min(1f, Math.abs(dX) / (item.getWidth() * 0.35f))));
                    canvas.drawRoundRect(background, 16 * density, 16 * density, paint);

                    int size = (int) (26 * density);
                    int margin = (int) (28 * density);
                    int top = item.getTop() + (item.getHeight() - size) / 2;
                    int left = dX > 0 ? item.getLeft() + margin : item.getRight() - margin - size;
                    trashIcon.setBounds(left, top, left + size, top + size);
                    trashIcon.draw(canvas);
                }
                super.onChildDraw(canvas, rv, holder, dX, dY, actionState, isCurrentlyActive);
            }
        };
        new ItemTouchHelper(callback).attachToRecyclerView(recyclerView);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_enquiry_list, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        boolean superAdmin = SessionManager.getInstance(this).isSuperAdmin();
        menu.findItem(R.id.action_trash).setVisible(superAdmin);
        menu.findItem(R.id.action_clear).setVisible(superAdmin);
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_trash) {
            startActivity(new Intent(this, TrashActivity.class));
            return true;
        }
        if (id == R.id.action_clear) {
            clearLauncher.launch(new Intent(this, ClearEnquiriesActivity.class));
            return true;
        }
        if (id == R.id.action_sound_settings) {
            startActivity(new Intent(this, SoundSettingsActivity.class));
            return true;
        }
        if (id == R.id.action_logout) {
            logout();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void logout() {
        ApiClient.getApiService(this).logout().enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                finishLogout();
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                finishLogout();
            }
        });
    }

    private void finishLogout() {
        SessionManager.getInstance(this).clearSession();
        OneSignal.logout();
        goToLogin();
    }

    private void goToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    public void onUnauthorized() {
        runOnUiThread(() -> {
            Toast.makeText(this, R.string.error_invalid_credentials, Toast.LENGTH_SHORT).show();
            goToLogin();
        });
    }
}
