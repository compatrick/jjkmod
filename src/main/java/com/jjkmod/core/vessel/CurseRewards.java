package com.jjkmod.core.vessel;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Permanent capacity for defeating curses (spec 13): Grade 4/3/2/1/Special +25/+50/+100/+200/+500, with diminishing
 * returns against farming (proposed, D-053): within a 10-minute window, each 5 kills of a grade halve that grade's
 * reward again (minimum 1/16).
 */
public final class CurseRewards {
    public static final long WINDOW_TICKS = 10 * 60 * 20;

    public static double base(int grade) {
        return switch (grade) {
            case 4 -> 25;
            case 3 -> 50;
            case 2 -> 100;
            case 1 -> 200;
            case 0 -> 500; // Special Grade curse
            default -> 0;
        };
    }

    private final Deque<long[]> recent = new ArrayDeque<>(); // [tick, grade]

    /** Records a kill and returns the capacity it awards. */
    public double onKill(int grade, long now) {
        while (!recent.isEmpty() && now - recent.peekFirst()[0] > WINDOW_TICKS) recent.pollFirst();
        int same = 0;
        for (long[] k : recent) if (k[1] == grade) same++;
        recent.addLast(new long[]{now, grade});
        double factor = Math.max(1.0 / 16, Math.pow(0.5, same / 5));
        return base(grade) * factor;
    }
}
