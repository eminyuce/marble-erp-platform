package com.ozerler.marble.config;

import java.time.Duration;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.ozerler.marble.common.Constants;

/**
 * In-process cache for lookups that every list repeats: settings, email
 * templates, quarries, and cost centers. Entries expire and the map is
 * bounded, so a missed eviction cannot grow the heap. Writes still evict.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    private static final int MAXIMUM_ENTRIES = 500;
    private static final Duration EXPIRE_AFTER_WRITE = Duration.ofMinutes(10);

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager(
                Constants.CACHE_SETTINGS,
                Constants.CACHE_EMAIL_TEMPLATES,
                Constants.CACHE_QUARRIES,
                Constants.CACHE_COST_CENTERS,
                Constants.CACHE_RATE_LIMIT_SETTINGS);
        cacheManager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(MAXIMUM_ENTRIES)
                .expireAfterWrite(EXPIRE_AFTER_WRITE));
        return cacheManager;
    }
}
