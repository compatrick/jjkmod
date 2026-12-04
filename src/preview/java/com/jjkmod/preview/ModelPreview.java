package com.jjkmod.preview;

import com.jjkmod.client.model.JjkMobModels;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Bakes every enemy model from the exact layer definitions the game uses and checks it: every face samples a painted
 * texel of its 128x128 skin, and nothing floats implausibly far from the body. Writes front / side / three-quarter
 * views (real rotated faces, textured by each face's centre colour) to build/model-previews/enemies.png, so the shapes
 * can be looked at without launching the game. Run with {@code gradlew modelPreview}. Not part of the mod jar.
 */
public final class ModelPreview {
    private ModelPreview() {}

    static void check(boolean ok, String msg) {
        if (!ok) throw new IllegalStateException(msg);
    }

    public static void main(String[] args) throws Exception {
        run();
        System.out.println("Model previews OK: build/model-previews/enemies.png");
    }

    /** One quad in model space (blocks, y down), with its texture colour. */
    record Face(Vector3f[] pts, Color color, String part) {}

    static List<Face> faces(ModelPart root, BufferedImage tex, String name) {
        return faces(root, tex, name, 1.5f);
    }

    /** Faces of a baked model; every vertex must lie within {@code limit} blocks of the origin (catches unit mistakes). */
    static List<Face> faces(ModelPart root, BufferedImage tex, String name, float limit) {
        List<Face> out = new ArrayList<>();
        root.visit(new PoseStack(), (p, path, index, cube) -> {
            if (path.contains("hat")) return; // the humanoid's overlay layer is meant to be transparent
            var m = p.pose();
            for (var poly : cube.polygons) {
                var vs = poly.vertices();
                Vector3f[] pts = new Vector3f[vs.length];
                float cu = 0, cv = 0;
                for (int i = 0; i < vs.length; i++) {
                    pts[i] = m.transformPosition(vs[i].x() / 16f, vs[i].y() / 16f, vs[i].z() / 16f, new Vector3f());
                    cu += vs[i].u();
                    cv += vs[i].v();
                }
                // Colour at the centre of the face's UV rectangle (corners sit on the patch border).
                int u = clamp((int) (cu / vs.length * tex.getWidth()), tex.getWidth());
                int v = clamp((int) (cv / vs.length * tex.getHeight()), tex.getHeight());
                int argb = tex.getRGB(u, v);
                check((argb >>> 24) != 0, name + ": part '" + path + "' samples an unpainted texel at " + u + "," + v);
                for (Vector3f q : pts) {
                    check(Math.abs(q.x) < limit && q.y > -limit && q.y < limit + 0.5f && Math.abs(q.z) < limit,
                            name + ": part '" + path + "' is implausibly far from the body: " + q);
                }
                out.add(new Face(pts, new Color(argb), path));
            }
        });
        return out;
    }

    private static int clamp(int i, int n) {
        return Math.max(0, Math.min(n - 1, i));
    }

    /** The Full God: a plain grey player with both regalia passes over it, arms spread as in the concept art. */
    static void god(Path dir) throws Exception {
        BufferedImage tex;
        try (var in = ModelPreview.class.getResourceAsStream("/assets/jjkmod/textures/entity/god_regalia.png")) {
            check(in != null, "god_regalia.png missing");
            tex = ImageIO.read(in);
        }
        BufferedImage grey = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 64; x++) for (int y = 0; y < 64; y++) grey.setRGB(x, y, 0xFF9A8F88);
        var bodyMesh = net.minecraft.client.model.HumanoidModel.createMesh(net.minecraft.client.model.geom.builders.CubeDeformation.NONE, 0f);
        ModelPart player = net.minecraft.client.model.geom.builders.LayerDefinition.create(bodyMesh, 64, 64).bakeRoot();
        ModelPart robes = com.jjkmod.client.model.GodRegaliaModel.robes().bakeRoot();
        ModelPart glow = com.jjkmod.client.model.GodRegaliaModel.glow().bakeRoot();
        // Arms raised out to the sides, palms forward (the Full God sign).
        for (ModelPart root : new ModelPart[]{player, robes, glow}) {
            root.getChild("right_arm").zRot = 1.05f;
            root.getChild("left_arm").zRot = -1.05f;
        }
        List<Face> fs = new ArrayList<>(faces(player, grey, "god-body"));
        fs.addAll(faces(robes, tex, "god-robes"));
        fs.addAll(faces(glow, tex, "god-glow"));
        BufferedImage sheet = new BufferedImage(720, 300, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(28, 20, 40));
        g.fillRect(0, 0, 720, 300);
        draw(g, fs, new float[]{0f, (float) (Math.PI / 2), (float) (-Math.PI / 4)}, 240, 0, 80);
        g.setColor(Color.WHITE);
        g.drawString("full god   front / side / three-quarter", 6, 14);
        g.dispose();
        ImageIO.write(sheet, "png", dir.resolve("full_god.png").toFile());
    }

    static void draw(Graphics2D g, List<Face> fs, float[] yaws, int cell, int row, float s) {
        draw(g, fs, yaws, new float[]{0f, 0f, 0.35f}, cell, cell, row, s, 40);
    }

    static void draw(Graphics2D g, List<Face> fs, float[] yaws, float[] tilts, int cellW, int cellH, int row, float s, int yShift) {
        Vector3f light = new Vector3f(-0.4f, -0.8f, -0.45f).normalize();
        for (int view = 0; view < yaws.length; view++) {
            float yaw = yaws[view], tilt = tilts[view];
            int ox = view * cellW + cellW / 2, oy = row * cellH + cellH / 2 + yShift;
            record Proj(Polygon poly, float depth, Color c) {}
            List<Proj> ps = new ArrayList<>();
            for (Face f : fs) {
                Polygon poly = new Polygon();
                float depth = 0;
                Vector3f[] r = new Vector3f[f.pts().length];
                for (int i = 0; i < f.pts().length; i++) {
                    r[i] = new Vector3f(f.pts()[i]).rotateY(yaw).rotateX(-tilt);
                    poly.addPoint(ox + Math.round(r[i].x * s), oy + Math.round(r[i].y * s));
                    depth += r[i].z;
                }
                Vector3f n = new Vector3f(r[1]).sub(r[0]).cross(new Vector3f(r[2]).sub(r[0]));
                if (n.lengthSquared() < 1e-12f) continue;
                n.normalize();
                float lit = 0.55f + 0.45f * Math.abs(n.dot(light));
                Color c = f.color();
                ps.add(new Proj(poly, depth / r.length,
                        new Color(Math.min(255, (int) (c.getRed() * lit)), Math.min(255, (int) (c.getGreen() * lit)), Math.min(255, (int) (c.getBlue() * lit)))));
            }
            ps.sort((a, b) -> Float.compare(b.depth(), a.depth()));
            for (Proj pr : ps) {
                g.setColor(pr.c());
                g.fillPolygon(pr.poly());
                g.setColor(pr.c().darker());
                g.drawPolygon(pr.poly());
            }
        }
    }

    static BufferedImage texture(String path) throws Exception {
        try (var in = ModelPreview.class.getResourceAsStream(path)) {
            check(in != null, "missing " + path);
            return ImageIO.read(in);
        }
    }

    /** The Fox Spirit form, standing and mid-stride. */
    static void fox(Path dir) throws Exception {
        BufferedImage tex = texture("/assets/jjkmod/textures/entity/fox_spirit.png");
        var model = new com.jjkmod.client.model.FoxSpiritModel(com.jjkmod.client.model.FoxSpiritModel.create().bakeRoot());
        BufferedImage sheet = new BufferedImage(720, 240, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(36, 44, 40));
        g.fillRect(0, 0, 720, 240);
        model.setupAnim(new com.jjkmod.client.model.FoxSpiritModel.Pose(1.2f, 1f, 10f, 0f, 0f, false));
        List<Face> fs = faces(model.root(), tex, "fox");
        check(fs.size() > 20 * 6, "fox has too few parts");
        draw(g, fs, new float[]{0f, (float) (Math.PI / 2), (float) (-Math.PI / 4)}, new float[]{0f, 0f, 0.35f}, 240, 240, 0, 110, -60);
        g.setColor(Color.WHITE);
        g.drawString("fox spirit (mid-stride)   front / side / three-quarter", 6, 14);
        g.dispose();
        ImageIO.write(sheet, "png", dir.resolve("fox_spirit.png").toFile());
    }

    /** Every domain set piece: as the caster sees it when turning round to face the structure, three-quarter, and from above. */
    static void domains(Path dir) throws Exception {
        BufferedImage tex = texture("/assets/jjkmod/textures/entity/domain_pieces.png");
        var kinds = com.jjkmod.client.model.DomainPieceModels.DESIGNS.keySet();
        int w = 300, h = 300;
        BufferedImage sheet = new BufferedImage(w * 3, h * kinds.size(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(30, 30, 40));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        int row = 0;
        for (String kind : kinds) {
            var defs = com.jjkmod.client.model.DomainPieceModels.build(kind);
            List<Face> fs = new ArrayList<>();
            for (var def : defs) {
                var m = new com.jjkmod.client.model.DomainPieceModel(def.bakeRoot());
                m.setupAnim(40f);
                fs.addAll(faces(m.root(), tex, "domain " + kind, 17f));
            }
            check(fs.size() > 6 * 6, kind + " set piece is nearly empty");
            draw(g, fs, new float[]{0f, (float) (-Math.PI * 0.2), 0f}, new float[]{0.15f, 0.5f, 1.5707f}, w, h, row, 8.5f, 40);
            g.setColor(Color.WHITE);
            g.drawString(kind + "   front / three-quarter / top", 6, row * h + 14);
            row++;
        }
        g.dispose();
        ImageIO.write(sheet, "png", dir.resolve("domains.png").toFile());
    }

    /**
     * Sukuna and Heian markings composited onto a plain skin (face and torso fronts, zoomed), plus the Heian body with its
     * second pair of arms in 3D. Checks that the markings sit on the face/body/arm areas of the skin layout only.
     */
    static void sukuna(Path dir) throws Exception {
        BufferedImage sheet = new BufferedImage(900, 320, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(40, 30, 34));
        g.fillRect(0, 0, 900, 320);
        int col = 0;
        for (String kind : new String[]{"sukuna", "heian"}) {
            BufferedImage marks = texture("/assets/jjkmod/textures/entity/" + kind + "_markings.png");
            for (int x = 0; x < 64; x++) for (int y = 0; y < 64; y++) {
                if ((marks.getRGB(x, y) >>> 24) == 0) continue;
                boolean onBase = (y >= 8 && y < 16 && x < 32) || (y >= 16 && y < 32 && x >= 16 && x < 56) || (y >= 48 && x >= 32 && x < 48);
                check(onBase, kind + ": marking pixel outside the base face/body/arm areas at " + x + "," + y);
            }
            // Face front (8..16, 8..16) and body front (20..28, 20..32) of a plain skin, with the markings on top.
            int[][] regions = {{8, 8, 8, 8}, {20, 20, 8, 12}};
            int ox = 20 + col * 230;
            for (int[] rg : regions) {
                for (int x = 0; x < rg[2]; x++) for (int y = 0; y < rg[3]; y++) {
                    int m = marks.getRGB(rg[0] + x, rg[1] + y);
                    g.setColor((m >>> 24) != 0 ? new Color(m) : new Color(0xC89A7A));
                    g.fillRect(ox + x * 12, 30 + (rg == regions[0] ? 0 : 100) + y * 12, 12, 12);
                }
                ox += 110;
            }
            g.setColor(Color.WHITE);
            g.drawString(kind + ": face / torso", 20 + col * 230, 20);
            col++;
        }
        // Heian silhouette: a grey player plus the lower arms (wide skin), arms at rest.
        BufferedImage grey = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 64; x++) for (int y = 0; y < 64; y++) grey.setRGB(x, y, 0xFFC89A7A);
        ModelPart player = net.minecraft.client.model.geom.builders.LayerDefinition.create(
                net.minecraft.client.model.HumanoidModel.createMesh(net.minecraft.client.model.geom.builders.CubeDeformation.NONE, 0f), 64, 64).bakeRoot();
        var arms = new com.jjkmod.client.model.HeianArmsModel(com.jjkmod.client.model.HeianArmsModel.create(false).bakeRoot());
        var rest = net.minecraft.client.model.geom.PartPose.ZERO;
        arms.setupAnim(new com.jjkmod.client.model.GodRegaliaModel.Pose(rest, rest, rest, rest, rest, rest, 0f));
        List<Face> fs = new ArrayList<>(faces(player, grey, "heian-body"));
        BufferedImage armTex = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 64; x++) for (int y = 0; y < 64; y++) armTex.setRGB(x, y, 0xFFA87858);
        fs.addAll(faces(arms.root(), armTex, "heian-arms"));
        BufferedImage view = new BufferedImage(440, 320, BufferedImage.TYPE_INT_RGB);
        Graphics2D vg = view.createGraphics();
        vg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        vg.setColor(new Color(40, 30, 34));
        vg.fillRect(0, 0, 440, 320);
        draw(vg, fs, new float[]{0f, (float) (-Math.PI / 4)}, new float[]{0f, 0.3f}, 220, 320, 0, 95, -40);
        vg.dispose();
        g.drawImage(view, 460, 0, null);
        g.setColor(Color.WHITE);
        g.drawString("heian: four arms (front / three-quarter)", 470, 20);
        g.dispose();
        ImageIO.write(sheet, "png", dir.resolve("sukuna.png").toFile());
    }

    static void run() throws Exception {
        Path dir = Path.of("build", "model-previews");
        Files.createDirectories(dir);
        sukuna(dir);
        god(dir);
        fox(dir);
        domains(dir);
        int cell = 240;
        float[] yaws = {0f, (float) (Math.PI / 2), (float) (-Math.PI / 4)}; // front, side (from the right), 3/4
        BufferedImage sheet = new BufferedImage(cell * 3, cell * JjkMobModels.DEFINITIONS.size(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(40, 42, 54));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        Vector3f light = new Vector3f(-0.4f, -0.8f, -0.45f).normalize(); // from above-front-left (y is down)
        int row = 0;
        for (var e : JjkMobModels.DEFINITIONS.entrySet()) {
            String name = e.getKey();
            ModelPart root = e.getValue().get().bakeRoot();
            BufferedImage tex;
            try (var in = ModelPreview.class.getResourceAsStream("/assets/jjkmod/textures/entity/" + name + ".png")) {
                check(in != null, "skin missing for " + name);
                tex = ImageIO.read(in);
            }
            List<Face> fs = faces(root, tex, name);
            check(fs.size() > 6 * 6, name + " should have more parts than the plain humanoid");
            for (int view = 0; view < 3; view++) {
                float yaw = yaws[view], tilt = view == 2 ? 0.35f : 0f;
                int ox = view * cell + cell / 2, oy = row * cell + cell / 2 + 20;
                float s = 72;
                record Proj(Polygon poly, float depth, Color c) {}
                List<Proj> ps = new ArrayList<>();
                for (Face f : fs) {
                    Polygon poly = new Polygon();
                    float depth = 0;
                    Vector3f[] r = new Vector3f[f.pts().length];
                    for (int i = 0; i < f.pts().length; i++) {
                        // The face is at -z, so viewing from the front means looking along +z.
                        r[i] = new Vector3f(f.pts()[i]).rotateY(yaw).rotateX(-tilt);
                        poly.addPoint(ox + Math.round(r[i].x * s), oy + Math.round(r[i].y * s));
                        depth += r[i].z;
                    }
                    Vector3f n = new Vector3f(r[1]).sub(r[0]).cross(new Vector3f(r[2]).sub(r[0]));
                    if (n.lengthSquared() < 1e-12f) continue;
                    n.normalize();
                    float lit = 0.55f + 0.45f * Math.abs(n.dot(light));
                    Color c = f.color();
                    ps.add(new Proj(poly, depth / r.length,
                            new Color(Math.min(255, (int) (c.getRed() * lit)), Math.min(255, (int) (c.getGreen() * lit)), Math.min(255, (int) (c.getBlue() * lit)))));
                }
                ps.sort((a, b) -> Float.compare(b.depth(), a.depth())); // far (large z) first
                for (Proj pr : ps) {
                    g.setColor(pr.c());
                    g.fillPolygon(pr.poly());
                    g.setColor(pr.c().darker());
                    g.drawPolygon(pr.poly());
                }
            }
            g.setColor(Color.WHITE);
            g.drawString(name + "   front / side / three-quarter", 6, row * cell + 14);
            row++;
        }
        g.dispose();
        ImageIO.write(sheet, "png", dir.resolve("enemies.png").toFile());
    }
}
