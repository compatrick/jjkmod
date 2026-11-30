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
    public static final int SCHEMA_VERSION = 1;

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
        return c;
    }
}
