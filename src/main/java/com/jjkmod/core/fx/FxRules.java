package com.jjkmod.core.fx;

/**
 * Visual presets and comfort (spec 19: "Cinematic/High/Balanced/Performance presets with identical gameplay; avoid
 * excessive flashes; offer comfort settings"). Pure: the server scales the particles it sends to each player by that
 * player's own preset, so a low preset on a VR headset never changes what happens, only how much is drawn.
 */
public final class FxRules {
    private FxRules() {}

    public enum Preset {
        CINEMATIC(1.5), HIGH(1.0), BALANCED(0.6), PERFORMANCE(0.25);

        public final double particleMultiplier;

        Preset(double m) {
            this.particleMultiplier = m;
        }

        public Preset next() {
            return values()[(ordinal() + 1) % values().length];
        }

        public static Preset parse(String s) {
            for (Preset p : values()) if (p.name().equalsIgnoreCase(s)) return p;
            return HIGH;
        }
    }

    /** Hard cap on particles in one burst for one player (VR frame-time safety, any preset). */
    public static final int MAX_PER_BURST = 400;

    /**
     * Particles to send for a burst of {@code count}. A non-empty burst always keeps at least one particle, so every
     * visual cue (a telegraph, a hit) stays readable even on Performance.
     */
    public static int scaledCount(int count, Preset preset) {
        if (count <= 0) return 0;
        int n = (int) Math.round(count * preset.particleMultiplier);
        return Math.max(1, Math.min(MAX_PER_BURST, n));
    }

    /** Player comfort/visual preferences (sent by the client, kept by the server). */
    public record Prefs(Preset preset, boolean reduceFlashes) {
        public static final Prefs DEFAULT = new Prefs(Preset.HIGH, false);

        public String encode() {
            return preset.name() + "|" + reduceFlashes;
        }

        public static Prefs decode(String s) {
            if (s == null) return DEFAULT;
            String[] parts = s.split("\\|");
            return new Prefs(Preset.parse(parts[0]), parts.length > 1 && Boolean.parseBoolean(parts[1]));
        }
    }
}
