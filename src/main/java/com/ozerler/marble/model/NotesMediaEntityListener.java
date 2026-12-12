package com.ozerler.marble.model;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostUpdate;

/**
 * After a saved record has an id, hands it to the media synchronizer.
 * The hook is installed by the Spring service so this listener stays free of service types.
 */
public class NotesMediaEntityListener {

    /**
     * Called with the persisted entity.
     */
    public interface Hook {
        void sync(Object entity);
    }

    private static Hook hook;

    public static void setHook(Hook next) {
        hook = next;
    }

    @PostPersist
    @PostUpdate
    public void afterSave(Object entity) {
        Hook current = hook;
        if (current == null || entity == null) {
            return;
        }
        String typeName = entity.getClass().getName();
        if (typeName.endsWith(".MediaAsset") || typeName.endsWith(".MediaAssociation")) {
            return;
        }
        current.sync(entity);
    }
}
