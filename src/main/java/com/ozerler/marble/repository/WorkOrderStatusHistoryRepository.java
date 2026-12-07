package com.ozerler.marble.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.WorkOrderStatusHistory;

@Repository
public interface WorkOrderStatusHistoryRepository extends BaseRepository<WorkOrderStatusHistory, Long> {
    List<WorkOrderStatusHistory> findByWorkOrderIdOrderByChangedAtDesc(Long workOrderId);
}
