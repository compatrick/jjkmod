package com.jjkmod.client.vr;

import com.jjkmod.JjkMod;
import com.jjkmod.core.input.InputProvider;
import net.neoforged.fml.ModList;

import java.util.Optional;

/**
 * The only entry point to Vivecraft classes. Checks the mod is present before touching any Vivecraft type, so the mod
 * runs without Vivecraft installed (desktop) and the JVM never resolves Vivecraft classes in that case.
 */
public final class VivecraftCompat {
    private VivecraftCompat() {}

    public static boolean isInstalled() {
        return ModList.get().isLoaded("vivecraft");
    }

    public static Optional<InputProvider> create() {
        if (!isInstalled()) return Optional.empty();
        try {
            return Optional.of(Factory.make());
        } catch (Throwable t) {
            // API mismatch with an unexpected Vivecraft version: keep running in desktop mode.
            JjkMod.LOGGER.error("Vivecraft is installed but its API could not be used; VR input disabled", t);
            return Optional.empty();
        }
    }

    /** Separate holder so VivecraftInputProvider is only class-loaded when this method actually runs. */
    private static final class Factory {
        static InputProvider make() {
            return new VivecraftInputProvider();
        }
    }
}
