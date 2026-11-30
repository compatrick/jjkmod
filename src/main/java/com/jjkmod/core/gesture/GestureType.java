package com.jjkmod.core.gesture;

public enum GestureType {
    /** Fires once after the pose is held for holdTicks, then must be released to re-arm. */
    HOLD,
    /** Active for as long as the pose is held (e.g. locomotion pinch). Emits STARTED, ACTIVE..., ENDED. */
    CONTINUOUS
}
