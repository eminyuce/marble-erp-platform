package com.ozerler.marble.service;

import java.util.List;
import java.util.Optional;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ozerler.marble.media.MediaAccess;
import com.ozerler.marble.media.MediaStatus;
import com.ozerler.marble.model.MediaAsset;
import com.ozerler.marble.model.MediaAssociation;
import com.ozerler.marble.repository.MediaAssetRepository;
import com.ozerler.marble.repository.MediaAssociationRepository;

@ExtendWith(MockitoExtension.class)
class MediaAssociationServiceTest {

    @Mock
    private MediaAssetRepository mediaAssetRepository;
    @Mock
    private MediaAssociationRepository mediaAssociationRepository;
    @Mock
    private MediaAccess mediaAccess;
    @InjectMocks
    private MediaAssociationService mediaAssociationService;

    @Test
    @DisplayName("HTML image ids are read by a parser")
    void readsImageIds() {
        String html = "<p>Not</p><img src=\"/api/v1/media/9/content\"><img src=\"https://example.com/a.jpg\">";
        Assertions.assertThat(MediaAssociationService.mediaIds(html)).containsExactly(9L);
    }

    @Test
    @DisplayName("An image dropped from the document becomes unused when nothing else references it")
    void droppedImageBecomesUnused() {
        MediaAsset asset = asset(4L);
        MediaAssociation association = new MediaAssociation();
        association.setMediaAsset(asset);
        Mockito.when(mediaAssociationRepository.findByEntityTypeAndEntityIdAndAssociationType("BLOCK", 8L, "NOTES"))
                .thenReturn(List.of(association));
        Mockito.when(mediaAssociationRepository.countByMediaAssetId(4L)).thenReturn(0L);
        Mockito.when(mediaAssetRepository.findById(4L)).thenReturn(Optional.of(asset));

        mediaAssociationService.sync("BLOCK", 8L, "NOTES", "<p>Boş</p>");

        Assertions.assertThat(asset.getStatus()).isEqualTo(MediaStatus.UNUSED);
        Mockito.verify(mediaAssociationRepository).delete(association);
    }

    @Test
    @DisplayName("A referenced image is linked for its owner")
    void linksOwnedImage() {
        MediaAsset asset = asset(9L);
        Mockito.when(mediaAssociationRepository.findByEntityTypeAndEntityIdAndAssociationType("PROJECT", 3L, "NOTES"))
                .thenReturn(List.of());
        Mockito.when(mediaAssetRepository.findById(9L)).thenReturn(Optional.of(asset));
        Mockito.when(mediaAccess.canAssociate(asset)).thenReturn(true);

        mediaAssociationService.sync("PROJECT", 3L, "NOTES", "<img src=\"/api/v1/media/9/content\">");

        Mockito.verify(mediaAssociationRepository).save(ArgumentMatchers.any(MediaAssociation.class));
        Assertions.assertThat(asset.getStatus()).isEqualTo(MediaStatus.ACTIVE);
    }

    private static MediaAsset asset(long id) {
        MediaAsset asset = new MediaAsset();
        asset.setId(id);
        asset.setOwnerId("admin@eimece.test");
        asset.setStatus(MediaStatus.ACTIVE);
        return asset;
    }
}
