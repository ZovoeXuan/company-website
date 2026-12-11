package com.company.cms.lead;

import com.company.cms.common.RateLimitedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 咨询提交限流：无死锁、有界容量的进程内滑动窗口，只保存 HMAC 摘要，不保存原始 IP 或手机号。
 * 首版单实例部署；多实例时需要换成共享存储。
 */
@Component
public class LeadRateLimiter {

    private static final int MAX_KEYS = 10_000;
    private static final Duration MAX_WINDOW = Duration.ofMinutes(10);

    private final ConcurrentHashMap<String, Deque<Instant>> hits = new ConcurrentHashMap<>();

    private final int generalPerMinute;
    private final int ipPerMinute;
    private final int phonePerTenMinutes;

    public LeadRateLimiter(
            @Value("${cms.lead.rate.general-per-minute:20}") int generalPerMinute,
            @Value("${cms.lead.rate.ip-per-minute:3}") int ipPerMinute,
            @Value("${cms.lead.rate.phone-per-10-minutes:3}") int phonePerTenMinutes) {
        this.generalPerMinute = generalPerMinute;
        this.ipPerMinute = ipPerMinute;
        this.phonePerTenMinutes = phonePerTenMinutes;
    }

    /** 所有提交（含幂等重试）都受通用请求频率限制。 */
    public void checkGeneral(String ipDigest) {
        Optional<Duration> retry = hit("general|" + ipDigest, generalPerMinute, Duration.ofMinutes(1));
        if (retry.isPresent()) {
            throw new RateLimitedException(Math.max(1L, retry.get().toSeconds()));
        }
    }

    /** 新提交额外受 IP 与手机号摘要限制；幂等重放不消耗该额度。 */
    public void checkNewSubmission(String ipDigest, String phoneDigest) {
        Optional<Duration> retry = hit("ip|" + ipDigest, ipPerMinute, Duration.ofMinutes(1));
        if (retry.isEmpty()) {
            retry = hit("phone|" + phoneDigest, phonePerTenMinutes, Duration.ofMinutes(10));
        }
        if (retry.isPresent()) {
            throw new RateLimitedException(Math.max(1L, retry.get().toSeconds()));
        }
    }

    private Optional<Duration> hit(String key, int max, Duration window) {
        Instant now = Instant.now();
        // 先在桶锁外做过期与容量回收，彻底消除持有单桶锁时遍历他桶导致的 AB-BA 死锁
        if (hits.size() >= MAX_KEYS) {
            evictOutsideLock(now);
        }

        AtomicReference<Duration> retryRef = new AtomicReference<>();
        hits.compute(key, (k, existing) -> {
            Deque<Instant> queue = existing == null ? new ArrayDeque<>() : existing;
            Instant cutoff = now.minus(window);
            while (!queue.isEmpty() && queue.peekFirst().isBefore(cutoff)) {
                queue.removeFirst();
            }
            if (queue.size() >= max) {
                Duration wait = Duration.between(now, queue.peekFirst().plus(window));
                retryRef.set(wait.isNegative() ? Duration.ofSeconds(1) : wait);
                return queue;
            }
            queue.addLast(now);
            return queue;
        });
        return Optional.ofNullable(retryRef.get());
    }

    private void evictOutsideLock(Instant now) {
        Instant expiredCutoff = now.minus(MAX_WINDOW);
        for (String k : hits.keySet()) {
            hits.computeIfPresent(k, (key, queue) ->
                    (queue.isEmpty() || queue.peekLast().isBefore(expiredCutoff)) ? null : queue);
        }
        // 极端洪峰下按上限强制淘汰最老键，防止无界内存增长导致 OOM
        if (hits.size() >= MAX_KEYS) {
            int toDrop = hits.size() - (MAX_KEYS / 2);
            for (String k : hits.keySet()) {
                if (toDrop <= 0) {
                    break;
                }
                if (hits.remove(k) != null) {
                    toDrop--;
                }
            }
        }
    }
}
