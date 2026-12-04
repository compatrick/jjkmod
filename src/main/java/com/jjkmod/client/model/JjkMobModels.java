package com.jjkmod.client.model;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Original 3D models for Jujutsu VR's enemies (Phase 9). Each is the humanoid body with added geometry, so the zombie
 * AI, armour and held items keep working. Textures are 128x128: the humanoid skin sits in the top-left 64x64 and the
 * added parts sample four solid accent patches:
 * A (64,0), B (96,0), C (64,32), D (96,32), plus a long patch L (0,64) for long thin parts.
 */
public final class JjkMobModels {
    private JjkMobModels() {}

    public static final int TEX = 128;
    static final int[] A = {64, 0}, B = {96, 0}, C = {64, 32}, D = {96, 32}, L = {0, 64};

    public static final Map<String, ModelLayerLocation> LAYERS = new LinkedHashMap<>();
    public static final Map<String, Supplier<LayerDefinition>> DEFINITIONS = new LinkedHashMap<>();

    static {
        add("mahoraga", JjkMobModels::mahoraga);
        add("toji", JjkMobModels::toji);
        add("cursed_spirit", JjkMobModels::cursedSpirit);
        add("finger_bearer", JjkMobModels::fingerBearer);
        add("jogo", JjkMobModels::jogo);
        add("dagon", JjkMobModels::dagon);
        add("hanami", JjkMobModels::hanami);
        add("mahito", JjkMobModels::mahito);
    }

