package com.jjkmod.core.net;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RequestLimiterTest {

    @Test
    void burstIsAllowedThenFloodIsDropped() {
        RequestLimiter l = new RequestLimiter(20, 10);
        int ok = 0;
        for (int i = 0; i < 500; i++) if (l.allow("p:cast", 100)) ok++;
        assertEquals(20, ok, "only the burst gets through in one tick");
        assertEquals(480, l.takeDropped());
        assertEquals(0, l.takeDropped(), "takeDropped resets");
    }

    @Test
    void tokensRefillOverTime() {
        RequestLimiter l = new RequestLimiter(5, 10); // 10 per second = 0.5 per tick
        for (int i = 0; i < 5; i++) assertTrue(l.allow("k", 0));
        assertFalse(l.allow("k", 0));
        assertFalse(l.allow("k", 1), "half a token after one tick");
        assertTrue(l.allow("k", 2), "a whole token after two ticks");
        // A long pause refills only up to the burst.
        int ok = 0;
        for (int i = 0; i < 50; i++) if (l.allow("k", 10_000)) ok++;
        assertEquals(5, ok);
    }

    @Test
    void humanPaceIsNeverLimited() {
        // A very fast human: 5 requests a second (one every 4 ticks) for ten minutes.
        RequestLimiter l = new RequestLimiter(20, 10);
        for (long t = 0; t < 20 * 600; t += 4) assertTrue(l.allow("p:spin", t), "dropped at tick " + t);
        assertEquals(0, l.takeDropped());
    }

    @Test
    void keysAreIndependentAndForgettable() {
        RequestLimiter l = new RequestLimiter(1, 1);
        assertTrue(l.allow("alice:cast", 0));
        assertFalse(l.allow("alice:cast", 0));
        assertTrue(l.allow("alice:spin", 0), "another request kind has its own bucket");
        assertTrue(l.allow("bob:cast", 0), "another player has their own bucket");
        l.forget("alice:");
        assertEquals(1, l.trackedKeys());
        assertTrue(l.allow("alice:cast", 0), "a forgotten player starts fresh");
    }

    @Test
    void clockGoingBackwardsDoesNotMintTokens() {
        RequestLimiter l = new RequestLimiter(2, 20);
        assertTrue(l.allow("k", 100));
        assertTrue(l.allow("k", 100));
        assertFalse(l.allow("k", 50), "an earlier tick must not refill");
    }

    @Test
    void rejectsNonsenseSettings() {
        assertThrows(IllegalArgumentException.class, () -> new RequestLimiter(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new RequestLimiter(5, 0));
    }
}
