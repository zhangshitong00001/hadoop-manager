package com.hadoop.manager.redis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * Redis Token 管理器
 *
 * 功能:
 * 1. Token 白名单 — 登录成功后写入 Redis，校验时检查是否在白名单
 * 2. Token 黑名单 — 登出/强制下线时拉黑，直到过期
 * 3. 会话续期 — 每次请求时延长过期时间（滑动窗口）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenManager {

    private final StringRedisTemplate redis;

    // Key 前缀
    private static final String PREFIX_TOKEN = "hadoop:token:";
    private static final String PREFIX_BLACKLIST = "hadoop:blacklist:";

    /**
     * 登录成功：存入 Redis
     */
    public void saveToken(String token, Long userId, long ttlMs) {
        String key = PREFIX_TOKEN + userId;
        redis.opsForValue().set(key, token, ttlMs, TimeUnit.MILLISECONDS);
        // 反向索引：token → userId
        redis.opsForValue().set(PREFIX_TOKEN + "uid:" + token, String.valueOf(userId), ttlMs, TimeUnit.MILLISECONDS);
        log.debug("Token saved for userId={}", userId);
    }

    /**
     * 校验 Token 是否有效（白名单中且未被拉黑）
     */
    public boolean validateToken(String token, Long userId) {
        // 检查是否被拉黑
        if (Boolean.TRUE.equals(redis.hasKey(PREFIX_BLACKLIST + token))) {
            log.warn("Token blacklisted for userId={}", userId);
            return false;
        }
        // 检查白名单
        String stored = redis.opsForValue().get(PREFIX_TOKEN + userId);
        if (stored == null) return false;  // 已过期或从未登录
        return stored.equals(token);
    }

    /**
     * 续期 Token（每次请求时调用）
     */
    public void refreshToken(String token, Long userId, long ttlMs) {
        String key = PREFIX_TOKEN + userId;
        redis.expire(key, ttlMs, TimeUnit.MILLISECONDS);
        redis.expire(PREFIX_TOKEN + "uid:" + token, ttlMs, TimeUnit.MILLISECONDS);
    }

    /**
     * 登出：从白名单移除并加入黑名单
     */
    public void logout(String token, Long userId) {
        // 加入黑名单（与 token 过期时间一致）
        redis.opsForValue().set(PREFIX_BLACKLIST + token, "1", 24, TimeUnit.HOURS);
        // 清除白名单
        redis.delete(PREFIX_TOKEN + userId);
        redis.delete(PREFIX_TOKEN + "uid:" + token);
        log.info("Token invalidated for userId={}", userId);
    }

    /**
     * 强制下线（管理员操作）
     */
    public void forceLogout(Long userId) {
        // 获取用户的当前 token
        String token = redis.opsForValue().get(PREFIX_TOKEN + userId);
        if (token != null) {
            logout(token, userId);
        }
    }

    /**
     * 从 Token 反查 userId
     */
    public Long getUserIdFromToken(String token) {
        String uid = redis.opsForValue().get(PREFIX_TOKEN + "uid:" + token);
        return uid != null ? Long.parseLong(uid) : null;
    }
}
