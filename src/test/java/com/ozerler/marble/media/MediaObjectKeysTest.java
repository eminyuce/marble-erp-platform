package com.ozerler.marble.media;

import java.time.YearMonth;
import java.time.ZoneOffset;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MediaObjectKeysTest {

    @Test
    @DisplayName("Object keys use the category and month and ignore the original file name")
    void keyUsesCategoryAndDate() {
        MediaObjectKeys keys = new MediaObjectKeys();
        String key = keys.create(MediaCategory.TINYMCE, "png");
        YearMonth month = YearMonth.now(ZoneOffset.UTC);
        Assertions.assertThat(key).startsWith("images/tinymce/" + month.getYear() + "/");
        Assertions.assertThat(key).endsWith(".png");
        Assertions.assertThat(key).doesNotContain("photo");
        Assertions.assertThat(keys.create(MediaCategory.ATTACHMENT, "pdf")).startsWith("documents/attachments/");
        Assertions.assertThat(keys.storedName(key)).endsWith(".png");
    }
}
