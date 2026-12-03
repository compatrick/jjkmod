package com.jjkmod.core.gesture;

import com.jjkmod.core.calibration.CalibrationProfile;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.HandRole;
import com.jjkmod.core.input.HandSide;
import com.jjkmod.core.input.InputFrame;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns per-tick hand frames into gesture events (spec section 2):
 * <ul>
 *   <li>requires deliberate activation: a pose must be held for {@code holdTicks};</li>
 *   <li>requires release and re-arm before a HOLD gesture can fire again;</li>
 *   <li>overlapping matches on a shared hand: the more specific sign wins; only equally specific ones block each
 *       other (a truly ambiguous pose activates nothing);</li>
 *   <li>tracking loss immediately cancels active gestures (no grace period) and resets all progress;</li>
 *   <li>low-confidence hands are treated as untracked.</li>
 * </ul>
 */
public final class GestureRecognizer {
    private final GestureRegistry registry;
    private CalibrationProfile profile;
    private final Map<String, State> states = new HashMap<>();
    private final EnumSet<HandSide> usableLastTick = EnumSet.noneOf(HandSide.class);
    private boolean trackingLostThisTick = false;

    private static final class State {
        int heldTicks;
        int missedTicks;
        int releasedTicks;
        boolean active;
        boolean needsRearm;
        HandSide hand;
    }

    public GestureRecognizer(GestureRegistry registry, CalibrationProfile profile) {
        this.registry = registry;
        this.profile = profile;
        for (GestureDefinition g : registry.all()) states.put(g.id(), new State());
    }

    public void setProfile(CalibrationProfile p) { profile = p; }

    private Map<String, HandRole> categoryHands = Map.of();

    /**
     * Binds whole sign categories to one hand (God of Jujutsu's two channels: the dominant hand's innate and the off
     * hand's innate). A bound category's one-handed signs only count on that hand, and only the MAIN-bound
     * category's two-handed signs are live. Empty map = no binding.
     */
    public void setCategoryHands(Map<String, HandRole> binding) {
        categoryHands = binding == null ? Map.of() : Map.copyOf(binding);
    }

    private Set<String> lastMatched = Set.of();
    private Set<String> lastBlocked = Set.of();

    /** Gestures whose pose matched on the last update (before overlap arbitration), for the debug overlay. */
    public Set<String> lastMatched() { return lastMatched; }

    /** Matches that lost the overlap arbitration on the last update. */
    public Set<String> lastBlocked() { return lastBlocked; }
    public GestureRegistry registry() { return registry; }

    /** True if a previously usable hand became unusable on the last update. */
    public boolean trackingLostThisTick() { return trackingLostThisTick; }

    public boolean isActive(String id) {
        State s = states.get(id);
        return s != null && s.active;
    }

    /** Hold progress 0..1 of a gesture currently being formed (for live feedback). */
    public double holdProgress(String id) {
        State s = states.get(id);
        GestureDefinition g = registry.get(id).orElse(null);
        if (s == null || g == null) return 0;
        if (s.active) return 1;
        return Math.min(1.0, s.heldTicks / (double) g.holdTicks());
    }

    /**
     * True while any gesture of {@code category} is being held or is active. Gesture locomotion is suspended during
     * technique signs (spec 2: "Combat gestures temporarily suspend conflicting movement input").
     */
    public boolean anyInProgress(String category) {
        for (GestureDefinition g : registry.all()) {
            if (!g.category().equals(category)) continue;
            State s = states.get(g.id());
            if (s.active || s.heldTicks > 0) return true;
        }
        return false;
    }

    /** Cancels everything (e.g. input mode switch, menu opened, player died). Returns ENDED events for active gestures. */
    public List<GestureEvent> reset(InputFrame frame) {
        List<GestureEvent> out = new ArrayList<>();
        for (GestureDefinition g : registry.all()) {
            State s = states.get(g.id());
            if (s.active) out.add(new GestureEvent(g, GestureEvent.Kind.ENDED, s.hand, frame));
            states.put(g.id(), new State());
        }
        return out;
    }

