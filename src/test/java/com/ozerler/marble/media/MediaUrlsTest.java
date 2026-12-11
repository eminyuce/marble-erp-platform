package com.ozerler.marble.media;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MediaUrlsTest {

    @Test
    @DisplayName("Stored image paths are the application content URL")
    void contentPathRoundTrip() {
        Assertions.assertThat(MediaUrls.content(12L)).isEqualTo("/api/v1/media/12/content");
        Assertions.assertThat(MediaUrls.isStoredContentPath("/api/v1/media/12/content")).isTrue();
        Assertions.assertThat(MediaUrls.idFrom("https://erp.example/api/v1/media/12/content")).isEqualTo(12L);
        Assertions.assertThat(MediaUrls.isStoredContentPath("javascript:alert(1)")).isFalse();
        Assertions.assertThat(MediaUrls.isStoredContentPath("/api/v1/media/12/content/../secret")).isFalse();
    }
}
