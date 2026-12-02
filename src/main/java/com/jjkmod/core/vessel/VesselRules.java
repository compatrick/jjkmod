package com.jjkmod.core.vessel;

import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.Rng;

/**
 * Sukuna's Vessel (spec section 5). Pure rules: the server supplies the mode, time and random source.
 *
 * <ul>
 *   <li>First successful consumption: Calamity unlock, 1/20 fingers, immunity to finger poisoning.</li>
 *   <li>Acceptance: Creative 100%, Survival 50%, Hardcore 50% (server override possible).</li>
 *   <li>Rejection: countdown (Survival 5 s, Hardcore 3 s, Creative 10 s, harmless); extract to survive. Extraction
 *       drops the finger, brings temporary weakness and a 60 s retry cooldown; failure kills outside Creative.</li>
 *   <li>Fingers are capped at 20. Each finger past 20 while using Sukuna's Vessel forces normal Sukuna for 60 s more
 *       (overload); no manual cancel until it expires.</li>
 * </ul>
 */
public final class VesselRules {
    private VesselRules() {}

    public static final String VESSEL = "jjkmod:sukunas_vessel";
    public static final int MAX_FINGERS = 20;
    public static final int OVERLOAD_TICKS_PER_FINGER = 60 * 20;
    public static final int RETRY_COOLDOWN_TICKS = 60 * 20;
    public static final int EXTRACTION_WEAKNESS_TICKS = 30 * 20;
    /** Spec 13: a successful finger grants +500 permanent capacity (up to the capacity cap). */
    public static final double FINGER_CAPACITY = 500;

    public static int defaultChancePercent(Mode mode) {
        return mode == Mode.CREATIVE ? 100 : 50;
    }

    public static int countdownTicks(Mode mode) {
        return switch (mode) {
            case SURVIVAL -> 5 * 20;
            case HARDCORE -> 3 * 20;
            case CREATIVE -> 10 * 20;
        };
    }

    public enum Outcome {
        /** First consumption accepted: now a vessel with 1 finger. */
        ACCEPTED,
        /** Rejected: the extraction countdown started. */
        REJECTED,
        /** Already a vessel: one more permanent finger. */
        FINGER_ADDED,
        /** Already at 20 while using the Vessel: overload extended. */
        OVERLOAD,
        /** Already at 20 and not using the Vessel: a surge of cursed energy (proposed, D-052). */
        SURGE,
        /** Still recovering from an extraction: the finger is refused (and kept). */
        RETRY_COOLDOWN,
        /** A rejection is already in progress. */
        BUSY,
        /** God of Jujutsu equipped at 20 fingers: Divine/Mortal Ascension instead (spec 9). */
        ASCENSION
    }

    public static boolean isVessel(ProgressionData d, boolean creative) {
        return d.owned.contains(VESSEL) || (creative && d.creativeOwned.contains(VESSEL));
    }

    /**
     * Consumes one finger.
     *
     * @param chancePercent acceptance chance for a first consumption (mode default unless overridden)
     * @param usingVessel   Sukuna's Vessel is the active innate (for overload)
     */
    public static Outcome consume(ProgressionData d, Mode mode, long now, int chancePercent, boolean usingVessel, Rng rng) {
        boolean creative = mode == Mode.CREATIVE;
        if (d.rejectionUntil > 0) return Outcome.BUSY;
        if (!isVessel(d, creative)) {
            if (now < d.vesselRetryAt && !creative) return Outcome.RETRY_COOLDOWN;
            if (rng.nextDouble() * 100 < Math.max(0, Math.min(100, chancePercent))) {
                if (creative) {
                    d.creativeOwned.add(VESSEL); // Creative test: never legitimate progress
                    d.creativeFingers = Math.max(1, d.creativeFingers);
                } else {
                    d.owned.add(VESSEL);
                    d.fingers = 1;
                    CursedEnergy.addEarnedCapacity(d, FINGER_CAPACITY);
                    if (d.equipped == null) d.equipped = VESSEL;
                }
                return Outcome.ACCEPTED;
            }
            d.rejectionUntil = now + countdownTicks(mode);
            return Outcome.REJECTED;
        }
        if (creative) {
            // Creative counts its own test fingers (never legitimate progress): overload only past 20, as in Survival.
            // (Abilities still treat Creative as having all 20, for testing; see AbilityService.fingers.)
            int have = Math.max(d.fingers, d.creativeFingers);
            if (have < MAX_FINGERS) {
                d.creativeFingers = have + 1;
                return Outcome.FINGER_ADDED;
            }
            if (usingVessel) {
                overload(d, now);
                return Outcome.OVERLOAD;
            }
            return Outcome.SURGE;
        }
        if (d.fingers < MAX_FINGERS) {
            d.fingers++;
            CursedEnergy.addEarnedCapacity(d, FINGER_CAPACITY);
            return Outcome.FINGER_ADDED;
        }
        if (usingVessel) {
            overload(d, now);
            return Outcome.OVERLOAD;
        }
        return Outcome.SURGE;
    }

    private static void overload(ProgressionData d, long now) {
        d.overloadUntil = Math.max(now, d.overloadUntil) + OVERLOAD_TICKS_PER_FINGER;
        d.form = "sukuna"; // forced NORMAL Sukuna, never Heian
        d.formSince = now;
    }

    /** Fingers eaten so far in this mode (Creative keeps a separate test count, starting from the legitimate one). */
    public static int fingersEaten(ProgressionData d, boolean creative) {
        return creative ? Math.max(d.fingers, d.creativeFingers) : d.fingers;
    }

    public static boolean overloaded(ProgressionData d, long now) {
        return d.overloadUntil > now;
    }

    public enum Rejection { NONE, PENDING, EXTRACTED, FAILED }

    /** Extraction attempt (gesture, emergency menu or key): only works while a rejection is pending. */
    public static Rejection extract(ProgressionData d, long now) {
        if (d.rejectionUntil <= 0) return Rejection.NONE;
        if (now > d.rejectionUntil) return Rejection.FAILED; // too late (caller resolves failure)
        d.rejectionUntil = 0;
        d.vesselRetryAt = now + RETRY_COOLDOWN_TICKS;
        return Rejection.EXTRACTED;
    }

    /** Called every tick: reports a failure once the countdown runs out (and clears it). */
    public static Rejection tick(ProgressionData d, long now) {
        if (d.rejectionUntil <= 0) return Rejection.NONE;
        if (now <= d.rejectionUntil) return Rejection.PENDING;
        d.rejectionUntil = 0;
        d.vesselRetryAt = now + RETRY_COOLDOWN_TICKS;
        return Rejection.FAILED;
    }
}
