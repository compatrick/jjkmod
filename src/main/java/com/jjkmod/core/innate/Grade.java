package com.jjkmod.core.innate;

/**
 * Playable rarity tiers (spec sections 3 and 13). Spin weights and base cursed energy are tuning defaults.
 * Enemy classification is separate and does not use this enum.
 */
public enum Grade {
    //          display            color (ARGB)  spin%  base CE
    GRADE_4("Grade 4", 0xFF9E9E9E, 40, 1000),
    GRADE_3("Grade 3", 0xFF55C155, 30, 1500),
    GRADE_2("Grade 2", 0xFF4F8DFF, 20, 2500),
    GRADE_1("Grade 1", 0xFFFFC02E, 9, 4000),
    SPECIAL("Special Grade", 0xFFB45CFF, 1, 6000),
    CALAMITY("Calamity Grade", 0xFFFF3B3B, 0, 10000),
    /** Base CE not specified by the spec; Special-grade value proposed (DECISIONS D-020). */
    SIGNATURE("Signature Grade", 0xFFFF8A1F, 0, 6000),
    DIVINE("Divine Grade", 0xFFFFD86B, 0, 20000);

    private final String display;
    private final int color;
    private final int spinWeight;
    private final int baseEnergy;

    Grade(String display, int color, int spinWeight, int baseEnergy) {
        this.display = display;
        this.color = color;
        this.spinWeight = spinWeight;
        this.baseEnergy = baseEnergy;
    }

    public String display() { return display; }
    public int color() { return color; }
    /** Default spin weight in percent; 0 means not obtainable from the spinner. */
    public int spinWeight() { return spinWeight; }
    public int baseEnergy() { return baseEnergy; }
    public boolean spinnable() { return spinWeight > 0; }
}
