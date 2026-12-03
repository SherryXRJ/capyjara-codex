package com.capyjara.authorizationserver.config;

import com.alicp.jetcache.anno.config.EnableMethodCache;
import com.capyjara.common.cache.CommonCacheConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration(proxyBeanMethods = false)
@Import(CommonCacheConfiguration.class)
@EnableMethodCache(basePackages = "com.capyjara.authorizationserver.service.dictionary", proxyTargetClass = true)
public class DictionaryCacheConfiguration {}
