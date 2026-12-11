package com.ozerler.marble.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Links a media asset to an ERP record. The same asset can belong to several records.
 * entity_type and entity_id match the file_storage association style because one
 * foreign key cannot point at every business table.
 */
@Entity
@Table(
        name = "media_association",
        uniqueConstraints = @UniqueConstraint(
                columnNames = {"media_asset_id", "entity_type", "entity_id", "association_type"}))
@Getter
@Setter
@NoArgsConstructor
public class MediaAssociation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "media_asset_id", nullable = false)
    private MediaAsset mediaAsset;

    @Column(name = "entity_type", nullable = false, length = 50)
    private String entityType;

    @Column(name = "entity_id", nullable = false)
    private Long entityId;

    @Column(name = "association_type", nullable = false, length = 50)
    private String associationType;
}
