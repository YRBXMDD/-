package com.zhiyue.library.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Redis 缓存服务（基于 Lettuce）。
 * 设计要点：缓存异常不影响主流程——Redis 不可用时自动降级为直接查询数据库。
 */
@Service
public class CacheService {

    private static final Logger log = LoggerFactory.getLogger(CacheService.class);
    private static final String KEY_PREFIX = "library:";

    private final RedisClient redisClient;
    private final ObjectMapper objectMapper;

    @Value("${redis.enabled:true}")
    private boolean enabled;
    @Value("${redis.ttl.seconds:300}")
    private long defaultTtlSeconds;

    private volatile StatefulRedisConnection<String, String> connection;

    public CacheService(RedisClient redisClient, ObjectMapper objectMapper) {
        this.redisClient = redisClient;
        this.objectMapper = objectMapper;
    }

    public <T> T get(String key, TypeReference<T> type) {
        if (!enabled) {
            return null;
        }
        try {
            String json = commands().get(fullKey(key));
            if (json == null) {
                return null;
            }
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            log.debug("Redis 读取失败，已降级为数据库查询：{}", e.getMessage());
            return null;
        }
    }

    public void set(String key, Object value) {
        set(key, value, defaultTtlSeconds);
    }

    public void set(String key, Object value, long ttlSeconds) {
        if (!enabled || value == null) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(value);
            commands().setex(fullKey(key), Math.max(ttlSeconds, 1), json);
        } catch (Exception e) {
            log.debug("Redis 写入失败：{}", e.getMessage());
        }
    }

    public void evict(String... keys) {
        if (!enabled) {
            return;
        }
        try {
            for (String key : keys) {
                commands().del(fullKey(key));
            }
        } catch (Exception e) {
            log.debug("Redis 删除失败：{}", e.getMessage());
        }
    }

    /** 按前缀批量清理，例如清理所有图书列表缓存：evictByPrefix("books:") */
    public void evictByPrefix(String keyPrefix) {
        if (!enabled) {
            return;
        }
        try {
            List<String> keys = commands().keys(fullKey(keyPrefix) + "*");
            if (keys != null && !keys.isEmpty()) {
                commands().del(keys.toArray(new String[0]));
            }
        } catch (Exception e) {
            log.debug("Redis 批量删除失败：{}", e.getMessage());
        }
    }

    private RedisCommands<String, String> commands() {
        return getConnection().sync();
    }

    private StatefulRedisConnection<String, String> getConnection() {
        StatefulRedisConnection<String, String> local = connection;
        if (local == null) {
            synchronized (this) {
                local = connection;
                if (local == null) {
                    local = redisClient.connect();
                    connection = local;
                }
            }
        }
        return local;
    }

    private String fullKey(String key) {
        return KEY_PREFIX + key;
    }
}
