package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录失败限流：
 * 1. 按“用户名 + 客户端 IP”统计连续失败次数，达到上限后锁定一段时间；
 * 2. 按“客户端 IP”统计全局失败次数，防止同一 IP 轮换用户名爆破；
 * 3. 按“客户端 IP”限制注册频率，防止批量灌水。
 * 单机内存实现，重启后计数清空；多实例部署可迁移至 Redis 计数。
 */
@Service
public class LoginAttemptService {

    private record Attempt(int failures, long windowStart, long lockedUntil) {
    }

    private final ConcurrentHashMap<String, Attempt> attempts = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Attempt> ipAttempts = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Attempt> registerAttempts = new ConcurrentHashMap<>();

    @Value("${app.login.max-fail:5}")
    private int maxFail;
    @Value("${app.login.lock-minutes:10}")
    private long lockMinutes;
    /** 多实例部署时开启 Redis 分布式计数；单机默认关闭，避免 Redis 残留计数影响演示 */
    @Value("${app.login.redis-enabled:false}")
    private boolean redisEnabled = false;
    @Autowired(required = false)
    private CacheService cacheService;

    /** 登录前调用：若用户名+IP 或 IP 维度处于锁定期，直接抛出业务异常 */
    public void checkAllowed(String username, String clientIp) {
        long now = System.currentTimeMillis();
        long windowMillis = lockMinutes * 60_000;
        checkAttempt(attempts.get(key(username, clientIp)), now, "登录失败次数过多");
        checkAttempt(ipAttempts.get(normalizeIp(clientIp)), now, "当前 IP 登录失败次数过多");
        if (redisEnabled && cacheService != null) {
            if (counter("rl:login:u:" + key(username, clientIp)) >= maxFail) {
                throw new BusinessException("登录失败次数过多，请稍后再试");
            }
            if (counter("rl:login:ip:" + normalizeIp(clientIp)) >= maxFail * 3) {
                throw new BusinessException("当前 IP 登录失败次数过多，请稍后再试");
            }
        }
        cleanup(attempts, now, windowMillis);
        cleanup(ipAttempts, now, windowMillis);
    }

    /** 登录失败（密码错误或账号被禁用）时累计次数 */
    public void recordFailure(String username, String clientIp) {
        long now = System.currentTimeMillis();
        long windowMillis = lockMinutes * 60_000;
        update(attempts, key(username, clientIp), maxFail, now, windowMillis);
        // 同一 IP 下轮换用户名的爆破，允许尝试次数为单账号上限的 3 倍
        update(ipAttempts, normalizeIp(clientIp), maxFail * 3, now, windowMillis);
        cleanup(attempts, now, windowMillis);
        cleanup(ipAttempts, now, windowMillis);
        if (redisEnabled && cacheService != null) {
            increment("rl:login:u:" + key(username, clientIp), windowMillis);
            increment("rl:login:ip:" + normalizeIp(clientIp), windowMillis);
        }
    }

    /** 注册前调用：限制同一 IP 在锁定窗口内的注册次数 */
    public void checkRegisterAllowed(String clientIp) {
        long now = System.currentTimeMillis();
        checkAttempt(registerAttempts.get(normalizeIp(clientIp)), now, "注册过于频繁");
        if (redisEnabled && cacheService != null && counter("rl:reg:" + normalizeIp(clientIp)) >= 5) {
            throw new BusinessException("注册过于频繁，请稍后再试");
        }
        cleanup(registerAttempts, now, lockMinutes * 60_000);
    }

    /** 注册成功后累计次数 */
    public void recordRegister(String clientIp) {
        long now = System.currentTimeMillis();
        long windowMillis = lockMinutes * 60_000;
        update(registerAttempts, normalizeIp(clientIp), 5, now, windowMillis);
        cleanup(registerAttempts, now, windowMillis);
        if (redisEnabled && cacheService != null) {
            increment("rl:reg:" + normalizeIp(clientIp), windowMillis);
        }
    }

    /** 登录成功时清除该用户名+IP 的失败记录 */
    public void reset(String username, String clientIp) {
        attempts.remove(key(username, clientIp));
        if (redisEnabled && cacheService != null) {
            cacheService.evict("rl:login:u:" + key(username, clientIp));
        }
    }

    private long counter(String key) {
        long n = cacheService.getCounter(key);
        return n < 0 ? 0 : n;
    }

    private void increment(String key, long windowMillis) {
        cacheService.incrWithTtl(key, windowMillis);
    }

    private void checkAttempt(Attempt attempt, long now, String prefix) {
        if (attempt == null) {
            return;
        }
        if (attempt.lockedUntil() > now) {
            long remainMinutes = Math.max(1, (attempt.lockedUntil() - now + 59_999) / 60_000);
            throw new BusinessException(prefix + "，请 " + remainMinutes + " 分钟后再试");
        }
    }

    private void update(ConcurrentHashMap<String, Attempt> map, String key, int limit,
                        long now, long windowMillis) {
        map.compute(key, (k, old) -> {
            int failures = 1;
            long windowStart = now;
            long lockedUntil = 0L;
            if (old != null && old.lockedUntil() > now) {
                return old;
            }
            if (old != null && now - old.windowStart() <= windowMillis) {
                failures = old.failures() + 1;
                windowStart = old.windowStart();
            }
            if (failures >= limit) {
                lockedUntil = now + windowMillis;
            }
            return new Attempt(failures, windowStart, lockedUntil);
        });
    }

    /**
     * 定时清理已过期的计数，避免长期运行时不同用户名 / IP 组合在内存中持续累积。
     * 单机内存实现重启即清空；多实例部署仍建议开启 redis-enabled 使用 Redis 计数。
     */
    @Scheduled(initialDelay = 600_000, fixedDelay = 600_000)
    public void cleanupExpired() {
        long now = System.currentTimeMillis();
        long windowMillis = lockMinutes * 60_000;
        removeExpired(attempts, now, windowMillis);
        removeExpired(ipAttempts, now, windowMillis);
        removeExpired(registerAttempts, now, windowMillis);
    }

    private void removeExpired(ConcurrentHashMap<String, Attempt> map, long now, long windowMillis) {
        map.entrySet().removeIf(e -> now - e.getValue().windowStart() > windowMillis
                && e.getValue().lockedUntil() <= now);
    }

    private void cleanup(ConcurrentHashMap<String, Attempt> map, long now, long windowMillis) {
        if (map.size() > 500) {
            removeExpired(map, now, windowMillis);
        }
    }

    private String key(String username, String clientIp) {
        String u = username == null ? "" : username.trim().toLowerCase();
        return u + "|" + normalizeIp(clientIp);
    }

    private String normalizeIp(String clientIp) {
        return clientIp == null ? "" : clientIp.trim();
    }
}
