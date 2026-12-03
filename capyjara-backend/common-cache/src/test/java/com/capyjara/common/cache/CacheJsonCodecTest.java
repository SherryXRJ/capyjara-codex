package com.capyjara.common.cache;

import static org.assertj.core.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.alicp.jetcache.CacheValueHolder;
import org.junit.jupiter.api.Test;

class CacheJsonCodecTest {

    public record Option(String value, String label) implements CacheJsonValue {}

    public record Unsupported(String secret) {}

    private final CacheJsonCodec codec = new CacheJsonCodec();

    @Test
    void restoresImmutableListOfRecordsAndHolderLifetime() {
        var holder = new CacheValueHolder<>(List.of(new Option("ENABLED", "启用")), 60_000);
        byte[] bytes = codec.encode(holder);
        assertThat(new String(bytes, StandardCharsets.UTF_8)).contains("启用", "expireTime");
        var restored = (CacheValueHolder<?>) codec.decode(bytes);
        assertThat(restored.getValue()).isEqualTo(holder.getValue());
        assertThat(restored.getExpireTime()).isEqualTo(holder.getExpireTime());
        assertThat(restored.getAccessTime()).isEqualTo(holder.getAccessTime());
    }

    @Test
    void restoresEmptyList() {
        var restored = (CacheValueHolder<?>) codec.decode(codec.encode(new CacheValueHolder<>(List.of(), 60_000)));
        assertThat(restored.getValue()).isEqualTo(List.of());
    }

    @Test
    void rejectsUnapprovedDtoAndMalformedJson() {
        byte[] bytes = codec.encode(new CacheValueHolder<>(List.of(new Unsupported("test")), 60_000));
        assertThatThrownBy(() -> codec.decode(bytes)).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> codec.decode("invalid".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(RuntimeException.class);
    }
}
