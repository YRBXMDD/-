package com.zhiyue.library.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.lettuce.core.KeyScanCursor;
import io.lettuce.core.RedisClient;
import io.lettuce.core.ScanArgs;
import io.lettuce.core.ScanCursor;
import io.lettuce.core.ScriptOutputType;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Redis 缓存服务（基于 Lettuce）。
 * 设计要点：
 * 1. 缓存异常不影响主流程——Redis 不可用时自动降级为直接查询数据库；
 * 2. 失败熔断——出现连接 / 命令异常后 30 秒内直接跳过缓存，避免每个请求都等待连接超时；
 * 3. 按前缀清理使用 SCAN 游标分批扫描，避免阻塞 Redis 的 KEYS 命令。
 */
@Service
public class CacheService {

    private static final Logger log = LoggerFactory.getLogger(CacheService.class);
    private static final String KEY_PREFIX = "library:";
    private static final long CIRCUIT_COOLDOWN_MS = 30_000L;
    private static final long SCAN_COUNT = 200L;
    /** 原子自增并在首次创建时设置过期时间，避免 INCR 与 PEXPIRE 分离导致键永不过期 */
    private static final String INCR_WITH_TTL_LUA =
            "local v = redis.call('INCR', KEYS[1]) "
                    + "if v == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end "
                    + "return v";

    private final RedisClient redisClient;
    private final ObjectMapper objectMapper;

    @Value("${redis.enabled:true}")
    private boolean enabled;
    @Value("${redis.ttl.seconds:300}")
    private long defaultTtlSeconds;

    private volatile StatefulRedisConnection<String, String> connection;
    private volatile long circuitOpenUntil = 0L;

    public CacheService(RedisClient redisClient, ObjectMapper objectMapper) {
        this.redisClient = redisClient;
        this.objectMapper = objectMapper;
    }

    public <T> T get(String key, TypeReference<T> type) {
        if (!available()) {
            return null;
        }
        try {
            String json = commands().get(fullKey(key));
            if (json == null) {
                return null;
            }
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            markFailure("读取", e);
            return null;
        }
    }

    public void set(String key, Object value) {
        set(key, value, defaultTtlSeconds);
    }

    public void set(String key, Object value, long ttlSeconds) {
        if (!available() || value == null) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(value);
            commands().setex(fullKey(key), Math.max(ttlSeconds, 1), json);
        } catch (Exception e) {
            markFailure("写入", e);
        }
    }

    public void evict(String... keys) {
        if (!available()) {
            return;
        }
        try {
            for (String key : keys) {
                commands().del(fullKey(key));
            }
        } catch (Exception e) {
            markFailure("删除", e);
        }
    }

    /** 读取限流计数器；Redis 不可用时返回 -1 */
    public long getCounter(String key) {
        if (!available()) {
            return -1;
        }
        try {
            String val = commands().get(fullKey(key));
            return val == null ? 0 : Long.parseLong(val);
        } catch (Exception e) {
            markFailure("读取计数", e);
            return -1;
        }
    }

    /** Redis 原子自增并设置过期时间（用于分布式限流）；Redis 不可用时返回 -1 以便降级 */
    public long incrWithTtl(String key, long ttlMillis) {
        if (!available()) {
            return -1;
        }
        try {
            RedisCommands<String, String> cmd = commands();
            Long value = cmd.eval(INCR_WITH_TTL_LUA, ScriptOutputType.INTEGER,
                    new String[]{fullKey(key)}, String.valueOf(ttlMillis));
            return value == null ? -1 : value;
        } catch (Exception e) {
            markFailure("计数", e);
            return -1;
        }
    }

    /** 按前缀清理，例如清理所有图书列表缓存：evictByPrefix("books:")，内部使用 SCAN 游标避免 KEYS 阻塞 */
    public void evictByPrefix(String keyPrefix) {
        if (!available()) {
            return;
        }
        try {
            RedisCommands<String, String> cmd = commands();
            ScanArgs args = ScanArgs.Builder.matches(fullKey(keyPrefix) + "*").limit(SCAN_COUNT);
            ScanCursor cursor = ScanCursor.INITIAL;
            List<String> keys = new ArrayList<>();
            do {
                KeyScanCursor<String> scanCursor = cmd.scan(cursor, args);
                if (scanCursor.getKeys() != null) {
                    keys.addAll(scanCursor.getKeys());
                }
                cursor = scanCursor;
            } while (!cursor.isFinished());
            if (!keys.isEmpty()) {
                cmd.del(keys.toArray(new String[0]));
            }
        } catch (Exception e) {
            markFailure("批量删除", e);
        }
    }

    /**
     * 在当前事务提交后执行缓存失效；无事务时立即执行。
     * 避免事务未提交时提前清缓存，导致并发读回填旧值，或事务回滚后白清缓存。
     */
    public void evictAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private boolean available() {
        return enabled && System.currentTimeMillis() >= circuitOpenUntil;
    }

    private void markFailure(String action, Exception e) {
        long now = System.currentTimeMillis();
        boolean wasClosed = circuitOpenUntil <= now;
        circuitOpenUntil = now + CIRCUIT_COOLDOWN_MS;
        if (wasClosed) {
            log.warn("Redis {} 失败，缓存已熔断 {} 秒：{}", action, CIRCUIT_COOLDOWN_MS / 1000, e.getMessage());
        }
    }

    private RedisCommands<String, String> commands() {
        return getConnection().sync();
    }

    private StatefulRedisConnection<String, String> getConnection() {
        StatefulRedisConnection<String, String> local = connection;
        if (local == null || !local.isOpen()) {
            synchronized (this) {
                local = connection;
                if (local == null || !local.isOpen()) {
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
