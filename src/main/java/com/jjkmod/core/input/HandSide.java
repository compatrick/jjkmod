package com.jjkmod.core.input;

/** Physical hand. Gestures are authored in terms of {@link HandRole} and mapped through handedness. */
public enum HandSide {
    LEFT, RIGHT;

    public HandSide opposite() {
        return this == LEFT ? RIGHT : LEFT;
    }
}
