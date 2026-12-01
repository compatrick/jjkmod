package com.jjkmod.core.ability;

/**
 * A limited number of charges that expire: used for empowered strikes (Ratio 7:3, Virtual Mass, Executioner's
 * Sword) and Inverse's inverted hits.
 */
public final class HitCharges {
    private int charges;
    private long until;
    private double value;

    public void grant(int charges, long until, double value) {
        this.charges = charges;
        this.until = until;
        this.value = value;
    }

    public boolean active(long now) {
        return charges > 0 && now < until;
    }

    /** Uses one charge and returns its value, or returns {@code fallback} if none is active. */
    public double consume(long now, double fallback) {
        if (!active(now)) {
            charges = 0;
            return fallback;
        }
        charges--;
        return value;
    }

    public int charges(long now) {
        return active(now) ? charges : 0;
    }

    public void clear() {
        charges = 0;
    }
}
