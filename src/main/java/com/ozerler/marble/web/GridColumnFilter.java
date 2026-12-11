package com.ozerler.marble.web;

import java.util.ArrayList;
import java.util.List;

/**
 * One active header filter: a whitelisted column key, an operator, and the user value(s).
 */
public final class GridColumnFilter {

    private final String key;
    private final GridFilterOperator operator;
    private final String value;
    private final String toValue;
    private final List<String> values;

    public GridColumnFilter(String key, GridFilterOperator operator, String value) {
        this(key, operator, value, "");
    }

    public GridColumnFilter(String key, GridFilterOperator operator, String value, String toValue) {
        if (key == null) {
            this.key = "";
        } else {
            this.key = key;
        }
        if (operator == null) {
            this.operator = GridFilterOperator.CONTAINS;
        } else {
            this.operator = operator;
        }
        if (value == null) {
            this.value = "";
        } else {
            this.value = value;
        }
        if (toValue == null) {
            this.toValue = "";
        } else {
            this.toValue = toValue;
        }
        if (this.value.isBlank()) {
            this.values = List.of();
        } else {
            this.values = List.of(this.value);
        }
    }

    public GridColumnFilter(String key, GridFilterOperator operator, List<String> values) {
        if (key == null) {
            this.key = "";
        } else {
            this.key = key;
        }
        if (operator == null) {
            this.operator = GridFilterOperator.ONE_OF;
        } else {
            this.operator = operator;
        }
        List<String> cleaned = new ArrayList<>();
        if (values != null) {
            for (String item : values) {
                if (item != null && !item.isBlank() && !cleaned.contains(item)) {
                    cleaned.add(item);
                }
            }
        }
        this.values = List.copyOf(cleaned);
        if (this.values.isEmpty()) {
            this.value = "";
        } else {
            this.value = this.values.get(0);
        }
        this.toValue = "";
    }

    public String getKey() {
        return key;
    }

    public GridFilterOperator getOperator() {
        return operator;
    }

    public String getValue() {
        return value;
    }

    public String getToValue() {
        return toValue;
    }

    public List<String> getValues() {
        return values;
    }

    public boolean isActive() {
        if (key.isBlank()) {
            return false;
        }
        if (operator == GridFilterOperator.BETWEEN) {
            return !value.isBlank() && !toValue.isBlank();
        }
        if (operator == GridFilterOperator.ONE_OF) {
            return !values.isEmpty();
        }
        return !value.isBlank();
    }
}
