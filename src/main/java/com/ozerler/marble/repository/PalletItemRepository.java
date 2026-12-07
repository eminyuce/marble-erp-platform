package com.ozerler.marble.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.Pallet;
import com.ozerler.marble.model.PalletItem;

@Repository
public interface PalletItemRepository extends BaseRepository<PalletItem, Long> {
    List<PalletItem> findByPalletId(Long palletId);

    List<PalletItem> findByMaterialLotId(Long materialLotId);

    @EntityGraph(attributePaths = {"pallet", "materialLot"})
    List<PalletItem> findByMaterialLotIdIn(Collection<Long> materialLotIds);

    @EntityGraph(attributePaths = {"pallet", "materialLot"})
    List<PalletItem> findByPalletIn(Collection<Pallet> pallets);
}
