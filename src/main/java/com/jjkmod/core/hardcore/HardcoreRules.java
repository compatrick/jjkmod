package com.jjkmod.core.hardcore;

import com.jjkmod.core.divine.GodRules;
import com.jjkmod.core.spin.ProgressionData;

import java.util.List;

/**
 * Secret Hardcore progression (spec 16). Hardcore stays hidden until a valid Ender Dragon win: God of Jujutsu
 * legitimately obtained (so every innate, all 20 fingers and the universal techniques) and equipped, the Dragon
 * defeated in ordinary Survival, with no Creative bypass and no admin-granted qualifying progress.
 */
public final class HardcoreRules {
    private HardcoreRules() {}

    public enum Verdict {
        /** Show the qualifying ending and offer the unlock. */
        QUALIFIED,
        /** Not legitimately God yet: show the "we shall wait" ending (no mention of Hardcore). */
        NOT_GOD,
        /** God owned but not equipped for the fight. */
        NOT_EQUIPPED,
        /** Creative / spectator at the time of the kill. */
        NOT_SURVIVAL,
        /** Already in a Hardcore world: nothing to unlock. */
        HARDCORE_WORLD,
        /** Admin commands granted qualifying progress (e.g. a guaranteed spin): never qualifies. */
        ADMIN_ASSISTED,
        /** Already eligible. */
        ALREADY
    }

    /**
     * @param survival      the player is in Survival (or Adventure), not Creative or Spectator
     * @param hardcoreWorld the fight happened in a Hardcore world
     * @param eligible      the player already unlocked Hardcore
     */
    public static Verdict judge(ProgressionData d, boolean survival, boolean hardcoreWorld, boolean eligible) {
        if (eligible) return Verdict.ALREADY;
        if (hardcoreWorld) return Verdict.HARDCORE_WORLD;
        if (!d.owned.contains(GodRules.GOD)) return Verdict.NOT_GOD; // legitimate ownership only (never creativeOwned)
        if (d.adminAssisted) return Verdict.ADMIN_ASSISTED;
        if (!GodRules.GOD.equals(d.equipped)) return Verdict.NOT_EQUIPPED;
        if (!survival) return Verdict.NOT_SURVIVAL;
        return Verdict.QUALIFIED;
    }

    /** Lines alternate between the two voices (cyan, green), starting with cyan. Exact spec text. */
    public static final List<String> WAITING = List.of(
            "Wow. The player did really well.",
            "They have overcome everything we placed before them.",
            "Do you think they are ready for our next challenge?",
            "Yes. I think they're ready.",
            "Well... I don't know. I think they need to become the God.",
            "The God of Jujutsu?",
            "Yes. They still have much to discover.",
            "Very well. We shall wait.");

    public static final List<String> QUALIFYING = List.of(
            "Wow. The player did really well.",
            "They have overcome everything we placed before them.",
            "Do you think they are ready for our next challenge?",
            "Yes. I think they're ready.",
            "They have even awakened the God of Jujutsu.",
            "Then let us give them something greater.",
            "Something even a god should fear.",
            "Will they survive?",
            "Only time will tell.");

    public static final String UNLOCKED = "HARDCORE UNLOCKED";
    public static final String TAGLINE = "Even gods have only one life.";
    public static final String ACCEPT = "All right. I will unlock it.";
}
