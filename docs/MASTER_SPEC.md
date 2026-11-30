# Jujutsu VR
## Game design document | v1.1 | November 2026

**Purpose:** authoritative design brief for Claude Code. Build an installable Minecraft Java mod, not merely a demonstration. This document supersedes earlier brainstorming where decisions conflict. Numerical balance values are initial tuning defaults unless marked fixed. Open questions must be recorded, not silently treated as approved. No features have been implemented or tested yet.

## 1. Vision and platform

A Jujutsu Kaisen-inspired Minecraft mod built around real hand signs, physical combat, exploration and collectible innate techniques. Preserve Minecraft's sandbox and the player's own skin outside intentional transformations. Support solo and multiplayer, VR hand tracking, VR controllers, and keyboard/mouse with equivalent gameplay access. Creative is an unrestricted testing sandbox; Survival is balanced; Hardcore is an earned, harder challenge.

Target NeoForge and Minecraft newer than 1.21.1; 1.21.11 is the preferred candidate, not a verified compatibility claim. Verify actual NeoForge, Vivecraft, Java and headset/runtime compatibility before locking versions. Investigate real finger-joint access (including OpenXR hand tracking if available); do not assume Vivecraft exposes it. Implement an input adapter with capability detection, a mock provider for automated tests, and a real headset prototype. Do not invent API methods. If optical tracking is unavailable, report the blocker and retain controller/desktop functionality. Dedicated servers must not load client-only VR classes.

## 2. Controls, locomotion and gesture routing

Primary VR input is anime-accurate hand signs wherever a recognizable canonical sign exists; otherwise use original gestures. Every gesture has a unique action in context. Ambiguous poses activate nothing. Track hand shape, orientation, relative positions, velocity, hold times and confidence; require deliberate activation and release/rearm. Resting hands must never trigger abilities. Calibrate for different hand sizes, seated players and small boundaries. No forceful motions, physical contact with face, or large arm extensions required.

| Action | Proposed gesture |
|---|---|
| Walk/sprint | Left thumb/index pinch near waist, move relative to anchor; farther = sprint; release = stop |
| Turn | Thumb/ring pinch near waist, sideways wrist flick; configurable snap (default 45 degrees) or smooth turn |
| Jump | Open palm upward near waist |
| Crouch | Physical crouch; accessible alternative needed |
| Flight | Wing-like movements: gentle downstroke to take off, tilt forward to fly, tilt to steer, level to hover, lower to land; compact wrist mode |
| Focused CE recharge | Both palms up at waist, remain still |
| Emergency menu | All fingers extended except curled pinky; proposed 0.5 second hold |

Combat gestures temporarily suspend conflicting movement input; flight holds hover if permitted. Tracking loss immediately stops locomotion and casting input. Respect flight eligibility and Hardcore restrictions. Physical turning optional, never required. Add configurable handedness, thresholds, comfort and snap-turn settings.

Fallback: pinky menu opens a floating menu of available abilities; point and pinch with opposite hand to activate. When tracking fails, connect a VR controller and press Grip on either hand; point and press Trigger, Grip again closes. Verify runtime hot switching rather than promise it. Configurable controller mapping and keyboard emergency fallback. All routes use identical server-side energy, cooldown, target and progression validation. Prioritize emergency extraction/RCT in emergency menus, but teach actual gestures beforehand.

Desktop: proposed four configurable keys R (radial ability wheel), G (gesture mode), V (activate selected ability), B (innate selection). Mouse gestures, mouse buttons and context-specific actions avoid dozens of bindings. While drawing a gesture, suspend camera motion as appropriate. Equivalent actions for two-handed signs, transformations, charging and emergency recovery. God of Jujutsu gets nested innate/ability wheels and favorites. Resolve all gesture conflicts, especially God mode; maintain a data-driven gesture registry and test negative cases.

### 2.1 First-time tutorial and permanent Hand Sign Guide (confirmed)

On first entering a world, offer a safe, interactive onboarding session at a Jujutsu High training ground. Do not require players to memorize the entire roster before playing. Present the following stages in order, with clear instructions and an opportunity to practice each action successfully:

| Stage | Tutorial content |
|---|---|
| 1. Calibration | Detect input mode; calibrate finger tracking, handedness, reach, seated/small-boundary settings and gesture confidence |
| 2. Movement | Walking, sprinting, jumping, crouching, stopping, snap/smooth turning |
| 3. Emergency controls | Pinky menu; controller Grip/Trigger backup; desktop fallback and tracking-loss behavior |
| 4. Cursed energy | Read the blue HUD, cast a technique, consume energy and practice focused recharging |
| 5. Hand signs | Learn and demonstrate each available ability and transformation of the currently equipped innate; introduce universal technique gestures |
| 6. Combat | Practice aiming, attacking, defending and timing against harmless training dummies |
| 7. Flight | Practice compact wing gestures, steering, hovering and landing in a safe setting without granting flight in normal gameplay |

