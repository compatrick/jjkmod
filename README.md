# Jujutsu VR

A Jujutsu Kaisen-inspired Minecraft mod for **NeoForge 1.21.11**, built around hand signs, physical combat and
collectible innate techniques. It plays with keyboard/mouse, and with VR controllers through
[Vivecraft](https://modrinth.com/mod/vivecraft).

> **Status: early development (Phase 4 of 10).** Currently included: input framework and full onboarding, the innate
> spinner and collection, the cursed-energy bar, six universal techniques with scroll training, abilities for every
> innate (119), transformations (Sukuna, Heian, Fox, Mahoraga, Amber), Heavenly Restriction, four cursed tools, the
> Hand Sign Guide, and Creative "Awaken" buttons for God of Jujutsu and Fox Spirit. Domains, structures and bosses
> come in later phases. See
> [DEVELOPMENT_PROGRESS.md](DEVELOPMENT_PROGRESS.md).
>
> **Hand-sign recognition needs finger tracking, which Vivecraft doesn't currently provide**
> ([D-003](docs/DECISIONS.md)). VR players use controller mode for now.

## Install (players)
1. Install Minecraft **1.21.11** with **NeoForge 21.11.48** or newer.
2. Put `jjkmod-<version>.jar` in your `mods` folder.
3. Optional, for VR: install **Vivecraft 1.21.11 (NeoForge)** 1.3.15 or newer. In Vivecraft's controller bindings,
   bind **Jujutsu Menu** to **Grip**.

## Controls
| Action | Keyboard/mouse | VR controller |
|---|---|---|
| Jujutsu Menu (spinner, collection, training, guide, comfort settings) | **R** | Grip (after binding) |
| Innate collection / equip | **B** | bind in Vivecraft |
| Focused recharge (hold, standing still) | **Z** | bind in Vivecraft, or both palms up (hand tracking) |
| Cast selected technique | **V** (pick it in Jujutsu Menu > Techniques) | bind in Vivecraft, or the technique's hand sign |
| Abilities (cast, select for V, God channel, Copy slot, innate tutorial, Heavenly Restriction) | Jujutsu Menu > Abilities | same |
| Techniques (cast, select, practice) | Jujutsu Menu > Abilities > Techniques | same |
| Creative test: Awaken God of Jujutsu / Fox Spirit | Collection (B) > select it > Awaken | same |
| Learn a technique | Use its training scroll (Creative tab "Jujutsu VR" for now) | same |
| Eat Sukuna's finger / extract it if rejected | Use the finger; if rejected, press R then Extract finger | Grip, then Extract finger (or pinch in front of your mouth and pull away) |
| Challenge Toji (Limitless active) | Hold use on the Inverted Spear for 5 s | Same |
| Use RCT / fire the 200% Purple in the challenge | R, then the top button | Grip, then the top button (or the hand signs shown on screen) |
| Choosing Ritual (Mahoraga) | Use a Ritual Wheel (4 gold ingots around an eye of ender) | Same |
| Missions | Use a mission board in a Jujutsu High | Same |
| Domain Expansion | Abilities screen, or select it and press V | Index and middle fingers extended together in front of you (others curled), hold. God's Throne: both hands making thumb-index circles together |
| Unlock Heavenly Restriction | Use the Heavenly Restriction scroll, then switch in Abilities (or its sign) | same |
| Innate Spinner | Jujutsu Menu, Collection, or the title-screen button | same |
| Hand Sign Guide | Pause menu → *Hand Sign Guide* (top-left) | same |

Admin commands (gamemaster permission, audit-logged): `/jujutsu progression get|reset <players>`,
`/jujutsu energy fill <players>`, `/jujutsu spinner guarantee <players> <innate>` (next spin lands on that innate, once),
`/jujutsu spinner clear|get <players>`, `/jujutsu vessel chance|get|reset`, `/jujutsu mahoraga chance|creative_chance|get|reset`,
`/jujutsu purple creative_radius|terrain|blocks_per_tick`, `/jujutsu missions enabled|cancel`, `/jujutsu challenge end <players>`,
`/jujutsu structure <kind>`.

## Develop
Requirements: Java 21 (Gradle is pinned to it via `gradle/gradle-daemon-jvm.properties`).

```
gradlew.bat build              # compile, run unit tests, build build/libs/jjkmod-<version>.jar
gradlew.bat test               # unit tests only (gesture/locomotion/calibration/tutorial core)
gradlew.bat runGameTestServer  # headless dedicated-server integration tests
gradlew.bat runClient          # launch a dev client with the mod
```

In IntelliJ, open the folder as a Gradle project and set the Gradle JVM to Java 21.

**VR in the dev client:** Vivecraft is included in dev runs automatically. Start SteamVR with your headset connected
before `runClient`. Every client launch turns off NeoForge's dev-only Blaze3D validation layer, which otherwise makes
Vivecraft fail with `Could not initialize class ...GraphicsHelper` ([D-015](docs/DECISIONS.md)).

### Layout
- `com.jjkmod.core.*`: platform-independent logic (no Minecraft imports), fully unit tested
- `com.jjkmod.client.*`: client-only integration (screens, HUD, Vivecraft adapter). Never loaded on servers.
- `com.jjkmod.gametest`: in-game GameTests
- `src/main/resources/assets/jjkmod/gestures/`: the data-driven gesture registry (JSON). It drives gameplay,
  tutorials and the Hand Sign Guide.
- `docs/`: design spec, reference art and decision log

Concept art in `docs/assets` is reference material, not game assets.
