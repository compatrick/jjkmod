package com.jjkmod.core.voice;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class VoiceLinesTest {
    static JsonObject json(String path) throws Exception {
        try (InputStream in = VoiceLinesTest.class.getResourceAsStream(path)) {
            assertNotNull(in, "missing " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void scriptLoadsWithEveryKeyLine() {
        VoiceLines v = VoiceLines.defaults();
        for (String id : Set.of("divine_awaken", "divine_reject", "honored_one", "hardcore_tagline", "domain_expansion",
                "domain_throne_of_eternity", "domain_malevolent_shrine", "vow_sworn", "black_flash")) {
            assertTrue(v.get(id).isPresent(), "missing line " + id);
        }
        assertEquals("You have awakened me.", v.get("divine_awaken").orElseThrow().text());
    }

    @Test
    void everyLineHasASubtitle() throws Exception {
        JsonObject lang = json("/assets/jjkmod/lang/en_us.json");
        for (String id : VoiceLines.defaults().all().keySet()) assertTrue(lang.has("jjkmod.voice." + id), "no subtitle for " + id);
    }

    /** Every domain has its own line (the Vessel's Malevolent Shrine shares the normal one). */
    @Test
    void everyDomainHasALine() throws Exception {
        for (var e : json("/data/jjkmod/jujutsu/domains.json").getAsJsonArray("domains")) {
            String id = e.getAsJsonObject().get("id").getAsString();
            String line = VoiceLines.domainLine(id, x -> true);
            assertTrue(VoiceLines.defaults().get(line).isPresent(), "no voice line " + line + " for " + id);
        }
        assertEquals("domain_expansion", VoiceLines.domainLine("jjkmod:unlimited_void", x -> false), "unrecorded falls back");
    }

    /** Imported recordings (if any) are all registered and present. */
    @Test
    void importedVoiceEntriesPointAtRealFiles() throws Exception {
        JsonObject sounds = json("/assets/jjkmod/sounds.json");
        for (String key : sounds.keySet()) {
            if (!key.startsWith("voice.")) continue;
            assertTrue(VoiceLines.defaults().get(key.substring(6)).isPresent(), "sounds.json has an unknown voice line " + key);
            for (var s : sounds.getAsJsonObject(key).getAsJsonArray("sounds")) {
                String name = s.getAsJsonObject().get("name").getAsString();
                String file = "/assets/jjkmod/sounds/" + name.substring(name.indexOf(':') + 1) + ".ogg";
                assertNotNull(VoiceLinesTest.class.getResource(file), "missing recording " + file);
            }
        }
    }

    @Test
    void rejectsBadScripts() {
        JsonObject bad = JsonParser.parseString("{\"lines\":[{\"id\":\"Bad Id\",\"speaker\":\"x\",\"text\":\"y\",\"when\":\"z\"}]}").getAsJsonObject();
        assertThrows(IllegalArgumentException.class, () -> VoiceLines.parse(bad));
        JsonObject dup = JsonParser.parseString("{\"lines\":[{\"id\":\"a\",\"speaker\":\"x\",\"text\":\"y\",\"when\":\"z\"},"
                + "{\"id\":\"a\",\"speaker\":\"x\",\"text\":\"y\",\"when\":\"z\"}]}").getAsJsonObject();
        assertThrows(IllegalArgumentException.class, () -> VoiceLines.parse(dup));
    }
}
