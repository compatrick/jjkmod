package com.jjkmod.core.challenge;

import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.spin.ProgressionData;

/**
 * The Honored One challenge (spec 7). Pure rules and the per-challenge state machine; the server supplies time,
 * health and events.
 *
 * <pre>
 * CHANNEL (5 s into the Inverted Spear, Limitless active)
 *   -> TUTORIAL   interactive RCT lesson: no timer, no cost; heal once to continue
 *   -> FIGHT      100-75% physical combat, 75-50% Breaking Infinity (spear, chain, katana)
 *   -> NEAR_DEATH at 50%: scripted half-heart hit, Toji pauses, RCT countdown (15 s / 8 s / unlimited)
 *   -> AWAKENING  cinematic after the heal
 *   -> FINISHER   learn the 200% Hollow Purple and fire it at Toji (free, safe charge, retry on a miss)
 *   -> DONE       The Honored One unlocked; the Inverted Spear is returned
 * </pre>
 */
public final class TojiChallenge {
    public static final String LIMITLESS = "jjkmod:limitless";
    public static final String HONORED_ONE = "jjkmod:the_honored_one";
    public static final int CHANNEL_TICKS = 5 * 20;
    public static final int AWAKENING_TICKS = 6 * 20;

    public enum Stage { TUTORIAL, FIGHT, NEAR_DEATH, AWAKENING, FINISHER, DONE, FAILED }

    public enum Phase { PHYSICAL, BREAKING_INFINITY }

    public enum Entry { OK, NEED_LIMITLESS, ALREADY_HONORED, BUSY, BOSS_NEARBY }

    /** Proposed boss health (spec 7): Creative 300, Survival 500, Hardcore 750. */
    public static double bossHealth(Mode mode) {
        return switch (mode) {
            case CREATIVE -> 300;
            case SURVIVAL -> 500;
            case HARDCORE -> 750;
        };
    }

    /** How long a spear hit stops Infinity from being re-cast: 3 / 5 / 8 s. */
    public static int infinityInterruptTicks(Mode mode) {
        return switch (mode) {
            case CREATIVE -> 3 * 20;
            case SURVIVAL -> 5 * 20;
            case HARDCORE -> 8 * 20;
        };
    }

    /** RCT countdown after the scripted hit: Survival 15 s, Hardcore 8 s, Creative unlimited (-1). */
    public static int rctCountdownTicks(Mode mode) {
        return switch (mode) {
            case SURVIVAL -> 15 * 20;
            case HARDCORE -> 8 * 20;
            case CREATIVE -> -1;
        };
    }

    public static Phase phase(double healthFraction) {
        return healthFraction > 0.75 ? Phase.PHYSICAL : Phase.BREAKING_INFINITY;
    }

    /**
     * Entry prerequisites (proposed, D-058): Limitless must be the active innate. Legitimate owners of The Honored One
     * can't farm the challenge; Creative may always retry it as a test.
     */
    public static Entry canEnter(ProgressionData d, boolean creative, String activeInnate, boolean busy, boolean vanillaBossNearby) {
        if (busy) return Entry.BUSY;
        if (vanillaBossNearby) return Entry.BOSS_NEARBY;
        if (!creative && d.owned.contains(HONORED_ONE)) return Entry.ALREADY_HONORED;
        if (!LIMITLESS.equals(activeInnate) && !HONORED_ONE.equals(activeInnate)) return Entry.NEED_LIMITLESS;
        return Entry.OK;
    }

    /** Victory: Creative only grants a test unlock, never legitimate progression. */
    public static void awaken(ProgressionData d, boolean creative) {
        if (creative) {
            if (!d.owned.contains(HONORED_ONE)) d.creativeOwned.add(HONORED_ONE);
        } else {
            d.owned.add(HONORED_ONE);
            if (d.equipped == null || LIMITLESS.equals(d.equipped)) d.equipped = HONORED_ONE;
        }
    }

    // ------------------------------------------------------------------ state machine

    private final Mode mode;
    private Stage stage = Stage.TUTORIAL;
    private long stageSince;
    private long countdownUntil = -1;
    private int misses;

    public TojiChallenge(Mode mode, long now) {
        this.mode = mode;
        this.stageSince = now;
    }

    public Mode mode() { return mode; }
    public Stage stage() { return stage; }
    public long stageSince() { return stageSince; }
    public int misses() { return misses; }

    /** Ticks left on the RCT countdown, or -1 when there is none (or it's unlimited). */
    public long countdownLeft(long now) {
        return stage == Stage.NEAR_DEATH && countdownUntil >= 0 ? Math.max(0, countdownUntil - now) : -1;
    }

    /** The player is protected from all other damage while scripted or instructional stages run. */
    public boolean playerProtected() {
        return stage == Stage.TUTORIAL || stage == Stage.NEAR_DEATH || stage == Stage.AWAKENING || stage == Stage.FINISHER;
    }

    /** Toji only fights during FIGHT; he waits (and can't be hurt) otherwise. */
    public boolean bossActive() {
        return stage == Stage.FIGHT;
    }

    private void go(Stage s, long now) {
        stage = s;
        stageSince = now;
    }

    /** A Reverse Cursed Technique cast while in the challenge. Returns true if it advanced the challenge. */
    public boolean onRct(long now) {
        switch (stage) {
            case TUTORIAL -> {
                go(Stage.FIGHT, now);
                return true;
            }
            case NEAR_DEATH -> {
                go(Stage.AWAKENING, now);
                countdownUntil = -1;
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** Toji's health changed. At or below half, the scripted near-death moment starts. Returns true when it does. */
    public boolean onBossHealth(double fraction, long now) {
        if (stage == Stage.FIGHT && fraction <= 0.5) {
            int ticks = rctCountdownTicks(mode);
            countdownUntil = ticks < 0 ? -1 : now + ticks;
            go(Stage.NEAR_DEATH, now);
            return true;
        }
        return false;
    }

    /** Called every tick. */
    public Stage tick(long now) {
        if (stage == Stage.NEAR_DEATH && countdownUntil >= 0 && now > countdownUntil) go(Stage.FAILED, now);
        else if (stage == Stage.AWAKENING && now - stageSince >= AWAKENING_TICKS) go(Stage.FINISHER, now);
        return stage;
    }

    /** The tutorial 200% Purple was released: a hit ends the challenge, a miss allows a retry. */
    public boolean onFinisher(boolean hit, long now) {
        if (stage != Stage.FINISHER) return false;
        if (hit) go(Stage.DONE, now);
        else misses++;
        return hit;
    }
}
