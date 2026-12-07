package com.ozerler.marble.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.SystemSetting;

@Repository
public interface SystemSettingRepository extends BaseRepository<SystemSetting, Long> {
    Optional<SystemSetting> findByKey(String key);

    List<SystemSetting> findByCategory(String category);
}
