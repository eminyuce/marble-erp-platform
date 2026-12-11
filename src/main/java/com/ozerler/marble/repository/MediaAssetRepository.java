package com.ozerler.marble.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.ozerler.marble.media.MediaStatus;
import com.ozerler.marble.model.MediaAsset;

public interface MediaAssetRepository extends JpaRepository<MediaAsset, Long> {

    Page<MediaAsset> findByOwnerIdAndStatusNot(String ownerId, MediaStatus status, Pageable pageable);

    Page<MediaAsset> findByStatusNot(MediaStatus status, Pageable pageable);

    List<MediaAsset> findByStatusInAndUpdatedDateBefore(List<MediaStatus> statuses, LocalDateTime cutoff);
}
