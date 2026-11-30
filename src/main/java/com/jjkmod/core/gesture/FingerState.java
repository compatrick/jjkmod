package com.jjkmod.core.gesture;

/** Required state of one finger. Curls between the two thresholds satisfy neither, so half-bent fingers never match. */
public enum FingerState {
    EXTENDED, CURLED, ANY;

    public boolean incompatibleWith(FingerState o) {
        return (this == EXTENDED && o == CURLED) || (this == CURLED && o == EXTENDED);
    }
}
