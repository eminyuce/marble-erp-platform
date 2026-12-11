package com.ozerler.marble.media;

import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.stereotype.Component;

/**
 * Object keys inside the existing RustFS bucket. The caller's filename is never used.
 */
@Component
public class MediaObjectKeys {

    public String create(MediaCategory category, String extension) {
        YearMonth month = YearMonth.now(ZoneOffset.UTC);
        String monthText = String.format("%02d", month.getMonthValue());
        String name = UUID.randomUUID() + "." + extension;
        String root;
        if ("pdf".equals(extension)) {
            root = "documents";
        } else {
            root = "images";
        }
        return root + "/" + category.folder() + "/" + month.getYear() + "/" + monthText + "/" + name;
    }

    public String storedName(String objectKey) {
        int slash = objectKey.lastIndexOf('/');
        if (slash < 0 || slash == objectKey.length() - 1) {
            return objectKey;
        }
        return objectKey.substring(slash + 1);
    }
}
