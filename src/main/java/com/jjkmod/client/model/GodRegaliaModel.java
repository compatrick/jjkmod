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
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/**
 * The Full God of Jujutsu's regalia, after the creator's concept art (docs/assets/divine_pixel_sorcerer_ascension.png):
 * a gold ring halo behind the head carrying eight gold-and-purple emblems, layered white/black robes with gold trim and
 * wide sleeves, a purple sash with a gold buckle and hanging chain, a gold chain over the shoulder, and gold glyph
 * tablets orbiting the body. Original blocky geometry, drawn over the player's own model.
 *
 * <p>Two passes: {@link #ROBES} is lit normally; {@link #GLOW} (halo, emblems, buckle, tablets) is drawn full-bright.
 * Both meshes mirror the humanoid part names so each regalia piece follows the player's head, body and arms.
 */
public class GodRegaliaModel extends Model<GodRegaliaModel.Pose> {
    /** Snapshot of the wearer's part poses, taken at submit time (rendering is deferred and this model is shared). */
    public record Pose(PartPose head, PartPose body, PartPose rightArm, PartPose leftArm, PartPose rightLeg, PartPose leftLeg,
                       float ageInTicks) {
        public static Pose of(HumanoidModel<?> m, float ageInTicks) {
            return new Pose(m.head.storePose(), m.body.storePose(), m.rightArm.storePose(), m.leftArm.storePose(),
                    m.rightLeg.storePose(), m.leftLeg.storePose(), ageInTicks);
        }
    }

    public static final ModelLayerLocation ROBES = new ModelLayerLocation(Identifier.fromNamespaceAndPath("jjkmod", "god_regalia"), "robes");
    public static final ModelLayerLocation GLOW = new ModelLayerLocation(Identifier.fromNamespaceAndPath("jjkmod", "god_regalia"), "glow");
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("jjkmod", "textures/entity/god_regalia.png");
    public static final int TEX = 64;

    // Texture patches (64x64): gold, white, black, purple, bright gold.
    static final int[] G = {0, 0}, W = {32, 0}, K = {0, 32}, P = {32, 32}, E = {32, 48};

    public final ModelPart head, body, rightArm, leftArm, rightLeg, leftLeg;
    private final ModelPart halo, tablets;

    public GodRegaliaModel(ModelPart root) {
        super(root, RenderTypes::entityCutoutNoCull);
        this.head = root.getChild("head");
        this.body = root.getChild("body");
        this.rightArm = root.getChild("right_arm");
        this.leftArm = root.getChild("left_arm");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
        this.halo = head.hasChild("halo") ? head.getChild("halo") : null;
        this.tablets = body.hasChild("tablets") ? body.getChild("tablets") : null;
    }

    /** Takes the wearer's pose, then animates the halo's turn and the tablets' orbit and bob. */
    @Override
    public void setupAnim(Pose s) {
        super.setupAnim(s);
        float ageInTicks = s.ageInTicks();
        head.loadPose(s.head());
        body.loadPose(s.body());
        rightArm.loadPose(s.rightArm());
        leftArm.loadPose(s.leftArm());
        rightLeg.loadPose(s.rightLeg());
        leftLeg.loadPose(s.leftLeg());
        if (halo != null) halo.zRot = ageInTicks * 0.02f;
        if (tablets != null) {
            tablets.yRot = ageInTicks * 0.035f;
            tablets.y = (float) Math.sin(ageInTicks * 0.08f) * 1.2f;
        }
    }

    static CubeListBuilder box(int[] patch, float x, float y, float z, float w, float h, float d) {
        return CubeListBuilder.create().texOffs(patch[0], patch[1]).addBox(x, y, z, w, h, d);
    }

    static CubeListBuilder box(int[] patch, float x, float y, float z, float w, float h, float d, float grow) {
        return CubeListBuilder.create().texOffs(patch[0], patch[1]).addBox(x, y, z, w, h, d, new CubeDeformation(grow));
    }

