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

    /** Hold time in seconds at 20 ticks/second (for the guide). */
    public double holdSeconds() {
        return holdTicks / 20.0;
    }
}
