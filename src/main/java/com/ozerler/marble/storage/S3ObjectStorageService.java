package com.ozerler.marble.storage;

import java.io.InputStream;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

import jakarta.annotation.PostConstruct;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.ozerler.marble.config.ObjectStorageProperties;
import com.ozerler.marble.config.PresignedUrlProperties;
import com.ozerler.marble.dto.DependencyHealth;
import com.ozerler.marble.dto.StoredObjectMetadata;
import com.ozerler.marble.exception.StorageException;
import com.ozerler.marble.exception.StoredFileNotFoundException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.storage.type", havingValue = "rustfs", matchIfMissing = true)
public class S3ObjectStorageService implements ObjectStorageService {

    private static final String HEALTH_PROBE_PREFIX = ".health-probe/";
    private static final int HTTP_NOT_FOUND = 404;
    private static final Duration DEFAULT_HEALTH_FAILURE_LOG_INTERVAL = Duration.ofMinutes(5);
    private static final Pattern SENSITIVE_VALUE = Pattern.compile(
            "(?i)(secret|password|passwd|pwd|token|credential|signature|awsaccesskeyid|"
                    + "access[_-]?key|x-amz-credential|x-amz-signature)\s*([=:]\s*)([^\s&;]+)");

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final ObjectStorageProperties storageProperties;
    private final PresignedUrlProperties presignedUrlProperties;

    private Clock clock = Clock.systemUTC();
    private Duration healthFailureLogInterval = DEFAULT_HEALTH_FAILURE_LOG_INTERVAL;
    private final AtomicBoolean lastHealthOk = new AtomicBoolean(true);
    private final AtomicLong lastFailureLogMillis = new AtomicLong(0);

    @PostConstruct
    public void initialize() {
        ensureBucketExists();
    }

    @Override
    public void ensureBucketExists() {
        String bucket = getBucketName();
        try {
            s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
            log.info("Object storage bucket is available bucket={}", bucket);
        } catch (NoSuchBucketException notFound) {
            createPrivateBucket(bucket);
        } catch (S3Exception e) {
            if (e.statusCode() == HTTP_NOT_FOUND) {
                createPrivateBucket(bucket);
                return;
            }
            throw new StorageException("Unable to verify object storage bucket", e);
        }
    }

    @Override
    public void upload(String objectKey, InputStream inputStream, long contentLength, String contentType) {
        validateObjectKey(objectKey);
        String bucket = getBucketName();
        try {
            PutObjectRequest.Builder request = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .contentLength(contentLength);
            if (contentType != null && !contentType.isBlank()) {
                request.contentType(contentType);
            }
            s3Client.putObject(request.build(), RequestBody.fromInputStream(inputStream, contentLength));
            log.info("Object upload completed objectKey={} contentLength={}", objectKey, contentLength);
        } catch (S3Exception e) {
            log.error("Object upload failed objectKey={}", objectKey, e);
            throw new StorageException("Unable to store the uploaded file", e);
        }
    }

    @Override
    public InputStream download(String objectKey) {
        validateObjectKey(objectKey);
        try {
            return s3Client.getObject(GetObjectRequest.builder()
                    .bucket(getBucketName())
                    .key(objectKey)
                    .build());
        } catch (NoSuchKeyException e) {
            throw new StoredFileNotFoundException("Stored object was not found: " + objectKey);
        } catch (S3Exception e) {
            if (e.statusCode() == HTTP_NOT_FOUND) {
                throw new StoredFileNotFoundException("Stored object was not found: " + objectKey);
            }
            log.error("Object download failed objectKey={}", objectKey, e);
            throw new StorageException("Unable to download the requested file", e);
        }
    }

