package com.jjkmod.client;

import com.jjkmod.client.model.JjkMobModel;
import com.jjkmod.client.model.JjkMobModels;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.AbstractZombieRenderer;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.monster.zombie.Zombie;

/** Renders an enemy with its own 3D model and 128x128 skin (Phase 9). */
public class JjkMobRenderer extends AbstractZombieRenderer<Zombie, ZombieRenderState, ZombieModel<ZombieRenderState>> {
    private final Identifier texture;

    public JjkMobRenderer(EntityRendererProvider.Context ctx, String name) {
        super(ctx,
                new JjkMobModel(ctx.bakeLayer(JjkMobModels.LAYERS.get(name)), name),
                new JjkMobModel(ctx.bakeLayer(JjkMobModels.LAYERS.get(name)), name),
                ArmorModelSet.bake(ModelLayers.ZOMBIE_ARMOR, ctx.getModelSet(), ZombieModel::new),
                ArmorModelSet.bake(ModelLayers.ZOMBIE_BABY_ARMOR, ctx.getModelSet(), ZombieModel::new));
        this.texture = Identifier.fromNamespaceAndPath("jjkmod", "textures/entity/" + name + ".png");
    }

    @Override
    public ZombieRenderState createRenderState() {
        return new ZombieRenderState();
    }

    @Override
    public Identifier getTextureLocation(ZombieRenderState state) {
        return texture;
    }
}
