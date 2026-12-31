# Minecraft and loader ports

The repository follows the [Hands-On Delight layout](https://github.com/Pocky-l/handson-delight/tree/1.21.1). Use one branch and set of Gradle properties per Minecraft version. Within a branch, each supported loader project compiles the sources and resources from `common/` into its own mod JAR. Keep registration, networking transport, loader events, and mod metadata in `forge/`, `neoforge/`, or `fabric/`.

This branch builds Forge for 1.20.1. NeoForge and Fabric 1.21.1 builds are on the original branch. Minecraft worlds should stay on the version they were saved in.

| Minecraft | Forge | NeoForge | Fabric |
| --- | --- | --- | --- |
| 1.20.1 | Awaiting StyxLib | | |
| 1.21.1 | | Available | Available |
| 1.21.11 | | Pending | Pending |
| 26.1.2 | | Pending | Pending |
| 26.2 | | Pending | Pending |
| 26.3 | | Pending | Pending |
| 26.4.1 | | Pending | Pending |

## StyxLib dependency

Build StyxLib for Minecraft 1.20.1, Forge 47.4.32, and Java 17, with the `styxlib` mod ID. Publish the reobfuscated JAR to Maven Local as `io.github.jayyybieee.styxlib:styxlib-forge-1.20.1:1.1.0`. Immersive Alchemy uses ForgeGradle to deobfuscate it in development.

Keep the current `io.github.jayyybieee.styxlib.api` signatures. Alchemy uses `StationCamera`, `PointerRay`, `GrabGesture`, `HotbarLayout`, `ItemFlight`, `PourArc`, `SpringMotion`, `SweptContact`, `LiquidBounds`, `LiquidCurrent`, `LiquidMesh`, `LiquidPattern`, `LiquidPigments`, `LiquidProperties`, and `ParticleRenderer`. The library's existing 1.21.1 code needs these changes:

- Replace Java 21 calls such as `Math.clamp` and the sequenced-list calls in the simulation checks.
- Update `ParticleRenderer` for 1.20.1. Write each vertex with `vertex`, `color`, `uv`, `overlayCoords`, `uv2`, and `normal`, then call `endVertex`.
- Add Forge metadata and a Forge entry point. Keep client rendering classes out of dedicated server initialization.

## Alchemy port work

The 1.20.1 defaults use `minecraft:scute`. This version predates trial chamber effects. Cobweb keeps its existing Slowness essence. Breeze rod, slime block, and stone have no bundled profiles on this branch. The starter pool has 49 vanilla ingredients, which gives 22,099 unordered batches with repetition.

- For 1.21.11 and the 26.x branches, review Minecraft API and data format changes on both loaders. Check item models, block entity and world rendering, camera and input hooks, and the drinkable, splash, and lingering potion mixins. The Hands-On Delight branches for these versions only configure Fabric, so NeoForge needs its own integration.
- Extend the shared regression checks for the actual ingredient pool and persistence format on each branch. Run each loader's `check` before listing the target as supported.
