package com.uniqueacr.admin.ui.trash;

import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.uniqueacr.admin.R;
import com.uniqueacr.admin.model.Enquiry;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class TrashAdapter extends RecyclerView.Adapter<TrashAdapter.TrashViewHolder> {

    public interface Listener {
        void onItemClick(Enquiry enquiry);

        void onItemLongClick(Enquiry enquiry);
    }

    private static final Object SELECTION_CHANGED = new Object();

    private final List<Enquiry> items = new ArrayList<>();
    private final Set<Long> selected = new LinkedHashSet<>();
    private final Listener listener;
    private boolean selectionMode;

    public TrashAdapter(Listener listener) {
        this.listener = listener;
    }

    public void setItems(List<Enquiry> newItems) {
        items.clear();
        items.addAll(newItems);
        selected.retainAll(idsOf(items));
        notifyDataSetChanged();
    }

    public void append(List<Enquiry> more) {
        int start = items.size();
        items.addAll(more);
        notifyItemRangeInserted(start, more.size());
    }

    public void removeAll(Collection<Long> ids) {
        for (int i = items.size() - 1; i >= 0; i--) {
            if (ids.contains(items.get(i).getId())) {
                items.remove(i);
                notifyItemRemoved(i);
            }
        }
        selected.removeAll(ids);
    }

    public boolean isSelectionMode() {
        return selectionMode;
    }

    public int getSelectedCount() {
        return selected.size();
    }

    public List<Long> getSelectedIds() {
        return new ArrayList<>(selected);
    }

    public void startSelection(Enquiry first) {
        selectionMode = true;
        selected.add(first.getId());
        notifyItemRangeChanged(0, items.size(), SELECTION_CHANGED);
    }

    public void toggle(Enquiry enquiry) {
        if (!selected.remove(enquiry.getId())) {
            selected.add(enquiry.getId());
        }
        notifyItemRangeChanged(0, items.size(), SELECTION_CHANGED);
    }

    /** Selects everything loaded, or clears the selection if everything is already selected. */
    public void toggleSelectAll() {
        selectionMode = true;
        if (selected.size() == items.size()) {
            selected.clear();
        } else {
            selected.addAll(idsOf(items));
        }
        notifyItemRangeChanged(0, items.size(), SELECTION_CHANGED);
    }

    public void clearSelection() {
        selectionMode = false;
        selected.clear();
        notifyItemRangeChanged(0, items.size(), SELECTION_CHANGED);
    }

    private static List<Long> idsOf(List<Enquiry> list) {
        List<Long> ids = new ArrayList<>();
        for (Enquiry enquiry : list) {
            ids.add(enquiry.getId());
        }
        return ids;
    }

    @NonNull
    @Override
    public TrashViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new TrashViewHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_trash, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull TrashViewHolder holder, int position) {
        holder.bind(items.get(position), listener, selectionMode, selected.contains(items.get(position).getId()), false);
    }

    @Override
    public void onBindViewHolder(@NonNull TrashViewHolder holder, int position, @NonNull List<Object> payloads) {
        if (payloads.contains(SELECTION_CHANGED)) {
            holder.bind(items.get(position), listener, selectionMode, selected.contains(items.get(position).getId()), true);
        } else {
            super.onBindViewHolder(holder, position, payloads);
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class TrashViewHolder extends RecyclerView.ViewHolder {

        private final MaterialCardView card;
        private final ImageView indicator;
        private final TextView name;
        private final TextView type;
        private final TextView phone;
        private final TextView message;
        private final TextView removed;

        TrashViewHolder(@NonNull View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.trashCard);
            indicator = itemView.findViewById(R.id.selectIndicator);
            name = itemView.findViewById(R.id.trashName);
            type = itemView.findViewById(R.id.trashType);
            phone = itemView.findViewById(R.id.trashPhone);
            message = itemView.findViewById(R.id.trashMessage);
            removed = itemView.findViewById(R.id.trashRemoved);
        }

        void bind(Enquiry enquiry, Listener listener, boolean selectionMode, boolean isSelected, boolean animate) {
            name.setText(enquiry.getName());
            phone.setText(enquiry.getPhone());
            message.setText(enquiry.getMessage());

            String serviceType = enquiry.getServiceType();
            type.setText(serviceType);
            type.setVisibility(serviceType == null ? View.GONE : View.VISIBLE);

            String who = enquiry.getDeletedByEmail() != null
                    ? enquiry.getDeletedByEmail()
                    : itemView.getContext().getString(R.string.deleted_by_unknown);
            removed.setText(itemView.getContext().getString(R.string.deleted_by_line, who, relativeTime(enquiry.getDeletedAt())));

            // Selected cards get a blue outline and a soft blue fill.
            card.setStrokeWidth(isSelected ? (int) (2 * itemView.getResources().getDisplayMetrics().density) : 0);
            card.setCardBackgroundColor(itemView.getContext().getColor(isSelected ? R.color.selected_soft : R.color.colorBackground));

            indicator.setBackgroundResource(isSelected ? R.drawable.bg_select_filled : R.drawable.bg_select_ring);
            indicator.setImageAlpha(isSelected ? 255 : 0);
            if (selectionMode) {
                if (indicator.getVisibility() != View.VISIBLE) {
                    indicator.setVisibility(View.VISIBLE);
                    if (animate) {
                        indicator.setScaleX(0f);
                        indicator.setScaleY(0f);
                        indicator.animate().scaleX(1f).scaleY(1f).setDuration(240)
                                .setInterpolator(new OvershootInterpolator(2f)).start();
                    }
                } else if (animate && isSelected) {
                    indicator.setScaleX(0.6f);
                    indicator.setScaleY(0.6f);
                    indicator.animate().scaleX(1f).scaleY(1f).setDuration(200)
                            .setInterpolator(new OvershootInterpolator(2.5f)).start();
                }
            } else {
                indicator.setVisibility(View.GONE);
            }

            itemView.setOnClickListener(v -> listener.onItemClick(enquiry));
            itemView.setOnLongClickListener(v -> {
                listener.onItemLongClick(enquiry);
                return true;
            });
        }

        private String relativeTime(String iso) {
            if (iso == null) {
                return "";
            }
            try {
                long millis = Instant.parse(iso).toEpochMilli();
                return DateUtils.getRelativeTimeSpanString(millis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString();
            } catch (RuntimeException e) {
                return iso;
            }
        }
    }
}
