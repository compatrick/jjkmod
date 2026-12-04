package com.jjkmod.core.spin;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Server-authoritative per-player progression (spec sections 3, 13, 20). Plain fields so it serializes through
 * {@link ProgressionJson}; the schema is versioned and migrated on load.
 *
 * <p><b>Provenance:</b> legitimate progress ({@link #owned}, {@link #equipped}, {@link #pity}) is kept strictly
 * separate from Creative test state ({@code creative*} fields). Creative spins and equips never touch legitimate
 * fields ("no creative contamination", Phase 2 exit test).
 */
public final class ProgressionData {
    /** v1: Phase 2 collection/energy. v2: universal techniques. v3: abilities, forms, restriction, God channel.
     *  v4: Heavenly Restriction unlocked by its scroll. v5: Sukuna's Vessel timers.
     *  v6: Mahoraga ritual and missions. v7: admin-guaranteed next spin.
     *  v8: Creative test finger count. v9: God Ascension.
     *  v10: Hardcore offer and admin-assisted flag. v11: God's second (off-hand) channel. */
    public static final int SCHEMA_VERSION = 12;

    public int schemaVersion = SCHEMA_VERSION;

    // ---- legitimate collection
    /** Legitimately unlocked innates, in unlock order. Never shrinks through spinning. */
    public Set<String> owned = new LinkedHashSet<>();
    public String equipped;
    /** Unsuccessful legitimate spins since the last Special Grade. */
    public int pity;
    /** Preferred Special Grade for the weighted hard-pity roll. */
    public String pityTarget;
    public long spins;
    /** Duplicate counts per innate, recorded for a future duplicate-reward system (no reward yet, D-022). */
    public Map<String, Integer> duplicates = new LinkedHashMap<>();

    // ---- creative test state (never counts as progression)
    public Set<String> creativeOwned = new LinkedHashSet<>();
    public String creativeEquipped;
    public int creativePity;
    public long creativeSpins;

    // ---- cursed energy
    /** Permanently earned capacity on top of the equipped innate's base (preserved across innate switching). */
    public double earnedCapacity;
    /** Current cursed energy. */
    public double energy;

    // ---- universal techniques (v2)
    /** Legitimately learned universal techniques (via scroll training). Permanent. */
    public Set<String> learned = new LinkedHashSet<>();
    /** Techniques "learned" while in Creative: test only, never progression. */
    public Set<String> creativeLearned = new LinkedHashSet<>();
    /** Technique id -> server game tick when it is ready again. Survives innate switching, relogging and training. */
    public Map<String, Long> cooldowns = new LinkedHashMap<>();
    /** Techniques whose one-time first-training capacity reward was already granted (anti-farming). */
    public Set<String> trainingRewarded = new LinkedHashSet<>();

    // ---- innate abilities, forms and traits (v3). Ability cooldowns share the cooldowns map (ability ids).
    /** Heavenly Restriction mode active (switchable trait, spec 14). */
    public boolean restricted;
    /** Heavenly Restriction legitimately unlocked (by using its scroll, D-043). Permanent. */
    public boolean restrictionUnlocked;
    /** Game tick when Heavenly Restriction may be switched again. */
    public long restrictionReadyAt;
    /** Active transformation form id, or null. Persisted so relogging can't clear it. */
    public String form;
    /** Game tick the form started (for timed forms). */
    public long formSince;
    /** Innate a God of Jujutsu is channelling (nested wheel, spec 2). */
    public String godChannel;
    /** Sukuna's fingers consumed (Phase 5 adds the items; Creative tests behave as if all 20 were consumed). */
    public int fingers;
    /** Copy technique's stored ability id. */
    public String copySlot;

    // ---- Sukuna's Vessel (v5). Persisted so relogging can't escape a countdown or an overload (spec 5).
    /** Game tick when a pending finger rejection kills, or 0. */
    public long rejectionUntil;
    /** Game tick before which a first consumption can't be retried (after an extraction). */
    public long vesselRetryAt;
    /** Game tick until which overload forces normal Sukuna. */
    public long overloadUntil;

    // ---- Phase 5b/5c (v6)
    /** Mahoraga rejections counted toward hostility (patience meter). */
    public int mahoragaRejections;
    /** Game tick before which the Choosing Ritual can't be repeated. */
    public long mahoragaRetryAt;
    /** Game tick of the last legitimate ritual (patience regeneration). */
    public long mahoragaLastRitual;
    /** Bonus percent for the next ritual (after defeating an angry Mahoraga). */
    public int mahoragaBonus;
    /** Active mission, or null. */
    public com.jjkmod.core.mission.Missions.State mission;
    /** Mission grade id -> game tick when that grade can be taken again. */
    public Map<String, Long> missionReadyAt = new LinkedHashMap<>();
    public int missionsCompleted;

    // ---- v7
    /** Admin-set innate the next spin will land on (one use; audited by /jujutsu spinner guarantee). Null = random. */
    public String guaranteedSpin;

    // ---- v8
    /** Sukuna's fingers eaten in Creative (test state only; overload starts past 20, like Survival). */
    public int creativeFingers;

    // ---- v9
    /** 21st-finger Ascension as God: "divine" (Survival) or "mortal" (Hardcore). Never stacks. Null = none. */
    public String ascension;

    // ---- v10 (Phase 8)
    /** An admin command granted progress (e.g. a guaranteed spin): this profile can never qualify for Hardcore. */
    public boolean adminAssisted;
    /** A qualifying Dragon win is waiting for the player to accept the Hardcore unlock. */
    public boolean hardcoreOffer;

    // ---- v11
    /** God of Jujutsu's second channel: the innate whose one-handed signs the off hand makes (godChannel = dominant). */
    public String godChannelOff;

    // v12: Binding Vows (spec 18)
    /** Vows learned from scrolls (earned). */
    public Set<String> vowsKnown = new LinkedHashSet<>();
    /** Vows currently sworn (earned). */
    public Set<String> vows = new LinkedHashSet<>();
    /** Game tick each earned vow was sworn (for the minimum hold before breaking). */
    public Map<String, Long> vowSince = new LinkedHashMap<>();
    /** After breaking a vow, no vow may be sworn until this tick. */
    public long vowLockUntil;
    /** Vows sworn in Creative (tests only; cleared on leaving Creative). */
    public Set<String> creativeVows = new LinkedHashSet<>();

    public ProgressionData copy() {
        ProgressionData c = new ProgressionData();
        c.schemaVersion = schemaVersion;
        c.owned = new LinkedHashSet<>(owned);
        c.equipped = equipped;
        c.pity = pity;
        c.pityTarget = pityTarget;
        c.spins = spins;
        c.duplicates = new LinkedHashMap<>(duplicates);
        c.creativeOwned = new LinkedHashSet<>(creativeOwned);
        c.creativeEquipped = creativeEquipped;
        c.creativePity = creativePity;
        c.creativeSpins = creativeSpins;
        c.earnedCapacity = earnedCapacity;
        c.energy = energy;
        c.learned = new LinkedHashSet<>(learned);
        c.creativeLearned = new LinkedHashSet<>(creativeLearned);
        c.cooldowns = new LinkedHashMap<>(cooldowns);
        c.trainingRewarded = new LinkedHashSet<>(trainingRewarded);
        c.restricted = restricted;
        c.restrictionUnlocked = restrictionUnlocked;
        c.restrictionReadyAt = restrictionReadyAt;
        c.form = form;
        c.formSince = formSince;
        c.godChannel = godChannel;
        c.fingers = fingers;
        c.copySlot = copySlot;
        c.rejectionUntil = rejectionUntil;
        c.vesselRetryAt = vesselRetryAt;
        c.overloadUntil = overloadUntil;
        c.mahoragaRejections = mahoragaRejections;
        c.mahoragaRetryAt = mahoragaRetryAt;
        c.mahoragaLastRitual = mahoragaLastRitual;
        c.mahoragaBonus = mahoragaBonus;
        c.mission = mission == null ? null : mission.copy();
        c.missionReadyAt = new LinkedHashMap<>(missionReadyAt);
        c.missionsCompleted = missionsCompleted;
        c.guaranteedSpin = guaranteedSpin;
        c.creativeFingers = creativeFingers;
        c.ascension = ascension;
        c.adminAssisted = adminAssisted;
        c.hardcoreOffer = hardcoreOffer;
        c.godChannelOff = godChannelOff;
        return c;
    }
}
