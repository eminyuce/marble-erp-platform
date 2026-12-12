package com.ozerler.marble.service;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

import org.hibernate.Hibernate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.ozerler.marble.model.NotesMediaEntityListener;

import lombok.RequiredArgsConstructor;

/**
 * Links images inside every notes or description field when the record is saved.
 */
@Component
@RequiredArgsConstructor
public class NotesMediaSynchronizer {

    private static final ThreadLocal<Boolean> SYNCING = new ThreadLocal<>();
    private static final ThreadLocal<List<Pending>> PENDING = new ThreadLocal<>();

    private final MediaAssociationService mediaAssociationService;

    @PostConstruct
    void register() {
        NotesMediaEntityListener.setHook(this::sync);
    }

    @PreDestroy
    void clear() {
        NotesMediaEntityListener.setHook(null);
    }

    public void sync(Object entity) {
        if (entity == null || Boolean.TRUE.equals(SYNCING.get())) {
            return;
        }
        Long id = entityId(entity);
        if (id == null) {
            return;
        }
        Class<?> type = Hibernate.getClass(entity);
        String entityType = code(type.getSimpleName());
        List<Pending> found = fields(entity, type, entityType, id);
        if (found.isEmpty()) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            apply(found);
            return;
        }
        List<Pending> queue = PENDING.get();
        if (queue == null) {
            queue = new ArrayList<>();
            PENDING.set(queue);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void beforeCommit(boolean readOnly) {
                    List<Pending> ready = PENDING.get();
                    PENDING.remove();
                    if (readOnly || ready == null) {
                        return;
                    }
                    apply(ready);
                }
            });
        }
        queue.addAll(found);
    }

    static String code(String name) {
        StringBuilder out = new StringBuilder();
        for (int index = 0; index < name.length(); index++) {
            char character = name.charAt(index);
            boolean boundary = Character.isUpperCase(character) && out.length() > 0
                    && out.charAt(out.length() - 1) != '_';
            if (boundary) {
                out.append('_');
            }
            out.append(Character.toUpperCase(character));
        }
        return out.toString();
    }

    private void apply(List<Pending> items) {
        SYNCING.set(Boolean.TRUE);
        try {
            for (Pending item : items) {
                mediaAssociationService.sync(item.entityType, item.entityId, item.associationType, item.html);
            }
        } finally {
            SYNCING.remove();
        }
    }

    private static List<Pending> fields(Object entity, Class<?> type, String entityType, Long id) {
        List<Pending> found = new ArrayList<>();
        Class<?> current = type;
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (!isNotesField(field.getName()) || field.getType() != String.class) {
                    continue;
                }
                found.add(new Pending(entityType, id, code(field.getName()), read(entity, type, field.getName())));
            }
            current = current.getSuperclass();
        }
        return found;
    }

    private static boolean isNotesField(String name) {
        if ("notes".equals(name) || "saleNotes".equals(name) || "description".equals(name)) {
            return true;
        }
        return name.endsWith("Notes") || name.endsWith("Description");
    }

    private static String read(Object entity, Class<?> type, String fieldName) {
        String getter = "get" + Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
        try {
            Method method = type.getMethod(getter);
            Object value = method.invoke(entity);
            if (value == null) {
                return "";
            }
            return value.toString();
        } catch (ReflectiveOperationException ex) {
            return "";
        }
    }

    private static Long entityId(Object entity) {
        try {
            Method method = entity.getClass().getMethod("getId");
            Object value = method.invoke(entity);
            if (value instanceof Long id) {
                return id;
            }
            if (value instanceof Number number) {
                return number.longValue();
            }
            return null;
        } catch (ReflectiveOperationException ex) {
            return null;
        }
    }

    private record Pending(String entityType, Long entityId, String associationType, String html) {
    }
}
