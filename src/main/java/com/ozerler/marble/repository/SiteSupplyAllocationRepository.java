package com.ozerler.marble.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.SiteSupplyAllocation;

@Repository
public interface SiteSupplyAllocationRepository extends BaseRepository<SiteSupplyAllocation, Long> {
    List<SiteSupplyAllocation> findByStonePlanId(Long stonePlanId);
}
