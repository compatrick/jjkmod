# Development progress

Authoritative design: [`docs/MASTER_SPEC.md`](docs/MASTER_SPEC.md). Decision log: [`docs/DECISIONS.md`](docs/DECISIONS.md).

**Honesty rule:** "Tested" means automated tests or a desktop launch, as stated for each item. VR status: Vivecraft
VR starts and renders in the dev client on the creator's Oculus headset (2026-11-30, D-015). Nothing else has
been verified on a headset, and no Phase 2–4 screen has been opened in a live client yet.

## Phase status

| Phase | Deliverable | Status |
|---|---|---|
| 1 | Compatibility, build scaffold, input/gesture/locomotion prototype, calibration tutorial | **Done except headset items.** Finger tracking is blocked (D-003). |
| 2 | Save model, spinner, collection, pity, CE HUD | **Done. Automated tests pass; in-game UI needs a playtest.** |
| 3 | Universal techniques, onboarding, Hand Sign Guide | **Done except Domain Amplification (D-029) and the Flight stage.** |
| 4 | Innates, transformations, cursed weapons, Restriction | **Done (Phase 4 scope; domains are Phase 6). Automated tests pass; in-game playtest needed.** Creative Awaken buttons for God and Fox added on request. |
| 5–10 | Structures/bosses … release | Not started |

## Phase 4 checklist

- [x] Ability sheets for all 36 innates except God (119 abilities), each with a name, description, effects, cost, cooldown and sign. God channels any innate.
- [x] Ability engine: 17 effect primitives (projectile, beam, area, dash, teleport, self, target, summon, swap, conjured blocks, explosion, lightning, states, transform, cleanse, reveal, copy). No terrain destruction.
- [x] One cast pipeline for gesture, Abilities menu and V key; server-validated (active innate, form, fingers, restriction, energy, cooldown, rate limit)
- [x] Signs: 119 generated from 15 templates; unique within each innate and against all always-on gestures (test)
- [x] Guide entries for every ability (same registry) with innate/owned status; new-innate tailored tutorial (safe training, try each ability)
- [x] Transformations: Sukuna (fingers 1/3/15 abilities, RCT benefit at 5), Heian (20 fingers, major), Fox (spec stats per mode, small body, Hardcore 3-minute limit, blocks other techniques unless God), Mahoraga, Amber
- [x] Totem rules: disabled (not consumed) in major forms, allowed otherwise, with a HUD warning
- [x] Heavenly Restriction: spec stat table, zero cursed energy (bar hidden, stored energy kept), no techniques, switch sign or menu, per-mode cooldown. Unlocked permanently by the Heavenly Restriction scroll (creator decision, D-043).
- [x] Cursed tools: Inverted Spear of Heaven, Split Soul Katana, Playful Cloud, Chain of a Thousand Miles
- [x] Divine Adaptation, Infinity, Invert, empowered strikes, weapon buffs, Jackpot, Rendezvous mark, reveal, Mimicry
- [x] Creative Awaken buttons for God of Jujutsu and Fox Spirit, with Divine Token scenes ("You have awakened me." / "So you do not choose me.")
- [x] Switch persistence: form, restriction, God channel and copy slot saved (schema v3 with migration); stats re-applied on login and respawn
- [x] Creator review: all proposals approved (2026-11-30), including signs/names (D-040) and balance (D-047/D-048)
- [ ] Form visuals (models, markings, fox model) and voice lines. **Phase 9.**
- [ ] In-game playtest of the abilities, forms and screens (desktop and VR). **Needs a person.**

## Test results, 2026-11-30

| Command | Result |
|---|---|
| `gradlew.bat test` | **163 tests, 0 failures**: Phases 1–3's 141 plus Ability 19, Progression +3 (Creative awakening, Restriction scroll, v3→v4 migration); one obsolete Phase 2 test replaced |
| Mutation check (Copy bypassing ownership; Restriction allowing abilities; summons tracked after joining; allies hit by own techniques; totems always allowed) | Each was caught by a failing test (2 unit tests, 3 GameTests); source restored |
| `gradlew.bat runGameTestServer` | **All 24 required tests passed** (incl. `restriction_scroll_unlock`): Phase 3's 12 plus 11 Phase 4 tests: projectile hits, target/cost/cooldown/no-target-no-cost, area spares allies, summons expire, fox stats and toggle, major form blocks totem, restriction switch keeps energy, Creative awaken and revoke, Copy costs 1.5×, spear cancels Infinity, innate tutorial completes and returns |
| `gradlew.bat build` | Success. JAR: `build/libs/jjkmod-0.1.0.jar` |
| Client launch | **Not run.** SteamVR was running and Vivecraft would have taken over the headset. |

### Bugs found and fixed while testing
- **Summons disappeared instantly** (Clone, Divine Dogs, Rika and others): the "no summons after a restart" guard ran when the
  summon joined the world, before it was registered. Summons are now registered first, with a regression GameTest.
- **Mimicry ignored the cast's mode** when paying for the copied ability. The mode is now threaded through.
- **Training completion depended on the player's own tick.** It's now server-tick driven, which is more robust.
- **1.21.11 API moves:** `SynchedEntityData` now lives in `network.syncher`.
- **GameTest arena:** too small (barrier walls blocked raycasts), so it was enlarged (D-050).

## Next steps
1. Playtest abilities, forms, Heavenly Restriction, cursed tools and the Creative Awaken buttons (desktop and VR).
2. Remaining creator decisions: D-003 (finger tracking), D-029 (Domain Amplification), D-034 (early Survival scroll source).
3. Phase 5: structures, loot (scrolls, fingers, tools), missions, Toji and Mahoraga challenges, cursed spirits.
