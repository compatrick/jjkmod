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
