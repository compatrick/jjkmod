package com.jjkmod.core.input;

import com.jjkmod.core.math.Vec3d;

/**
 * Scriptable provider for automated tests (spec section 1: "a mock provider for automated tests").
 * Tests set the hands/head each tick; the provider never fabricates data on its own.
 */
public final class MockInputProvider implements InputProvider {
    private InputCapabilities capabilities;
    private Vec3d head = new Vec3d(0, 1.6, 0);
    private double yaw = 0;
    private HandFrame left = HandFrame.UNTRACKED;
    private HandFrame right = HandFrame.UNTRACKED;

    public MockInputProvider(InputCapabilities capabilities) {
        this.capabilities = capabilities;
    }

    public MockInputProvider setCapabilities(InputCapabilities c) { capabilities = c; return this; }
    public MockInputProvider setHead(Vec3d pos, double yawDegrees) { head = pos; yaw = yawDegrees; return this; }
    public MockInputProvider setLeft(HandFrame f) { left = f; return this; }
    public MockInputProvider setRight(HandFrame f) { right = f; return this; }
    public MockInputProvider setHands(HandFrame l, HandFrame r) { left = l; right = r; return this; }

    @Override public String id() { return "mock"; }
    @Override public InputCapabilities capabilities() { return capabilities; }

    @Override
    public InputFrame poll(long tick) {
        return new InputFrame(tick, head, yaw, left, right);
    }
}
