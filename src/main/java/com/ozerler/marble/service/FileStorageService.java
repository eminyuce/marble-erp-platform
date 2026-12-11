package com.ozerler.marble.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.ContentDisposition;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.ozerler.marble.common.Constants;
import com.ozerler.marble.config.ObjectStorageProperties;
import com.ozerler.marble.config.PresignedUrlProperties;
import com.ozerler.marble.dto.DependencyHealth;
import com.ozerler.marble.dto.FileStorageDto;
import com.ozerler.marble.dto.PresignedDownload;
import com.ozerler.marble.exception.FileAccessDeniedException;
import com.ozerler.marble.exception.StorageException;
import com.ozerler.marble.exception.StoredFileNotFoundException;
import com.ozerler.marble.model.FileStorage;
import com.ozerler.marble.repository.FileStorageRepository;
import com.ozerler.marble.security.SecurityUtils;
import com.ozerler.marble.storage.FileObjectKeyFactory;
import com.ozerler.marble.storage.ObjectStorageService;
import com.ozerler.marble.storage.RustFsBrowserAccess;
import com.ozerler.marble.util.Filenames;
import com.ozerler.marble.util.MessageUtils;
import com.ozerler.marble.validation.FileUploadValidator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileStorageService extends AbstractService {

    private final FileStorageRepository fileStorageRepository;
    private final MessageSource messageSource;
    private final ObjectStorageService objectStorageService;
    private final ObjectStorageProperties storageProperties;
    private final PresignedUrlProperties presignedUrlProperties;
    private final FileUploadValidator fileUploadValidator;
    private final FileObjectKeyFactory fileObjectKeyFactory;
    private final RustFsBrowserAccess rustFsBrowserAccess;

    private String getMessage(String code, Object... args) {
        if (messageSource != null) {
            try {
                return messageSource.getMessage(code, args, LocaleContextHolder.getLocale());
            } catch (Exception ignored) {
                // best effort: fall back to the default below
            }
        }
        return MessageUtils.getMessage(code, args);
    }

    /**
     * Backward-compatible single file storage without explicit entity binding.
     */
    @Transactional
    public String storeFile(MultipartFile file) throws IOException {
        FileStorage saved = storeFile(file, "GENERAL", null);
        return saved.getFilePath();
    }

    /**
     * Validates the upload, streams the binary to object storage, then persists metadata.
     */
    @Transactional
    public FileStorage storeFile(MultipartFile file, String entityType, Long entityId) throws IOException {
        FileUploadValidator.ValidatedUpload validated = fileUploadValidator.validate(file);
        String entity;
        if (entityType != null && !entityType.isBlank()) {
            entity = entityType.trim().toUpperCase();
        } else {
            entity = "BLOCK";
        }
        String objectKey = fileObjectKeyFactory.create(entity, entityId, validated.cleanExtension());

        log.info("File upload started entityType={} entityId={} objectKey={}", entity, entityId, objectKey);

        String checksum;
        try {
            checksum = uploadToObjectStorage(file, validated, objectKey);
        } catch (RuntimeException e) {
            log.error("File upload failed entityType={} entityId={} objectKey={}", entity, entityId, objectKey, e);
            throw e;
        }

        String uniqueFilename = objectKey.substring(objectKey.lastIndexOf('/') + 1);
        FileStorage fileStorage = FileStorage.builder()
                .fileName(uniqueFilename)
                .originalName(validated.originalFilename())
                .mimeType(validated.mimeType())
                .fileSize(validated.fileSize())
                .filePath("")
                .objectKey(objectKey)
                .bucketName(objectStorageService.getBucketName())
                .checksum(checksum)
                .entityType(entity)
                .entityId(entityId)
                .deleted(false)
                .build();

        try {
            FileStorage saved = fileStorageRepository.save(fileStorage);
            saved.setFilePath(Constants.FILE_VIEW_URL_PREFIX + saved.getId());
            FileStorage persisted = fileStorageRepository.save(saved);
            log.info("File upload completed fileId={} entityType={} entityId={} objectKey={}",
                    persisted.getId(), entity, entityId, objectKey);
            return persisted;
        } catch (RuntimeException e) {
            log.error("File upload metadata save failed entityType={} entityId={} objectKey={}",
                    entity, entityId, objectKey, e);
            deleteStoredObjectQuietly(objectKey);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public List<FileStorage> getFilesForEntity(String entityType, Long entityId) {
        if (entityType == null || entityId == null) {
            return Collections.emptyList();
        }
        return fileStorageRepository.findByEntityTypeAndEntityIdAndDeletedFalseOrderByCreatedDateAsc(
                entityType.trim().toUpperCase(), entityId);
    }

    @Transactional(readOnly = true)
    public Optional<FileStorage> getFileById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return fileStorageRepository.findByIdAndDeletedFalse(id)
                .filter(this::canCurrentUserAccess);
    }

    @Transactional
    public void attachFilesToEntity(List<Long> fileIds, String entityType, Long entityId) {
        if (fileIds == null || fileIds.isEmpty() || entityId == null) {
            return;
        }
        String entity;
        if (entityType != null) {
            entity = entityType.trim().toUpperCase();
        } else {
            entity = "BLOCK";
        }
        List<FileStorage> files = fileStorageRepository.findByIdInAndDeletedFalse(fileIds);
        for (FileStorage file : files) {
            assertCanModify(file);
            file.setEntityType(entity);
            file.setEntityId(entityId);
        }
        fileStorageRepository.saveAll(files);
    }

    /**
     * Soft-deletes metadata first, then removes the object. A storage failure leaves an
     * inaccessible orphan that can be retried later without restoring the file to users.
     */
    @Transactional
    public boolean deleteFileRecord(Long fileId) {
        if (fileId == null) {
            return false;
        }

        Optional<FileStorage> fileOpt = fileStorageRepository.findByIdAndDeletedFalse(fileId);
        if (fileOpt.isEmpty()) {
            return false;
        }

        FileStorage fileStorage = fileOpt.get();
        assertCanModify(fileStorage);
        softDelete(fileStorage);
        deleteBinary(fileStorage);
        log.info("File delete completed fileId={} entityType={} entityId={} objectKey={}",
                fileId, fileStorage.getEntityType(), fileStorage.getEntityId(), fileStorage.getObjectKey());
        return true;
    }

    @Transactional
    public void deleteAllFilesForEntity(String entityType, Long entityId) {
        if (entityType == null || entityId == null) {
            return;
        }
        List<FileStorage> files = fileStorageRepository.findByEntityTypeAndEntityId(
                entityType.trim().toUpperCase(), entityId);
        for (FileStorage file : files) {
            if (file.isDeleted()) {
                continue;
            }
            softDelete(file);
            deleteBinary(file);
        }
        if (!files.isEmpty()) {
            log.info("Deleted {} files for entityType={} entityId={}", files.size(), entityType, entityId);
        }
    }

    @Transactional
    public boolean deleteFile(String fileUrl) {
        if (fileUrl == null) {
            return false;
        }
        String payload = fileUrl.trim();
        Long idFromUrl = extractIdFromApplicationUrl(payload);
        if (idFromUrl != null) {
            return deleteFileRecord(idFromUrl);
        }

        String filename = extractFilenameFromUrl(payload);
        if (filename == null || filename.isBlank() || Filenames.containsPathTraversal(filename)) {
            log.warn("Invalid file deletion path rejected");
            return false;
        }

        Optional<FileStorage> matching = fileStorageRepository.findFirstByFileNameAndDeletedFalse(filename);
        if (matching.isPresent()) {
            return deleteFileRecord(matching.get().getId());
        }
        return deleteLegacyPhysicalFile(filename);
    }

    public Resource loadAsResource(Long fileId) {
        FileStorage fileStorage = requireAccessibleFile(fileId);
        if (fileStorage.getObjectKey() != null && !fileStorage.getObjectKey().isBlank()) {
            InputStream stream = objectStorageService.download(fileStorage.getObjectKey());
            return new ObjectStorageResource(stream, fileStorage);
        }
        return loadLegacyFilesystemResource(fileStorage);
    }

    /**
     * Authorizes first, then signs a fresh URL. Image files use the image expiry.
     * Everything else uses the shorter document expiry. The URL is not logged.
     */
    public PresignedDownload createPresignedDownload(Long fileId) {
        FileStorage fileStorage = requireAccessibleFile(fileId);
        if (fileStorage.getObjectKey() == null || fileStorage.getObjectKey().isBlank()) {
            throw new StorageException("File has not been migrated to object storage yet");
        }
        boolean image = fileStorage.isImage();
        Duration expiry;
        if (image) {
            expiry = presignedUrlProperties.imageExpiry();
        } else {
            expiry = presignedUrlProperties.documentExpiry();
        }
        String url;
        if (image) {
            url = objectStorageService.presignedImageUrl(fileStorage.getObjectKey());
        } else {
            url = objectStorageService.presignedDocumentUrl(fileStorage.getObjectKey());
        }
        log.info("Presigned download URL created fileId={} entityType={} entityId={} objectKey={} expirySeconds={}",
                fileId, fileStorage.getEntityType(), fileStorage.getEntityId(), fileStorage.getObjectKey(),
                expiry.toSeconds());
        return new PresignedDownload(url, expiry.toSeconds(), Instant.now().plus(expiry));
    }

    /**
     * A short-lived RustFS URL when the user's browser can fetch it. Empty when
     * the file is still on the legacy disk, the object is an SVG that must keep
     * the sandbox header, or the browser cannot reach RustFS. The caller then
     * streams the bytes itself.
     */
    public Optional<URI> browserLocation(Long fileId, String requestHost, boolean attachment) {
        if (!rustFsBrowserAccess.canBrowserUsePresignedUrl(requestHost)) {
            return Optional.empty();
        }
        FileStorage fileStorage = requireAccessibleFile(fileId);
        String objectKey = fileStorage.getObjectKey();
        if (objectKey == null || objectKey.isBlank()) {
            return Optional.empty();
        }
        String mime = fileStorage.getMimeType();
        if (mime == null || mime.isBlank()) {
            mime = "application/octet-stream";
        }
        if (mime.toLowerCase(Locale.ROOT).contains("svg")) {
            return Optional.empty();
        }
        if (!attachment && fileStorage.isMarkdown()) {
            mime = "text/plain;charset=UTF-8";
        }
        String filename = fileStorage.getOriginalName();
        if (filename == null || filename.isBlank()) {
            filename = fileStorage.getFileName();
        }
        if (filename == null || filename.isBlank()) {
            filename = "dosya";
        }
        ContentDisposition.Builder dispositionBuilder;
        if (attachment) {
            dispositionBuilder = ContentDisposition.attachment();
        } else {
            dispositionBuilder = ContentDisposition.inline();
        }
        String disposition = dispositionBuilder.filename(filename, StandardCharsets.UTF_8).build().toString();
        Duration expiry;
        if (fileStorage.isImage()) {
            expiry = presignedUrlProperties.imageExpiry();
        } else {
            expiry = presignedUrlProperties.documentExpiry();
        }
        String url = objectStorageService.presignedBrowserGet(objectKey, expiry, mime, disposition);
        URI location;
        try {
            location = URI.create(url);
        } catch (IllegalArgumentException ex) {
            log.warn("Presigned URL was not a valid URI fileId={}", fileId);
            return Optional.empty();
        }
        if (!rustFsBrowserAccess.isBrowserSafeUrl(location)) {
            return Optional.empty();
        }
        log.info("Presigned file redirect fileId={} attachment={} expirySeconds={}",
                fileId, attachment, expiry.toSeconds());
        return Optional.of(location);
    }

    /**
     * View model for a page render. Image files receive a new presigned URL.
     * The value is not written back to the database.
     */
    public FileStorageDto toView(FileStorage entity) {
        FileStorageDto dto = FileStorageDto.fromEntity(entity);
        if (dto == null) {
            return null;
        }
        String presignedImageUrl = presignedImageUrlFor(entity);
        if (isBrowserImageUrl(presignedImageUrl)) {
            dto.setPresignedImageUrl(presignedImageUrl);
        }
        return dto;
    }

    /**
     * A new image link for this request, or null when the file is not an image
     * or has not been stored in RustFS yet. The URL is not persisted.
     */
    public String presignedImageUrlFor(FileStorage entity) {
        if (entity == null || !entity.isImage()) {
            return null;
        }
        String objectKey = entity.getObjectKey();
        if (objectKey == null || objectKey.isBlank()) {
            return null;
        }
        String url;
        try {
            url = objectStorageService.presignedImageUrl(objectKey);
        } catch (StoredFileNotFoundException ex) {
            return null;
        }
        if (!isBrowserImageUrl(url)) {
            return null;
        }
        return url;
    }

    private static boolean isBrowserImageUrl(String url) {
        if (url == null) {
            return false;
        }
        return url.startsWith("https://") || url.startsWith("http://");
    }

    public FileStorage requireAccessibleFile(Long fileId) {
        FileStorage fileStorage = fileStorageRepository.findByIdAndDeletedFalse(fileId)
                .orElseThrow(() -> new StoredFileNotFoundException(getMessage("error.file.not_found", fileId)));
        assertCanAccess(fileStorage);
        return fileStorage;
    }

    public DependencyHealth checkStorageHealth() {
        return objectStorageService.checkHealth();
    }

    public String getImagesDirName() {
        return objectStorageService.getBucketName();
    }

    public String getDocumentsDirName() {
        return objectStorageService.getBucketName();
    }

    private String uploadToObjectStorage(
            MultipartFile file, FileUploadValidator.ValidatedUpload validated, String objectKey) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            if (validated.svgBytes() != null) {
                try (DigestInputStream digestStream =
                             new DigestInputStream(new ByteArrayInputStream(validated.svgBytes()), digest)) {
                    objectStorageService.upload(
                            objectKey, digestStream, validated.svgBytes().length, validated.mimeType());
                }
            } else {
                try (InputStream raw = file.getInputStream();
                        DigestInputStream digestStream = new DigestInputStream(raw, digest)) {
                    objectStorageService.upload(objectKey, digestStream, validated.fileSize(), validated.mimeType());
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new StorageException("SHA-256 is not available", e);
        } catch (IOException e) {
            throw new StorageException("Unable to read the uploaded file", e);
        }
    }

    private void softDelete(FileStorage fileStorage) {
        fileStorage.setDeleted(true);
        fileStorage.setDeletedAt(LocalDateTime.now());
        fileStorageRepository.save(fileStorage);
    }

    private void deleteBinary(FileStorage fileStorage) {
        if (fileStorage.getObjectKey() != null && !fileStorage.getObjectKey().isBlank()) {
            try {
                objectStorageService.delete(fileStorage.getObjectKey());
            } catch (Exception e) {
                log.error("File delete failed fileId={} entityType={} entityId={} objectKey={}",
                        fileStorage.getId(), fileStorage.getEntityType(), fileStorage.getEntityId(),
                        fileStorage.getObjectKey(), e);
            }
        }
        deleteLegacyPhysicalFile(fileStorage.getFileName());
    }

    private void deleteStoredObjectQuietly(String objectKey) {
        try {
            objectStorageService.delete(objectKey);
        } catch (Exception e) {
            log.warn("Could not remove orphan object after metadata failure objectKey={}", objectKey, e);
        }
    }

    private boolean canCurrentUserAccess(FileStorage fileStorage) {
        try {
            assertCanAccess(fileStorage);
            return true;
        } catch (FileAccessDeniedException e) {
            return false;
        }
    }

    private void assertCanAccess(FileStorage fileStorage) {
        if (fileStorage.getEntityId() != null) {
            return;
        }
        assertOwnerOrAdmin(fileStorage);
    }

    private void assertCanModify(FileStorage fileStorage) {
        assertCanAccess(fileStorage);
    }

    private void assertOwnerOrAdmin(FileStorage fileStorage) {
        Optional<String> currentUser = SecurityUtils.getCurrentUserLogin();
        if (currentUser.isEmpty()) {
            return;
        }
        if (SecurityUtils.hasRole("ADMIN") || SecurityUtils.hasRole("EXECUTIVE")) {
            return;
        }
        String owner = fileStorage.getAddUserId();
        if (owner != null && !owner.isBlank() && !owner.equalsIgnoreCase(currentUser.get())) {
            throw new FileAccessDeniedException(getMessage("error.file.access_denied"));
        }
    }

    private Resource loadLegacyFilesystemResource(FileStorage fileStorage) {
        Path file = resolveExistingFilePath(fileStorage.getFileName());
        if (file == null || !Files.exists(file)) {
            throw new StoredFileNotFoundException(getMessage("error.file.not_found", fileStorage.getFileName()));
        }
        try {
            Resource resource = new UrlResource(file.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            }
            throw new StorageException("File exists in DB but cannot be read from disk: " + fileStorage.getFileName());
        } catch (MalformedURLException e) {
            throw new StorageException("Error reading file: " + fileStorage.getFileName(), e);
        }
    }

    private boolean deleteLegacyPhysicalFile(String filename) {
        if (filename == null || filename.isBlank() || Filenames.containsPathTraversal(filename)) {
            return false;
        }
        Path file = resolveExistingFilePath(filename);
        if (file == null) {
            return false;
        }
        try {
            return Files.deleteIfExists(file);
        } catch (IOException e) {
            log.error("Failed to delete leftover filesystem file filename={}", filename, e);
            return false;
        }
    }

    private Path resolveExistingFilePath(String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }
        Path mediaRoot = Paths.get(storageProperties.getMediaDir());
        Path uploadRoot = Paths.get(storageProperties.getUploadDir());
        Path[] candidates = new Path[]{
                mediaRoot.resolve("images").resolve(filename),
                mediaRoot.resolve("documents").resolve(filename),
                mediaRoot.resolve(filename),
                uploadRoot.resolve(filename)
        };
        for (Path candidate : candidates) {
            Path normalized = candidate.normalize().toAbsolutePath();
            if (Files.exists(normalized)) {
                return normalized;
            }
        }
        return null;
    }

    private Long extractIdFromApplicationUrl(String fileUrl) {
        for (String prefix : List.of(
                Constants.FILE_VIEW_URL_PREFIX,
                Constants.FILE_DOWNLOAD_URL_PREFIX,
                "/api/upload/")) {
            if (fileUrl.startsWith(prefix)) {
                String remainder = fileUrl.substring(prefix.length());
                if (remainder.matches("^\\d+$")) {
                    return Long.parseLong(remainder);
                }
            }
        }
        return null;
    }

    private String extractFilenameFromUrl(String fileUrl) {
        if (fileUrl.startsWith(Constants.MEDIA_IMAGES_URL_PREFIX)) {
            return fileUrl.substring(Constants.MEDIA_IMAGES_URL_PREFIX.length());
        } else if (fileUrl.startsWith(Constants.MEDIA_DOCUMENTS_URL_PREFIX)) {
            return fileUrl.substring(Constants.MEDIA_DOCUMENTS_URL_PREFIX.length());
        } else if (fileUrl.startsWith(Constants.MEDIA_URL_PREFIX)) {
            return fileUrl.substring(Constants.MEDIA_URL_PREFIX.length());
        } else if (fileUrl.startsWith(Constants.UPLOADS_URL_PREFIX)) {
            return fileUrl.substring(Constants.UPLOADS_URL_PREFIX.length());
        }
        return fileUrl;
    }

    private static final class ObjectStorageResource extends InputStreamResource {
        private final FileStorage fileStorage;

        private ObjectStorageResource(InputStream inputStream, FileStorage fileStorage) {
            super(inputStream);
            this.fileStorage = fileStorage;
        }

        @Override
        public String getFilename() {
            return fileStorage.getOriginalName();
        }

        @Override
        public long contentLength() {
            if (fileStorage.getFileSize() != null) {
                return fileStorage.getFileSize();
            }
            return -1L;
        }
    }

    /**
     * Files attached to a record as DTOs, with a presigned image URL where one is available.
     *
     * @param entityType owning entity type
     * @param entityId   owning entity id
     * @return file DTOs in storage order
     */
    @Transactional(readOnly = true)
    public List<FileStorageDto> getFileViewsForEntity(String entityType, Long entityId) {
        List<FileStorageDto> views = new ArrayList<>();
        for (FileStorage file : getFilesForEntity(entityType, entityId)) {
            FileStorageDto dto = FileStorageDto.fromEntity(file);
            if (dto == null) {
                views.add(null);
                continue;
            }
            String presignedImageUrl = presignedImageUrlFor(file);
            if (presignedImageUrl != null) {
                dto.setPresignedImageUrl(presignedImageUrl);
            }
            views.add(dto);
        }
        return views;
    }

    /**
     * Same access check as {@code requireAccessibleFile}, returning the file metadata as a DTO.
     *
     * @param id file id
     * @return file metadata
     */
    @Transactional(readOnly = true)
    public FileStorageDto requireAccessibleFileView(Long id) {
        return FileStorageDto.fromEntity(requireAccessibleFile(id));
    }

    /**
     * Stores an upload and returns its metadata as a DTO.
     *
     * @param file       the upload
     * @param entityType owning entity type
     * @param entityId   owning entity id
     * @return file metadata
     * @throws IOException when the bytes cannot be stored
     */
    @Transactional
    public FileStorageDto storeFileView(MultipartFile file, String entityType, Long entityId)
            throws IOException {
        return FileStorageDto.fromEntity(storeFile(file, entityType, entityId));
    }
}
