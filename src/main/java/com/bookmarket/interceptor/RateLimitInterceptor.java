package com.bookmarket.interceptor;

import com.bookmarket.util.Result;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 接口限流拦截器（轻量级内存滑动窗口）
 *
 * <p>生产级商城必备的防刷/防暴力破解能力：对登录、注册、下单、支付确认、
 * 回调通知、AI 对话、书评提交等接口按「客户端 IP + 接口路径」维度限流，
 * 超出阈值直接拒绝（HTTP 429），保护数据库与业务层不被恶意高频请求拖垮。</p>
 *
 * <p>实现说明：滑动窗口记录窗口期内的请求时间戳；窗口过期后惰性清理，
 * 并按窗口周期全量清扫一次，彻底回收长期不活跃的 key（防内存泄漏）。
 * 生产演进方向为 Redis + 令牌桶分布式限流（接口签名不变）。</p>
 *
 * @author book-market
 */
@Slf4j
@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    /** 每 IP 每接口窗口期内最多请求数（可在配置中调整） */
    @Value("${book.rate-limit.limit:20}")
    private int limit;

    /** 窗口期长度（秒，可在配置中调整） */
    @Value("${book.rate-limit.window-seconds:60}")
    private long windowSeconds;

    /**
     * 是否信任 X-Forwarded-For 取真实客户端 IP（默认 false）
     *
     * <p>该请求头可被客户端任意伪造：默认信任时，攻击者每次请求换一个
     * X-Forwarded-For 值即可绕过「登录防爆破」限流。仅当应用确实部署在
     * 受控反向代理（Nginx）之后、且代理会覆写该头时，才应显式置为 true。</p>
     */
    @Value("${book.rate-limit.trust-forwarded-for:false}")
    private boolean trustForwardedFor;

    /** 请求时间戳滑动窗口：key = clientIp:path */
    private final Map<String, Deque<Long>> windows = new ConcurrentHashMap<>();

    /** 上次全量清扫时间戳（控制清扫频率，避免每次请求都遍历） */
    private final AtomicLong lastSweep = new AtomicLong(0L);

    /** JSON 序列化器（写 429 响应体） */
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 请求前置拦截：滑动窗口计数，超限返回 429
     *
     * @param request  请求对象
     * @param response 响应对象
     * @param handler  处理器
     * @return true 放行 / false 已拦截
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        long windowMillis = windowSeconds * 1000L;
        long now = System.currentTimeMillis();
        String key = clientIp(request) + ":" + request.getRequestURI();

        // 周期性全量清扫：回收窗口已空的 key，防止 key 只增不删导致内存泄漏
        sweepIfNeeded(now, windowMillis);

        Deque<Long> window = windows.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (window) {
            // 惰性清理：移除窗口期外的过期时间戳
            while (!window.isEmpty() && now - window.peekFirst() > windowMillis) {
                window.pollFirst();
            }
            if (window.size() >= limit) {
                log.warn("接口限流触发：key={}, {}秒内已达{}次", key, windowSeconds, limit);
                writeRateLimitResponse(response);
                return false;
            }
            window.addLast(now);
        }
        return true;
    }

    /**
     * 周期性清扫过期 key（每个窗口期最多执行一次）
     *
     * @param now          当前时间戳
     * @param windowMillis 窗口期长度（毫秒）
     */
    private void sweepIfNeeded(long now, long windowMillis) {
        long last = lastSweep.get();
        if (now - last < windowMillis || !lastSweep.compareAndSet(last, now)) {
            return;
        }
        windows.entrySet().removeIf(entry -> {
            Deque<Long> window = entry.getValue();
            synchronized (window) {
                while (!window.isEmpty() && now - window.peekFirst() > windowMillis) {
                    window.pollFirst();
                }
                return window.isEmpty();
            }
        });
    }

    /**
     * 获取真实客户端 IP
     *
     * <p>默认只认 {@code remoteAddr}（直连部署，客户端无法伪造）。
     * 仅当显式开启 {@code book.rate-limit.trust-forwarded-for=true}
     * 且应用部署在受控反向代理后时，才取 X-Forwarded-For 首跳。</p>
     *
     * @param request 请求对象
     * @return 客户端 IP
     */
    private String clientIp(HttpServletRequest request) {
        if (trustForwardedFor) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                int comma = forwarded.indexOf(',');
                String first = (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
                if (!first.isEmpty()) {
                    return first;
                }
            }
        }
        return request.getRemoteAddr();
    }

    /**
     * 写出 429 限流响应（统一 Result JSON 格式，前端可识别并友好提示）
     *
     * @param response 响应对象
     */
    private void writeRateLimitResponse(HttpServletResponse response) throws Exception {
        response.setStatus(429);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(
                Result.error(429, "操作过于频繁，请稍后再试")));
    }
}
