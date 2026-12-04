package com.jjkmod.client.model;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Heian Era Sukuna's second pair of arms (spec 5: "four arms ... real hands control upper pair, lower pair animated").
 * They hang from the torso just below the real arms, wear the player's own arm skin (base and sleeve layers, wide or
 * slim), and move by themselves: they swing against the walk, sway at rest, and flex when the upper arms swing.
 */
public class HeianArmsModel extends Model<GodRegaliaModel.Pose> {
    public static final ModelLayerLocation WIDE = new ModelLayerLocation(Identifier.fromNamespaceAndPath("jjkmod", "heian_arms"), "wide");
    public static final ModelLayerLocation SLIM = new ModelLayerLocation(Identifier.fromNamespaceAndPath("jjkmod", "heian_arms"), "slim");

    private final ModelPart body, right, left;

    public HeianArmsModel(ModelPart root) {
        super(root, RenderTypes::entityCutoutNoCull);
        this.body = root.getChild("body");
        this.right = body.getChild("lower_right_arm");
        this.left = body.getChild("lower_left_arm");
    }

    public static LayerDefinition create(boolean slim) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);
        float w = slim ? 3 : 4;
        CubeDeformation sleeve = new CubeDeformation(0.25f);
        // Same UVs as the player's own right/left arm and sleeve, so the extra arms wear the player's skin.
        body.addOrReplaceChild("lower_right_arm", CubeListBuilder.create()
                        .texOffs(40, 16).addBox(-w + 1, -2, -2, w, 11, 4)
                        .texOffs(40, 32).addBox(-w + 1, -2, -2, w, 11, 4, sleeve),
                PartPose.offsetAndRotation(-4.6f, 7.5f, 0.5f, 0, 0, 0.3f));
        body.addOrReplaceChild("lower_left_arm", CubeListBuilder.create()
                        .texOffs(32, 48).addBox(-1, -2, -2, w, 11, 4)
                        .texOffs(48, 48).addBox(-1, -2, -2, w, 11, 4, sleeve),
                PartPose.offsetAndRotation(4.6f, 7.5f, 0.5f, 0, 0, -0.3f));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(GodRegaliaModel.Pose s) {
        super.setupAnim(s);
        body.loadPose(s.body());
        float age = s.ageInTicks();
        // Opposite to the real arms (so all four never swing together), plus a slow idle sway.
        right.xRot = -s.leftArm().xRot() * 0.7f + Mth.sin(age * 0.07f) * 0.12f;
        left.xRot = -s.rightArm().xRot() * 0.7f + Mth.sin(age * 0.07f + 1.6f) * 0.12f;
        right.zRot += Mth.cos(age * 0.05f) * 0.05f;
        left.zRot -= Mth.cos(age * 0.05f) * 0.05f;
    }
}
