package com.jjkmod.core.innate;

/** One collectible innate technique. Abilities are attached in Phase 4. */
public record Innate(String id, String name, Grade grade, UnlockMethod unlock, String summary, double weight) {
    public boolean spinnable() {
        return unlock == UnlockMethod.SPIN && grade.spinnable();
    }
}
