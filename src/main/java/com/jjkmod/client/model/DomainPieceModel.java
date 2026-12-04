package com.jjkmod.client.model;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/** One pass (solid or glow) of a domain set piece; the state is the piece's age in ticks. See {@link DomainPieceModels}. */
public class DomainPieceModel extends Model<Float> {
    private final ModelPart spin, spin2, bob, halo;

    public DomainPieceModel(ModelPart root) {
        super(root, RenderTypes::entityCutoutNoCull);
        this.spin = root.getChild("spin");
        this.spin2 = root.getChild("spin2");
        this.bob = root.getChild("bob");
        this.halo = root.hasChild("halo") ? root.getChild("halo") : null;
    }

    @Override
    public void setupAnim(Float age) {
        super.setupAnim(age); // resets to the rest pose
        spin.yRot += age * 0.01f;
        spin2.yRot -= age * 0.016f;
        bob.y += Mth.sin(age * 0.05f) * 6f;
        if (halo != null) halo.zRot += age * 0.02f;
    }
}
