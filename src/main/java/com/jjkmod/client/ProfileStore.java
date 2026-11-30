package com.jjkmod.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.jjkmod.JjkMod;
import com.jjkmod.core.calibration.CalibrationProfile;
import com.jjkmod.core.tutorial.OnboardingProgress;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/**
 * Client-local persistence for calibration (per device) and onboarding progress (per player profile).
 * Files live in {@code config/jjkmod/}. Writes are atomic so a crash never leaves a half-written file.
 *
 * <p>Phase 2 moves progression to server-authoritative storage; onboarding completion is a client convenience
 * that grants nothing, so keeping it client-side is safe.
 */
public final class ProfileStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path root;

    public ProfileStore() {
        this(FMLPaths.CONFIGDIR.get().resolve(JjkMod.MODID));
    }

    public ProfileStore(Path root) {
        this.root = root;
    }

    public CalibrationProfile loadCalibration() {
        return read(root.resolve("calibration.json"), CalibrationProfile.class, new CalibrationProfile()).sanitize();
    }

    public void saveCalibration(CalibrationProfile p) {
        write(root.resolve("calibration.json"), p);
    }

    public OnboardingProgress loadOnboarding(UUID profile) {
        return read(onboardingPath(profile), OnboardingProgress.class, new OnboardingProgress()).sanitize();
    }

    public void saveOnboarding(UUID profile, OnboardingProgress p) {
        write(onboardingPath(profile), p);
    }

    private Path onboardingPath(UUID profile) {
        return root.resolve("onboarding").resolve(profile + ".json");
    }

    private static <T> T read(Path file, Class<T> type, T fallback) {
        if (!Files.exists(file)) return fallback;
        try {
            T v = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), type);
            return v == null ? fallback : v;
        } catch (IOException | JsonParseException e) {
            JjkMod.LOGGER.warn("Could not read {}, using defaults: {}", file, e.toString());
            return fallback;
        }
    }

    private static void write(Path file, Object value) {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(value), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            JjkMod.LOGGER.error("Could not save {}", file, e);
        }
    }
}
