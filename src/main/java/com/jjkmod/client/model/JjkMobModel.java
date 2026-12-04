package com.jjkmod.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.util.Mth;

/**
 * Zombie-based model with Jujutsu VR's extra parts and their animation: Mahoraga's wheel spins; Toji walks with
 * ordinary human arm swing (not raised zombie arms); every mob's head parts get a slow idle bob.
 */
public class JjkMobModel extends ZombieModel<ZombieRenderState> {
    private final String name;
    private final ModelPart wheel;

    public JjkMobModel(ModelPart root, String name) {
        super(root);
        this.name = name;
        this.wheel = this.head.hasChild("wheel") ? this.head.getChild("wheel") : null;
    }

    @Override
    public void setupAnim(ZombieRenderState s) {
        super.setupAnim(s);
        if (wheel != null) {
            // The wheel turns slowly, and faster while Mahoraga is fighting (it adapts with every turn).
            wheel.zRot = s.ageInTicks * (s.isAggressive ? 0.12f : 0.04f);
        }
        if ("toji".equals(name)) {
            // A human fighter: natural arm swing instead of the zombie's raised arms.
            float swing = s.walkAnimationPos * 0.6662f;
            this.rightArm.xRot = Mth.cos(swing + Mth.PI) * 1.6f * s.walkAnimationSpeed * 0.5f;
            this.leftArm.xRot = Mth.cos(swing) * 1.6f * s.walkAnimationSpeed * 0.5f;
            this.rightArm.zRot = 0;
            this.leftArm.zRot = 0;
            if (s.isAggressive) this.rightArm.xRot -= 0.6f; // weapon raised when fighting
        }
    }
}
