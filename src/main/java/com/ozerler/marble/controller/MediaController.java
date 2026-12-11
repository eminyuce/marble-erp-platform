package com.ozerler.marble.controller;

import java.time.Duration;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.core.io.InputStreamResource;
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
import com.ozerler.marble.service.MediaDeliveryService;
import com.ozerler.marble.service.MediaUploadService;
import com.ozerler.marble.service.RateLimitService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/media")
@RequiredArgsConstructor
public class MediaController extends AbstractController {

    private final MediaUploadService mediaUploadService;
    private final MediaDeliveryService mediaDeliveryService;
    private final RateLimitService rateLimitService;

    @PostMapping(value = "/tinymce/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public TinyMceUploadResponse uploadForEditor(
            @RequestParam("file") MultipartFile file, HttpServletRequest request) {
        limit(request);
        return mediaUploadService.uploadEditorImage(file);
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MediaMetadataResponse upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "category", required = false) String category,
            HttpServletRequest request) {
        limit(request);
        return mediaUploadService.uploadLibraryFile(file, category);
    }

    @GetMapping
    public MediaPageResponse list(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        return mediaDeliveryService.list(page, size);
    }

    @GetMapping("/{id}")
    public MediaMetadataResponse metadata(@PathVariable("id") Long id) {
        return mediaDeliveryService.metadata(id);
    }

    @GetMapping("/{id}/content")
    public ResponseEntity<InputStreamResource> content(
            @PathVariable("id") Long id, HttpServletRequest request) {
        String ifNoneMatch = request.getHeader(HttpHeaders.IF_NONE_MATCH);
        MediaDeliveryService.Delivery delivery = mediaDeliveryService.open(id, ifNoneMatch);
        String etag = delivery.etag();
        if (delivery.notModified()) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(delivery.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff");
        if (etag != null) {
            builder.eTag(etag);
        }
        if (delivery.fileSize() != null && delivery.fileSize() > 0) {
            builder.contentLength(delivery.fileSize());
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
}
