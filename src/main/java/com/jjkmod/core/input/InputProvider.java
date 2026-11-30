package com.jjkmod.core.input;

/**
 * Source of hand data (Vivecraft, a future OpenXR hand-tracking backend, or a mock in tests).
 * Implementations must report capabilities honestly; a provider that cannot read fingers must say so.
 */
public interface InputProvider {
    /** Stable id for logs/config, e.g. "vivecraft", "mock". */
    String id();

    /** Capabilities available at this moment (they can change, e.g. headset removed). */
    InputCapabilities capabilities();

    /** Sample the current tick. Must return {@link HandFrame#UNTRACKED} hands when data is unavailable. */
    InputFrame poll(long tick);
}
