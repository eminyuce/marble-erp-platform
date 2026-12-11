package com.ozerler.marble.validation;

import java.util.Base64;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import com.ozerler.marble.config.MediaLibraryProperties;
import com.ozerler.marble.exception.MediaException;

class MediaImageValidatorTest {

    private static final String PNG =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";

    @Test
    @DisplayName("A real PNG is accepted and a text file is rejected")
    void detectsRealImages() {
        MediaLibraryProperties properties = new MediaLibraryProperties();
        properties.setMaxFileSize(DataSize.ofMegabytes(10));
        MediaImageValidator validator = new MediaImageValidator(properties);
        byte[] png = Base64.getDecoder().decode(PNG);
        MockMultipartFile image = new MockMultipartFile("file", "note.png", "application/octet-stream", png);

        MediaImageValidator.ValidatedMedia valid = validator.validateImage(image);

        Assertions.assertThat(valid.contentType()).isEqualTo("image/png");
        Assertions.assertThat(valid.extension()).isEqualTo("png");

        MockMultipartFile text = new MockMultipartFile("file", "note.png", "image/png", "not-an-image".getBytes());
        MediaException rejected = Assertions.catchThrowableOfType(
                () -> validator.validateImage(text), MediaException.class);
        Assertions.assertThat(rejected.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
