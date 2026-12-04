package com.jjkmod.core.spin;

import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.innate.Grade;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;

import java.util.Optional;

/**
 * Applies spins, equips and target selection to {@link ProgressionData}. Server-side only: the client merely asks.
 */
public final class ProgressionService {
    private final InnateRoster roster;
    private final Spinner spinner;

    public ProgressionService(InnateRoster roster, SpinConfig config) {
        this.roster = roster;
        this.spinner = new Spinner(roster, config);
    }

    public InnateRoster roster() { return roster; }
    public Spinner spinner() { return spinner; }

    /**
     * @param isNew      first time this innate was obtained in this provenance (legit or creative)
     * @param pityBefore pity count before the spin
     * @param pityAfter  pity count after the spin
     */
    public record SpinOutcome(Spinner.Roll roll, boolean isNew, boolean creative, int pityBefore, int pityAfter) {
        public Innate innate() { return roll.innate(); }
    }

    public enum GuaranteeResult { OK, UNKNOWN, NOT_SPINNABLE }

    /**
     * Admin override: the player's next spin (in whichever mode they spin) lands on {@code id}. One use, then normal
     * odds resume. Only spinnable innates: Calamity/Divine/challenge innates keep their own unlock routes.
     */
    public GuaranteeResult guaranteeNextSpin(ProgressionData d, String id) {
        Optional<Innate> i = roster.get(id);
        if (i.isEmpty()) return GuaranteeResult.UNKNOWN;
        if (!i.get().spinnable()) return GuaranteeResult.NOT_SPINNABLE;
        d.guaranteedSpin = id;
        return GuaranteeResult.OK;
    }

    private boolean rollingCreative;

    /** The roll for the next spin: the pending guarantee (consumed) or a normal random roll. */
    private Spinner.Roll nextRoll(ProgressionData d, int pity, Rng rng) {
        Innate forced = roster.get(d.guaranteedSpin).filter(Innate::spinnable).orElse(null);
        d.guaranteedSpin = null;
        if (forced != null) {
            // An admin-chosen result is not earned: the profile can no longer qualify for Hardcore (spec 16).
            if (!rollingCreative) d.adminAssisted = true;
            return new Spinner.Roll(forced, pity + 1, false, false);
        }
        return spinner.roll(pity, d.pityTarget, rng);
    }

    /** Unlimited free spin (spec section 3). Creative spins only affect creative test state. */
    public SpinOutcome spin(ProgressionData d, boolean creative, Rng rng) {
        rollingCreative = creative;
        if (creative) {
            int before = d.creativePity;
            Spinner.Roll roll = nextRoll(d, before, rng);
            d.creativePity = roll.grade() == Grade.SPECIAL ? 0 : before + 1;
            d.creativeSpins++;
            boolean isNew = !d.owned.contains(roll.innate().id()) && d.creativeOwned.add(roll.innate().id());
            return new SpinOutcome(roll, isNew, true, before, d.creativePity);
        }
        int before = d.pity;
        Spinner.Roll roll = nextRoll(d, before, rng);
        d.pity = roll.grade() == Grade.SPECIAL ? 0 : before + 1;
        d.spins++;
        String id = roll.innate().id();
        boolean isNew = d.owned.add(id);
        if (!isNew) d.duplicates.merge(id, 1, Integer::sum);
        if (d.equipped == null) {
            // First unlock: equip it so the player immediately has an innate (and cursed energy).
            d.equipped = id;
        }
        return new SpinOutcome(roll, isNew, false, before, d.pity);
    }

    public enum EquipResult { OK, NOT_OWNED, UNKNOWN, NOT_ALLOWED_YET }

    /**
     * Legit: only owned innates. Creative: any roster innate except God of Jujutsu, whose Creative awakening rules
     * arrive in Phase 7. Equipping never refills cursed energy (spec section 13).
     */
    public EquipResult equip(ProgressionData d, String id, boolean creative) {
        Optional<Innate> innate = roster.get(id);
        if (innate.isEmpty()) return EquipResult.UNKNOWN;
        if (creative) {
            // God of Jujutsu must be awakened first (spec 9: "spin once or use Divine Token").
            if (innate.get().grade() == Grade.DIVINE && !d.creativeOwned.contains(id) && !d.owned.contains(id)) {
                return EquipResult.NOT_ALLOWED_YET;
            }
            d.creativeEquipped = id;
            return EquipResult.OK;
        }
        if (!d.owned.contains(id)) return EquipResult.NOT_OWNED;
        d.equipped = id;
        d.energy = Math.min(d.energy, maxEnergy(d, false));
        return EquipResult.OK;
    }

