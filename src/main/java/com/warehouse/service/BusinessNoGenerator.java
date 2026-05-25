package com.warehouse.service;

import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class BusinessNoGenerator {

    private final SnowflakeIdGenerator snowflakeIdGenerator;

    public BusinessNoGenerator(RedissonClient redissonClient) {
        this.snowflakeIdGenerator = new SnowflakeIdGenerator(redissonClient);
    }

    public String next(String prefix) {
        return normalizePrefix(prefix) + snowflakeIdGenerator.nextId();
    }

    private String normalizePrefix(String prefix) {
        if (prefix == null || prefix.isBlank()) {
            throw new IllegalArgumentException("business number prefix must not be blank");
        }
        return prefix.trim().toUpperCase(Locale.ROOT);
    }
}
