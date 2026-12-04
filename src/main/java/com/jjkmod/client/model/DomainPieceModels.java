package com.jjkmod.client.model;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Original set pieces for every Domain Expansion (Phase 9), keyed by the domain's sure-hit kind. Each is designed for a
 * 16-block radius (the renderer scales it to the actual radius) in block units: y up from the ground at the domain
 * centre, +z behind the caster (big structures stand behind them, facing the way they faced when casting).
 *
 * <p>Everything is built from scaled unit cubes sampling one colour cell of {@code domain_pieces.png}, so a 6-block
 * throne needs no 96-pixel texture. Each kind has two layers: {@code solid} (lit by the world) and {@code glow}
 * (full-bright). Named groups animate: {@code spin}/{@code spin2} turn about the vertical axis, {@code halo} turns
 * about its own z axis, {@code bob} floats up and down.
 */
public final class DomainPieceModels {
    private DomainPieceModels() {}

    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("jjkmod", "textures/entity/domain_pieces.png");
    public static final int TEX = 64;
    /** Design radius; the renderer scales by actual radius / this. */
    public static final float DESIGN_RADIUS = 16f;

    // Palette cells (8x8 texels each) in domain_pieces.png; see PALETTE for the colours.
    public static final int GOLD = 0, BRIGHT = 1, PURPLE = 2, BLACK = 3, STONE = 4, RED = 5, BONE = 6, WHITE = 7,
            CYAN = 8, LAVA = 9, SAND = 10, BLUE = 11, GREEN = 12, SOUL = 13, WOOD = 14, DARKRED = 15, EMBER = 16;
    /** RGB of each palette cell, in order (used to paint the texture; kept here so tests can check it). */
    public static final int[] PALETTE = {0xD6A638, 0xFFE27A, 0x7A3AC8, 0x1A1420, 0x3A3A40, 0x9A1A1A, 0xE8E0C8, 0xF8F8FF,
            0xB8F0FF, 0xFF6A10, 0xE0C890, 0x2A70C0, 0x40C060, 0x6A8F8A, 0x6A4A2A, 0x5A0A10, 0xFFB040};

    public record Layers(ModelLayerLocation solid, ModelLayerLocation glow) {}

    public static final Map<String, Layers> LAYERS = new LinkedHashMap<>();
    public static final Map<String, Consumer<Builder>> DESIGNS = new LinkedHashMap<>();

    static {
        add("throne", DomainPieceModels::throne);
        add("slash", DomainPieceModels::shrine);
        add("void", b -> voidPiece(b, false));
        add("void_enhanced", b -> voidPiece(b, true));
        add("love", DomainPieceModels::love);
        add("soul", DomainPieceModels::soul);
        add("sentencing", DomainPieceModels::sentencing);
        add("heat", DomainPieceModels::heat);
        add("gamble", DomainPieceModels::gamble);
        add("shadow", DomainPieceModels::shadow);
        add("swarm", DomainPieceModels::swarm);
    }

    private static void add(String kind, Consumer<Builder> design) {
        Identifier id = Identifier.fromNamespaceAndPath("jjkmod", "domain_" + kind);
        LAYERS.put(kind, new Layers(new ModelLayerLocation(id, "solid"), new ModelLayerLocation(id, "glow")));
        DESIGNS.put(kind, design);
    }

    /** The two layer definitions (solid, glow) of a kind. */
    public static LayerDefinition[] build(String kind) {
        Builder b = new Builder();
        DESIGNS.get(kind).accept(b);
        return new LayerDefinition[]{LayerDefinition.create(b.solid, TEX, TEX), LayerDefinition.create(b.glow, TEX, TEX)};
    }

    // ------------------------------------------------------------------ builder

    public static final class Builder {
        final MeshDefinition solid = new MeshDefinition();
        final MeshDefinition glow = new MeshDefinition();
        private final Map<String, float[]> pivots = new LinkedHashMap<>();
        private int n;

        Builder() {
            group("root", 0, 0, 0, 0, 0, 0);
            for (String g : new String[]{"spin", "spin2", "bob"}) group(g, 0, 0, 0, 0, 0, 0);
        }

        /** A named group (in both passes) pivoting at the given point, with an initial rotation. */
        public Builder group(String name, float x, float y, float z, float xr, float yr, float zr) {
            pivots.put(name, new float[]{x, y, z});
            PartPose pose = PartPose.offsetAndRotation(x * 16, -y * 16, z * 16, xr, yr, zr);
            solid.getRoot().addOrReplaceChild(name, CubeListBuilder.create(), pose);
            glow.getRoot().addOrReplaceChild(name, CubeListBuilder.create(), pose);
            return this;
        }

