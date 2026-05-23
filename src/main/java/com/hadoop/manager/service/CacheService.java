package com.hadoop.manager.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
public class CacheService {

    private final Cache<String, Object> local = Caffeine.newBuilder()
            .maximumSize(500)
            .expireAfterWrite(10, TimeUnit.SECONDS)
            .build();

    @Autowired(required = false)
    private RedisTemplate<String, Object> redis;

    public void put(String key, Object val, long ttl) {
        local.put(key, val);
        if (redis != null) {
            redis.opsForValue().set(key, val, ttl, TimeUnit.SECONDS);
        }
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key) {
        T val = (T) local.getIfPresent(key);
        if (val != null) {
            return val;
        }
        if (redis != null) {
            val = (T) redis.opsForValue().get(key);
            if (val != null) {
                local.put(key, val);
            }
        }
        return val;
    }

    public void evict(String key) {
        local.invalidate(key);
        if (redis != null) {
            redis.delete(key);
        }
    }
}
