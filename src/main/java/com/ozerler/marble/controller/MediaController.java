package com.ozerler.marble.controller;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.ozerler.marble.dto.MediaMetadataResponse;
import com.ozerler.marble.dto.MediaPageResponse;
import com.ozerler.marble.dto.TinyMceUploadResponse;
import com.ozerler.marble.exception.MediaException;
import com.ozerler.marble.media.MediaCategory;
import com.ozerler.marble.media.MediaUrls;
import com.ozerler.marble.model.MediaAsset;
import com.ozerler.marble.service.MediaDeliveryService;
import com.ozerler.marble.service.MediaUploadService;
import com.ozerler.marble.service.RateLimitService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/media")
@RequiredArgsConstructor
public class MediaController {

    private final MediaUploadService mediaUploadService;
    private final MediaDeliveryService mediaDeliveryService;
    private final RateLimitService rateLimitService;

    @PostMapping(value = "/tinymce/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public TinyMceUploadResponse uploadForEditor(
            @RequestParam("file") MultipartFile file, HttpServletRequest request) {
        limit(request);
        MediaAsset asset = mediaUploadService.storeImage(file, MediaCategory.TINYMCE);
        return new TinyMceUploadResponse(MediaUrls.content(asset.getId()));
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MediaMetadataResponse upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "category", required = false) String category,
            HttpServletRequest request) {
        limit(request);
        MediaAsset asset = mediaUploadService.storeLibraryFile(file, category(category));
        return metadata(asset);
    }

    @GetMapping
    public MediaPageResponse list(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        Page<MediaAsset> result = mediaDeliveryService.list(page, size);
        List<MediaMetadataResponse> items = new ArrayList<>();
        for (MediaAsset asset : result.getContent()) {
            items.add(metadata(asset));
        }
        return new MediaPageResponse(items, result.getNumber(), result.getSize(), result.getTotalElements());
    }

    @GetMapping("/{id}")
    public MediaMetadataResponse metadata(@PathVariable("id") Long id) {
        return metadata(mediaDeliveryService.requireMetadata(id));
    }

    @GetMapping("/{id}/content")
    public ResponseEntity<InputStreamResource> content(
            @PathVariable("id") Long id, HttpServletRequest request) {
        String ifNoneMatch = request.getHeader(HttpHeaders.IF_NONE_MATCH);
        MediaDeliveryService.Delivery delivery = mediaDeliveryService.open(id, ifNoneMatch);
        String etag = MediaDeliveryService.etag(delivery.asset());
        if (delivery.notModified()) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }
        MediaAsset asset = delivery.asset();
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(asset.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff");
        if (etag != null) {
            builder.eTag(etag);
        }
        if (asset.getFileSize() != null && asset.getFileSize() > 0) {
            builder.contentLength(asset.getFileSize());
        }
        return builder.body(new InputStreamResource(delivery.body()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") Long id) {
        mediaDeliveryService.delete(id);
        return ResponseEntity.noContent().build();
    }

    private void limit(HttpServletRequest request) {
        String address = request.getRemoteAddr();
        if (address == null || address.isBlank()) {
            address = "unknown";
        }
        if (!rateLimitService.isAllowed(address, RateLimitService.Tier.FORM)) {
            throw new MediaException(HttpStatus.TOO_MANY_REQUESTS, "Too many uploads");
        }
    }

    private static MediaCategory category(String raw) {
        if (raw == null || raw.isBlank()) {
            return MediaCategory.GENERAL;
        }
        String wanted = raw.trim();
        for (MediaCategory value : MediaCategory.values()) {
            if (value.name().equalsIgnoreCase(wanted)) {
                return value;
            }
        }
        throw new MediaException(HttpStatus.BAD_REQUEST, "Unknown media category");
    }

    private static MediaMetadataResponse metadata(MediaAsset asset) {
        String created = null;
        if (asset.getCreatedAt() != null) {
            created = asset.getCreatedAt().toString();
        }
        return new MediaMetadataResponse(
                asset.getId(),
                asset.getOriginalFilename(),
                asset.getContentType(),
                asset.getFileSize(),
                asset.getMediaCategory().name().toLowerCase(Locale.ROOT),
                asset.getStatus().name(),
                MediaUrls.content(asset.getId()),
                created);
    }
}
