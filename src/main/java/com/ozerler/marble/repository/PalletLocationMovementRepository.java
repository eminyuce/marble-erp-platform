package com.ozerler.marble.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.PalletLocationMovement;

@Repository
public interface PalletLocationMovementRepository extends BaseRepository<PalletLocationMovement, Long> {

    @EntityGraph(attributePaths = {"fromLocation", "toLocation"})
    List<PalletLocationMovement> findByPalletIdOrderByCreatedDateDesc(Long palletId);
}
