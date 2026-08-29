package com.example.knowledge.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collection;
import java.util.List;

@Service
public class RedisChunkStore {
    private final StringRedisTemplate redis;
    private final String prefix;

    public RedisChunkStore(StringRedisTemplate redis, @Value("${app.rag.chunk-cache-prefix}") String prefix) {
        this.redis = redis;
        this.prefix = prefix;
    }

    String buildKey(Long userId, Long documentId, Integer chunkIndex) {
        return prefix + ":" + userId + ":" + documentId + ":" + chunkIndex;
    }

    void put(String key, String text) {
        redis.opsForValue().set(key, text);
    }

    String get(String key) {
        return redis.opsForValue().get(key);
    }

    List<String> multiGet(Collection<String> keys) {
        if (keys.isEmpty()) return List.of();
        return redis.opsForValue().multiGet(keys);
    }

    void delete(Collection<String> keys) {
        if (!keys.isEmpty()) redis.delete(keys);
    }
}