        /** A box of size w x h x d blocks centred at (x, y, z) (positions are relative to the group's pivot). */
        public Builder cube(String group, int colour, boolean lit, float x, float y, float z, float w, float h, float d,
                            float xr, float yr, float zr) {
            PartDefinition g = (lit ? glow : solid).getRoot().getChild(group);
            int u = (colour % 8) * 8, v = (colour / 8) * 8;
            g.addOrReplaceChild("c" + (n++), CubeListBuilder.create().texOffs(u, v).addBox(-0.5f, -0.5f, -0.5f, 1, 1, 1),
                    new PartPose(x * 16, -y * 16, z * 16, xr, yr, zr, w * 16, h * 16, d * 16));
            return this;
        }

        public Builder cube(String group, int colour, boolean lit, float x, float y, float z, float w, float h, float d) {
            return cube(group, colour, lit, x, y, z, w, h, d, 0, 0, 0);
        }

        /** A horizontal ring of segments around (x, y, z). */
        public Builder ring(String group, int colour, boolean lit, float x, float y, float z, float r, int segs, float thick) {
            float len = (float) (2 * Math.PI * r / segs) + 0.08f;
            for (int k = 0; k < segs; k++) {
                double a = k * 2 * Math.PI / segs;
                cube(group, colour, lit, x + (float) (r * Math.cos(a)), y, z + (float) (r * Math.sin(a)), len, thick, thick,
                        0, (float) -(a + Math.PI / 2), 0);
            }
            return this;
        }

        /** A vertical ring (in the x-y plane) of segments around (x, y, z). */
        public Builder hoop(String group, int colour, boolean lit, float x, float y, float z, float r, int segs, float thick) {
            float len = (float) (2 * Math.PI * r / segs) + 0.08f;
            for (int k = 0; k < segs; k++) {
                double a = k * 2 * Math.PI / segs;
                cube(group, colour, lit, x + (float) (r * Math.cos(a)), y + (float) (r * Math.sin(a)), z, len, thick, thick,
                        0, 0, (float) -(a + Math.PI / 2));
            }
            return this;
        }
    }

    // ------------------------------------------------------------------ designs

