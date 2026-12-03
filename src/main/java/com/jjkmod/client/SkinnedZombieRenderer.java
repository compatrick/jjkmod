package com.jjkmod.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;

/**
 * Phase 9: each enemy gets its own original skin on the humanoid body (cursed spirits, Finger Bearers, the four
 * Disaster Curses, Toji, Mahoraga) instead of the vanilla zombie texture. Full custom models and animations remain
 * art work for the creator (spec 19: original or licensed assets only).
 */
public class SkinnedZombieRenderer extends ZombieRenderer {
    private final Identifier texture;

    public SkinnedZombieRenderer(EntityRendererProvider.Context ctx, String name) {
        super(ctx);
        this.texture = Identifier.fromNamespaceAndPath("jjkmod", "textures/entity/" + name + ".png");
    }

    @Override
    public Identifier getTextureLocation(ZombieRenderState state) {
        return texture;
    }
}
