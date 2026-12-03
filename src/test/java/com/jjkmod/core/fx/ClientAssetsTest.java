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
 * a 64x64 PNG, and every mod sound event has a sounds.json entry and a subtitle.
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
    void everyEnemySkinIsA64x64Png() throws Exception {
        for (String s : SKINS) {
            try (InputStream in = ClientAssetsTest.class.getResourceAsStream("/assets/jjkmod/textures/entity/" + s + ".png")) {
                assertNotNull(in, "missing skin " + s);
                var img = javax.imageio.ImageIO.read(in);
                assertEquals(64, img.getWidth(), s);
                assertEquals(64, img.getHeight(), s);
            }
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
