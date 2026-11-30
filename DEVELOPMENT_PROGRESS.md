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
| 3 | Universal techniques, onboarding, Hand Sign Guide | Early guide and onboarding framework exist |
| 4–10 | Innates … release | Not started |

## Phase 2 checklist

- [x] 37-innate roster as data (`data/jjkmod/jujutsu/innates.json`), validated: tier counts, spinnable grades, unique ids
- [x] Server-authoritative save model: versioned JSON in a player attachment, migrations, sanitizing, copied on death, corrupt data logged for recovery
- [x] Spinner: unlimited free spins; tier odds 40/30/20/9/1; Calamity/Signature/Divine never rolled
- [x] Pity: soft after 50, guaranteed by spin 100, resets on Special; target selector with weighted hard-pity roll (60/40)
- [x] Unlocks saved automatically; spinning never deletes unlocks; duplicates counted (no reward yet)
- [x] Collection: grade tabs, hidden "???" silhouettes, unlock hints, equip (ownership checked by the server)
- [x] Creative separation: test spins/equips never touch legitimate progress; reverts on leaving Creative
- [x] Cursed energy: grade base capacity + earned capacity; passive/focused regen per mode; combat penalty; no refill by switching; Creative infinite
- [x] CE HUD: blue animated bar above hearts, grows with capacity, drains right-to-left, stacks layers, low-energy pulse, ∞ in Creative, configurable position/scale
- [x] Networking: request/response payloads, spin rate limit, client-only handlers registered on the client
- [x] Admin commands `/jujutsu progression get|reset`, `/jujutsu energy fill` (gamemaster permission, audit-logged)
- [x] Title-screen spinner entry, Jujutsu Menu entries, B = collection, Z = focused recharge
- [ ] In-game playtest of spinner/collection/HUD (desktop and VR). **Needs a person.**

## Test results, 2026-11-30

| Command | Result |
|---|---|
| `gradlew.bat test` | **111 tests, 0 failures**: Phase 1's 70, plus Spinner 13, Progression 13, CursedEnergy 9, EnergyBarLayout 5 |
| Mutation check (creative spins write to `owned`; pity never resets; equipping refills energy) | Each was caught by a failing test; source restored |
| `gradlew.bat runGameTestServer` | **All 7 required tests passed**: Phase 1's 2 (dedicated-server safety, gesture registry), plus `progression_save_roundtrip`, `survival_spins_save_and_pity`, `creative_spins_isolated`, `leaving_creative_reverts_equip`, plus the built-in `minecraft:always_pass` |
| `gradlew.bat build` | Success. JAR: `build/libs/jjkmod-0.1.0.jar` (Vivecraft not bundled) |
| Client launch | **Not run for Phase 2.** SteamVR was running and Vivecraft would have taken over the headset. Phase 1's desktop launch was clean. |

### Bugs found and fixed while testing
- A Payloads helper named `type()` was hidden by each record's own `type()` method (compile error). Renamed it to `typeOf`.
- Sending progression to a connection without the mod's channel threw an exception (3 GameTests failed). Sends are now
  guarded by channel negotiation (D-028).

## Next steps
1. Playtest the spinner, collection and energy bar in-game, desktop and VR.
2. Answer the open questions in `docs/DECISIONS.md`.
3. Phase 3: universal techniques (scroll training), full onboarding stages, Hand Sign Guide practice mode.
