package com.uniqueacr.admin.ui.enquiries;

import android.view.LayoutInflater;
import android.view.animation.DecelerateInterpolator;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.uniqueacr.admin.R;
import com.uniqueacr.admin.model.Enquiry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class EnquiryAdapter extends RecyclerView.Adapter<EnquiryAdapter.EnquiryViewHolder> {

    public interface OnEnquiryClickListener {
        void onEnquiryClick(Enquiry enquiry);
    }

    public interface OnEnquiryDeleteListener {
        void onEnquiryDeleteClick(Enquiry enquiry);
    }

    private final List<Enquiry> enquiries = new ArrayList<>();
    private final OnEnquiryClickListener listener;
    private final OnEnquiryDeleteListener deleteListener;
    private final boolean canDelete;

    public EnquiryAdapter(OnEnquiryClickListener listener, OnEnquiryDeleteListener deleteListener, boolean canDelete) {
        this.listener = listener;
        this.deleteListener = deleteListener;
        this.canDelete = canDelete;
    }

    // Rows fade and slide in only on a fresh load; refreshing a list that is already on screen stays still.
    private int lastAnimatedPosition = -1;

    public void setEnquiries(List<Enquiry> newEnquiries) {
        lastAnimatedPosition = enquiries.isEmpty() ? -1 : Integer.MAX_VALUE;
        enquiries.clear();
        enquiries.addAll(newEnquiries);
        notifyDataSetChanged();
    }

    public void appendEnquiries(List<Enquiry> more) {
        int start = enquiries.size();
        enquiries.addAll(more);
        notifyItemRangeInserted(start, more.size());
    }

    /** Removes the row and returns where it was (-1 if it was not in the list). */
    public int removeEnquiry(long enquiryId) {
        for (int i = 0; i < enquiries.size(); i++) {
            if (enquiries.get(i).getId() == enquiryId) {
                enquiries.remove(i);
                notifyItemRemoved(i);
                return i;
            }
        }
        return -1;
    }

    /** Puts a row back (undo, or a delete that failed) at its old position. */
    public void insertEnquiry(int position, Enquiry enquiry) {
        int index = Math.max(0, Math.min(position, enquiries.size()));
        enquiries.add(index, enquiry);
        notifyItemInserted(index);
    }

    public Enquiry getEnquiryAt(int position) {
        return enquiries.get(position);
    }

    @NonNull
    @Override
    public EnquiryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_enquiry, parent, false);
        return new EnquiryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull EnquiryViewHolder holder, int position) {
        holder.bind(enquiries.get(position), listener, deleteListener, canDelete);
        if (position > lastAnimatedPosition) {
            lastAnimatedPosition = position;
            View card = holder.itemView;
            card.setAlpha(0f);
            card.setTranslationY(48f);
            card.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(Math.min(position, 8) * 45L)
                    .setDuration(320)
                    .setInterpolator(new DecelerateInterpolator(1.5f))
                    .start();
        } else {
            holder.itemView.setAlpha(1f);
            holder.itemView.setTranslationY(0f);
        }
    }

    @Override
    public int getItemCount() {
        return enquiries.size();
    }

    static class EnquiryViewHolder extends RecyclerView.ViewHolder {

        private final TextView nameText;
        private final TextView statusText;
        private final TextView phoneText;
        private final TextView serviceText;
        private final TextView visitText;
        private final TextView messageText;
        private final TextView dateText;
        private final TextView seenText;
        private final ImageButton deleteButton;

        EnquiryViewHolder(@NonNull View itemView) {
            super(itemView);
            nameText = itemView.findViewById(R.id.nameText);
            statusText = itemView.findViewById(R.id.statusText);
            phoneText = itemView.findViewById(R.id.phoneText);
            serviceText = itemView.findViewById(R.id.serviceText);
            visitText = itemView.findViewById(R.id.visitText);
            messageText = itemView.findViewById(R.id.messageText);
            dateText = itemView.findViewById(R.id.dateText);
            seenText = itemView.findViewById(R.id.seenText);
            deleteButton = itemView.findViewById(R.id.deleteButton);
        }

        void bind(Enquiry enquiry, OnEnquiryClickListener listener, OnEnquiryDeleteListener deleteListener, boolean canDelete) {
            nameText.setText(enquiry.getName());
            phoneText.setText(enquiry.getPhone());
            String service = enquiry.getRequestedService();
            String type = enquiry.getServiceType();
            String serviceLine = service == null ? type : (type == null ? service : service + " · " + type);
            serviceText.setText(serviceLine);
            serviceText.setVisibility(serviceLine == null ? View.GONE : View.VISIBLE);
            String visit = enquiry.getVisitSummary();
            visitText.setText(visit);
            visitText.setVisibility(visit == null ? View.GONE : View.VISIBLE);
            messageText.setText(enquiry.getMessage());
            dateText.setText(enquiry.getCreatedAt());

            Integer seen = enquiry.getSeenCount();
            boolean showSeen = seen != null && "service_booking".equals(enquiry.getSourceType());
            seenText.setVisibility(showSeen ? View.VISIBLE : View.GONE);
            if (showSeen) {
                seenText.setText(itemView.getContext().getString(R.string.seen_count, seen));
            }

            String status = enquiry.getStatus() == null ? "" : enquiry.getStatus();
            statusText.setText(status.toUpperCase(Locale.US));
            statusText.setTextColor(EnquiryStatusColors.forStatus(itemView.getContext(), status));

            itemView.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onEnquiryClick(enquiry);
                }
            });

            deleteButton.setVisibility(canDelete ? View.VISIBLE : View.GONE);
            deleteButton.setOnClickListener(v -> {
                if (deleteListener != null) {
                    deleteListener.onEnquiryDeleteClick(enquiry);
                }
            });
        }
    }
}
