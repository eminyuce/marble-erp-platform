package com.ozerler.marble.controller;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;

import com.ozerler.marble.dto.TinyMceUploadResponse;
import com.ozerler.marble.media.MediaCategory;
import com.ozerler.marble.media.MediaStatus;
import com.ozerler.marble.model.MediaAsset;
import com.ozerler.marble.service.MediaDeliveryService;
import com.ozerler.marble.service.MediaUploadService;
import com.ozerler.marble.service.RateLimitService;

@ExtendWith(MockitoExtension.class)
class MediaControllerTest {

    @Mock
    private MediaUploadService mediaUploadService;
    @Mock
    private MediaDeliveryService mediaDeliveryService;
    @Mock
    private RateLimitService rateLimitService;
    @InjectMocks
    private MediaController mediaController;

    @Test
    @DisplayName("TinyMCE upload returns a stable application location")
    void tinymceLocation() {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[] {1});
        MediaAsset asset = new MediaAsset();
        asset.setId(7L);
        asset.setStatus(MediaStatus.ACTIVE);
        Mockito.when(rateLimitService.isAllowed("127.0.0.1", RateLimitService.Tier.FORM)).thenReturn(true);
        Mockito.when(mediaUploadService.storeImage(file, MediaCategory.TINYMCE)).thenReturn(asset);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");

        TinyMceUploadResponse response = mediaController.uploadForEditor(file, request);

        Assertions.assertThat(response.location()).isEqualTo("/api/v1/media/7/content");
    }
}
