package com.capyjara.common.cache;

import java.util.Map;
import java.util.concurrent.TimeUnit;

import com.alicp.jetcache.anno.support.GlobalCacheConfig;
import com.alicp.jetcache.anno.support.JetCacheBaseBeans;
import com.alicp.jetcache.redis.springdata.RedisSpringDataCacheBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.connection.RedisConnectionFactory;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CacheProperties.class)
@Import(JetCacheBaseBeans.class)
public class CommonCacheConfiguration {

    @Bean
    CacheJsonCodec cacheJsonCodec() {
        return new CacheJsonCodec();
    }

    @Bean
    GlobalCacheConfig globalCacheConfig(RedisConnectionFactory connectionFactory,
            CacheProperties properties, CacheJsonCodec codec) {
        if (properties.getDefaultTtl() == null || properties.getDefaultTtl().toMillis() < 1
                || properties.getStatisticsIntervalMinutes() < 0) {
            throw new IllegalArgumentException("Cache TTL must be positive and statistics interval nonnegative");
        }
        var builder = RedisSpringDataCacheBuilder.createBuilder()
                .connectionFactory(connectionFactory)
                .keyConvertor(key -> key)
                .valueEncoder(codec::encode)
                .valueDecoder(codec::decode)
                .expireAfterWrite(properties.getDefaultTtl().toMillis(), TimeUnit.MILLISECONDS);
        var config = new GlobalCacheConfig();
        config.setAreaInCacheName(false);
        config.setLocalCacheBuilders(Map.of());
        config.setRemoteCacheBuilders(Map.of("default", builder));
        config.setStatIntervalMinutes(properties.getStatisticsIntervalMinutes());
        return config;
    }

    @Bean
    CacheInvalidator cacheInvalidator(com.alicp.jetcache.CacheManager manager,
            com.alicp.jetcache.anno.support.ConfigProvider provider,
            com.alicp.jetcache.anno.support.ConfigMap configMap) {
        return new CacheInvalidator(manager, provider, configMap);
    }
}
