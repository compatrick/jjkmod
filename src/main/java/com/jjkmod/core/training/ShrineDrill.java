package com.jjkmod.core.training;

/**
 * Simple Domain training simulates Malevolent Shrine (spec 12): a telegraphed guaranteed-hit slash every cycle.
 * Having Simple Domain active when the slash lands passes; otherwise the exercise restarts. Training is safe:
 * the slash never deals real damage.
 */
public final class ShrineDrill {
    /** Calm period before the warning. */
    public static final int CALM_TICKS = 40;
    /** Warning telegraph (red markers + sound) before the slash: 3 s, enough to form the seal. */
    public static final int WARNING_TICKS = 60;

    public enum Event { NONE, WARNING, BLOCKED, HIT }

    private long cycleStart;

    public ShrineDrill(long now) {
        cycleStart = now;
    }

    /** Ticks until the slash lands (for the HUD), or -1 while calm. */
    public long ticksToSlash(long now) {
        long t = now - cycleStart;
        return t < CALM_TICKS ? -1 : CALM_TICKS + WARNING_TICKS - t;
    }

    public Event tick(long now, boolean simpleDomainActive) {
        long t = now - cycleStart;
        if (t == CALM_TICKS) return Event.WARNING;
        if (t >= CALM_TICKS + WARNING_TICKS) {
            cycleStart = now;
            return simpleDomainActive ? Event.BLOCKED : Event.HIT;
        }
        return Event.NONE;
    }
}
