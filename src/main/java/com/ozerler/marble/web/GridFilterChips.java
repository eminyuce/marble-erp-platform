package com.ozerler.marble.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.ozerler.marble.util.TurkishNumbers;

/**
 * Human text for one active column filter, used on the removable chips above a data grid.
 */
public final class GridFilterChips {

    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu");
    private static final int SHOWN_VALUES = 3;

    private GridFilterChips() {
    }

    public static String text(String tableId, String key, String operatorCode, String value, String toValue,
                              List<String> values) {
        GridFilterKind kind = GridFilterCatalog.kind(tableId, key);
        GridFilterOperator operator = GridFilterOperator.parse(operatorCode, kind);
        if (kind == GridFilterKind.DATE) {
            return dateText(operator, value, toValue);
        }
        if (kind == GridFilterKind.NUMBER) {
            return numberText(operator, value, toValue);
        }
        return textValue(tableId, key, operator, value, values);
    }

    private static String textValue(String tableId, String key, GridFilterOperator operator, String value,
                                    List<String> values) {
        if (operator == GridFilterOperator.ONE_OF) {
            return join(labels(tableId, key, values));
        }
        if (operator == GridFilterOperator.EQUALS) {
            return GridFilterLabels.label(tableId, key, value);
        }
        if (operator == GridFilterOperator.STARTS_WITH) {
            return "İle Başlar " + value;
        }
        if (operator == GridFilterOperator.NOT_CONTAINS) {
            return "İçermez " + value;
        }
        return "İçerir " + value;
    }

    private static List<String> labels(String tableId, String key, List<String> values) {
        List<String> labels = new ArrayList<>();
        if (values == null) {
            return labels;
        }
        for (String item : values) {
            if (item != null && !item.isBlank()) {
                labels.add(GridFilterLabels.label(tableId, key, item));
            }
        }
        return labels;
    }

    private static String join(List<String> labels) {
        if (labels.isEmpty()) {
            return "";
        }
        if (labels.size() <= SHOWN_VALUES) {
            return String.join(", ", labels);
        }
        int extra = labels.size() - SHOWN_VALUES;
        return String.join(", ", labels.subList(0, SHOWN_VALUES)) + " +" + TurkishNumbers.integer(extra);
    }

    private static String dateText(GridFilterOperator operator, String value, String toValue) {
        String from = formatDate(value);
        if (operator == GridFilterOperator.BETWEEN) {
            return from + " – " + formatDate(toValue);
        }
        if (operator == GridFilterOperator.BEFORE) {
            return "Önce " + from;
        }
        if (operator == GridFilterOperator.AFTER) {
            return "Sonra " + from;
        }
        return from;
    }

    private static String numberText(GridFilterOperator operator, String value, String toValue) {
        String from = formatNumber(value);
        if (operator == GridFilterOperator.BETWEEN) {
            return from + " – " + formatNumber(toValue);
        }
        return from;
    }

    private static String formatDate(String raw) {
        LocalDate date = GridFilterTypes.parseDate(raw);
        if (date == null) {
            if (raw == null) {
                return "";
            }
            return raw;
        }
        return DISPLAY_DATE.format(date);
    }

    private static String formatNumber(String raw) {
        BigDecimal number = GridFilterTypes.parseNumber(raw);
        if (number == null) {
            if (raw == null) {
                return "";
            }
            return raw;
        }
        return TurkishNumbers.quantity(number);
    }
}
