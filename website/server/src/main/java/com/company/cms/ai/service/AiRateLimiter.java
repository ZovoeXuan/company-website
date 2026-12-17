package com.company.cms.ai.service;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内滑动窗口 IP 限流器（每分钟限制请求次数）。
 */
@Component
public class AiRateLimiter {

    private static final long WINDOW_MS = 60_000L;
    private final ConcurrentHashMap<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    public boolean allow(String key, int maxPerMinute) {
        if (maxPerMinute <= 0) {
            return true;
        }
        long now = System.currentTimeMillis();
        long cutoff = now - WINDOW_MS;
        Deque<Long> deque = buckets.computeIfAbsent(key == null ? "unknown" : key, k -> new ArrayDeque<>());
        synchronized (deque) {
            while (!deque.isEmpty() && deque.peekFirst() < cutoff) {
                deque.pollFirst();
            }
            if (deque.size() >= maxPerMinute) {
                return false;
            }
            deque.addLast(now);
            return true;
        }
    }
}
