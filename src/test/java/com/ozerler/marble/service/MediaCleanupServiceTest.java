package com.ozerler.marble.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ozerler.marble.config.MediaLibraryProperties;
import com.ozerler.marble.media.MediaStatus;
import com.ozerler.marble.model.MediaAsset;
import com.ozerler.marble.repository.MediaAssetRepository;
import com.ozerler.marble.repository.MediaAssociationRepository;
import com.ozerler.marble.storage.ObjectStorageService;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

@ExtendWith(MockitoExtension.class)
class MediaCleanupServiceTest {

    @Mock
    private MediaAssetRepository mediaAssetRepository;
    @Mock
    private MediaAssociationRepository mediaAssociationRepository;
    @Mock
    private ObjectStorageService objectStorageService;
    @Mock
    private MediaLibraryProperties mediaLibraryProperties;
    @Mock
    private MeterRegistry meterRegistry;
    @InjectMocks
    private MediaCleanupService mediaCleanupService;

    @Test
    @DisplayName("Shared images are not deleted and unused images are")
    void deletesOnlyUnreferencedMedia() {
        MediaAsset shared = asset(1L, "images/tinymce/shared.png");
        MediaAsset unused = asset(2L, "images/tinymce/unused.png");
        Mockito.when(mediaLibraryProperties.getUnusedRetention()).thenReturn(Duration.parse("PT24H"));
        Mockito.when(mediaLibraryProperties.isCleanupDryRun()).thenReturn(false);
        Mockito.when(mediaAssetRepository.findByStatusInAndUpdatedDateBefore(
                Mockito.anyList(), Mockito.any(LocalDateTime.class)))
                .thenReturn(List.of(shared, unused));
        Mockito.when(mediaAssociationRepository.countByMediaAssetId(1L)).thenReturn(1L);
        Mockito.when(mediaAssociationRepository.countByMediaAssetId(2L)).thenReturn(0L);
        Counter counter = Mockito.mock(Counter.class);
        Mockito.when(meterRegistry.counter("media.cleanup.deleted")).thenReturn(counter);

        mediaCleanupService.cleanupExpiredMedia();

        Mockito.verify(objectStorageService, Mockito.never()).delete(shared.getObjectKey());
        Mockito.verify(objectStorageService).delete(unused.getObjectKey());
        Assertions.assertThat(unused.getStatus()).isEqualTo(MediaStatus.DELETED);
        Assertions.assertThat(shared.getStatus()).isEqualTo(MediaStatus.UNUSED);
    }

    @Test
    @DisplayName("Dry-run does not delete objects")
    void dryRunSkipsDelete() {
        MediaAsset unused = asset(2L, "images/tinymce/unused.png");
        Mockito.when(mediaLibraryProperties.getUnusedRetention()).thenReturn(Duration.parse("PT24H"));
        Mockito.when(mediaLibraryProperties.isCleanupDryRun()).thenReturn(true);
        Mockito.when(mediaAssetRepository.findByStatusInAndUpdatedDateBefore(
                Mockito.anyList(), Mockito.any(LocalDateTime.class)))
                .thenReturn(List.of(unused));
        Mockito.when(mediaAssociationRepository.countByMediaAssetId(2L)).thenReturn(0L);
        Counter counter = Mockito.mock(Counter.class);
        Mockito.when(meterRegistry.counter("media.cleanup.deleted")).thenReturn(counter);

        mediaCleanupService.cleanupExpiredMedia();

        Mockito.verify(objectStorageService, Mockito.never()).delete(Mockito.anyString());
        Assertions.assertThat(unused.getStatus()).isEqualTo(MediaStatus.UNUSED);
    }

    private static MediaAsset asset(long id, String key) {
        MediaAsset asset = new MediaAsset();
        asset.setId(id);
        asset.setObjectKey(key);
        asset.setStatus(MediaStatus.UNUSED);
        return asset;
    }
}
