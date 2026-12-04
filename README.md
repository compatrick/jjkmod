# Jujutsu VR

A Jujutsu Kaisen-inspired Minecraft mod for **NeoForge 1.21.11**, built around hand signs, physical combat and
collectible innate techniques. It plays with keyboard/mouse, and with VR controllers through
[Vivecraft](https://modrinth.com/mod/vivecraft).

> **Version 1.0.0**: download it from [Releases](https://github.com/compatrick/jjkmod/releases). Spinner and collection of 37 innates,
> cursed energy, universal techniques with scroll training, 119 abilities, transformations (Sukuna, Heian, Fox, Mahoraga,
> Amber, Full God), Heavenly Restriction, cursed tools, structures, missions, Disaster Curses, Toji and Mahoraga,
> 12 Domain Expansions with clashes, the God of Jujutsu and Ascensions, secret Hardcore, original 3D models, graphics
> presets and comfort options. Automated tests cover the rules, a dedicated server and the installed jar. **Playtesting
> in VR is still in progress**: see [DEVELOPMENT_PROGRESS.md](DEVELOPMENT_PROGRESS.md) for what has been checked on a
> headset.
>
> Hand signs need optical hand tracking (for example a Quest through SteamVR) with Vivecraft; the mod adds SteamVR's
> hand-skeleton actions itself ([D-051](docs/DECISIONS.md)). Without hand tracking, everything works from controllers
> and menus.
## Install (players)
1. Install Minecraft **1.21.11** with **NeoForge 21.11.48** or newer.
2. Download `jjkmod-<version>.jar` from [Releases](https://github.com/compatrick/jjkmod/releases) and put it in your `mods` folder.
3. Optional, for VR: install **Vivecraft 1.21.11 (NeoForge)** 1.3.15 or newer. In Vivecraft's controller bindings,
   bind **Jujutsu Menu** to **Grip**.

## Install (servers)
1. Install a **NeoForge 21.11.48+** dedicated server (the NeoForge installer's *Install server* option).
2. Put the same `jjkmod-<version>.jar` in the server's `mods` folder. Vivecraft is not needed on the server.
3. Every player needs the mod too (same version). Progression, cooldowns and unlocks are decided by the server only.

Server settings are saved per world as `<world>/jjkmod_server.json` and are changed live with the admin commands
below: 200% Purple terrain damage, its blocks-per-tick and milliseconds-per-tick limits (a 50-block blast is
spread over ticks to keep the server smooth), Creative blast radius, Vessel/Mahoraga odds, missions on/off, and whether
Divine Ascension may switch a player to Creative (off by default). PvP follows the server's own `pvp` setting.
Clients that flood requests are rate-limited (logged). Hardcore eligibility is stored per installation in
`jjkmod/hardcore_eligibility.json`, outside any world. On a server, one player unlocking Hardcore unlocks it for everyone
there (players who join later too), and each player's own game remembers it.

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
| Binding Vows (learn from vow scrolls, then swear/break) | Jujutsu Menu > Binding Vows | same |
| Advancements | Advancements screen (L) > *Jujutsu VR* tab | same |

Admin commands (gamemaster permission, audit-logged): `/jujutsu progression get|reset <players>`,
`/jujutsu energy fill <players>`, `/jujutsu spinner guarantee <players> <innate>` (next spin lands on that innate, once),
`/jujutsu spinner clear|get <players>`, `/jujutsu vessel chance|get|reset`, `/jujutsu mahoraga chance|creative_chance|get|reset`,
`/jujutsu purple creative_radius|terrain|blocks_per_tick|millis_per_tick`, `/jujutsu god ascension_creative`, `/jujutsu missions enabled|cancel`, `/jujutsu challenge end <players>`,
`/jujutsu structure <kind>`.

## Develop
Requirements: Java 21 (Gradle is pinned to it via `gradle/gradle-daemon-jvm.properties`).

```
gradlew.bat build              # compile, run unit tests, build build/libs/jjkmod-<version>.jar
gradlew.bat test               # unit tests only (gesture/locomotion/calibration/tutorial core)
gradlew.bat runGameTestServer  # headless dedicated-server integration tests
gradlew.bat runClient          # launch a dev client with the mod
gradlew.bat verifyJar          # check the built jar is complete (also part of build)
gradlew.bat modelPreview       # render every 3D model to build/model-previews/ without launching the game
scripts/server-smoke-test.sh   # (Linux/CI) install a real NeoForge server, add the jar, boot, run a command, stop
gradlew.bat importVoiceLines -PvoiceDir="<folder>"  # add voice recordings (see assets/jjkmod/voice/lines.json)
```

CI (GitHub Actions) runs the build, the unit tests, the GameTests and the server smoke test on every push, and keeps
the jar as a build artifact. **Releasing:** set `mod_version` in `gradle.properties`, add `docs/release-notes/<version>.md`,
then push a tag `v<version>`; the Release workflow re-runs every check and publishes the GitHub Release with the jar.

In IntelliJ, open the folder as a Gradle project and set the Gradle JVM to Java 21.

**VR in the dev client:** Vivecraft is included in dev runs automatically. Start SteamVR with your headset connected
before `runClient`. Every client launch turns off NeoForge's dev-only Blaze3D validation layer, which otherwise makes
Vivecraft fail with `Could not initialize class ...GraphicsHelper` ([D-015](docs/DECISIONS.md)).

### Layout
- `com.jjkmod.core.*`: platform-independent logic (no Minecraft imports), fully unit tested
- `com.jjkmod.client.*`: client-only integration (screens, HUD, Vivecraft adapter). Never loaded on servers.
- `com.jjkmod.gametest`: in-game GameTests
- `src/preview`: the model preview tool (not shipped)
- `src/test/resources/saves`: frozen saves from every past schema version; they must keep loading
- `src/main/resources/assets/jjkmod/gestures/`: the data-driven gesture registry (JSON). It drives gameplay,
  tutorials and the Hand Sign Guide.
- `docs/`: design spec, reference art and decision log

Concept art in `docs/assets` is reference material, not game assets.
