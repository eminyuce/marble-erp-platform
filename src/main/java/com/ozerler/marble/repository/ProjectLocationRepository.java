package com.ozerler.marble.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.ProjectLocation;

@Repository
public interface ProjectLocationRepository extends BaseRepository<ProjectLocation, Long> {
    List<ProjectLocation> findByProjectId(Long projectId);

    List<ProjectLocation> findByProjectIdAndParentIsNull(Long projectId);
}
