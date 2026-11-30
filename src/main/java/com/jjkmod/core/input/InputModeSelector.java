package com.jjkmod.core.input;

/**
 * Picks the active {@link InputMode} from live capabilities and the player's preference, re-evaluated
 * every tick so switching (e.g. putting controllers down) is detected rather than assumed.
 *
 * <p>Hand-tracking mode additionally requires the hands to actually be tracked. After
 * {@link #TRACKING_FAILURE_TICKS} consecutive ticks without usable hands, the selector falls back to
 * controllers (if present) so the player is never left without input.
 */
public final class InputModeSelector {
    /** 2 seconds at 20 TPS. */
    public static final int TRACKING_FAILURE_TICKS = 40;

    public enum Preference { AUTO, HAND_TRACKING, VR_CONTROLLERS, DESKTOP }

    private Preference preference = Preference.AUTO;
    private InputMode current = InputMode.DESKTOP;
    private int untrackedTicks = 0;
    private boolean changedLastUpdate = false;

    public Preference preference() { return preference; }
    public void setPreference(Preference p) { preference = p; }
    public InputMode current() { return current; }

    /** True if the most recent {@link #update} switched modes (callers should stop locomotion/casting). */
    public boolean changedLastUpdate() { return changedLastUpdate; }

    /**
     * @param caps         currently available capabilities
     * @param handsTracked whether at least one hand is currently tracked with usable confidence
     */
    public InputMode update(InputCapabilities caps, boolean handsTracked) {
        untrackedTicks = handsTracked ? 0 : untrackedTicks + 1;
        InputMode next = choose(caps);
        changedLastUpdate = next != current;
        current = next;
        return current;
    }

    private InputMode choose(InputCapabilities caps) {
        boolean handTrackingUsable = caps.handPoses() && caps.fingerTracking()
                && untrackedTicks < TRACKING_FAILURE_TICKS;
        boolean controllersUsable = caps.handPoses() && caps.controllers();

        switch (preference) {
            case HAND_TRACKING -> {
                if (handTrackingUsable) return InputMode.HAND_TRACKING;
            }
            case VR_CONTROLLERS -> {
                if (controllersUsable) return InputMode.VR_CONTROLLERS;
            }
            case DESKTOP -> {
                if (caps.keyboardMouse()) return InputMode.DESKTOP;
            }
            case AUTO -> { }
        }
        // AUTO, or the preferred mode is unavailable: best available.
        if (handTrackingUsable) return InputMode.HAND_TRACKING;
        if (controllersUsable) return InputMode.VR_CONTROLLERS;
        return InputMode.DESKTOP;
    }
}
