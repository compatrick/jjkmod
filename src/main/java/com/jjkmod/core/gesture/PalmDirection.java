package com.jjkmod.core.gesture;

import com.jjkmod.core.math.Vec3d;

/** Coarse palm orientation. Classification is exclusive: one direction per hand per tick. */
public enum PalmDirection {
    UP, DOWN, FORWARD, SIDEWAYS, ANY;

    /** Dot-product threshold (about 49 degrees) for UP/DOWN/FORWARD. */
    public static final double THRESHOLD = 0.65;

    public static PalmDirection classify(Vec3d palmNormal, Vec3d headForward) {
        double up = palmNormal.dot(Vec3d.UP);
        if (up >= THRESHOLD) return UP;
        if (up <= -THRESHOLD) return DOWN;
        if (palmNormal.dot(headForward) >= THRESHOLD) return FORWARD;
        return SIDEWAYS;
    }

    public boolean incompatibleWith(PalmDirection o) {
        return this != ANY && o != ANY && this != o;
    }
}
