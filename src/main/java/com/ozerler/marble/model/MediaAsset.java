package com.ozerler.marble.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import com.ozerler.marble.media.MediaCategory;
import com.ozerler.marble.media.MediaStatus;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Metadata for one object in the existing RustFS bucket.
 * The binary is not stored in PostgreSQL.
 */
@Entity
@Table(
        name = "media_asset",
        uniqueConstraints = @UniqueConstraint(columnNames = {"bucket_name", "object_key"}))
@Getter
@Setter
@NoArgsConstructor
public class MediaAsset extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "object_key", nullable = false, length = 500)
    private String objectKey;

    @Column(name = "bucket_name", nullable = false, length = 100)
    private String bucketName;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "stored_filename", nullable = false, length = 255)
    private String storedFilename;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "file_extension", nullable = false, length = 16)
    private String fileExtension;

    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @Enumerated(EnumType.STRING)
    @Column(name = "media_category", nullable = false, length = 32)
    private MediaCategory mediaCategory;

    @Column(name = "storage_provider", nullable = false, length = 32)
    private String storageProvider;

    @Column(length = 64)
    private String checksum;

    @Column(name = "owner_id", nullable = false, length = 128)
    private String ownerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private MediaStatus status;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;
}
