package com.ozerler.marble.media;

/**
 * Lifecycle of one object in the media library.
 * RustFS deletion happens only from PENDING_DELETION or a failed upload,
 * and only after no document still references the asset.
 */
public enum MediaStatus {
    UPLOADING,
    ACTIVE,
    UNUSED,
    PENDING_DELETION,
    DELETED,
    FAILED
}
