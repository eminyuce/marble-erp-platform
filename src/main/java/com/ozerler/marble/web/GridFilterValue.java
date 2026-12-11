package com.ozerler.marble.web;

/**
 * One distinct value shown in the header-filter list.
 */
public final class GridFilterValue {

    private final String value;
    private final String label;
    private final long count;

    public GridFilterValue(String value, String label) {
        this(value, label, 0L);
    }

    public GridFilterValue(String value, String label, long count) {
        if (value == null) {
            this.value = "";
        } else {
            this.value = value;
        }
        if (label == null || label.isBlank()) {
            this.label = this.value;
        } else {
            this.label = label;
        }
        if (count < 0L) {
            this.count = 0L;
        } else {
            this.count = count;
        }
    }

    public String getValue() {
        return value;
    }

    public String getLabel() {
        return label;
    }

    public long getCount() {
        return count;
    }
}
