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
| 5a | Sukuna's fingers and Vessel, cursed spirits, Finger Bearers, curse rewards | **Done. Automated tests pass; in-game playtest needed.** |
| 5b | Structures, school loot, missions, Disaster Curses | **Done. Automated tests pass; in-game playtest needed.** |
| 5c | Toji challenge, 200% Hollow Purple, Mahoraga ritual | **Done. Automated tests pass; in-game playtest needed.** |
| 6 | Domains, clashes, Simple Domain protection, Throne of Eternity and the Divine Sword | **Done. Automated tests pass; in-game playtest needed.** |
| 7 | God of Jujutsu unlock and powers, Full God, Fox Charm, Divine/Mortal Ascension | **Done. Automated tests pass; in-game playtest needed.** |
| 8 | Secret Hardcore: Dragon verdict, credits, eligibility outside worlds, hidden option, no Creative escape | **Done. Automated tests pass; in-game playtest needed.** |
| 9 | Graphics presets, comfort (reduced flashes), original 3D enemy models and skins, Full God regalia, Fox Spirit model, Sukuna/Heian markings and four arms, set pieces for all 12 domains (incl. Throne of Eternity), 3D Divine Sword, sound events with subtitles | **Mostly done. Automated tests and model previews pass; in-game/VR look not yet checked.** Sukuna/Heian markings and Heian's four arms done. Still missing: voice lines (need a voice actor) |
| 10 | Multiplayer and release: request rate limits, packet/permission tests, frozen save-migration fixtures, 50-block blast time budget, verified jar, real dedicated-server install test | **Done; released as 1.0.0 on GitHub (D-094).** Hardcore on multiplayer: one unlocks it, all get it (D-093). Multiplayer playtest with real players and a headset still needed |

## Binding Vows, advancements, voice lines (D-090 to D-092)

- [x] Binding Vows: five vows with scrolls in school chests, Jujutsu Menu > Binding Vows with cost/benefit confirmation,
  2 at once, 5-minute hold, breaking drains energy and locks new vows, no health/energy/cooldown exploits, Creative
  testing kept separate. Save schema v12. Tests: 7 unit, 2 GameTests (Glass Cannon round trip never heals; Last Stand
  blocks RCT; Energy Sacrifice capacity; Creative separation).
- [x] Advancement tab with the spec's 25 advancements plus the root; earned-progress and moment rules, never Creative,
  secrets hidden. Tests: 6 unit (files match rules, lang, state logic), 3 GameTests (all load, award/Creative refusal,
  state awards, Natural Talent).
- [x] Voice lines: 27-line script, playback hooks, `importVoiceLines` (checked with real and broken files), folder
  `JJK MOD\Voices` with README and SCRIPT.csv for the voice actor. Tests: 5 unit, 1 GameTest.
- [ ] Record the lines (creator is finding a voice actor), then `gradlew importVoiceLines -PvoiceDir=...` and rebuild.
- [ ] Playtest vows and the advancement tab in game. **Needs a person.**

Results (2026-12-03, local): `gradlew build` (328 unit tests, verifyJar OK), `gradlew runGameTestServer` (74 passed).
## Phase 10: multiplayer and release (D-089)

Exit test (spec 21): dedicated server tests, permission/packet tests, save migrations, performance under 50-block
blasts, installable jar.

- [x] **Dedicated server:** every GameTest runs on a dedicated server (`gradlew runGameTestServer`), including the check
  that no client or VR class loads there. CI also runs `scripts/server-smoke-test.sh`: it installs a real NeoForge
  server with the official installer, adds only the built jar, boots a fresh world, runs a mod command from the console
  and stops cleanly, failing on any error from the mod.
