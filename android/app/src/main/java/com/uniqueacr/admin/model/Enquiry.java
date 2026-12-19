package com.uniqueacr.admin.model;

import com.google.gson.annotations.SerializedName;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class Enquiry {

    private long id;
    private String name;
    private String phone;
    private String email;
    private String message;

    @SerializedName("source_type")
    private String sourceType;

    @SerializedName("source_id")
    private Long sourceId;

    @SerializedName("preferred_date")
    private String preferredDate;

    @SerializedName("preferred_time")
    private String preferredTime;

    @SerializedName("requested_service")
    private String requestedService;

    /** Present only for super admins viewing a service booking; null for everyone else. */
    @SerializedName("seen_count")
    private Integer seenCount;

    @SerializedName("seen_by")
    private List<EnquiryViewer> seenBy;

    @SerializedName("service_type")
    private String serviceType;

    @SerializedName("deleted_at")
    private String deletedAt;

    @SerializedName("deleted_by_email")
    private String deletedByEmail;

    private String status;

    @SerializedName("created_at")
    private String createdAt;

    @SerializedName("updated_at")
    private String updatedAt;

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public String getMessage() {
        return message;
    }

    public String getSourceType() {
        return sourceType;
    }

    public Long getSourceId() {
        return sourceId;
    }

    public Integer getSeenCount() {
        return seenCount;
    }

    public List<EnquiryViewer> getSeenBy() {
        return seenBy;
    }

    public String getPreferredDate() {
        return preferredDate;
    }

    public String getPreferredTime() {
        return preferredTime;
    }

    /** Name of the service the customer chose; null for general enquiries. */
    public String getRequestedService() {
        return (requestedService == null || requestedService.isEmpty()) ? null : requestedService;
    }

    /** e.g. "Fri, 23 Oct 2026 · 11 AM – 1 PM"; null when the enquiry has no booked visit. */
    public String getVisitSummary() {
        if (preferredDate == null || preferredDate.isEmpty()) {
            return null;
        }

        String date = preferredDate;
        try {
            Date parsed = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(preferredDate);
            if (parsed != null) {
                date = new SimpleDateFormat("EEE, dd MMM yyyy", Locale.US).format(parsed);
            }
        } catch (ParseException ignored) {
            // fall back to the raw value
        }

        return (preferredTime == null || preferredTime.isEmpty()) ? date : date + " · " + preferredTime;
    }

    public boolean isBooking() {
        return "service_booking".equals(sourceType);
    }

    /** What the customer picked as the kind of work (Repair, AMC, …); null when not recorded. */
    public String getServiceType() {
        return (serviceType == null || serviceType.isEmpty()) ? null : serviceType;
    }

    public String getDeletedAt() {
        return deletedAt;
    }

    public String getDeletedByEmail() {
        return deletedByEmail;
    }

    public String getStatus() {
        return status;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }
}
