package com.jjkmod.core.gesture;

import com.jjkmod.core.input.HandSide;
import com.jjkmod.core.input.InputFrame;

/**
 * Output of the recognizer.
 *
 * @param hand  the hand that performed a one-handed gesture (dominant side for two-handed gestures)
 * @param frame the (normalized) input frame of the tick the event was produced on
 */
public record GestureEvent(GestureDefinition gesture, Kind kind, HandSide hand, InputFrame frame) {
    public enum Kind {
        /** HOLD gesture completed. */
        TRIGGERED,
        /** CONTINUOUS gesture began. */
        STARTED,
        /** CONTINUOUS gesture still held this tick. */
        ACTIVE,
        /** CONTINUOUS gesture released. */
        ENDED,
        /** CONTINUOUS gesture cut off immediately because tracking was lost. */
        CANCELLED_TRACKING_LOST
    }

    public boolean is(String id) {
        return gesture.id().equals(id);
    }
}
