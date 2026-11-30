package com.jjkmod.core.tutorial;

import com.jjkmod.core.input.InputMode;
import com.jjkmod.core.locomotion.MoveIntent;

import java.util.EnumSet;
import java.util.Optional;

/**
 * Tutorial stage 2: walking, sprinting, jumping, crouching, stopping and turning (spec section 2.1).
 * Fed from the player's actual resulting movement, so the same tasks work for hand tracking,
 * controllers and keyboard/mouse.
 */
public final class MovementTutorial {
    public enum Task {
        WALK, SPRINT, JUMP, CROUCH, STOP, TURN
    }

    public static final double WALK_DISTANCE = 3.0;
    public static final int SPRINT_TICKS = 20;
    public static final int STOP_TICKS = 20;
    public static final double TURN_DEGREES = 40.0;

    private final EnumSet<Task> done = EnumSet.noneOf(Task.class);
    private double walked = 0;
    private int sprintTicks = 0;
    private int stoppedTicks = 0;
    private boolean movedSinceStop = false;
    private double turned = 0;

    /** Order in which tasks are presented; the player may finish them in any order. */
    public Optional<Task> current() {
        for (Task t : Task.values()) if (!done.contains(t)) return Optional.of(t);
        return Optional.empty();
    }

    public boolean isDone(Task t) { return done.contains(t); }
    public boolean isComplete() { return done.size() == Task.values().length; }

    /**
     * @param intent        what the player did this tick (from gestures or translated from vanilla input)
     * @param distanceMoved horizontal blocks moved this tick
     * @param yawDelta      absolute degrees turned this tick (physical or artificial)
     */
    public void tick(MoveIntent intent, double distanceMoved, double yawDelta) {
        if (intent.isMoving() && distanceMoved > 0) {
            walked += distanceMoved;
            movedSinceStop = true;
            stoppedTicks = 0;
            if (walked >= WALK_DISTANCE) done.add(Task.WALK);
        }
        if (intent.sprint() && distanceMoved > 0) {
            if (++sprintTicks >= SPRINT_TICKS) done.add(Task.SPRINT);
        }
        if (intent.jump()) done.add(Task.JUMP);
        if (intent.crouch()) done.add(Task.CROUCH);
        if (!intent.isMoving() && distanceMoved < 0.01) {
            if (movedSinceStop && ++stoppedTicks >= STOP_TICKS) done.add(Task.STOP);
        }
        turned += Math.abs(yawDelta);
        if (turned >= TURN_DEGREES) done.add(Task.TURN);
    }

    public static String instruction(Task t, InputMode mode) {
        return switch (mode) {
            case HAND_TRACKING -> switch (t) {
                case WALK -> "Pinch thumb + index with your off hand near your waist and move the pinch forward to walk 3 blocks.";
                case SPRINT -> "Keep pinching and move your hand farther forward to sprint.";
                case JUMP -> "Open your main hand palm-up near your waist and lift it briskly to jump.";
                case CROUCH -> "Crouch down physically (or use Toggle Crouch in the Jujutsu menu).";
                case STOP -> "Release the pinch to stop, and stay still for a second.";
                case TURN -> "Pinch thumb + ring with your main hand and flick sideways to turn (or turn your body).";
            };
            case VR_CONTROLLERS -> switch (t) {
                case WALK -> "Use the thumbstick to walk 3 blocks.";
                case SPRINT -> "Sprint using your Vivecraft sprint binding.";
                case JUMP -> "Press your jump button.";
                case CROUCH -> "Crouch physically or press your sneak binding.";
                case STOP -> "Let go of the thumbstick and stay still for a second.";
                case TURN -> "Turn using the thumbstick or by turning your body.";
            };
            case DESKTOP -> switch (t) {
                case WALK -> "Walk 3 blocks with W/A/S/D.";
                case SPRINT -> "Sprint (double-tap W or hold the sprint key).";
                case JUMP -> "Press Space to jump.";
                case CROUCH -> "Hold Shift to crouch.";
                case STOP -> "Release all movement keys and stay still for a second.";
                case TURN -> "Move the mouse to turn.";
            };
        };
    }
}
