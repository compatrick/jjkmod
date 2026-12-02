package com.jjkmod.core.domain;

import com.jjkmod.core.domain.DomainRoster.Grade;

/**
 * A clash between two overlapping domains (spec 10). For {@link #RESOLVE_TICKS} the realm is split 50/50 and
 * sure-hit effects are suspended. Then the higher effective grade wins; if equal, higher refinement wins; an exact tie
 * becomes a stability fight where damage to a caster weakens their domain until one shatters.
 */
public final class DomainClash {
    public static final int RESOLVE_TICKS = 3 * 20;
    /** Stability lost per point of damage the caster takes during a tie (proposed: 20 hearts of damage to shatter). */
    public static final double STABILITY_PER_DAMAGE = 2.5;

    public enum Side { A, B }

    public enum State { RESOLVING, STABILITY, WON_A, WON_B }

    /** Who wins on paper: A, B, or null for an exact tie. */
    public static Side compare(Grade ga, int ra, Grade gb, int rb) {
        if (ga != gb) return ga.ordinal() > gb.ordinal() ? Side.A : Side.B;
        if (ra != rb) return ra > rb ? Side.A : Side.B;
        return null;
    }

    private final Grade gradeA, gradeB;
    private final int refA, refB;
    private final long start;
    private State state = State.RESOLVING;
    private double stabilityA = 100, stabilityB = 100;

    public DomainClash(Grade gradeA, int refA, Grade gradeB, int refB, long start) {
        this.gradeA = gradeA;
        this.refA = refA;
        this.gradeB = gradeB;
        this.refB = refB;
        this.start = start;
    }

    public State state() { return state; }
    public double stability(Side s) { return s == Side.A ? stabilityA : stabilityB; }

    public boolean resolved() {
        return state == State.WON_A || state == State.WON_B;
    }

    public Side winner() {
        return state == State.WON_A ? Side.A : state == State.WON_B ? Side.B : null;
    }

    public State tick(long now) {
        if (state == State.RESOLVING && now - start >= RESOLVE_TICKS) {
            Side w = compare(gradeA, refA, gradeB, refB);
            state = w == null ? State.STABILITY : w == Side.A ? State.WON_A : State.WON_B;
        }
        return state;
    }

    /** A caster took damage. Only matters in a stability fight. */
    public State onCasterDamaged(Side who, double damage) {
        if (state != State.STABILITY || damage <= 0) return state;
        if (who == Side.A) stabilityA = Math.max(0, stabilityA - damage * STABILITY_PER_DAMAGE);
        else stabilityB = Math.max(0, stabilityB - damage * STABILITY_PER_DAMAGE);
        if (stabilityA <= 0) state = State.WON_B;
        else if (stabilityB <= 0) state = State.WON_A;
        return state;
    }

    /** A side's caster is gone (death, logout, left): the other side wins at once. */
    public State forfeit(Side loser) {
        if (!resolved()) state = loser == Side.A ? State.WON_B : State.WON_A;
        return state;
    }
}
