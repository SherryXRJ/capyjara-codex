package com.capyjara.common.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.alicp.jetcache.anno.CacheType;
import com.alicp.jetcache.anno.Cached;
import com.alicp.jetcache.anno.config.EnableMethodCache;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;

class JetCacheFallbackTest {

    @Test
    void failedReadsAndWritesStillReturnLoaderResult() {
        RedisConnectionFactory factory = mock(RedisConnectionFactory.class);
        RedisConnection connection = mock(RedisConnection.class);
        when(factory.getConnection()).thenReturn(connection);
        when(connection.get(any(byte[].class))).thenThrow(new IllegalStateException("test unavailable"));
        when(connection.pSetEx(any(), anyLong(), any())).thenThrow(new IllegalStateException("test unavailable"));
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(RedisConnectionFactory.class, () -> factory);
            context.register(CacheTestConfiguration.class);
            context.refresh();
            var loader = context.getBean(Loader.class);
            assertThat(loader.load("STATUS")).containsExactly("ENABLED");
            assertThat(loader.load("STATUS")).containsExactly("ENABLED");
            assertThat(loader.callCount()).isEqualTo(2);
            verify(connection, times(2)).pSetEx(any(), anyLong(), any());
        }
    }

    @Test
    void annotationTtlOverridesGlobalDefaultAndEvictionCanRunBeforeFirstRead() {
        RedisConnectionFactory factory = mock(RedisConnectionFactory.class);
        RedisConnection connection = mock(RedisConnection.class);
        when(factory.getConnection()).thenReturn(connection);
        when(connection.del(any(byte[].class))).thenReturn(1L);
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                    new org.springframework.core.env.MapPropertySource("test",
                            java.util.Map.of("capyjara.cache.default-ttl", "9s")));
            context.registerBean(RedisConnectionFactory.class, () -> factory);
            context.register(CacheTestConfiguration.class);
            context.refresh();
            var manager = context.getBean(com.alicp.jetcache.CacheManager.class);
            assertThat(manager.getCache("example:")).isNull();
            context.getBean(CacheInvalidator.class).evictAfterCommit("example:", "never-read");
            verify(connection).del(any(byte[].class));
            assertThat(manager.getCache("example:")).isNotNull();

            var loader = context.getBean(Loader.class);
            loader.load("default");
            loader.loadShort("override");
            verify(connection).pSetEx(any(), eq(9_000L), any());
            verify(connection).pSetEx(any(), eq(2_000L), any());
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Import(CommonCacheConfiguration.class)
    @EnableMethodCache(basePackages = "com.capyjara.common.cache", proxyTargetClass = true)
    static class CacheTestConfiguration {
        @Bean
        Loader loader() {
            return new Loader();
        }
    }

    static class Loader {
        private final AtomicInteger calls = new AtomicInteger();

        public int callCount() {
            return calls.get();
        }

        @Cached(name = "short:", key = "args[0]", cacheType = CacheType.REMOTE, expire = 2)
        public String loadShort(String code) {
            return "short";
        }

        @Cached(name = "example:", key = "args[0]", cacheType = CacheType.REMOTE)
        public List<String> load(String code) {
            calls.incrementAndGet();
            return List.of("ENABLED");
        }
    }
}
