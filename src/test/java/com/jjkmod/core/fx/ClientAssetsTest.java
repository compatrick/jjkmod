package com.jjkmod.core.fx;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Client-only resources aren't loaded by the GameTest server, so they're checked here: every enemy skin exists and is
 * a 128x128 PNG (humanoid skin + accent patches for the 3D model parts), and every mod sound event has a sounds.json entry and a subtitle.
 */
class ClientAssetsTest {
    static final List<String> SKINS = List.of("cursed_spirit", "finger_bearer", "jogo", "dagon", "hanami", "mahito", "toji", "mahoraga");
    static final List<String> SOUNDS = List.of("domain_expand", "domain_shatter", "purple_charge", "purple_release",
            "vessel_heartbeat", "mahoraga_wheel", "toji_arrives", "god_awakens");

    private static JsonObject json(String path) throws Exception {
        try (InputStream in = ClientAssetsTest.class.getResourceAsStream(path)) {
            assertNotNull(in, "missing " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void everyEnemySkinIsA128x128Png() throws Exception {
        for (String s : SKINS) {
            try (InputStream in = ClientAssetsTest.class.getResourceAsStream("/assets/jjkmod/textures/entity/" + s + ".png")) {
                assertNotNull(in, "missing skin " + s);
                var img = javax.imageio.ImageIO.read(in);
                assertEquals(128, img.getWidth(), s);
                assertEquals(128, img.getHeight(), s);
            }
        }
    }

    @Test
    void godRegaliaTextureIs64x64() throws Exception {
        try (InputStream in = ClientAssetsTest.class.getResourceAsStream("/assets/jjkmod/textures/entity/god_regalia.png")) {
            assertNotNull(in, "missing god_regalia.png");
            var img = javax.imageio.ImageIO.read(in);
            assertEquals(64, img.getWidth());
            assertEquals(64, img.getHeight());
        }
    }

    /** Markings are drawn over the player's own skin, so they must be mostly transparent player-layout textures. */
    @Test
    void sukunaMarkingsAreTransparentOverlays() throws Exception {
        for (String n : List.of("sukuna", "heian")) {
            try (InputStream in = ClientAssetsTest.class.getResourceAsStream("/assets/jjkmod/textures/entity/" + n + "_markings.png")) {
                assertNotNull(in, "missing " + n + "_markings.png");
                var img = javax.imageio.ImageIO.read(in);
                assertEquals(64, img.getWidth());
                int opaque = 0;
                for (int x = 0; x < 64; x++) for (int y = 0; y < 64; y++) if ((img.getRGB(x, y) >>> 24) != 0) opaque++;
                assertTrue(opaque > 10 && opaque < 200, n + ": " + opaque + " marked pixels; the skin underneath must stay visible");
                assertEquals(0xC81020, img.getRGB(9, 12) & 0xFFFFFF, n + ": eyes should be red");
            }
        }
    }

    @Test
    void foxTextureIs64x64() throws Exception {
        try (InputStream in = ClientAssetsTest.class.getResourceAsStream("/assets/jjkmod/textures/entity/fox_spirit.png")) {
            assertNotNull(in, "missing fox_spirit.png");
            var img = javax.imageio.ImageIO.read(in);
            assertEquals(64, img.getWidth());
            assertEquals(64, img.getHeight());
        }
    }

    /** Each 8x8 cell of the domain palette is roughly its listed colour (the models pick cells by index). */
    @Test
    void domainPaletteMatchesTheCode() throws Exception {
        int[] palette = {0xD6A638, 0xFFE27A, 0x7A3AC8, 0x1A1420, 0x3A3A40, 0x9A1A1A, 0xE8E0C8, 0xF8F8FF,
                0xB8F0FF, 0xFF6A10, 0xE0C890, 0x2A70C0, 0x40C060, 0x6A8F8A, 0x6A4A2A, 0x5A0A10, 0xFFB040};
        try (InputStream in = ClientAssetsTest.class.getResourceAsStream("/assets/jjkmod/textures/entity/domain_pieces.png")) {
            assertNotNull(in, "missing domain_pieces.png");
            var img = javax.imageio.ImageIO.read(in);
            assertEquals(64, img.getWidth());
            for (int i = 0; i < palette.length; i++) {
                int rgb = img.getRGB((i % 8) * 8 + 4, (i / 8) * 8 + 4);
                for (int sh = 0; sh <= 16; sh += 8) {
                    int want = (palette[i] >> sh) & 255, got = (rgb >> sh) & 255;
                    assertTrue(Math.abs(want - got) < 30, "palette cell " + i + " off: " + Integer.toHexString(rgb));
                }
            }
        }
    }

    /** Every domain's sure-hit kind has a set piece design (kept in sync with DomainPieceModels). */
    @Test
    void everyDomainKindHasASetPiece() throws Exception {
        var designed = java.util.Set.of("throne", "slash", "void", "void_enhanced", "love", "soul", "sentencing", "heat",
                "gamble", "shadow", "swarm");
        JsonObject domains = json("/data/jjkmod/jujutsu/domains.json");
        for (var e : domains.getAsJsonArray("domains")) {
            String kind = e.getAsJsonObject().get("effect").getAsString();
            assertTrue(designed.contains(kind), "no set piece for domain kind " + kind);
        }
    }

    /** Held: the 3D sword. Inventory, ground and item frames: the flat icon. */
    @Test
    void divineSwordIs3dInHandAndFlatInTheInventory() throws Exception {
        JsonObject item = json("/assets/jjkmod/items/divine_sword.json").getAsJsonObject("model");
        assertEquals("minecraft:select", item.get("type").getAsString());
        assertEquals("minecraft:display_context", item.get("property").getAsString());
        assertEquals("jjkmod:item/divine_sword_3d", item.getAsJsonObject("fallback").get("model").getAsString());
        var gui = item.getAsJsonArray("cases").get(0).getAsJsonObject();
        assertTrue(gui.getAsJsonArray("when").toString().contains("gui"));
        assertEquals("jjkmod:item/divine_sword", gui.getAsJsonObject("model").get("model").getAsString());

        JsonObject model = json("/assets/jjkmod/models/item/divine_sword_3d.json");
        var els = model.getAsJsonArray("elements");
        assertTrue(els.size() >= 5, "sword needs pommel, grip, guard, blade, tip");
        assertNotNull(ClientAssetsTest.class.getResource("/assets/jjkmod/textures/item/divine_sword_3d.png"));
        for (var e : els) {
            var o = e.getAsJsonObject();
            for (String k : new String[]{"from", "to"}) {
                for (var v : o.getAsJsonArray(k)) {
                    double x = v.getAsDouble();
                    assertTrue(x >= -16 && x <= 32, "element coordinate out of the -16..32 range: " + x);
                }
            }
            double angle = o.getAsJsonObject("rotation").get("angle").getAsDouble();
            assertTrue(Math.abs(angle) <= 45, "element rotation beyond 45 degrees");
            assertEquals(6, o.getAsJsonObject("faces").size(), "every face of a held 3D part should be textured");
        }
    }

    @Test
    void everySoundEventHasAnEntryAndASubtitle() throws Exception {
        JsonObject sounds = json("/assets/jjkmod/sounds.json");
        JsonObject lang = json("/assets/jjkmod/lang/en_us.json");
        for (String s : SOUNDS) {
            assertTrue(sounds.has(s), "sounds.json lacks " + s);
            String sub = sounds.getAsJsonObject(s).get("subtitle").getAsString();
            assertTrue(lang.has(sub), "no subtitle text for " + sub);
            assertFalse(sounds.getAsJsonObject(s).getAsJsonArray("sounds").isEmpty(), s + " has no sound");
        }
    }
}