    /**
     * @param raw     raw provider frame (normalized here with the calibration profile)
     * @param enabled categories allowed in the current context, or null for all
     */
    public List<GestureEvent> update(InputFrame raw, Set<String> enabled) {
        HandSide dom = profile.dominantHand;
        InputFrame frame = raw.withHands(profile.normalize(HandSide.LEFT, raw.left()),
                profile.normalize(HandSide.RIGHT, raw.right()));

        EnumSet<HandSide> usable = EnumSet.noneOf(HandSide.class);
        for (HandSide side : HandSide.values()) {
            HandFrame h = frame.hand(side);
            if (h.tracked() && h.confidence() >= profile.minConfidence) usable.add(side);
        }
        EnumSet<HandSide> lost = EnumSet.copyOf(usableLastTick);
        lost.removeAll(usable);
        trackingLostThisTick = !lost.isEmpty();
        usableLastTick.clear();
        usableLastTick.addAll(usable);

        List<GestureEvent> out = new ArrayList<>();

        // 1. Evaluate raw matches.
        Map<String, EnumSet<HandSide>> matchedHands = new HashMap<>();
        Map<String, HandSide> matchedPrimary = new HashMap<>();
        for (GestureDefinition g : registry.all()) {
            State s = states.get(g.id());
            boolean allowed = enabled == null || enabled.contains(g.category());

            // Tracking loss on a hand used by an active gesture cancels it immediately.
            if (s.active && usesLostHand(g, s, lost, dom)) {
                out.add(new GestureEvent(g, GestureEvent.Kind.CANCELLED_TRACKING_LOST, s.hand, frame));
                s.active = false;
                s.heldTicks = 0;
                s.missedTicks = 0;
                s.needsRearm = true;
                s.releasedTicks = 0;
                continue;
            }
            if (!allowed) continue;
            HandSide hit = match(g, frame, dom);
            if (hit != null) {
                matchedPrimary.put(g.id(), hit);
                matchedHands.put(g.id(), handsUsed(g, hit, dom));
            }
        }

        // 2. Overlaps on a shared hand: a match is blocked by any other match on that hand that is at least as
        //    specific. So the most specific sign wins, and only equally specific (truly ambiguous) signs block both.
        Set<String> blocked = new java.util.HashSet<>();
        List<String> ids = new ArrayList<>(matchedHands.keySet());
        for (int i = 0; i < ids.size(); i++) {
            int si = registry.get(ids.get(i)).map(GestureDefinition::specificity).orElse(0);
            for (int j = 0; j < ids.size(); j++) {
                if (i == j) continue;
                EnumSet<HandSide> a = EnumSet.copyOf(matchedHands.get(ids.get(i)));
                a.retainAll(matchedHands.get(ids.get(j)));
                if (a.isEmpty()) continue;
                int sj = registry.get(ids.get(j)).map(GestureDefinition::specificity).orElse(0);
                if (sj >= si) {
                    blocked.add(ids.get(i));
                    break;
                }
            }
        }
        lastMatched = new java.util.LinkedHashSet<>(matchedPrimary.keySet());
        lastBlocked = blocked;

        // 3. Advance state machines.
        for (GestureDefinition g : registry.all()) {
            State s = states.get(g.id());
            boolean allowed = enabled == null || enabled.contains(g.category());
            boolean matched = matchedPrimary.containsKey(g.id()) && !blocked.contains(g.id());

            if (!allowed) {
                if (s.active) out.add(new GestureEvent(g, GestureEvent.Kind.ENDED, s.hand, frame));
                states.put(g.id(), new State());
                continue;
            }

            if (s.needsRearm) {
                if (matched) {
                    s.releasedTicks = 0;
                    continue;
                }
                s.releasedTicks++;
                if (s.releasedTicks >= Math.max(1, g.rearmTicks())) {
                    s.needsRearm = false;
                    s.releasedTicks = 0;
                }
                continue;
            }

            if (g.type() == GestureType.HOLD) {
                if (matched) {
                    s.heldTicks++;
                    s.hand = matchedPrimary.get(g.id());
                    if (s.heldTicks >= g.holdTicks()) {
                        out.add(new GestureEvent(g, GestureEvent.Kind.TRIGGERED, s.hand, frame));
                        s.heldTicks = 0;
                        s.needsRearm = true;
                    }
                } else {
                    s.heldTicks = 0;
                }
            } else if (s.active) {
                if (matched) {
                    s.missedTicks = 0;
                    out.add(new GestureEvent(g, GestureEvent.Kind.ACTIVE, s.hand, frame));
                } else if (++s.missedTicks > g.graceTicks()) {
                    out.add(new GestureEvent(g, GestureEvent.Kind.ENDED, s.hand, frame));
                    s.active = false;
                    s.heldTicks = 0;
                    s.missedTicks = 0;
                    s.needsRearm = g.rearmTicks() > 0;
                } else {
                    out.add(new GestureEvent(g, GestureEvent.Kind.ACTIVE, s.hand, frame));
                }
            } else if (matched) {
                s.heldTicks++;
                s.hand = matchedPrimary.get(g.id());
                if (s.heldTicks >= g.holdTicks()) {
                    s.active = true;
                    s.missedTicks = 0;
                    out.add(new GestureEvent(g, GestureEvent.Kind.STARTED, s.hand, frame));
                    out.add(new GestureEvent(g, GestureEvent.Kind.ACTIVE, s.hand, frame));
                }
            } else {
                s.heldTicks = 0;
            }
        }
        return out;
    }

