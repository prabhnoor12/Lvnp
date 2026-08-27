package com.learnvlc.server;

import com.sun.net.httpserver.HttpExchange;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/** Fixed-window limiter for one server node. Put a distributed limiter in front when scaling out. */
public final class RateLimiter {
    public record Decision(boolean allowed, long retryAfterSeconds, long remaining) {}
    private record Window(long startedAtMillis, int count) {}
    private final int limit;
    private final long windowMillis;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimiter(int requestsPerMinute) {
        limit = Math.max(1, requestsPerMinute);
        windowMillis = Duration.ofMinutes(1).toMillis();
    }

    public int limit() { return limit; }

    public Decision check(HttpExchange exchange) {
        // Do not trust a client-supplied X-Forwarded-For header. A reverse proxy can
        // normalize the peer address before traffic reaches this process.
        String address = exchange.getRemoteAddress().getAddress().getHostAddress();
        // Use the peer address for the bucket so rotating invalid bearer strings
        // cannot evade throttling. A trusted gateway can provide a stable client
        // identity before this process if finer-grained limits are needed.
        String key = address;
        long now = System.currentTimeMillis();
        final Decision[] decision = new Decision[1];
        windows.compute(key, (ignored, previous) -> {
            Window current = previous == null || now - previous.startedAtMillis() >= windowMillis ? new Window(now, 0) : previous;
            int next = current.count() + 1;
            if (next > limit) {
                long retry = Math.max(1, (windowMillis - (now - current.startedAtMillis()) + 999) / 1000);
                decision[0] = new Decision(false, retry, 0);
                return current;
            }
            decision[0] = new Decision(true, 0, limit - next);
            return new Window(current.startedAtMillis(), next);
        });
        return decision[0];
    }
}