    private static void add(String name, Consumer<PartDefinition> extras) {
        LAYERS.put(name, new ModelLayerLocation(Identifier.fromNamespaceAndPath("jjkmod", name), "main"));
        DEFINITIONS.put(name, () -> {
            MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0f);
            extras.accept(mesh.getRoot());
            return LayerDefinition.create(mesh, TEX, TEX);
        });
    }

    static CubeListBuilder box(int[] patch, float x, float y, float z, float w, float h, float d) {
        return CubeListBuilder.create().texOffs(patch[0], patch[1]).addBox(x, y, z, w, h, d);
    }

    static PartPose at(float x, float y, float z) {
        return PartPose.offset(x, y, z);
    }

    static PartPose at(float x, float y, float z, float xr, float yr, float zr) {
        return PartPose.offsetAndRotation(x, y, z, xr, yr, zr);
    }

    // ------------------------------------------------------------------ Mahoraga

    /** The eight-handled wheel above the head (spins), head fins, shoulder plates and the arm blade. */
    static void mahoraga(PartDefinition root) {
        PartDefinition head = root.getChild("head");
        PartDefinition wheel = head.addOrReplaceChild("wheel", box(A, -1.5f, -1.5f, -0.5f, 3, 3, 1), at(0, -14, 0));
        for (int k = 0; k < 8; k++) {
            PartDefinition spoke = wheel.addOrReplaceChild("spoke" + k,
                    box(A, -0.5f, -6f, -0.5f, 1, 5, 1), at(0, 0, 0, 0, 0, (float) (k * Math.PI / 4)));
            spoke.addOrReplaceChild("rim" + k, box(A, -1.5f, -7f, -0.5f, 3, 1, 1), PartPose.ZERO);
            spoke.addOrReplaceChild("handle" + k, box(A, -0.5f, -9f, -0.5f, 1, 2, 1), PartPose.ZERO);
        }
        head.addOrReplaceChild("fin_l", box(B, 0, -1, -3, 1, 6, 6), at(4, -5, 0, 0, 0, -0.45f));
        head.addOrReplaceChild("fin_r", box(B, -1, -1, -3, 1, 6, 6), at(-4, -5, 0, 0, 0, 0.45f));
        head.addOrReplaceChild("crest_l", box(B, -0.5f, -6, -1, 1, 6, 3), at(2.5f, -7, 2, 0.5f, 0, 0.25f));
        head.addOrReplaceChild("crest_r", box(B, -0.5f, -6, -1, 1, 6, 3), at(-2.5f, -7, 2, 0.5f, 0, -0.25f));
        root.getChild("right_arm").addOrReplaceChild("plate", box(B, -4, -3, -3, 5, 4, 6), PartPose.ZERO);
        root.getChild("left_arm").addOrReplaceChild("plate", box(B, -1, -3, -3, 5, 4, 6), PartPose.ZERO);
        root.getChild("right_arm").addOrReplaceChild("blade", box(L, -0.5f, 0, -1, 1, 14, 2), at(-1, 10, 0));
        root.getChild("body").addOrReplaceChild("loincloth", box(D, -4.5f, 9, -2.5f, 9, 4, 5), PartPose.ZERO);
    }

    // ------------------------------------------------------------------ Toji

    /** Chain of a Thousand Miles across the chest, a belt, and the inventory curse coiled on the shoulders. */
    static void toji(PartDefinition root) {
        PartDefinition body = root.getChild("body");
        body.addOrReplaceChild("chain_front", box(A, -7, -0.5f, -0.6f, 14, 1, 1), at(0, 5, -2.2f, 0, 0, 0.75f));
        body.addOrReplaceChild("chain_back", box(A, -7, -0.5f, -0.4f, 14, 1, 1), at(0, 5, 2.2f, 0, 0, -0.75f));
        body.addOrReplaceChild("belt", box(D, -4.5f, 10, -2.5f, 9, 1, 5), PartPose.ZERO);
        PartDefinition worm = body.addOrReplaceChild("worm", box(B, -5, -2, -1, 10, 2, 3), at(0, 0, 0.5f));
        worm.addOrReplaceChild("worm_head", box(B, 4, -4, -1.5f, 3, 3, 4), PartPose.ZERO);
        worm.addOrReplaceChild("worm_tail", box(B, -6, -1, 0, 2, 2, 2), PartPose.ZERO);
    }

    // ------------------------------------------------------------------ curses

    /** Extra glowing eyes, a second pair of arms and spine spikes. */
    static void cursedSpirit(PartDefinition root) {
        PartDefinition head = root.getChild("head");
        head.addOrReplaceChild("eye1", box(A, -3, -7, -4.6f, 2, 2, 1), PartPose.ZERO);
        head.addOrReplaceChild("eye2", box(A, 1, -7, -4.6f, 2, 2, 1), PartPose.ZERO);
        head.addOrReplaceChild("eye3", box(A, -1, -4, -4.6f, 2, 2, 1), PartPose.ZERO);
        head.addOrReplaceChild("horn", box(C, -0.5f, -4, -0.5f, 1, 4, 1), at(0, -8, 0, -0.3f, 0, 0));
        PartDefinition body = root.getChild("body");
        body.addOrReplaceChild("arm2_r", box(B, -1, 0, -1, 2, 9, 2), at(-4, 6, -1, -0.9f, 0, 0.35f));
        body.addOrReplaceChild("arm2_l", box(B, -1, 0, -1, 2, 9, 2), at(4, 6, -1, -0.9f, 0, -0.35f));
        body.addOrReplaceChild("spike1", box(C, -1, -1, 0, 2, 2, 3), at(0, 2, 2, -0.6f, 0, 0));
        body.addOrReplaceChild("spike2", box(C, -1, -1, 0, 2, 2, 3), at(0, 6, 2, -0.6f, 0, 0));
        body.addOrReplaceChild("spike3", box(C, -1, -1, 0, 2, 2, 2), at(0, 10, 2, -0.6f, 0, 0));
    }

    /** A giant single eye and finger-like horns (they carry Sukuna's finger). */
    static void fingerBearer(PartDefinition root) {
        PartDefinition head = root.getChild("head");
        head.addOrReplaceChild("eye", box(A, -2.5f, -6.5f, -4.6f, 5, 5, 1), PartPose.ZERO);
        head.addOrReplaceChild("pupil", box(D, -1, -5, -4.9f, 2, 2, 1), PartPose.ZERO);
        for (int k = 0; k < 3; k++) {
            float x = -2.5f + k * 2.5f;
            head.addOrReplaceChild("finger" + k, box(B, -0.5f, -5, -0.5f, 1, 5, 1), at(x, -8, 0, -0.25f + k * 0.1f, 0, (k - 1) * 0.35f));
        }
        root.getChild("body").addOrReplaceChild("hump", box(C, -3.5f, 0, 0, 7, 6, 3), at(0, 1, 1.5f));
    }

    /** Jogo: a volcano head with a lava crater, robe sleeves. */
    static void jogo(PartDefinition root) {
        PartDefinition head = root.getChild("head");
        head.addOrReplaceChild("cone1", box(L, -4.5f, -10, -4.5f, 9, 2, 9), PartPose.ZERO); // 36 px wide: the long patch
        head.addOrReplaceChild("cone2", box(A, -3.5f, -12, -3.5f, 7, 2, 7), PartPose.ZERO);
        head.addOrReplaceChild("cone3", box(A, -2.5f, -14, -2.5f, 5, 2, 5), PartPose.ZERO);
        head.addOrReplaceChild("lava", box(B, -1.5f, -14.5f, -1.5f, 3, 1, 3), PartPose.ZERO);
        root.getChild("right_arm").addOrReplaceChild("sleeve", box(C, -3.5f, 5, -2.5f, 5, 5, 5), PartPose.ZERO);
        root.getChild("left_arm").addOrReplaceChild("sleeve", box(C, -1.5f, 5, -2.5f, 5, 5, 5), PartPose.ZERO);
    }

    /** Dagon: face tentacles and a bulbous head. */
    static void dagon(PartDefinition root) {
        PartDefinition head = root.getChild("head");
        head.addOrReplaceChild("bulb", box(B, -3.5f, -10, 0, 7, 6, 6), PartPose.ZERO);
        for (int k = 0; k < 4; k++) {
            float x = -2.6f + k * 1.75f;
            head.addOrReplaceChild("tentacle" + k, box(A, -0.5f, 0, -0.5f, 1, 7, 1), at(x, -2, -4.2f, -0.15f, 0, (k - 1.5f) * 0.12f));
        }
    }

    /** Hanami: branches from the eyes, branch shoulders with leaves. */
    static void hanami(PartDefinition root) {
        PartDefinition head = root.getChild("head");
        // Branches grow up and forward out of the eyes; each blossom is a child so it always sits on the tip.
        head.addOrReplaceChild("branch_l", box(A, -0.5f, -5, -0.5f, 1, 5, 1), at(2, -5, -4, 0.5f, 0, -0.3f))
                .addOrReplaceChild("tip", box(C, -1, -6.5f, -1, 2, 2, 2), PartPose.ZERO);
        head.addOrReplaceChild("branch_r", box(A, -0.5f, -5, -0.5f, 1, 5, 1), at(-2, -5, -4, 0.5f, 0, 0.3f))
                .addOrReplaceChild("tip", box(C, -1, -6.5f, -1, 2, 2, 2), PartPose.ZERO);
        root.getChild("right_arm").addOrReplaceChild("bough", box(A, -1, -7, -1, 2, 6, 2), at(-1, -1, 0, 0, 0, 0.3f));
        root.getChild("right_arm").addOrReplaceChild("leaves", box(B, -2.5f, -11, -2.5f, 5, 4, 5), at(-1, -1, 0, 0, 0, 0.3f));
        root.getChild("left_arm").addOrReplaceChild("bough", box(A, -1, -7, -1, 2, 6, 2), at(1, -1, 0, 0, 0, -0.3f));
        root.getChild("left_arm").addOrReplaceChild("leaves", box(B, -2.5f, -11, -2.5f, 5, 4, 5), at(1, -1, 0, 0, 0, -0.3f));
    }

    /** Mahito: swept, layered hair. */
    static void mahito(PartDefinition root) {
        PartDefinition head = root.getChild("head");
        head.addOrReplaceChild("hair_top", box(L, -4.5f, -9, -4.5f, 9, 2, 9), PartPose.ZERO); // 36 px wide: the long patch
        head.addOrReplaceChild("hair_back", box(A, -4.5f, -8, 3.5f, 9, 6, 1), PartPose.ZERO);
        head.addOrReplaceChild("fringe", box(A, -4.5f, -8, -4.6f, 4, 3, 1), PartPose.ZERO);
        head.addOrReplaceChild("strand", box(A, 1, -8, -4.6f, 2, 5, 1), at(0, 0, 0, 0, 0, 0.15f));
    }
}
