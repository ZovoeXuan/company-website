package com.company.cms.lead;

import com.company.cms.common.RateLimitedException;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Base64;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LeadCryptoAndRateLimiterTest {

    private static String keyBase64(byte fill) {
        byte[] bytes = new byte[32];
        Arrays.fill(bytes, fill);
        return Base64.getEncoder().encodeToString(bytes);
    }

    @Test
    void encryptsDecryptsAndDetectsTampering() {
        LeadCrypto crypto = new LeadCrypto(keyBase64((byte) 1), keyBase64((byte) 2));

        byte[] c1 = crypto.encryptPhone("13800138000");
        byte[] c2 = crypto.encryptPhone("13800138000");

        assertFalse(Arrays.equals(c1, c2), "Each encryption must use a fresh random GCM nonce");
        assertEquals("13800138000", crypto.decryptPhone(c1));
        assertEquals("13800138000", crypto.decryptPhone(c2));

        // Flip a byte in ciphertext/tag -> GCM authentication fails
        byte[] tampered = c1.clone();
        tampered[tampered.length - 1] ^= 0x01;
        assertThrows(IllegalStateException.class, () -> crypto.decryptPhone(tampered));
    }

    @Test
    void computesKeyedHmacDigestAndRejectsInvalidKeys() {
        LeadCrypto cryptoA = new LeadCrypto(keyBase64((byte) 1), keyBase64((byte) 2));
        LeadCrypto cryptoB = new LeadCrypto(keyBase64((byte) 1), keyBase64((byte) 3));

        assertEquals(cryptoA.digest("13800138000"), cryptoA.digest("13800138000"));
        assertNotEquals(cryptoA.digest("13800138000"), cryptoB.digest("13800138000"));
        assertArrayEquals(cryptoA.payloadHash("canonical"), cryptoA.payloadHash("canonical"));
        assertEquals(32, cryptoA.payloadHash("canonical").length);

        assertThrows(IllegalStateException.class, () -> new LeadCrypto("", keyBase64((byte) 2)));
        assertThrows(IllegalStateException.class,
                () -> new LeadCrypto(Base64.getEncoder().encodeToString(new byte[16]), keyBase64((byte) 2)));
    }

    @Test
    void enforcesGeneralIpAndPhoneRateLimits() {
        LeadRateLimiter limiter = new LeadRateLimiter(3, 2, 2);

        limiter.checkGeneral("ip-a");
        limiter.checkGeneral("ip-a");
        limiter.checkGeneral("ip-a");
        assertThrows(RateLimitedException.class, () -> limiter.checkGeneral("ip-a"));

        // Per-IP limit = 2
        limiter.checkNewSubmission("ip-b", "phone-1");
        limiter.checkNewSubmission("ip-b", "phone-2");
        assertThrows(RateLimitedException.class, () -> limiter.checkNewSubmission("ip-b", "phone-3"));

        // Per-phone limit = 2 across distinct IPs
        limiter.checkNewSubmission("ip-c", "phone-shared");
        limiter.checkNewSubmission("ip-d", "phone-shared");
        assertThrows(RateLimitedException.class, () -> limiter.checkNewSubmission("ip-e", "phone-shared"));
    }

    @Test
    void concurrentLoadDoesNotDeadlock() throws Exception {
        LeadRateLimiter limiter = new LeadRateLimiter(10_000, 10_000, 10_000);
        int threads = 16;
        int opsPerThread = 250;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        for (int t = 0; t < threads; t++) {
            final int id = t;
            pool.submit(() -> {
                try {
                    start.await();
                    for (int i = 0; i < opsPerThread; i++) {
                        String ip = "ip-" + ((id + i) % 32);
                        String phone = "ph-" + ((id * 7 + i) % 32);
                        limiter.checkGeneral(ip);
                        limiter.checkNewSubmission(ip, phone);
                    }
                } catch (Throwable ex) {
                    failure.compareAndSet(null, ex);
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        boolean finished = done.await(5, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertTrue(finished, "Rate limiter must complete without AB-BA deadlock");
        assertNull(failure.get());
    }
}
