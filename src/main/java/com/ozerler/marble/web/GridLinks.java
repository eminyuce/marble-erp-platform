package com.ozerler.marble.web;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import jakarta.servlet.http.HttpServletRequest;

import com.ozerler.marble.util.TurkishNumbers;

/**
 * Rewrites page, size, sort, and an existing filter while keeping the other query parameters.
 */
public final class GridLinks {

    private final HttpServletRequest request;
    private final String path;
    private final Map<String, String[]> parameters;

    public GridLinks(HttpServletRequest request) {
        this.request = request;
        this.path = request.getRequestURI();
        this.parameters = request.getParameterMap();
    }

    public String getPath() {
        return path;
    }

    public String page(int page) {
        return url(query().put("page", Integer.toString(Math.max(1, page))));
    }

    public String size(int size) {
        return url(query().put("size", Integer.toString(size)).put("page", "1"));
    }

    public String sort(String field) {
        String next;
        if (field.equals(first("sort")) && "asc".equalsIgnoreCase(first("dir"))) {
            next = "desc";
        } else {
            next = "asc";
        }
        return url(query().put("sort", field).put("dir", next).put("page", "1"));
    }

    public String indicator(String field) {
        if (!field.equals(first("sort"))) {
            return "↕";
        }
        if ("asc".equalsIgnoreCase(first("dir"))) {
            return "↑";
        }
        return "↓";
    }

    public String with(String name, String value) {
        Query query = query().put("page", "1");
        if (value == null || value.isBlank()) {
            return url(query.remove(name));
        }
        return url(query.put(name, value));
    }


    public boolean filtered(String key) {
        if (!selectedValues(key).isEmpty()) {
            return true;
        }
        return !first(GridColumnFilters.TO_PREFIX + key).isBlank();
    }

    public boolean hasColumnFilters() {
        for (String name : parameters.keySet()) {
            if (GridColumnFilters.isFilterParameter(name) && !first(name).isBlank()) {
                return true;
            }
        }
        return false;
    }

    public String operator(String key) {
        return operator(key, GridFilterKind.TEXT.getCode());
    }

    public String operator(String key, String kind) {
        String current = first(GridColumnFilters.OPERATOR_PREFIX + key);
        return GridFilterOperator.parse(current, GridFilterKind.parse(kind)).getCode();
    }

    public String value(String key) {
        List<String> values = selectedValues(key);
        if (values.isEmpty()) {
            return "";
        }
        return values.get(0);
    }

    public List<String> selectedValues(String key) {
        String[] values = parameters.get(GridColumnFilters.VALUE_PREFIX + key);
        if (values == null || values.length == 0) {
            return List.of();
        }
        List<String> selected = new ArrayList<>();
        for (String item : values) {
            if (item != null && !item.isBlank() && !selected.contains(item)) {
                selected.add(item);
            }
        }
        return List.copyOf(selected);
    }

