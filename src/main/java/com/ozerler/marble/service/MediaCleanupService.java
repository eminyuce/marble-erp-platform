package com.ozerler.marble.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.ozerler.marble.config.MediaLibraryProperties;
import com.ozerler.marble.exception.StorageException;
import com.ozerler.marble.media.MediaStatus;
import com.ozerler.marble.model.MediaAsset;
import com.ozerler.marble.repository.MediaAssetRepository;
import com.ozerler.marble.repository.MediaAssociationRepository;
import com.ozerler.marble.storage.ObjectStorageService;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Deletes objects only after the retention window and only when no document references them.
 * A failed RustFS delete leaves the row so the next run can retry.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MediaCleanupService extends AbstractService {

    private final MediaAssetRepository mediaAssetRepository;
    private final MediaAssociationRepository mediaAssociationRepository;
    private final ObjectStorageService objectStorageService;
    private final MediaLibraryProperties mediaLibraryProperties;
    private final MeterRegistry meterRegistry;

    @Scheduled(cron = "${app.media.library.cleanup-cron:0 30 3 * * ?}")
    public void cleanupExpiredMedia() {
        LocalDateTime cutoff = LocalDateTime.now().minus(mediaLibraryProperties.getUnusedRetention());
        List<MediaAsset> expired = mediaAssetRepository.findByStatusInAndUpdatedDateBefore(
                List.of(MediaStatus.UNUSED, MediaStatus.PENDING_DELETION, MediaStatus.FAILED, MediaStatus.UPLOADING),
                cutoff);
        int deleted = 0;
        int skipped = 0;
        for (MediaAsset asset : expired) {
            if (mediaAssociationRepository.countByMediaAssetId(asset.getId()) > 0) {
                skipped++;
                continue;
            }
            if (mediaLibraryProperties.isCleanupDryRun()) {
                log.info("Media cleanup dry-run id={} status={}", asset.getId(), asset.getStatus());
                skipped++;
                continue;
            }
            if (deleteOne(asset)) {
                deleted++;
            }
        }
        meterRegistry.counter("media.cleanup.deleted").increment(deleted);
        log.info("Media cleanup finished deleted={} skipped={} dryRun={}",
                deleted, skipped, mediaLibraryProperties.isCleanupDryRun());
    }

    public boolean deleteOne(MediaAsset asset) {
        try {
            if (asset.getObjectKey() != null && !asset.getObjectKey().isBlank()) {
                objectStorageService.delete(asset.getObjectKey());
            }
            asset.setStatus(MediaStatus.DELETED);
            asset.setDeletedAt(LocalDateTime.now());
            mediaAssetRepository.save(asset);
            return true;
        } catch (StorageException ex) {
            meterRegistry.counter("media.cleanup.errors").increment();
            log.error("Media cleanup will retry id={} objectKey={}", asset.getId(), asset.getObjectKey(), ex);
            return false;
        }
    }
}
