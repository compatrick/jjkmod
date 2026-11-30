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

    /** Unlimited free spin (spec section 3). Creative spins only affect creative test state. */
    public SpinOutcome spin(ProgressionData d, boolean creative, Rng rng) {
        if (creative) {
            int before = d.creativePity;
            Spinner.Roll roll = spinner.roll(before, d.pityTarget, rng);
            d.creativePity = roll.grade() == Grade.SPECIAL ? 0 : before + 1;
            d.creativeSpins++;
            boolean isNew = !d.owned.contains(roll.innate().id()) && d.creativeOwned.add(roll.innate().id());
            return new SpinOutcome(roll, isNew, true, before, d.creativePity);
        }
        int before = d.pity;
        Spinner.Roll roll = spinner.roll(before, d.pityTarget, rng);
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
            if (innate.get().grade() == Grade.DIVINE) return EquipResult.NOT_ALLOWED_YET;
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

    /** Leaving Creative clears temporary test equips and restores the legitimate state. */
    public void onLeaveCreative(ProgressionData d) {
        d.creativeEquipped = null;
        d.energy = Math.min(d.energy, maxEnergy(d, false));
    }

    public double maxEnergy(ProgressionData d, boolean creative) {
        return CursedEnergy.maxCapacity(effectiveInnate(d, creative).map(Innate::grade).orElse(null), d.earnedCapacity);
    }
}
