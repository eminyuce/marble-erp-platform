package com.ozerler.marble.repository;

import java.util.List;

import com.ozerler.marble.model.MediaAssociation;

public interface MediaAssociationRepository extends BaseRepository<MediaAssociation, Long> {

    List<MediaAssociation> findByEntityTypeAndEntityIdAndAssociationType(
            String entityType, Long entityId, String associationType);

    long countByMediaAssetId(Long mediaAssetId);

    boolean existsByMediaAssetId(Long mediaAssetId);
}
