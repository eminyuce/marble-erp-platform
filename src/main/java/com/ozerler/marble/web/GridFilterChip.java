package com.ozerler.marble.web;

/**
 * One removable filter shown above a data grid.
 */
public final class GridFilterChip {

    private final String label;
    private final String value;
    private final String removeUrl;

    public GridFilterChip(String label, String value, String removeUrl) {
        if (label == null) {
            this.label = "";
        } else {
            this.label = label;
        }
        if (value == null) {
            this.value = "";
        } else {
            this.value = value;
        }
        if (removeUrl == null) {
            this.removeUrl = "";
        } else {
            this.removeUrl = removeUrl;
        }
    }

    public String getLabel() {
        return label;
    }

    public String getValue() {
        return value;
    }

    public String getRemoveUrl() {
        return removeUrl;
    }
}
