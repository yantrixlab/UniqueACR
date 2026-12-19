package com.uniqueacr.admin.model;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public class ServiceTypes {

    /** Service types of the website booking form; used for per-type alert sounds. */
    @SerializedName("booking_types")
    private List<String> bookingTypes;

    /** Super admins only. */
    private List<ServiceTypeCount> breakdown;

    private int total;

    public List<String> getBookingTypes() {
        return bookingTypes;
    }

    public List<ServiceTypeCount> getBreakdown() {
        return breakdown;
    }

    public int getTotal() {
        return total;
    }
}
