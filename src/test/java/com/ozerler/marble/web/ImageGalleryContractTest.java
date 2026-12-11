package com.ozerler.marble.web;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ImageGalleryContractTest {

    @Test
    @DisplayName("Uploaded images open in the shared gallery on every attachment screen")
    void uploadedImagesUseTheSharedGallery() throws Exception {
        String layout = read("/templates/layout/base.html");
        String form = read("/templates/erp/blocks/form.html");
        String detail = read("/templates/erp/blocks/detail.html");
        String photos = read("/templates/erp/blocks/photos.html");
        String uploads = read("/static/js/filepond-setup.js");

        Assertions.assertThat(layout).contains("@{/js/image-gallery.js(v=${assetVersion},b=2)}");
        Assertions.assertThat(layout).contains("@{/css/image-gallery.css(v=${assetVersion},b=2)}");
        Assertions.assertThat(form).contains("data-erp-gallery-root");
        Assertions.assertThat(form).contains("data-erp-gallery=${file.image}");
        Assertions.assertThat(detail).contains("data-erp-gallery-root");
        Assertions.assertThat(detail).contains("data-erp-gallery-src=${img.presignedImageUrl}");
        Assertions.assertThat(photos).contains("data-erp-gallery-root");
        Assertions.assertThat(photos).contains("title=\"Galeride aç\"");
        Assertions.assertThat(photos).doesNotContain("title=\"Tam boyutta aç\"");
        Assertions.assertThat(uploads).contains("window.erpOpenImageGallery");
        Assertions.assertThat(uploads).contains("data-erp-gallery");
    }

    private static String read(String resource) throws Exception {
        try (var in = ImageGalleryContractTest.class.getResourceAsStream(resource)) {
            Assertions.assertThat(in).as("classpath resource %s", resource).isNotNull();
            return new String(in.readAllBytes());
        }
    }
}