    /** Empty humanoid skeleton (same pivots as the player model) to hang the regalia on. */
    private static MeshDefinition skeleton() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition r = mesh.getRoot();
        r.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
        r.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);
        r.addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.offset(-5, 2, 0));
        r.addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.offset(5, 2, 0));
        r.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-1.9f, 12, 0));
        r.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(1.9f, 12, 0));
        return mesh;
    }

    /** White over-robe, black inner robe, wide sleeves with gold cuffs, gold lapel trim, sash and shoulder chain. */
    public static LayerDefinition robes() {
        MeshDefinition mesh = skeleton();
        PartDefinition r = mesh.getRoot();
        PartDefinition body = r.getChild("body");
        body.addOrReplaceChild("robe_top", box(W, -4, 0, -2, 8, 12, 4, 0.55f), PartPose.ZERO);
        body.addOrReplaceChild("inner_v", box(K, -1.5f, 0.5f, -2.7f, 3, 8, 0.3f), PartPose.ZERO);
        body.addOrReplaceChild("lapel_l", box(G, -0.5f, 0, -0.2f, 1, 10, 0.4f), PartPose.offsetAndRotation(1.6f, 0.4f, -2.75f, 0, 0, 0.16f));
        body.addOrReplaceChild("lapel_r", box(G, -0.5f, 0, -0.2f, 1, 10, 0.4f), PartPose.offsetAndRotation(-1.6f, 0.4f, -2.75f, 0, 0, -0.16f));
        body.addOrReplaceChild("sash", box(P, -4, 9.5f, -2, 8, 2.5f, 4, 0.75f), PartPose.ZERO);
        // Long skirts hanging from the waist: black inner hakama, white outer panels at the back and sides.
        body.addOrReplaceChild("skirt", box(K, -4.5f, 12, -2.6f, 9, 10.5f, 5.2f), PartPose.ZERO);
        body.addOrReplaceChild("hem", box(G, -4.6f, 21.5f, -2.7f, 9.2f, 1, 5.4f), PartPose.ZERO);
        body.addOrReplaceChild("coat_back", box(W, -4.8f, 12, 2.6f, 9.6f, 10, 0.6f), PartPose.offsetAndRotation(0, 0, 0, 0.12f, 0, 0));
        body.addOrReplaceChild("coat_l", box(W, -0.3f, 12, -2.4f, 0.6f, 10, 5), PartPose.offsetAndRotation(4.8f, 0, 0, 0, 0, -0.1f));
        body.addOrReplaceChild("coat_r", box(W, -0.3f, 12, -2.4f, 0.6f, 10, 5), PartPose.offsetAndRotation(-4.8f, 0, 0, 0, 0, 0.1f));
        // Gold chain from the left shoulder to the right hip (links alternate gold and bright gold).
        PartDefinition chain = body.addOrReplaceChild("chain", CubeListBuilder.create(), PartPose.offsetAndRotation(3.2f, 0.8f, -2.9f, 0, 0, 0.62f));
        for (int k = 0; k < 7; k++) {
            chain.addOrReplaceChild("link" + k, box(k % 2 == 0 ? G : E, -0.75f, k * 1.7f, -0.4f, 1.5f, 1.4f, 0.8f), PartPose.ZERO);
        }
        for (String side : new String[]{"right_arm", "left_arm"}) {
            float sx = side.startsWith("right") ? -1 : 1;
            PartDefinition arm = r.getChild(side);
            float x0 = sx < 0 ? -3 : -1; // arm cube spans x0..x0+4
            arm.addOrReplaceChild("shoulder", box(W, x0, -2, -2, 4, 6, 4, 0.6f), PartPose.ZERO);
            // Wide hanging sleeve: open below the forearm, longer than the arm.
            arm.addOrReplaceChild("sleeve", box(W, x0 - 1.2f, 3, -3.2f, 6.4f, 10, 6.4f), PartPose.ZERO);
            arm.addOrReplaceChild("sleeve_lining", box(K, x0 - 1.0f, 12.9f, -3.0f, 6, 0.3f, 6), PartPose.ZERO);
            arm.addOrReplaceChild("cuff", box(G, x0 - 1.4f, 11.6f, -3.4f, 6.8f, 1.2f, 6.8f), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh, TEX, TEX);
    }

    /** Full-bright parts: the halo ring with eight emblems, a forehead mark, the sash buckle and orbiting tablets. */
    public static LayerDefinition glow() {
        MeshDefinition mesh = skeleton();
        PartDefinition r = mesh.getRoot();
        PartDefinition head = r.getChild("head");
        head.addOrReplaceChild("mark", box(E, -0.5f, -7.5f, -4.3f, 1, 1, 0.3f), PartPose.ZERO);
        // Halo behind the head, centred on it. 24 ring segments of radius 10 px, eight emblems on the ring.
        PartDefinition halo = head.addOrReplaceChild("halo", CubeListBuilder.create(), PartPose.offset(0, -5, 5.5f));
        int segs = 24;
        float radius = 10f, segLen = (float) (2 * Math.PI * radius / segs) + 0.3f;
        for (int k = 0; k < segs; k++) {
            float a = (float) (k * 2 * Math.PI / segs);
            halo.addOrReplaceChild("ring" + k, box(G, -segLen / 2, -radius - 0.6f, -0.4f, segLen, 1.2f, 0.8f), PartPose.rotation(0, 0, a));
        }
        for (int k = 0; k < 8; k++) {
            float a = (float) (k * Math.PI / 4);
            PartDefinition em = halo.addOrReplaceChild("emblem" + k, CubeListBuilder.create(), PartPose.rotation(0, 0, a));
            em.addOrReplaceChild("frame", box(G, -1.75f, -radius - 1.75f, -0.9f, 3.5f, 3.5f, 1.8f), PartPose.ZERO);
            em.addOrReplaceChild("gem", box(P, -0.9f, -radius - 0.9f, -1.2f, 1.8f, 1.8f, 0.4f), PartPose.ZERO);
            em.addOrReplaceChild("spike", box(E, -0.4f, -radius - 3.6f, -0.4f, 0.8f, 1.8f, 0.8f), PartPose.ZERO);
        }
        PartDefinition body = r.getChild("body");
        body.addOrReplaceChild("buckle", box(E, -1.75f, 9, -3.4f, 3.5f, 3.5f, 0.8f), PartPose.ZERO);
        body.addOrReplaceChild("buckle_gem", box(P, -0.75f, 10, -3.7f, 1.5f, 1.5f, 0.4f), PartPose.ZERO);
        for (int k = 0; k < 4; k++) {
            body.addOrReplaceChild("hang" + k, box(G, -0.6f, 12.7f + k * 1.9f, -3.2f, 1.2f, 1.4f, 0.6f), PartPose.ZERO);
        }
        // Glyph tablets orbiting at chest height, about 1.1 blocks out.
        PartDefinition tablets = body.addOrReplaceChild("tablets", CubeListBuilder.create(), PartPose.ZERO);
        for (int k = 0; k < 4; k++) {
            float a = (float) (k * Math.PI / 2 + 0.4);
            PartDefinition t = tablets.addOrReplaceChild("tablet" + k, CubeListBuilder.create(), PartPose.rotation(0, a, 0));
            t.addOrReplaceChild("slab", box(G, -1.5f, 1 + (k % 2) * 3, -18, 3, 5, 0.6f), PartPose.ZERO);
            t.addOrReplaceChild("glyph", box(E, -0.5f, 2 + (k % 2) * 3, -18.3f, 1, 3, 0.3f), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh, TEX, TEX);
    }
}
