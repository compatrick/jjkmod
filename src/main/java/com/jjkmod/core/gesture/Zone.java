package com.jjkmod.core.gesture;

/**
 * Body-relative regions a hand can be in. {@link BodyZones#classify} assigns exactly one zone per hand,
 * so two different concrete zones can never both be satisfied at once.
 */
public enum Zone {
    WAIST, CHEST, MOUTH, EYES, TEMPLE, FRONT, NONE, ANY;

    public boolean incompatibleWith(Zone o) {
        return this != ANY && o != ANY && this != o;
    }
}
