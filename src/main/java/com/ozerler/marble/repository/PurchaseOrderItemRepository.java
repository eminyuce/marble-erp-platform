package com.ozerler.marble.repository;

import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.PurchaseOrderItem;

@Repository
public interface PurchaseOrderItemRepository extends BaseRepository<PurchaseOrderItem, Long> {
}
