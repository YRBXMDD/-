package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录失败限流：按“用户名 + 客户端 IP”统计连续失败次数，达到上限后在锁定窗口内拒绝登录。
 * 单机内存实现，无需额外中间件；重启后计数清空。生产多实例可改为 Redis 计数。
 */
@Service
public class LoginAttemptService {

    private record Attempt(int failures, long windowStart, long lockedUntil) {
    }

    private final ConcurrentHashMap<String, Attempt> attempts = new ConcurrentHashMap<>();

    @Value("${app.login.max-fail:5}")
    private int maxFail;

    @Value("${app.login.lock-minutes:10}")
    private long lockMinutes;

    /** 登录前调用：若处于锁定期直接抛出业务异常 */
    public void checkAllowed(String username, String clientIp) {
        Attempt attempt = attempts.get(key(username, clientIp));
        if (attempt == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (attempt.lockedUntil() > now) {
            long remainMinutes = Math.max(1, (attempt.lockedUntil() - now + 59_999) / 60_000);
            throw new BusinessException("登录失败次数过多，请 " + remainMinutes + " 分钟后再试");
        }
        long windowMillis = lockMinutes * 60_000;
        if (now - attempt.windowStart() > windowMillis) {
            attempts.remove(key(username, clientIp), attempt);
        }
    }

    /** 登录失败（密码错误或账号被禁用）时累计次数 */
    public void recordFailure(String username, String clientIp) {
        long now = System.currentTimeMillis();
        long windowMillis = lockMinutes * 60_000;
        attempts.compute(key(username, clientIp), (k, old) -> {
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
            if (failures >= maxFail) {
                lockedUntil = now + windowMillis;
            }
            return new Attempt(failures, windowStart, lockedUntil);
        });
        if (attempts.size() > 2000) {
            attempts.entrySet().removeIf(e -> now - e.getValue().windowStart() > windowMillis
                    && e.getValue().lockedUntil() <= now);
        }
    }

    /** 登录成功时清除失败记录 */
    public void reset(String username, String clientIp) {
        attempts.remove(key(username, clientIp));
    }

    private String key(String username, String clientIp) {
        String u = username == null ? "" : username.trim().toLowerCase();
        String ip = clientIp == null ? "" : clientIp.trim();
        return u + "|" + ip;
    }
}
