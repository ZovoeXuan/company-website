package com.company.cms.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录失败限流（三维度：账号+IP 组合、单 IP 防撞库、单账号防分布式爆破），有界容量防内存溢出。
 * 首版单实例部署，使用进程内存储；不持久化原始 IP，也不写日志。
 */
@Component
public class LoginRateLimiter {

    private static final int MAX_ENTRIES = 10_000;

    private record State(int failures, Instant windowStart, Instant lockedUntil) {
    }

    private final Map<String, State> states = new ConcurrentHashMap<>();

    private final int maxFailures;
    private final int maxIpFailures;
    private final int maxAccountFailures;
    private final Duration window;
    private final Duration lockout;

    public LoginRateLimiter(
            @Value("${cms.security.login.max-failures:5}") int maxFailures,
            @Value("${cms.security.login.window-minutes:5}") long windowMinutes,
            @Value("${cms.security.login.lock-minutes:10}") long lockMinutes) {
        this.maxFailures = maxFailures;
        this.maxIpFailures = Math.max(maxFailures * 4, 20);
        this.maxAccountFailures = Math.max(maxFailures * 3, 15);
        this.window = Duration.ofMinutes(windowMinutes);
        this.lockout = Duration.ofMinutes(lockMinutes);
    }

    public static String key(String username, String remoteAddr) {
        String user = normalizeUser(username);
        String ip = normalizeIp(remoteAddr);
        return "pair|" + user + "|" + ip;
    }

    private static String ipKey(String remoteAddr) {
        return "ip|" + normalizeIp(remoteAddr);
    }

    private static String userKey(String username) {
        return "user|" + normalizeUser(username);
    }

    private static String normalizeUser(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeIp(String remoteAddr) {
        return (remoteAddr == null || remoteAddr.isBlank()) ? "unknown" : remoteAddr.trim();
    }

    public Optional<Duration> lockedFor(String username, String remoteAddr) {
        Optional<Duration> pairLock = lockedForKey(key(username, remoteAddr));
        Optional<Duration> ipLock = lockedForKey(ipKey(remoteAddr));
        Optional<Duration> userLock = normalizeUser(username).isEmpty()
                ? Optional.empty()
                : lockedForKey(userKey(username));
        Duration max = null;
        for (Optional<Duration> candidate : List.of(pairLock, ipLock, userLock)) {
            if (candidate.isPresent() && (max == null || candidate.get().compareTo(max) > 0)) {
                max = candidate.get();
            }
        }
        return Optional.ofNullable(max);
    }

    public Optional<Duration> lockedFor(String key) {
        return lockedForKey(key);
    }

    private Optional<Duration> lockedForKey(String key) {
        State state = states.get(key);
        if (state == null || state.lockedUntil() == null) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        if (state.lockedUntil().isAfter(now)) {
            return Optional.of(Duration.between(now, state.lockedUntil()));
        }
        states.remove(key, state);
        return Optional.empty();
    }

    public void onFailure(String username, String remoteAddr) {
        Instant now = Instant.now();
        recordFailure(key(username, remoteAddr), maxFailures, now);
        recordFailure(ipKey(remoteAddr), maxIpFailures, now);
        if (!normalizeUser(username).isEmpty()) {
            recordFailure(userKey(username), maxAccountFailures, now);
        }
        evictExpiredAndBounded(now);
    }

    public void onFailure(String key) {
        Instant now = Instant.now();
        recordFailure(key, maxFailures, now);
        evictExpiredAndBounded(now);
    }

    public void onSuccess(String username, String remoteAddr) {
        states.remove(key(username, remoteAddr));
        if (!normalizeUser(username).isEmpty()) {
            states.remove(userKey(username));
        }
    }

    public void onSuccess(String key) {
        states.remove(key);
    }

    private void recordFailure(String key, int threshold, Instant now) {
        states.compute(key, (k, current) -> {
            if (current == null || current.windowStart().plus(window).isBefore(now)) {
                return new State(1, now, null);
            }
            int failures = current.failures() + 1;
            if (failures >= threshold) {
                return new State(failures, current.windowStart(), now.plus(lockout));
            }
            return new State(failures, current.windowStart(), null);
        });
    }

    private void evictExpiredAndBounded(Instant now) {
        if (states.size() < 500) {
            return;
        }
        states.entrySet().removeIf(entry -> {
            State state = entry.getValue();
            Instant deadline = state.lockedUntil() != null
                    ? state.lockedUntil()
                    : state.windowStart().plus(window);
            return deadline.isBefore(now);
        });
        if (states.size() >= MAX_ENTRIES) {
            int toDrop = states.size() - (MAX_ENTRIES / 2);
            for (String k : states.keySet()) {
                if (toDrop <= 0) {
                    break;
                }
                if (states.remove(k) != null) {
                    toDrop--;
                }
            }
        }
    }
}
