package com.andy.recallify.shared.security;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class RequestRateLimiter {
    private static final long WINDOW_MILLIS = Duration.ofMinutes(1).toMillis();
    private static final int MAX_TRACKED_KEYS = 10_000;
    private final Map<String, Window> windows = new LinkedHashMap<>();

    public synchronized long hit(String key, int limit) {
        long now = System.currentTimeMillis();
        Iterator<Window> iterator = windows.values().iterator();
        // Insertion order is start order, so everything after the first live window is live too.
        while (iterator.hasNext()) {
            if (now - iterator.next().startedAt < WINDOW_MILLIS) break;
            iterator.remove();
        }

        Window window = windows.get(key);
        if (window == null) {
            // shortcut: per-instance limits, use a shared store if the API is scaled across instances.
            if (windows.size() >= MAX_TRACKED_KEYS) windows.remove(windows.keySet().iterator().next());
            windows.put(key, new Window(now));
            return 0;
        }
        if (window.requests >= limit) return Math.max(1, (WINDOW_MILLIS - (now - window.startedAt) + 999) / 1000);
        window.requests++;
        return 0;
    }

    private static final class Window {
        private final long startedAt;
        private int requests = 1;

        private Window(long now) {
            this.startedAt = now;
        }
    }
}
