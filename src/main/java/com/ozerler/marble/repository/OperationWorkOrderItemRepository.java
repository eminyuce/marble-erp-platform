package com.ozerler.marble.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.OperationWorkOrderItem;

@Repository
public interface OperationWorkOrderItemRepository extends BaseRepository<OperationWorkOrderItem, Long> {

    List<OperationWorkOrderItem> findByWorkOrderIdOrderByItemOrderAscIdAsc(Long workOrderId);

    void deleteByWorkOrderId(Long workOrderId);
}
