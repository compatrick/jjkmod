package com.jjkmod.core.input;

/**
 * Handedness-relative hand role. MAIN is the dominant hand; OFF is the other one.
 * The spec's "left hand" locomotion gestures are authored as OFF so left-handed players get a mirror.
 */
public enum HandRole {
    MAIN, OFF;

    public HandSide side(HandSide dominant) {
        return this == MAIN ? dominant : dominant.opposite();
    }
}