- [x] **Packets:** every client request goes through one gate (`ServerProgression.receive`): dead and spectating players
  can't act; each player and request kind has a token bucket (burst 20, 10 a second, far above human pace); excess is
  dropped and logged. Tests: flood cut to the burst, dead player blocked, forged requests (God channels without God,
  awakening other innates, unknown ids/actions, forged missions, garbage preferences) change nothing, 5000-character
  arguments refused by the codecs in both directions.
- [x] **Permissions:** all `/jujutsu` commands need game-master level and are audit-logged; a test runs five admin
  commands as a non-operator (all refused) and one as an operator (works).
- [x] **Save migrations:** frozen saves for every past schema (v0 to v10) in `src/test/resources/saves`; each loads into
  v11 with collection, pity, spins, duplicates, capacity, techniques, training records, Restriction access, fingers
  and missions intact, Creative progress still separate, and stays unchanged after a second load. A test forces a new
  fixture whenever the schema version goes up. Saves from a newer mod are refused, not overwritten.
- [x] **50-block blast:** the 200% Purple crater now has a time budget as well as a cell budget (default 10 ms of each
  50 ms tick, `/jujutsu purple millis_per_tick`). Test: a radius-50 crater (1.03 million cells) through a solid stone
  ball finished in 12 ticks with the worst tick at 11.6 ms (local run, 2026-12-03).
- [x] **Installable jar:** `gradlew verifyJar` (part of `build`) checks metadata and version, classes, assets, data, the
  mixin config, optional Vivecraft, and that development-only preview code isn't shipped. `jjkmod-0.1.0.jar`, 915 KB.
- [x] README: player and server install, server settings, multiplayer notes, release checks.
- [ ] Multiplayer playtest with several real players (domains clashing, forms seen by others, missions) and a headset.
  **Needs people.**
- [x] Hardcore eligibility on multiplayer servers: one unlocks it, all get it (creator decision, D-093). Tests: 1 unit, 1 GameTest.
- [x] Release 1.0.0 published by the tag-triggered Release workflow (D-094).

Commands and results (2026-12-03, local): `gradlew build` (unit tests 308, verifyJar OK), `gradlew runGameTestServer`
("All 68 required tests passed"), `gradlew modelPreview` (OK). The server smoke test runs on CI (Linux).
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
- [x] Full God regalia model (halo, robes, chains, tablets), visible to other players (D-086)
- [x] Fox Spirit form model (D-087)
- [x] Sukuna/Heian markings, Heian's second pair of arms (D-088)
- [ ] Voice lines. **Needs a voice actor or licensed audio.**
- [ ] In-game playtest of the abilities, forms and screens (desktop and VR). **Needs a person.**

## Hand gesture fix (D-051)

- [x] Root cause found: Vivecraft's SteamVR manifest has no hand-skeleton actions, so no finger data ever arrived
- [x] Optional client mixin adds skeleton actions and bindings before Vivecraft loads its manifest (unit-tested patcher)
- [x] Provider reads finger curls, pinch (joint distances), palm direction and velocity; only Partial/Full tracking counts
- [x] Gesture movement no longer overrides the thumbstick unless a movement gesture is active
- [ ] **Headset check (needs you):** after launching in VR, the log should say "hand skeleton actions found", and the Jujutsu Menu should show "Finger tracking: available"

## Phase 5a checklist

- [x] Sukuna's Finger item; first-eat briefing (odds, countdown, extraction route) before any risk
- [x] Acceptance 100/50/50% (server override command), Calamity unlock at 1/20 that keeps other innates, finger-poisoning immunity, +500 capacity per finger
- [x] Rejection: red/black HUD countdown with heartbeat, 5 s / 3 s / 10 s (harmless in Creative); extraction by sign, menu or key drops the finger, with weakness and a 60 s retry cooldown; failure is fatal outside Creative
- [x] 20-finger cap; overload forces normal Sukuna +60 s per finger, locks transformations, and survives death and relogging
- [x] Cursed spirits (Grade 4–1) and Finger Bearers (always drop a finger: renewable); permanent capacity for kills with farming protection
- [x] `/jujutsu vessel chance|get|reset`; save schema v5

