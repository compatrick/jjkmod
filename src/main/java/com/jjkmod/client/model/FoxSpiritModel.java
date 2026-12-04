package com.jjkmod.client.model;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The Fox Spirit form (spec 8): an original orange spirit fox with a cream chest, black socks, glowing gold eyes and
 * three white-tipped tails that sway. Drawn in place of the player's body while their form is "fox". Model space is the
 * usual entity one: y down, the ground at y = 24, the head toward -z.
 */
public class FoxSpiritModel extends Model<FoxSpiritModel.Pose> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath("jjkmod", "fox_spirit"), "main");
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("jjkmod", "textures/entity/fox_spirit.png");

    /** What the animation needs: walk cycle, age (idle sway), head turn and pitch in degrees, crouch. */
    public record Pose(float walkPos, float walkSpeed, float age, float headYaw, float headPitch, boolean crouching) {}

    // Texture patches (64x64): orange, cream, black, glowing gold, white.
    static final int[] O = {0, 0}, C = {32, 0}, K = {32, 16}, E = {0, 32}, W = {16, 32};

    private final ModelPart body, head, legFL, legFR, legBL, legBR, tails;

    public FoxSpiritModel(ModelPart root) {
        super(root, RenderTypes::entityCutoutNoCull);
        this.body = root.getChild("body");
        this.head = root.getChild("head");
        this.legFL = root.getChild("leg_fl");
        this.legFR = root.getChild("leg_fr");
        this.legBL = root.getChild("leg_bl");
        this.legBR = root.getChild("leg_br");
        this.tails = root.getChild("tails");
    }

    static CubeListBuilder box(int[] p, float x, float y, float z, float w, float h, float d) {
        return CubeListBuilder.create().texOffs(p[0], p[1]).addBox(x, y, z, w, h, d);
    }

    public static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition r = mesh.getRoot();
        PartDefinition body = r.addOrReplaceChild("body", box(O, -2.5f, -2.5f, -5.5f, 5, 5, 11), PartPose.offset(0, 15, 0));
        body.addOrReplaceChild("chest", box(C, -2, 1.5f, -5.6f, 4, 1.5f, 6), PartPose.ZERO);
        body.addOrReplaceChild("ruff", box(C, -2.7f, -2.7f, -6, 5.4f, 5, 2), PartPose.ZERO);

        PartDefinition head = r.addOrReplaceChild("head", box(O, -3, -3, -5, 6, 5, 5), PartPose.offset(0, 13.5f, -5.5f));
        head.addOrReplaceChild("cheeks", box(C, -3.5f, 0, -4.5f, 7, 2, 3), PartPose.ZERO);
        head.addOrReplaceChild("snout", box(C, -1.5f, 0, -8, 3, 2, 3), PartPose.ZERO);
        head.addOrReplaceChild("nose", box(K, -0.5f, 0, -8.3f, 1, 1, 0.4f), PartPose.ZERO);
        head.addOrReplaceChild("eye_l", box(E, 1, -1.5f, -5.1f, 1.2f, 0.8f, 0.2f), PartPose.ZERO);
        head.addOrReplaceChild("eye_r", box(E, -2.2f, -1.5f, -5.1f, 1.2f, 0.8f, 0.2f), PartPose.ZERO);
        head.addOrReplaceChild("mark", box(E, -0.5f, -2.9f, -5.1f, 1, 1.2f, 0.2f), PartPose.ZERO);
        for (int s = -1; s <= 1; s += 2) {
            PartDefinition ear = head.addOrReplaceChild(s < 0 ? "ear_r" : "ear_l", box(O, -1.25f, -3.5f, -0.5f, 2.5f, 3.5f, 1),
                    PartPose.offsetAndRotation(s * 2, -3, -2.5f, 0, 0, s * 0.2f));
            ear.addOrReplaceChild("tip", box(K, -0.75f, -4.5f, -0.5f, 1.5f, 1, 1), PartPose.ZERO);
            ear.addOrReplaceChild("inner", box(C, -0.75f, -2.8f, -0.6f, 1.5f, 2.3f, 0.2f), PartPose.ZERO);
        }

        String[] legs = {"leg_fl", "leg_fr", "leg_bl", "leg_br"};
        float[][] at = {{1.4f, 17, -4}, {-1.4f, 17, -4}, {1.4f, 17, 4}, {-1.4f, 17, 4}};
        for (int k = 0; k < 4; k++) {
            PartDefinition leg = r.addOrReplaceChild(legs[k], box(O, -1, 0, -1, 2, 5, 2), PartPose.offset(at[k][0], at[k][1], at[k][2]));
            leg.addOrReplaceChild("sock", box(K, -1.05f, 5, -1.05f, 2.1f, 2, 2.1f), PartPose.ZERO);
        }

        // Three tails fanned out and raised, each a base, a fluffy middle and a white tip.
        PartDefinition tails = r.addOrReplaceChild("tails", CubeListBuilder.create(), PartPose.offset(0, 13.5f, 5));
        for (int k = 0; k < 3; k++) {
            PartDefinition t = tails.addOrReplaceChild("tail" + k, box(O, -1.25f, -1.25f, 0, 2.5f, 2.5f, 3),
                    PartPose.offsetAndRotation(0, 0, 0, 0.55f + (k == 1 ? 0.25f : 0), (k - 1) * 0.55f, 0));
            t.addOrReplaceChild("fluff", box(O, -1.75f, -1.75f, 3, 3.5f, 3.5f, 4), PartPose.ZERO);
            t.addOrReplaceChild("tip", box(W, -1.5f, -1.5f, 7, 3, 3, 2.5f), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(Pose s) {
        super.setupAnim(s);
        float w = s.walkPos() * 0.6662f, amp = 1.4f * Math.min(1f, s.walkSpeed());
        legFL.xRot = Mth.cos(w) * amp;
        legBR.xRot = Mth.cos(w) * amp;
        legFR.xRot = Mth.cos(w + Mth.PI) * amp;
        legBL.xRot = Mth.cos(w + Mth.PI) * amp;
        head.yRot = s.headYaw() * Mth.DEG_TO_RAD;
        head.xRot = s.headPitch() * Mth.DEG_TO_RAD;
        // Tails sway slowly at rest and stream back when running.
        tails.yRot = Mth.sin(s.age() * 0.08f) * 0.25f;
        tails.xRot = -0.35f * Math.min(1f, s.walkSpeed());
        body.y += Mth.cos(w * 2) * 0.4f * Math.min(1f, s.walkSpeed()); // a little bounce in the stride
        if (s.crouching()) {
            body.y += 1.5f;
            head.y += 1.5f;
            tails.y += 1.5f;
        }
    }
}