    /** Throne of Eternity: a gold throne on a dais behind the caster, a turning halo, sky rings, orbiting tablets. */
    static void throne(Builder b) {
        b.cube("root", PURPLE, false, 0, 0.05f, 1.5f, 1.6f, 0.1f, 9); // carpet leading to the throne
        b.cube("root", GOLD, false, 0, 0.25f, 7, 7, 0.5f, 6);
        b.cube("root", GOLD, false, 0, 0.75f, 7.2f, 5.6f, 0.5f, 4.8f);
        b.cube("root", GOLD, false, 0, 1.6f, 7.4f, 3.6f, 1.2f, 2.6f);
        b.cube("root", PURPLE, false, 0, 2.3f, 7.3f, 3.0f, 0.25f, 2.2f);
        for (int s = -1; s <= 1; s += 2) {
            b.cube("root", GOLD, false, s * 1.95f, 2.6f, 7.4f, 0.5f, 0.8f, 2.6f);
            b.cube("root", BRIGHT, true, s * 1.8f, 8.3f, 8.5f, 0.4f, 0.8f, 0.4f);
            b.cube("root", GOLD, false, s * 3.3f, 0.9f, 4.9f, 0.5f, 1.3f, 0.5f); // dais posts
            b.cube("root", BRIGHT, true, s * 3.3f, 1.75f, 4.9f, 0.35f, 0.35f, 0.35f);
        }
        b.cube("root", GOLD, false, 0, 5.0f, 8.5f, 3.6f, 6, 0.5f);
        b.cube("root", PURPLE, false, 0, 5.0f, 8.23f, 2.6f, 4.8f, 0.06f);
        b.cube("root", BRIGHT, true, 0, 8.6f, 8.5f, 0.6f, 1.4f, 0.6f);
        // Halo behind the throne's back, with six emblems.
        b.group("halo", 0, 6.4f, 8.9f, 0, 0, 0);
        b.hoop("halo", GOLD, true, 0, 0, 0, 3.2f, 28, 0.25f);
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3;
            float x = (float) (3.2 * Math.cos(a)), y = (float) (3.2 * Math.sin(a));
            b.cube("halo", GOLD, true, x, y, 0, 0.7f, 0.7f, 0.3f);
            b.cube("halo", PURPLE, true, x, y, -0.2f, 0.35f, 0.35f, 0.1f);
        }
        // Two counter-turning rings in the sky, emblems hanging from the outer one.
        b.ring("spin", BRIGHT, true, 0, 12, 0, 13, 44, 0.35f);
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            b.cube("spin", GOLD, true, (float) (13 * Math.cos(a)), 11.4f, (float) (13 * Math.sin(a)), 0.8f, 0.8f, 0.8f, 0, (float) -a, 0);
        }
        b.ring("spin2", GOLD, true, 0, 14.5f, 0, 9, 34, 0.3f);
        // Glyph tablets floating around the edge, facing the centre.
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4 + Math.PI / 8;
            float x = (float) (10.5 * Math.cos(a)), z = (float) (10.5 * Math.sin(a)), y = 3.5f + (k % 2) * 1.5f;
            float yr = (float) -(a + Math.PI / 2);
            b.cube("bob", GOLD, true, x, y, z, 1, 1.8f, 0.15f, 0, yr, 0);
            b.cube("bob", PURPLE, true, x, y, z, 0.3f, 1.0f, 0.22f, 0, yr, 0);
        }
    }

    /** Malevolent Shrine: a tiered black-roofed shrine with a fanged mouth, horns, and bones strewn about. */
    static void shrine(Builder b) {
        b.cube("root", STONE, false, 0, 0.5f, 8, 9, 1, 7);
        b.cube("root", STONE, false, 0, 0.25f, 4.0f, 4, 0.5f, 1.2f);
        for (int sx = -1; sx <= 1; sx += 2) {
            for (float z : new float[]{6, 10}) b.cube("root", RED, false, sx * 3.2f, 3.5f, z, 0.7f, 5, 0.7f);
            b.cube("root", BLACK, false, sx * 5.3f, 6.55f, 8, 1.4f, 0.4f, 8.5f, 0, 0, sx * -0.4f);
            b.cube("root", BLACK, false, sx * 3.8f, 7.3f, 8, 1.0f, 0.35f, 6, 0, 0, sx * -0.4f);
            b.cube("root", BONE, false, sx * 2.2f, 8.7f, 8, 0.4f, 1.8f, 0.4f, 0, 0, sx * -0.5f); // horns
        }
        b.cube("root", DARKRED, false, 0, 3.5f, 10.3f, 6, 5, 0.3f);
        b.cube("root", BLACK, false, 0, 3.2f, 10.1f, 4, 3, 0.1f);
        for (int k = 0; k < 6; k++) {
            float x = -1.75f + 0.7f * k;
            b.cube("root", BONE, false, x, 4.4f, 10.0f, 0.4f, 0.6f, 0.2f);
            b.cube("root", BONE, false, x, 2.0f, 10.0f, 0.4f, 0.6f, 0.2f);
        }
        b.cube("root", BLACK, false, 0, 6.3f, 8, 10, 0.5f, 8.5f);
        b.cube("root", BLACK, false, 0, 7.1f, 8, 7, 0.5f, 6);
        b.cube("root", BLACK, false, 0, 7.8f, 8, 4.5f, 0.5f, 4);
        b.cube("root", RED, false, 0, 8.8f, 8, 0.4f, 1.6f, 0.4f);
        b.cube("root", LAVA, true, 0, 3.2f, 10.0f, 0.6f, 0.6f, 0.05f); // a glow deep in the mouth
        Random r = new Random(11);
        for (int k = 0; k < 18; k++) {
            double a = r.nextDouble() * Math.PI * 2;
            float rad = 4 + r.nextFloat() * 8;
            float x = (float) (rad * Math.cos(a)), z = (float) (rad * Math.sin(a));
            if (z > 3 && Math.abs(x) < 5.5f) continue; // keep the shrine clear
            if (k % 3 == 0) {
                b.cube("root", BONE, false, x, 0.3f, z, 0.6f, 0.6f, 0.6f, 0, r.nextFloat() * 3, 0); // skull
                b.cube("root", BLACK, false, x, 0.4f, z, 0.62f, 0.15f, 0.2f, 0, 0, 0);
            } else {
                b.cube("root", BONE, false, x, 0.15f, z, 1.3f, 0.25f, 0.25f, 0, r.nextFloat() * 3, 0);
            }
        }
    }

    /** Unlimited Void: a black hole overhead with a glowing accretion ring, stars all around. Enhanced: a second, tilted ring. */
    static void voidPiece(Builder b, boolean enhanced) {
        Random r = new Random(enhanced ? 5 : 4);
        for (int k = 0; k < 46; k++) {
            double a = r.nextDouble() * Math.PI * 2;
            float rad = 2 + r.nextFloat() * 12;
            float s = 0.12f + r.nextFloat() * 0.25f;
            b.cube("spin", k % 3 == 0 ? CYAN : WHITE, true, (float) (rad * Math.cos(a)), 1.5f + r.nextFloat() * 13,
                    (float) (rad * Math.sin(a)), s, s, s, r.nextFloat(), r.nextFloat(), 0);
        }
        b.group("spin2", 0, 10, 0, 0, 0, 0);
        for (float rr : new float[]{0.7f, 1.5f, 2.3f}) b.ring("spin2", BLACK, false, 0, 0, 0, rr, 18, 0.9f);
        b.ring("spin2", CYAN, true, 0, 0, 0, 3.4f, 30, 0.45f);
        b.ring("spin2", WHITE, true, 0, 0, 0, 4.4f, 34, 0.2f);
        if (enhanced) {
            b.group("halo", 0, 10, 0, 0.6f, 0, 0);
            b.hoop("halo", WHITE, true, 0, 0, 0, 5.6f, 40, 0.18f);
            b.hoop("halo", CYAN, true, 0, 0, 0, 6.3f, 44, 0.12f);
        }
    }

    /** Authentic Mutual Love: a field of white blades planted in the ground, one for each copied technique. */
    static void love(Builder b) {
        Random r = new Random(21);
        for (int k = 0; k < 20; k++) {
            double a = r.nextDouble() * Math.PI * 2;
            float rad = 4.5f + r.nextFloat() * 8;
            float x = (float) (rad * Math.cos(a)), z = (float) (rad * Math.sin(a));
            float tilt = (r.nextFloat() - 0.5f) * 0.4f, turn = r.nextFloat() * 3;
            float h = 2 + r.nextFloat() * 1.2f;
            b.cube("root", WHITE, false, x, h / 2, z, 0.15f, h, 0.45f, tilt, turn, 0);
            b.cube("root", GOLD, false, x, h + 0.05f, z, 0.9f, 0.15f, 0.15f, tilt, turn, 0);
            b.cube("root", PURPLE, false, x, h + 0.4f, z, 0.15f, 0.6f, 0.15f, tilt, turn, 0);
        }
        b.ring("root", WHITE, true, 0, 0.03f, 0, 3, 30, 0.06f);
    }

    /** Self-Embodiment of Perfection: giant stitched hands rising from the ground around the edge. */
    static void soul(Builder b) {
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3 + Math.PI / 6;
            float x = (float) (10 * Math.cos(a)), z = (float) (10 * Math.sin(a));
            float yr = (float) -(a + Math.PI / 2);
            String g = "hand" + k;
            b.group(g, x, 0, z, 0, yr, 0);
            b.cube(g, SOUL, false, 0, 1.6f, 0, 1.4f, 3.2f, 0.9f); // wrist
            b.cube(g, SOUL, false, 0, 4.2f, 0, 2.2f, 2.4f, 0.7f); // palm
            for (int f = 0; f < 4; f++) b.cube(g, SOUL, false, -0.8f + f * 0.55f, 6.2f, 0, 0.42f, 1.7f, 0.45f, 0, 0, (f - 1.5f) * -0.08f);
            b.cube(g, SOUL, false, 1.4f, 4.6f, 0, 0.45f, 1.4f, 0.45f, 0, 0, -0.7f); // thumb
            b.cube(g, BLACK, false, 0, 4.2f, -0.36f, 0.08f, 2.2f, 0.05f); // stitches
            b.cube(g, BLACK, false, 0, 3.6f, -0.36f, 1.6f, 0.08f, 0.05f);
        }
    }

    /** Deadly Sentencing: a courtroom: the judge's bench with the scales behind, two podiums, a rail. */
    static void sentencing(Builder b) {
        b.cube("root", WOOD, false, 0, 1.2f, 8, 6, 2.4f, 1.5f);
        b.cube("root", GOLD, false, 0, 2.45f, 8, 6.2f, 0.1f, 1.7f);
        b.cube("root", WOOD, false, 0, 3.6f, 9.2f, 2.2f, 3.4f, 0.4f);
        b.cube("root", GOLD, true, 0, 3.4f, 7.6f, 0.15f, 1.8f, 0.15f);
        b.cube("root", GOLD, true, 0, 4.3f, 7.6f, 1.8f, 0.1f, 0.1f);
        for (int s = -1; s <= 1; s += 2) {
            b.cube("root", GOLD, true, s * 0.85f, 3.75f, 7.6f, 0.7f, 0.08f, 0.7f);
            b.cube("root", GOLD, true, s * 0.85f, 4.03f, 7.6f, 0.04f, 0.55f, 0.04f);
            b.cube("root", WOOD, false, s * 3, 0.7f, 0, 1.2f, 1.4f, 1.2f);
            b.cube("root", GOLD, false, s * 3, 1.45f, 0, 1.3f, 0.1f, 1.3f);
        }
        b.cube("root", WOOD, false, 0, 0.9f, 3.5f, 9, 0.15f, 0.15f);
        for (int k = 0; k < 10; k++) b.cube("root", WOOD, false, -4.5f + k, 0.45f, 3.5f, 0.12f, 0.9f, 0.12f);
        b.cube("root", BLACK, false, 0, 2.6f, 7.6f, 0.4f, 0.25f, 0.25f); // gavel
    }

    /** Coffin of the Iron Mountain: a volcano behind the caster, lava pools, drifting embers. */
    static void heat(Builder b) {
        b.cube("root", STONE, false, 0, 1, 10, 10, 2, 8);
        b.cube("root", BLACK, false, 0, 3, 10, 8, 2, 6.5f);
        b.cube("root", STONE, false, 0, 5, 10, 6, 2, 5);
        b.cube("root", BLACK, false, 0, 6.8f, 10, 4.4f, 1.6f, 3.6f);
        b.cube("root", LAVA, true, 0, 7.62f, 10, 3, 0.1f, 2.4f);
        b.cube("root", LAVA, true, 1.1f, 4.6f, 7.4f, 0.5f, 4.5f, 0.15f, 0.3f, 0, 0.1f);
        b.cube("root", LAVA, true, -1.6f, 3.6f, 6.6f, 0.5f, 4.2f, 0.15f, 0.45f, 0, -0.15f);
        Random r = new Random(31);
        for (int k = 0; k < 6; k++) {
            double a = r.nextDouble() * Math.PI * 2;
            float rad = 4 + r.nextFloat() * 7;
            b.cube("root", LAVA, true, (float) (rad * Math.cos(a)), 0.03f, (float) (rad * Math.sin(a)), 1.5f, 0.05f, 1.2f, 0, r.nextFloat() * 3, 0);
        }
        for (int k = 0; k < 24; k++) {
            double a = r.nextDouble() * Math.PI * 2;
            float rad = 2 + r.nextFloat() * 11;
            b.cube("bob", EMBER, true, (float) (rad * Math.cos(a)), 1 + r.nextFloat() * 8, (float) (rad * Math.sin(a)), 0.15f, 0.15f, 0.15f);
        }
    }

    /** Idle Death Gamble: a giant slot machine behind the caster, ringed with lights; balls float about. */
    static void gamble(Builder b) {
        b.cube("root", GOLD, false, 0, 0.5f, 9, 8, 1, 2);
        b.cube("root", GREEN, false, 0, 5, 9, 7, 8, 1.2f);
        b.cube("root", BLACK, false, 0, 5.6f, 8.35f, 5.6f, 3.4f, 0.1f);
        for (int k = -1; k <= 1; k++) {
            b.cube("root", WHITE, true, k * 1.8f, 5.6f, 8.28f, 1.5f, 3, 0.05f);
            b.cube("root", RED, true, k * 1.8f, 5.9f, 8.24f, 0.8f, 0.15f, 0.05f); // a 7 on each reel
            b.cube("root", RED, true, k * 1.8f + 0.3f, 5.4f, 8.24f, 0.15f, 0.9f, 0.05f, 0, 0, 0.3f);
        }
        for (int k = 0; k < 8; k++) b.cube("root", BRIGHT, true, -3.5f + k, 9.1f, 8.35f, 0.3f, 0.3f, 0.1f);
        for (int k = 0; k < 7; k++) {
            b.cube("root", BRIGHT, true, -3.6f, 1.6f + k * 1.2f, 8.35f, 0.3f, 0.3f, 0.1f);
            b.cube("root", BRIGHT, true, 3.6f, 1.6f + k * 1.2f, 8.35f, 0.3f, 0.3f, 0.1f);
        }
        b.cube("root", STONE, false, 4.1f, 5.5f, 9, 0.2f, 3, 0.2f, 0, 0, -0.2f); // lever
        b.cube("root", RED, true, 4.45f, 7.0f, 9, 0.5f, 0.5f, 0.5f);
        Random r = new Random(41);
        for (int k = 0; k < 20; k++) {
            double a = r.nextDouble() * Math.PI * 2;
            float rad = 2 + r.nextFloat() * 10;
            b.cube("bob", WHITE, true, (float) (rad * Math.cos(a)), 1.5f + r.nextFloat() * 6, (float) (rad * Math.sin(a)), 0.3f, 0.3f, 0.3f);
        }
    }

    /** Chimera Shadow Garden: a pool of shadow with tendrils rising and pale eyes watching from it. */
    static void shadow(Builder b) {
        Random r = new Random(51);
        for (int k = 0; k < 12; k++) {
            double a = r.nextDouble() * Math.PI * 2;
            float rad = r.nextFloat() * 8;
            b.cube("root", BLACK, false, (float) (rad * Math.cos(a)), 0.02f + k * 0.002f, (float) (rad * Math.sin(a)), 5, 0.03f, 5, 0, r.nextFloat() * 3, 0);
        }
        for (int k = 0; k < 16; k++) {
            double a = r.nextDouble() * Math.PI * 2;
            float rad = 3 + r.nextFloat() * 9;
            float h = 1.5f + r.nextFloat() * 2.5f;
            b.cube("root", BLACK, false, (float) (rad * Math.cos(a)), h / 2, (float) (rad * Math.sin(a)), 0.3f, h, 0.3f,
                    (r.nextFloat() - 0.5f) * 0.6f, 0, (r.nextFloat() - 0.5f) * 0.6f);
        }
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3 + 0.3;
            float x = (float) (7 * Math.cos(a)), z = (float) (7 * Math.sin(a));
            float yr = (float) -(a + Math.PI / 2);
            float ox = (float) (0.25 * Math.cos(a + Math.PI / 2)), oz = (float) (0.25 * Math.sin(a + Math.PI / 2));
            b.cube("root", WHITE, true, x + ox, 0.12f, z + oz, 0.18f, 0.1f, 0.1f, 0, yr, 0);
            b.cube("root", WHITE, true, x - ox, 0.12f, z - oz, 0.18f, 0.1f, 0.1f, 0, yr, 0);
        }
    }

    /** Horizon of the Captivating Skandha: a sunny beach with palms, and a school of fish circling overhead. */
    static void swarm(Builder b) {
        b.cube("root", SAND, false, 0, 0.02f, 3, 18, 0.04f, 14);
        b.cube("root", BLUE, false, 0, 0.02f, -8, 18, 0.04f, 8);
        for (int s = -1; s <= 1; s += 2) {
            float x = s * 6, z = 6;
            String g = "palm" + (s < 0 ? "l" : "r");
            b.group(g, x, 0, z, 0, 0, s * 0.18f);
            b.cube(g, WOOD, false, 0, 2.5f, 0, 0.4f, 5, 0.4f);
            for (int f = 0; f < 5; f++) {
                double a = f * 2 * Math.PI / 5;
                b.cube(g, GREEN, false, (float) Math.cos(a), 5.0f, (float) Math.sin(a), 2.2f, 0.1f, 0.6f, 0, (float) -a, -0.35f);
            }
        }
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6;
            float rad = 7 + (k % 3);
            float x = (float) (rad * Math.cos(a)), z = (float) (rad * Math.sin(a)), y = 5 + (k % 4) * 0.8f;
            float yr = (float) -(a + Math.PI / 2);
            b.cube("spin", BLUE, false, x, y, z, 0.9f, 0.4f, 0.25f, 0, yr, 0);
            float tx = (float) (x - 0.6 * Math.cos(a + Math.PI / 2)), tz = (float) (z - 0.6 * Math.sin(a + Math.PI / 2));
            b.cube("spin", CYAN, false, tx, y, tz, 0.3f, 0.45f, 0.08f, 0, yr, 0);
        }
    }
}
