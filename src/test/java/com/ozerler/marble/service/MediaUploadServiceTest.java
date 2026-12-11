package com.ozerler.marble.service;

import java.time.Duration;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import com.ozerler.marble.config.ObjectStorageProperties;
import com.ozerler.marble.exception.MediaException;
import com.ozerler.marble.media.MediaAccess;
import com.ozerler.marble.media.MediaCategory;
import com.ozerler.marble.media.MediaObjectKeys;
import com.ozerler.marble.media.MediaStatus;
import com.ozerler.marble.model.MediaAsset;
import com.ozerler.marble.repository.MediaAssetRepository;
import com.ozerler.marble.storage.ObjectStorageService;
import com.ozerler.marble.validation.MediaImageValidator;
import com.ozerler.marble.validation.MediaImageValidator.ValidatedMedia;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

@ExtendWith(MockitoExtension.class)
class MediaUploadServiceTest {

    @Mock
    private MediaImageValidator mediaImageValidator;
    @Mock
    private MediaObjectKeys mediaObjectKeys;
    @Mock
    private MediaAssetRepository mediaAssetRepository;
    @Mock
    private ObjectStorageService objectStorageService;
    @Mock
    private ObjectStorageProperties objectStorageProperties;
    @Mock
    private MediaAccess mediaAccess;
    @Mock
    private MeterRegistry meterRegistry;
    @InjectMocks
    private MediaUploadService mediaUploadService;

    @Test
    @DisplayName("A successful upload is stored once and marked active")
    void storesActiveAsset() {
        MockMultipartFile file = new MockMultipartFile("file", "blok.png", "image/png", new byte[] {1, 2, 3});
        Mockito.when(mediaImageValidator.validateImage(file))
                .thenReturn(new ValidatedMedia("image/png", "png", 3L, "blok.png"));
        Mockito.when(mediaObjectKeys.create(MediaCategory.TINYMCE, "png"))
                .thenReturn("images/tinymce/2026/12/uuid.png");
        Mockito.when(mediaObjectKeys.storedName("images/tinymce/2026/12/uuid.png")).thenReturn("uuid.png");
        Mockito.when(objectStorageService.getBucketName()).thenReturn("erp-files");
        Mockito.when(objectStorageProperties.getType()).thenReturn("memory");
        Mockito.when(mediaAccess.currentUserId()).thenReturn("admin@eimece.test");
        Mockito.when(mediaAssetRepository.save(Mockito.any(MediaAsset.class))).thenAnswer(invocation -> {
            MediaAsset asset = invocation.getArgument(0);
            asset.setId(15L);
            return asset;
        });
        Counter counter = Mockito.mock(Counter.class);
        Timer timer = Mockito.mock(Timer.class);
        Mockito.when(meterRegistry.counter("media.upload", "result", "success")).thenReturn(counter);
        Mockito.when(meterRegistry.timer("media.upload.duration")).thenReturn(timer);

        MediaAsset saved = mediaUploadService.storeImage(file, MediaCategory.TINYMCE);

        Assertions.assertThat(saved.getStatus()).isEqualTo(MediaStatus.ACTIVE);
        Assertions.assertThat(saved.getChecksum()).hasSize(64);
        Assertions.assertThat(saved.getObjectKey()).isEqualTo("images/tinymce/2026/12/uuid.png");
        Mockito.verify(objectStorageService).upload(
                Mockito.eq("images/tinymce/2026/12/uuid.png"),
                Mockito.any(),
                Mockito.eq(3L),
                Mockito.eq("image/png"));
        Mockito.verify(timer).record(Mockito.any(Duration.class));
    }

    @Test
    @DisplayName("Editor upload answers with the stable content location of the stored image")
    void editorUploadReturnsContentLocation() {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[] {1, 2, 3});
        Mockito.when(mediaImageValidator.validateImage(file))
                .thenReturn(new ValidatedMedia("image/png", "png", 3L, "a.png"));
        Mockito.when(mediaObjectKeys.create(MediaCategory.TINYMCE, "png"))
                .thenReturn("images/tinymce/2026/12/uuid.png");
        Mockito.when(mediaObjectKeys.storedName("images/tinymce/2026/12/uuid.png")).thenReturn("uuid.png");
        Mockito.when(objectStorageService.getBucketName()).thenReturn("erp-files");
        Mockito.when(objectStorageProperties.getType()).thenReturn("memory");
        Mockito.when(mediaAccess.currentUserId()).thenReturn("admin@eimece.test");
        Mockito.when(mediaAssetRepository.save(Mockito.any(MediaAsset.class))).thenAnswer(invocation -> {
            MediaAsset asset = invocation.getArgument(0);
            asset.setId(21L);
            return asset;
        });
        Mockito.when(meterRegistry.counter("media.upload", "result", "success"))
                .thenReturn(Mockito.mock(Counter.class));
        Mockito.when(meterRegistry.timer("media.upload.duration")).thenReturn(Mockito.mock(Timer.class));

        Assertions.assertThat(mediaUploadService.uploadEditorImage(file).location())
                .isEqualTo("/api/v1/media/21/content");
    }

    @Test
    @DisplayName("Library upload rejects an unknown category before storing anything")
    void libraryUploadRejectsUnknownCategory() {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[] {1});

        Assertions.assertThatThrownBy(() -> mediaUploadService.uploadLibraryFile(file, "nope"))
                .isInstanceOf(MediaException.class);
        Mockito.verifyNoInteractions(objectStorageService, mediaAssetRepository);
    }
}
