package com.ozerler.marble.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ozerler.marble.model.SystemSetting;
import com.ozerler.marble.repository.SystemSettingRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class SettingService extends AbstractService {

    private final SystemSettingRepository settingRepository;

    @Cacheable(value = "settings", key = "'allSettingsMap'")
    @Transactional(readOnly = true)
    public Map<String, String> getAllSettingsAsMap() {
        List<SystemSetting> all = BoundedReads.all(settingRepository);
        Map<String, String> map = new HashMap<>();
        for (SystemSetting s : all) {
            map.put(s.getKey(), s.getValue());
        }
        return map;
    }

    @Transactional(readOnly = true)
    public List<SystemSetting> getAllSettings() {
        return BoundedReads.all(settingRepository);
    }

    @Cacheable(value = "settings", key = "#key")
    @Transactional(readOnly = true)
    public String getSettingValue(String key) {
        return settingRepository.findByKey(key)
                .map(setting -> setting.getValue())
                .orElse(null);
    }

    public String getSetting(String key, String defaultValue) {
        String val = getSettingValue(key);
        if (val != null) {
            return val;
        }
        return defaultValue;
    }

    @Transactional(readOnly = true)
    public boolean getBooleanSetting(String key, boolean defaultValue) {
        String val = getSetting(key, String.valueOf(defaultValue));
        return "true".equalsIgnoreCase(val) || "1".equals(val);
    }

    @CacheEvict(value = "settings", allEntries = true)
    @Transactional
    public void saveSetting(String key, String value, String category, String description) {
        Optional<SystemSetting> existing = settingRepository.findByKey(key);
        SystemSetting setting = existing.orElseGet(() -> SystemSetting.builder()
                .key(key)
                .category(Objects.requireNonNullElse(category, "GENERAL"))
                .description(description)
                .build());

        setting.setValue(value);
        if (category != null) {
            setting.setCategory(category);
        }
        if (description != null) {
            setting.setDescription(description);
        }
        settingRepository.save(setting);
        log.info("System setting saved: {} = {}", key, SettingValueMask.display(key, value));
    }

    /**
     * Removes a setting row if it exists and evicts the settings cache.
     *
     * @param key setting key to delete
     */
    @CacheEvict(value = "settings", allEntries = true)
    @Transactional
    public void deleteSetting(String key) {
        settingRepository.findByKey(key).ifPresent(settingRepository::delete);
        log.info("System setting deleted: {}", key);
    }

    @CacheEvict(value = "settings", allEntries = true)
    @Transactional
    public void updateSettings(Map<String, String> settings) {
        settings.forEach((k, v) -> {
            Optional<SystemSetting> opt = settingRepository.findByKey(k);
            if (opt.isPresent()) {
                SystemSetting s = opt.get();
                s.setValue(v);
                settingRepository.save(s);
            } else {
                saveSetting(k, v, "GENERAL", null);
            }
        });
    }
}
