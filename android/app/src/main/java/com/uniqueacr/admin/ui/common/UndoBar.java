package com.uniqueacr.admin.ui.common;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.AccelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.uniqueacr.admin.R;

/**
 * A dark card that slides up from the bottom with a 10 second countdown (number plus a thin bar that
 * drains) and an UNDO button. Only one is shown at a time; showing another replaces it.
 *
 * The countdown is driven by the clock rather than by a ValueAnimator, so it still lasts a full
 * 10 seconds when the device has animations switched off.
 */
public final class UndoBar {

    public static final long DURATION_MS = 10_000L;

    private static UndoBar current;

    private final ViewGroup host;
    private final View bar;
    private final View progress;
    private final TextView countdown;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final long startedAt = SystemClock.elapsedRealtime();
    private boolean dismissed;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (dismissed) {
                return;
            }
            long elapsed = SystemClock.elapsedRealtime() - startedAt;
            if (elapsed >= DURATION_MS) {
                dismiss();
                return;
            }
            float remaining = 1f - (elapsed / (float) DURATION_MS);
            progress.setScaleX(remaining);
            countdown.setText(String.valueOf((int) Math.ceil(remaining * (DURATION_MS / 1000f))));
            bar.postOnAnimation(this);
        }
    };

    private UndoBar(ViewGroup host, View bar) {
        this.host = host;
        this.bar = bar;
        this.progress = bar.findViewById(R.id.undoProgress);
        this.countdown = bar.findViewById(R.id.undoCountdown);
    }

    /** Shows the bar; {@code onUndo} runs if the user taps UNDO before the countdown ends. */
    public static void show(@NonNull Activity activity, @NonNull CharSequence message, @NonNull Runnable onUndo) {
        dismissCurrent();

        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null) {
            return;
        }

        float density = activity.getResources().getDisplayMetrics().density;
        View bar = LayoutInflater.from(activity).inflate(R.layout.view_undo_bar, content, false);
        ((TextView) bar.findViewById(R.id.undoMessage)).setText(message);

        int sideMargin = (int) (12 * density);
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(content);
        final int bottomMargin = (int) (16 * density)
                + (insets == null ? 0 : insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom);

        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) bar.getLayoutParams();
        params.setMargins(sideMargin, 0, sideMargin, bottomMargin);
        bar.setLayoutParams(params);

        UndoBar undoBar = new UndoBar(content, bar);
        current = undoBar;

        bar.findViewById(R.id.undoButton).setOnClickListener(v -> {
            if (undoBar.dismissed) {
                return;
            }
            undoBar.dismiss();
            onUndo.run();
        });

        content.addView(bar);
        bar.setAlpha(0f);
        bar.post(() -> {
            if (undoBar.dismissed) {
                return;
            }
            bar.setTranslationY(bar.getHeight() + bottomMargin);
            bar.animate()
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(320)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .start();
            bar.postOnAnimation(undoBar.tick);
        });
    }

    /** Removes the bar (if any) without waiting for the countdown. */
    public static void dismissCurrent() {
        if (current != null) {
            current.dismiss();
        }
    }

    private void dismiss() {
        if (dismissed) {
            return;
        }
        dismissed = true;
        handler.removeCallbacksAndMessages(null);
        if (current == this) {
            current = null;
        }

        if (!bar.isAttachedToWindow()) {
            host.removeView(bar);
            return;
        }
        bar.animate()
                .translationY(bar.getHeight())
                .alpha(0f)
                .setDuration(220)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> host.removeView(bar))
                .start();
    }
}
