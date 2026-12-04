package com.jjkmod.core.advancement;

import com.jjkmod.core.spin.ProgressionData;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Jujutsu VR advancement tab (spec 19). Each advancement is completed by one custom trigger event of the same name.
 * Two kinds:
 * <ul>
 *   <li><b>State</b> advancements follow from the player's EARNED profile (owned innates, fingers eaten, ascension...).
 *   Creative progress lives in separate fields, so Creative can never qualify, and players who already had the
 *   progress before advancements existed get them on their next login.</li>
 *   <li><b>Moment</b> advancements fire when something happens (Black Flash, a domain, beating Toji...), and never in
 *   Creative mode (spec 19: "Creative tests may display animations but not qualify").</li>
 * </ul>
 * Secret advancements are hidden until earned.
 */
public final class AdvancementRules {
    private AdvancementRules() {}

    public static final String GOD = "jjkmod:god_of_jujutsu";
    public static final String FOX = "jjkmod:fox_spirit";
    public static final String HONORED_ONE = "jjkmod:the_honored_one";
    public static final String VESSEL = "jjkmod:sukunas_vessel";

    public enum Kind { STATE, MOMENT }

    public enum Frame { TASK, GOAL, CHALLENGE }

    /** One advancement: event id (also the file name), parent, kind, frame, secret, icon item. */
    public record Adv(String id, String parent, Kind kind, Frame frame, boolean secret, String icon) {}

    public static final Map<String, Adv> ALL = new LinkedHashMap<>();

    private static void add(String id, String parent, Kind kind, Frame frame, boolean secret, String icon) {
        ALL.put(id, new Adv(id, parent, kind, frame, secret, icon));
    }

    static {
        add("root", null, Kind.MOMENT, Frame.TASK, false, "jjkmod:divine_token");
        // Collection
        add("awakening", "root", Kind.STATE, Frame.TASK, false, "minecraft:ender_eye");
        add("getting_lucky", "awakening", Kind.MOMENT, Frame.GOAL, false, "minecraft:amethyst_shard");
        add("patience_pays_off", "awakening", Kind.MOMENT, Frame.GOAL, false, "minecraft:clock");
        add("creators_signature", "awakening", Kind.STATE, Frame.GOAL, false, "jjkmod:fox_charm");
        add("the_collector", "awakening", Kind.STATE, Frame.CHALLENGE, false, "minecraft:bookshelf");
        // Skills
        add("natural_talent", "awakening", Kind.MOMENT, Frame.TASK, false, "minecraft:white_banner");
        add("black_flash", "natural_talent", Kind.MOMENT, Frame.GOAL, false, "minecraft:ink_sac");
        add("domain_master", "natural_talent", Kind.MOMENT, Frame.GOAL, false, "minecraft:end_crystal");
        add("the_art_of_defense", "domain_master", Kind.MOMENT, Frame.GOAL, false, "minecraft:shield");
        // Vessel
        add("the_vessel", "awakening", Kind.STATE, Frame.TASK, false, "jjkmod:sukuna_finger");
        add("not_today", "the_vessel", Kind.MOMENT, Frame.TASK, false, "minecraft:rotten_flesh");
        add("cursed_trinity", "the_vessel", Kind.STATE, Frame.GOAL, false, "jjkmod:sukuna_finger");
        add("king_of_curses", "cursed_trinity", Kind.STATE, Frame.CHALLENGE, false, "minecraft:wither_skeleton_skull");
        add("four_eyes_four_arms", "king_of_curses", Kind.MOMENT, Frame.CHALLENGE, true, "minecraft:spider_eye");
        add("too_much_power", "the_vessel", Kind.MOMENT, Frame.GOAL, true, "minecraft:tnt");
        // Bosses
        add("the_sorcerer_killer_falls", "root", Kind.MOMENT, Frame.CHALLENGE, false, "jjkmod:inverted_spear_of_heaven");
        add("throughout_heaven_and_earth", "the_sorcerer_killer_falls", Kind.STATE, Frame.CHALLENGE, false, "minecraft:light_blue_dye");
        add("two_hundred_percent", "throughout_heaven_and_earth", Kind.MOMENT, Frame.CHALLENGE, false, "minecraft:purple_dye");
        add("testing_his_patience", "root", Kind.MOMENT, Frame.GOAL, false, "jjkmod:ritual_wheel");
        add("against_all_odds", "testing_his_patience", Kind.MOMENT, Frame.CHALLENGE, false, "minecraft:netherite_sword");
        // God and Hardcore (secrets)
        add("you_have_awakened_me", "the_collector", Kind.STATE, Frame.CHALLENGE, true, "jjkmod:divine_token");
        add("a_god_among_mortals", "you_have_awakened_me", Kind.MOMENT, Frame.CHALLENGE, true, "jjkmod:divine_sword");
        add("you_have_transcended_mortality", "you_have_awakened_me", Kind.STATE, Frame.CHALLENGE, true, "minecraft:nether_star");
        add("a_new_beginning", "you_have_awakened_me", Kind.MOMENT, Frame.CHALLENGE, true, "minecraft:dragon_head");
        add("beyond_mortality", "a_new_beginning", Kind.STATE, Frame.CHALLENGE, true, "minecraft:totem_of_undying");
    }

    /**
     * State advancements this EARNED profile qualifies for. {@code allInnates} is every innate id in the roster;
     * {@code fingersEaten} is the earned finger count (Creative fingers are separate and never passed here).
     */
    public static List<String> earnedFromState(ProgressionData d, Collection<String> allInnates, int fingersEaten) {
        List<String> out = new ArrayList<>();
        if (d.owned.isEmpty()) return out;
        out.add("awakening");
        if (d.owned.contains(FOX)) out.add("creators_signature");
        boolean collector = !allInnates.isEmpty();
        for (String id : allInnates) if (!GOD.equals(id) && !d.owned.contains(id)) { collector = false; break; }
        if (collector) out.add("the_collector");
        if (d.owned.contains(VESSEL)) out.add("the_vessel");
        if (d.owned.contains(VESSEL) && fingersEaten >= 3) out.add("cursed_trinity");
        if (d.owned.contains(VESSEL) && fingersEaten >= 20) out.add("king_of_curses");
        if (d.owned.contains(HONORED_ONE)) out.add("throughout_heaven_and_earth");
        if (d.owned.contains(GOD)) out.add("you_have_awakened_me");
        if ("divine".equals(d.ascension)) out.add("you_have_transcended_mortality");
        if ("mortal".equals(d.ascension)) out.add("beyond_mortality");
        return out;
    }

    /** Moment advancements a form change awards (outside Creative). */
    public static String forForm(String form) {
        if ("heian".equals(form)) return "four_eyes_four_arms";
        if ("god".equals(form)) return "a_god_among_mortals";
        return null;
    }
}
