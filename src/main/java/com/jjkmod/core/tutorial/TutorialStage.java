package com.jjkmod.core.tutorial;

/**
 * The seven onboarding stages in the confirmed order (spec section 2.1).
 * {@link #implemented} marks stages whose interactive content exists in this build; unimplemented stages
 * are shown as "coming soon" and never block onboarding completion.
 */
public enum TutorialStage {
    CALIBRATION("Calibration", true),
    MOVEMENT("Movement", true),
    EMERGENCY_CONTROLS("Emergency controls", true),
    CURSED_ENERGY("Cursed energy", true),
    HAND_SIGNS("Hand signs", true),
    COMBAT("Combat", true),
    /** Flight locomotion is not built yet (spec 2: compact wing gestures still open), so its stage is pending. */
    FLIGHT("Flight", false);

    private final String title;
    private final boolean implemented;

    TutorialStage(String title, boolean implemented) {
        this.title = title;
        this.implemented = implemented;
    }

    public String title() { return title; }
    public boolean implemented() { return implemented; }
}
