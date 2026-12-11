package com.ozerler.marble.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

import lombok.Getter;
import lombok.Setter;

/**
 * Limits for the media library. Storage still uses the existing RustFS bucket.
 */
@Component
@ConfigurationProperties(prefix = "app.media.library")
@Getter
@Setter
public class MediaLibraryProperties {

    private DataSize maxFileSize = DataSize.ofMegabytes(10);

    private Duration unusedRetention = Duration.parse("PT24H");

    private boolean cleanupDryRun;

    /**
     * Decoded pixel cap. 10 and 1000 are the checkstyle-friendly factors of 10 million.
     */
    private long maxPixels = 10L * 1000L * 1000L;
}
