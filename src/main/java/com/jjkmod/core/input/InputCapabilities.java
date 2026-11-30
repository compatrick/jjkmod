package com.jjkmod.core.input;

/**
 * What an input provider can actually deliver right now. Detected at runtime, never assumed.
 *
 * @param handPoses      6-DoF hand/controller positions are available (VR active)
 * @param fingerTracking per-finger curl/pinch data from a real source (optical hand tracking or skeletal input)
 * @param controllers    VR controller buttons are available
 * @param keyboardMouse  keyboard and mouse are available
 */
public record InputCapabilities(boolean handPoses, boolean fingerTracking, boolean controllers, boolean keyboardMouse) {
    public static final InputCapabilities NONE = new InputCapabilities(false, false, false, false);
    public static final InputCapabilities DESKTOP = new InputCapabilities(false, false, false, true);

    /** Combines what several providers offer. */
    public InputCapabilities union(InputCapabilities o) {
        return new InputCapabilities(handPoses || o.handPoses, fingerTracking || o.fingerTracking,
                controllers || o.controllers, keyboardMouse || o.keyboardMouse);
    }
}
