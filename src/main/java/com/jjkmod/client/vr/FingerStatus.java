package com.jjkmod.client.vr;

/**
 * What SteamVR is actually reporting for each hand's skeleton, for the menu and the log. No Vivecraft imports, so
 * screens can read it safely when Vivecraft isn't installed.
 */
public final class FingerStatus {
    private FingerStatus() {}

    public enum State {
        /** No VR session (or Vivecraft not installed). */
        NO_VR,
        /** The skeleton actions aren't in the SteamVR manifest/binding. */
        NO_ACTION,
        /** The action exists but SteamVR reports it inactive: usually a custom binding without the skeleton. */
        INACTIVE,
        /** SteamVR returned an error code reading the skeleton. */
        ERROR,
        /** "Estimated" skeleton whose finger values haven't moved yet (not trusted until they do). */
        ESTIMATED_WAITING,
        /** "Estimated" from controller sensors, confirmed live (finger values move): used. */
        ESTIMATED_LIVE,
        /** "Partial" (e.g. capacitive controllers): used. */
        PARTIAL,
        /** "Full" (optical hand tracking, Index-style controllers): used. */
        FULL;

        public boolean usable() {
            return this == ESTIMATED_LIVE || this == PARTIAL || this == FULL;
        }
    }

    private static volatile State left = State.NO_VR, right = State.NO_VR;
    private static volatile int leftError, rightError;

    public static State left() { return left; }
    public static State right() { return right; }
    public static int leftError() { return leftError; }
    public static int rightError() { return rightError; }

    /** Records a hand's state; returns true when it changed (the caller logs changes). */
    static boolean set(boolean isLeft, State s, int error) {
        State old = isLeft ? left : right;
        if (isLeft) {
            left = s;
            leftError = error;
        } else {
            right = s;
            rightError = error;
        }
        return old != s;
    }

    public static void reset() {
        left = State.NO_VR;
        right = State.NO_VR;
    }

    /** The more useful of the two hands, for a one-line summary. */
    public static State best() {
        return left.ordinal() >= right.ordinal() ? left : right;
    }
}
