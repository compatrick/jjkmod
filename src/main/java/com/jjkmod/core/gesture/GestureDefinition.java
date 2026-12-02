package com.jjkmod.core.gesture;

import com.jjkmod.core.input.HandRole;

/**
 * One entry of the data-driven gesture registry. The same definition drives real gameplay, tutorials and the
 * Hand Sign Guide, so instructions live alongside the recognition rules.
 *
 * <p>Hands: either {@code main}/{@code off} (one or both) or {@code either} (one hand, whichever matches).
 */
public record GestureDefinition(
        String id,
        String category,
        GestureType type,
        int holdTicks,
        int rearmTicks,
        int graceTicks,
        HandConstraint main,
        HandConstraint off,
        HandConstraint either,
        double maxHandDistance,
        double minHandDistance,
        String name,
        String instructions,
        String controllerInstructions,
        String desktopInstructions
) {
    public boolean twoHanded() {
        return main != null && off != null;
    }

    /** Constraint for a role, or null if this gesture does not constrain that role. */
    public HandConstraint constraintFor(HandRole role) {
        return role == HandRole.MAIN ? main : off;
    }

    /**
     * How specific the sign is: the number of individual requirements (finger states, pinch, zone, palm, motion,
     * hand distance) across its hands. When two signs match the same hand at once, the more specific one wins
     * (a precise innate sign is never swallowed by a looser always-on gesture).
     */
    public int specificity() {
        int n = 0;
        for (HandConstraint h : new HandConstraint[]{main, off, either}) {
            if (h == null) continue;
            for (com.jjkmod.core.input.Finger f : com.jjkmod.core.input.Finger.values()) {
                if (h.finger(f) != FingerState.ANY) n++;
            }
            if (h.pinch() != null) n++;
            if (h.zone() != Zone.ANY) n++;
            if (h.palm() != PalmDirection.ANY) n++;
            if (h.motion() != MotionKind.ANY) n++;
        }
        if (!Double.isNaN(maxHandDistance)) n++;
        if (!Double.isNaN(minHandDistance)) n++;
        return n;
    }

    /** Hold time in seconds at 20 ticks/second (for the guide). */
    public double holdSeconds() {
        return holdTicks / 20.0;
    }
}
