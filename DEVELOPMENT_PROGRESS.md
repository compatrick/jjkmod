# Development progress

Authoritative design: [`docs/MASTER_SPEC.md`](docs/MASTER_SPEC.md). Decision log: [`docs/DECISIONS.md`](docs/DECISIONS.md).

**Honesty rule:** nothing in this file claims headset testing. No VR headset has been used. "Tested" means automated
tests or a desktop launch, as stated for each item.

## Phase status

| Phase | Deliverable | Status |
|---|---|---|
| 1 | Compatibility, build scaffold, input/gesture/locomotion prototype, calibration tutorial | **Done except headset items.** Finger tracking is blocked (D-003). |
| 2 | Save model, spinner, collection, pity, CE HUD | Not started |
| 3 | Universal techniques, onboarding, Hand Sign Guide | Early guide and onboarding framework exist |
| 4–10 | Innates … release | Not started |

## Phase 1 checklist

- [x] Verify versions: MC 1.21.11 / NeoForge 21.11.48 / Java 21 / Vivecraft 1.21.11-1.3.15 (D-001, D-002)
- [x] Investigate real finger-joint access. **Blocker documented:** Vivecraft exposes none (D-003)
- [x] Input adapter with capability detection (`InputProvider`, `InputCapabilities`, `InputModeSelector`)
- [x] Mock provider for automated tests (`MockInputProvider`)
- [x] Vivecraft provider: hand/head poses, honestly reports no finger data. *Compiles against the real API; untested on a headset.*
- [ ] Real headset hand-tracking prototype. **Blocked by D-003.**
- [x] Data-driven gesture registry (JSON) with validation and static conflict detection
- [x] Gesture recognizer: hold times, release/re-arm, confidence threshold, ambiguity rejection, immediate tracking-loss cancel
- [x] Locomotion: pinch-anchor walk/sprint, snap (configurable angle) and smooth turn, jump, physical crouch and accessible toggle, suspension, tracking-loss stop
- [x] Emergency menu: pinky gesture, R key (desktop), bindable to controller Grip (Vivecraft)
- [x] Calibration (tutorial stage 1): handedness, standing/seated, height, reach, per-finger open/fist range; hardware-adaptive
- [x] Movement tutorial (stage 2): walk, sprint, jump, crouch, stop, turn. Works for hand tracking, controllers and desktop
- [x] Onboarding offer on first world join; skip, replay and "ask later"; saved per profile (versioned)
- [x] Early Hand Sign Guide (pause menu + Jujutsu Menu), generated from the registry
- [x] Dedicated server never loads client/VR classes (GameTest)
- [x] Installable JAR builds
- [ ] Manual in-world check of the screens, HUD and movement tutorial on desktop. **Needs a person (see below).**

## Test results, 2026-11-29

| Command | Result |
|---|---|
| `gradlew.bat test` | **70 tests, 0 failures** (Calibration 11, GestureRecognizer 18, GestureRegistry 10, InputModeSelector 7, Locomotion 14, Tutorial 10) |
| Mutation check (temporarily disabled ambiguity blocking, tracking-loss cancel and hold time) | Each was caught by a failing test; source restored |
| `gradlew.bat runGameTestServer` | **All 3 required tests passed** (`jjkmod:dedicated_server_safety`, `jjkmod:gesture_registry_loads`, plus the built-in `minecraft:always_pass`). Server created only the `com.jjkmod.JjkMod` entry point. |
| `gradlew.bat runClient` (desktop, no Vivecraft) | Loads to the title screen with no errors. Access transformer applied; log shows `Jujutsu VR input: Vivecraft absent, 5 gestures loaded` |
| `gradlew.bat build` | Success. JAR: `build/libs/jjkmod-0.1.0.jar` |

### Not yet verified (needs a person)
- Entering a world: onboarding offer, calibration screens, HUD panel, movement-tutorial completion, Jujutsu Menu, and the Hand Sign Guide button in the pause menu (desktop).
- Anything with Vivecraft or a headset: controller mode, room-pose calibration, Grip binding.

## Next steps
1. Creator answers to the open questions in `docs/DECISIONS.md`.
2. Desktop playtest of the Phase 1 UI.
3. Phase 2: server-authoritative save model, spinner/collection/pity, cursed-energy HUD.
