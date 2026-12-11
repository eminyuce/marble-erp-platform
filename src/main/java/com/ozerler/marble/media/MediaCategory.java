package com.ozerler.marble.media;

/**
 * Folder under images/ or documents/ in the existing RustFS bucket.
 * The year and month are added when the object key is created.
 */
public enum MediaCategory {
    TINYMCE("tinymce"),
    PRODUCT("products"),
    USER("users"),
    ATTACHMENT("attachments"),
    GENERAL("general");

    private final String folder;

    MediaCategory(String folder) {
        this.folder = folder;
    }

    public String folder() {
        return folder;
    }
}
