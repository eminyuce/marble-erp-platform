package com.ozerler.marble.service;

import java.io.InputStream;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ozerler.marble.exception.MediaException;
import com.ozerler.marble.exception.StorageException;
import com.ozerler.marble.media.MediaAccess;
import com.ozerler.marble.media.MediaStatus;
import com.ozerler.marble.model.MediaAsset;
import com.ozerler.marble.repository.MediaAssetRepository;
import com.ozerler.marble.repository.MediaAssociationRepository;
import com.ozerler.marble.storage.ObjectStorageService;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class MediaDeliveryService {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 100;

    private final MediaAssetRepository mediaAssetRepository;
    private final MediaAssociationRepository mediaAssociationRepository;
    private final ObjectStorageService objectStorageService;
    private final MediaAccess mediaAccess;
    private final MeterRegistry meterRegistry;

    @Transactional(readOnly = true)
    public MediaAsset requireMetadata(Long id) {
        MediaAsset asset = requireExisting(id);
        requireReadable(asset);
        return asset;
    }

    @Transactional(readOnly = true)
    public Page<MediaAsset> list(int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), boundedSize(size));
        if (mediaAccess.isAdmin()) {
            return mediaAssetRepository.findByStatusNot(MediaStatus.DELETED, pageable);
        }
        return mediaAssetRepository.findByOwnerIdAndStatusNot(
                mediaAccess.currentUserId(), MediaStatus.DELETED, pageable);
    }

    @Transactional(readOnly = true)
    public Delivery open(Long id, String ifNoneMatch) {
        MediaAsset asset = requireExisting(id);
        requireContentAccess(asset);
        String etag = etag(asset);
        if (etag != null && etag.equals(normalizeEtag(ifNoneMatch))) {
            return new Delivery(asset, null, true);
        }
        try {
            InputStream body = objectStorageService.download(asset.getObjectKey());
            meterRegistry.counter("media.delivery", "result", "success").increment();
            return new Delivery(asset, body, false);
        } catch (StorageException ex) {
            meterRegistry.counter("media.delivery", "result", "failure").increment();
            log.error("Media delivery failed id={}", id, ex);
            throw new MediaException(HttpStatus.BAD_GATEWAY, "The file could not be read", ex);
        }
    }

    @Transactional
    public void delete(Long id) {
        MediaAsset asset = requireExisting(id);
        if (!mediaAccess.canAssociate(asset)) {
            throw new MediaException(HttpStatus.FORBIDDEN, "You cannot delete this file");
        }
        if (mediaAssociationRepository.existsByMediaAssetId(id)) {
            throw new MediaException(HttpStatus.CONFLICT, "The file is still used by a document");
        }
        asset.setStatus(MediaStatus.PENDING_DELETION);
        mediaAssetRepository.save(asset);
        log.info("Media marked for deletion id={}", id);
    }

    private MediaAsset requireExisting(Long id) {
        return mediaAssetRepository.findById(id)
                .filter(asset -> asset.getStatus() != MediaStatus.DELETED)
                .orElseThrow(() -> new MediaException(HttpStatus.NOT_FOUND, "Media was not found"));
    }

    private void requireReadable(MediaAsset asset) {
        if (mediaAccess.canAssociate(asset)) {
            return;
        }
        if (asset.getStatus() == MediaStatus.ACTIVE
                && mediaAssociationRepository.existsByMediaAssetId(asset.getId())) {
            return;
        }
        throw new MediaException(HttpStatus.FORBIDDEN, "You cannot view this file");
    }

    private void requireContentAccess(MediaAsset asset) {
        if (asset.getStatus() == MediaStatus.FAILED
                || asset.getStatus() == MediaStatus.PENDING_DELETION
                || asset.getStatus() == MediaStatus.UPLOADING) {
            if (!mediaAccess.canAssociate(asset)) {
                throw new MediaException(HttpStatus.NOT_FOUND, "Media was not found");
            }
        }
        requireReadable(asset);
    }

    private static int boundedSize(int size) {
        if (size < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        if (size > MAX_PAGE_SIZE) {
            return MAX_PAGE_SIZE;
        }
        return size;
    }

    public static String etag(MediaAsset asset) {
        if (asset.getChecksum() == null || asset.getChecksum().isBlank()) {
            return null;
        }
        return "\"" + asset.getChecksum() + "\"";
    }

    private static String normalizeEtag(String header) {
        if (header == null) {
            return null;
        }
        String trimmed = header.trim();
        if (trimmed.startsWith("W/")) {
            return trimmed.substring(2).trim();
        }
        return trimmed;
    }

    public record Delivery(MediaAsset asset, InputStream body, boolean notModified) {
    }
}