## Phase 5b checklist

- [x] Five structures from unit-tested blueprints, generated by datapack structure sets
- [x] Loot tables with the spec 17 independent chances; hidden rooms and tombs richer
- [x] Mission board block in schools; six mission grades; server-tracked state, site spawning only near the owner, owner-only mobs, cancel and cleanup
- [x] Disaster Curses: Jogo, Dagon, Hanami, Mahito, each with telegraphs and a weakness
- [ ] Binding Vows (spec 18): rules TBD, not built (D-064)

## Phase 5c checklist

- [x] Inverted Spear channel (5 s, Limitless active) starts the Toji challenge
- [x] Interactive RCT lesson (no timer, no cost), then a two-phase boss (physical; Breaking Infinity with spear, chain and katana), with telegraphed heavy strikes and Infinity interruption of 3/5/8 s
- [x] Scripted near-death moment at 50%, with an RCT countdown of 15 s / 8 s / unlimited, then the awakening cinematic line
- [x] Free 200% Purple finisher with retry on a miss; The Honored One unlocked (a test unlock in Creative); spear returned
- [x] Real 200% Purple: 30/45/60 s charge, 50-block radius (Creative up to 200), 75%/90% cost, 5/10 min cooldown, crater carved over ticks
- [x] Mahoraga Choosing Ritual: odds table, Ten Shadows bonus, patience meter with warnings, boss fight at the threshold, never hostile in Creative
- [ ] Headset/in-game playtest of all of the above (needs you)

## Fixes, 2026-12-01 (user reports)

- [x] Overload too soon: Creative counted as 20 fingers, so the second finger overloaded. Creative now counts its own fingers (D-067)
- [x] Hand tracking: SteamVR's "Estimated" controller-sensor fingers are now used once seen to move, and the menu shows the real per-hand SteamVR state instead of "Vivecraft does not expose finger data" (D-066)
- [ ] Headset check of the hand-tracking change (needs you)

## Phase 6 checklist (exit test: independent cooldowns, grade/refinement/tie clashes, proper cleanup, Simple Domain protection)

- [x] 12 data-driven domains, cast by sign (cross-fingers seal; the Throne by the two-handed circle)
- [x] Independent per-domain cooldowns (2/5 min), starting when the domain ends; switching innate never resets them; one domain at a time outside Creative
- [x] Clashes: 3 s split realm with sure-hits paused, then grade, refinement, then a stability fight; the loser shatters; Divine Authority
- [x] Cleanup on timeout, dismissal, a lost clash, death, logout, dimension change and leaving the domain (forfeits any clash)
- [x] Simple Domain blocks sure-hits (even Divine) but is worn down faster by stronger domains
- [x] Throne of Eternity: Divine Sword with five channelled techniques; can't be dropped or stored; gone when the Throne ends
- [ ] Domain Amplification (rules still open, D-029)
- [x] Domain visuals beyond particle barriers: a set piece for every domain (D-087)

## Test results, 2026-11-30

| Command | Result |
|---|---|
| Phase 6 (latest, 2026-12-01) | **225 unit tests, 48 GameTests passing.** Mutation checks caught: refinement ignored, no Divine Authority, the sword outliving the Throne, Simple Domain ignored, and sure-hits during a clash (the last two after adding coverage). `mission_cancel_cleans_up` failed once during a mutation run and passed in 5 runs since; the cause wasn't captured |
| Phase 5b/5c | **211 unit tests, 40 GameTests passing.** Mutation checks caught: defeat granting Divine Adaptation, the Creative ritual branch removed, missions spawning anywhere, Toji killable before the finisher, and cancel leaving mobs behind |
| Phase 5a | **177 unit tests, 30 GameTests passing**; mutation checks caught: uncapped fingers, second-finger re-roll, Creative consuming fingers, extraction not dropping the finger |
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
