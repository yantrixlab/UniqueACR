package com.uniqueacr.admin.model;

/** One row of the "clear by service type" list: how many live enquiries have this service type. */
public class ServiceTypeCount {

    /** Sent back to the server as-is ("__none__" means enquiries without a service type). */
    private String value;
    private String label;
    private int count;

    public String getValue() {
        return value;
    }

    public String getLabel() {
        return label;
    }

    public int getCount() {
        return count;
    }
}