**Permanent Hand Sign Guide:** Add a pause-menu entry with searchable/browsable entries for every ability, universal technique, transformation, domain, movement gesture and emergency action. Each entry must include its name, an animated 3D hand demonstration (front/side views where helpful), precise finger positions and motion instructions, required hold time, live feedback highlighting incorrectly positioned fingers or low-confidence tracking, and equivalent controller and keyboard/mouse instructions. Show requirements and whether the ability is unlocked. Provide replayable practice with unlimited energy and safe targets; allow previews of locked abilities without granting ownership, progression, rewards or normal-world access. Use the same data-driven gesture registry and validation as real gameplay, not a separate hardcoded tutorial mapping. Add guide entries and tests whenever a new ability is implemented.

Offer a tailored tutorial whenever a new innate is unlocked or equipped for the first time, covering its attacks, transformations and domains. Allow ordinary tutorials to be skipped and replayed at any time; save onboarding completion per profile. Mandatory critical tutorials (including Toji's RCT recovery and the first-vessel emergency extraction instructions) must occur before the dangerous encounter/countdown. Do not introduce unfamiliar instructions during a timed emergency. Provide equivalent interactive training for desktop and controller users, including when optical tracking is unavailable.

Training is safe in every game mode, including Hardcore: no permanent death, no loss of inventory, no unauthorized game-mode changes, no exporting temporary practice items, no damage to other players or the real world, and no repeatable progression rewards. Returning from training restores the player's legitimate state and location. First-time general practice does not replace the scroll-based unlock challenges for universal techniques; only legitimate completion of the appropriate training course grants that skill. Ensure private multiplayer training sessions cannot be used to escape active combat or reset cooldowns. The tutorial safety and persistence details are implementation safeguards; exact visual layout is configurable.

## 3. Spinner, rarity and ownership

Main-menu innate spinner with unlimited free spins, no purchases or waiting. Automatically save each new legitimate unlock; spinning never deletes prior unlocks. Equip from collection; hidden silhouettes for undiscovered techniques. Duplicate mastery/essence rewards proposed. Cinematic grade reveals: gold Grade 1, purple Special Grade, red Calamity, orange Signature, gold Divine Token/animated divine accents. Proposed tier odds below; selection within each tier configurable.

| Tier | Color | Spin odds | Count |
|---|---|---|---|
| Grade 4 | Gray | 40% | 3 |
| Grade 3 | Green | 30% | 4 |
| Grade 2 | Blue | 20% | 5 |
| Grade 1 | Gold | 9% | 8 |
| Special Grade | Purple | 1% | 12 |
| Calamity Grade | Red | Challenge only | 3 |
| Signature Grade | Orange | Unlock method TBD | 1 |
| Divine Grade | Gold | Completion only | 1 |

Purple pity bar below spinner: proposed soft pity after 50 unsuccessful spins and guaranteed Special Grade by spin 100; reset on Special Grade. Target selector for preferred Special Grade; proposed weighted target at hard pity (60% target, 40% other), exact weighting/duplicate protection TBD. Calamity challenges are not spinner or pity rewards. Main-menu spins must be associated with a legitimate progression profile; do not trust client-side rolls for multiplayer. Keep account/local collection UI and server-authoritative progression distinct; Hardcore starts fresh. Define offline/profile synchronization before shipping.

## 4. Launch roster (37 playable innates)

| Grade | Innate | Core gameplay |
|---|---|---|
| 4 | Tool Manipulation | Remote tools, wind |
| 4 | Cloning | Temporary copies |
| 4 | Blazing Courage | Flaming weapon |
| 3 | Construction | Construct objects and weapons |
| 3 | Puppet Manipulation | Combat puppets |
| 3 | Black Bird Manipulation | Bird scouting and attacks |
| 3 | Inverse | Invert damage effectiveness |
| 2 | Straw Doll Technique | Nails, Resonance, Hairpin |
| 2 | Auspicious Beasts | Four spiritual abilities |
| 2 | Rot Technique | Cursed decay |
| 2 | Love Rendezvous | Marked movement rules |
| 2 | Antigravity System | Gravity manipulation |
| 1 | Boogie Woogie | Clap to swap eligible targets |
| 1 | Blood Manipulation | Piercing Blood, Supernova, Blood Edge, enhancement |
| 1 | Cursed Speech | Voice commands; non-voice alternative |
| 1 | Ratio Technique | Weak points, critical strikes |
| 1 | Disaster Tides | Water, Death Swarm, tidal waves, tropical domain |
| 1 | Disaster Plants | Roots, defenses, cursed buds |
| 1 | Projection Sorcery | Fast movement, immobilization |
| 1 | Ice Formation | Freeze, barriers, ice attacks |
| Special | Limitless | Infinity, Blue, Red, Hollow Purple, Unlimited Void |
| Special | Shrine | Dismantle, Cleave, Divine Flame, Malevolent Shrine |
| Special | Ten Shadows | Shikigami, Chimera Shadow Garden |
| Special | Copy | Rika, copied techniques, Authentic Mutual Love |
| Special | Idle Transfiguration | Body manipulation, Self-Embodiment of Perfection |
| Special | Cursed Spirit Manipulation | Capture and summon curses, Maximum Uzumaki |
| Special | Disaster Flames | Fire, lava, Maximum Meteor, Coffin of the Iron Mountain |
| Special | Star Rage | Virtual mass, physical strikes |
| Special | Private Pure Love Train | Idle Death Gamble, temporary jackpot |
| Special | Judgment | Deadly Sentencing, Executioner's Sword |
| Special | Mythical Beast Amber | Lightning and transformation |
| Special | Technique Extinguishment | Nullification, Jacob's Ladder |
| Calamity | Sukuna's Vessel | Finger progression, Sukuna and Heian forms |
| Calamity | Divine Adaptation | Mahoraga's approval and adaptation |
| Calamity | The Honored One | Toji awakening, enhanced Limitless, 200% Purple |
| Signature | Fox Spirit | Fox form and mobility |
| Divine | God of Jujutsu | All innates, Divine Authority, Throne of Eternity |

Exclude Comedian. Rarity is custom gameplay balance, not anime classification. Verify canonical names, effects and signs before implementing. Each roster entry needs a complete data-driven ability sheet, gestures, prerequisites, damage, costs, cooldowns, visuals and tests. Jackpot, Copy and Executioner's Sword need particular balance review; no unrestricted instant kills or progression bypass in Hardcore.

## 5. Sukuna's Vessel

Calamity unlock by eating a finger, not spinning. First successful consumption starts at 1/20 and grants immunity to finger poisoning. Default acceptance: Creative 100%, Survival 50%, Hardcore 50%. Preserve previously owned innates. Other players risk rejection.

Rejection: red/black warning, heartbeat and countdown; perform a virtual pinch near mouth and pull away to extract (no physical contact). Survival 5 seconds, Hardcore 3 seconds; failure kills, permanent in Hardcore. Creative harmless, proposed 10 seconds when forced rejection. Successful extraction drops finger; proposed temporary weakness and 60-second retry cooldown. Teach gesture before risk. Emergency menu and desktop action available.

Fingers are renewable, not a global set of 20. School chests, cursed structures, Finger Bearer drops, creative inventory. Trade/store/share; each player has independent count. Consuming in Creative never removes item. Cap permanent count at 20; additional fingers trigger special effects. Original spawn-with-one idea should not grant free fingers to everyone; first successful consumption already supplies progression. Whether newly awakened vessels receive an extra starter finger is open.

Normal Sukuna: closed fist thrust slightly up; markings/red eyes, preserve skin underneath, unlock earned powers. Untransform: deliberate quick controlled downward closed-fist motion, not resting position. Heian Era: requires 20 fingers; pinch below normal eyes with both hands, then spread fingers to open second eyes. Four arms, four eyes, extra mouth, markings; real hands control upper pair, lower pair animated. Reverse eye gesture proposed to exit Heian. Ability thresholds proposed: 1 Dismantle, 3 Cleave, 5 RCT benefit, 10 Malevolent Shrine access, 15 Divine Flame, 20 Heian. World Cutting Slash available through appropriate advanced progression (TBD). Universal RCT remains independently learnable. Malevolent Shrine belongs to Shrine and retains its domain grade.

Overload: 21st finger when using Sukuna's Vessel forces NORMAL Sukuna (not Heian) for 60 seconds. Every further finger adds 60 seconds to remaining timer; no manual cancellation until expiry, then normal appearance returns. Show timer and failed-untransform warning. Works in Creative too. God-specific 21st finger behavior overrides overload (section 9). Do not let changing innates, reconnecting or mode abuse clear mandatory timers.

Commands proposed: `/jujutsu vessel chance <0-100>`, `get`, `reset`; server permission required; world/server-specific override in any mode. Creative testing slider default 100. Preserve legitimate qualification provenance.

## 6. Divine Adaptation (Mahoraga)

Anyone may perform the Choosing Ritual; owning Ten Shadows improves acceptance but it need not be equipped. Mahoraga appears non-hostile, wheel turns, chooses or rejects. No mandatory defeat to unlock.

| Mode | Without Ten Shadows | With Ten Shadows | Rejections before hostility | Retry cooldown (proposed) |
|---|---|---|---|---|
| Creative | 100% | 100% | Never | None |
| Survival | 50% | 75% | 10 | 60 sec |
| Hardcore | 35% | 50% | 5 | 120 sec |

Success grants permanent Divine Adaptation and golden wheel. Optional full Mahoraga form. Repeated attacks gradually grant resistance, not unlimited invulnerability outside Creative. Rejection gives warnings, escalating patience meter, then boss fight at threshold. Creative must NEVER anger Mahoraga, even at 0% forced acceptance. Patience regeneration and defeat reward (proposed reset and +15% next chance) need tuning; defeat does not automatically grant ownership. `/jujutsu mahoraga chance <0-100>` and get/reset proposed, permission-gated. Ritual item/gesture and adaptation limits TBD.

## 7. The Honored One / Toji

Calamity unlock is skill-based, not luck and not simply charging Purple. Find Inverted Spear of Heaven (school/vault loot or Creative), equip Limitless, channel into spear for proposed 5 seconds to summon Toji. Before spawning, mandatory interactive RCT tutorial with no timer/cost; demonstrate healing successfully. Limitless mastery prerequisite was proposed earlier; exact challenge entry requirement remains open, not a requirement to master all innates.

| Phase | Boss health | Behavior |
|---|---|---|
| Physical combat | 100–75% | Rapid punches, kicks, dashes, dodges |
| Breaking Infinity | 75–50% | Inverted Spear, Chain of a Thousand Miles, Split Soul Katana, telegraphed strikes |
| Near death | 50% | Scripted half-heart hit; Toji pauses; activate RCT |
| Awakening | After recovery | Cinematic, learn 200% Hollow Purple and fire at Toji as finisher |

RCT sign: index/middle together toward chest, hold about 2 seconds. Countdown: Survival 15 sec, Hardcore 8 sec, Creative unlimited. Failure fatal outside Creative; no attack spam during countdown. Show concise reminder, not new instructions. Decide interaction with totems and external damage before shipping; no unintended unavoidable death from technical failure. Proposed boss HP 300/500/750 (Creative/Survival/Hardcore), Infinity interruption 3/5/8 sec, warning animations. Reward Inverted Spear after fight. First tutorial Purple costs no CE, safe charge, retry on miss; avoid collateral damage to unrelated players during private challenge.

Honored One: enhanced Six Eyes efficiency, Infinity, Maximum Blue/Red, enhanced Unlimited Void, levitation, ultimate Purple. Awakening line inspired by anime; use original/licensed voice assets.

| 200% Hollow Purple | Creative | Survival | Hardcore |
|---|---|---|---|
| Charge | 30 sec | 45 sec | 60 sec |
| Explosion radius | Configurable up to 200 blocks | 50 blocks | 50 blocks |
| CE cost | None | 75% max | 90% max |
| Cooldown | None | 5 min | 10 min |

Fixed: Survival and Hardcore same radius and visual impact; harder costs, not smaller attack. Combine Blue and Red, hold charge and release forward; large white core, swirling purple, lightning, shockwaves, distortion, crater and disintegrating blocks. Show charge percent. Optimize block edits over ticks, respect protection rules and server limits. Ultimate is available to God too. Separate ordinary Hollow Purple from this attack.

## 8. Fox Spirit

Signature Grade orange original innate; REQUIRED for God of Jujutsu and therefore Hardcore. Transform into a fox; speed, high jump, dash, night vision, reduced fall damage and small collision body. Fox gesture: index and pinky as ears, other fingers/thumb forming muzzle; repeat to exit (verify tracking). Other techniques disabled while fox form active unless God of Jujutsu equipped. Proposed stats: Survival 3x speed, jump 8 blocks, full fall protection, unlimited duration; Hardcore 1.75x speed, 4 blocks, 50% protection, 3 minutes; Creative 5x, 20 blocks, unlimited. Keep normal skin outside fox. Unlock method TBD; Creative available.

## 9. God of Jujutsu and Ascension

FINAL legitimate unlock: own all 36 other innates (including Fox and all 3 Calamity), learn every universal technique, consume all 20 fingers. No requirement to master every innate or unlock every domain. The earlier three-finger requirement is superseded. Binding Vows are separate unless explicitly classified as universal techniques later. Collection ownership is sufficient after each innate's own unlock challenge.

When last requirement is satisfied: golden full-screen reveal, giant ancient pirate-medallion-style golden token with eyes opening and purple energy; voice exactly **“You have awakened me.”** Automatically grant permanent legitimate access (claim animation optional). Show progress for innates, universal skills, fingers. Preserve original skin until deliberate transformation. God has all innates, compatible transformations, Divine Authority, Throne of Eternity and Divine Sword, finite CE and cooldowns in Survival. Domain access follows the intended God grant; do not require unlocking each domain beforehand. Resolve prerequisites for individual non-divine forms and mastery-gated attacks without changing ownership requirements.

Creative: after entering, spin once or use Divine Token to awaken temporary God access. All abilities/rituals testable. Leaving Creative without legitimate unlock immediately clears divine access/effects/summons, restores prior legal innate and normal appearance; same token appears with closed eyes, dim light and voice exactly **“So you do not choose me.”** No crossed-out substitute. Re-entering Creative requires awakening again. Legitimately earned unlock stays permanent. Separate Creative provenance from legitimate progression.

Full God appearance: official supplied concept `assets/divine_pixel_sorcerer_ascension.png`; white hair, white eyes, gold halo, white/black/purple robes, floating golden tokens and purple/gold energy. Convert to Minecraft-compatible animated VR model, not a flat image. Divine Aura overlay optional; full transformation deliberately activated, gesture TBD. Unlimited duration in Survival/Creative while kept on, no passive drain just for appearance. Hardcore proposed 5 min, 10 min after Mortal Ascension, 3 min cooldown; early exit starts cooldown, no reconnect reset. Survival baseline proposal 40 hearts, finite 20,000 CE starting capacity, 1.25x attack, no invincibility; reconcile earlier relative energy/regen buffs with section 13 via data-driven config rather than stacking blindly.

21st finger while God equipped:
- Survival legitimate God: **Divine Ascension**, giant token and voice “You have transcended mortality.” Switch to Creative only when server explicitly permits this progression mechanic.
- Creative: same sequence even with temporary test access; stay Creative, no legitimate credit.
- Hardcore: **Mortal Ascension** instead, NEVER Creative. Token red eyes, “You have surpassed my expectations. But even I cannot grant you another life.” Proposed buffs: 15 to 20 hearts, CE multiplier 2x to 3x relative to configured reference, regen 0.75x to 1x, damage 1x to 1.15x, 15% damage resistance, per-domain cooldown 5 to 4 minutes, full form time 5 to 10 min. No resurrection, invincibility or unlimited flight. Ascension should not repeat-stack buffs. Record achievement.

## 10. Domains and clashes

Independent cooldown per domain: Creative none, Survival 2 minutes, Hardcore 5 minutes (Mortal Ascension exception 4 minutes proposed). Switching innate never resets cooldown. Different ready domain can be cast after previous domain/clash ends. One active owned domain at a time outside Creative; no recasting during unresolved clash. Initial overlap splits visual realm 50/50; suspend guaranteed-hit effects while resolving. Higher effective grade wins; if equal, higher refinement wins; exact tie requires player combat/stability (damage weakens stability). Losing domain shatters; winning domain takes over and resumes effects. Simple Domain offers temporary protection even against Divine.

| Domain | Base grade | Refinement /100 |
|---|---|---|
| Throne of Eternity | Divine | 100 |
| Enhanced Unlimited Void | Calamity | 98 |
| Unlimited Void | Special | 95 |
| Malevolent Shrine (Shrine) | Special | 93 |
| Authentic Mutual Love | Special | 88 |
| Self-Embodiment of Perfection | Special | 85 |
| Coffin of the Iron Mountain | Special | 80 |
| Chimera Shadow Garden | Special | 75 |
| Horizon of the Captivating Skandha | Grade 1 | 70 |

Additional domains (e.g. Idle Death Gamble, Deadly Sentencing) need refinement and mechanics assigned. Domain grade normally independent of caster grade. Fixed exception **Divine Authority**: every domain God casts is Divine Grade, even untransformed; always defeats lower grade, but original refinement breaks equal Divine clashes. Same grade and refinement = stability fight. Unlimited Void stronger than Malevolent Shrine in equal grade. Handle simultaneous casts, disconnects, deaths, overlapping multiplayer regions and cleanup.

## 11. Throne of Eternity

Exclusive custom Divine domain. Approved visual direction is first golden throne concept: enormous floating throne, purple-black cosmic sky, floating golden rings/architecture, divine pillars, platforms, radiant energy, reflective floor. Exact selected web reference is not available as an attached file; obtain it from creator if needed, do not substitute an unrelated design. Proposed sign: form circle with both hands, spread apart. Voice “Domain Expansion: Throne of Eternity.”

Primary mechanic: temporary Divine Sword for entire domain duration. White/gold blade, purple edges, golden rings. Attack eligible targets inside domain, channel techniques through sword (Blue attraction, Red shockwave, Purple slash, Divine Flame, Black Flash and other compatible attacks). Color changes by technique. Sword floats alongside player for two-handed signs, then returns. Cannot drop, steal, store or retain outside domain. Despawn on ending or losing clash. Normal CE costs and cooldowns still apply. Proposed duration Creative unlimited, Survival 60 sec, Hardcore 30 sec; costs 0/50%/75% max CE. Precise guaranteed-hit mechanic TBD; do not automatically add unrestricted auto-kill effects; Simple Domain can counter guaranteed hit if implemented.

## 12. Universal techniques and training

Universal techniques are permanently learned, usable alongside any equipped innate without switching, with independent cooldowns and shared energy. All are required for God. Fox and Heavenly Restriction limitations still apply. Find scrolls in school chests; use item to enter private safe training ground, practice sign without pressure/cost, complete simulation, return to original location, persist learned state. Failure restarts exercise; no permanent death or farming rewards inside training, even Hardcore. Repeat practice available. Creative scrolls all available. Prevent duplication/escape exploits.

| Skill | Gesture / behavior |
|---|---|
| Reverse Cursed Technique | Two extended fingers near chest, hold 2 sec; heal using CE |
| Simple Domain | Two hands forming diamond seal; protective circle blocks guaranteed-hit effects temporarily |
| Black Flash | Knuckles of both fists together to prime, then precisely timed strike |
| Cursed Energy Reinforcement | Cross forearms in X over chest, fists closed; body reinforcement |
| Cursed Energy Detection | Two fingers near temple, opposite palm open; sense curses |
| Basic Barrier Technique | Thumb/index rectangular frame; create barrier |
| Domain Amplification | Gesture TBD; surrounds body, bypass Infinity on contact, weakens incoming techniques, generally disables offensive innate attacks |

Use `assets/jujutsu_vr_hand_signs_infographic.png` as the six-sign visual reference, not a substitute for exact pose validation. Domain Amplification rules not finalized by creator; implement only after agreement. Simple Domain training simulates Malevolent Shrine. Proposed radius 5 blocks, duration Survival 30 sec / Hardcore 15 sec, cooldown 20/40 sec, moderate/high CE use; Creative unlimited and no cost. Strong domains can overwhelm it; not invulnerability. RCT training also integrated with Toji tutorial. Every new universal technique must be registered in the God completion checklist.

## 13. Cursed energy (CE)

Blue animated wavy HUD immediately above vanilla hearts; capacity grows physically as earned, fill drains right to left, regenerate with flowing waves, low energy darkens, extra layers stack rather than overflow screen. Creative infinity symbol. VR readable and position/scale configurable. Heavenly Restriction hides bar. One shared reserve, no individual technique bars.

| Grade | Proposed base CE |
|---|---:|
| 4 | 1000 |
| 3 | 1500 |
| 2 | 2500 |
| 1 | 4000 |
| Special | 6000 |
| Calamity | 10000 |
| Divine | 20000 |

At least four standard attacks from a full beginner reserve. Proposed costs: basic 100; Dismantle/Blue 200; Red/standard attack up to 250; RCT 300; Simple Domain 400; Hollow Purple 1200; typical domain 2500. Scale access and costs so low grades can use their own techniques; percentages for ultimates. Creative no drain; Survival passive 2% max/sec, focused recharge 5%/sec; Hardcore 1%/3%; combat reduces regen. Both palms up near waist activates focused recharge; no collision with flight.

Earn permanent capacity (not just refill): Grade 4/3/2/1/Special curse defeat +25/50/100/200/500 CE; missions +100–1000, first training +250, successful finger +500 up to progression cap. Proposed tuning. Preserve earned pool across legitimate innate switching, do not multiply bonuses repeatedly or refill by switching. Diminishing rewards for farming weak mobs; no repeat tutorial exploit or Creative-to-Survival transfer. Define capacity formula and cap before final balance. Lower rarity trained player can exceed newly unlocked higher grade in CE.

## 14. Heavenly Restriction

Separate switchable trait (not an innate, not a God collection requirement unless creator later changes this). Original anime-inspired Toji/Maki physical playstyle. Obtain method TBD. Sorcerer mode uses normal CE and techniques. Restriction mode has zero CE, no innate or universal CE abilities, no RCT or domains, but physical strength/speed/jump/reflexes, enhanced senses, cursed weapons, undetectable by CE sensing, resistance to certain domain barriers. Totems allowed. Keep original skin. God cannot simultaneously use restriction buffs and cursed powers. Switch by placing fist into opposite open palm, hold 3 sec then pull apart; cooldown proposed Creative none, Survival 30 sec, Hardcore 2 min. No health/energy/cooldown reset on switching; preserve stored ownership and earned CE. Physical progression separate from CE training.

| Stat | Survival | Hardcore | Creative |
|---|---|---|---|
| Speed | 2.5x | 1.75x | 5x |
| Physical damage | 4x | 2.5x | Configurable |
| Jump | 6 blocks | 4 blocks | 15 blocks |
| Health | 30 hearts | 15 hearts | Invincible |
| Fall reduction | 90% | 50% | 100% |

Cursed tools: Inverted Spear of Heaven cancels techniques on contact, Split Soul Katana bypasses conventional armor, Playful Cloud scales with strength, Chain of a Thousand Miles extends range. Support physical VR weapon handling and equivalent desktop controls; model/animation quality matters.

## 15. Difficulty and Totems of Undying

Creative unrestricted energy, damage controls, safe tests; Survival powerful but finite and fair; Hardcore harder costs and timers without arbitrarily shrinking ultimate visuals. Keep vanilla Ender Dragon, Wither and Warden unchanged. Prevent accidental mod boss stacking with active vanilla boss fights. No infinite health regeneration or boss spam outside Creative.

Totems allowed in normal player, untransformed God, normal Sukuna including forced overload, Fox Spirit, Divine Aura and Heavenly Restriction. Disabled in Heian Era, Full God and major Mortal Ascension transformation. Do not delete or consume disabled totems; restore functionality immediately on return to eligible form. Show warning/icon. New transformations classify minor/major explicitly. Apply in Survival/Hardcore; Creative normal invulnerability. Clarify whether Mortal Ascension is passive progression vs separate major form; disabling totems applies to major form, not merely earning the achievement.

## 16. Secret Hardcore progression and credits

Initially hide Hardcore option and corresponding secret advancements. Unlock by legitimately obtaining God of Jujutsu (therefore all innates, 20 fingers and universal skills), equipping it and defeating Ender Dragon in ordinary Survival without Creative bypass. Track legitimate provenance; define policy for prior Creative use and admin overrides. A player who defeats Dragon too early may defeat it again after qualifying. Do not silently convert any existing world.

Custom original End Poem-style voices, alternating cyan and green. Before qualifying:

> Wow. The player did really well.
>
> They have overcome everything we placed before them.
>
> Do you think they are ready for our next challenge?
>
> Yes. I think they're ready.
>
> Well... I don't know. I think they need to become the God.
>
> The God of Jujutsu?
>
> Yes. They still have much to discover.
>
> Very well. We shall wait.

Do not mention Hardcore before reveal. Qualifying ending:

> Wow. The player did really well.
>
> They have overcome everything we placed before them.
>
> Do you think they are ready for our next challenge?
>
> Yes. I think they're ready.
>
> They have even awakened the God of Jujutsu.
>
> Then let us give them something greater.
>
> Something even a god should fear.
>
> Will they survive?
>
> Only time will tell.

Fade to black, then red broken-heart icon and **HARDCORE UNLOCKED**; tagline “Even gods have only one life.” Offer acceptance button “All right. I will unlock it.” (the earlier button discussion concerned Hardcore, not God). Exact confirmation timing is proposed. Persist eligibility separately from world progression; new Hardcore server/world resets innates, pity, fingers, mastery, inventory, energy progression and training. Other worlds untouched. Permanent death, no imported access, no Creative switch or Divine Ascension bypass. Mortal Ascension only. Admin commands must not enable unearned qualifying progress or bypass Hardcore mode. Multiplayer eligibility/server admission architecture TBD; existing Hardcore worlds must be handled without destructive conversion. Safe training spaces are simulated, not an escape from real combat. Keep Hardcore unlock after death to allow a new attempt.

## 17. World generation, spirits, loot and missions

Anime-faithful architecture in Minecraft block style: Tokyo and Kyoto Jujutsu High, Tombs of the Star Corridor, cursed Yasohachi-style bridges, Shibuya underground stations. Multiple naturally generated instances, recognizable exteriors and explorable interiors, randomized chests, hidden rooms. Same generation and finger availability in Survival and Hardcore. Training scrolls, Binding Vows, cursed tools and fingers in schools. Proposed independent chest chances: common scroll 60%, supplies 50%, rare scroll 25%, vow 20%, cursed weapon 15%, finger 15%, Inverted Spear 5%. Rare underground loot and renewable Finger Bearer drops supplement finite chest loot. No global finger cap. Use original block builds/assets inspired by references, not ripped game assets.

Cursed spirits: common Grade 4–3 enemies; Grade 2–1 stronger curses including Finger Bearers; Dagon (water/summons), Hanami (plants/defense), Jogo (fire/meteor), Mahito (soul manipulation). Toji and Mahoraga deliberately triggered challenge bosses, not random world ambushes. Give telegraphs, weaknesses, reasonable health and cooldowns; don't overpower bosses so vanilla progression becomes impossible. Enemy classification is separate from playable rarity. Finger Bearers proposed guaranteed finger drop; balance renewable spawns to prevent farming exploit.

Mission boards in schools: Grade 4 eliminate weak curses; Grade 3 investigate buildings; Grade 2 rescue villagers; Grade 1 eliminate powerful curse; Special defeat Disaster Curse; Calamity special boss encounter. Rewards include CE capacity, weapons, training scrolls, fingers. Track completion server-side, avoid spawning bosses on unsuspecting players, allow mission cancellation/cleanup and multiplayer permissions.

## 18. Binding Vows

Find vow scrolls in chests. Proposed tradeoffs: Glass Cannon (half max health for damage), Energy Sacrifice (slower regen for capacity), Last Stand (no RCT for low-health damage), Domain Specialist (longer cooldown for duration), Maximum Output (longer charge for stronger attack). Explicit confirmation of costs and benefits; prevent toggling to restore health/CE or reset cooldowns. Creative freely test, Survival/Hardcore enforce costs. Exact values, stacking and reversal rules TBD.

## 19. UI, advancements and visual standards

Menus: main-menu spinner, collection/equip, target and pity, universal skill collection, mission board, first-time onboarding, permanent Hand Sign Guide, training tutorials, VR calibration, graphics presets, Creative Testing. Testing sliders 0–100% default 100 for luck-based rituals; reset, test outcomes, no hostility from Mahoraga or lethal rejection in Creative. Admin commands for world/server overrides, do not transfer creative test state to legitimate profiles. The Honored One is skill-based; do not replace with a random roll. Creative can bypass prerequisites for testing without qualifying legitimately.

Dedicated Jujutsu VR advancement tab (gold token icon), branching collection, skills, vessel, bosses, transformations and secrets. Suggested names/triggers: Awakening (first innate), Getting Lucky (natural Special), Patience Pays Off (pity), Natural Talent (first sign), Black Flash!, Domain Master, The Vessel, Not Today (extract finger), Cursed Trinity (3 fingers), King of Curses (20), Four Eyes Four Arms, Too Much Power (overload), Testing His Patience, Against All Odds, Throughout Heaven and Earth, 200%, The Sorcerer Killer Falls, The Art of Defense, The Creator's Signature (Fox), The Collector, You Have Awakened Me, You Have Transcended Mortality, A God Among Mortals, A New Beginning, Beyond Mortality. Hide secret advancements until earned; Creative tests may display animations but not qualify for Survival/Hardcore achievements.

Visual target: cinematic high-quality Minecraft-compatible 3D models, animated effects, blue energy waves, dynamic lighting and distortion where supported, spatial sound, original voice lines, readable menus, VR first-person hands and multiplayer third-person forms. Use Cinematic/High/Balanced/Performance presets with identical gameplay. Avoid forced camera movement, excessive flashes; offer comfort settings. Concept art is not a finished asset. Use original/licensed assets and verify rights before publishing; no ripped anime audio/models. Selected God model and gesture poster are packaged; selected throne image was not available as a file.

## 20. Architecture, persistence and security

Proposed modules: platform/VR input adapters, gesture recognizer, ability registry and cast service, progression/ownership, energy/health, transformations, combat/projectiles, domains/clashes, training/instances, worldgen/loot, missions/boss AI, UI/rendering/audio, network/commands, difficulty/eligibility. Data-driven configs and stable namespaced IDs for skills, innates and advancements. Versioned save schema with migrations; distinguish owned/equipped, learned/mastered, temporary Creative vs earned, personal finger count, cooldowns and active timers, mode eligibility and server profile. Save on changes and logout; clean transient entities on death/logout/world change. Server validates all ownership, cost, target, cooldown, mode, damage, permissions and progression; never trust client claims of successful casts or unlocks. Validate input rates and plausible gestures without assuming client telemetry is tamper-proof. Server-configurable PvP, friendly fire, terrain protection, destruction limits and automatic Creative ascension (opt-in on multiplayer). Restrict administrative commands, audit overrides. Use separate trusted progression for Hardcore and test profiles. No unauthorized game mode escalation.

## 21. Implementation roadmap and acceptance tests

| Phase | Deliverable | Exit test |
|---|---|---|
| 1 | Compatibility, build scaffold, input/gesture/locomotion prototype, calibration tutorial | Build JAR; test actual finger tracking or document blocker; controller/desktop input and tracking-loss stop |
| 2 | Save model, spinner, collection, pity, CE HUD | Reopen without loss; deterministic pity tests; no creative contamination |
| 3 | Universal techniques, first-time onboarding and Hand Sign Guide | All seven learned, cast without innate switching; onboarding skip/replay, safe Hardcore practice, locked previews grant no unlocks, no duplicate rewards |
| 4 | Innates, transformations, cursed weapons, Restriction | Each ability sheet and animated guide entry complete; new-innate tutorials; unique gesture tests; correct totem rules and switch persistence |
| 5 | Structures, loot, missions, Toji/Mahoraga and curses | Renewable fingers for multiple players; ritual odds/thresholds; Toji tutorial and finisher |
| 6 | Domains and sword | Independent cooldowns, grade/refinement/tie clashes, proper cleanup, Simple Domain protection |
| 7 | God, Fox, Ascension | All 36 + all universal + 20 fingers required; correct token scenes, temporary Creative separation, 21st finger behavior |
| 8 | Hardcore and credits | Hidden until valid Dragon win; fresh profile; no Creative escape; mortal buffs and timed God form |
| 9 | Models, effects, sound, comfort | Reference-aligned visuals, VR render performance, low-effects presets |
| 10 | Multiplayer and release | Dedicated server tests, permission/packet tests, save migrations, performance under 50-block blasts, installable JAR |

For each phase, run available build/tests and record exact commands/results. Use Gradle wrapper, source control, versioned configuration, README install/run instructions. Keep `MASTER_SPEC.md`, `DEVELOPMENT_PROGRESS.md` and a design decision log. Report untested headset integration clearly. Do not attempt to ship everything at once or declare completion from generated code alone.

## 22. Open decisions before final implementation

- Exact Minecraft/NeoForge/Vivecraft/JDK/runtime versions; genuine finger joint data and controller switching support.
- Fox Spirit and Heavenly Restriction unlock methods; Mahoraga ritual activation item/sign; whether to grant an extra starter finger.
- Final signs for individual abilities, Domain Amplification, full God transformation, sword casting, compact locomotion; conflicts and accessibility.
- Final pity targeting/duplicate handling, legitimate main-menu versus world/server collection and Hardcore eligibility.
- Toji entry prerequisites, totem interaction during scripted near-death, normal RCT learning integration.
- Final CE/stat formulas, domain costs/refinement for remaining domains, sword guaranteed-hit effect, adaptation ceilings, vow terms, balancing of jackpot/Copy/Executioner's Sword, terrain edits and PvP.
- Exact art reference for selected throne concept; obtain from creator if needed. All visuals require actual models/animations.

**First instruction to Claude Code:** read this entire spec and inspect the two attached PNGs. Create a project architecture and a prioritized implementation checklist, then start Phase 1 using real files and build commands. Verify dependencies before choosing versions. Do not remove features or silently alter confirmed mechanics. Ask only for decisions or physical headset/computer access you genuinely need. Deliver a working installable mod JAR in stages, not just an explanation.
