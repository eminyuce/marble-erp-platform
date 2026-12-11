package com.ozerler.marble.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ozerler.marble.model.MediaAssociation;

public interface MediaAssociationRepository extends JpaRepository<MediaAssociation, Long> {

    List<MediaAssociation> findByEntityTypeAndEntityIdAndAssociationType(
            String entityType, Long entityId, String associationType);

    long countByMediaAssetId(Long mediaAssetId);

    boolean existsByMediaAssetId(Long mediaAssetId);
}
