package com.jjkmod.core.input;

/** The five digits. Pinch data exists for every finger except the thumb (thumb-to-finger). */
public enum Finger {
    THUMB, INDEX, MIDDLE, RING, PINKY;

    public static final Finger[] PINCHABLE = {INDEX, MIDDLE, RING, PINKY};

    /** Index into {@link HandFrame#pinch()} for a pinchable finger, or -1 for the thumb. */
    public int pinchIndex() {
        return this == THUMB ? -1 : ordinal() - 1;
    }
}
