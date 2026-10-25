package com.andy.recallify.identity.service;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Component
public class PasswordResetRateLimiter {
    static final int SENDS_PER_EMAIL = 3;
    static final int SENDS_PER_IP = 10;
    static final int VERIFICATIONS_PER_EMAIL = 10;
    static final int VERIFICATIONS_PER_IP = 30;
    private static final Duration WINDOW = Duration.ofMinutes(15);
    static final int MAX_BUCKETS = 20_000;

    // shortcut: live-key eviction and restarts can shorten limits, use a shared store before running multiple replicas.
    private final Map<Key, Bucket> buckets = new LinkedHashMap<>();

    public synchronized boolean allowSend(String email, String ip) {
        return allow("send", email, ip, SENDS_PER_EMAIL, SENDS_PER_IP);
    }

    public synchronized boolean allowVerification(String email, String ip) {
        return allow("verify", email, ip, VERIFICATIONS_PER_EMAIL, VERIFICATIONS_PER_IP);
    }

    private boolean allow(String action, String email, String ip, int emailLimit, int ipLimit) {
        Instant now = Instant.now();
        evictExpired(now);

        Key emailKey = new Key(action, "email", email == null ? "" : email.trim().toLowerCase(Locale.ROOT));
        Key ipKey = new Key(action, "ip", ip == null ? "unknown" : ip);
        Bucket emailBucket = buckets.get(emailKey);
        Bucket ipBucket = buckets.get(ipKey);
        int newBuckets = (emailBucket == null ? 1 : 0) + (ipBucket == null ? 1 : 0);
        if ((emailBucket != null && emailBucket.count >= emailLimit)
                || (ipBucket != null && ipBucket.count >= ipLimit)) {
            return false;
        }
        makeRoom(emailKey, ipKey, newBuckets);

        buckets.computeIfAbsent(emailKey, ignored -> new Bucket(now)).count++;
        buckets.computeIfAbsent(ipKey, ignored -> new Bucket(now)).count++;
        return true;
    }

    private void evictExpired(Instant now) {
        Iterator<Bucket> iterator = buckets.values().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().startedAt.plus(WINDOW).isAfter(now)) break;
            iterator.remove();
        }
    }

    private void makeRoom(Key emailKey, Key ipKey, int newBuckets) {
        while (buckets.size() + newBuckets > MAX_BUCKETS) {
            Iterator<Key> iterator = buckets.keySet().iterator();
            while (iterator.hasNext()) {
                Key oldest = iterator.next();
                if (!oldest.equals(emailKey) && !oldest.equals(ipKey)) {
                    iterator.remove();
                    break;
                }
            }
        }
    }

    private record Key(String action, String subject, String value) {}

    private static final class Bucket {
        private final Instant startedAt;
        private int count;

        private Bucket(Instant startedAt) {
            this.startedAt = startedAt;
        }
    }
}
