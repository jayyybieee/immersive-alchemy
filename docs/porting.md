# Minecraft and loader ports

The repository follows the [Hands-On Delight layout](https://github.com/Pocky-l/handson-delight/tree/1.21.1). Use one branch and set of Gradle properties per Minecraft version. Within a branch, each supported loader project compiles the sources and resources from `common/` into its own mod JAR. Keep registration, networking transport, loader events, and mod metadata in `forge/`, `neoforge/`, or `fabric/`.

This checkout contains the 1.21.1 NeoForge and Fabric projects.

| Minecraft | Forge | NeoForge | Fabric |
| --- | --- | --- | --- |
| 1.20.1 | Pending | | |
| 1.21.1 | | Available | Available |
| 1.21.11 | | Pending | Pending |
| 26.1.2 | | Pending | Pending |
| 26.2 | | Pending | Pending |
| 26.3 | | Pending | Pending |
| 26.4.1 | | Pending | Pending |

## StyxLib dependency

Each pending target needs a StyxLib build for that Minecraft version and loader, with the existing `styxlib` mod ID. Provide a matching sibling checkout for development or matching Maven coordinates for published builds. Retain the interaction and rendering APIs Immersive Alchemy calls, including `StationCamera`, `PointerRay`, `GrabGesture`, `SweptContact`, the liquid APIs, and `ParticleRenderer`.

## Alchemy port work

- For 1.20.1 Forge, adapt item data and packet codecs to the pre-component API. Supply recipes, tags, and default essence definitions for the registries available in 1.20.1. That version predates the trial chamber ingredients and effects.
- For 1.21.11 and the 26.x branches, review Minecraft API and data format changes on both loaders. Check item models, block entity and world rendering, camera and input hooks, and the drinkable, splash, and lingering potion mixins. The Hands-On Delight branches for these versions only configure Fabric, so NeoForge needs its own integration.
- Extend the shared regression checks for the actual ingredient pool and persistence format on each branch. Run each loader's `check` before listing the target as supported.
