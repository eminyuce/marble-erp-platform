package com.ozerler.marble.web;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Turns a stored column value into the label shown in filter chips and the option list.
 */
public final class GridFilterLabels {

    private GridFilterLabels() {
    }

    public static String label(Class<?> entityType, String relativePath, String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return label(enumType(entityType, relativePath), raw);
    }

    public static String label(String tableId, String columnKey, String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        Class<?> entityType = GridFilterCatalog.entityType(tableId);
        String path = GridFilterCatalog.aliases(tableId).get(columnKey);
        return label(entityType, path, raw);
    }

    private static String label(Class<? extends Enum<?>> enumType, String name) {
        if (enumType == null) {
            return name;
        }
        Enum<?> constant = null;
        for (Enum<?> candidate : enumType.getEnumConstants()) {
            if (name.equals(candidate.name())) {
                constant = candidate;
                break;
            }
        }
        if (constant == null) {
            return name;
        }
        String fromLabel = invoke(constant, "getLabel");
        if (!fromLabel.isBlank()) {
            return fromLabel;
        }
        String fromDisplay = invoke(constant, "getDisplayName");
        if (!fromDisplay.isBlank()) {
            return fromDisplay;
        }
        return name;
    }

    private static String invoke(Enum<?> constant, String methodName) {
        try {
            Method method = constant.getClass().getMethod(methodName);
            Object value = method.invoke(constant);
            if (value == null) {
                return "";
            }
            return value.toString().trim();
        } catch (ReflectiveOperationException ex) {
            return "";
        }
    }

    private static Class<? extends Enum<?>> enumType(Class<?> entityType, String relative) {
        if (entityType == null || relative == null || relative.isBlank()) {
            return null;
        }
        try {
            Class<?> current = entityType;
            Field field = null;
            for (String part : relative.split("\\.")) {
                field = declared(current, part);
                if (field == null) {
                    return null;
                }
                current = field.getType();
            }
            if (field != null && current.isEnum()) {
                @SuppressWarnings("unchecked")
                Class<? extends Enum<?>> type = (Class<? extends Enum<?>>) current;
                return type;
            }
        } catch (SecurityException ignored) {
            return null;
        }
        return null;
    }

    private static Field declared(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null && current != Object.class) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ex) {
                current = current.getSuperclass();
            }
        }
        return null;
    }
}
