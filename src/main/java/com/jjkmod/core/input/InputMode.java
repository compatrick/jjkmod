package com.jjkmod.core.input;

/** The active control scheme. All modes reach the same server-side actions. */
public enum InputMode {
    /** Real finger tracking: hand signs and gesture locomotion. */
    HAND_TRACKING,
    /** VR controllers: Vivecraft locomotion, Grip opens the ability menu, point + Trigger activates. */
    VR_CONTROLLERS,
    /** Keyboard and mouse. */
    DESKTOP;

    public boolean usesGestures() {
        return this == HAND_TRACKING;
    }
}
