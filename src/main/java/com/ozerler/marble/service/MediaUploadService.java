package com.ozerler.marble.service;

import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.ozerler.marble.config.ObjectStorageProperties;
import com.ozerler.marble.dto.MediaMetadataResponse;
import com.ozerler.marble.dto.TinyMceUploadResponse;
import com.ozerler.marble.exception.MediaException;
import com.ozerler.marble.exception.StorageException;
import com.ozerler.marble.media.MediaAccess;
import com.ozerler.marble.media.MediaCategory;
import com.ozerler.marble.media.MediaObjectKeys;
import com.ozerler.marble.media.MediaStatus;
import com.ozerler.marble.media.MediaUrls;
import com.ozerler.marble.model.MediaAsset;
import com.ozerler.marble.repository.MediaAssetRepository;
import com.ozerler.marble.storage.ObjectStorageService;
import com.ozerler.marble.validation.MediaImageValidator;
import com.ozerler.marble.validation.MediaImageValidator.ValidatedMedia;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Stores a validated file in RustFS, then records metadata.
 * The database save and the object upload are separate steps.
 * A row left in UPLOADING is removed by the cleanup job.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MediaUploadService extends AbstractService {

    private static final String HASH = "SHA-256";

    private final MediaImageValidator mediaImageValidator;
    private final MediaObjectKeys mediaObjectKeys;
    private final MediaAssetRepository mediaAssetRepository;
    private final ObjectStorageService objectStorageService;
    private final ObjectStorageProperties objectStorageProperties;
    private final MediaAccess mediaAccess;
    private final MeterRegistry meterRegistry;

    /**
     * Stores an editor image and returns its stable application location.
     *
     * @param file uploaded image
     * @return location response for the editor
     */
    public TinyMceUploadResponse uploadEditorImage(MultipartFile file) {
        MediaAsset asset = storeImage(file, MediaCategory.TINYMCE);
        return new TinyMceUploadResponse(MediaUrls.content(asset.getId()));
    }

    /**
     * Stores a library file in the requested category.
     *
     * @param file     uploaded file
     * @param category category name, blank for the general category
     * @return metadata of the stored file
     */
    public MediaMetadataResponse uploadLibraryFile(MultipartFile file, String category) {
        return MediaDeliveryService.toResponse(storeLibraryFile(file, parseCategory(category)));
    }

    public MediaAsset storeImage(MultipartFile file, MediaCategory category) {
        return store(mediaImageValidator.validateImage(file), file, category);
    }

    public MediaAsset storeLibraryFile(MultipartFile file, MediaCategory category) {
        return store(mediaImageValidator.validateLibraryFile(file), file, category);
    }

    private static MediaCategory parseCategory(String raw) {
        if (raw == null || raw.isBlank()) {
            return MediaCategory.GENERAL;
        }
        String wanted = raw.trim();
        for (MediaCategory value : MediaCategory.values()) {
            if (value.name().equalsIgnoreCase(wanted)) {
                return value;
            }
        }
        throw new MediaException(HttpStatus.BAD_REQUEST, "Unknown media category");
    }

    private MediaAsset store(ValidatedMedia validated, MultipartFile file, MediaCategory category) {
        long started = System.nanoTime();
        String objectKey = mediaObjectKeys.create(category, validated.extension());
        MediaAsset asset = newAsset(validated, category, objectKey);
        asset = mediaAssetRepository.save(asset);
        try {
            String checksum = upload(file, objectKey, validated.contentType());
            asset.setChecksum(checksum);
            asset.setStatus(MediaStatus.ACTIVE);
            MediaAsset saved = mediaAssetRepository.save(asset);
            meterRegistry.counter("media.upload", "result", "success").increment();
            meterRegistry.timer("media.upload.duration").record(Duration.ofNanos(System.nanoTime() - started));
            log.info("Media upload completed id={} category={} bytes={}", saved.getId(), category, validated.size());
            return saved;
        } catch (RuntimeException | IOException ex) {
            fail(asset, objectKey, ex);
            meterRegistry.counter("media.upload", "result", "failure").increment();
            if (ex instanceof MediaException mediaException) {
                throw mediaException;
            }
            throw new MediaException(HttpStatus.BAD_GATEWAY, "The file could not be stored", ex);
        }
    }

    private MediaAsset newAsset(ValidatedMedia validated, MediaCategory category, String objectKey) {
        MediaAsset asset = new MediaAsset();
        asset.setObjectKey(objectKey);
        asset.setBucketName(objectStorageService.getBucketName());
        asset.setOriginalFilename(validated.originalName());
        asset.setStoredFilename(mediaObjectKeys.storedName(objectKey));
        asset.setContentType(validated.contentType());
        asset.setFileExtension(validated.extension());
        asset.setFileSize(validated.size());
        asset.setMediaCategory(category);
        asset.setStorageProvider(objectStorageProperties.getType());
        asset.setOwnerId(mediaAccess.currentUserId());
        asset.setStatus(MediaStatus.UPLOADING);
        return asset;
    }

    private String upload(MultipartFile file, String objectKey, String contentType) throws IOException {
        MessageDigest digest = digest();
        try (InputStream raw = file.getInputStream();
                DigestInputStream hashed = new DigestInputStream(raw, digest)) {
            objectStorageService.upload(objectKey, hashed, file.getSize(), contentType);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private void fail(MediaAsset asset, String objectKey, Exception ex) {
        log.error("Media upload failed id={} objectKey={}", asset.getId(), objectKey, ex);
        asset.setStatus(MediaStatus.FAILED);
        mediaAssetRepository.save(asset);
        try {
            objectStorageService.delete(objectKey);
        } catch (StorageException deleteError) {
            log.error("Media upload compensation failed objectKey={}", objectKey, deleteError);
        }
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance(HASH);
        } catch (NoSuchAlgorithmException ex) {
            throw new MediaException(HttpStatus.INTERNAL_SERVER_ERROR, "Checksum support is unavailable", ex);
        }
    }
}
