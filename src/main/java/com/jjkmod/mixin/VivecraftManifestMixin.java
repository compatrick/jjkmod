package com.jjkmod.mixin;

import com.jjkmod.JjkMod;
import com.jjkmod.core.input.SkeletonManifest;
import net.neoforged.fml.loading.FMLPaths;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Just before Vivecraft hands its freshly generated action manifest to SteamVR, add hand-skeleton actions so SteamVR
 * delivers finger data (D-051). Only applied when Vivecraft is installed (see {@link JjkMixinPlugin}); targets
 * Vivecraft 1.21.11-1.3.x ({@code MCOpenVR.loadActionManifest}). If the target changes, the mixin is skipped
 * (non-required) and the mod simply stays in controller mode.
 */
@Mixin(targets = "org.vivecraft.client_vr.provider.openvr_lwjgl.MCOpenVR", remap = false)
public abstract class VivecraftManifestMixin {
    @Inject(method = "loadActionManifest", at = @At("HEAD"), remap = false, require = 0)
    private void jjkmod$addHandSkeletons(CallbackInfo ci) {
        int changed = SkeletonManifest.patchDirectory(FMLPaths.GAMEDIR.get().resolve("openvr").resolve("input"));
        if (changed < 0) {
            JjkMod.LOGGER.warn("Jujutsu VR: could not add hand-skeleton actions to Vivecraft's manifest; finger tracking stays off");
        } else {
            JjkMod.LOGGER.info("Jujutsu VR: hand-skeleton actions present in Vivecraft's SteamVR manifest ({} file(s) updated)", changed);
        }
    }
}
