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

    public static final ModConfigSpec SPEC = B.build();
}
