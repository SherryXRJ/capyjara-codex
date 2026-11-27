package com.capyjara.authorizationserver.authentication;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.List;

import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class RedisLoginAttemptService {

    private static final String KEY_PREFIX = "as:login:failure:";
    private static final String LOCK_PREFIX = "as:login:lock:";
    private static final DefaultRedisScript<Long> RECORD_FAILURE_SCRIPT = new DefaultRedisScript<>(
            "local failures = redis.call('INCR', KEYS[1]); "
                    + "if failures == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]); end; "
                    + "if failures >= tonumber(ARGV[2]) then "
                    + "redis.call('SET', KEYS[2], '1', 'EX', ARGV[1]); "
                    + "redis.call('DEL', KEYS[1]); end; "
                    + "return failures",
            Long.class);

    private final StringRedisTemplate redisTemplate;

    public RedisLoginAttemptService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public boolean isLocked(String account) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(lockKey(account)));
    }

    public void recordFailure(String account, int threshold, Duration lockDuration) {
        redisTemplate.execute(
                RECORD_FAILURE_SCRIPT,
                List.of(failureKey(account), lockKey(account)),
                String.valueOf(lockDuration.toSeconds()),
                String.valueOf(threshold));
    }

    public void clear(String account) {
        redisTemplate.delete(failureKey(account));
        redisTemplate.delete(lockKey(account));
    }

    private String failureKey(String account) {
        return KEY_PREFIX + hashAccount(account);
    }

    private String lockKey(String account) {
        return LOCK_PREFIX + hashAccount(account);
    }

    private String hashAccount(String account) {
        try {
            byte[] normalized = account.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(normalized));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
