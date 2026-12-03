package com.capyjara.common.cache;

import java.util.ArrayList;
import java.util.List;

import com.alicp.jetcache.CacheValueHolder;
import tools.jackson.databind.DefaultTyping;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;

/** Jackson 3 codec for JetCache's holder and explicitly supported application values. */
public final class CacheJsonCodec {

    private final JsonMapper mapper = JsonMapper.builder()
            .activateDefaultTyping(BasicPolymorphicTypeValidator.builder()
                    .allowIfSubType(CacheJsonValue.class)
                    .allowIfSubType(ArrayList.class)
                    .build(), DefaultTyping.NON_FINAL_AND_RECORDS)
            .build();

    public byte[] encode(Object value) {
        if (!(value instanceof CacheValueHolder<?> holder)) {
            throw new IllegalArgumentException("Cache value must be wrapped in a JetCache holder");
        }
        // Stable collection type keeps immutable List implementations out of persisted type metadata.
        Object normalized = holder.getValue() instanceof List<?> list
                ? new ArrayList<>(list) : holder.getValue();
        return mapper.writeValueAsBytes(new Payload(normalized, holder.getExpireTime(), holder.getAccessTime()));
    }

    public Object decode(byte[] bytes) {
        Payload payload = mapper.readValue(bytes, Payload.class);
        CacheValueHolder<Object> holder = new CacheValueHolder<>();
        holder.setValue(payload.value());
        holder.setExpireTime(payload.expireTime());
        holder.setAccessTime(payload.accessTime());
        return holder;
    }

    private record Payload(Object value, long expireTime, long accessTime) implements CacheJsonValue {}
}