    /** Target must be a spinnable Special Grade; null clears it. */
    public boolean setTarget(ProgressionData d, String id) {
        if (id == null) {
            d.pityTarget = null;
            return true;
        }
        Optional<Innate> i = roster.get(id);
        if (i.isEmpty() || i.get().grade() != Grade.SPECIAL || !i.get().spinnable()) return false;
        d.pityTarget = id;
        return true;
    }

    /** The innate actually in effect for the player's current mode. */
    public Optional<Innate> effectiveInnate(ProgressionData d, boolean creative) {
        if (creative && d.creativeEquipped != null) return roster.get(d.creativeEquipped);
        return roster.get(d.equipped);
    }

    /** Innates with a Creative "Awaken" button (requested by the creator; God per spec 9, Fox "Creative available"). */
    public static final java.util.Set<String> CREATIVE_AWAKENABLE = java.util.Set.of("jjkmod:god_of_jujutsu", "jjkmod:fox_spirit");
    public static final String GOD = "jjkmod:god_of_jujutsu";

    /**
     * Creative-only awakening of God of Jujutsu or Fox Spirit: a temporary test unlock and equip. Never touches
     * legitimate progression. Returns false if not allowed.
     */
    public boolean creativeAwaken(ProgressionData d, String id, boolean creative) {
        if (!creative || !CREATIVE_AWAKENABLE.contains(id) || roster.get(id).isEmpty()) return false;
        if (!d.owned.contains(id)) d.creativeOwned.add(id);
        d.creativeEquipped = id;
        return true;
    }

    public enum RestrictionUnlock { UNLOCKED, ALREADY_UNLOCKED, NOT_NEEDED_IN_CREATIVE }

    /**
     * Using the Heavenly Restriction scroll (creator decision, D-043): permanently unlocks the trait. Creative players
     * already have it for testing, so the scroll isn't used up there.
     */
    public RestrictionUnlock unlockRestriction(ProgressionData d, boolean creative) {
        if (d.restrictionUnlocked) return RestrictionUnlock.ALREADY_UNLOCKED;
        if (creative) return RestrictionUnlock.NOT_NEEDED_IN_CREATIVE;
        d.restrictionUnlocked = true;
        return RestrictionUnlock.UNLOCKED;
    }

    /** Heavenly Restriction can be entered when unlocked (or in Creative); leaving it is always allowed. */
    public boolean canSwitchRestriction(ProgressionData d, boolean creative) {
        return d.restricted || d.restrictionUnlocked || creative;
    }

    /** What leaving Creative revoked. */
    public record LeaveResult(boolean divineRevoked) {}

    /**
     * Leaving Creative clears temporary test equips, divine access, test-only forms and channels, and restores the
     * legitimate state. A temporary God awakening must be repeated on re-entering Creative (spec 9).
     */
    public LeaveResult onLeaveCreative(ProgressionData d) {
        boolean divine = GOD.equals(d.creativeEquipped) && !d.owned.contains(GOD);
        // All Creative test progress is lost on leaving Creative (user request): unlocks, techniques, fingers, pity.
        d.creativeOwned.clear();
        d.creativeLearned.clear();
        d.creativeFingers = 0;
        d.creativePity = 0;
        d.creativeEquipped = null;
        com.jjkmod.core.vow.VowRules.onLeaveCreative(d);
        if (!GOD.equals(d.equipped)) {
            d.godChannel = null;
            d.godChannelOff = null;
        }
        if (d.form != null) {
            String formInnate = com.jjkmod.core.ability.Forms.defaults().get(d.form).map(f -> f.innate()).orElse(null);
            if (formInnate == null || !(formInnate.equals(d.equipped) || GOD.equals(d.equipped))) d.form = null;
        }
        d.energy = Math.min(d.energy, maxEnergy(d, false));
        return new LeaveResult(divine);
    }

    public double maxEnergy(ProgressionData d, boolean creative) {
        double base = CursedEnergy.maxCapacity(effectiveInnate(d, creative).map(Innate::grade).orElse(null), d.earnedCapacity);
        boolean god = GOD.equals(creative && d.creativeEquipped != null ? d.creativeEquipped : d.equipped);
        base *= com.jjkmod.core.vow.VowRules.capacityFactor(d, creative); // Binding Vow "Energy Sacrifice"
        return god && com.jjkmod.core.divine.GodRules.mortal(d) ? base * com.jjkmod.core.divine.GodRules.stats(
                CursedEnergy.Mode.HARDCORE, true).energyMultiplier() : base;
    }
}
