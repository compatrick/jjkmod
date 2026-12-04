package com.jjkmod.core.net;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-key token buckets for client requests (spec 20: "validate input rates"). Each key (player + request kind) holds up
 * to {@code burst} tokens and regains {@code perSecond} tokens a second (20 ticks). A request spends one token; with
 * none left it is dropped. Every request is user-driven (buttons, gestures, keys), so honest players never get near the
 * limits; a modified client flooding the server does. Time is in game ticks so tests are deterministic.
 */
public final class RequestLimiter {
    private final double burst;
    private final double perTick;
    private final Map<String, double[]> buckets = new HashMap<>(); // key -> {tokens, lastTick}
    private long dropped;

    public RequestLimiter(double burst, double perSecond) {
        if (burst < 1 || perSecond <= 0) throw new IllegalArgumentException("burst >= 1 and perSecond > 0 required");
        this.burst = burst;
        this.perTick = perSecond / 20.0;
    }

    /** Spends a token for {@code key} at {@code tick}; false if the request should be dropped. */
    public synchronized boolean allow(String key, long tick) {
        double[] b = buckets.computeIfAbsent(key, k -> new double[]{burst, tick});
        long elapsed = Math.max(0, tick - (long) b[1]);
        b[0] = Math.min(burst, b[0] + elapsed * perTick);
        b[1] = Math.max(b[1], tick);
        if (b[0] >= 1) {
            b[0] -= 1;
            return true;
        }
        dropped++;
        return false;
    }

    /** Forgets every key starting with {@code prefix} (a player who logged out). */
    public synchronized void forget(String prefix) {
        buckets.keySet().removeIf(k -> k.startsWith(prefix));
    }

    /** Requests dropped since the last call (for throttled logging). */
    public synchronized long takeDropped() {
        long n = dropped;
        dropped = 0;
        return n;
    }

    public synchronized int trackedKeys() {
        return buckets.size();
    }
}
