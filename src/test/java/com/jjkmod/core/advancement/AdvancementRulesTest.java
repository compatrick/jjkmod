package com.jjkmod.core.advancement;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jjkmod.core.spin.ProgressionData;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AdvancementRulesTest {

    static JsonObject json(String path) throws Exception {
        try (InputStream in = AdvancementRulesTest.class.getResourceAsStream(path)) {
            assertNotNull(in, "missing " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    /** Spec 19's suggested advancements, all present. */
    @Test
    void everySpecAdvancementExists() {
        for (String id : List.of("awakening", "getting_lucky", "patience_pays_off", "natural_talent", "black_flash", "domain_master",
                "the_vessel", "not_today", "cursed_trinity", "king_of_curses", "four_eyes_four_arms", "too_much_power",
                "testing_his_patience", "against_all_odds", "throughout_heaven_and_earth", "two_hundred_percent",
                "the_sorcerer_killer_falls", "the_art_of_defense", "creators_signature", "the_collector", "you_have_awakened_me",
                "you_have_transcended_mortality", "a_god_among_mortals", "a_new_beginning", "beyond_mortality")) {
            assertTrue(AdvancementRules.ALL.containsKey(id), "missing " + id);
        }
    }

    /** Every rule has a datapack file matching it (parent, frame, secret, trigger) and translated text. */
    @Test
    void filesMatchTheRules() throws Exception {
        JsonObject lang = json("/assets/jjkmod/lang/en_us.json");
        for (AdvancementRules.Adv a : AdvancementRules.ALL.values()) {
            JsonObject f = json("/data/jjkmod/advancement/jujutsu/" + a.id() + ".json");
            if (a.parent() == null) assertFalse(f.has("parent"), a.id());
            else assertEquals("jjkmod:jujutsu/" + a.parent(), f.get("parent").getAsString(), a.id());
            if (a.parent() != null) assertTrue(AdvancementRules.ALL.containsKey(a.parent()), "unknown parent of " + a.id());
            JsonObject display = f.getAsJsonObject("display");
            assertEquals(a.frame().name().toLowerCase(), display.get("frame").getAsString(), a.id());
            assertEquals(a.secret(), display.has("hidden") && display.get("hidden").getAsBoolean(), a.id() + " secret flag");
            assertEquals(a.icon(), display.getAsJsonObject("icon").get("id").getAsString(), a.id());
            JsonObject crit = f.getAsJsonObject("criteria").getAsJsonObject("event");
            assertEquals("jjkmod:event", crit.get("trigger").getAsString());
            assertEquals(a.id(), crit.getAsJsonObject("conditions").get("event").getAsString());
            assertTrue(lang.has("advancements.jjkmod." + a.id() + ".title"), "no title for " + a.id());
            assertTrue(lang.has("advancements.jjkmod." + a.id() + ".description"), "no description for " + a.id());
        }
    }

    @Test
    void godAndHardcoreAreSecrets() {
        for (String id : List.of("you_have_awakened_me", "a_god_among_mortals", "you_have_transcended_mortality", "a_new_beginning", "beyond_mortality")) {
            assertTrue(AdvancementRules.ALL.get(id).secret(), id + " should be hidden until earned");
        }
        assertFalse(AdvancementRules.ALL.get("awakening").secret());
    }

    static final List<String> ROSTER = List.of("jjkmod:limitless", "jjkmod:shrine", AdvancementRules.FOX, AdvancementRules.VESSEL,
            AdvancementRules.HONORED_ONE, AdvancementRules.GOD);

    @Test
    void stateAdvancementsFollowEarnedProgressOnly() {
        ProgressionData d = new ProgressionData();
        assertTrue(AdvancementRules.earnedFromState(d, ROSTER, 0).isEmpty(), "nothing before the first innate");
        // Creative progress never counts.
        d.creativeOwned.addAll(ROSTER);
        d.creativeFingers = 20;
        assertTrue(AdvancementRules.earnedFromState(d, ROSTER, 0).isEmpty(), "Creative progress qualified");
        d.owned.add("jjkmod:limitless");
        assertEquals(List.of("awakening"), AdvancementRules.earnedFromState(d, ROSTER, 0));
        d.owned.add(AdvancementRules.VESSEL);
        List<String> v = AdvancementRules.earnedFromState(d, ROSTER, 2);
        assertTrue(v.contains("the_vessel") && !v.contains("cursed_trinity"));
        assertTrue(AdvancementRules.earnedFromState(d, ROSTER, 3).contains("cursed_trinity"));
        assertTrue(AdvancementRules.earnedFromState(d, ROSTER, 20).contains("king_of_curses"));
        d.owned.addAll(List.of("jjkmod:shrine", AdvancementRules.FOX, AdvancementRules.HONORED_ONE));
        List<String> all = AdvancementRules.earnedFromState(d, ROSTER, 20);
        assertTrue(all.containsAll(List.of("creators_signature", "the_collector", "throughout_heaven_and_earth")), all.toString());
        assertFalse(all.contains("you_have_awakened_me"), "The Collector doesn't need God, but God itself is separate");
        d.owned.add(AdvancementRules.GOD);
        d.ascension = "mortal";
        all = AdvancementRules.earnedFromState(d, ROSTER, 20);
        assertTrue(all.contains("you_have_awakened_me") && all.contains("beyond_mortality") && !all.contains("you_have_transcended_mortality"));
    }

    @Test
    void stateAdvancementsAreAllStateKind() {
        ProgressionData d = new ProgressionData();
        d.owned.addAll(ROSTER);
        d.ascension = "divine";
        List<String> wrong = new ArrayList<>();
        for (String id : AdvancementRules.earnedFromState(d, ROSTER, 20)) {
            if (AdvancementRules.ALL.get(id).kind() != AdvancementRules.Kind.STATE) wrong.add(id);
        }
        assertTrue(wrong.isEmpty(), "moment advancements awarded from state: " + wrong);
    }

    @Test
    void formsAwardTheirMoments() {
        assertEquals("four_eyes_four_arms", AdvancementRules.forForm("heian"));
        assertEquals("a_god_among_mortals", AdvancementRules.forForm("god"));
        assertNull(AdvancementRules.forForm("fox"));
        assertNull(AdvancementRules.forForm(""));
    }
}
