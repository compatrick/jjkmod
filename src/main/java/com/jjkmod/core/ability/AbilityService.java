package com.jjkmod.core.ability;

import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;

/**
 * Server-side rules for innate abilities. Identical for every input route (gesture, wheel/menu, V key).
 */
public final class AbilityService {
    public static final String GOD = "jjkmod:god_of_jujutsu";
    public static final String FOX = "jjkmod:fox_spirit";
    /** Hardcore: harder costs and timers, never smaller effects (spec 15). Proposed (D-037). */
    public static final double HARDCORE_COST = 1.25, HARDCORE_COOLDOWN = 1.5;
    /** Mimicry pays 1.5x the copied ability's cost. */
    public static final double COPY_MULTIPLIER = 1.5;

    private final AbilityRoster roster;
    private final Forms forms;
    private final InnateRoster innates;

    public AbilityService(AbilityRoster roster, Forms forms, InnateRoster innates) {
        this.roster = roster;
        this.forms = forms;
        this.innates = innates;
    }

    public AbilityRoster roster() { return roster; }
    public Forms forms() { return forms; }

    public enum Check { OK, UNKNOWN, NOT_ACTIVE, RESTRICTED, FORM_REQUIRED, FINGERS_REQUIRED, FORM_BLOCKS, COOLDOWN, NO_ENERGY, OVERLOADED }

    /** The equipped innate for the player's mode (Creative test equip wins in Creative). */
    public String equipped(ProgressionData d, boolean creative) {
        if (creative && d.creativeEquipped != null) return d.creativeEquipped;
        return d.equipped;
    }

    /** Whose abilities are live: the equipped innate, or for God of Jujutsu the channelled innate (nested wheel). */
    public String activeInnate(ProgressionData d, boolean creative) {
        String eq = equipped(d, creative);
        if (GOD.equals(eq)) return d.godChannel != null && !GOD.equals(d.godChannel) ? d.godChannel : null;
        return eq;
    }

    /**
     * Innates whose abilities are live. God of Jujutsu channels two: the dominant hand's (godChannel) and the off
     * hand's (godChannelOff). Which hand may make which one-handed sign is enforced by the client recognizer.
     */
    public java.util.Set<String> activeInnates(ProgressionData d, boolean creative) {
        java.util.Set<String> s = new java.util.LinkedHashSet<>();
        String main = activeInnate(d, creative);
        if (main != null) s.add(main);
        if (godEquipped(d, creative) && d.godChannelOff != null && !GOD.equals(d.godChannelOff)) s.add(d.godChannelOff);
        return s;
    }

    public boolean godEquipped(ProgressionData d, boolean creative) {
        return GOD.equals(equipped(d, creative));
    }

    /** Creative tests behave as if all 20 fingers were consumed. */
    public int fingers(ProgressionData d, boolean creative) {
        return creative ? 20 : d.fingers;
    }

    /** Why universal techniques are blocked right now, or null (Heavenly Restriction, or Fox form without God). */
    public static Check globalBlockStatic(ProgressionData d, boolean creative) {
        if (d.restricted) return Check.RESTRICTED; // Heavenly Restriction: zero cursed energy, no techniques
        String eq = creative && d.creativeEquipped != null ? d.creativeEquipped : d.equipped;
        if (d.form != null && Forms.defaults().get(d.form).map(Forms.Form::blocksOtherTechniques).orElse(false)
                && !GOD.equals(eq)) {
            return Check.FORM_BLOCKS;
        }
        return null;
    }

    public double cost(Ability a, CursedEnergy.Mode mode, double multiplier) {
        return switch (mode) {
            case CREATIVE -> 0;
            case HARDCORE -> a.cost() * multiplier * HARDCORE_COST;
            case SURVIVAL -> a.cost() * multiplier;
        };
    }

