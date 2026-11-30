package com.jjkmod.core.technique;

/**
 * Black Flash timing (spec 12: "Knuckles of both fists together to prime, then precisely timed strike").
 * A strike lands as Black Flash only inside [{@link #WINDOW_START}, {@link #WINDOW_END}] ticks after priming.
 * Any strike consumes the prime, so it cannot be spammed.
 */
public final class BlackFlashWindow {
    /** 0.4 s after priming. */
    public static final int WINDOW_START = 8;
    /** 0.8 s after priming. */
    public static final int WINDOW_END = 16;

    public enum Result { NOT_PRIMED, TOO_EARLY, BLACK_FLASH, TOO_LATE }

    private long primedAt = Long.MIN_VALUE;

    public void prime(long now) { primedAt = now; }

    public boolean primed(long now) {
        return primedAt != Long.MIN_VALUE && now - primedAt <= WINDOW_END;
    }

    /** Ticks since priming, or -1 when not primed (for the timing indicator). */
    public long elapsed(long now) {
        return primed(now) ? now - primedAt : -1;
    }

    /** Resolves a melee strike at {@code now}; always consumes the prime. */
    public Result strike(long now) {
        if (primedAt == Long.MIN_VALUE) return Result.NOT_PRIMED;
        long dt = now - primedAt;
        primedAt = Long.MIN_VALUE;
        if (dt < WINDOW_START) return Result.TOO_EARLY;
        if (dt > WINDOW_END) return Result.TOO_LATE;
        return Result.BLACK_FLASH;
    }
}
