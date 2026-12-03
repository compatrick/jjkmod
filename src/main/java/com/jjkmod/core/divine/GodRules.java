package com.jjkmod.core.divine;

import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.technique.Technique;
import com.jjkmod.core.technique.TechniqueRoster;

import java.util.ArrayList;
import java.util.List;

/**
 * God of Jujutsu (spec 9). FINAL legitimate unlock: own all 36 other innates (Fox and all 3 Calamity included), learn
 * every universal technique, consume all 20 fingers. No mastery, no domain unlocks. Pure rules (tested without MC).
 */
public final class GodRules {
    private GodRules() {}

    public static final String GOD = "jjkmod:god_of_jujutsu";
    public static final int FINGERS = 20;
    public static final String DIVINE = "divine", MORTAL = "mortal";

    /** Progress toward the God of Jujutsu, for the progress screen and the unlock check. */
    public record Progress(int innatesOwned, int innatesTotal, List<String> missingInnates,
                           int techniquesLearned, int techniquesTotal, List<String> missingTechniques,
                           int fingers) {
        public boolean complete() {
            return innatesOwned >= innatesTotal && techniquesLearned >= techniquesTotal && fingers >= FINGERS;
        }
    }

    /**
     * Legitimate progress only (Creative test unlocks never count). "Every universal technique" means every technique
     * that can be learned; Domain Amplification joins the list when its rules exist (D-029, D-074).
     */
    public static Progress progress(ProgressionData d, InnateRoster innates, TechniqueRoster techniques) {
        return progress(d, innates, techniques, false);
    }

    /**
     * @param creative count Creative test unlocks too (user request: make God progress in Creative). That progress is
     *                 test state only: it is wiped on leaving Creative and never grants the legitimate God.
     */
    public static Progress progress(ProgressionData d, InnateRoster innates, TechniqueRoster techniques, boolean creative) {
        List<String> missingI = new ArrayList<>();
        int total = 0, owned = 0;
        for (Innate i : innates.all()) {
            if (i.id().equals(GOD)) continue;
            total++;
            if (d.owned.contains(i.id()) || (creative && d.creativeOwned.contains(i.id()))) owned++;
            else missingI.add(i.name());
        }
        List<String> missingT = new ArrayList<>();
        int tTotal = 0, learned = 0;
        for (Technique t : techniques.available()) {
            tTotal++;
            if (d.learned.contains(t.id()) || (creative && d.creativeLearned.contains(t.id()))) learned++;
            else missingT.add(t.name());
        }
        int fingers = creative ? Math.max(d.fingers, d.creativeFingers) : d.fingers;
        return new Progress(owned, total, missingI, learned, tTotal, missingT, Math.min(FINGERS, fingers));
    }

    /** Creative: completing the (test) requirements awakens a temporary Creative God. Returns true when it just did. */
    public static boolean checkCreativeUnlock(ProgressionData d, InnateRoster innates, TechniqueRoster techniques) {
        if (d.owned.contains(GOD) || d.creativeOwned.contains(GOD)) return false;
        if (!progress(d, innates, techniques, true).complete()) return false;
        d.creativeOwned.add(GOD);
        return true;
    }

    /** Grants the permanent legitimate unlock when the last requirement is met. Returns true when newly unlocked. */
    public static boolean checkUnlock(ProgressionData d, InnateRoster innates, TechniqueRoster techniques) {
        if (d.owned.contains(GOD)) return false;
        if (!progress(d, innates, techniques).complete()) return false;
        d.owned.add(GOD);
        return true;
    }

    // ------------------------------------------------------------------ 21st finger: Ascension

    public enum Ascension {
        /** Survival, legitimate God: "You have transcended mortality." */
        DIVINE,
        /** Creative: the same scene, no legitimate credit, stays Creative. */
        DIVINE_TEST,
        /** Hardcore: "You have surpassed my expectations. But even I cannot grant you another life." Never Creative. */
        MORTAL,
        /** Already ascended: buffs never repeat-stack (the scene replays). */
        ALREADY,
        /** Not God equipped, or fewer than 20 fingers: normal finger rules apply. */
        NONE
    }

    /**
     * A finger eaten while God of Jujutsu is equipped.
     *
     * @param legitGod   God is legitimately owned and equipped
     * @param fingers    fingers eaten so far in this mode (Creative counts its own)
     */
    public static Ascension onFinger(ProgressionData d, Mode mode, boolean godEquipped, boolean legitGod, int fingers) {
        if (!godEquipped || fingers < FINGERS) return Ascension.NONE;
        if (mode == Mode.CREATIVE) return Ascension.DIVINE_TEST;
        if (!legitGod) return Ascension.NONE;
        if (d.ascension != null) return Ascension.ALREADY;
        if (mode == Mode.HARDCORE) {
            d.ascension = MORTAL;
            return Ascension.MORTAL;
        }
        d.ascension = DIVINE;
        return Ascension.DIVINE;
    }

    public static boolean mortal(ProgressionData d) {
        return MORTAL.equals(d.ascension);
    }

    // ------------------------------------------------------------------ God stats (proposed, D-075)

    /**
     * @param hearts           total hearts while God is equipped
     * @param attackMultiplier melee damage multiplier
     * @param resistance       fraction of incoming damage removed
     * @param energyMultiplier multiplier on maximum cursed energy
     * @param fullFormSeconds  Full God transformation length (0 = unlimited)
     */
    public record Stats(int hearts, double attackMultiplier, double resistance, double energyMultiplier, int fullFormSeconds) {}

    /** Spec 9: Survival 40 hearts, 1.25x attack, finite 20,000 CE, no invincibility; Hardcore proposals; Mortal Ascension buffs. */
    public static Stats stats(Mode mode, boolean mortal) {
        return switch (mode) {
            case CREATIVE, SURVIVAL -> new Stats(40, 1.25, 0, 1.0, 0);
            case HARDCORE -> mortal ? new Stats(20, 1.15, 0.15, 1.5, 600) : new Stats(15, 1.0, 0, 1.0, 300);
        };
    }

    /** Hardcore Full God cooldown after it ends (early exit too; relogging doesn't reset it). */
    public static final int FULL_FORM_COOLDOWN_TICKS = 3 * 60 * 20;

    /** Per-domain cooldown after Mortal Ascension in Hardcore (5 min to 4 min). */
    public static final long MORTAL_DOMAIN_COOLDOWN_TICKS = 4 * 60 * 20;
}
