package com.jjkmod.core.innate;

/** How an innate is legitimately obtained (spec section 3). */
public enum UnlockMethod {
    /** Main-menu / Jujutsu Menu spinner. */
    SPIN,
    /** Dedicated challenge (Calamity: finger, ritual, Toji). Never from spins or pity. */
    CHALLENGE,
    /** Not yet decided by the creator (Signature / Fox Spirit). */
    TBD,
    /** Completion of every other requirement (God of Jujutsu). */
    COMPLETION
}