    /** Returns the primary hand side that satisfies the gesture, or null. */
    private HandSide match(GestureDefinition g, InputFrame f, HandSide dom) {
        if (g.either() != null) {
            // Prefer the dominant hand if both match; ambiguity between hands of one gesture is harmless.
            if (g.either().matches(f.hand(dom), f.headPosition(), f.headYaw(), profile)) return dom;
            HandSide other = dom.opposite();
            if (g.either().matches(f.hand(other), f.headPosition(), f.headYaw(), profile)) return other;
            return null;
        }
        // Single-hand signs work with either hand (dominant first): handedness can never silently disable signs.
        // (Movement gestures stay bound to their hand role: walking and turning are split between the hands by design.)
        HandConstraint single = g.main() != null && g.off() == null ? g.main() : g.off() != null && g.main() == null ? g.off() : null;
        HandRole bound = categoryHands.get(g.category());
        if (bound != null) {
            if (g.twoHanded()) {
                if (bound == HandRole.OFF) return null; // the off-hand channel's two-handed signs aren't live
            } else if (single != null) {
                HandSide side = bound == HandRole.MAIN ? dom : dom.opposite();
                return single.matches(f.hand(side), f.headPosition(), f.headYaw(), profile) ? side : null;
            }
        }
        if (single != null && roleBound(g)) {
            HandSide side = g.main() != null ? dom : dom.opposite();
            return single.matches(f.hand(side), f.headPosition(), f.headYaw(), profile) ? side : null;
        }
        if (single != null) {
            HandSide first = g.main() != null ? dom : dom.opposite();
            if (single.matches(f.hand(first), f.headPosition(), f.headYaw(), profile)) return first;
            if (single.matches(f.hand(first.opposite()), f.headPosition(), f.headYaw(), profile)) return first.opposite();
            return null;
        }
        // Two-handed signs: normal roles, or mirrored (main constraint on the other hand).
        if (!twoHandDistanceOk(g, f)) return null;
        if (g.main().matches(f.hand(dom), f.headPosition(), f.headYaw(), profile)
                && g.off().matches(f.hand(dom.opposite()), f.headPosition(), f.headYaw(), profile)) return dom;
        if (g.main().matches(f.hand(dom.opposite()), f.headPosition(), f.headYaw(), profile)
                && g.off().matches(f.hand(dom), f.headPosition(), f.headYaw(), profile)) return dom.opposite();
        return null;
    }

    /** Movement and interaction stay on their hand role (walk/turn split; use/attack on the dominant hand). */
    static boolean roleBound(GestureDefinition g) {
        return "movement".equals(g.category()) || "interact".equals(g.category());
    }

    private boolean twoHandDistanceOk(GestureDefinition g, InputFrame f) {
        double d = f.left().position().distanceTo(f.right().position());
        // Hand spans follow the arms (short arms hold hands closer together).
        if (!Double.isNaN(g.maxHandDistance()) && d > g.maxHandDistance() * Math.max(1.0, profile.reachScale())) return false;
        return Double.isNaN(g.minHandDistance()) || d >= g.minHandDistance() * profile.reachScale();
    }

    private static EnumSet<HandSide> handsUsed(GestureDefinition g, HandSide primary, HandSide dom) {
        if (g.twoHanded()) return EnumSet.allOf(HandSide.class);
        return EnumSet.of(primary); // single-hand signs use whichever hand matched
    }

    private static boolean usesLostHand(GestureDefinition g, State s, Set<HandSide> lost, HandSide dom) {
        if (lost.isEmpty()) return false;
        for (HandSide h : handsUsed(g, s.hand == null ? dom : s.hand, dom)) {
            if (lost.contains(h)) return true;
        }
        return false;
    }
}
