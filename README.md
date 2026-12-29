# Requiem NeoForge Unofficial

An unofficial port of Ladysnake's [Requiem](https://github.com/Ladysnake/Requiem) to **NeoForge, Minecraft 1.21.1**. It follows the original 2.0.0-beta.16 rules and adds a few port-only options.

- Project page: [CurseForge](https://www.curseforge.com/minecraft/mc-mods/requiem-forge-unofficial)
- Forge 1.20.1 version: [`1.20-forge` branch](https://github.com/Meekeyn/Requiem-Forge-Unofficial/tree/1.20-forge)

## Features

- **Soul lifecycle**: become a remnant, wander as a ghost after death, get a body back.
- **Possession**: take over soulless mobs and use their movement, senses, inventory and abilities.
- **Soul vessels and the Mortician**, obelisks, runestones and rituals.
- **Data driven**: tags, entity mobility, mob items, resurrections and possession abilities can be changed with data packs.
- **Addon API** for other mod developers.

## Installation

1. Install Minecraft 1.21.1 with NeoForge 21.1.x (the port is developed against 21.1.265).
2. Put the mod jar into the `mods` folder, on the server and on every client.

## Optional mods

None of these is required.

- **Guide and viewers:** JEI; Oracle Index (shows the in-game guide, needs Architectury API); Universal Multiblock Viewer (3D obelisk guide).
- **Curios**: accessories belong to the body, not the soul (config `compat.curios`).
- **Jade**: integration code exists, but has not been verified in game on this branch.
- **Origins**: no NeoForge 1.21.1 build, so body-bound origins exist only in the 1.20.1 version.
- **Mob data:** Born in Chaos, Mowzie's Mobs, Ice and Fire, Grimoire of Gaia 4, Hostile Mobs and Girls, Alex's Mobs and others. Each mod page lists what every mob can do.

Exact versions and links are on the in-game "Supported mods" page: [supported.mdx](src/main/resources/assets/oracle_index/books/requiemunofficial/docs/mods/supported.mdx).

## Building from source

Gradle 8.8 (the wrapper) must be **started with JDK 17**. The code is compiled with a JDK 21 toolchain, which Gradle downloads if needed. The build uses NeoForge ModDevGradle.

```bash
# set JAVA_HOME to a JDK 17 first
./gradlew build        # Windows: gradlew.bat build
./gradlew runClient
./gradlew runServer
```

The jar is written to `build/libs/requiemunofficial-neoforge-<version>.jar`.

## For developers

### Addon API (1.21.1 only)

Package `ua.meekeyn.requiemunofficial.api`; everything outside it is internal.

- `RequiemApi`: soul state queries, list of ghosts, possess, release, change soul state.
- `PossessionAbilities`: Java abilities for possessed mobs.
- `PossessionMobility` and `MobilityProfile`: movement of possessed mobs.
- `api.event`: `PossessionAttemptEvent` and `PossessedActionEvent` (immediate, cancellable), `PossessionStartedEvent`, `PossessionEndedEvent` and `SoulStateChangedEvent` (posted at the end of the server tick).

There is no Maven artifact: build the jar and reference it locally.

### Data packs

Abilities without Java: `data/<namespace>/requiem/possession_abilities/*.json`. Traits: entity type tags `requiemunofficial:traits/water_breathing`, `traits/fire_immune`, `traits/water_hurt` and `vision/underwater`.

### Documentation

In [`src/main/resources/assets/oracle_index/books/requiemunofficial/`](src/main/resources/assets/oracle_index/books/requiemunofficial/): English in `docs/`, translations in `translated/`. Start with:

- [Addon API guide](src/main/resources/assets/oracle_index/books/requiemunofficial/docs/developers/api.mdx)
- [API events](src/main/resources/assets/oracle_index/books/requiemunofficial/docs/developers/events.mdx)
- [Datapack abilities](src/main/resources/assets/oracle_index/books/requiemunofficial/docs/datapacks/possession-abilities.mdx)

The developer pages and supported mods pages exist in English, Russian and Ukrainian.

## License

GPL-3.0-or-later, see [LICENSE](LICENSE). This port is an unofficial derivative and is not affiliated with the original project. It is not endorsed by or associated with Mojang or Microsoft; "Minecraft" is a trademark of Mojang/Microsoft.
