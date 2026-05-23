package com.hadoop.manager.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.servlet.*;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * 接口限流过滤器
 * 基于 Redis + 滑动窗口，防止暴力请求
 *
 * 默认限制: 每 IP 每分钟最多 60 次 API 请求
 * 登录接口: 每 IP 每分钟最多 10 次
 */
@Slf4j
@Component
@org.springframework.core.annotation.Order(2)
public class RateLimitFilter implements Filter {

    @Autowired(required = false)
    private StringRedisTemplate redis;

    @Value("${hadoop.security.rate-limit.api:60}")
    private int apiLimit;

    @Value("${hadoop.security.rate-limit.login:10}")
    private int loginLimit;

    @Value("${hadoop.security.rate-limit.window:60}")
    private int windowSeconds;

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;
        String ip = getClientIp(req);
        String path = req.getRequestURI();

        // 如果 Redis 不可用，放行
        if (redis == null) {
            chain.doFilter(request, response);
            return;
        }

        boolean isLogin = path.contains("/auth/login");
        int limit = isLogin ? loginLimit : apiLimit;
        String key = "hadoop:ratelimit:" + ip + ":" + (isLogin ? "login" : "api");

        try {
            Long count = redis.opsForValue().increment(key, 1);
            if (count == 1) {
                redis.expire(key, windowSeconds, TimeUnit.SECONDS);
            }
            if (count != null && count > limit) {
                resp.setStatus(429);
                resp.setContentType("application/json;charset=utf-8");
                resp.getWriter().write("{\"code\":429,\"message\":\"请求过于频繁，请稍后再试\"}");
                log.warn("Rate limit exceeded: IP={}, path={}, count={}", ip, path, count);
                return;
            }
        } catch (Exception e) {
            // Redis 异常时放行
            log.warn("Rate limit check failed, allowing request: {}", e.getMessage());
        }

        chain.doFilter(request, response);
    }

    private String getClientIp(HttpServletRequest req) {
        String ip = req.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = req.getHeader("X-Real-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = req.getRemoteAddr();
        }
        return ip != null ? ip.split(",")[0].trim() : "unknown";
    }
}
