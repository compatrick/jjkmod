package com.jjkmod.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client-only display settings ({@code config/jjkmod-client.toml}). Gameplay is unaffected. */
public final class JjkClientConfig {
    private JjkClientConfig() {}

    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue ENERGY_HUD_OFFSET_X = B
            .comment("Horizontal offset of the cursed energy bar, in GUI pixels.")
            .defineInRange("energyHud.offsetX", 0, -1000, 1000);
    public static final ModConfigSpec.IntValue ENERGY_HUD_OFFSET_Y = B
            .comment("Vertical offset of the cursed energy bar, in GUI pixels (negative = up).")
            .defineInRange("energyHud.offsetY", 0, -1000, 1000);
    public static final ModConfigSpec.DoubleValue ENERGY_HUD_SCALE = B
            .comment("Scale of the cursed energy bar (raise for VR readability).")
            .defineInRange("energyHud.scale", 1.0, 0.5, 4.0);

    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> GOD_FAVOURITES = B
            .comment("God of Jujutsu: favourite innates, listed first in the channel wheel.")
            .defineListAllowEmpty("god.favourites", java.util.List.of(), () -> "", o -> o instanceof String);

    /** Phase 9 graphics preset: particle density only; gameplay is identical (spec 19). */
    public static final ModConfigSpec.EnumValue<com.jjkmod.core.fx.FxRules.Preset> GRAPHICS_PRESET = B
            .comment("Cinematic / High / Balanced / Performance: how many effect particles you see. Gameplay is identical.")
            .defineEnum("graphics.preset", com.jjkmod.core.fx.FxRules.Preset.HIGH);
    /** Comfort: no flash particles, and warning overlays stay steady instead of flashing. */
    public static final ModConfigSpec.BooleanValue REDUCE_FLASHES = B
            .comment("Comfort: remove bright flashes and make flashing warning overlays steady.")
            .define("comfort.reduceFlashes", false);

    public static com.jjkmod.core.fx.FxRules.Prefs fxPrefs() {
        return new com.jjkmod.core.fx.FxRules.Prefs(GRAPHICS_PRESET.get(), REDUCE_FLASHES.get());
    }

    /** Tells the server (it scales the particles it sends to this player). */
    public static void sendFxPrefs() {
        if (net.minecraft.client.Minecraft.getInstance().getConnection() == null) return;
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                new com.jjkmod.network.Payloads.AbilityRequest("fx_prefs", fxPrefs().encode()));
    }

    public static final ModConfigSpec SPEC = B.build();
}
