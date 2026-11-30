# Development progress

Authoritative design: [`docs/MASTER_SPEC.md`](docs/MASTER_SPEC.md). Decision log: [`docs/DECISIONS.md`](docs/DECISIONS.md).

**Honesty rule:** "Tested" means automated tests or a desktop launch, as stated for each item. VR status: Vivecraft
VR starts and renders in the dev client on the creator's Oculus headset (2026-11-30, D-015). Nothing else has
been verified on a headset.

## Phase status

| Phase | Deliverable | Status |
|---|---|---|
| 1 | Compatibility, build scaffold, input/gesture/locomotion prototype, calibration tutorial | **Done except headset items.** Finger tracking is blocked (D-003). |
| 2 | Save model, spinner, collection, pity, CE HUD | **Done. Automated tests pass; in-game UI needs a playtest.** |
| 3 | Universal techniques, first-time onboarding and Hand Sign Guide | **Done except Domain Amplification (awaiting rules, D-029) and the Flight stage (D-033). Automated tests pass; in-game playtest needed.** |
| 4–10 | Innates … release | Not started |

## Phase 3 checklist

- [x] Universal technique roster as data: 6 playable plus Domain Amplification listed as pending; all 7 on the God checklist
- [x] Six technique signs in the gesture registry, still conflict-free (static test over all 11 gestures)
- [x] One server cast pipeline for gesture, menu and V key: learned, energy cost, cooldown, rate limit; Creative free
- [x] Effects: RCT heal, Simple Domain circle (state for Phase 6 domains), Black Flash timing window and damage, Reinforcement buffs, private Detection markers, Basic Barrier wall that removes itself on schedule
- [x] Cast without switching innates; cooldowns independent of the innate, unaffected by training
- [x] Training scrolls (6 items, creative tab) open a private training dimension: practice casts, then a simulation (heal to full, block a simulated Malevolent Shrine, land Black Flash on a dummy, find hidden curses, or cast)
- [x] Training safety: no damage (Hardcore-safe), no block/item changes, no entry during combat, state and location restored (also after disconnect or crash), no duplicate rewards, locked previews grant nothing
- [x] Onboarding stages 3–6 (emergency controls, cursed energy, hand signs, combat drill), all skippable and replayable; stage 7 Flight pending
- [x] Hand Sign Guide: every gesture and technique; animated front/side demos; exact requirements; hold time; live feedback (needs finger tracking); controller and keyboard routes; status and requirements; Practice button (safe preview)
- [ ] Domain Amplification. **Blocked on creator rules (D-029).**
- [ ] Survival scroll source. **Phase 5, or a creator decision (D-034).**
- [ ] In-game playtest of techniques, training ground and guide (desktop and VR). **Needs a person.**

## Test results, 2026-11-30

| Command | Result |
|---|---|
| `gradlew.bat test` | **141 tests, 0 failures**: Phases 1–2's 111, plus Technique 16, Training 8, TaskList 3, LiveFeedback 3 |
| Mutation check (repeat training rewards, previews grant techniques, practice costs energy, training allows damage, combat lock removed) | Each was caught by a failing test (3 unit tests, 2 GameTests); source restored |
| `gradlew.bat runGameTestServer` | **All 12 required tests passed**: Phase 2's 7, plus `technique_cast_survival_rules`, `training_enter_safe_and_return`, `training_refused_during_combat`, `barrier_fills_air_and_expires` (waits for real expiry), `scrolls_registered` |
| `gradlew.bat build` | Success. JAR: `build/libs/jjkmod-0.1.0.jar` |
| Client launch | **Not run for Phase 3.** SteamVR was running and Vivecraft would have taken over the headset. |

### Bugs found and fixed while testing
- Moved/renamed 1.21.11 APIs: `Zombie` is now in `monster.zombie`, and entity tags use `getTags()`.
- The GameTest world has no data-pack dimensions, so the training test uses a stand-in dimension (D-036).
- The barrier GameTest player stood in spawn protection, so the barrier correctly refused to build. The test now
  stands in its own area.
- Marking onboarding stages 3–6 implemented changed the expected sequence in a Phase 1 test; the test was updated.

## Next steps
1. Playtest techniques, scroll training, the guide and onboarding stages 3–6 (desktop and VR).
2. Answer the open questions in `docs/DECISIONS.md` (D-003, D-029, D-034 especially).
3. Phase 4: innates' abilities, transformations, cursed weapons, Heavenly Restriction.
