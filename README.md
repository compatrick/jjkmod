# Jujutsu VR

A Jujutsu Kaisen-inspired Minecraft mod for **NeoForge 1.21.11**, built around hand signs, physical combat and
collectible innate techniques. It plays with keyboard/mouse, and with VR controllers through
[Vivecraft](https://modrinth.com/mod/vivecraft).

> **Status: early development (Phase 2 of 10).** Currently included: input framework, calibration and movement
> training, the innate spinner (pity and target), the 37-innate collection, the cursed-energy bar, the Jujutsu Menu
> and an early Hand Sign Guide. Innates have no abilities yet (Phase 4). See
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
| Innate Spinner | Jujutsu Menu, Collection, or the title-screen button | same |
| Hand Sign Guide | Pause menu → *Hand Sign Guide* (top-left) | same |

Admin commands (gamemaster permission, audit-logged): `/jujutsu progression get|reset <players>`,
`/jujutsu energy fill <players>`.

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
