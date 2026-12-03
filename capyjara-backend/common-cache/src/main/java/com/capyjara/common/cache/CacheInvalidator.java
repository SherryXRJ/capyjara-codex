package com.capyjara.common.cache;

import java.util.Arrays;
import java.util.List;

import com.alicp.jetcache.Cache;
import com.alicp.jetcache.CacheManager;
import com.alicp.jetcache.CacheResultCode;
import com.alicp.jetcache.anno.support.ConfigMap;
import com.alicp.jetcache.anno.support.ConfigProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

public class CacheInvalidator {

    private static final Logger logger = LoggerFactory.getLogger(CacheInvalidator.class);
    private static final int MAX_ATTEMPTS = 3;
    private final CacheManager manager;
    private final ConfigProvider provider;
    private final ConfigMap configMap;

    public CacheInvalidator(CacheManager manager, ConfigProvider provider, ConfigMap configMap) {
        this.manager = manager;
        this.provider = provider;
        this.configMap = configMap;
    }

    public void evictAfterCommit(String cacheName, String... keys) {
        List<String> distinctKeys = Arrays.stream(keys).distinct().toList();
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evict(cacheName, distinctKeys);
                }
            });
        } else {
            evict(cacheName, distinctKeys);
        }
    }

    private Cache<String, ?> resolve(String name) {
        Cache<String, ?> cache = manager.getCache("default", name);
        if (cache == null) {
            var definition = configMap.getByCacheName("default", name);
            if (definition == null) {
                throw new IllegalStateException("No @Cached definition found for cache " + name);
            }
            cache = provider.newContext(manager).__createOrGetCache(definition, "default", name);
        }
        return cache;
    }

    private void evict(String cacheName, List<String> keys) {
        for (String key : keys) {
            for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
                try {
                    var result = resolve(cacheName).REMOVE(key);
                    CacheResultCode code = result.getResultCode();
                    if (code == CacheResultCode.SUCCESS || code == CacheResultCode.NOT_EXISTS) {
                        break;
                    }
                    logger.warn("Cache eviction failed for {}, attempt {}/{}, result {}",
                            cacheName, attempt, MAX_ATTEMPTS, code);
                } catch (RuntimeException exception) {
                    logger.warn("Cache eviction failed for {}, attempt {}/{} ({})",
                            cacheName, attempt, MAX_ATTEMPTS, exception.getClass().getSimpleName());
                }
                if (attempt == MAX_ATTEMPTS) {
                    logger.error("Cache eviction exhausted for {}; entry will expire by TTL", cacheName);
                }
            }
        }
    }
}
