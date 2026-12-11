package com.ozerler.marble.dto;

/**
 * Media metadata returned to the browser. Object keys and bucket names stay on the server.
 */
public record MediaMetadataResponse(
        long id,
        String originalFilename,
        String contentType,
        long fileSize,
        String category,
        String status,
        String contentUrl,
        String createdAt) {
}