    public String valuesJson(String key) {
        StringBuilder builder = new StringBuilder("[");
        List<String> values = selectedValues(key);
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) {
                builder.append(',');
            }
            builder.append('"').append(jsonEscape(values.get(index))).append('"');
        }
        builder.append(']');
        return builder.toString();
    }

    public String searchMode(String key, String kind) {
        GridFilterKind parsed = GridFilterKind.parse(kind);
        String current = first(GridColumnFilters.OPERATOR_PREFIX + key);
        if (current.isBlank()) {
            return parsed.defaultOperator().getCode();
        }
        GridFilterOperator operator = GridFilterOperator.parse(current, parsed);
        if (operator == GridFilterOperator.ONE_OF || !parsed.operators().contains(operator)) {
            return parsed.defaultOperator().getCode();
        }
        return operator.getCode();
    }

    public String matchCountLabel(long total) {
        return TurkishNumbers.integer(Math.max(0L, total)) + " kayıt";
    }

    public List<GridFilterChip> activeChips(String tableId, List<GridColumn> columns) {
        List<GridFilterChip> chips = new ArrayList<>();
        String search = first("search");
        if (!search.isBlank()) {
            chips.add(new GridFilterChip("Arama", search, with("search", "")));
        }
        if (columns == null) {
            return List.copyOf(chips);
        }
        for (GridColumn column : columns) {
            if (column == null) {
                continue;
            }
            if (column.isHeaderFilter() && filtered(column.getKey())) {
                chips.add(headerChip(tableId, column));
            }
            if (column.isFiltered() && !first(column.getFilterParam()).isBlank()) {
                chips.add(choiceChip(column));
            }
        }
        return List.copyOf(chips);
    }

    public String clearActiveFilters(List<GridColumn> columns) {
        Query next = query();
        for (String name : List.copyOf(parameters.keySet())) {
            if (GridColumnFilters.isFilterParameter(name) || "search".equals(name)) {
                next = next.remove(name);
            }
        }
        if (columns != null) {
            for (GridColumn column : columns) {
                if (column != null && column.isFiltered()) {
                    next = next.remove(column.getFilterParam());
                }
            }
        }
        return url(next.put("page", "1"));
    }

    public String toValue(String key) {
        return first(GridColumnFilters.TO_PREFIX + key);
    }

    public String clearFilter(String key) {
        return url(query()
                .remove(GridColumnFilters.VALUE_PREFIX + key)
                .remove(GridColumnFilters.OPERATOR_PREFIX + key)
                .remove(GridColumnFilters.TO_PREFIX + key)
                .put("page", "1"));
    }

    public String clearFilters() {
        Query next = query();
        for (String name : List.copyOf(parameters.keySet())) {
            if (GridColumnFilters.isFilterParameter(name)) {
                next = next.remove(name);
            }
        }
        return url(next.put("page", "1"));
    }

    public List<String> getFilterMessages() {
        if (request == null) {
            return List.of();
        }
        Object value = request.getAttribute(GridColumnFilters.MESSAGES_ATTRIBUTE);
        if (!(value instanceof List<?> items)) {
            return List.of();
        }
        List<String> messages = new ArrayList<>();
        for (Object item : items) {
            if (item != null) {
                messages.add(item.toString());
            }
        }
        return List.copyOf(messages);
    }

    public String filterValues(String tableId, String columnKey) {
        StringBuilder builder = new StringBuilder("/grid-filter-values?grid=");
        builder.append(encode(tableId));
        builder.append("&column=");
        builder.append(encode(columnKey));
        String valueName = GridColumnFilters.VALUE_PREFIX + columnKey;
        String operatorName = GridColumnFilters.OPERATOR_PREFIX + columnKey;
        String toName = GridColumnFilters.TO_PREFIX + columnKey;
        for (Map.Entry<String, String[]> entry : parameters.entrySet()) {
            String name = entry.getKey();
            if (!GridColumnFilters.isFilterParameter(name) || valueName.equals(name)
                    || operatorName.equals(name) || toName.equals(name)) {
                continue;
            }
            String[] current = entry.getValue();
            if (current == null) {
                continue;
            }
            for (String item : current) {
                if (item == null || item.isBlank()) {
                    continue;
                }
                builder.append('&');
                builder.append(encode(name));
                builder.append('=');
                builder.append(encode(item));
            }
        }
        return builder.toString();
    }

    public List<GridParameter> hiddenParameters(String columnKey) {
        List<GridParameter> hidden = new ArrayList<>();
        String valueName = GridColumnFilters.VALUE_PREFIX + columnKey;
        String operatorName = GridColumnFilters.OPERATOR_PREFIX + columnKey;
        String toName = GridColumnFilters.TO_PREFIX + columnKey;
        Query current = query();
        for (int index = 0; index < current.names.size(); index++) {
            String name = current.names.get(index);
            if ("page".equals(name) || name.equals(valueName) || name.equals(operatorName)
                    || name.equals(toName)) {
                continue;
            }
            hidden.add(new GridParameter(name, current.values.get(index)));
        }
        return List.copyOf(hidden);
    }

    public static final class GridParameter {
        private final String name;
        private final String value;

        public GridParameter(String name, String value) {
            this.name = name;
            this.value = value;
        }

        public String getName() {
            return name;
        }

        public String getValue() {
            return value;
        }
    }

    private GridFilterChip headerChip(String tableId, GridColumn column) {
        String text = GridFilterChips.text(
                tableId,
                column.getKey(),
                operator(column.getKey(), column.getFilterKind()),
                value(column.getKey()),
                toValue(column.getKey()),
                selectedValues(column.getKey()));
        return new GridFilterChip(column.getLabel(), text, clearFilter(column.getKey()));
    }

    private GridFilterChip choiceChip(GridColumn column) {
        String current = first(column.getFilterParam());
        String label = current;
        for (GridColumn.FilterChoice choice : column.getFilters()) {
            if (current.equals(choice.getValue()) && !choice.getLabel().isBlank()) {
                label = choice.getLabel();
                break;
            }
        }
        return new GridFilterChip(column.getLabel(), label, with(column.getFilterParam(), ""));
    }

    private static String jsonEscape(String value) {
        StringBuilder builder = new StringBuilder(value.length() + 8);
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character == '\\' || character == '"') {
                builder.append('\\').append(character);
            } else if (character == '\n') {
                builder.append("\\n");
            } else if (character == '\r') {
                builder.append("\\r");
            } else if (character < ' ') {
                builder.append(String.format("\\u%04x", (int) character));
            } else {
                builder.append(character);
            }
        }
        return builder.toString();
    }

    private String first(String name) {
        String[] values = parameters.get(name);
        if (values == null || values.length == 0 || values[0] == null) {
            return "";
        }
        return values[0];
    }

    private Query query() {
        List<String> names = new ArrayList<>();
        List<String> values = new ArrayList<>();
        for (Map.Entry<String, String[]> entry : parameters.entrySet()) {
            String[] current = entry.getValue();
            if (current == null) {
                continue;
            }
            for (String item : current) {
                names.add(entry.getKey());
                values.add(Objects.requireNonNullElse(item, ""));
            }
        }
        return new Query(names, values);
    }

    private String url(Query query) {
        if (query.names.isEmpty()) {
            return path;
        }
        StringBuilder builder = new StringBuilder(path);
        builder.append('?');
        for (int index = 0; index < query.names.size(); index++) {
            if (index > 0) {
                builder.append('&');
            }
            builder.append(encode(query.names.get(index)));
            builder.append('=');
            builder.append(encode(query.values.get(index)));
        }
        return builder.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(Objects.requireNonNullElse(value, ""), StandardCharsets.UTF_8);
    }

    private static final class Query {
        private final List<String> names;
        private final List<String> values;

        private Query(List<String> names, List<String> values) {
            this.names = names;
            this.values = values;
        }

        private Query put(String name, String value) {
            List<String> nextNames = new ArrayList<>();
            List<String> nextValues = new ArrayList<>();
            for (int index = 0; index < names.size(); index++) {
                if (!names.get(index).equals(name)) {
                    nextNames.add(names.get(index));
                    nextValues.add(values.get(index));
                }
            }
            nextNames.add(name);
            nextValues.add(value);
            return new Query(nextNames, nextValues);
        }

        private Query remove(String name) {
            List<String> nextNames = new ArrayList<>();
            List<String> nextValues = new ArrayList<>();
            for (int index = 0; index < names.size(); index++) {
                if (!names.get(index).equals(name)) {
                    nextNames.add(names.get(index));
                    nextValues.add(values.get(index));
                }
            }
            return new Query(nextNames, nextValues);
        }
    }
}
