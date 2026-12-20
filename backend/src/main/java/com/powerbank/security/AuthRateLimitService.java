package com.powerbank.security;

import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/** Per-process throttles for credential and one-time-code endpoints; persistence can be added for clustered deployments. */
@Service
public class AuthRateLimitService implements IAuthRateLimitService {
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public void check(String action, String identifier, String clientAddress, int limit, Duration duration) {
        long now = System.nanoTime();
        long period = duration.toNanos();
        String ip = clientAddress == null || clientAddress.isBlank() ? "unknown" : clientAddress;
        String user = identifier == null ? "unknown" : identifier.trim().toLowerCase(java.util.Locale.ROOT);
        consume(action + ":ip:" + ip, limit * 20, period, now);
        consume(action + ":user:" + user, limit, period, now);
        if (windows.size() > 20_000) windows.entrySet().removeIf(entry -> now - entry.getValue().startedAt > period * 2);
    }

    private void consume(String key, int limit, long period, long now) {
        Window window = windows.compute(key, (ignored, old) ->
                old == null || now - old.startedAt >= period ? new Window(now, 1) : old.next());
        if (window.count > limit) {
            long seconds = Math.max(1, Duration.ofNanos(period - Math.max(0, now - window.startedAt)).toSeconds());
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "AUTH_RATE_LIMITED",
                    "Too many attempts. Please wait " + seconds + " seconds and try again.");
        }
    }

    private record Window(long startedAt, int count) {
        Window next() { return new Window(startedAt, count + 1); }
    }
}