    public long cooldownTicks(Ability a, CursedEnergy.Mode mode) {
        return switch (mode) {
            case CREATIVE -> 0;
            case HARDCORE -> Math.round(a.cooldown() * 20 * HARDCORE_COOLDOWN);
            case SURVIVAL -> Math.round(a.cooldown() * 20);
        };
    }

    /**
     * @param practice inside training: free, no cooldown (still must be the active innate's ability)
     * @param viaCopy  cast through Copy's Mimicry: the ability may belong to any innate the player owns
     */
    public Check check(ProgressionData d, String abilityId, CursedEnergy.Mode mode, boolean practice, long now,
                       boolean viaCopy) {
        Ability a = roster.get(abilityId).orElse(null);
        if (a == null) return Check.UNKNOWN;
        boolean creative = mode == CursedEnergy.Mode.CREATIVE;
        if (d.restricted) return Check.RESTRICTED;
        // God's own abilities (Throne of Eternity) are live alongside whatever innate is being channelled.
        boolean live = viaCopy ? canStoreInCopy(d, a.id(), creative)
                : activeInnates(d, creative).contains(a.innate()) || (GOD.equals(a.innate()) && godEquipped(d, creative));
        if (!live) return Check.NOT_ACTIVE;
        // Fox form blocks every other technique unless God of Jujutsu is equipped (spec 8).
        if (d.form != null && forms.get(d.form).map(Forms.Form::blocksOtherTechniques).orElse(false)
                && !a.innate().equals(FOX) && !godEquipped(d, creative)) {
            return Check.FORM_BLOCKS;
        }
        // Overload (spec 5): forced normal Sukuna, no manual transform or untransform until it expires.
        if (a.isTransform() && d.overloadUntil > now) return Check.OVERLOADED;
        if (!a.requiresForms().isEmpty() && (d.form == null || !a.requiresForms().contains(d.form))) return Check.FORM_REQUIRED;
        int fingers = fingers(d, creative);
        if (a.minFingers() > fingers) return Check.FINGERS_REQUIRED;
        String target = a.transformForm();
        if (target != null && !target.equals(d.form)
                && forms.get(target).map(f -> f.minFingers() > fingers).orElse(false)) {
            return Check.FINGERS_REQUIRED;
        }
        if (practice || creative) return Check.OK;
        Long ready = d.cooldowns.get(a.id());
        if (ready != null && ready > now) return Check.COOLDOWN;
        if (d.energy + 1e-9 < cost(a, mode, viaCopy ? COPY_MULTIPLIER : 1.0)) return Check.NO_ENERGY;
        return Check.OK;
    }

    /** Pays and starts the cooldown (no-op in practice or Creative). */
    public void commit(ProgressionData d, String abilityId, CursedEnergy.Mode mode, boolean practice, long now,
                       double max, double costMultiplier) {
        if (practice || mode == CursedEnergy.Mode.CREATIVE) return;
        Ability a = roster.get(abilityId).orElseThrow();
        if (!CursedEnergy.trySpend(d, cost(a, mode, costMultiplier), max, mode)) throw new IllegalStateException("no energy");
        long cd = cooldownTicks(a, mode);
        if (cd > 0) d.cooldowns.put(a.id(), now + cd);
    }

    /** Owned legitimately, or as a Creative test unlock while in Creative. God owns every innate. */
    public boolean ownsInnate(ProgressionData d, String innate, boolean creative) {
        if (godEquipped(d, creative)) return true;
        return d.owned.contains(innate) || (creative && d.creativeOwned.contains(innate));
    }

    /** Copy's Mimicry slot may hold abilities of innates the player owns (no progression bypass). */
    public boolean canStoreInCopy(ProgressionData d, String abilityId, boolean creative) {
        Ability a = roster.get(abilityId).orElse(null);
        if (a == null || a.innate().equals("jjkmod:copy") || a.isTransform()) return false;
        if (a.effects().stream().anyMatch(ef -> ef.type().equals("domain"))) return false; // domains can't be copied (proposed)
        return ownsInnate(d, a.innate(), creative) && innates.get(a.innate()).isPresent();
    }
}
