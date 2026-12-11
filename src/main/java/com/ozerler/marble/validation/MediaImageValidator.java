package com.ozerler.marble.validation;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.tika.Tika;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.ozerler.marble.config.MediaLibraryProperties;
import com.ozerler.marble.exception.MediaException;
import com.ozerler.marble.util.Filenames;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import lombok.RequiredArgsConstructor;

/**
 * Checks image bytes. The browser Content-Type header is ignored.
 * SVG is rejected. Dimensions are read from the header before a full decode.
 */
@Component
@RequiredArgsConstructor
public class MediaImageValidator {

    private static final Tika TIKA = new Tika();
    private static final Map<String, String> EXTENSION_BY_TYPE = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp",
            "image/gif", "gif");
    private static final Set<String> DOCUMENT_TYPES = Set.of("application/pdf");

    private final MediaLibraryProperties properties;

    public ValidatedMedia validateImage(MultipartFile file) {
        String detected = detect(file);
        String extension = EXTENSION_BY_TYPE.get(detected);
        if (extension == null) {
            throw new MediaException(HttpStatus.BAD_REQUEST, "Only JPEG, PNG, WebP, and GIF images are accepted");
        }
        assertDimensions(file);
        return new ValidatedMedia(detected, extension, file.getSize(), safeName(file));
    }

    public ValidatedMedia validateLibraryFile(MultipartFile file) {
        String detected = detect(file);
        if (DOCUMENT_TYPES.contains(detected)) {
            return new ValidatedMedia(detected, "pdf", file.getSize(), safeName(file));
        }
        return validateImage(file);
    }

    private String detect(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new MediaException(HttpStatus.BAD_REQUEST, "A file is required");
        }
        if (file.getSize() > properties.getMaxFileSize().toBytes()) {
            throw new MediaException(HttpStatus.BAD_REQUEST, "The file exceeds the maximum allowed size");
        }
        String original = file.getOriginalFilename();
        if (original != null && (Filenames.containsPathTraversal(original) || original.indexOf('\0') >= 0)) {
            throw new MediaException(HttpStatus.BAD_REQUEST, "The file name is not valid");
        }
        try (InputStream input = file.getInputStream()) {
            String detected = TIKA.detect(input, original);
            if (detected == null) {
                throw new MediaException(HttpStatus.BAD_REQUEST, "The file type could not be read");
            }
            String lower = detected.toLowerCase(Locale.ROOT);
            if (lower.contains("svg")) {
                throw new MediaException(HttpStatus.BAD_REQUEST, "SVG images are not accepted");
            }
            return lower;
        } catch (IOException ex) {
            throw new MediaException(HttpStatus.BAD_REQUEST, "The file could not be read", ex);
        }
    }

    private void assertDimensions(MultipartFile file) {
        try (InputStream input = file.getInputStream();
                ImageInputStream image = ImageIO.createImageInputStream(input)) {
            if (image == null) {
                throw new MediaException(HttpStatus.BAD_REQUEST, "The image could not be decoded");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(image);
            if (!readers.hasNext()) {
                throw new MediaException(HttpStatus.BAD_REQUEST, "The image could not be decoded");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(image, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                long pixels = (long) width * (long) height;
                if (width < 1 || height < 1 || pixels > properties.getMaxPixels()) {
                    throw new MediaException(HttpStatus.BAD_REQUEST, "The image dimensions are not allowed");
                }
                BufferedImage decoded = reader.read(0);
                if (decoded == null) {
                    throw new MediaException(HttpStatus.BAD_REQUEST, "The image could not be decoded");
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException ex) {
            throw new MediaException(HttpStatus.BAD_REQUEST, "The image could not be decoded", ex);
        }
    }

    private static String safeName(MultipartFile file) {
        String original = file.getOriginalFilename();
        if (original == null || original.isBlank()) {
            return "upload";
        }
        String trimmed = original.trim();
        int slash = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
        if (slash >= 0 && slash < trimmed.length() - 1) {
            return trimmed.substring(slash + 1);
        }
        return trimmed;
    }

    public record ValidatedMedia(String contentType, String extension, long size, String originalName) {
    }
}