    @Override
    public void delete(String objectKey) {
        validateObjectKey(objectKey);
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(getBucketName())
                    .key(objectKey)
                    .build());
            log.info("Object delete completed objectKey={}", objectKey);
        } catch (S3Exception e) {
            log.error("Object delete failed objectKey={}", objectKey, e);
            throw new StorageException("Unable to delete the stored file", e);
        }
    }

    @Override
    public boolean exists(String objectKey) {
        validateObjectKey(objectKey);
        try {
            s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(getBucketName())
                    .key(objectKey)
                    .build());
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            if (e.statusCode() == HTTP_NOT_FOUND) {
                return false;
            }
            throw new StorageException("Unable to check whether the stored file exists", e);
        }
    }

    @Override
    public String createPresignedUrl(String objectKey, Duration expiration) {
        return presignedUrl(objectKey, expiration);
    }

    @Override
    public String presignedImageUrl(String objectKey) {
        return presignedUrl(objectKey, presignedUrlProperties.imageExpiry(), contentTypeForImageKey(objectKey), null);
    }

    @Override
    public String presignedDocumentUrl(String objectKey) {
        return presignedUrl(objectKey, presignedUrlProperties.documentExpiry(), null, null);
    }

    @Override
    public String presignedBrowserGet(
            String objectKey,
            Duration expiration,
            String responseContentType,
            String responseContentDisposition) {
        return presignedUrl(objectKey, expiration, responseContentType, responseContentDisposition);
    }

    /**
     * Signs a GET against the public-endpoint presigner. The signature query is
     * the secret: this method logs the object key only, never the URL.
     */
    private String presignedUrl(String objectKey, Duration expiration) {
        return presignedUrl(objectKey, expiration, null, null);
    }

    private String presignedUrl(
            String objectKey,
            Duration expiration,
            String responseContentType,
            String responseContentDisposition) {
        validateObjectKey(objectKey);
        Duration ttl;
        if (expiration != null) {
            ttl = expiration;
        } else {
            ttl = storageProperties.getPresignedUrlExpiry();
        }
        try {
            GetObjectRequest.Builder getObject = GetObjectRequest.builder()
                    .bucket(getBucketName())
                    .key(objectKey);
            if (responseContentType != null && !responseContentType.isBlank()) {
                getObject.responseContentType(responseContentType);
            }
            if (responseContentDisposition != null && !responseContentDisposition.isBlank()) {
                getObject.responseContentDisposition(responseContentDisposition);
            }
            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(ttl)
                    .getObjectRequest(getObject.build())
                    .build();
            return s3Presigner.presignGetObject(presignRequest).url().toString();
        } catch (S3Exception e) {
            log.error("Presigned URL generation failed objectKey={}", objectKey, e);
            throw new StorageException("Unable to create a download link", e);
        }
    }

    /**
     * Images get a response content type when the key extension identifies one.
     * Unknown extensions omit the override and keep the stored object metadata.
     */
    static String contentTypeForImageKey(String objectKey) {
        String lower = objectKey.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.endsWith(".gif")) {
            return "image/gif";
        }
        if (lower.endsWith(".webp")) {
            return "image/webp";
        }
        if (lower.endsWith(".bmp")) {
            return "image/bmp";
        }
        if (lower.endsWith(".svg")) {
            return "image/svg+xml";
        }
        return null;
    }

    @Override
    public DependencyHealth checkHealth() {
        String bucket = getBucketName();
        String probeKey = HEALTH_PROBE_PREFIX + UUID.randomUUID();
        try {
            s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
            byte[] probe = "health-check-ok".getBytes();
            s3Client.putObject(
                    PutObjectRequest.builder().bucket(bucket).key(probeKey).contentLength((long) probe.length).build(),
                    RequestBody.fromBytes(probe));
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(probeKey).build());
            markHealthRecovered(bucket);
            return DependencyHealth.up();
        } catch (Exception e) {
            logHealthFailure(bucket, e);
            return DependencyHealth.down("RustFS erişilemiyor");
        }
    }

    void setClock(Clock healthClock) {
        this.clock = healthClock;
    }

    void setHealthFailureLogInterval(Duration interval) {
        this.healthFailureLogInterval = interval;
    }

    private void markHealthRecovered(String bucket) {
        if (lastHealthOk.compareAndSet(false, true)) {
            log.info("Object storage health check recovered bucket={}", bucket);
        }
    }

    private void logHealthFailure(String bucket, Exception exception) {
        String exceptionType = exception.getClass().getName();
        String safeMessage = sanitizeHealthMessage(exception.getMessage());
        boolean firstFailure = lastHealthOk.compareAndSet(true, false);
        long now = clock.millis();
        if (shouldLogFailure(firstFailure, now)) {
            lastFailureLogMillis.set(now);
            log.error(
                    "Object storage health check failed bucket={} cause={}: {}",
                    bucket,
                    exceptionType,
                    safeMessage,
                    exception);
            return;
        }
        log.debug(
                "Object storage health check still failing bucket={} cause={}: {}",
                bucket,
                exceptionType,
                safeMessage);
    }

    private boolean shouldLogFailure(boolean firstFailure, long now) {
        if (firstFailure) {
            return true;
        }
        return now - lastFailureLogMillis.get() >= healthFailureLogInterval.toMillis();
    }

    static String sanitizeHealthMessage(String message) {
        if (message == null || message.isBlank()) {
            return "";
        }
        return SENSITIVE_VALUE.matcher(message).replaceAll("$1$2***");
    }

    @Override
    public String getBucketName() {
        return storageProperties.getRustfs().getBucket();
    }

    @Override
    public List<StoredObjectMetadata> listObjects(String prefix) {
        String bucket = getBucketName();
        List<StoredObjectMetadata> result = new ArrayList<>();
        try {
            ListObjectsV2Request.Builder reqBuilder = ListObjectsV2Request.builder().bucket(bucket);
            if (prefix != null && !prefix.isBlank()) {
                reqBuilder.prefix(prefix);
            }
            ListObjectsV2Response response = s3Client.listObjectsV2(reqBuilder.build());
            for (S3Object s3Object : response.contents()) {
                result.add(StoredObjectMetadata.builder()
                        .key(s3Object.key())
                        .sizeBytes(s3Object.size())
                        .lastModified(s3Object.lastModified())
                        .build());
            }
            return result;
        } catch (S3Exception e) {
            log.error("Object listing failed bucket={} prefix={}", bucket, prefix, e);
            throw new StorageException("Unable to list stored objects", e);
        }
    }

    private void createPrivateBucket(String bucket) {
        try {
            s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
            log.info("Created private object storage bucket={}", bucket);
        } catch (S3Exception e) {
            throw new StorageException("Unable to create object storage bucket", e);
        }
    }

    private static void validateObjectKey(String objectKey) {
        if (objectKey == null || objectKey.isBlank() || objectKey.contains("..")) {
            throw new StorageException("Invalid object storage key");
        }
    }
}
